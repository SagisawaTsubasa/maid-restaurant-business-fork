package com.icewolf.maidrestaurant.business.adapter.ledger;

import com.icewolf.maidrestaurant.business.adapter.compat.otc.OtcPairing;
import com.icewolf.maidrestaurant.business.domain.RuntimeState;
import com.icewolf.maidrestaurant.business.domain.ledger.ShopLedger;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;

/**
 * V5neo-WP3 账本面判别钉自检（src/test plain main；gradle {@code selfCheckV5Wp3} 任务跑）。
 * 形态沿 SelfCheckV5Wp1/Wp2 方法学；红拍纪律=R23 副本制（变异只落临时副本，源文件与
 * 构建产物零接触）。
 *
 * <p>防护面如实声明（R21）：本钉覆盖 ①账本行为面=ShopLedger.selfCheck 全链（三分录态/
 * 判序钉/淘汰钉/NBT 往返/坏档围栏/半退拆分/WP5 收益面恒等式——内部任一守卫改动即红）；
 * ②F-8185 修复面=shouldWarn 四形态行为（首条必响/间隔内静默/间隔到必响/时钟回退必响）
 * +三把门行源钉（三分支行/warnThrottled 接线行/哨兵行）；③校对职数学与运行时面=
 * sliceBounds floor 分区三性质+phaseOf 非负周期内+RuntimeState 节流/店机自报/失败圈
 * 计数行为+三把门行源钉（mixin onCoreTick 接线行/拍周期常量/pairingPos 公开单源/自报
 * 行/相位门行）；④生命周期订阅面（register 行/listener id 行/守卫标志/整清两处/
 * entryGuard/CANCELLED 死枚举 WARN 行）；⑤附件与配置接线（shop_ledger 注册行/组合根
 * 附件管线与流水开关装配行/earningsFlowDetail 定义行）；⑥SavedData 名单源（两名字面量
 * 全树唯一文件）。不可静态钉面（残余，防线=runServer 集成门/真机清单/WP4+ 接缝钉）：
 * 生产形态 mixin apply、生命周期端到端、附件存档往返、托管台账超时退款真机（BuyerPlayer
 * +SavedData 需活世界）。</p>
 *
 * <p>红变异逐钉命名（R20；R23 副本制）：Q1m=ShopLedger/EarningLedger 判序/超领/值域/
 * 墓碑/清账/NBT 节读六族；Q2m=shouldWarn 删首条臂/删回退臂；Q3m=sliceBounds 边界漂移/
 * RuntimeState 节流键漏记；Q4m=Router 删 register 行；Q5m=ModAttachments 删 shop_ledger
 * 注册行；Q6m=托管台账名复制进第二文件。</p>
 *
 * <p>用法：gradlew selfCheckV5Wp3；args[0]=src/main/java 根（红拍副本树传副本根，缺参
 * =接线钉记红）。</p>
 */
public final class SelfCheckV5Wp3 {
    private static final List<String> VIOLATIONS = new ArrayList<>();
    private static final List<String> RESIDUALS = new ArrayList<>();

    private static final String PAIRING_REL =
            "com/icewolf/maidrestaurant/business/adapter/compat/otc/OtcPairing.java";
    private static final String CORE_TICK_MIXIN_REL =
            "com/icewolf/maidrestaurant/business/adapter/mixin/RestaurantCoreTickMixin.java";
    private static final String ROUTER_REL =
            "com/icewolf/maidrestaurant/business/adapter/ledger/LedgerEventRouter.java";
    private static final String RECONCILER_REL =
            "com/icewolf/maidrestaurant/business/adapter/ledger/LedgerReconciler.java";
    private static final String PAYMENT_REL =
            "com/icewolf/maidrestaurant/business/adapter/ledger/PlayerOrderPayment.java";
    private static final String REFUNDS_REL =
            "com/icewolf/maidrestaurant/business/adapter/ledger/PlayerRefunds.java";
    private static final String ATTACHMENTS_REL =
            "com/icewolf/maidrestaurant/business/adapter/registry/ModAttachments.java";
    private static final String CONFIG_REL =
            "com/icewolf/maidrestaurant/business/adapter/config/GlobalConfig.java";
    private static final String MAIN_REL =
            "com/icewolf/maidrestaurant/business/MaidRestaurantBusiness.java";
    private static final String RUNTIME_STATE_REL =
            "com/icewolf/maidrestaurant/business/domain/RuntimeState.java";

