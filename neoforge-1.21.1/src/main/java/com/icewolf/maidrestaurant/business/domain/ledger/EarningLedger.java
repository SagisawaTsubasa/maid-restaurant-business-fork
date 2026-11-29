package com.icewolf.maidrestaurant.business.domain.ledger;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.neoforged.neoforge.common.util.INBTSerializable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 收益账（四账之二）——收益三分录态：挂账（escrow）→已收益（earned）→领取（collected）
 * （V4.1 直迁；机制 5/8 wiki 0.5.4——挂账→已收益→领取三态防双发）。
 *
 * <p>守恒规则（R13 精神）：同单二次完单拒（防双结算）、超领拒（collected 恒 ≤ earned）、
 * 挂账分录恒存不受流水粒度开关影响（玩家单托管退款用——乙方案铃单付费线：下单扣款挂账/
 * 拆包确认转收益/失败退款回滚）。量纲=OTC 币值最小单位（int 面额累计按 long 承载，禁
 * int 强转截断）。</p>
 *
 * <p>V5 写入面（WP3 落位形态）：挂账写入=PlayerOrderPayment.escrowOrder 下单扣款腿
 * （WP5 铃单改道接线）；托管转收益=订单生命周期 COMPLETED（LedgerEventRouter 入口 3）
 * 与半退拆分 {@link #refundSplit}；直记收益=OTC 三截断点（WP5 SettlementGateway 接线，
 * 订单级幂等表 incomeRecorded 防双记）；退款=超时/失败挂账回滚（{@link #refund} 全额、
 * {@link #refundSplit} 半退拆分）；收款领取=打单机收款栏（WP5 CollectBar 接线）。
 * 流水粒度开关（GlobalConfig.earningsFlowDetail，默认关）经 flowDetail 供给器消费——
 * 挂账分录恒存不受开关影响（R3#16）。</p>
 */
final class EarningLedger implements INBTSerializable<CompoundTag> {

    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/" + EarningLedger.class.getSimpleName());

    static final String TAG_EARNED = "earnedTotal";
    static final String TAG_COLLECTED = "collectedTotal";
    static final String TAG_ESCROW = "escrow";
    private static final String TAG_SETTLED = "settled";
    static final String TAG_INCOME_RECORDED = "incomeRecorded"; // 包私有（F-8167：ShopLedger.selfCheck 坏档钉消费，同 TAG_ESCROW 先例）
    static final String TAG_FLOWS = "flows";

    // —— 流水来源标签（V4.1 单源=CookActionPort.INCOME_PLAYER/FLOW_COLLECT/FLOW_REFUND；
    //    V5 WP3 CookActionPort 未迁——常量内联本类，WP4 迁移 CookActionPort 时回流单源，
    //    shortcut 注记挂简报）——
    /** 来源标签：玩家单托管结算。 */
    private static final String INCOME_PLAYER = "player";
    /** 来源标签：收款领取。 */
    private static final String FLOW_COLLECT = "collect";
    /** 来源标签：退款。 */
    private static final String FLOW_REFUND = "refund";

    private long earnedTotal;
    private long collectedTotal;

    /**
     * 直记收益订单级幂等表（判据③：与 escrow 结算登记 settled 分立——两表混用会让
     * 「截断点直记后 OTC emit COMPLETED 的 escrow settle」每单误报同单双结算拒）。
     * 与 settled 同窗口语义（同上限淘汰最老）。
     */
    private final Set<String> incomeRecorded = new LinkedHashSet<>();

    /** 挂账分录：订单 ID→托管金额（恒存；写入方=PlayerOrderPayment 下单扣款腿）。 */
    private final Map<String, Long> escrow = new LinkedHashMap<>();

    /** 已转收益订单（含挂账史者登记，防同单双结算）；无挂账单不登记（幂等空转，防附件膨胀）。 */
    private final Set<String> settled = new LinkedHashSet<>();

    /**
     * settled 保留上限（F-7981：防附件随运营时长线性膨胀）。保护窗口=最近 4096 单；
     * 淘汰后若再挂账并完单可再结算（F-7994 订正），淘汰语义=超时退款后再挂账的订单
     * 不复用 orderId（OtcRuntimeIdState 单调自增——orderId 空间无复用面）。
     */
    private static final int SETTLED_MAX = 4096;

    /** 单笔流水条目（粒度开关开时记；金额+来源标签——R3#16 来源枚举对齐结算面实况）。 */
    record FlowEntry(long amount, String source) {
    }

    /** 流水上限（F-7981 同精神：防附件随运营时长线性膨胀；满即丢最老）。 */
    private static final int FLOW_MAX = 1024;

    private final java.util.ArrayDeque<FlowEntry> flows = new java.util.ArrayDeque<>();

    /**
     * 流水粒度开关供给器（domain 禁依赖 adapter——配置值由 adapter 装配期经
     * {@link #installFlowDetail} 注入；默认恒 false=最小集）。消费点=直记/结算/退款/收款
     * 四写面；挂账分录不受开关影响。
     */
    private static java.util.function.BooleanSupplier flowDetail = () -> false;

    /** 开关装配（adapter 构造期一次；供给器逐次读——toml 热重载生效）。 */
    static void installFlowDetail(java.util.function.BooleanSupplier supplier) {
        flowDetail = java.util.Objects.requireNonNull(supplier);
    }

    /** 自检开关操纵钩（判据⑦：override→断言→finally 复原+复原后断言——复原方向可变异）。 */
    static java.util.function.BooleanSupplier swapFlowDetailForTest(java.util.function.BooleanSupplier override) {
        java.util.function.BooleanSupplier prev = flowDetail;
        flowDetail = java.util.Objects.requireNonNull(override);
        return prev;
    }

    long available() {
        return earnedTotal - collectedTotal;
    }

    /**
     * 挂账入账（金额必须为正）。put-once（F-9090 对拍收口——forge aae6ae5 同型：同单已有
     * 挂账行=重复写入拒+WARN 返 false，调用侧 escrowOrder 捕获后回退买家扣款，防「买家已
     * 扣款而店账无挂账行」的悬空态；旧 merge 累加形态=静默叠账面）。
     */
    boolean escrow(String orderId, long amount) {
        if (orderId == null || orderId.isEmpty() || amount <= 0) {
            return false;
        }
        if (escrow.containsKey(orderId)) {
            LOGGER.warn("[mrb] 挂账重复写入拒（put-once，同单已有挂账行）：orderId={} 已挂={}",
                    orderId, escrow.get(orderId));
            return false;
        }
        escrow.put(orderId, amount);
        return true;
    }

    /** settle 资金三态（ShopLedger.OrderResult 域内前身；F-7982 调用方可区分双结算拒）。 */
    enum SettleOutcome {
        /** 挂账转收益成真（钱动了）。 */
        SETTLED,
        /** 无资金动作（无挂账且未登记——OTC 原生单常态首见完单）。 */
        NO_MONEY,
        /** 同单双结算拒（已登记单再完单——OTC 重复 emit 绊线，调用方 WARN）。 */
        DOUBLE_SETTLE_REJECTED
    }

    /**
     * 完单托管转收益（COMPLETED）：有挂账→挂账额入已收益并登记防二次（超上限淘汰
     * 最老，F-7981）；无挂账单（OTC 原生单走截断直记，无 escrow 可结算）→NO_MONEY
     * 幂等空转；已登记单再完单=DOUBLE_SETTLE_REJECTED。
     *
     * <p>F-7987 判序：先查 settled 后查 escrow——重复 emit 的下单/付款事件可为已结算单
     * 再挂账（escrow 分录不拒已结算 ID），若先看钱会把已结算单二次转收益，防双结算闸
     * 必须在转钱之前。选 settle 侧判序而非 escrow 拒收：挂账是纯分录写入，资金守恒
     * 不变量的执行点唯一落在资金动作（settle）上；已结算单必有挂账史（escrow 已被
     * remove），先查 settled 无额外代价。</p>
     */
    SettleOutcome settle(String orderId) {
        if (orderId == null || orderId.isEmpty()) {
            return SettleOutcome.NO_MONEY;
        }
        if (settled.contains(orderId)) {
            return SettleOutcome.DOUBLE_SETTLE_REJECTED; // F-7987：先查已结算集——重复挂账不得二次转收益
        }
        if (escrow.containsKey(orderId)) {
            long amount = escrow.remove(orderId);
            earnedTotal += amount;
            settled.add(orderId);
            evictSettledOverflow();
            appendFlow(amount, INCOME_PLAYER);
            return SettleOutcome.SETTLED;
        }
        return SettleOutcome.NO_MONEY;
    }

    /** 直记收益结果（门面/自检按态留痕——判据③幂等表拒绝须可观测）。 */
    enum IncomeOutcome {
        /** 已入账（钱动了——调用方标脏）。 */
        RECORDED,
        /** 同单重复直记拒（incomeRecorded/settled/在挂 escrow 在册——幂等表拦截）。 */
        DUPLICATE_REJECTED,
        /** 参数无效拒（空单号/非正金额——调用方 WARN）。 */
        INVALID
    }

    /**
     * 直记收益（堂食送桌/外卖到账/OTC 三截断点——无 escrow 管道的收益直达）。订单级
     * 幂等表拦截同单双记；已在 escrow 结算登记（settled）或挂账在途（escrow）的单再直记=
     * 资金流异态拒（玩家单资金恒走 escrow 管道，直记面达即双管道并行信号）。
     */
    IncomeOutcome recordOrderIncome(String orderId, long amount, String source) {
        if (orderId == null || orderId.isEmpty() || amount <= 0) {
            return IncomeOutcome.INVALID;
        }
        if (incomeRecorded.contains(orderId) || settled.contains(orderId) || escrow.containsKey(orderId)) {
            return IncomeOutcome.DUPLICATE_REJECTED;
        }
        earnedTotal += amount;
        incomeRecorded.add(orderId);
        evictIncomeRecordedOverflow();
        appendFlow(amount, source);
        return IncomeOutcome.RECORDED;
    }

    /**
     * 挂账回滚退款（超时/取消全额回滚；离线不自动退 R4#7=调用方先验）。返回退款额；
     * 0=无挂账条目（双退款拒 R13——条目已随首退删除，二退无钱可退）。退款不动
     * earnedTotal（托管金未进收益面）。退款成功即登记 incomeRecorded 墓碑（F-8162：
     * 退款后同单直记必拒——recordOrderIncome 拒口共享，防站点/截断面二次入账）。
     */
    long refund(String orderId) {
        if (orderId == null || orderId.isEmpty()) {
            return 0L;
        }
        Long removed = escrow.remove(orderId);
        if (removed == null) {
            return 0L;
        }
        incomeRecorded.add(orderId); // F-8162 退款墓碑
        evictIncomeRecordedOverflow();
        appendFlow(removed, FLOW_REFUND);
        return removed;
    }

    /**
     * 半退拆分（V5 新增原语——乙方案已打包送达失败/超时腿：买家退半、店收半）：移除
     * 挂账条目，shopPartEarned 入已收益（登记 settled 防同单再结算），余额返回给调用方
     * 退买家。返回买家可退额；0=无挂账条目（幂等二拆拒）。shopPartEarned 越界收敛到
     * [0, removed]（调用方恒传 amount/2 算术值，防御性收敛不做响面）。拆分即登记
     * incomeRecorded 墓碑（F-8162 同族：半退后同单直记必拒）。
     *
     * @param orderId        订单 ID（空=null 拒，返 0）
     * @param shopPartEarned 店份额（转收益部分）
     * @return 买家可退额（removed − 店份额）；无条目返 0
     */
    long refundSplit(String orderId, long shopPartEarned) {
        if (orderId == null || orderId.isEmpty()) {
            return 0L;
        }
        Long removed = escrow.remove(orderId);
        if (removed == null) {
            return 0L;
        }
        long shopPart = Math.max(0L, Math.min(shopPartEarned, removed));
        long buyerPart = removed - shopPart;
        if (shopPart > 0) {
            earnedTotal += shopPart;
            settled.add(orderId);
            evictSettledOverflow();
            appendFlow(shopPart, INCOME_PLAYER);
        }
        if (buyerPart > 0) {
            appendFlow(buyerPart, FLOW_REFUND);
        }
        incomeRecorded.add(orderId); // F-8162 退款墓碑（半退后同单直记必拒）
        evictIncomeRecordedOverflow();
        return buyerPart;
    }

    /** incomeRecorded 超上限淘汰最老（同 evictSettledOverflow 语义/观测面口径）。 */
    private void evictIncomeRecordedOverflow() {
        int evicted = incomeRecorded.size() - SETTLED_MAX;
        if (evicted <= 0) {
            return;
        }
        Iterator<String> it = incomeRecorded.iterator();
        for (int i = 0; i < evicted; i++) {
            it.next();
            it.remove();
        }
        LOGGER.debug("[mrb] 直记收益登记超上限淘汰最老 {} 条（保护窗口=最近 {} 单）", evicted, SETTLED_MAX);
    }

    /** 流水追加（粒度开关关=最小集不记；满丢最老）。 */
    private void appendFlow(long amount, String source) {
        if (!flowDetail.getAsBoolean()) {
            return;
        }
        flows.addLast(new FlowEntry(amount, source));
        while (flows.size() > FLOW_MAX) {
            flows.removeFirst();
        }
    }

    /** settled 超上限淘汰最老（插入序）：设计行为防膨胀非错误（F-7989：设计内路径禁占异常信号通道——稳态每完单 1 条，走 DEBUG 观测面）。 */
    private void evictSettledOverflow() {
        int evicted = settled.size() - SETTLED_MAX;
        if (evicted <= 0) {
            return;
        }
        Iterator<String> it = settled.iterator();
        for (int i = 0; i < evicted; i++) {
            it.next();
            it.remove();
        }
        LOGGER.debug("[mrb] 已结算单登记超上限淘汰最老 {} 条（保护窗口=最近 {} 单）", evicted, SETTLED_MAX);
    }

    /** 收款领取：超领拒（金额须 0&lt;amount≤可领余额）。 */
    boolean collect(long amount) {
        if (amount <= 0 || amount > available()) {
            return false;
        }
        collectedTotal += amount;
        appendFlow(amount, FLOW_COLLECT);
        return true;
    }

    /**
     * 领取补偿回冲（J2/F-8239 发币失败补偿腿——{@link #collect} 对称：collectedTotal 回减，
     * 不越 0 守卫；零流水面=回冲不记 flow 对称于补偿语义）。新增理由（非必要不增答辩）：
     * 失败补偿无既有原语（refundEscrow 系挂账行专用不可挪用）；不给补偿=店主净损失静默化
     * （违反错误必须响的落状态面）。
     */
    void uncollect(long amount) {
        collectedTotal = Math.max(0L, collectedTotal - amount);
    }

    @Override
    public CompoundTag serializeNBT(HolderLookup.Provider provider) {
        CompoundTag root = new CompoundTag();
        root.putLong(TAG_EARNED, earnedTotal);
        root.putLong(TAG_COLLECTED, collectedTotal);
        CompoundTag escrowTag = new CompoundTag();
        escrow.forEach(escrowTag::putLong);
        root.put(TAG_ESCROW, escrowTag);
        // F-7994：settled 序列化改有序 ListTag（LinkedHashSet 插入序=最老在前）；旧 CompoundTag
        // 键集格式已废——vanilla CompoundTag 默认构造即 HashMap（getAllKeys 迭代序无保证），
        // 重启重建后「淘汰最老」失真
        ListTag settledList = new ListTag();
        for (String id : settled) {
            settledList.add(StringTag.valueOf(id));
        }
        root.put(TAG_SETTLED, settledList);
        ListTag incomeList = new ListTag();
        for (String id : incomeRecorded) {
            incomeList.add(StringTag.valueOf(id));
        }
        root.put(TAG_INCOME_RECORDED, incomeList);
        ListTag flowList = new ListTag();
        for (FlowEntry f : flows) {
            CompoundTag t = new CompoundTag();
            t.putLong("a", f.amount());
            t.putString("s", f.source());
            flowList.add(t);
        }
        root.put(TAG_FLOWS, flowList);
        return root;
    }

    /**
     * 反序列化（F-7990 判型围栏）：vanilla 1.21.1 CompoundTag 对「键存在但类型不符」
     * 静默装默认（getLong→0L〔contains(key,99) 数值族判定〕/getCompound→空节）——读取前
     * 判型，不符 ERROR 留痕后按缺省计（「响+不炸」口径）。数值键判 TAG_ANY_NUMERIC
     * （与 getLong 读取族一致：只在真会静默装零时告警，可读数值不强拒）；布尔键判写入型
     * TAG_BYTE。附件反序列化无维度/店坐标上下文（INBTSerializable 签名），键名+实型进
     * 消息体自证，不做节流（每附件加载至多一遍）。
     */
    @Override
    public void deserializeNBT(HolderLookup.Provider provider, CompoundTag nbt) {
        earnedTotal = ShopLedger.longOrZero(nbt, TAG_EARNED, "earnings.earnedTotal");
        warnFloatTruncation(nbt, TAG_EARNED, "earnings.earnedTotal");
        collectedTotal = ShopLedger.longOrZero(nbt, TAG_COLLECTED, "earnings.collectedTotal");
        warnFloatTruncation(nbt, TAG_COLLECTED, "earnings.collectedTotal");
        if (earnedTotal < 0 || collectedTotal < 0) {
            // F-7993 值域围栏：负总额=外部改档（写入面恒非负）——留痕不装正常，按读入值继续
            LOGGER.error("[mrb] 收益账总额为负（earnedTotal={} collectedTotal={}）：存档损坏或外部改档",
                    earnedTotal, collectedTotal);
        }
        if (collectedTotal > earnedTotal) {
            // 负余额=外部改档/损坏（写入面 collect 超领拒拦住本态自产）——留痕不装正常
            LOGGER.error("[mrb] 收益账负余额（collectedTotal={} > earnedTotal={}）：存档损坏或外部改档，按读入值继续",
                    collectedTotal, earnedTotal);
        }
        escrow.clear();
        CompoundTag escrowTag = ShopLedger.compoundOrEmpty(nbt, TAG_ESCROW, "earnings.escrow");
        for (String key : escrowTag.getAllKeys()) {
            if (!escrowTag.contains(key, Tag.TAG_ANY_NUMERIC)) {
                LOGGER.error("[mrb] 挂账条目类型不符跳过 key={}（期望数值，实为 {}）：读取会静默装零，F-7990 留痕",
                        key, escrowTag.get(key));
                continue;
            }
            warnFloatTruncation(escrowTag, key, "earnings.escrow");
            long amount = escrowTag.getLong(key);
            if (amount <= 0) {
                // F-7993 值域围栏：零/负挂账不得入账（写入面恒正；负条目 settle 会倒扣 earnedTotal）
                LOGGER.error("[mrb] 挂账条目非正数拒收 key={} amount={}：存档损坏或外部改档", key, amount);
                continue;
            }
            escrow.put(key, amount);
        }
        settled.clear();
        if (nbt.contains(TAG_SETTLED)) {
            // F-7994：settled=有序 ListTag<String>（保「最老在前」淘汰序）；旧 CompoundTag 键集
            // 格式不再识别——错误留痕后按空计（双结算保护窗口重新累积，V5 无历史存档面）
            if (nbt.get(TAG_SETTLED) instanceof ListTag settledList) {
                for (Tag t : settledList) {
                    if (!(t instanceof StringTag)) {
                        LOGGER.error("[mrb] 已结算条目类型不符跳过（期望串，实为 {}）：F-7990 留痕", t);
                        continue;
                    }
                    settled.add(t.getAsString());
                }
            } else {
                LOGGER.error("[mrb] 已结算节类型不符按空计（期望列表，实为 {}）：F-7990/F-7994 留痕",
                        nbt.get(TAG_SETTLED));
            }
        }
        incomeRecorded.clear();
        if (nbt.get(TAG_INCOME_RECORDED) instanceof ListTag incomeList) {
            for (Tag t : incomeList) {
                if (!(t instanceof StringTag)) {
                    LOGGER.error("[mrb] 直记收益条目类型不符跳过（期望串，实为 {}）：F-7990 留痕", t);
                    continue;
                }
                incomeRecorded.add(t.getAsString());
            }
        } else if (nbt.contains(TAG_INCOME_RECORDED)) {
            LOGGER.error("[mrb] 直记收益节类型不符按空计（期望列表，实为 {}）：F-7990 留痕",
                    nbt.get(TAG_INCOME_RECORDED));
        }
        flows.clear();
        if (nbt.get(TAG_FLOWS) instanceof ListTag flowList) {
            for (Tag t : flowList) {
                if (!(t instanceof CompoundTag c) || !c.contains("a", Tag.TAG_ANY_NUMERIC)
                        || !c.contains("s", Tag.TAG_STRING)) {
                    LOGGER.error("[mrb] 流水条目类型不符跳过（实为 {}）：F-7990 留痕", t);
                    continue;
                }
                long amount = c.getLong("a");
                if (amount <= 0) {
                    LOGGER.error("[mrb] 流水条目非正数跳过 amount={}（写入面恒正）：F-7993 留痕", amount);
                    continue;
                }
                flows.addLast(new FlowEntry(amount, c.getString("s")));
            }
        } else if (nbt.contains(TAG_FLOWS)) {
            LOGGER.error("[mrb] 流水节类型不符按空计（期望列表，实为 {}）：F-7990 留痕",
                    nbt.get(TAG_FLOWS));
        }
    }

    /** 原始量读面（自检「原始量断言」判据⑦——非派生口径直读；包私有=同包 ShopLedger.selfCheck 消费）。 */
    long earnedTotalRaw() {
        return earnedTotal;
    }

    long collectedTotalRaw() {
        return collectedTotal;
    }

    int flowCount() {
        return flows.size();
    }

    java.util.List<FlowEntry> flowsSnapshot() {
        return java.util.List.copyOf(flows);
    }

    /** F-7993：浮点存数经 getAsLong 截断（如 100.9→100）零痕迹——读取前 ERROR 留痕暴露精度损失。 */
    private static void warnFloatTruncation(CompoundTag nbt, String key, String where) {
        if (nbt.contains(key, Tag.TAG_FLOAT) || nbt.contains(key, Tag.TAG_DOUBLE)) {
            LOGGER.error("[mrb] NBT 数值键为浮点将被截断读取 where={} key={}（实为 {}）：F-7993 留痕",
                    where, key, nbt.get(key));
        }
    }
}
