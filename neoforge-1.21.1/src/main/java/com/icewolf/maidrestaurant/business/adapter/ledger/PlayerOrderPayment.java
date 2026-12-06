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
 * 契约原样）。店账联动面（R1-fix B2 重划；R2-fix D 拆臂）：扣款=店账本挂账（收益账
 * 三态第一态）；退款=店账本回滚（{@code refundEscrow}）/半退拆分（{@code refundEscrowSplit}）；
 * 店账本不可达不阻断买家退款（R9#11 契约保持）——按成因分臂：区块未载（BE 未亡、
 * 挂账附件仍在）=买家退款照常先行+条目转退款 pending 态，超时扫描逐 tick 重试店账
 * 联动（pending 随存档持久化，重启后续试）；维度不在册（getLevel null，含 machineDim
 * 坏串/空串=永久损坏——与事件腿出口③「维度键失败不入队」同纪律）或区块在载但打单机
 * BE 已亡故（拆机）=账随载体亡 R9#11（载体=机器或维度，同一语义族），店账侧无残留
 * 可清，条目终结不重试。重复 orderId 拒收在 {@link #escrowOrder} 入口（防双扣买家；
 * F-7987 双结算防线在 settle 层不受影响。F-8228 边界注记：跨维铃单撞同 id 在册
 * 条目被本拒收臂拒=幂等防双扣正确行为，仅错挂 not_enough_money 文案——低频行为
 * 面不修，结构改法=键维度前缀化归台账建模事项）。</p>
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
 * 分解。退款各腿（全退/半退）按 amount 计——账面守恒与 V4.1 一致（1.21.1 SavedData
 * API=OTC OtcRuntimeIdState.java:11-40 同形态：Factory+DataFixTypes，read/save 双参
 * HolderLookup.Provider）。</p>
 *
 * <p>V4.1 直迁订正（带病面清偿）：超时/失败移除条目补 {@code setDirty()}——V4.1 tick
 * 移除面无标脏（1.20.1 显式 dirty 语义下移除可复活→重复退款面；R2-fix B：逐条隔离使
 * 标脏时序恒达，该面闭合）；PlayerRefunds 坏 UUID 围栏由静默吞改为 WARN 留痕（错误必须响）；
 * 装载围栏（R1-fix 主题 E；R2-fix C 精确判型收紧）=F-7990 口径与四账同源：坏档条目
 * 整条拒收+ERROR 留痕不装默认，machinePos/expiry 错型降级计 0（损失可观测闭环）。</p>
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
    /** 机器亡故或维度不在册（R2-fix D 语义扩展：账随载体亡 R9#11——载体=机器或维度，店账侧无残留可清——调用方删条目+WARN）；R3-fix 扩：pos==0 哨兵臂（machinePos=0 坏档降级/键缺失且原点区块未载=降级终结链前提不成立）同归本态。 */
    static final int CREDIT_MACHINE_GONE = 1;
    /** 区块未载（BE 未亡、挂账附件仍在——转 pending 待补）。 */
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
     * 过期时刻=纸面 ExpiryTick（店维钟，与 OTC 单过期同源——R2 F-8246 收口，取代 V4.1
     * F-448 主世界钟契约：旧 overworld 基准恰是维度休眠漂移源，店维同源后漂移源消失；
     * 旧存档存量条目 expiry 为 overworld 旧基准=一次性迁移语义，个别旧单过期时刻偏移
     * 一批。写读两端口径统一：写=BellOrderRedirect 直读纸面 ExpiryTick，读=nextAction/
     * canUnpack 按条目维钟比较。
     *
     * @param level     交易发生维度（ buyer 所在维）
     * @param buyer     买家（扣款对象）
     * @param orderId   OTC 订单号（OtcRuntimeIdState 分配，调用方自订单纸 NBT 取）
     * @param amount    扣款总额（含小费）
     * @param tipAmount 小费分解（展示面）
     * @param machine   本单打单机 BE（店账本载体+entry 店坐标源）
     * @param expiryTick 过期时刻（纸面 ExpiryTick 值——店维钟基准，BellOrderRedirect 直读）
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
        if (!ledger.escrowEarnings(orderId, amount)) {
            // F-9090 对称收口（R26 多腿修复：挂账腿返回值捕获）——put-once 拒=店账已有同单
            // 挂账行；买家扣款已发生，原路退回（币守恒 R13）+不建托管 entry+WARN 留痕（响面）
            CoinUtils.giveCoins(buyer, amount);
            LOGGER.warn("[mrb] escrowOrder 挂账腿拒收回退（put-once 同单已有挂账行，买家扣款已退）：orderId={} amount={}",
                    orderId, amount);
            return false;
        }
        machine.setChanged();
        String machineDim = machine.getLevel() != null
                ? machine.getLevel().dimension().location().toString()
                : level.dimension().location().toString();
        if (!escrow.createOrder(orderId, amount, tipAmount, buyer.getUUID(),
                buyer.getName().getString(), machine.getBlockPos().asLong(), machineDim, expiryTick)) {
            // J1/F-8237 回退腿（R26 与上方挂账捕获臂同构对称）：条目未建=「买家已扣+店已挂+
            // 超时扫描不可见」三漏前兆——扣款退+挂账撤两条回退腿缺一不可
            CoinUtils.giveCoins(buyer, amount);
            ledger.refundEscrow(orderId);
            String key = RuntimeState.shopKey(machineDim, machine.getBlockPos().asLong())
                    + "|escrow-create-order-fail";
            if (RuntimeState.get().shouldLog(key, level.getGameTime(), 1200)) {
                LOGGER.warn("[mrb] escrowOrder createOrder 失败回退（扣款已退+挂账已撤）：orderId={} amount={}",
                        orderId, amount);
            }
            return false;
        }
        return true;
    }

    /**
     * 下单：登记一笔冻结资金（V4.1 直迁；orderId 空/金额非正拒入；重复单拒收在 escrowOrder
     * 层）。J1/F-8237 契约收紧 void→boolean：守卫臂拒入=ERROR 响面+false（原静默 no-op
     * 位于扣款+挂账之后——任一守卫漂移即「买家已扣+店已挂+条目未建→超时扫描不可见」
     * 三漏，调用方按 false 落对称回退腿；load 恢复路径直 put 不经本口）。
     */
    public boolean createOrder(String orderId, int amount, int tipAmount, UUID buyerUuid, String buyerName,
                               long machinePos, String machineDim, long expiryTick) {
        if (orderId == null || orderId.isEmpty() || amount <= 0) {
            LOGGER.error("[mrb] createOrder 参数守卫拒入（静默 no-op 变响面——F-8237）：orderId={} amount={}",
                    orderId, amount);
            return false;
        }
        entries.put(orderId, new Entry(amount, tipAmount, buyerUuid, buyerName, machinePos, machineDim,
                STATE_ORDER, expiryTick));
        setDirty();
        return true;
    }

    // ============ 腿 2：打包标记 / 拆包门 / 拆包确认 ============

    /**
     * 打包完成：订单期→已打包（WP6 打包线接线；拆包门与失败半退语义的状态前提；pending 态
     * 判等天然出局）。事件维度门（T1/F-8245 R3-fix）：OTC orderId 按 OtcRuntimeIdState
     * per-level 独立发号，跨维同 id 的他维原生 PACKED 事件与条目 machineDim 不相等=禁翻转
     * 本维托管态（entryInDim 单源判据——R18；半退拆分链错分病灶除根）。
     */
    public void markPacked(String orderId, String eventDim) {
        Entry e = entryInDim(orderId, eventDim);
        if (e != null && e.state == STATE_ORDER) {
            e.state = STATE_PACKED;
            setDirty();
        }
    }

    /**
     * 拆包门（WP5/WP6 拆包拦截接线；T5 形态 B）：记录存在、已打包（pending/SETTLED 态判等
     * 天然出局）+按<b>条目维钟</b>比较过期（server=调用方提供——条目 machineDim 解析维取
     * gameTime，与纸面 ExpiryTick 同源）。维度不在册=true 让位 A3 dim_mismatch 终结臂
     * （调用方 settle 前置 shopLevel==null 拒拆——调用序不变，钉P6f 序面不触）。
     */
    public boolean canUnpack(String orderId, MinecraftServer server) {
        Entry e = entries.get(orderId);
        if (e == null || e.state != STATE_PACKED) {
            return false;
        }
        ServerLevel entryLevel = levelByDim(server, e.machineDim);
        return entryLevel == null || entryLevel.getGameTime() < e.expiryTick;
    }

    /**
     * 「存在+维配」单源判据（T1/F-8241+F-8245 R3-fix——R18：machineDim.equals 表达式
     * 唯一落点，hasEscrowEntry/isActivePackage/markPacked/reportDeliveryFailure
     * 禁复制）：条目在册且其
     * machineDim 与给定维相等；无单/维不符=null。全态（含 pending/SETTLED）——存在性
     * 与维配语义在此单点，活动态语义由消费方叠加。初始化=Entry 构造（createOrder/load）
     * 消费=托管门/三锚抑制/打包标记（状态配对注记）。
     */
    private Entry entryInDim(String orderId, String dim) {
        Entry e = entries.get(orderId);
        return e != null && e.machineDim.equals(dim) ? e : null;
    }

    /**
     * 托管条目全态存在门（T1/F-8241：含 pending——Router COMPLETED 托管门与三锚抑制
     * 消费：pending 条目=买家已退，COMPLETED 再入账=店账双收、原生完成不抑制=已退袋
     * 走完成路径破坏退款闭环；活动两态判别见 {@link #isActivePackage}）。SETTLED/已删/
     * 维不符=false。
     */
    public boolean hasEscrowEntry(String orderId, String dim) {
        return entryInDim(orderId, dim) != null;
    }

    /**
     * 铃单袋活动识别门·袋面维度匹配（A5/F-8228 单源判据——R18 键面单源：袋增补
     * TakeoutBoxBlockEntityMixin/拆包识别 tryUnpackBellPackage 两消费点禁复制表达式）：
     * entryInDim（存在+维配）+活动两态（ORDER/PACKED）。SETTLED/pending/已删/维不符=false
     * （pending=false=袋增补门不再给退款待联动单增补袋；settle 拆包后标记袋残留=防误拆面）。
     * 袋面 dim 源=袋 NBT order_machine.dimension（fork 盖章 BellOrderRedirect+OTC 双入口
     * 盖章三处在案）。hasActiveOrder 已删（R3-fix T1：grep 全包零生产消费+javadoc
     * 「保留给 Router」宣称与实况不符——Router 实际用本方法；删除优于新增）；Router
     * 托管门（B2）与三锚抑制自 R3-fix 改 {@link #hasEscrowEntry} 全态判据。
     */
    public boolean isActivePackage(String orderId, String bagDim) {
        Entry e = entryInDim(orderId, bagDim);
        return e != null && (e.state == STATE_ORDER || e.state == STATE_PACKED);
    }

    /**
     * 托管条目店维读取（A2/F-8228 拆包 emit world 收口前置）：settle 前置读取条目维度
     * 供 {@link #levelByDim} 解析（settle 即删全局条目，删后无出口——拒拆臂必须在
     * settle 前）；无单=null。本主题唯一新增读方法（既有 API 无条目读取出口，
     * hasActiveOrder 只返 boolean 不够用）。
     */
    public String machineDimOf(String orderId) {
        Entry e = entries.get(orderId);
        return e == null ? null : e.machineDim;
    }

    /**
     * 拆包确认收货：移除并返回条目（幂等：已确认/不存在/pending 拒收返回 null——
     * pending 拒收=R2-fix E 布防：结算会吞掉待联动店账 escrow 行=店账孤儿且无日志，
     * ERROR 留痕后拒收；「pending 天然出局」纪律第三终结路径补齐，判断书-R1 §4.4
     * 枚举遗漏清偿。J3/F-8240 文书订正：WP5 拆包接线后唯一生产调用方=
     * BellOrderRedirect.tryUnpackBellPackage；pending 拒收守卫因 canUnpack 状态门
     * 不可达=防御深度，勿当死码删）。店账收益化（挂账转收益）由 OTC
     * COMPLETED 事件→LedgerEventRouter 入口 3 统一驱动——双口幂等互不重复计账
     * （settle 只删托管条目，收益账 settle 有 settled 防双结算闸）。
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

    // ============ 腿 3：送达失败退款（WP6 送包裹腿失败面接线；V4.1 :516-525 直迁）============

    /**
     * 送达失败（非超时，如送餐点被占 / 容器满 / 找不到送餐点）：未打包全退，已打包半退。
     * pending 态拒收（R1-fix B2 幂等守卫——防重复退款）+SETTLED 既有守卫。条目终结由本
     * 方法终态化处删除（主题 A 删除职责上提——doRefund 永不碰 map）。条目维度门=
     * entryInDim 单源（F-8300 API 面/R1 判断书 §T1.c；条目不在本维=按无单拒退零动作
     * ——唯一调用方 WaiterPackTask.actDeliver 维门前置，行为零变化）。
     */
    public static void reportDeliveryFailure(ServerLevel level, String orderId) {
        if (orderId == null || orderId.isEmpty()) {
            return;
        }
        PlayerOrderPayment escrow = get(level.getServer());
        Entry e = escrow.entryInDim(orderId, level.dimension().location().toString());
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
     * 重启后续试）。R3-fix T8/F-8250：买家腿发放=实发数观测（refund 返回 given，
     * given&lt;buyerPart=差额已挂 PlayerRefunds.pending 登录自动补发+节流 WARN——资金
     * 不丢，条目照常终态化，不引入新条目 pending 态）。
     */
    private static void doRefund(MinecraftServer server, PlayerOrderPayment escrow, String orderId, Entry e, boolean full) {
        int buyerPart = full ? e.amount : e.amount / 2;   // 半退向下取整退买家
        int shopPart = e.amount - buyerPart;              // 半退向上取整归店
        int credit = creditLedgerOnRefund(server, orderId, e, full, shopPart);
        if (buyerPart > 0) {
            // T8/F-8250 实发数观测腿（R26 对称收口——失败信号调用方拿得到）：差额已由
            // PlayerRefunds.pending 台账兜住（登录自动补发）=资金不丢；given==0+买家离线=
            // 转待领常态非错误，节流留痕观测（消息面按实发数——禁谎报已退）
            long given = PlayerRefunds.get(server).refund(server, e.buyerUuid, e.buyerName, buyerPart);
            if (given < buyerPart) {
                String key = RuntimeState.shopKey(e.machineDim, e.machinePos) + "|refund-given-short";
                if (RuntimeState.get().shouldLog(key, server.overworld().getGameTime(), 1200)) {
                    LOGGER.warn("[mrb] 退款发放未全额落地（差额/全额已挂 pending 待领台账，登录自动补发）：orderId={} buyer={} 应退={} 实发={}",
                            orderId, e.buyerUuid, buyerPart, given);
                }
            }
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
     * 延续：「挂账随打单机 BE 失亡」仅在载体亡故臂成立）。R3-fix 补 pos==0 哨兵臂
     * （dim 臂后、UNREACHABLE 臂前）：machinePos=0〔坏档降级/键缺失〕且原点区块未载
     * →MACHINE_GONE——pos==0 臂/BE 不在位臂无条件终结，不依赖原点区块已载；边界声明：
     * 机器真实位于原点且其区块未载时本臂提前终结挂账联动——病态可忽略且与坏档降级在
     * pos==0 上不可区分。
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
                LOGGER.warn("[mrb] 订单所属维度已不存在（或存档数据损坏），店账挂账随之作废、不再重试；买家退款不受影响（R9#11）：orderId={} dim={} posLong={}",
                        orderId, e.machineDim, e.machinePos);
            }
            return CREDIT_MACHINE_GONE;
        }
        if (e.machinePos == 0L && !shopLevel.isLoaded(machinePos)) {
            // R3-fix 主题三终结臂：pos==0=坏档降级/键缺失哨兵（createOrder 写入面恒真实
            // pos，0L 仅当机器真实位于世界原点=病态可忽略）——原点区块未载时旧闭环经
            // UNREACHABLE 永续 pending，本臂两分支皆终结（待确认项被修法消掉）；复用
            // MACHINE_GONE 不新增常量（消费面 doRefund/retryPendingCredit 对常量同义）
            String key = RuntimeState.shopKey(e.machineDim, e.machinePos) + "|refund-pos-gone";
            if (RuntimeState.get().shouldLog(key, server.overworld().getGameTime(), 1200)) {
                LOGGER.warn("[mrb] 买家已退款；店账一侧因存档数据异常（机器坐标为 0 且无法定位区块）不再重试，店账可能留少量未冲销挂账：orderId={} dim={}",
                        orderId, e.machineDim);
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
     * 全表扫描零新增结构）：联动成真→true（调用方删）；机器亡故或维度不在册（账随载体
     * 失，店账侧无残留可清）→true（调用方删）；仍不可达→false（节流 WARN 已在
     * creditLedgerOnRefund，待下拍重试）。
     */
    private static boolean retryPendingCredit(MinecraftServer server, String orderId, Entry e) {
        boolean full = e.state == STATE_REFUND_FULL_PENDING;
        int buyerPart = full ? e.amount : e.amount / 2;
        return creditLedgerOnRefund(server, orderId, e, full, e.amount - buyerPart) != CREDIT_UNREACHABLE;
    }

    public static ServerLevel levelByDim(MinecraftServer server, String dim) {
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
     * 待补店账联动）。R2-fix B：循环内业务动作（retryPendingCredit/doRefund）逐条 try/catch
     * 隔离——毒条目留队下拍重试（单条重试而非整循环重试），异常不再逸出 tickShop 面；
     * it.remove() 结构操作保持在 try 之外（单线程单迭代器不可抛=不可达类，走 entryGuard
     * 兜底）。驱动形态=V4.1 forge 主类 onServerTick 直迁为 NeoForge
     * ServerTickEvent.Post——全局台账扫描非核心四职（配对/心跳对账/校对/巡检——WP4'
     * 心跳对账职入钩），不违
     * RestaurantCoreTickMixin 单钩纪律。判定时基=R3-fix T5 条目维钟（entryNow=条目
     * machineDim 解析维 gameTime，与纸面 ExpiryTick 同源——F-8246 收口；维度不在册回落
     * 全局 now→条目大概率已过期→退款臂→creditLedgerOnRefund shopLevel==null→
     * MACHINE_GONE 终结，既有臂承接零新终结态）；节流键时基仍用全局 now（防刷屏语义
     * 不受钟差影响）。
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
            // T5/F-8246：条目维取钟（overworld 全局钟=维度休眠漂移源——「托管先到期退款、
            // OTC 单仍活动」病灶除根；维度不在册回落全局 now→MACHINE_GONE 终结链承接）
            ServerLevel entryLevel = levelByDim(server, e.machineDim);
            long entryNow = entryLevel != null ? entryLevel.getGameTime() : now;
            int action = nextAction(e, entryNow);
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
     * 不落 expiry 臂；钉B2 状态×now 矩阵守面）。R3-fix T5：now 语义=条目所属维钟
     * （调用方 scanExpired 传 entryNow——与纸面 ExpiryTick 同源）。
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
     * 围栏/DoubleTag 100.9→100、state 0.9→0 过围栏】，资金语义必需字段非精确型=外部
     * 改档/损坏信号，拒收/降级留痕不装默认；R3-fix 终裁：拒收清单只留资金语义必需字段
     * amount/state/buyer——tip 纯展示零资金消费者，在档非精确改降级计 0+WARN
     * 〔buyerName 同款；拒收反吞退款路径=验真回归实证〕；package-private static=同包
     * 行为钉直调，SelfCheckV5Wp3 钉E）。拒收面=amount/state 非精确 TAG_INT、amount≤0、
     * buyer 无 UUID、state∉{ORDER,
     * PACKED,两 pending}（合法集与 B2 pending 态强耦合同步）——整条拒收+ERROR 留痕；
     * 降级面（不拒收条目）：tip 非精确 TAG_INT→WARN+计 0（缺键=0 无留痕 parity 不变
     * ——R3-fix 终裁修订：拒收只留资金面，展示面一律降级）；machinePos/expiry 非精确
     * TAG_LONG→ERROR+按 0（降级链保持 R1-fix E 既定：expiry=0→立即过期走退款腿，
     * amount 已验真&gt;0 买家拿到退款；machinePos=0→pos==0 哨兵臂/BE 不在位臂无条件
     * 终结——不依赖原点区块已载，R3-fix 代码终结臂），键缺失=0 不留痕（现状 parity）；
     * machineDim 非串→ERROR+空串降级（经主题 D 维度终结臂闭环：买家退款照常+条目
     * 终结，拒收条目反吞退款故降级）；buyerName 非串→WARN+空串（纯展示面）。longOrZero
     * 本体不动（四账共用面），玩家面精度就地内联。
     */
    static PlayerOrderPayment load(CompoundTag tag, HolderLookup.Provider provider) {
        PlayerOrderPayment data = new PlayerOrderPayment();
        CompoundTag all = ShopLedger.compoundOrEmpty(tag, "entries", "order-escrow");
        for (String orderId : all.getAllKeys()) {
            CompoundTag e = ShopLedger.compoundOrEmpty(all, orderId, "order-escrow/" + orderId);
            boolean amountBad = !e.contains("amount", Tag.TAG_INT) || e.getInt("amount") <= 0;
            boolean buyerBad = !e.hasUUID("buyer");
            boolean stateBad = !e.contains("state", Tag.TAG_INT)
                    || !(e.getInt("state") == STATE_ORDER || e.getInt("state") == STATE_PACKED
                    || e.getInt("state") == STATE_REFUND_FULL_PENDING || e.getInt("state") == STATE_REFUND_HALF_PENDING);
            if (amountBad || buyerBad || stateBad) {
                LOGGER.error("[mrb] 托管台账坏档条目整条拒收（金额/买家/状态字段判型不过，不装默认值——F-7990）：orderId={} amount={} buyerOk={} state={}",
                        orderId, e.get("amount"), e.hasUUID("buyer"), e.get("state"));
                continue;
            }
            long machinePos = 0L;
            if (e.contains("machinePos", Tag.TAG_LONG)) {
                machinePos = e.getLong("machinePos");
            } else if (e.contains("machinePos")) {
                LOGGER.error("[mrb] 托管条目 machinePos 类型异常，按 0 处理（机器坐标缺失会按「机器已亡」终结该条目）：orderId={} raw={}",
                        orderId, e.get("machinePos"));
            }
            long expiry = 0L;
            if (e.contains("expiry", Tag.TAG_LONG)) {
                expiry = e.getLong("expiry");
            } else if (e.contains("expiry")) {
                LOGGER.error("[mrb] 托管条目 expiry 类型异常，按 0 处理（视作立即过期并自动退款，买家退款不受影响）：orderId={} raw={}",
                        orderId, e.get("expiry"));
            }
            String machineDim = "";
            if (e.contains("machineDim", Tag.TAG_STRING)) {
                machineDim = e.getString("machineDim");
            } else {
                LOGGER.error("[mrb] 托管条目 machineDim 类型异常，按空串处理（店账一侧会按「维度不存在」终结条目，买家退款不受影响）：orderId={} raw={}",
                        orderId, e.get("machineDim"));
            }
            String buyerName = "";
            if (e.contains("buyerName", Tag.TAG_STRING)) {
                buyerName = e.getString("buyerName");
            } else {
                LOGGER.warn("[mrb] 托管条目 buyerName 类型异常，按空串处理（仅影响展示；条目照常保留，防止吞掉退款）：orderId={} raw={}",
                        orderId, e.get("buyerName"));
            }
            int tip = 0;
            if (e.contains("tip", Tag.TAG_INT)) {
                tip = e.getInt("tip");
            } else if (e.contains("tip")) {
                LOGGER.warn("[mrb] 托管条目 tip 类型异常，按 0 处理（小费仅展示不涉资金；整条拒收反而会吞掉退款路径——R3-fix 终裁）：orderId={} raw={}",
                        orderId, e.get("tip"));
            }
            data.entries.put(orderId, new Entry(
                    e.getInt("amount"),
                    tip,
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
