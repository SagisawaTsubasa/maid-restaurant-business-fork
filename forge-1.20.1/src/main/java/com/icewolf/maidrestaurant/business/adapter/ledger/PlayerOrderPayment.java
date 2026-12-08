package com.icewolf.maidrestaurant.business.adapter.ledger;

import cn.breezeth.ordertocook.block.entity.OrderMachineBlockEntity;
import cn.breezeth.ordertocook.util.CoinUtils;
import com.icewolf.maidrestaurant.business.MaidRestaurantBusiness;
import com.icewolf.maidrestaurant.business.adapter.registry.ShopCapabilities;
import com.icewolf.maidrestaurant.business.domain.RuntimeState;
import com.icewolf.maidrestaurant.business.domain.ledger.ShopLedger;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.event.TickEvent;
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
 * 契约原样）。店账联动面（R1-fix B2 重划；R2-fix D 拆臂）：扣款=店账本挂账（收益账
 * 三态第一态）；退款=店账本回滚（{@code refundEscrow}）/半退拆分（{@code refundEscrowSplit}）；
 * 店账本不可达不阻断买家退款（R9#11 契约保持）——按成因分臂：区块未载（BE 未亡、
 * 挂账附件仍在）=买家退款照常先行+条目转退款 pending 态，超时扫描逐 tick 重试店账
 * 联动（pending 随存档持久化，重启后续试）；维度不在册（getLevel null，含 machineDim
 * 坏串/空串=永久损坏——与事件腿出口③「维度键失败不入队」同纪律）或区块在载但打单机
 * BE 已亡故（拆机）=账随载体亡 R9#11（载体=机器或维度，同一语义族），店账侧无残留
 * 可清，条目终结不重试。重复 orderId 拒收在 {@link #escrowOrder} 入口（防双扣买家；
 * F-7987 双结算防线在 settle 层不受影响）。</p>
 *
 * <p>删除职责口径（R1-fix 主题 A，F-7974 族 CME 除根）：条目终结一律由调用方在终态化
 * 处删除（超时扫描循环 {@code it.remove()} / {@link #reportDeliveryFailure} 终态臂）——
 * {@code doRefund} 只做资金动作与状态迁移，永不碰 entries（doRefund 与迭代循环各自删除
 * 同一 HashMap=JDK HashIterator modCount 校验必抛 ConcurrentModificationException，沿
 * ServerTickEvent.Post 分发面上抛=崩服级）。超时事件处理器套 LedgerEventRouter.entryGuard
 * 共享护栏（Throwable 兜底，全局扫描无自然店坐标=0L 哨兵代位+节流键单点）；R2-fix B：
 * 扫描循环业务动作逐条隔离（毒条目留队重试），异常不再逸出 tick 面。</p>
 *
 * <p>资金量纲说明：买家下单支付额=含小费总额（V4.1 computeTotalPrice=timePrice+tipPrice
 * 一次扣款， forge 树 :94-102 实证）；托管 amount=该总额，tipAmount 仅作到账消息展示
 * 分解。退款各腿（全退/半退）按 amount 计——账面守恒与 V4.1 一致（Forge 1.20.1 SavedData
 * API=computeIfAbsent(Function,Supplier,String) 单参 load/save——javap 实证；Neo 对拍=1.21.1
 * Factory+DataFixTypes 双参 HolderLookup.Provider 形态，R10 对拍差异登记）。</p>
 *
 * <p>V4.1 直迁订正（带病面清偿）：超时/失败移除条目补 {@code setDirty()}——V4.1 tick
 * 移除面无标脏（1.20.1 显式 dirty 语义下移除可复活→重复退款面；R2-fix B：逐条隔离使
 * 标脏时序恒达，该面闭合）；PlayerRefunds 坏 UUID 围栏由静默吞改为 WARN 留痕（错误必须响）；
 * 装载围栏（R1-fix 主题 E；R2-fix C 精确判型收紧）=F-7990 口径与四账同源：坏档条目
 * 整条拒收+ERROR 留痕不装默认，machinePos/expiry 错型降级计 0（损失可观测闭环）。</p>
 */
@Mod.EventBusSubscriber(modid = MaidRestaurantBusiness.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class PlayerOrderPayment extends SavedData {

    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/" + PlayerOrderPayment.class.getSimpleName());

    private static final String NAME = "maid_restaurant_business_order_escrow";

    public static final int STATE_ORDER = 0;   // 订单期，尚未打包
    public static final int STATE_PACKED = 1;  // 已打包，待送达 / 拆包
    public static final int STATE_SETTLED = 2; // 已结算（完单终态化写方=markCompleted，WP5-R1 判断书 T2；扫描时清除）

    // 退款 pending 两态（R1-fix B2：买家已退、店账待联动—— buyers 退款不因店不可达被阻断，
    // 店账联动由超时扫描重试；state 既有 int 字段扩展非新字段；load 围栏合法集与此强耦合同步，
    // R2-fixb 主题五起=决策核域五态全枚举 ORDER/PACKED/SETTLED/两 pending）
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
    /** 机器亡故或维度不在册（R2-fix D 语义扩展：账随载体亡 R9#11——载体=机器或维度，店账侧无残留可清——调用方删条目+WARN）。 */
    static final int CREDIT_MACHINE_GONE = 1;
    /** 区块未载（BE 未亡、挂账附件仍在——转 pending 待补）。 */
    static final int CREDIT_UNREACHABLE = 2;

    private final Map<String, Entry> entries = new java.util.HashMap<>();

    public static PlayerOrderPayment get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                PlayerOrderPayment::load, PlayerOrderPayment::new, NAME);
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
     * @param expiryTick 过期时刻（主世界 gameTime；WP5 铃单改道接线=订单纸 ExpiryTick
     *                   同值——OTC 袋 ExpiryTick 恒等对齐〔WP3 判断书挂账判据〕）
     * @return true=扣款并双账登记成真；false=拒绝（含 put-once 挂账拒臂——买家已回滚退款，
     *         F-9090，调用方按拒面提示不产纸）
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
        ShopLedger ledger = ShopCapabilities.ledgerOf(machine);
        if (ledger == null) {
            // D5 换形臂：capability 载体缺席=店账挂账不可记——响性抛出（扣款尚未发生，
            // entryGuard/调用方兜底，禁静默半桥）
            throw new IllegalStateException("shop ledger capability absent on order machine: "
                    + machine.getBlockPos());
        }
        if (!CoinUtils.tryConsumeWithChange(buyer, amount)) {
            return false;
        }
        if (!ledger.escrowEarnings(orderId, amount)) {
            // F-9090（WP3 R2 P3 挂账清偿，R26 多腿对称收口）：put-once 同单已有挂账行拒——
            // 弃返回值=买家已扣款 entry 照建（重复单吞钱）。回滚=买家全额退回（tryConsumeWithChange
            // 已扣，giveCoins 原路退）+不建 entry+ERROR 留痕（常态重复单已被上方 containsKey
            // 拒重拦在扣款前〔R1-fix 主题 D〕，本臂=装载恢复/并发双口等异态信号，非常态路径）。
            CoinUtils.giveCoins(buyer, amount);
            LOGGER.error("[mrb] 下单扣款后挂账被拒（put-once 同单已有挂账行——买家已回滚退款，托管条目未建）："
                    + "orderId={} amount={} buyer={}", orderId, amount, buyer.getName().getString());
            return false;
        }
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

    /**
     * 完单终态化（WP5-R1 判断书 T2——STATE_SETTLED 唯一写方）：COMPLETED 时点把在册条目
     * 从 ORDER/PACKED 推进 SETTLED，杜绝「完单后条目滞留在册→到期扫描对已完单退款」的
     * 铸币面（店账已全额入收益而买家再领半退/全退）。幂等零动作面：无条目（原生 OTC 单
     * 常态，非异常不响——防 F-9112 同族噪声）/已 SETTLED（重复 emit 重放）/pending 两态
     * （退款生命周期原样，peek 拒结臂不动条目）。消费点=LedgerEventRouter.applyOrderAction
     * ORDER_COMPLETED 分支（peek 闸后、onOrderCompleted 前——drain 重放窗内条目已终态化，
     * 宁丢不误写口径）。对 WP3 R2-fixb 主题二拍板=部分取代（生命周期实质归完单；settle
     * 与钉E6 字面零触碰，settle 保留拆包口原契约——WP6 拆包确认腿对原生链铃单幂等空转，
     * 防御深度定位）。
     */
    public void markCompleted(String orderId) {
        Entry e = entries.get(orderId);
        if (e != null && (e.state == STATE_ORDER || e.state == STATE_PACKED)) {
            e.state = STATE_SETTLED;
            setDirty();
        }
    }

    /** 拆包门（WP5/WP6 拆包拦截接线）：记录存在、已打包、未结算、未过期（pending 态判等天然出局）。 */
    public boolean canUnpack(String orderId, long nowGameTime) {
        Entry e = entries.get(orderId);
        return e != null && e.state == STATE_PACKED && nowGameTime < e.expiryTick;
    }

    /**
     * 拆包确认收货：移除并返回条目（幂等：已确认/不存在/pending 拒收返回 null——
     * pending 拒收=R2-fix E 布防：结算会吞掉待联动店账 escrow 行=店账孤儿且无日志，
     * ERROR 留痕后拒收；「pending 天然出局」纪律第三终结路径补齐，判断书-R1 §4.4
     * 枚举遗漏清偿，现状零调用方=接线前布防）。店账收益化（挂账转收益）由 OTC
     * COMPLETED 事件→LedgerEventRouter 入口 3 统一驱动——双口幂等互不重复计账
     * （settle 只删托管条目，收益账 settle 有 settled 防双结算闸）。结算触发面另有
     * 托管 pending peek 互斥闸（R2-fixb 主题二 isRefundPending——Router ORDER_COMPLETED
     * 拒结，本口生命周期不动）。
     */
    public Entry settle(String orderId) {
        Entry e = entries.get(orderId);
        if (e == null) {
            return null;
        }
        if (isPendingState(e.state)) {
            LOGGER.error("[mrb] 拆包确认收到退款 pending 态条目拒收——结算会吞掉待联动店账 escrow 行：orderId={} state={}",
                    orderId, e.state);
            return null;
        }
        entries.remove(orderId);
        setDirty();
        return e;
    }

    /**
     * 托管退款 pending 只读判据（R2-fixb 主题二 peek 拒结互斥闸数据源；复用
     * {@link #isPendingState} 单点）：条目在册且处于退款 pending 两态=true。实例方法
     * （非 static+无 server 参）使钉面 headless 直测（load 构造实例）。结算触发面消费=
     * LedgerEventRouter.applyOrderAction ORDER_COMPLETED 分支——买家已退款时收益永不该
     * 结算：拒结不结算不标脏、挂账行与托管条目双保留（终局拒非瞬态，drain 重放记录
     * 照常消费）。
     */
    public boolean isRefundPending(String orderId) {
        Entry e = entries.get(orderId);
        return e != null && isPendingState(e.state);
    }

    /**
     * 托管条目活动态判（T-F9259 铃单线回植识别单源——Neo WaiterPackTask 同形面）：条目
     * 在册∧活动两态（ORDER/PACKED——SETTLED/REFUND 全族终态=false）∧维度匹配。消费面=
     * 铃单纸/袋判定（纸面 orderId+order_machine.dimension 进本面——原生 OTC 单无条目
     * 零误拦=识别单源语义）。
     */
    public boolean isActivePackage(String orderId, String machineDim) {
        Entry e = entries.get(orderId);
        return e != null && (e.state == STATE_ORDER || e.state == STATE_PACKED)
                && e.machineDim.equals(machineDim);
    }

    /** 托管条目维度读（送达臂维度防线数据源；条目不在册=null）。 */
    @Nullable
    public String machineDimOf(String orderId) {
        Entry e = entries.get(orderId);
        return e == null ? null : e.machineDim;
    }

    // ============ 腿 3：送达失败退款（WP6 送包裹腿失败面接线；V4.1 :516-525 直迁）============

    /**
     * 送达失败（非超时，如送餐点被占 / 容器满 / 找不到送餐点）：未打包全退，已打包半退。
     * pending 态拒收（R1-fix B2 幂等守卫——防重复退款）+SETTLED 既有守卫。条目终结由本
     * 方法终态化处删除（主题 A 删除职责上提——doRefund 永不碰 map）。
     * 心跳对账不再调用（F-9197 退款单源化=退款权威归托管到期扫描）——本方法维持 WP6
     * 送包裹失败腿预留，零调用=接线前布防（settle 先例）。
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

    /** pending 两态判定（买家已退、店账待联动——nextAction/reportDeliveryFailure/settle/load 围栏共用单点）。 */
    static boolean isPendingState(int state) {
        return state == STATE_REFUND_FULL_PENDING || state == STATE_REFUND_HALF_PENDING;
    }

    /**
     * 退款执行（R1-fix 主题 A 删除职责上提：本方法永不碰 entries）：店账联动+买家退款+
     * 状态迁移。店账联动成真/机器亡故/维度不在册（R2-fix D 终结臂）=终态（调用方删除）；
     * 区块未载=买家退款照常先行（R9#11 契约「店账本不可达不阻断买家退款」保持）+转
     * pending 态（调用方不删，超时扫描逐 tick 重试店账联动，B2；pending 标脏持久化——
     * 重启后续试）。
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
     * 三态；WARN 臂各自节流留痕（文案按场景分臂——R2-fix D 拆两臂：维度不在册=永久
     * 终结（MACHINE_GONE），区块未载=瞬态转 pending（UNREACHABLE）——R1[2] 订正口径
     * 延续：「挂账随打单机 BE 失亡」仅在载体亡故臂成立）。
     */
    private static int creditLedgerOnRefund(MinecraftServer server, String orderId, Entry e, boolean full, int shopPart) {
        ServerLevel shopLevel = levelByDim(server, e.machineDim);
        BlockPos machinePos = BlockPos.of(e.machinePos);
        if (shopLevel == null) {
            // 维度不在册=永久损坏（验真平台实证：MinecraftServer.getLevel=levels.get(key)，
            // 已注册恒返实例，null=不在册=永久；machineDim 坏串/空串经 parse 成功但 getLevel
            // null 同归本臂）——与事件腿出口③「维度键失败=持久不入队」同纪律：账随载体亡
            // 终结，不走瞬态重试机制（R2-fix D——永久性损坏走重试=永久 pending 循环病灶除根）
            String key = RuntimeState.shopKey(e.machineDim, e.machinePos) + "|refund-dim-gone";
            if (RuntimeState.get().shouldLog(key, server.overworld().getGameTime(), 1200)) {
                LOGGER.warn("[mrb] 退款店账维度不在册（维度消失/machineDim 坏串——账随载体亡 R9#11，条目终结不重试）：orderId={} dim={} posLong={}",
                        orderId, e.machineDim, e.machinePos);
            }
            return CREDIT_MACHINE_GONE;
        }
        if (!shopLevel.isLoaded(machinePos)) {
            String key = RuntimeState.shopKey(e.machineDim, e.machinePos) + "|refund-ledger-unreachable";
            if (RuntimeState.get().shouldLog(key, server.overworld().getGameTime(), 1200)) {
                LOGGER.warn("[mrb] 退款店账本暂不可达（区块未载——BE 未亡、挂账附件仍在，转 pending 待补）：orderId={} dim={} posLong={}",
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
        ShopLedger ledger = ShopCapabilities.ledgerOf(machine);
        if (ledger == null) {
            // D5 换形臂：capability 载体缺席=挂账不可联动——按瞬态不可达转 pending 重试
            // （禁误终结吞店账：BE 在位而载体缺席=装配异常类瞬态，R2-fix D 纪律同族）
            String key = RuntimeState.shopKey(e.machineDim, e.machinePos) + "|refund-cap-absent";
            if (RuntimeState.get().shouldLog(key, server.overworld().getGameTime(), 1200)) {
                LOGGER.warn("[mrb] 退款店账 capability 载体缺席（转 pending 待补重试）：orderId={} dim={} posLong={}",
                        orderId, e.machineDim, e.machinePos);
            }
            return CREDIT_UNREACHABLE;
        }
        if (full) {
            long refunded = ledger.refundEscrow(orderId);
            if (refunded <= 0L) {
                // R2-fixb 主题四检测绊线：挂账行不存在/已耗（行已被他人消耗时条目终结+
                // ERROR 是正确终局，不转 pending 死循环）——0 双义病灶清偿后本臂=资金面
                // 异态信号（含 R1[2] 双算场景残留），响 ERROR 留痕
                LOGGER.error("[mrb] 退款联动挂账行不存在/已耗（refundEscrow 返 {}）：orderId={} 条目额={}",
                        refunded, orderId, e.amount);
            } else if (refunded != e.amount) {
                // F-9091（WP3 R2 P3 挂账清偿，R26 多腿对称收口）：全退臂「行额=条目额」三额
                // 对照镜像判据（半退臂已有）——行额≠条目额=挂账行被外部改档/异写，全退错配
                // 静默信号响 ERROR（买家已按条目额退，差额面=店账异动观测面）
                LOGGER.error("[mrb] 退款联动行额与条目额不符（全退臂三额对照）：orderId={} 条目额={} 实退挂账行={}",
                        orderId, e.amount, refunded);
            }
        } else {
            long splitRefunded = ledger.refundEscrowSplit(orderId, shopPart);
            if (splitRefunded < 0L) {
                LOGGER.error("[mrb] 退款联动挂账行不存在/已耗（refundEscrowSplit 返 -1）：orderId={} 条目额={} shopPart={}",
                        orderId, e.amount, shopPart);
            } else if (splitRefunded != e.amount - shopPart) {
                LOGGER.error("[mrb] 退款联动行额与条目额不符（三额对照）：orderId={} 条目额={} shopPart={} 实退买方={}",
                        orderId, e.amount, shopPart, splitRefunded);
            }
        }
        machine.setChanged();
        return CREDIT_OK;
    }

    /**
     * pending 态店账联动重试（R1-fix B2；超时扫描对 pending 条目逐 tick 调用——复用既有
     * 全表扫描零新增结构）：联动成真→true（调用方删）；机器亡故或维度不在册（账随载体
     * 失，店账侧无残留可清）→true（调用方删）；仍不可达→false（节流 WARN 已在
     * creditLedgerOnRefund，待下拍重试）。
     */
    private static boolean retryPendingCredit(MinecraftServer server, String orderId, Entry e) {
        boolean full = e.state == STATE_REFUND_FULL_PENDING;
        int buyerPart = full ? e.amount : e.amount / 2;
        return creditLedgerOnRefund(server, orderId, e, full, e.amount - buyerPart) != CREDIT_UNREACHABLE;
    }

    /**
     * dim→ServerLevel 解析（包内可见——WP5-R1 T3 复用放宽：SettlementGateway 纸面机址直查
     * 同包消费；原 private→包内纯放宽，本类内既有调用点〔creditLedgerOnRefund〕零变化）。
     * 坏串/不在册=null（上面 catch 面与维度终结臂同纪律）。
     */
    public static ServerLevel levelByDim(MinecraftServer server, String dim) {
        if (dim == null) {
            return null;
        }
        try {
            ResourceKey<Level> dimKey = ResourceKey.create(Registries.DIMENSION, new ResourceLocation(dim));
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
     * 待补店账联动）。R2-fix B：循环内业务动作（retryPendingCredit/doRefund）逐条 try/catch
     * 隔离——毒条目留队下拍重试（单条重试而非整循环重试），异常不再逸出 tickShop 面；
     * it.remove() 结构操作保持在 try 之外（单线程单迭代器不可抛=不可达类，走 entryGuard
     * 兜底）。驱动形态=V4.1 forge 主类 onServerTick 直迁为 Forge
     * TickEvent.ServerTickEvent+Phase.END 门（Neo 对拍=ServerTickEvent.Post，R10 换形登记）
 * ——全局台账扫描非核心四职（配对/心跳对账/校对/巡检——WP4' 心跳对账职入钩），不违 RestaurantCoreTickMixin 单钩纪律。
 * 事件总线=@Mod.EventBusSubscriber(bus=FORGE) 注解形态。
     */
    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return; // Neo ServerTickEvent.Post ↔ Forge Phase.END（R10 对拍换形）
        }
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
                boolean creditDone;
                try {
                    creditDone = retryPendingCredit(server, kv.getKey(), e);
                } catch (Throwable poison) {
                    // R2-fix B 逐条隔离：毒条目留队下拍重试（节流键去 orderId——throttleAt
                    // 无淘汰面随订单数线性增长防，F-7988 节流键判先例；orderId 只进消息体自证）
                    String key = RuntimeState.shopKey(e.machineDim, e.machinePos) + "|escrow-scan-poison";
                    if (RuntimeState.get().shouldLog(key, now, 1200)) {
                        LOGGER.error("[mrb] 托管台账 pending 联动异常（毒条目留队下拍重试）：orderId={} state={}",
                                kv.getKey(), e.state, poison);
                    }
                    continue;
                }
                if (creditDone) {
                    it.remove(); // 联动补做/载体亡故终结——调用方删除（主题 A；结构操作在 try 外——不可达类走 entryGuard 兜底）
                }
                continue;
            }
            // ACTION_EXPIRE_REFUND：过期退款（ORDER 全退/PACKED 半退）
            try {
                doRefund(server, escrow, kv.getKey(), e, e.state == STATE_ORDER);
            } catch (Throwable poison) {
                String key = RuntimeState.shopKey(e.machineDim, e.machinePos) + "|escrow-scan-poison";
                if (RuntimeState.get().shouldLog(key, now, 1200)) {
                    LOGGER.error("[mrb] 托管台账过期退款异常（毒条目留队下拍重试）：orderId={} state={}",
                            kv.getKey(), e.state, poison);
                }
                continue;
            }
            if (!isPendingState(e.state)) {
                it.remove(); // 终态——调用方删除（主题 A 删除职责上提）
            }
            // pending：不删（B2 待补店账联动，下拍起重试）
        }
        if (changed) {
            escrow.setDirty(); // V4.1 直迁订正：移除面标脏（防显式 dirty 语义下条目复活→重复退款）；R2-fix B：逐条隔离使本行恒达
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
     * 装载（R1-fix 主题 E F-7990 口径与四账同源；R2-fix C 精确判型收紧——写入面恒强型
     * =零误杀自家写入，跨型截断=静默改值病灶【LongTag amount 5e9→getInt 截成正数过
     * 围栏/DoubleTag 100.9→100、state 0.9→0 过围栏】，任何非精确型=外部改档/损坏信号，
     * 拒收/降级留痕不装默认；package-private static=同包行为钉直调，SelfCheckV5Wp3 钉E）。
     * 拒收面=amount/state 非精确 TAG_INT、tip 在档非精确 TAG_INT（键缺失=0 旧档
     * parity 不拒收——与 machinePos/expiry 缺键 parity 同判据，展示面缺省无害；红拍
     * 实证裁决：判断书 §5.3 字面与 §5.4 既有用例兼容宣称不一致，取兼容解）、amount≤0、
     * buyer 无 UUID、state∉{ORDER,
     * PACKED,SETTLED,两 pending}（合法集=决策核域五态全枚举，R2-fixb 主题五补 SETTLED
     * ——保留态「扫描时清除」语义自洽，缺的是装载承认）——整条拒收+ERROR 留痕；
     * 降级面（不拒收条目）：machinePos/expiry 非精确 TAG_LONG→ERROR+按 0（降级链保持
     * R1-fix E 既定：expiry=0→立即过期走退款腿，amount 已验真&gt;0 买家拿到退款；
     * machinePos=0→B2 联动重试命中错误 BE→机器亡故臂终结——坏档损失可观测闭环），
     * 键缺失=0 不留痕（现状 parity）；machineDim 非串→ERROR+空串降级（经主题 D 维度
     * 终结臂闭环：买家退款照常+条目终结，拒收条目反吞退款故降级）；buyerName 非串→
     * WARN+空串（纯展示面）。longOrZero 本体不动（四账共用面），玩家面精度就地内联。
     */
    static PlayerOrderPayment load(CompoundTag tag) {
        PlayerOrderPayment data = new PlayerOrderPayment();
        CompoundTag all = ShopLedger.compoundOrEmpty(tag, "entries", "order-escrow");
        for (String orderId : all.getAllKeys()) {
            CompoundTag e = ShopLedger.compoundOrEmpty(all, orderId, "order-escrow/" + orderId);
            boolean amountBad = !e.contains("amount", Tag.TAG_INT) || e.getInt("amount") <= 0;
            boolean buyerBad = !e.hasUUID("buyer");
            boolean stateBad = !e.contains("state", Tag.TAG_INT)
                    || !(e.getInt("state") == STATE_ORDER || e.getInt("state") == STATE_PACKED
                    || e.getInt("state") == STATE_SETTLED
                    || e.getInt("state") == STATE_REFUND_FULL_PENDING || e.getInt("state") == STATE_REFUND_HALF_PENDING);
            boolean tipBad = e.contains("tip") && !e.contains("tip", Tag.TAG_INT);
            if (amountBad || buyerBad || stateBad || tipBad) {
                LOGGER.error("[mrb] 托管台账坏档条目拒收（F-7990 口径+R2-fix C 精确判型：不装默认，整条跳过）：orderId={} amount={} tip={} buyerOk={} state={}",
                        orderId, e.get("amount"), e.get("tip"), e.hasUUID("buyer"), e.get("state"));
                continue;
            }
            long machinePos = 0L;
            if (e.contains("machinePos", Tag.TAG_LONG)) {
                machinePos = e.getLong("machinePos");
            } else if (e.contains("machinePos")) {
                LOGGER.error("[mrb] 托管台账 machinePos 非精确 LONG 降级计 0（联动重试命中错误 BE→机器亡故臂终结）：orderId={} raw={}",
                        orderId, e.get("machinePos"));
            }
            long expiry = 0L;
            if (e.contains("expiry", Tag.TAG_LONG)) {
                expiry = e.getLong("expiry");
            } else if (e.contains("expiry")) {
                LOGGER.error("[mrb] 托管台账 expiry 非精确 LONG 降级计 0（立即过期走退款腿，买家退款照常闭环）：orderId={} raw={}",
                        orderId, e.get("expiry"));
            }
            String machineDim = "";
            if (e.contains("machineDim", Tag.TAG_STRING)) {
                machineDim = e.getString("machineDim");
            } else {
                LOGGER.error("[mrb] 托管台账 machineDim 非串降级空串（经退款维度终结臂闭环：买家退款照常+条目终结）：orderId={} raw={}",
                        orderId, e.get("machineDim"));
            }
            String buyerName = "";
            if (e.contains("buyerName", Tag.TAG_STRING)) {
                buyerName = e.getString("buyerName");
            } else {
                LOGGER.warn("[mrb] 托管台账 buyerName 非串降级空串（纯展示面，不拒收条目防吞退款）：orderId={} raw={}",
                        orderId, e.get("buyerName"));
            }
            data.entries.put(orderId, new Entry(
                    e.getInt("amount"),
                    e.getInt("tip"),
                    e.getUUID("buyer"),
                    buyerName,
                    machinePos,
                    machineDim,
                    e.getInt("state"),
                    expiry));
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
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
