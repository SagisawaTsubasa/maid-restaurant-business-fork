package com.icewolf.maidrestaurant.business.domain.ledger;

import com.icewolf.maidrestaurant.business.domain.LineKind;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraftforge.common.util.INBTSerializable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 店务账本载体（V5 WP3 核心——机制 8「账本四账」；V4.1 ShopLedger 直迁瘦身）。
 *
 * <p>持久化载体=OTC 打单机 BE capability（Forge D5 换形——ShopCapabilities.SHOP_LEDGER_CAP
 * 经 AttachCapabilitiesEvent 挂 OrderMachineBlockEntity，Provider 实现
 * ICapabilitySerializable&lt;CompoundTag&gt; 随 BE ForgeData/CapabilityDispatcher 自动持久化
 * 〔mapped 47.4.10 javap -c 实证 saveWithFullMetadata 写 ForgeData 节〕；拆机=账随机器失，拍板 R9#11：托管金无退款腿买家侧损失由
 * 全局托管台账 PlayerOrderPayment 兜底）。附件变更后调用方须打单机 setChanged() 标脏
 * （BE 附件持久化纪律）。</p>
 *
 * <p>四账节（V4.1 五账裁形）：物品账/收益账/客位账/订单属性账。第五节 PlayerOrderTable
 * 随⑤托管链退役不迁（2026-11-26 DS 审查后改判：前置订单铃原生替代玩家托管单链）；
 * shopConfig（洗碗下限）随 WP6 洗碗线回植。领域外访问一律走本类门面——四节实现类包
 * 私有（分层：领域对适配只暴露业务口）。写入口径单一：事件接入三入口+600t 校对共用
 * {@link #applyItemSnapshot} 族。</p>
 */
public final class ShopLedger implements INBTSerializable<CompoundTag> {

    private static final String TAG_ITEMS = "items";
    private static final String TAG_EARNINGS = "earnings";
    private static final String TAG_GUESTS = "guests";
    private static final String TAG_ORDER_ATTRIBUTES = "orderAttributes";

    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/" + ShopLedger.class.getSimpleName());

    // —— NBT 判型围栏共用面（F-7990；四节实现类共用，契约注释见 EarningLedger.deserializeNBT）——

    /**
     * vanilla getLong 对「键存在但非数值」静默返 0——判型不符 ERROR 后按 0 计（损失可观测）。
     * public=消费者扩至 adapter.ledger 两份玩家面 SavedData 装载围栏（R1-fix 主题 E——
     * F-7990 口径单源复用，键面单源仍在本 domain）。
     */
    public static long longOrZero(CompoundTag nbt, String key, String where) {
        if (nbt.contains(key) && !nbt.contains(key, Tag.TAG_ANY_NUMERIC)) {
            LOGGER.error("[mrb] NBT 数值键类型不符按 0 计 where={} key={}（实为 {}）：F-7990 留痕",
                    where, key, nbt.get(key));
            return 0L;
        }
        return nbt.getLong(key);
    }

    /**
     * vanilla getCompound 对「键存在但非 compound」静默返空节——判型不符 ERROR 后按空节计。
     * public=消费者扩至 adapter.ledger 两份玩家面 SavedData 装载围栏（R1-fix 主题 E 同上）。
     */
    public static CompoundTag compoundOrEmpty(CompoundTag nbt, String key, String where) {
        if (nbt.contains(key) && !nbt.contains(key, Tag.TAG_COMPOUND)) {
            LOGGER.error("[mrb] NBT 节键类型不符按空节计 where={} key={}（实为 {}）：F-7990 留痕",
                    where, key, nbt.get(key));
            return new CompoundTag();
        }
        return nbt.getCompound(key);
    }

    /**
     * vanilla getBoolean 对非数值型键（String/List/Compound）静默返 false——判型不符 ERROR
     * 后按默认值计（坏档禁用/失绑可观测）。T2（F-9221——F-7990 家族第三成员：long/compound
     * 之外补布尔面）。验真订正 1.20.1 语义：getBoolean=TAG_ANY_NUMERIC 宽容（数值型错型被
     * 正确接受照 vanilla），仅拦非数值型；键缺=def（与裸 contains 三元读法缺键回默认同值）。
     * public=消费者扩至 adapter.block ScheduleBoardBlockEntity.load 九点布尔围栏（键面单源
     * 仍在本 domain，R1-fix 主题 E 同款扩面注记）。
     */
    public static boolean boolOr(CompoundTag nbt, String key, boolean def, String where) {
        if (!nbt.contains(key)) {
            return def;
        }
        if (!nbt.contains(key, Tag.TAG_ANY_NUMERIC)) {
            LOGGER.error("[mrb] NBT 布尔键类型不符按默认值计 where={} key={}（实为 {}）：F-7990 留痕",
                    where, key, nbt.get(key));
            return def;
        }
        return nbt.getBoolean(key);
    }

    /**
     * vanilla getInt 对非数值型键（String/List/Compound）静默返 0——0 若在钳位合法值域内
     * 则「raw==clamped」无 WARN 可辨，坏档静默落合法值（R2-fix F-9235——boolOr 同款语义，
     * F-7990 家族第四成员）。键缺=def。
     */
    public static int intOr(CompoundTag nbt, String key, int def, String where) {
        if (!nbt.contains(key)) {
            return def;
        }
        if (!nbt.contains(key, Tag.TAG_ANY_NUMERIC)) {
            LOGGER.error("[mrb] NBT 整数键类型不符按默认值计 where={} key={}（实为 {}）：F-7990 留痕",
                    where, key, nbt.get(key));
            return def;
        }
        return nbt.getInt(key);
    }

    /**
     * F-7993：浮点存数经 getAsLong 截断（如 100.9→100）零痕迹——读取前 ERROR 留痕暴露
     * 精度损失。public static（R2-fixb 主题九共用化：原 EarningLedger 私有副本迁出，
     * 净删一份副本；消费者=EarningLedger 三调用点+ItemLedger 计数循环+adapter.compat.otc
     * 外方纸面读面〔WP4-R2-fix 主题 E：OTC FoodList 外方格式无权裁定上游写型，响而不拒〕）。
     */
    public static void warnFloatTruncation(CompoundTag nbt, String key, String where) {
        if (nbt.contains(key, Tag.TAG_FLOAT) || nbt.contains(key, Tag.TAG_DOUBLE)) {
            LOGGER.error("[mrb] NBT 数值键为浮点将被截断读取 where={} key={}（实为 {}）：F-7993 留痕",
                    where, key, nbt.get(key));
        }
    }

    /**
     * 完单结果（F-7982）：资金三态+纯清账态——「同单双结算拒」与「本来就没钱」在调用方
     * 可区分，DOUBLE_SETTLE_REJECTED 由 Router 打 orderId 节流 WARN。
     */
    public enum OrderResult {
        /** 完单转账成真（挂账转收益）——必标脏。 */
        SETTLED,
        /** 无资金动作但清了账/客位——标脏。 */
        CLEANED_ONLY,
        /** 无资金无清账（原生单首见完单/全空）——不标脏。 */
        NO_MONEY,
        /** 同单双结算拒（OTC 重复 emit 绊线）——调用方 orderId 节流 WARN。 */
        DOUBLE_SETTLE_REJECTED
    }

    /**
     * 完单结果+清账事实（F-7985）：DOUBLE_SETTLE_REJECTED 分支也可能已清属性/客位
     * （两清账以非短路或保证都执行）——调用方（Router）对「结果 SETTLED/CLEANED_ONLY
     * 或（DOUBLE 且 cleaned）」统一补 setChanged，防「清账已发生不落盘」的复活型脏数据。
     */
    public record OrderCompletion(OrderResult result, boolean cleaned) {
    }

    private final ItemLedger items = new ItemLedger();
    private final EarningLedger earnings = new EarningLedger();
    private final GuestLedger guests = new GuestLedger();
    private final OrderAttributeTable orderAttributes = new OrderAttributeTable();

    // —— 物品账门面（事件接入/600t 校对统一写口）——

    /** 容器快照入账：返回账面是否变化（调用方据此标脏打单机与记审计日志）。 */
    public boolean applyItemSnapshot(long posLong, String kind, Map<String, Integer> counts) {
        return items.applySnapshot(posLong, kind, counts);
    }

    /** 移除消失容器：返回账面是否变化。 */
    public boolean removeItemContainer(long posLong) {
        return items.remove(posLong);
    }

    /** 在册容器 posLong 活视图（单线程 tick 内消费；迭代删除须先拷贝）。 */
    public Set<Long> itemContainerPositions() {
        return items.positions();
    }

    /** 在册容器数（圈末报告/自检用）。 */
    public int itemContainerCount() {
        return items.size();
    }

    /** 指定 kind 容器位集（V4.1 直迁形；现役消费=OTC 捕获/重投/夹区扫描 COUNTERTOP 读面
     * ——precook 冰箱位集消费面已随 2026-12-08 丙换源退役）。 */
    public List<Long> positionsOfKind(String kind) {
        return items.positionsOfKind(kind);
    }

    // —— 收益账门面 ——

    /** 流水粒度开关装配（组合根构造期经此注入 adapter 配置供给器——domain 禁依赖 adapter）。 */
    public static void installFlowDetail(java.util.function.BooleanSupplier supplier) {
        EarningLedger.installFlowDetail(supplier);
    }

    /** 挂账入账（WP3 PlayerOrderPayment 下单扣款腿；WP5 铃单改道接线）。 */
    public boolean escrowEarnings(String orderId, long amount) {
        return earnings.escrow(orderId, amount);
    }

    /** 收款领取（WP5 打单机收款栏接线；超领拒见返回 false）。 */
    public boolean collectEarnings(long amount) {
        return earnings.collect(amount);
    }

    /** 当前可领余额（已收益−已领取）。 */
    public long availableEarnings() {
        return earnings.available();
    }

    /**
     * 直记收益（WP5：堂食送桌/外卖到账/OTC 三截断点——无 escrow 管道的收益直达；
     * 订单级幂等表防同单双记）。false=被拒（幂等表/值域）——按 outcome 分级留痕
     * （WP5-R1 判断书 T5：DUPLICATE_REJECTED=设计内幂等闸 DEBUG〔escrow 在途表拒=铃单
     * 拆包每单必现，F-7989「设计内路径禁占异常信号通道」；可查性不丢=flow 流水面既有
     * appendFlow〕；INVALID=参数异常 WARN 维持）。
     */
    public boolean recordOrderIncome(String orderId, long amount, String source) {
        EarningLedger.IncomeOutcome outcome = earnings.recordOrderIncome(orderId, amount, source);
        if (outcome == EarningLedger.IncomeOutcome.RECORDED) {
            return true;
        }
        if (outcome == EarningLedger.IncomeOutcome.DUPLICATE_REJECTED) {
            LOGGER.debug("[mrb] 直记收益幂等拒（设计内在途闸）：orderId={} amount={} source={}",
                    orderId, amount, source);
            return false;
        }
        LOGGER.warn("[mrb] 直记收益被拒（{}）：orderId={} amount={} source={}", outcome, orderId, amount, source);
        return false;
    }

    /** 挂账回滚退款（超时/取消全额回滚；离线不自动退 R4#7=调用方先验在线）。返回退款额；0=无条目（双退款拒/空挂账）。 */
    public long refundEscrow(String orderId) {
        return earnings.refund(orderId);
    }

    /**
     * 半退拆分（WP3 PlayerOrderPayment 已打包失败/超时腿）：店份额转收益，返回买家
     * 可退额；-1=无条目（幂等二拆拒，R2-fixb 主题四①哨兵）；0=合法结果（店份额全收/
     * 买家 0）。语义见 {@link EarningLedger#refundSplit}。
     */
    public long refundEscrowSplit(String orderId, long shopPartEarned) {
        return earnings.refundSplit(orderId, shopPartEarned);
    }

    // —— 客位账门面 ——

    /** 顾客到场入账（ACCEPTED 堂食单；Router 入口 3 接线）。 */
    public void guestArrive(String orderId, String customerName) {
        guests.arrive(orderId, customerName);
    }

    /** 顾客离场清账：返回是否实际移除。 */
    public boolean guestDepart(String orderId) {
        return guests.depart(orderId);
    }

    // —— 订单属性门面 ——

    /**
     * 责任职业只写一次（写入面挂后续批次——F-9222 deferred 登记：WP4 捕获建纸/WP6 行为任务
     * 接线未落=第四账生产零写读死账面如实化；接线属功能新增归设计裁量，数据面就绪件无害）。
     * 值域校验（R1 #5）：仅收 {@link LineKind.Job} 非空 wireName（chef/waiter 字面量唯一源
     * 在 domain）——值域外（含 null/UID 误写）拒入并 WARN 留痕，防下游处置面静默不推线。
     * 判据单源=R2-fixb 主题九 {@link LineKind.Job#isJobWire}（写面/装载面两消费点同判，
     * R18 判据复制防）。
     */
    public boolean writeOrderAttribute(String orderId, String job) {
        if (!LineKind.Job.isJobWire(job)) {
            LOGGER.warn("[mrb] 订单责任职业值域外拒写（LineKind.Job 单源值域，R1 #5）：orderId={} job={}",
                    orderId, job);
            return false;
        }
        return orderAttributes.writeOnce(orderId, job);
    }

    /** 订单责任职业读面（过期处置线职业过滤消费——未写/已清返回 null）。 */
    @Nullable
    public String orderJobOf(String orderId) {
        return orderAttributes.jobOf(orderId);
    }

    // —— 订单终结统一口（生命周期 COMPLETED/EXPIRED 随单清账）——

    /** 完单：托管转收益+属性/客位随单清账（F-7985 返回结果+清账事实；两清账以非短路或保证都执行）。 */
    public OrderCompletion onOrderCompleted(String orderId) {
        EarningLedger.SettleOutcome money = earnings.settle(orderId);
        boolean cleaned = orderAttributes.remove(orderId) | guests.depart(orderId);
        return switch (money) {
            case SETTLED -> new OrderCompletion(OrderResult.SETTLED, cleaned);
            case DOUBLE_SETTLE_REJECTED -> new OrderCompletion(OrderResult.DOUBLE_SETTLE_REJECTED, cleaned);
            case NO_MONEY -> new OrderCompletion(cleaned ? OrderResult.CLEANED_ONLY : OrderResult.NO_MONEY, cleaned);
        };
    }

    /** 过期：属性/客位随单清账；挂账不动（买家退款权威=PlayerOrderPayment 托管台账扫描，店账退款裁决随退款腿走）。 */
    public boolean onOrderExpired(String orderId) {
        boolean attributeCleared = orderAttributes.remove(orderId);
        boolean guestLeft = guests.depart(orderId);
        return attributeCleared || guestLeft;
    }

    @Override
    public CompoundTag serializeNBT() {
        CompoundTag root = new CompoundTag();
        root.put(TAG_ITEMS, items.serializeNBT());
        root.put(TAG_EARNINGS, earnings.serializeNBT());
        root.put(TAG_GUESTS, guests.serializeNBT());
        root.put(TAG_ORDER_ATTRIBUTES, orderAttributes.serializeNBT());
        return root;
    }

    /** 分节判型（F-7990，口径见 EarningLedger.deserializeNBT 注）：节键错型原生会静默返空节丢整节。 */
    @Override
    public void deserializeNBT(CompoundTag nbt) {
        items.deserializeNBT(compoundOrEmpty(nbt, TAG_ITEMS, "items"));
        earnings.deserializeNBT(compoundOrEmpty(nbt, TAG_EARNINGS, "earnings"));
        guests.deserializeNBT(compoundOrEmpty(nbt, TAG_GUESTS, "guests"));
        orderAttributes.deserializeNBT(compoundOrEmpty(nbt, TAG_ORDER_ATTRIBUTES, "orderAttributes"));
    }

    /**
     * 纯逻辑自检——生产面（R1-fix 主题 C：R22 拆分后本方法只含<b>正向</b>不变量断言，
     * ServerStarted 自检面只跑本方法；负向注入探针已拆出
     * {@link #selfCheckNegativeProbes}——禁在生产自检面挂坏档/值域外注入探针，否则每启
     * 固定假警淹没运维信号）。构造一次性草稿账演练守恒，不触碰真账；返回违规清单，
     * 空=PASS。守卫面=同单双结算拒/超领拒/属性只写一次/客位往返/快照差值往返/淘汰钉/
     * NBT 正往返/半退拆分/WP5 收益面恒等式（Forge 线无参——1.20.1 INBTSerializable 无 provider 参，四节实现零 registryAccess 依赖；
     * Neo 对拍形态=单 provider 参，R10 对拍差异登记）。
     */
    public static List<String> selfCheck() {
        List<String> violations = new ArrayList<>();

        // 订单属性：只写一次/幂等/后写不覆盖
        ShopLedger scratch = new ShopLedger();
        if (!scratch.writeOrderAttribute("selfcheck-o1", "chef")) {
            violations.add("attr:首写被拒");
        }
        if (!scratch.writeOrderAttribute("selfcheck-o1", "chef")) {
            violations.add("attr:同值幂等被拒");
        }
        if (scratch.writeOrderAttribute("selfcheck-o1", "waiter")) {
            violations.add("attr:异值后写未拒（后写不覆盖失守）");
        }
        if (!scratch.onOrderExpired("selfcheck-o1")) {
            violations.add("attr:随单清账未生效");
        }

        // 收益三分录态：挂账→完单转收益→同单双结算拒→超领拒→领取守恒
        if (!scratch.escrowEarnings("selfcheck-o2", 100L)) {
            violations.add("earn:挂账被拒");
        }
        if (scratch.onOrderCompleted("selfcheck-o2").result() != OrderResult.SETTLED) {
            violations.add("earn:完单转收益未生效");
        }
        if (scratch.onOrderCompleted("selfcheck-o2").result() != OrderResult.DOUBLE_SETTLE_REJECTED) {
            violations.add("earn:同单双结算未拒");
        }
        if (scratch.availableEarnings() != 100L) {
            violations.add("earn:可领余额≠挂账额（" + scratch.availableEarnings() + "）");
        }
        if (scratch.collectEarnings(101L)) {
            violations.add("earn:超领未拒");
        }
        if (!scratch.collectEarnings(40L) || scratch.availableEarnings() != 60L) {
            violations.add("earn:合法领取/余额扣减异常");
        }

        // 防双结算判序钉（F-7987 资金守恒）：挂账→结算→重复 emit 再挂账→再结算=DOUBLE 不二次加钱
        if (!scratch.escrowEarnings("selfcheck-dbl", 50L)) {
            violations.add("earn:判序钉挂账被拒");
        }
        if (scratch.onOrderCompleted("selfcheck-dbl").result() != OrderResult.SETTLED
                || scratch.availableEarnings() != 110L) {
            violations.add("earn:判序钉首次结算/余额异常（available=" + scratch.availableEarnings() + "）");
        }
        if (!scratch.escrowEarnings("selfcheck-dbl", 50L)) {
            violations.add("earn:判序钉重复挂账被拒");
        }
        if (scratch.onOrderCompleted("selfcheck-dbl").result() != OrderResult.DOUBLE_SETTLE_REJECTED
                || scratch.availableEarnings() != 110L) {
            violations.add("earn:重复挂账后再结算未拒或二次加钱（available=" + scratch.availableEarnings() + "）");
        }

        // 客位账：往返+幂等
        scratch.guestArrive("selfcheck-o3", "Alice");
        scratch.guestArrive("selfcheck-o3", "Alice");
        if (!scratch.onOrderExpired("selfcheck-o3")) {
            violations.add("guest:离场清账未生效");
        }
        if (scratch.guestDepart("selfcheck-o3")) {
            violations.add("guest:二次离场非幂等");
        }

        // 物品账：快照差值往返+删除
        Map<String, Integer> counts = new LinkedHashMap<>();
        counts.put("minecraft:stone", 3);
        counts.put("@papers", 2);
        if (!scratch.applyItemSnapshot(1L, "otc.shelf", counts)) {
            violations.add("items:首记未报变化");
        }
        if (scratch.applyItemSnapshot(1L, "otc.shelf", counts)) {
            violations.add("items:同快照重报变化（差值口径失守）");
        }
        counts.put("minecraft:stone", 5);
        if (!scratch.applyItemSnapshot(1L, "otc.shelf", counts) || scratch.itemContainerCount() != 1) {
            violations.add("items:差值更新/在册计数异常");
        }
        if (!scratch.removeItemContainer(1L) || scratch.itemContainerCount() != 0) {
            violations.add("items:移除未生效");
        }

        // settled 上限淘汰钉（F-7981 行为钉）：最老淘汰后重放=NO_MONEY 空转；最新仍在册=双结算拒
        for (int i = 0; i < 4100; i++) {
            if (!scratch.escrowEarnings("selfcheck-evict-" + i, 1L)) {
                violations.add("earn:淘汰钉挂账被拒@" + i);
                break;
            }
            scratch.onOrderCompleted("selfcheck-evict-" + i);
        }
        if (scratch.onOrderCompleted("selfcheck-evict-0").result() != OrderResult.NO_MONEY) {
            violations.add("earn:最老已结算单未按上限淘汰（重放仍被拒）");
        }
        if (scratch.onOrderCompleted("selfcheck-evict-4099").result() != OrderResult.DOUBLE_SETTLE_REJECTED) {
            violations.add("earn:最新已结算单被误淘汰");
        }
        // 淘汰钉资金守恒断言（F-7989/F-7999 算式订正）：100+50−40+4100×1L=4210
        if (scratch.availableEarnings() != 4210L) {
            violations.add("earn:淘汰钉资金守恒失守（available=" + scratch.availableEarnings() + "≠4210）");
        }
        // F-8179 incomeRecorded 淘汰钉（镜像 settled 钉）：最老已出窗口=重放首记成真（RECORDED）；
        // 最新仍在册=同单二记拒（DUPLICATE_REJECTED）。生产开关开态下本段会追加 4100 条流水
        // （FLOW_MAX=1024 有界丢最老，scratch 侧无 flowCount 断言牵连）。
        for (int i = 0; i < 4100; i++) {
            if (scratch.earnings.recordOrderIncome("inc-evict-" + i, 1L, "dine")
                    != EarningLedger.IncomeOutcome.RECORDED) {
                violations.add("earn:直记淘汰钉首记被拒@" + i);
                break;
            }
        }
        if (scratch.earnings.recordOrderIncome("inc-evict-0", 1L, "dine")
                != EarningLedger.IncomeOutcome.RECORDED) {
            violations.add("earn:直记幂等表最老未按上限淘汰（重放首记仍被拒，F-8179）");
        }
        if (scratch.earnings.recordOrderIncome("inc-evict-4099", 1L, "dine")
                != EarningLedger.IncomeOutcome.DUPLICATE_REJECTED) {
            violations.add("earn:直记幂等表最新被误淘汰（F-8179）");
        }

        // NBT 往返钉（F-7983/F-7986/F-7991——probe 账本真值断言）：scratch 在序列化点物品/
        // 客位/属性节已空、挂账节余 selfcheck-dbl 的 50（DOUBLE 拒后保留，F-7987 判序钉）——
        // 空/单态节对它做相对断言区分力弱，改用独立 probe 账本：序列化前四节各留真值，
        // 往返后逐节断言（键错/类型错/丢节/丢值即红）。
        ShopLedger probe = new ShopLedger();
        Map<String, Integer> probeCounts = new LinkedHashMap<>();
        probeCounts.put("minecraft:stone", 2);
        probe.applyItemSnapshot(7L, "otc.shelf", probeCounts);
        probe.guestArrive("selfcheck-nbt", "Bob");
        probe.writeOrderAttribute("selfcheck-nbt", "chef");
        probe.escrowEarnings("selfcheck-nbt", 250L);
        CompoundTag probeNbt = probe.serializeNBT();
        ShopLedger probeAgain = new ShopLedger();
        probeAgain.deserializeNBT(probeNbt);
        if (probeAgain.itemContainerCount() != probe.itemContainerCount()) {
            violations.add("nbt:物品节往返漂移（" + probeAgain.itemContainerCount()
                    + "≠" + probe.itemContainerCount() + "）");
        }
        if (probeAgain.applyItemSnapshot(7L, "otc.shelf", probeCounts)) {
            violations.add("nbt:物品节往返漂移（counts/kind 丢失——同快照重放报变化）"); // F-7991①：在册数之外的条目真值钉
        }
        if (probeAgain.writeOrderAttribute("selfcheck-nbt", "waiter")) {
            violations.add("nbt:订单属性节往返漂移（条目丢失致异值后写未被拒）");
        }
        if (!probeAgain.writeOrderAttribute("selfcheck-nbt", "chef")) {
            violations.add("nbt:订单属性节值漂移（期望 chef——同值幂等写被拒=值非 chef）"); // F-7991④
        }
        if (!probeAgain.guestDepart("selfcheck-nbt")) {
            violations.add("nbt:客位节往返漂移（在场客丢失）");
        }
        ShopLedger.OrderCompletion done = probeAgain.onOrderCompleted("selfcheck-nbt");
        if (done.result() != OrderResult.SETTLED
                || probeAgain.availableEarnings() != 250L) {
            violations.add("nbt:挂账节往返漂移（结算未成真或余额≠挂账额：available="
                    + probeAgain.availableEarnings() + "）");
        }
        if (!done.cleaned()) {
            violations.add("nbt:完单 cleaned 事实丢失（属性/客位未清）"); // F-7991②a
        }
        // F-7991③：无挂账有客位=纯清账态（CLEANED_ONLY 映射+Router 补标脏分支的回归保护）
        ShopLedger cleanOnly = new ShopLedger();
        cleanOnly.guestArrive("selfcheck-clean", "Cara");
        if (cleanOnly.onOrderCompleted("selfcheck-clean").result() != OrderResult.CLEANED_ONLY) {
            violations.add("earn:纯清账态映射失守（CLEANED_ONLY）");
        }
        // F-7991②b：cleaned 不得恒真——空账本完单无清账事实
        if (new ShopLedger().onOrderCompleted("selfcheck-none").cleaned()) {
            violations.add("nbt:cleaned 恒真（无清账也报 true）");
        }

        // 收益节真值往返（scratch 侧）：settled 登记与总额在序列化点非空，此两断言仍有区分力
        CompoundTag nbt = scratch.serializeNBT();
        ShopLedger again = new ShopLedger();
        again.deserializeNBT(nbt);
        if (again.availableEarnings() != scratch.availableEarnings()) {
            violations.add("nbt:收益节往返漂移（available=" + again.availableEarnings()
                    + "≠" + scratch.availableEarnings() + "）");
        }
        if (again.onOrderCompleted("selfcheck-evict-4099").result() != OrderResult.DOUBLE_SETTLE_REJECTED) {
            violations.add("nbt:已结算登记漂移（双结算拒失守）");
        }

        // F-7997 settled 跨重启淘汰序钉：round-trip 后触发一次淘汰（4096→4097），最老保留者
        // evict-4 必须先出、evict-5 仍在保护窗（反向序列化变异即红）
        if (!again.escrowEarnings("selfcheck-post-rt", 1L)
                || again.onOrderCompleted("selfcheck-post-rt").result() != OrderResult.SETTLED) {
            violations.add("earn:跨重启淘汰序钉挂账/结算被拒");
        }
        if (again.onOrderCompleted("selfcheck-evict-4").result() != OrderResult.NO_MONEY) {
            violations.add("earn:跨重启淘汰序失守（最老保留者 evict-4 未先出）");
        }
        if (again.onOrderCompleted("selfcheck-evict-5").result() != OrderResult.DOUBLE_SETTLE_REJECTED) {
            violations.add("earn:跨重启淘汰序失守（evict-5 被误淘汰）");
        }

        // WP3 半退拆分钉（refundSplit——乙方案已打包失败/超时腿）：拆分守恒+幂等+墓碑
        //（越界收敛臂=R22 假警消解已挪 selfCheckNegativeProbes——WP5 随批挪钉，见彼处）
        ShopLedger rs = new ShopLedger();
        if (!rs.escrowEarnings("wp3-rs", 50L)) {
            violations.add("earn:半退钉挂账被拒");
        }
        long buyerPart = rs.refundEscrowSplit("wp3-rs", 20L);
        if (buyerPart != 30L || rs.availableEarnings() != 20L) {
            violations.add("earn:半退拆分守恒失守（buyer=" + buyerPart + " available="
                    + rs.availableEarnings() + "≠20）");
        }
        if (rs.refundEscrowSplit("wp3-rs", 1L) != -1L) {
            violations.add("earn:半退二拆未拒（幂等/R13 守恒——R2-fixb 主题四 -1 哨兵口径）");
        }
        if (rs.earnings.recordOrderIncome("wp3-rs", 5L, "otc") != EarningLedger.IncomeOutcome.DUPLICATE_REJECTED) {
            violations.add("earn:半退后同单直记未拒（退款墓碑失守，F-8162 同族）");
        }
        rs.escrowEarnings("wp3-rs3", 8L);
        if (rs.refundEscrowSplit("wp3-rs3", 0L) != 8L || rs.availableEarnings() != 20L) {
            violations.add("earn:零店份额半退退化非全额退款（buyer/available 漂移，expected 8/20）");
        }
        if (rs.earnings.recordOrderIncome("wp3-rs3", 2L, "otc") != EarningLedger.IncomeOutcome.DUPLICATE_REJECTED) {
            violations.add("earn:零店份额半退后同单直记未拒（墓碑失守，F-8162——shopPart=0 时唯一守卫）");
        }

        // —— WP5 收益面（判据③⑥⑦⑩+收款对账恒等式——独立 ledger 钉，不动上方 scratch 累积断言）——
        // 判据③ 直记收益订单级幂等表：首记→同单二记拒→已结算单拒→挂账在途单拒→参数无效拒
        ShopLedger earn = new ShopLedger();
        if (earn.earnings.recordOrderIncome("wp5-inc", 30L, "dine") != EarningLedger.IncomeOutcome.RECORDED) {
            violations.add("earn:直记收益首记被拒（判据③）");
        }
        if (earn.earnings.recordOrderIncome("wp5-inc", 30L, "dine") != EarningLedger.IncomeOutcome.DUPLICATE_REJECTED) {
            violations.add("earn:同单二记直记未拒（订单级幂等表失守，判据③）");
        }
        if (earn.earnings.recordOrderIncome("wp5-bad", 0L, "dine") != EarningLedger.IncomeOutcome.INVALID
                || earn.earnings.recordOrderIncome(null, 5L, "dine") != EarningLedger.IncomeOutcome.INVALID) {
            violations.add("earn:无效参数直记未拒（空单号/非正额，判据③）");
        }
        if (!earn.escrowEarnings("wp5-esc", 7L) || earn.onOrderCompleted("wp5-esc").result() != OrderResult.SETTLED) {
            violations.add("earn:幂等钉挂账/结算未成真");
        }
        if (earn.earnings.recordOrderIncome("wp5-esc", 5L, "otc") != EarningLedger.IncomeOutcome.DUPLICATE_REJECTED) {
            violations.add("earn:已结算单直记未拒（双管道并行信号，判据③）");
        }
        if (!earn.escrowEarnings("wp5-esc-live", 2L)
                || earn.earnings.recordOrderIncome("wp5-esc-live", 5L, "otc") != EarningLedger.IncomeOutcome.DUPLICATE_REJECTED) {
            violations.add("earn:挂账在途单直记未拒（资金恒走 escrow 管道——直记面达即双管道，判据③）");
        }
        // 收款对账恒等式（验证门②）：记收=可领=30+7；超领拒后累计量不变；领全后可领=0
        if (earn.availableEarnings() != 37L || earn.earnings.earnedTotalRaw() != 37L) {
            violations.add("earn:记收≠可领（恒等式失守：available=" + earn.availableEarnings()
                    + " earnedRaw=" + earn.earnings.earnedTotalRaw() + "≠37）");
        }
        if (earn.collectEarnings(38L)) {
            violations.add("earn:超领未拒（判据③）");
        }
        if (earn.availableEarnings() != 37L) {
            violations.add("earn:超领拒后累计量漂移（available=" + earn.availableEarnings() + "≠37）");
        }
        if (!earn.collectEarnings(37L) || earn.availableEarnings() != 0L
                || earn.earnings.collectedTotalRaw() != 37L) {
            violations.add("earn:全额领取/清零异常（记收=领取恒等式）");
        }
        // 判据⑥ long 量纲：大额（>Integer.MAX_VALUE）域内累计/领取不截断（拆币分块面在适配层——域内 long 全程禁 int 强转）
        ShopLedger big = new ShopLedger();
        big.earnings.recordOrderIncome("wp5-big", 5_000_000_000L, "delivery");
        if (!big.collectEarnings(5_000_000_000L) || big.availableEarnings() != 0L
                || big.earnings.collectedTotalRaw() != 5_000_000_000L) {
            violations.add("earn:long 量纲大额累计截断（collectedTotal=" + big.earnings.collectedTotalRaw() + "）");
        }
        // 退款：首退全额+二退 0（双退款拒 R13）+退款不动收益面
        ShopLedger rf = new ShopLedger();
        rf.escrowEarnings("wp5-rf", 25L);
        if (rf.refundEscrow("wp5-rf") != 25L || rf.availableEarnings() != 0L) {
            violations.add("earn:首退非全额/退款污染收益面");
        }
        if (rf.refundEscrow("wp5-rf") != 0L) {
            violations.add("earn:双退款未拒（R13 守恒）");
        }
        // F-8162 退款墓碑钉：退款后同单直记必拒
        if (rf.earnings.recordOrderIncome("wp5-rf", 5L, "otc") != EarningLedger.IncomeOutcome.DUPLICATE_REJECTED) {
            violations.add("earn:退款后同单直记未拒（退款墓碑失守，F-8162）");
        }
        // 判据⑩ 往返钉：保存→超时结算（退款）→再保存→重载不二次结算
        ShopLedger rt = new ShopLedger();
        rt.escrowEarnings("wp5-rt", 40L);
        rt.escrowEarnings("wp5-rt-keep", 9L);
        rt.serializeNBT(); // 保存
        if (rt.refundEscrow("wp5-rt") != 40L) {
            violations.add("earn:往返钉退款未成真");
        }
        CompoundTag rtSave2 = rt.serializeNBT(); // 再保存
        ShopLedger rtLoad = new ShopLedger();
        rtLoad.deserializeNBT(rtSave2); // 重载
        if (rtLoad.refundEscrow("wp5-rt") != 0L) {
            violations.add("earn:重载后二次退款未拒（保存→超时结算→再保存→重载往返钉，判据⑩）");
        }
        long rtKeep = rtLoad.refundEscrow("wp5-rt-keep"); // F-8166：断言分支先存值——二次调用有副作用且必返 0
        if (rtKeep != 9L) {
            violations.add("earn:往返钉留存挂账漂移（应 9，实为 " + rtKeep + "）");
        }
        // 直记幂等跨重载（判据⑩同族：incomeRecorded 持久化——重载后同单再直记必拒）
        ShopLedger rt2 = new ShopLedger();
        rt2.earnings.recordOrderIncome("wp5-rt2", 11L, "otc");
        ShopLedger rt2Load = new ShopLedger();
        rt2Load.deserializeNBT(rt2.serializeNBT());
        if (rt2Load.earnings.recordOrderIncome("wp5-rt2", 11L, "otc") != EarningLedger.IncomeOutcome.DUPLICATE_REJECTED
                || rt2Load.availableEarnings() != 11L) {
            violations.add("earn:直记幂等表跨重载漂移（同单可二记，判据⑩）");
        }
        // 判据⑦ 粒度开关：原始量断言+开关复原 finally+复原后断言
        java.util.function.BooleanSupplier prevSwitch = EarningLedger.swapFlowDetailForTest(() -> true);
        boolean prodSwitchWasOn; // F-8159：生产开关实际值（finally 复原后读取）
        try {
            ShopLedger flow = new ShopLedger();
            flow.earnings.recordOrderIncome("wp5-fl", 5L, "delivery");
            flow.escrowEarnings("wp5-fl-e", 6L);
            flow.onOrderCompleted("wp5-fl-e");
            flow.escrowEarnings("wp5-fl-r", 3L);
            flow.refundEscrow("wp5-fl-r");
            flow.collectEarnings(11L);
            if (flow.earnings.flowCount() != 4) {
                violations.add("earn:流水条数异常（开态四写面全记，实为 " + flow.earnings.flowCount() + "）");
            }
            java.util.List<EarningLedger.FlowEntry> flowSnapshot = flow.earnings.flowsSnapshot();
            if (flowSnapshot.size() == 4 && (!"delivery".equals(flowSnapshot.get(0).source())
                    || flowSnapshot.get(0).amount() != 5L
                    || !"player".equals(flowSnapshot.get(1).source()) || flowSnapshot.get(1).amount() != 6L
                    || !"refund".equals(flowSnapshot.get(2).source()) || flowSnapshot.get(2).amount() != 3L
                    || !"collect".equals(flowSnapshot.get(3).source()) || flowSnapshot.get(3).amount() != 11L)) {
                violations.add("earn:流水来源标签/金额错序（原始量断言，判据⑦）");
            }
            ShopLedger flowLoad = new ShopLedger();
            flowLoad.deserializeNBT(flow.serializeNBT());
            if (flowLoad.earnings.flowCount() != 4) {
                violations.add("earn:流水 NBT 往返漂移（开态持久化）");
            }
        } finally {
            EarningLedger.swapFlowDetailForTest(prevSwitch); // F-8175：复原先于读取
            prodSwitchWasOn = prevSwitch.getAsBoolean(); // F-8159：生产开关实际值
        }
        // 复原后断言（F-8159：按生产开关实际值判）
        ShopLedger flowOff = new ShopLedger();
        flowOff.earnings.recordOrderIncome("wp5-fl-off", 5L, "dine");
        if (flowOff.earnings.flowCount() != (prodSwitchWasOn ? 1 : 0)) {
            violations.add("earn:粒度开关复原行为失守（生产开态=" + prodSwitchWasOn + "，期望 "
                    + (prodSwitchWasOn ? 1 : 0) + " 条流水，实为 " + flowOff.earnings.flowCount() + "——判据⑦）");
        }

        return violations;
    }

    /**
     * 负向注入探针自检（R1-fix 主题 C：R22 拆分——生产 ServerStarted 自检面只跑
     * {@link #selfCheck} 正向段，本方法<b>禁挂生产自检</b>（探针故意注入坏档/值域外
     * 数据，会打 2 WARN+8 ERROR 假警淹没运维信号；「自检 FAIL 与真损坏不可区分」即
     * R22 违例本体）。合法消费面=测试钉（SelfCheckV5Wp3 钉Q1 两调全链）与显式诊断
     * 调用；负向面进钉后违规照旧 violations.add（响面保留）。返回违规清单，空=PASS
     * （与 selfCheck 同契约；Forge 线无 provider 参——R10 对拍差异登记）。
     */
    public static List<String> selfCheckNegativeProbes() {
        List<String> violations = new ArrayList<>();

        // 值域外 attr 探针（触发 writeOrderAttribute WARN ×2——R1 #5 值域校验负向验证）
        ShopLedger scratch = new ShopLedger();
        if (scratch.writeOrderAttribute("selfcheck-o9", "chef_business")
                || scratch.writeOrderAttribute("selfcheck-o9", null)) {
            violations.add("attr:值域外职业串未被拒（R1 #5 值域校验失守）");
        }

        // WP3 半退越界收敛钉（wp3-rs2 999 超额臂——R22 假警消解自生产 selfCheck 挪入本
          // 负向面，WP5 随批挪钉；SelfCheckV5Wp3 钉Q1 行为臂 selfCheck+negativeProbes
          // 两调全链覆盖不变）
        ShopLedger rsClamp = new ShopLedger();
        if (!rsClamp.escrowEarnings("wp3-rs2", 10L)) {
            violations.add("earn:越界收敛钉挂账被拒");
        }
        if (rsClamp.refundEscrowSplit("wp3-rs2", 999L) != 0L || rsClamp.availableEarnings() != 10L) {
            violations.add("earn:半退超额 shopPart 未收敛（应全额转收益/买家 0，available="
                    + rsClamp.availableEarnings() + "≠10）");
        }

        // F-7993 值域钉（坏档注入）：零/负挂账条目不得入账
        CompoundTag badEarnings = new CompoundTag();
        badEarnings.putLong(EarningLedger.TAG_EARNED, 10L);
        badEarnings.putLong(EarningLedger.TAG_COLLECTED, 0L);
        CompoundTag badEscrow = new CompoundTag();
        badEscrow.putLong("selfcheck-bad-zero", 0L);
        badEscrow.putLong("selfcheck-bad-neg", -3L);
        badEarnings.put(EarningLedger.TAG_ESCROW, badEscrow);
        CompoundTag badNbt = new CompoundTag();
        badNbt.put(TAG_EARNINGS, badEarnings);
        ShopLedger badLedger = new ShopLedger();
        badLedger.deserializeNBT(badNbt);
        if (badLedger.onOrderCompleted("selfcheck-bad-zero").result() != OrderResult.NO_MONEY
                || badLedger.onOrderCompleted("selfcheck-bad-neg").result() != OrderResult.NO_MONEY) {
            violations.add("earn:非正挂账条目未被值域围栏拒收");
        }
        if (badLedger.availableEarnings() != 10L) {
            violations.add("earn:坏档条目侵蚀总额（available=" + badLedger.availableEarnings() + "≠10）");
        }
        // F-8167 收益节新围栏坏档钉（F-8147「围栏必带坏档钉」纪律）。F-8177 防护面口径：
        // probeB=条目级坏档钉（可变异）；probeA=节级观测/冒烟钉。F-8173：probe 段显式置关
        // ——recordOrderIncome→appendFlow 读生产开关，开态服务器 flowCount!=0 会把围栏正常
        // 误报成失守（与 F-8159 同式异常安全——finally 只复原不读取）。
        java.util.function.BooleanSupplier prevProbeFd = EarningLedger.swapFlowDetailForTest(() -> false);
        try {
            CompoundTag badIncNode = new CompoundTag();
            badIncNode.putLong("bad-inc-node", 1L);
            CompoundTag badFlowsNode = new CompoundTag();
            badFlowsNode.putLong("a", 1L);
            CompoundTag badEarningsA = new CompoundTag();
            badEarningsA.putLong(EarningLedger.TAG_EARNED, 10L);
            badEarningsA.put(EarningLedger.TAG_INCOME_RECORDED, badIncNode);
            badEarningsA.put(EarningLedger.TAG_FLOWS, badFlowsNode);
            CompoundTag badNbtA = new CompoundTag();
            badNbtA.put(TAG_EARNINGS, badEarningsA);
            ShopLedger badLedgerA = new ShopLedger();
            badLedgerA.deserializeNBT(badNbtA);
            if (badLedgerA.earnings.recordOrderIncome("bad-inc-node", 1L, "dine")
                    != EarningLedger.IncomeOutcome.RECORDED || badLedgerA.earnings.flowCount() != 0) {
                violations.add("earn:节级错型围栏失守（incomeRecorded/flows 非 ListTag 被误读，F-8167）");
            }
            ListTag badIncEntries = new ListTag();
            badIncEntries.add(IntTag.valueOf(12345)); // 键值=断言单号——围栏删则 getAsString()="12345" 毒入册即红
            CompoundTag badFlowEntry = new CompoundTag();
            badFlowEntry.putLong("a", 1L); // 缺 s（来源标签键）——围栏删则 FlowEntry(1, "") 入队即红
            ListTag badFlowsList = new ListTag();
            badFlowsList.add(badFlowEntry);
            CompoundTag badEarningsB = new CompoundTag();
            badEarningsB.putLong(EarningLedger.TAG_EARNED, 10L);
            badEarningsB.put(EarningLedger.TAG_INCOME_RECORDED, badIncEntries);
            badEarningsB.put(EarningLedger.TAG_FLOWS, badFlowsList);
            CompoundTag badNbtB = new CompoundTag();
            badNbtB.put(TAG_EARNINGS, badEarningsB);
            ShopLedger badLedgerB = new ShopLedger();
            badLedgerB.deserializeNBT(badNbtB);
            if (badLedgerB.earnings.recordOrderIncome("12345", 1L, "dine")
                    != EarningLedger.IncomeOutcome.RECORDED || badLedgerB.earnings.flowCount() != 0) {
                violations.add("earn:条目级错型围栏失守（IntTag 条目毒入册/缺 s 条目入队，F-8167）");
            }
        } finally {
            EarningLedger.swapFlowDetailForTest(prevProbeFd); // F-8173：复原先于一切读取
        }

        // ItemLedger 条目内部错型围栏钉（kind 非串/counts 非节——围栏前原生静默装默认）
        CompoundTag badItems = new CompoundTag();
        CompoundTag badKind = new CompoundTag();
        badKind.putInt("kind", 7);
        badKind.put("counts", new CompoundTag());
        CompoundTag badCounts = new CompoundTag();
        badCounts.putString("kind", "container");
        badCounts.putString("counts", "not-a-compound");
        CompoundTag goodEntry = new CompoundTag();
        goodEntry.putString("kind", "otc.shelf");
        CompoundTag goodCounts = new CompoundTag();
        goodCounts.putInt("@papers", 3);
        goodEntry.put("counts", goodCounts);
        badItems.put("100", badKind);
        badItems.put("200", badCounts);
        badItems.put("300", goodEntry);
        CompoundTag badItemsNbt = new CompoundTag();
        badItemsNbt.put(TAG_ITEMS, badItems);
        ShopLedger badItemsLedger = new ShopLedger();
        badItemsLedger.deserializeNBT(badItemsNbt);
        if (badItemsLedger.itemContainerCount() != 1) {
            violations.add("items:错型条目围栏失守（期望仅好条目在册 1，实为 "
                    + badItemsLedger.itemContainerCount() + "）");
        }

        return violations;
    }
}