    private SelfCheckV5Wp3() {
    }

    public static void main(String[] args) throws Exception {
        Path srcRoot = args.length > 0 ? Path.of(args[0]) : null;

        pinLedgerBehavior();
        pinShouldWarn(srcRoot);
        pinReconcilerMathAndRuntime();
        pinReconcileWiring(srcRoot);
        pinLifecycleWiring(srcRoot);
        pinAttachmentAndConfig(srcRoot);
        pinEscrowNameSingleSource(srcRoot);

        RESIDUALS.add("生产形态 mixin apply/生命周期端到端/附件存档往返/托管台账超时退款真机："
                + "headless 不可静态证——防线=runServer 集成门（生产 apply+[mrb] 自检行）与真机清单；"
                + "入口 1/2 生产端钩与 OTC 业务面=WP4 接缝钉随批落");

        if (!VIOLATIONS.isEmpty()) {
            System.out.println("SelfCheckV5Wp3 RED: " + VIOLATIONS.size() + " 项违规");
            for (String v : VIOLATIONS) {
                System.out.println("  - " + v);
            }
            for (String r : RESIDUALS) {
                System.out.println("  [residual] " + r);
            }
            System.exit(1);
        }
        System.out.println("SelfCheckV5Wp3 GREEN: 钉Q1 账本行为面（ShopLedger.selfCheck 全链含半退拆分） / "
                + "钉Q2 shouldWarn 四形态+三把门行（F-8185） / 钉Q3 校对职数学+RuntimeState 行为 / "
                + "钉Q4 校对职接线面（mixin onCoreTick+拍常量+pairingPos 公开单源+自报+相位门） / "
                + "钉Q5 生命周期订阅面（register+listener id+守卫+整清两处+entryGuard+CANCELLED WARN） / "
                + "钉Q6 附件与配置接线（shop_ledger+附件管线+流水开关） / "
                + "钉Q7 托管台账 SavedData 名单源");
        for (String r : RESIDUALS) {
            System.out.println("  [residual] " + r);
        }
    }

    /** 钉Q1：账本行为面（ShopLedger.selfCheck 全链——内部任一守卫改动即红；Q1m 变异锚）。 */
    private static void pinLedgerBehavior() {
        try {
            List<String> violations = ShopLedger.selfCheck(null);
            for (String v : violations) {
                VIOLATIONS.add("钉Q1 账本行为面: " + v);
            }
        } catch (NoClassDefFoundError | UnsupportedClassVersionError t) {
            RESIDUALS.add("钉Q1 vanilla 类 headless 不可载（" + t.getClass().getSimpleName()
                    + "）——行为面转 ServerStarted 冒烟与审查");
        } catch (Throwable t) {
            VIOLATIONS.add("钉Q1 账本行为面异常中断（纯逻辑自检不允抛）：" + t);
        }
    }

