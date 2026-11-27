package com.icewolf.maidrestaurant.business.adapter.ledger;

import cn.breezeth.ordertocook.block.entity.OrderMachineBlockEntity;
import cn.breezeth.ordertocook.util.CoinUtils;
import com.icewolf.maidrestaurant.business.MaidRestaurantBusiness;
import com.icewolf.maidrestaurant.business.adapter.registry.ModAttachments;
import com.icewolf.maidrestaurant.business.domain.RuntimeState;
import com.icewolf.maidrestaurant.business.domain.ledger.ShopLedger;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 玩家铃单资金托管台账（机制 5 乙方案付费线；V4.1 PlayerOrderEscrow 直迁瘦身——
 * forge 树 6b26e71 core/PlayerOrderEscrow+PlayerOrderManager 资金面 :257-277/:470-513/:516-525）。
 *
 * <p>乙方案三腿：下单扣款（{@link #escrowOrder}，OTC CoinUtils 直迁+双账登记）→买家拆包
 * 确认（{@link #canUnpack} 门+{@link #settle} 幂等收口；店账收益化=OTC COMPLETED 事件经
 * LedgerEventRouter 入口 3 统一驱动，本面只管托管台账）→失败退款（{@link #reportDeliveryFailure}
 * ：未打包全退/已打包半退——V4.1 :516-525 直迁）。超时扫描（{@link #onServerTick}，
 * V4.1 主类 tick 驱动形态直迁）=过期记录全/半退。</p>
 *
 * <p>绑定在主世界存储、按 orderId 索引，全局唯一且结算幂等：即使订单/包裹卡在女仆
 * 背包、方块、掉落物中，或被销毁、复制，到期退款与收款都只发生一次（V4.1 javadoc
 * 契约原样）。店账联动面（R1-fix B2 重划）：扣款=店账本挂账（收益账三态第一态）；
 * 退款=店账本回滚（{@code refundEscrow}）/半退拆分（{@code refundEscrowSplit}）；
 * 店账本不可达不阻断买家退款（R9#11 契约保持）——按成因分臂：区块未载/维度缺失
 * （BE 未亡、挂账附件仍在）=买家退款照常先行+条目转退款 pending 态，超时扫描逐 tick
 * 重试店账联动（pending 随存档持久化，重启后续试）；区块在载但打单机 BE 已亡故
 * （拆机=账随机器失 R9#11）=店账侧无残留可清，条目终结。重复 orderId 拒收在
 * {@link #escrowOrder} 入口（防双扣买家；F-7987 双结算防线在 settle 层不受影响）。</p>
 *
 * <p>删除职责口径（R1-fix 主题 A，F-7974 族 CME 除根）：条目终结一律由调用方在终态化
 * 处删除（超时扫描循环 {@code it.remove()} / {@link #reportDeliveryFailure} 终态臂）——
 * {@code doRefund} 只做资金动作与状态迁移，永不碰 entries（doRefund 与迭代循环各自删除
 * 同一 HashMap=JDK HashIterator modCount 校验必抛 ConcurrentModificationException，沿
 * ServerTickEvent.Post 分发面上抛=崩服级）。超时事件处理器套 LedgerEventRouter.entryGuard
 * 共享护栏（Throwable 兜底，全局扫描无自然店坐标=0L 哨兵代位+节流键单点）。</p>
 *
 * <p>资金量纲说明：买家下单支付额=含小费总额（V4.1 computeTotalPrice=timePrice+tipPrice
 * 一次扣款， forge 树 :94-102 实证）；托管 amount=该总额，tipAmount 仅作到账消息展示
 * 分解。退款各腿（全退/半退）按 amount 计——账面守恒与 V4.1 一致（1.21.1 SavedData
 * API=OTC OtcRuntimeIdState.java:11-40 同形态：Factory+DataFixTypes，read/save 双参
 * HolderLookup.Provider）。</p>
 *
 * <p>V4.1 直迁订正（带病面清偿）：超时/失败移除条目补 {@code setDirty()}——V4.1 tick
 * 移除面无标脏（1.20.1 显式 dirty 语义下移除可复活→重复退款面）；PlayerRefunds 坏
 * UUID 围栏由静默吞改为 WARN 留痕（错误必须响）；装载围栏（R1-fix 主题 E）=F-7990
 * 口径与四账同源：坏档条目整条拒收+ERROR 留痕不装默认，machinePos/expiry 错型降级
 * 计 0（损失可观测闭环）。</p>
 */
@EventBusSubscriber(modid = MaidRestaurantBusiness.MOD_ID)
public final class PlayerOrderPayment extends SavedData {

    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/" + PlayerOrderPayment.class.getSimpleName());

    private static final String NAME = "maid_restaurant_business_order_escrow";

    public static final int STATE_ORDER = 0;   // 订单期，尚未打包
    public static final int STATE_PACKED = 1;  // 已打包，待送达 / 拆包
    public static final int STATE_SETTLED = 2; // 已结算（保留态，现无写方，扫描时清除）

    // 退款 pending 两态（R1-fix B2：买家已退、店账待联动—— buyers 退款不因店不可达被阻断，
    // 店账联动由超时扫描重试；state 既有 int 字段扩展非新字段；load 围栏合法集与此强耦合同步）
    /** 退款 pending：买家已退、店账待联动（全退臂）。 */
    public static final int STATE_REFUND_FULL_PENDING = 3;
    /** 退款 pending：买家已退、店账待联动（半退臂）。 */
    public static final int STATE_REFUND_HALF_PENDING = 4;

    // 扫描动作种（nextAction 返回值——判定核单源，钉B2 状态×now 矩阵消费）
    /** 未过期 ORDER/PACKED：保留。 */
    static final int ACTION_KEEP = 0;
    /** SETTLED：清条目。 */
    static final int ACTION_CLEAR = 1;
    /** pending 两态：重试店账联动（判定核状态先行——pending 条目 expiry 必已过，误落 expiry 臂=二次退款面）。 */
    static final int ACTION_RETRY_CREDIT = 2;
    /** 过期 ORDER/PACKED：退款。 */
    static final int ACTION_EXPIRE_REFUND = 3;

    // 店账联动结果种（creditLedgerOnRefund 返回值——B2 终结两臂与 pending 转移的判定源）
    /** 联动成真（调用方删条目）。 */
    static final int CREDIT_OK = 0;
    /** 区块在载但 BE 非打单机（机器亡故=账随机器失 R9#11，店账侧无残留可清——调用方删条目+WARN）。 */
    static final int CREDIT_MACHINE_GONE = 1;
    /** 维度缺失或区块未载（BE 未亡、挂账附件仍在——转 pending 待补）。 */
    static final int CREDIT_UNREACHABLE = 2;

    private final Map<String, Entry> entries = new java.util.HashMap<>();

    public static PlayerOrderPayment get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(PlayerOrderPayment::new, PlayerOrderPayment::load,
                        DataFixTypes.SAVED_DATA_COMMAND_STORAGE),
                NAME);
    }

    // ============ 腿 1：下单扣款（WP5 铃单改道接线）============

    /**
     * 下单扣款腿（V4.1 submitOrder :257-277 资金面直迁）：买家扣款（OTC CoinUtils）→
     * 店账本挂账（收益账三态第一态）+本台账 entry 登记。false=拒绝（参数无效/余额不足/
     * 机器无效/<b>重复 orderId</b>——R1-fix 主题 D 入口拒重：重复单防双扣买家，扣款前
     * containsKey 拒收；F-7987 双结算防线在 settle 层不受影响；拒=契约返回，响面
     * （余额提示/重复单提示消息）在调用方（WP5 接线），本面静默返 false=契约返回非吞错。
     * createOrder 保持 put 幂等语义（load 恢复路径直 put），拒重单点在本业务入口）。
     * 过期时刻统一用主世界时钟（V4.1 F-448：各维度可单独休眠错位——调用方传 overworld
     * gameTime 基准）。
     *
     * @param level     交易发生维度（ buyer 所在维）
     * @param buyer     买家（扣款对象）
     * @param orderId   OTC 订单号（OtcRuntimeIdState 分配，调用方自订单纸 NBT 取）
     * @param amount    扣款总额（含小费）
     * @param tipAmount 小费分解（展示面）
     * @param machine   本单打单机 BE（店账本载体+entry 店坐标源）
     * @param expiryTick 过期时刻（主世界 gameTime）
     * @return true=扣款并双账登记成真
     */
    public static boolean escrowOrder(ServerLevel level, net.minecraft.server.level.ServerPlayer buyer,
                                      String orderId, int amount, int tipAmount,
                                      OrderMachineBlockEntity machine, long expiryTick) {
        if (orderId == null || orderId.isEmpty() || amount <= 0 || machine == null) {
            return false;
        }
        PlayerOrderPayment escrow = get(level.getServer());
        if (escrow.entries.containsKey(orderId)) {
            // 重复 orderId 拒收（R1-fix 主题 D：扣款不可逆，守卫必须在扣款前——扣后拒=吞钱）
            return false;
        }
        ShopLedger ledger = machine.getData(ModAttachments.SHOP_LEDGER);
        if (!CoinUtils.tryConsumeWithChange(buyer, amount)) {
            return false;
        }
        ledger.escrowEarnings(orderId, amount);
        machine.setChanged();
        String machineDim = machine.getLevel() != null
                ? machine.getLevel().dimension().location().toString()
                : level.dimension().location().toString();
        escrow.createOrder(orderId, amount, tipAmount, buyer.getUUID(),
                buyer.getName().getString(), machine.getBlockPos().asLong(), machineDim, expiryTick);
        return true;
    }

    /** 下单：登记一笔冻结资金（V4.1 直迁；orderId 空/金额非正拒入；重复单拒收在 escrowOrder 层）。 */
    public void createOrder(String orderId, int amount, int tipAmount, UUID buyerUuid, String buyerName,
                            long machinePos, String machineDim, long expiryTick) {
        if (orderId == null || orderId.isEmpty() || amount <= 0) {
            return;
        }
        entries.put(orderId, new Entry(amount, tipAmount, buyerUuid, buyerName, machinePos, machineDim,
                STATE_ORDER, expiryTick));
        setDirty();
    }

    // ============ 腿 2：打包标记 / 拆包门 / 拆包确认 ============

    /** 打包完成：订单期→已打包（WP6 打包线接线；拆包门与失败半退语义的状态前提；pending 态判等天然出局）。 */
    public void markPacked(String orderId) {
        Entry e = entries.get(orderId);
        if (e != null && e.state == STATE_ORDER) {
            e.state = STATE_PACKED;
            setDirty();
        }
    }

    /** 拆包门（WP5/WP6 拆包拦截接线）：记录存在、已打包、未结算、未过期（pending 态判等天然出局）。 */
    public boolean canUnpack(String orderId, long nowGameTime) {
        Entry e = entries.get(orderId);
        return e != null && e.state == STATE_PACKED && nowGameTime < e.expiryTick;
    }

    /**
     * 拆包确认收货：移除并返回条目（幂等：已确认/不存在返回 null）。店账收益化（挂账转
     * 收益）由 OTC COMPLETED 事件→LedgerEventRouter 入口 3 统一驱动——双口幂等互不重复
     * 计账（settle 只删托管条目，收益账 settle 有 settled 防双结算闸）。
     */
    public Entry settle(String orderId) {
        Entry e = entries.remove(orderId);
        if (e != null) {
            setDirty();
        }
        return e;
    }

    // ============ 腿 3：送达失败退款（WP6 送包裹腿失败面接线；V4.1 :516-525 直迁）============

    /**
     * 送达失败（非超时，如送餐点被占 / 容器满 / 找不到送餐点）：未打包全退，已打包半退。
     * pending 态拒收（R1-fix B2 幂等守卫——防重复退款）+SETTLED 既有守卫。条目终结由本
     * 方法终态化处删除（主题 A 删除职责上提——doRefund 永不碰 map）。
     */
    public static void reportDeliveryFailure(ServerLevel level, String orderId) {
        if (orderId == null || orderId.isEmpty()) {
            return;
        }
        PlayerOrderPayment escrow = get(level.getServer());
        Entry e = escrow.entries.get(orderId);
        if (e == null || e.state == STATE_SETTLED || isPendingState(e.state)) {
            return;
        }
        doRefund(level.getServer(), escrow, orderId, e, e.state == STATE_ORDER);
        if (!isPendingState(e.state)) {
            escrow.entries.remove(orderId); // 终态——调用方删除（R1-fix 主题 A）
        }
        escrow.setDirty();
    }

    /** pending 两态判定（买家已退、店账待联动——nextAction/reportDeliveryFailure/load 围栏共用单点）。 */
    static boolean isPendingState(int state) {
        return state == STATE_REFUND_FULL_PENDING || state == STATE_REFUND_HALF_PENDING;
    }

    /**
     * 退款执行（R1-fix 主题 A 删除职责上提：本方法永不碰 entries）：店账联动+买家退款+
     * 状态迁移。店账联动成真/机器亡故=终态（调用方删除）；区块未载/维度缺失=买家退款
     * 照常先行（R9#11 契约「店账本不可达不阻断买家退款」保持）+转 pending 态（调用方
     * 不删，超时扫描逐 tick 重试店账联动，B2；pending 标脏持久化——重启后续试）。
     */
    private static void doRefund(MinecraftServer server, PlayerOrderPayment escrow, String orderId, Entry e, boolean full) {
        int buyerPart = full ? e.amount : e.amount / 2;   // 半退向下取整退买家
        int shopPart = e.amount - buyerPart;              // 半退向上取整归店
        int credit = creditLedgerOnRefund(server, orderId, e, full, shopPart);
        if (buyerPart > 0) {
            PlayerRefunds.get(server).refund(server, e.buyerUuid, e.buyerName, buyerPart);
        }
        if (credit == CREDIT_UNREACHABLE) {
            e.state = full ? STATE_REFUND_FULL_PENDING : STATE_REFUND_HALF_PENDING;
            escrow.setDirty(); // 状态迁移标脏（pending 持久化——重启后扫描续试）
        }
        // CREDIT_OK / CREDIT_MACHINE_GONE=终态：条目终结由调用方删除（删除职责上提，本方法不碰 map）
    }

    /**
     * 店账本退款联动（全退=refundEscrow；半退=refundEscrowSplit；不可达不阻断买家退款
     * R9#11）。返回 {@link #CREDIT_OK}/{@link #CREDIT_MACHINE_GONE}/{@link #CREDIT_UNREACHABLE}
     * 三态；不可达两臂各自节流 WARN 留痕（文案按场景分臂——R1[2] 订正：「挂账随打单机
     * BE 失亡」仅在机器亡故臂成立，区块未载=BE 未亡转 pending 待补）。
     */
    private static int creditLedgerOnRefund(MinecraftServer server, String orderId, Entry e, boolean full, int shopPart) {
        ServerLevel shopLevel = levelByDim(server, e.machineDim);
        BlockPos machinePos = BlockPos.of(e.machinePos);
        if (shopLevel == null || !shopLevel.isLoaded(machinePos)) {
            String key = RuntimeState.shopKey(e.machineDim, e.machinePos) + "|refund-ledger-unreachable";
            if (RuntimeState.get().shouldLog(key, server.overworld().getGameTime(), 1200)) {
                LOGGER.warn("[mrb] 退款店账本暂不可达（区块未载/维度缺失——BE 未亡、挂账附件仍在，转 pending 待补）：orderId={} dim={} posLong={}",
                        orderId, e.machineDim, e.machinePos);
            }
            return CREDIT_UNREACHABLE;
        }
        if (!(shopLevel.getBlockEntity(machinePos) instanceof OrderMachineBlockEntity machine)) {
            String key = RuntimeState.shopKey(e.machineDim, e.machinePos) + "|refund-machine-gone";
            if (RuntimeState.get().shouldLog(key, server.overworld().getGameTime(), 1200)) {
                LOGGER.warn("[mrb] 退款店账打单机已亡故（挂账随打单机 BE 失亡 R9#11——店账侧无残留可清，条目终结）：orderId={} dim={} posLong={}",
                        orderId, e.machineDim, e.machinePos);
            }
            return CREDIT_MACHINE_GONE;
        }
        ShopLedger ledger = machine.getData(ModAttachments.SHOP_LEDGER);
        if (full) {
            ledger.refundEscrow(orderId);
        } else {
            ledger.refundEscrowSplit(orderId, shopPart);
        }
        machine.setChanged();
        return CREDIT_OK;
    }

    /**
     * pending 态店账联动重试（R1-fix B2；超时扫描对 pending 条目逐 tick 调用——复用既有
     * 全表扫描零新增结构）：联动成真→true（调用方删）；机器亡故（账随机器失，店账侧无
     * 残留可清）→true（调用方删）；仍不可达→false（节流 WARN 已在 creditLedgerOnRefund，
     * 待下拍重试）。
     */
    private static boolean retryPendingCredit(MinecraftServer server, String orderId, Entry e) {
        boolean full = e.state == STATE_REFUND_FULL_PENDING;
        int buyerPart = full ? e.amount : e.amount / 2;
        return creditLedgerOnRefund(server, orderId, e, full, e.amount - buyerPart) != CREDIT_UNREACHABLE;
    }

    private static ServerLevel levelByDim(MinecraftServer server, String dim) {
        if (dim == null) {
            return null;
        }
        try {
            ResourceKey<Level> dimKey = ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(dim));
            return server.getLevel(dimKey);
        } catch (RuntimeException e) {
            return null;
        }
    }

    // ============ 超时扫描（V4.1 主类 tick 驱动形态直迁——ServerTickEvent.Post）============

    /**
     * 全局托管台账超时扫描入口（每 server tick；台账小表空表早退零成本）。R1-fix 主题 A：
     * F-7974 兜底——tick 事件面异常禁沿 ServerTickEvent.Post 分发面上抛（bus athrow 重抛
     * +fireServerTickPost 裸调用=崩服级），套既有 entryGuard 共享护栏（mixin/reconciler/
     * 本处三消费点；全局扫描无自然店坐标，0L 哨兵代位+节流键单点）。判定核
     * {@link #nextAction} 状态先行（pending 重试臂不得落 expiry 臂——pending 条目 expiry
     * 必已过，顺序错会二次退款）。条目终结一律由扫描循环终态化处 {@code it.remove()}
     * （删除职责上提——doRefund 永不碰 entries，双删 CME 面根除）；pending 态不删（B2
     * 待补店账联动）。驱动形态=V4.1 forge 主类 onServerTick 直迁为 NeoForge
     * ServerTickEvent.Post——全局台账扫描非核心三职（配对/校对/巡检），不违
     * RestaurantCoreTickMixin 单钩纪律。
     */
    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        LedgerEventRouter.entryGuard("escrow-tick", event.getServer().overworld(), 0L,
                () -> scanExpired(event.getServer()));
    }

    private static void scanExpired(MinecraftServer server) {
        PlayerOrderPayment escrow = get(server);
        if (escrow.entries.isEmpty()) {
            return;
        }
        long now = server.overworld().getGameTime();
        boolean changed = false;
        Iterator<Map.Entry<String, Entry>> it = escrow.entries.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, Entry> kv = it.next();
            Entry e = kv.getValue();
            int action = nextAction(e, now);
            if (action == ACTION_KEEP) {
                continue;
            }
            changed = true;
            if (action == ACTION_CLEAR) {
                it.remove();
                continue;
            }
            if (action == ACTION_RETRY_CREDIT) {
                if (retryPendingCredit(server, kv.getKey(), e)) {
                    it.remove(); // 联动补做/机器亡故终结——调用方删除（主题 A）
                }
                continue;
            }
            // ACTION_EXPIRE_REFUND：过期退款（ORDER 全退/PACKED 半退）
            doRefund(server, escrow, kv.getKey(), e, e.state == STATE_ORDER);
            if (!isPendingState(e.state)) {
                it.remove(); // 终态——调用方删除（主题 A 删除职责上提）
            }
            // pending：不删（B2 待补店账联动，下拍起重试）
        }
        if (changed) {
            escrow.setDirty(); // V4.1 直迁订正：移除面标脏（防 1.20.1 显式 dirty 语义下条目复活→重复退款）
        }
    }

    /**
     * 扫描判定核（纯函数，状态先行——R1-fix B2 核心判别点：pending 两态恒返重试联动臂，
     * 不落 expiry 臂；钉B2 状态×now 矩阵守面）。
     */
    static int nextAction(Entry e, long now) {
        if (e.state == STATE_SETTLED) {
            return ACTION_CLEAR;
        }
        if (isPendingState(e.state)) {
            return ACTION_RETRY_CREDIT;
        }
        if (now >= e.expiryTick) {
            return ACTION_EXPIRE_REFUND;
        }
        return ACTION_KEEP;
    }

    // ===== 持久化（V4.1 键面原样；1.21.1 SavedData 双参签名）=====

    /**
     * 装载（R1-fix 主题 E：F-7990 口径与四账同源——坏档条目整条拒收+ERROR 留痕不装默认；
     * package-private static=同包行为钉直调，SelfCheckV5Wp3 钉E）。拒收面=amount 非数值
     * 或 ≤0 / buyer 无 UUID / state 非数值或 ∉{ORDER,PACKED,两 pending}（合法集与 B2
     * pending 态强耦合同步）；降级面=machinePos/expiry 错型按 longOrZero 计 0+ERROR
     * （expiry=0→立即过期走退款腿，amount 已验真&gt;0 买家拿到退款；machinePos=0→B2 联动
     * 重试命中错误 BE→机器亡故臂终结——坏档损失可观测闭环）。
     */
    static PlayerOrderPayment load(CompoundTag tag, HolderLookup.Provider provider) {
        PlayerOrderPayment data = new PlayerOrderPayment();
        CompoundTag all = ShopLedger.compoundOrEmpty(tag, "entries", "order-escrow");
        for (String orderId : all.getAllKeys()) {
            CompoundTag e = ShopLedger.compoundOrEmpty(all, orderId, "order-escrow/" + orderId);
            int amount = e.getInt("amount"); // 错型静默 0→落 amount<=0 拒收臂
            int state = e.getInt("state");   // 同上
            boolean amountBad = !e.contains("amount", Tag.TAG_ANY_NUMERIC) || amount <= 0;
            boolean buyerBad = !e.hasUUID("buyer");
            boolean stateBad = !e.contains("state", Tag.TAG_ANY_NUMERIC)
                    || !(state == STATE_ORDER || state == STATE_PACKED
                    || state == STATE_REFUND_FULL_PENDING || state == STATE_REFUND_HALF_PENDING);
            if (amountBad || buyerBad || stateBad) {
                LOGGER.error("[mrb] 托管台账坏档条目拒收（F-7990 口径：不装默认，整条跳过）：orderId={} amount={} buyerOk={} state={}",
                        orderId, e.get("amount"), e.hasUUID("buyer"), e.get("state"));
                continue;
            }
            data.entries.put(orderId, new Entry(
                    amount,
                    e.getInt("tip"),
                    e.getUUID("buyer"),
                    e.getString("buyerName"),
                    ShopLedger.longOrZero(e, "machinePos", "order-escrow/" + orderId),
                    e.getString("machineDim"),
                    state,
                    ShopLedger.longOrZero(e, "expiry", "order-escrow/" + orderId)));
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        CompoundTag all = new CompoundTag();
        for (Map.Entry<String, Entry> kv : entries.entrySet()) {
            Entry e = kv.getValue();
            CompoundTag ec = new CompoundTag();
            ec.putInt("amount", e.amount);
            ec.putInt("tip", e.tipAmount);
            ec.putUUID("buyer", e.buyerUuid);
            ec.putString("buyerName", e.buyerName);
            ec.putLong("machinePos", e.machinePos);
            ec.putString("machineDim", e.machineDim);
            ec.putInt("state", e.state);
            ec.putLong("expiry", e.expiryTick);
            all.put(kv.getKey(), ec);
        }
        tag.put("entries", all);
        return tag;
    }

    /** 一条托管记录（V4.1 字段面原样；state 可变=打包标记推进+退款 pending 迁移）。 */
    public static final class Entry {
        public final int amount;
        public final int tipAmount;
        public final UUID buyerUuid;
        public final String buyerName;
        public final long machinePos;
        public final String machineDim;
        public int state;
        public final long expiryTick;

        Entry(int amount, int tipAmount, UUID buyerUuid, String buyerName, long machinePos, String machineDim,
              int state, long expiryTick) {
            this.amount = amount;
            this.tipAmount = tipAmount;
            this.buyerUuid = buyerUuid;
            this.buyerName = buyerName;
            this.machinePos = machinePos;
            this.machineDim = machineDim;
            this.state = state;
            this.expiryTick = expiryTick;
        }
    }
}