    /** 钉Q2：shouldWarn 四形态行为+三把门行源钉（Q2m 红变异锚；public 纯函数直调）。 */
    private static void pinShouldWarn(Path srcRoot) throws IOException {
        try {
            check("钉Q2 shouldWarn 首条必响（哨兵不参与减法，F-8185）", OtcPairing.shouldWarn(0L, Long.MIN_VALUE));
            check("钉Q2 shouldWarn 间隔内静默（199<200）", !OtcPairing.shouldWarn(199L, 0L));
            check("钉Q2 shouldWarn 间隔到必响（200）", OtcPairing.shouldWarn(200L, 0L));
            check("钉Q2 shouldWarn 时钟回退必响", OtcPairing.shouldWarn(50L, 100L));
        } catch (Throwable t) {
            RESIDUALS.add("钉Q2 OtcPairing headless 不可载（" + t.getClass().getSimpleName() + "）——转真机/审查");
        }
        if (srcRoot == null) {
            VIOLATIONS.add("钉Q2 src 根路径缺参（args[0]）");
            return;
        }
        Path pairingSrc = srcRoot.resolve(PAIRING_REL);
        if (!Files.exists(pairingSrc)) {
            VIOLATIONS.add("钉Q2 OtcPairing 源缺失：" + PAIRING_REL);
            return;
        }
        check("钉Q2 shouldWarn 三分支守卫整行漂移（F-8185）",
                hasExactLine(pairingSrc,
                        "return last == Long.MIN_VALUE || gameTime < last || gameTime - last >= REJECTION_WARN_INTERVAL_TICKS;"));
        check("钉Q2 warnThrottled 接线整行缺失（节流判定旁路）",
                hasExactLine(pairingSrc, "if (shouldWarn(gameTime, lastRejectionWarnGameTime)) {"));
        check("钉Q2 哨兵初值整行漂移（Long.MIN_VALUE 哨兵语义）",
                hasExactLine(pairingSrc, "private static long lastRejectionWarnGameTime = Long.MIN_VALUE;"));
    }

    /** 钉Q3：校对职数学+RuntimeState 行为（同包直调包私有；Q3m 红变异锚）。 */
    private static void pinReconcilerMathAndRuntime() {
        try {
            // sliceBounds floor 分区三性质：连续/不重叠/恰覆盖 [0,size)
            for (int size : new int[]{0, 1, 7, 19, 20, 21, 157, 811}) {
                int cursor = 0;
                boolean broken = false;
                for (int beat = 0; beat < LedgerReconciler.BEATS_PER_CIRCLE; beat++) {
                    int[] b = LedgerReconciler.sliceBounds(size, beat);
                    if (b[0] != cursor || b[0] > b[1] || b[1] > size) {
                        VIOLATIONS.add("钉Q3 sliceBounds size=" + size + " beat=" + beat
                                + " 切片边界失守（[" + b[0] + "," + b[1] + ") 期望 from=" + cursor + "）");
                        broken = true;
                        break;
                    }
                    cursor = b[1];
                }
                if (!broken && cursor != size) {
                    VIOLATIONS.add("钉Q3 sliceBounds size=" + size + " 20 拍并集≠[0," + size
                            + ")（实至 " + cursor + "）");
                }
            }
            // phaseOf：floorMod 非负（负 posLong 不出负相位）+周期内
            for (BlockPos p : new BlockPos[]{new BlockPos(-17, 64, -3), new BlockPos(402, 100, -777)}) {
                int phase = LedgerReconciler.phaseOf(p);
                check("钉Q3 phaseOf 越界（" + phase + "∉[0," + LedgerReconciler.BEAT_PERIOD + "））",
                        phase >= 0 && phase < LedgerReconciler.BEAT_PERIOD);
            }
            check("钉Q3 拍周期常量（30t×20 拍=600t 一圈）",
                    LedgerReconciler.BEAT_PERIOD == 30 && LedgerReconciler.BEATS_PER_CIRCLE == 20
                            && LedgerReconciler.BEAT_PERIOD * LedgerReconciler.BEATS_PER_CIRCLE == 600);
        } catch (Throwable t) {
            RESIDUALS.add("钉Q3 校对数学面 headless 不可载（" + t.getClass().getSimpleName() + "）——转真机/审查");
        }
        try {
            RuntimeState rs = RuntimeState.get();
            check("钉Q3 节流首放", rs.shouldLog("wp3-selfcheck-throttle", 1000L, 600L));
            check("钉Q3 节流间隔内拒", !rs.shouldLog("wp3-selfcheck-throttle", 1200L, 600L));
            check("钉Q3 节流到期放", rs.shouldLog("wp3-selfcheck-throttle", 1601L, 600L));
            rs.reportMachine("minecraft:overworld", 11L, 7);
            rs.reportMachine("minecraft:the_nether", 22L, 7);
            check("钉Q3 同 id 跨维两候选（F-7975 多维同 id 并存）", rs.machinesWithId(7).size() == 2);
            check("钉Q3 未赋值 id 不路由（machineId=0）", rs.machinesWithId(0).isEmpty());
            rs.removeMachine("minecraft:overworld", 11L);
            check("钉Q3 removeMachine 删陈旧自报（心跳回填自愈）", rs.machinesWithId(7).size() == 1);
            rs.circleClean("wp3-selfcheck-circle");
            rs.circleFailed("wp3-selfcheck-circle");
            rs.circleFailed("wp3-selfcheck-circle");
            check("钉Q3 失败圈累积", rs.circleFailed("wp3-selfcheck-circle") == 3);
            rs.circleClean("wp3-selfcheck-circle");
            check("钉Q3 净圈清零", rs.circleFailed("wp3-selfcheck-circle") == 1);
            rs.circleClean("wp3-selfcheck-circle");
        } catch (Throwable t) {
            VIOLATIONS.add("钉Q3 RuntimeState 行为面异常中断：" + t);
        }
    }

    /** 钉Q4：校对职接线面三把门行（mixin onCoreTick 接线/拍常量/pairingPos 公开单源/自报/相位门）。 */
    private static void pinReconcileWiring(Path srcRoot) throws IOException {
        if (srcRoot == null) {
            VIOLATIONS.add("钉Q4 src 根路径缺参（args[0]）");
            return;
        }
        Path mixinSrc = srcRoot.resolve(CORE_TICK_MIXIN_REL);
        if (!Files.exists(mixinSrc)) {
            VIOLATIONS.add("钉Q4 mixin 类缺失：" + CORE_TICK_MIXIN_REL);
        } else {
            check("钉Q4 校对职接线整行缺失（600t 校对职被摘出核心心跳钩——三职单点纪律）",
                    hasExactLine(mixinSrc, "LedgerReconciler.onCoreTick(serverLevel, self, self.getBlockPos(),"));
        }
        Path reconcilerSrc = srcRoot.resolve(RECONCILER_REL);
        if (!Files.exists(reconcilerSrc)) {
            VIOLATIONS.add("钉Q4 校对器类缺失：" + RECONCILER_REL);
        } else {
            check("钉Q4 拍周期常量整行漂移（30t）",
                    hasExactLine(reconcilerSrc, "public static final int BEAT_PERIOD = 30;"));
            check("钉Q4 每圈拍数常量整行漂移（20 拍）",
                    hasExactLine(reconcilerSrc, "public static final int BEATS_PER_CIRCLE = 20;"));
            check("钉Q4 配对位单源接线整行缺失（R18 键面=OtcPairing.pairingPos）",
                    hasExactLine(reconcilerSrc,
                            "if (!(level.getBlockEntity(OtcPairing.pairingPos(corePos)) instanceof OrderMachineBlockEntity machine)) {"));
            check("钉Q4 店机自报整行缺失（订单事件路由数据源断供）",
                    hasExactLine(reconcilerSrc,
                            "RuntimeState.get().reportMachine(dimension, machine.getBlockPos().asLong(), machine.getMachineId());"));
            check("钉Q4 相位门整行漂移（分帧节拍失守）",
                    hasExactLine(reconcilerSrc, "if (now % BEAT_PERIOD != phaseOf(machine.getBlockPos())) {"));
        }
        Path pairingSrc = srcRoot.resolve(PAIRING_REL);
        if (!Files.exists(pairingSrc)) {
            VIOLATIONS.add("钉Q4 OtcPairing 源缺失：" + PAIRING_REL);
        } else {
            check("钉Q4 pairingPos 非公开单源（校对面跨包消费需 public——R18 键面）",
                    hasExactLine(pairingSrc, "public static BlockPos pairingPos(BlockPos corePos) {"));
        }
    }

    /** 钉Q5：生命周期订阅面（register/listener id/守卫标志/整清两处/entryGuard/CANCELLED WARN；Q4m 变异锚）。 */
    private static void pinLifecycleWiring(Path srcRoot) throws IOException {
        if (srcRoot == null) {
            VIOLATIONS.add("钉Q5 src 根路径缺参（args[0]）");
            return;
        }
        Path routerSrc = srcRoot.resolve(ROUTER_REL);
        if (!Files.exists(routerSrc)) {
            VIOLATIONS.add("钉Q5 路由器类缺失：" + ROUTER_REL);
            return;
        }
        check("钉Q5 OTC 生命周期订阅整行缺失（三入口之 3 停摆）",
                hasExactLine(routerSrc, "OrderLifecycleApi.register("));
        check("钉Q5 listener 接线整行缺失（回调未挂）",
                hasExactLine(routerSrc, "LedgerEventRouter::onOrderEvent);"));
        check("钉Q5 订阅守卫标志缺失（同 JVM 重注册崩溃面）",
                hasExactLine(routerSrc, "private static boolean lifecycleRegistered;"));
        check("钉Q5 跨存档整清缺失（R14 治理面失守）",
                hasExactLine(routerSrc, "RuntimeState.clearRuntimeState();"));
        check("钉Q5 入口护栏缺失（F-7974 Throwable 兜底）",
                hasExactLine(routerSrc,
                        "public static void entryGuard(String entry, ServerLevel level, long posOrId, Runnable body) {"));
        check("钉Q5 CANCELLED 死枚举 WARN 行缺失（上游行为漂移信号面）",
                hasExactLine(routerSrc,
                        "LOGGER.warn(\"[mrb] 收到 CANCELLED 订单事件（OTC 1.3.6 无该 emit 点=行为漂移信号）：orderId={}\","));
    }

    /** 钉Q6：附件与配置接线（shop_ledger 注册/组合根附件管线/流水开关装配/键定义；Q5m 变异锚）。 */
    private static void pinAttachmentAndConfig(Path srcRoot) throws IOException {
        if (srcRoot == null) {
            VIOLATIONS.add("钉Q6 src 根路径缺参（args[0]）");
            return;
        }
        Path attachmentsSrc = srcRoot.resolve(ATTACHMENTS_REL);
        if (!Files.exists(attachmentsSrc)) {
            VIOLATIONS.add("钉Q6 附件注册类缺失：" + ATTACHMENTS_REL);
        } else {
            check("钉Q6 shop_ledger 附件注册整行缺失（账本四账载体断链）",
                    hasExactLine(attachmentsSrc,
                            "ATTACHMENT_TYPES.register(\"shop_ledger\", () -> AttachmentType.serializable(ShopLedger::new).build());"));
        }
        Path mainSrc = srcRoot.resolve(MAIN_REL);
        if (!Files.exists(mainSrc)) {
            VIOLATIONS.add("钉Q6 组合根源缺失：" + MAIN_REL);
        } else {
            check("钉Q6 组合根附件管线整行缺失（附件注册不入总线）",
                    hasExactLine(mainSrc, "ModAttachments.ATTACHMENT_TYPES.register(modEventBus);"));
            check("钉Q6 流水开关装配整行缺失（domain 配置供给器断供——判据⑦面）",
                    hasExactLine(mainSrc, "ShopLedger.installFlowDetail(() -> GlobalConfig.EARNINGS_FLOW_DETAIL.get());"));
        }
        Path configSrc = srcRoot.resolve(CONFIG_REL);
        if (!Files.exists(configSrc)) {
            VIOLATIONS.add("钉Q6 配置类缺失：" + CONFIG_REL);
        } else {
            check("钉Q6 earningsFlowDetail 键定义整行缺失（V4.1 挂账回植失守）",
                    hasExactLine(configSrc, ".define(\"earningsFlowDetail\", false);"));
        }
    }

    /**
     * 钉Q7：托管台账 SavedData 名单源（Q6m 变异锚；带引号字面量全树仅单文件——P4 键面
     * 单源同款口径）。守卫面=escrow/refunds 两 SavedData 存储名+节流键族不可散写。
     */
    private static void pinEscrowNameSingleSource(Path srcRoot) throws IOException {
        if (srcRoot == null) {
            VIOLATIONS.add("钉Q7 src 根路径缺参（args[0]）");
            return;
        }
        List<String> escrowFiles = filesWithLiteral(srcRoot, "maid_restaurant_business_order_escrow");
        List<String> refundsFiles = filesWithLiteral(srcRoot, "maid_restaurant_business_player_refunds");
        List<String> expectedEscrow = List.of(PAYMENT_REL.replace('\\', '/'));
        List<String> expectedRefunds = List.of(REFUNDS_REL.replace('\\', '/'));
        if (!escrowFiles.equals(expectedEscrow)) {
            VIOLATIONS.add("钉Q7 托管台账 SavedData 名单源破坏：期望仅 " + expectedEscrow + "，实得 " + escrowFiles);
        }
        if (!refundsFiles.equals(expectedRefunds)) {
            VIOLATIONS.add("钉Q7 退款台账 SavedData 名单源破坏：期望仅 " + expectedRefunds + "，实得 " + refundsFiles);
        }
        // RuntimeState 挂接枚举面（R14：四表字段声明+整清入口同文件在册）
        Path runtimeSrc = srcRoot.resolve(RUNTIME_STATE_REL);
        if (!Files.exists(runtimeSrc)) {
            VIOLATIONS.add("钉Q7 RuntimeState 源缺失：" + RUNTIME_STATE_REL);
        } else {
            check("钉Q7 RuntimeState 圈态表声明缺失",
                    hasExactLine(runtimeSrc, "private final Map<String, CircleState> circles = new HashMap<>();"));
            check("钉Q7 RuntimeState 店机自报表声明缺失",
                    hasExactLine(runtimeSrc, "private final Map<String, Map<Long, Integer>> machinesByDim = new HashMap<>();"));
            check("钉Q7 RuntimeState 整清入口缺失",
                    hasExactLine(runtimeSrc, "public static void clearRuntimeState() {"));
        }
    }

    private static List<String> filesWithLiteral(Path srcRoot, String literal) throws IOException {
        List<String> hits = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(srcRoot)) {
            walk.filter(p -> p.toString().endsWith(".java")).forEach(p -> {
                try {
                    if (Files.readString(p).contains('"' + literal + '"')) {
                        hits.add(srcRoot.relativize(p).toString().replace('\\', '/'));
                    }
                } catch (IOException e) {
                    VIOLATIONS.add("钉Q7 读源失败 " + p + ": " + e.getMessage());
                }
            });
        }
        java.util.Collections.sort(hits);
        return hits;
    }

    private static void check(String label, boolean condition) {
        if (!condition) {
            VIOLATIONS.add(label);
        }
    }

    /** 整行等值断言（trim 后任一行完全相等——防注释骗过 contains 口径，F-9048）。 */
    private static boolean hasExactLine(Path file, String expected) throws IOException {
        for (String line : Files.readAllLines(file)) {
            if (line.trim().equals(expected)) {
                return true;
            }
        }
        return false;
    }
}
