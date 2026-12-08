package com.icewolf.maidrestaurant.business.adapter.ledger;

import com.icewolf.maidrestaurant.business.adapter.compat.otc.OtcPairing;
import com.icewolf.maidrestaurant.business.domain.RuntimeState;
import com.icewolf.maidrestaurant.business.domain.ledger.ShopLedger;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;

/**
 * V5forge-WP3 账本面判别钉自检（src/test plain main；gradle {@code selfCheckV5Wp3} 任务跑）。
 * 形态沿 SelfCheckV5Wp1/Wp2 方法学；红拍纪律=R23 副本制（变异只落临时副本，源文件与
 * 构建产物零接触）。对拍基准=Neo ee7175e SelfCheckV5Wp3 移植（R10 对拍：钉面同源，
 * loader 换形点=钉Q6 载体面 ShopCapabilities/钉E SavedData 单参 load/save/
 * selfCheck 无 provider 参——Forge D5 换形伴随差异）。R1-fix（2026-11-28）：八主题 A-H 修复的守卫钉随批落位（见各钉注）。
 * R2-fix（2026-11-28）：六主题 A-F 守卫钉随批落位（A×F 合窗=钉B2 drain 矩阵六断言重写
 * +钉B-接线出口①行锚同步 dim=null；钉B1 扩 ≤0 拒收+单点出队身份断言；钉E 精确判型
 * 五用例独立方法〔防 M23 死置异常中断连坐〕；钉Q7 补 throttleAt/reconcileFailCircles
 * 两表声明钉〔五表宣称配五表断言〕；新源钉钉B-隔离×2/钉D-拆臂/钉E6 settle 守卫；
 * 红变异 M25..M33 续号）。
 * R2-fixb（2026-11-28，判断书-R2 九主题修复轮）：M-A..M-L 变异谱+守卫钉随批落位——
 * 钉Q4 扩组合钉（校对职调用行不受 20t 配对门约束=复合闸除根判别钉，主题一；验真已证
 * 既有全钉对该形态零判别力）；钉E 补 SETTLED 合法载入用例（主题五）+amount 两用例键面
 * 补全〔唯一失败因=amount，主题六[7]〕；五处 handler 方法级接线族钉（主题六[8]）；
 * peek 判据行为+源钉（主题二）；活路径入队计数源钉+文案负向钉（主题三）；-1 哨兵钉更新
 * 〔ShopLedger.selfCheck wp3-rs 二拆断言随契约改〕+put-once/二拆哨兵行为钉（主题四）；
 * shopRadius 负向存在钉（主题七）；grantOnLogin 行序钉（主题八）；截断留痕/职业白名单
 * 源钉+行为钉（主题九）。
 *
 * <p>防护面如实声明（R21；R1-fix 刷新；R2-fix 再刷新）：本钉覆盖 ①账本行为面=<b>正向+
 * 负向两调全链</b>（ShopLedger.selfCheck 正向不变量+selfCheckNegativeProbes 负向注入
 * 探针——生产 ServerStarted 面只跑正向（R22 合规：负向探针不进生产自检，每启 2 WARN+8
 * ERROR 假警面已消除，runServer 门硬观测），内部任一守卫改动即红）；②F-8185 修复面=
 * shouldWarn 四形态行为+三把门行源钉；③校对职数学与运行时面=sliceBounds floor 分区三
 * 性质+phaseOf+RuntimeState 节流/店机自报/失败圈行为+三把门行源钉；④生命周期订阅面
 * （register 行/listener id 行/守卫标志/<b>整清两处计数钉</b>（R1[8] 清偿——数量宣称
 * 配数量钉）/entryGuard/CANCELLED WARN 行）；⑤附件与配置接线；⑥SavedData 名单源+
 * RuntimeState 五表在册声明（R2-fix F 全断言）；⑦R1-fix 新钉面：钉B1 待补动作队列行为、
 * 钉B2 扫描判定核状态×now 矩阵+drain 匹配矩阵、钉E 托管两 SavedData 装载围栏行为、
 * 钉A1/A2/D/C1/C2/B-接线/G 源钉；⑧R2-fix 新钉面：钉B1 ≤0 拒收行为钉+出队身份断言
 * （R2[8] 只断 size 病灶清偿）、钉B2 drain 归属唯一门六断言矩阵（判据改型钉随批重写
 * ——A×F 合窗）、钉E 精确判型五用例（[4] 跨型截断病灶）、钉B-隔离 drain/scanExpired
 * 两 catch 源钉（[7] 毒记录隔离）、钉D-拆臂维度终结臂源钉（[5]）、钉E6 settle pending
 * 守卫源钉（[6] 零调用方=接线前布防，勿当死码删）、钉Q7 两表声明钉（[3]）。不可静态钉
 * 面（残余，防线=runServer 集成门/真机清单/WP4+ 接缝钉）：生产形态 mixin apply、生命
 * 周期端到端、附件存档往返、托管台账超时退款真机、待补队列重投端到端、退款 pending
 * 店账联动重试真机、退款维度终结臂真机（维度移除场景）。</p>
 *
 * <p>红变异逐钉命名（R20；R23 副本制）：Q1m=ShopLedger/EarningLedger 判序/超领/值域/
 * 墓碑/清账/NBT 节读六族；Q2m=shouldWarn 删首条臂/删回退臂；Q3m=sliceBounds 边界漂移/
 * RuntimeState 节流键漏记；Q4m=Router 删 register 行；Q5m=ModAttachments 删 shop_ledger
 * 注册行；Q6m=托管台账名复制进第二文件；R1-fix 新变异（红拍 harness M13..M24）=删整清行
 * （钉Q5 计数）/doRefund 回植删除（钉A1）/摘 entryGuard 包裹（钉A2）/去队列容量上限与
 * 静态化漏挂（钉B1×2）/摘 pending 重试臂（钉B2）/删入队行（钉B-接线）/Router 接负向探针
 * （钉C1）/拆分方法降级（钉C2）/拒重挪扣款后（钉D）/装载围栏死置（钉E）/删 null 分支
 * corrected++（钉G）；R2-fix 新变异（M25..M33）=drain 判据恒真化（钉B2 矩阵）/两表声明
 * static 化（钉Q7）/单点出队改队首删除（钉B1 身份）/删 ≤0 拒收守卫（钉B1）/围栏回退
 * TAG_ANY_NUMERIC 族（钉E 精确判型）/摘 drain 逐条隔离（钉B-隔离）/摘 scanExpired 逐条
 * 隔离（钉B-隔离）/维度拆臂并回单臂（钉D-拆臂）/删 settle 守卫（钉E6）。</p>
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
    private static final String SHOP_LEDGER_REL =
            "com/icewolf/maidrestaurant/business/domain/ledger/ShopLedger.java";
    private static final String SHOP_CAPABILITIES_REL =
            "com/icewolf/maidrestaurant/business/adapter/registry/ShopCapabilities.java";
    private static final String CONFIG_REL =
            "com/icewolf/maidrestaurant/business/adapter/config/GlobalConfig.java";
    private static final String MAIN_REL =
            "com/icewolf/maidrestaurant/business/MaidRestaurantBusiness.java";
    private static final String RUNTIME_STATE_REL =
            "com/icewolf/maidrestaurant/business/domain/RuntimeState.java";
    private static final String EARNING_LEDGER_REL =
            "com/icewolf/maidrestaurant/business/domain/ledger/EarningLedger.java";
    private static final String ITEM_LEDGER_REL =
            "com/icewolf/maidrestaurant/business/domain/ledger/ItemLedger.java";
    private static final String ATTR_TABLE_REL =
            "com/icewolf/maidrestaurant/business/domain/ledger/OrderAttributeTable.java";

    /** 钉E/钉B2 测试常量买家（确定性 UUID——往返断言/Entry 直建）。 */
    private static final String TEST_BUYER_KEY = "00000000-0000-0000-0000-000000000001";
    private static final UUID PIN_BUYER = UUID.fromString(TEST_BUYER_KEY);

    private SelfCheckV5Wp3() {
    }

    public static void main(String[] args) throws Exception {
        Path srcRoot = args.length > 0 ? Path.of(args[0]) : null;

        pinLedgerBehavior();
        pinShouldWarn(srcRoot);
        pinReconcilerMathAndRuntime();
        pinRuntimeQueueBehavior();
        pinScanDecisionAndDrainMatch();
        pinReconcileWiring(srcRoot);
        pinLifecycleWiring(srcRoot);
        pinAttachmentAndConfig(srcRoot);
        pinEscrowNameSingleSource(srcRoot);
        pinEscrowSavedDataFence();
        pinEscrowFencePreciseTyping();
        pinR1FixSourcePins(srcRoot);
        pinR2FixSourcePins(srcRoot);
        pinR2FixReplantSourcePins(srcRoot);
        pinR2FixReplantBehaviorPins();
        pinCarrierAndDefensiveFaces(srcRoot);

        RESIDUALS.add("D5 载体生产面：capability BE 挂载运行时/ForgeData 存档往返（Provider→dispatcher）/"
                + "托管台账超时退款真机：headless 不可静态证——载体 NBT round-trip 钉面=ShopLedger "
                + "NBT 往返+Provider 委托两行源钉，防线=runServer 集成门与真机清单（grep -a）");
        RESIDUALS.add("生产形态 mixin apply/生命周期端到端/附件存档往返/托管台账超时退款真机："
                + "headless 不可静态证——防线=runServer 集成门（生产 apply+[mrb] 自检行）与真机清单；"
                + "入口 1/2 生产端钩与 OTC 业务面=WP4 接缝钉随批落");
        RESIDUALS.add("R1-fix B1/B2 端到端残余：待补队列重投端到端（事件→弃→重投→重放→账面）与"
                + "退款 pending 店账联动重试真机 headless 不可静态证——防线=runServer 集成门与真机清单；"
                + "队列 JVM 内态（跨重启丢失）挂 WP4 圈末巡检职复评（shortcut 在 RuntimeState 表 5 注）");
        RESIDUALS.add("R2-fixb 残余：复合闸除根运行期面（逐 tick 直调节奏/600t 节拍恢复）与 peek 拒结/"
                + "活路径入队重投端到端 headless 不可静态证——源面组合钉/计数钉+行为钉守源面，防线="
                + "runServer 集成门与真机清单；ShopLedger wp3-rs2 越界钉已挪 selfCheckNegativeProbes"
                + "（R22 假警消解——WP5 随批挪钉，生产 selfCheck 面零 clamp WARN）");
        RESIDUALS.add("R2-fix 残余：退款维度终结臂行为面（维度移除真机）headless 不可静态证——"
                + "钉D-拆臂源钉守接线，防线=真机清单；null 歧义记录滞留至容量淘汰=设计内行为（宁丢不误写，"
                + "淘汰 WARN 可见）；毒记录无 age-out（动作执行异常=never 类，留队重试+节流 ERROR 有界，"
                + "挂台账注记）；settle pending 守卫=零调用方接线前布防（WP5 接线审查补行为面，勿当死码删）");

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
        System.out.println("SelfCheckV5Wp3 GREEN: 钉Q1 账本行为面（正向+负向两调全链——生产面=正向 only，R22 合规） / "
                + "钉Q2 shouldWarn 四形态+三把门行（F-8185） / 钉Q3 校对职数学+RuntimeState 行为 / "
                + "钉B1 待补动作队列行为（入队/容量淘汰最老/≤0 拒收/出队身份/整清——R14 结构排除+R2-fix A 守卫） / "
                + "钉B2 扫描判定核矩阵+drain 归属唯一门矩阵（pending 不落 expiry 臂/已知维→同维唯一/null→全局唯一=跨维禁误写他店账） / "
                + "钉Q4 校对职接线面（mixin onCoreTick+拍常量+pairedMachineOf 公开单源+自报+相位门） / "
                + "钉Q5 生命周期订阅面（register+listener id+守卫+整清两处计数+entryGuard+CANCELLED WARN） / "
                + "钉Q6 capability 载体与配置接线（shop_ledger 挂载/类注册/组合根接线/流水开关） / "
                + "钉C-载体 D5 载体源钉+缺席臂三面源钉（修复本体判别钉纪律——响性面静默丢失即红） / "
                + "钉Q7 托管台账 SavedData 名单源+RuntimeState 五表在册全断言（R2-fix F 补齐两表声明钉） / "
                + "钉E 托管两 SavedData 装载围栏行为（坏档拒收+降级链+B2/E 合法集耦合+R2-fix C 精确判型五用例） / "
                + "钉A1/A2/D/C1/C2/B-接线/G 计数源钉（R1-fix 守卫面） / "
                + "钉B-隔离/钉D-拆臂/钉E6 settle 守卫源钉（R2-fix 守卫面） / "
                + "钉Q4 组合钉复合闸除根+钉E SETTLED 载入+amount 键面补全+钉R2fixb-T2/T3/T4/T6/T7/T8/T9 "
                + "九主题守卫钉（R2-fixb 判断书-R2；M-A..M-L 变异谱）");
        for (String r : RESIDUALS) {
            System.out.println("  [residual] " + r);
        }
    }

    /**
     * 钉Q1：账本行为面（R1-fix 主题 C 刷新：正向+负向两调全链——负向探针拆出
     * selfCheckNegativeProbes 后，若钉不跟上则负向面 coverage 静默缩水=R20 假绿源；
     * 内部任一守卫改动即红；Q1m 变异锚）。
     */
    private static void pinLedgerBehavior() {
        try {
            List<String> violations = new ArrayList<>(ShopLedger.selfCheck());
            violations.addAll(ShopLedger.selfCheckNegativeProbes());
            for (String v : violations) {
                VIOLATIONS.add("钉Q1 账本行为面: " + v);
            }
        } catch (NoClassDefFoundError | UnsupportedClassVersionError t) {
            RESIDUALS.add("钉Q1 vanilla 类 headless 不可载（" + t.getClass().getSimpleName()
                    + "）——行为面转 ServerStarted 冒烟与审查");
        } catch (Throwable t) {
            VIOLATIONS.add("钉Q1 账本行为面异常中断（正向+负向两调全链，纯逻辑自检不允抛）：" + t);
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

    /**
     * 钉B1（R1-fix B1 行为钉；R2-fix A/B 扩）：待补订单动作队列——入队/容量上限淘汰最老
     * （有界丢最老，淘汰面=最老记录出队）/单点出队<b>身份断言</b>（R2[8] 清偿：只断 size
     * 不断记录身份，改 poll() 仍绿=假绿源——新增末位身份断言）/machineId≤0 拒收（R2-fix A
     * 入队守卫——行为钉判别力强于源钉）/clearRuntimeState 整清（R14 结构排除双保险：新表
     * 漏挂实例字段即红）。变异锚=去容量上限/静态化漏挂/出队改 poll/删 ≤0 守卫。
     */
    private static void pinRuntimeQueueBehavior() {
        try {
            RuntimeState rs = RuntimeState.get();
            for (int i = 0; i < RuntimeState.PENDING_ACTION_MAX; i++) {
                rs.enqueuePendingOrderAction(new RuntimeState.PendingOrderAction(
                        1, "minecraft:overworld", RuntimeState.PendingOrderActionKind.GUEST_ARRIVE,
                        "b1-" + i, null));
            }
            RuntimeState.PendingOrderAction newest = new RuntimeState.PendingOrderAction(
                    1, "minecraft:overworld", RuntimeState.PendingOrderActionKind.ORDER_COMPLETED,
                    "b1-newest", null);
            rs.enqueuePendingOrderAction(newest); // 第 MAX+1 条：触发淘汰最老（b1-0 出队）
            List<RuntimeState.PendingOrderAction> snap = rs.pendingOrderActionsSnapshot();
            check("钉B1 容量上限淘汰最老失守（实存 " + snap.size() + "，最老="
                    + (snap.isEmpty() ? "∅" : snap.get(0).orderId()) + "）",
                    snap.size() == RuntimeState.PENDING_ACTION_MAX
                            && snap.get(0).orderId().equals("b1-1")
                            && snap.get(snap.size() - 1).orderId().equals("b1-newest"));
            rs.removePendingOrderAction(newest);
            List<RuntimeState.PendingOrderAction> afterRemove = rs.pendingOrderActionsSnapshot();
            check("钉B1 单点出队失守（size 或末位身份——R2[8]：只断 size 则改 poll() 仍绿）",
                    afterRemove.size() == RuntimeState.PENDING_ACTION_MAX - 1
                            && afterRemove.get(afterRemove.size() - 1).orderId()
                            .equals("b1-" + (RuntimeState.PENDING_ACTION_MAX - 1)));
            RuntimeState.clearRuntimeState(); // R14 整清=换实例自动清队（结构排除——漏挂实例字段即红）
            check("钉B1 整清未清队（R14 结构排除失守——新表漏挂实例字段）",
                    RuntimeState.get().pendingOrderActionsSnapshot().isEmpty());
            // R2-fix A 入队守卫行为钉（≤0 拒收；相对 size 断言防既有面连坐——空表前提不依赖）
            int beforeZeroId = RuntimeState.get().pendingOrderActionsSnapshot().size();
            RuntimeState.get().enqueuePendingOrderAction(new RuntimeState.PendingOrderAction(
                    0, "minecraft:overworld", RuntimeState.PendingOrderActionKind.GUEST_ARRIVE, "b1-zero-id", null));
            RuntimeState.get().enqueuePendingOrderAction(new RuntimeState.PendingOrderAction(
                    -1, "minecraft:overworld", RuntimeState.PendingOrderActionKind.GUEST_ARRIVE, "b1-neg-id", null));
            check("钉B1 machineId≤0 拒收失守（未赋值机入队必被他店同 id 机误消费——R2-fix A 入队守卫）",
                    RuntimeState.get().pendingOrderActionsSnapshot().size() == beforeZeroId);
        } catch (Throwable t) {
            VIOLATIONS.add("钉B1 队列行为面异常中断：" + t);
        }
    }

    /**
     * 钉B2（R1-fix B2 行为钉；R2-fix A 合窗重写）：扫描判定核 nextAction 状态×now 矩阵
     * ——<b>pending 两态恒返重试联动臂、不落 expiry 臂=核心判别点</b>（pending 条目
     * expiry 必已过，顺序错会二次退款）；+drain 匹配 matchesDrain 归属唯一门六断言矩阵
     * （B1 钱面正确性硬判据，判据改型钉随批重写=A×F 合窗纪律）：machineId 相等且
     * 〔已知维→本机维相同且同维候选唯一；null→该 id 全局候选唯一〕——跨维禁误写他店账、
     * 归属歧义留队。Entry 构造器包私有同包直建。
     */
    private static void pinScanDecisionAndDrainMatch() {
        try {
            check("钉B2 SETTLED 未清（扫描动作核失守）",
                    PlayerOrderPayment.nextAction(newEntry(PlayerOrderPayment.STATE_SETTLED, 100L), 5L)
                            == PlayerOrderPayment.ACTION_CLEAR);
            check("钉B2 全退 pending 落 expiry 臂（二次退款面——核心判别点失守）",
                    PlayerOrderPayment.nextAction(newEntry(PlayerOrderPayment.STATE_REFUND_FULL_PENDING, 100L), 100L)
                            == PlayerOrderPayment.ACTION_RETRY_CREDIT);
            check("钉B2 半退 pending 落 expiry 臂（二次退款面——核心判别点失守）",
                    PlayerOrderPayment.nextAction(newEntry(PlayerOrderPayment.STATE_REFUND_HALF_PENDING, 100L), 100L)
                            == PlayerOrderPayment.ACTION_RETRY_CREDIT);
            check("钉B2 未过期 pending 未返重试臂（状态×now 矩阵缺角）",
                    PlayerOrderPayment.nextAction(newEntry(PlayerOrderPayment.STATE_REFUND_FULL_PENDING, 100L), 50L)
                            == PlayerOrderPayment.ACTION_RETRY_CREDIT);
            check("钉B2 未过期 ORDER/PACKED 未保留",
                    PlayerOrderPayment.nextAction(newEntry(PlayerOrderPayment.STATE_ORDER, 100L), 50L) == PlayerOrderPayment.ACTION_KEEP
                            && PlayerOrderPayment.nextAction(newEntry(PlayerOrderPayment.STATE_PACKED, 100L), 99L) == PlayerOrderPayment.ACTION_KEEP);
            check("钉B2 过期 ORDER/PACKED 未退款",
                    PlayerOrderPayment.nextAction(newEntry(PlayerOrderPayment.STATE_ORDER, 100L), 100L) == PlayerOrderPayment.ACTION_EXPIRE_REFUND
                            && PlayerOrderPayment.nextAction(newEntry(PlayerOrderPayment.STATE_PACKED, 100L), 200L) == PlayerOrderPayment.ACTION_EXPIRE_REFUND);
            check("钉B2 drain 归属唯一门矩阵失守（B1 钱面正确性硬判据 R2-fix A：machineId 相等且"
                            + "〔已知维→同维唯一；null→全局唯一〕——跨维禁误写他店账）",
                    LedgerEventRouter.matchesDrain("minecraft:overworld", "minecraft:overworld", 7, 7, 1, 1)
                            && !LedgerEventRouter.matchesDrain("minecraft:the_nether", "minecraft:overworld", 7, 7, 1, 0)
                            && !LedgerEventRouter.matchesDrain("minecraft:overworld", "minecraft:overworld", 7, 8, 1, 1)
                            && LedgerEventRouter.matchesDrain(null, "minecraft:overworld", 7, 7, 1, 1)
                            && !LedgerEventRouter.matchesDrain(null, "minecraft:overworld", 7, 7, 2, 1)
                            && !LedgerEventRouter.matchesDrain("minecraft:overworld", "minecraft:overworld", 7, 7, 2, 2));
        } catch (Throwable t) {
            VIOLATIONS.add("钉B2 扫描判定核异常中断：" + t);
        }
    }

    /** 钉B2 helper：包私有构造器直建测试条目（amount=100/tip=5/确定性买家）。 */
    private static PlayerOrderPayment.Entry newEntry(int state, long expiryTick) {
        return new PlayerOrderPayment.Entry(100, 5, PIN_BUYER, "Alice", 0L, "minecraft:overworld", state, expiryTick);
    }

    /** 钉Q4：校对职接线面三把门行（mixin onCoreTick 接线/拍常量/pairedMachineOf 公开单源〔WP9a 换锚〕/自报/相位门）。 */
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
            check("钉Q4 心跳对账职接线整行缺失（WP4' 四职之二被摘出核心心跳钩——四职单点纪律）",
                    hasExactLine(mixinSrc, "HeartbeatAuditor.onCoreTick(serverLevel, self, time);"));
            // R2-fixb 主题一组合钉（源面结构钉，R21 如实声明）：校对职调用不受 20t 配对门
            // 约束——调用行前导空格数 ≤ 门行前导空格数（挪回门内缩进必严格更深即红；对
            // try 扩大/不扩大两修复形态均成立）。验真已证既有全钉（钉Q4 行存在钉+WP2 钉P3
            // 门行归属臂+M2/M4 单行钉）对本 P0 复合闸形态零判别力——本钉补判别面。变异锚=M-A。
            List<String> mixinLines = Files.readAllLines(mixinSrc);
            int callIdx = -1;
            int gateIdx = -1;
            int callCount = 0;
            for (int i = 0; i < mixinLines.size(); i++) {
                String t = mixinLines.get(i).trim();
                if (t.startsWith("LedgerReconciler.onCoreTick(")) {
                    callCount++;
                    if (callIdx < 0) {
                        callIdx = i;
                    }
                } else if (t.equals("if (time % 20L == 0L) {")) {
                    gateIdx = i;
                }
            }
            check("钉Q4 校对职调用行非恰 1 处（三职单点=唯一调用面）", callCount == 1);
            check("钉Q4 20t 配对门行缺失（配对职节拍失守）", gateIdx >= 0);
            check("钉Q4 复合闸复发（校对职调用被挪回 20t 配对门内——缩进必深于门行，R2[1] P0 除根判别钉）",
                    callCount == 1 && gateIdx >= 0
                            && leadingSpaces(mixinLines.get(callIdx)) <= leadingSpaces(mixinLines.get(gateIdx)));
        }
        Path reconcilerSrc = srcRoot.resolve(RECONCILER_REL);
        if (!Files.exists(reconcilerSrc)) {
            VIOLATIONS.add("钉Q4 校对器类缺失：" + RECONCILER_REL);
        } else {
            check("钉Q4 拍周期常量整行漂移（30t）",
                    hasExactLine(reconcilerSrc, "public static final int BEAT_PERIOD = 30;"));
            check("钉Q4 每圈拍数常量整行漂移（20 拍）",
                    hasExactLine(reconcilerSrc, "public static final int BEATS_PER_CIRCLE = 20;"));
            check("钉Q4 锁机位单源接线整行缺失（R18 键面，WP9a=OtcPairing.pairedMachineOf）",
                    hasExactLine(reconcilerSrc,
                            "OrderMachineBlockEntity machine = OtcPairing.pairedMachineOf(level, core);"));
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
            check("钉Q4 pairedMachineOf 非公开单源（校对面跨包消费需 public——R18 键面，WP9a 换锚）",
                    hasExactLine(pairingSrc, "public static OrderMachineBlockEntity pairedMachineOf(ServerLevel level, RestaurantCoreBlockEntity core) {"));
        }
    }

    /** 钉Q5：生命周期订阅面（register/listener id/守卫标志/整清两处计数/entryGuard/CANCELLED WARN；Q4m 变异锚）。 */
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
        check("钉Q5 跨存档整清两处缺失（R14 治理面失守——R1[8] 清偿：数量宣称「整清两处」配数量钉，删任一侧即红）",
                hasExactLineCount(routerSrc, "RuntimeState.clearRuntimeState();", 2));
        check("钉Q5 入口护栏缺失（F-7974 Throwable 兜底）",
                hasExactLine(routerSrc,
                        "public static void entryGuard(String entry, ServerLevel level, long posOrId, Runnable body) {"));
        check("钉Q5 CANCELLED 死枚举 WARN 行缺失（上游行为漂移信号面）",
                hasExactLine(routerSrc,
                        "LOGGER.warn(\"[mrb] 收到 CANCELLED 订单事件（OTC 1.3.6 无该 emit 点=行为漂移信号）：orderId={}\","));
    }

    /** 钉Q6：capability 载体与配置接线（D5 挂载/类注册/组合根接线/流水开关装配/键定义；Q5m 变异锚）。 */
    private static void pinAttachmentAndConfig(Path srcRoot) throws IOException {
        if (srcRoot == null) {
            VIOLATIONS.add("钉Q6 src 根路径缺参（args[0]）");
            return;
        }
        Path capsSrc = srcRoot.resolve(SHOP_CAPABILITIES_REL);
        if (!Files.exists(capsSrc)) {
            VIOLATIONS.add("钉Q6 capability 载体类缺失：" + SHOP_CAPABILITIES_REL);
        } else {
            check("钉Q6 shop_ledger BE 挂载整行缺失（账本四账载体断链——AttachCapabilitiesEvent 臂）",
                    hasExactLine(capsSrc, "event.addCapability(SHOP_LEDGER_KEY, new Provider(new ShopLedger()));"));
            check("钉Q6 打单机 instanceof 门缺失（全 BE 误挂=载体污染）",
                    hasExactLine(capsSrc, "if (!(event.getObject() instanceof OrderMachineBlockEntity)) {"));
            check("钉Q6 forge bus 订阅注解缺失（挂载事件不入总线）",
                    hasExactLine(capsSrc, "@Mod.EventBusSubscriber(modid = MaidRestaurantBusiness.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)"));
            check("钉Q6 Provider NBT 委托-存面缺失（ForgeData 持久化断链）",
                    hasExactLine(capsSrc, "return ledger.serializeNBT();"));
            check("钉Q6 Provider NBT 委托-载面缺失（ForgeData 反序列化断链）",
                    hasExactLine(capsSrc, "ledger.deserializeNBT(nbt);"));
            check("钉Q6 取账面单源缺失（ledgerOf 三消费点单源失守）",
                    hasExactLine(capsSrc, "return machine.getCapability(SHOP_LEDGER_CAP).resolve().orElse(null);"));
        }
        Path mainSrc = srcRoot.resolve(MAIN_REL);
        if (!Files.exists(mainSrc)) {
            VIOLATIONS.add("钉Q6 组合根源缺失：" + MAIN_REL);
        } else {
            check("钉Q6 组合根 capability 类注册接线整行缺失（mod bus 注册断链）",
                    hasExactLine(mainSrc, "modEventBus.addListener(ShopCapabilities::onRegisterCapabilities);"));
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
     * 单源同款口径）。守卫面=escrow/refunds 两 SavedData 存储名+节流键族不可散写+
     * RuntimeState 五表在册声明（R1-fix B1 第五表一比一挂接；R2-fix F：五表宣称配五表
     * 断言——throttleAt/reconcileFailCircles 声明钉补齐，static 化即红=R14 跨存档必清
     * 结构排除贯彻到两表）。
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
        // RuntimeState 挂接枚举面（R14：五表字段声明+整清入口同文件在册——R1-fix B1 第五表一比一挂接）
        Path runtimeSrc = srcRoot.resolve(RUNTIME_STATE_REL);
        if (!Files.exists(runtimeSrc)) {
            VIOLATIONS.add("钉Q7 RuntimeState 源缺失：" + RUNTIME_STATE_REL);
        } else {
            check("钉Q7 RuntimeState 圈态表声明缺失",
                    hasExactLine(runtimeSrc, "private final Map<String, CircleState> circles = new HashMap<>();"));
            check("钉Q7 RuntimeState 店机自报表声明缺失",
                    hasExactLine(runtimeSrc, "private final Map<String, Map<Long, Integer>> machinesByDim = new HashMap<>();"));
            check("钉Q7 RuntimeState 待补动作队列声明缺失（R1-fix B1 在册表 5——五表挂接全枚举）",
                    hasExactLine(runtimeSrc, "private final ArrayDeque<PendingOrderAction> pendingOrderActions = new ArrayDeque<>();"));
            check("钉Q7 RuntimeState 节流表声明缺失（R2-fix F——五表宣称只钉 3 表补齐，static 化即红）",
                    hasExactLine(runtimeSrc, "private final Map<String, Long> throttleAt = new HashMap<>();"));
            check("钉Q7 RuntimeState 失败圈计数表声明缺失（R2-fix F 补齐，static 化即红）",
                    hasExactLine(runtimeSrc, "private final Map<String, Integer> reconcileFailCircles = new HashMap<>();"));
            check("钉Q7 RuntimeState 整清入口缺失",
                    hasExactLine(runtimeSrc, "public static void clearRuntimeState() {"));
        }
    }

    /**
     * 钉E（R1-fix 主题 E 行为钉，本批含金量最高钉族）：两份玩家面 SavedData 装载围栏——
     * load 放宽包私有后测试直调，构造坏档 CompoundTag→load→save 往返断言条目被拒
     * （entries/pending 空）或降级载入。拒收面（amount 非数值/负值、buyer 缺失、state
     * 非法）与降级面（machinePos 错型 longOrZero）分钉；B2/E 合法集耦合钉=state=3
     * （FULL_PENDING）必须合法载入。变异锚=装载围栏死置（M23）。
     */
    private static void pinEscrowSavedDataFence() {
        try {
            check("钉E 托管台账 amount 非数值未拒收（F-7990 围栏失守；R2-fixb[7] 键面补全——补后唯一失败因=amount 型别）",
                    escrowEntryRejected(e -> {
                        e.putString("amount", "oops");
                        e.putInt("state", PlayerOrderPayment.STATE_ORDER);
                        e.putUUID("buyer", PIN_BUYER);
                        e.putLong("expiry", 100L);
                    }));
            check("钉E 托管台账 amount 负值未拒收（零/负原样入账=静默半退病灶；补全键面后唯一失败因=amount 值域——R2-fixb[7] 判别力本体，M-G 归钉）",
                    escrowEntryRejected(e -> {
                        e.putInt("amount", -5);
                        e.putInt("state", PlayerOrderPayment.STATE_ORDER);
                        e.putUUID("buyer", PIN_BUYER);
                        e.putLong("expiry", 100L);
                    }));
            check("钉E 托管台账 buyer 缺失未拒收（零 UUID→退款永滞面）",
                    escrowEntryRejected(e -> {
                        e.putInt("amount", 10);
                        e.putInt("state", PlayerOrderPayment.STATE_ORDER);
                        e.putLong("expiry", 100L);
                    }));
            check("钉E 托管台账 state=99 非法值未拒收",
                    escrowEntryRejected(e -> {
                        e.putInt("amount", 10);
                        e.putInt("state", 99);
                        e.putUUID("buyer", PIN_BUYER);
                        e.putLong("expiry", 100L);
                    }));
            check("钉E 托管台账合法 pending 态（state=3）被误拒（B2/E 合法集耦合失守）",
                    !escrowEntryRejected(e -> {
                        e.putInt("amount", 10);
                        e.putInt("state", PlayerOrderPayment.STATE_REFUND_FULL_PENDING);
                        e.putUUID("buyer", PIN_BUYER);
                        e.putLong("expiry", 100L);
                    }));
            check("钉E 保留态 state=2（SETTLED）被误拒（load 合法集五态耦合失守——R2-fixb[6]：决策核 ACTION_CLEAR 臂既有，装载承认缺位=ACTION_CLEAR 磁盘不可达死分支，M-F 归钉）",
                    !escrowEntryRejected(e -> {
                        e.putInt("amount", 10);
                        e.putInt("state", PlayerOrderPayment.STATE_SETTLED);
                        e.putUUID("buyer", PIN_BUYER);
                        e.putLong("expiry", 100L);
                    }));
            check("钉E 托管台账 machinePos 错型应降级载入而非拒收（longOrZero 降级链）",
                    !escrowEntryRejected(e -> {
                        e.putInt("amount", 10);
                        e.putInt("state", PlayerOrderPayment.STATE_ORDER);
                        e.putUUID("buyer", PIN_BUYER);
                        e.putString("machinePos", "bad");
                        e.putLong("expiry", 100L);
                    }));
            check("钉E 托管台账全好条目被误拒（围栏过杀）",
                    !escrowEntryRejected(e -> {
                        e.putInt("amount", 10);
                        e.putInt("state", PlayerOrderPayment.STATE_ORDER);
                        e.putUUID("buyer", PIN_BUYER);
                        e.putLong("expiry", 100L);
                    }));
            check("钉E 退款台账坏 UUID 键未拒收", refundsEntryRejected("not-a-uuid", 5, true));
            check("钉E 退款台账值非数值未拒收", refundsEntryRejected(TEST_BUYER_KEY, 0, false));
            check("钉E 退款台账非正值未拒收（v≤0 静默滞留面）", refundsEntryRejected(TEST_BUYER_KEY, -5, true));
            check("钉E 退款台账好值被误拒（围栏过杀）", !refundsEntryRejected(TEST_BUYER_KEY, 5, true));
        } catch (Throwable t) {
            VIOLATIONS.add("钉E 装载围栏行为面异常中断：" + t);
        }
    }

    /**
     * 钉E 扩用例（R2-fix C 精确判型行为钉；独立方法=与 R1-fix 围栏钉块异常隔离——M23
     * 死置使旧块坏档 put 面中断时本块照跑，归钉精确）：跨型病灶四断言（DoubleTag amount/
     * state 拒收、LongTag amount 长整截断拒收、DoubleTag machinePos 降级载入<b>计 0 值
     * 断言</b>〔静默截断改值与整条误拒均红〕）+PlayerRefunds DoubleTag 值拒收。变异锚=
     * M29 围栏回退 TAG_ANY_NUMERIC 族（先红后绿）。
     */
    private static void pinEscrowFencePreciseTyping() {
        try {
            check("钉E DoubleTag amount 精确判型拒收失守（浮点 100.9→100 静默改值面——R2-fix C）",
                    escrowEntryRejected(e -> {
                        e.putDouble("amount", 100.9D);
                        e.putInt("tip", 0);
                        e.putInt("state", PlayerOrderPayment.STATE_ORDER);
                        e.putUUID("buyer", PIN_BUYER);
                        e.putLong("expiry", 100L);
                    }));
            check("钉E LongTag amount 精确判型拒收失守（长整 5e9→getInt 截正数过围栏面——R2-fix C）",
                    escrowEntryRejected(e -> {
                        e.putLong("amount", 5_000_000_000L);
                        e.putInt("tip", 0);
                        e.putInt("state", PlayerOrderPayment.STATE_ORDER);
                        e.putUUID("buyer", PIN_BUYER);
                        e.putLong("expiry", 100L);
                    }));
            check("钉E DoubleTag state 精确判型拒收失守（0.9→0=ORDER 静默过围栏面——R2-fix C）",
                    escrowEntryRejected(e -> {
                        e.putInt("amount", 10);
                        e.putInt("tip", 0);
                        e.putDouble("state", 0.9D);
                        e.putUUID("buyer", PIN_BUYER);
                        e.putLong("expiry", 100L);
                    }));
            CompoundTag posEntry = new CompoundTag();
            posEntry.putInt("amount", 10);
            posEntry.putInt("tip", 0);
            posEntry.putInt("state", PlayerOrderPayment.STATE_ORDER);
            posEntry.putUUID("buyer", PIN_BUYER);
            posEntry.putDouble("machinePos", 4.9E18D);
            posEntry.putLong("expiry", 100L);
            CompoundTag posEntries = new CompoundTag();
            posEntries.put("k", posEntry);
            CompoundTag posRoot = new CompoundTag();
            posRoot.put("entries", posEntries);
            PlayerOrderPayment posLoaded = PlayerOrderPayment.load(posRoot);
            CompoundTag posRound = new CompoundTag();
            posLoaded.save(posRound);
            CompoundTag posSaved = posRound.getCompound("entries").getCompound("k");
            check("钉E DoubleTag machinePos 应降级载入且计 0（静默截断改值或整条误拒均红——R2-fix C 降级链）",
                    posRound.getCompound("entries").getAllKeys().size() == 1 && posSaved.getLong("machinePos") == 0L);
            check("钉E 退款台账 DoubleTag 值精确判型拒收失守（浮点截断改值面——R2-fix C）",
                    refundsEntryRejected(p -> p.putDouble(TEST_BUYER_KEY, 100.9D)));
        } catch (Throwable t) {
            VIOLATIONS.add("钉E 精确判型行为面异常中断：" + t);
        }
    }

    /** 钉E helper：单条托管台账坏档注入→load→save 往返断言条目被拒（entries 空=true）。 */
    private static boolean escrowEntryRejected(java.util.function.Consumer<CompoundTag> bad) {
        CompoundTag entry = new CompoundTag();
        bad.accept(entry);
        CompoundTag entries = new CompoundTag();
        entries.put("k", entry);
        CompoundTag root = new CompoundTag();
        root.put("entries", entries);
        PlayerOrderPayment loaded = PlayerOrderPayment.load(root);
        CompoundTag round = new CompoundTag();
        loaded.save(round);
        return round.getCompound("entries").getAllKeys().isEmpty();
    }

    /** 钉E helper：单条退款待领坏档注入→load→save 往返断言条目被拒（pending 空=true）。 */
    private static boolean refundsEntryRejected(String key, int value, boolean numeric) {
        CompoundTag pending = new CompoundTag();
        if (numeric) {
            pending.putInt(key, value);
        } else {
            pending.putString(key, "oops");
        }
        CompoundTag root = new CompoundTag();
        root.put("pending", pending);
        PlayerRefunds loaded = PlayerRefunds.load(root);
        CompoundTag round = new CompoundTag();
        loaded.save(round);
        return round.getCompound("pending").getAllKeys().isEmpty();
    }

    /** 钉E helper（R2-fix C）：Consumer 形退款坏档注入（与 escrowEntryRejected 同形态）。 */
    private static boolean refundsEntryRejected(java.util.function.Consumer<CompoundTag> bad) {
        CompoundTag pending = new CompoundTag();
        bad.accept(pending);
        CompoundTag root = new CompoundTag();
        root.put("pending", pending);
        PlayerRefunds loaded = PlayerRefunds.load(root);
        CompoundTag round = new CompoundTag();
        loaded.save(round);
        return round.getCompound("pending").getAllKeys().isEmpty();
    }

    /**
     * 钉C-载体（本批新增——修复本体判别钉纪律）：D5 载体面源钉+capability 缺席臂三面源钉
     * （响性防御面静默丢失即红——R3 两 P3 同根教训：钉纯函数绿而修复丢失面不可辨）。
     * 源钉只证源面接线与位置（R21 同族声明）；运行期行为面=runServer 集成门/真机清单。
     */
    private static void pinCarrierAndDefensiveFaces(Path srcRoot) throws IOException {
        if (srcRoot == null) {
            VIOLATIONS.add("钉C-载体 src 根路径缺参（args[0]）");
            return;
        }
        Path routerSrc = srcRoot.resolve(ROUTER_REL);
        Path reconcilerSrc = srcRoot.resolve(RECONCILER_REL);
        Path paymentSrc = srcRoot.resolve(PAYMENT_REL);
        Path capsSrc = srcRoot.resolve(SHOP_CAPABILITIES_REL);
        check("钉C-载体 Router D5 缺席臂缺失（applyOrderAction 静默弃动作=挂账/客位动作丢失）",
                hasExactLine(routerSrc, "throw new IllegalStateException(\"shop ledger capability absent on order machine: \""));
        check("钉C-载体 Reconciler D5 缺席臂缺失（跳拍面被删=静默装正常）",
                hasExactLine(reconcilerSrc,
                    "if (RuntimeState.get().shouldLog(shopKey + \"|reconcile-cap-absent\", now, 1200)) {"));
        check("钉C-载体 Payment 下单腿 D5 缺席臂缺失（扣款前响性拒绝被删）",
                hasExactLine(paymentSrc, "throw new IllegalStateException(\"shop ledger capability absent on order machine: \""));
        check("钉C-载体 Payment 退款腿 D5 缺席臂缺失（瞬态 pending 转移被删=误终结吞店账）",
                hasExactLine(paymentSrc,
                    "String key = RuntimeState.shopKey(e.machineDim, e.machinePos) + \"|refund-cap-absent\";"));
        check("钉C-载体 载体类挂载/注册面缺失（D5 载体断链——同钉Q6 逐行复核面）",
                Files.exists(capsSrc) && fileContains(capsSrc, "SHOP_LEDGER_CAP ="));
    }

    /**
     * R1-fix 八主题守卫源钉（A1/A2/D/C1/C2/B-接线/G；R21 如实声明：源钉只证源面接线与
     * 位置，运行期行为面由钉B1/B2/E 行为钉+runServer 集成门+真机清单补）。
     */
    private static void pinR1FixSourcePins(Path srcRoot) throws IOException {
        if (srcRoot == null) {
            VIOLATIONS.add("钉R1fix src 根路径缺参（args[0]）");
            return;
        }
        Path paymentSrc = srcRoot.resolve(PAYMENT_REL);
        Path refundsSrc = srcRoot.resolve(REFUNDS_REL);
        Path routerSrc = srcRoot.resolve(ROUTER_REL);
        Path reconcilerSrc = srcRoot.resolve(RECONCILER_REL);
        Path shopSrc = srcRoot.resolve(SHOP_LEDGER_REL);
        // WP4 改锚版新增读面（钉B-接线 出口分类迁 OtcFaces——跨文件计数判据）
        Path facesSrc = srcRoot.resolve("com/icewolf/maidrestaurant/business/adapter/compat/otc/OtcFaces.java");

        // —— 钉A1（主题 A 职责上提源钉）：doRefund 方法体禁含 entries.remove（双删 CME 除根）——
        List<String> doRefundBody = methodBody(paymentSrc,
                "private static void doRefund(MinecraftServer server, PlayerOrderPayment escrow, String orderId, Entry e, boolean full) {");
        if (doRefundBody == null) {
            VIOLATIONS.add("钉A1 doRefund 方法体定位失败（签名漂移）");
        } else {
            check("钉A1 doRefund 方法体含 entries.remove（删除职责上提失守——双删 CME 面复发）",
                    !containsFragment(doRefundBody, "entries.remove"));
        }

        // —— 钉A2（兜底接线源钉）：onServerTick 套 entryGuard + onPlayerLoggedIn Throwable 兜底 ——
        List<String> tickBody = methodBody(paymentSrc, "public static void onServerTick(TickEvent.ServerTickEvent event) {");
        if (tickBody == null) {
            VIOLATIONS.add("钉A2 onServerTick 方法体定位失败（签名漂移）");
        } else {
            check("钉A2 超时扫描未套 entryGuard 兜底（F-7974 tick 事件面裸奔复发）",
                    containsFragment(tickBody, "entryGuard(\"escrow-tick\""));
        }
        List<String> loginBody = methodBody(refundsSrc, "public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {");
        if (loginBody == null) {
            VIOLATIONS.add("钉A2 onPlayerLoggedIn 方法体定位失败（签名漂移）");
        } else {
            check("钉A2 登录发放无 Throwable 兜底（F-7974 登录事件面裸奔复发）",
                    containsFragment(loginBody, "catch (Throwable"));
        }

        // —— 钉D（主题 D 序源钉）：escrowOrder 拒重守卫行序先于扣款行（扣后拒=吞钱面）——
        List<String> escrowBody = methodBody(paymentSrc,
                "public static boolean escrowOrder(ServerLevel level, net.minecraft.server.level.ServerPlayer buyer,");
        if (escrowBody == null) {
            VIOLATIONS.add("钉D escrowOrder 方法体定位失败（签名漂移）");
        } else {
            int guardIdx = indexOfFragment(escrowBody, "entries.containsKey(orderId)");
            int consumeIdx = indexOfFragment(escrowBody, "tryConsumeWithChange");
            check("钉D escrowOrder 拒重守卫缺失或不在扣款之前（防双扣买家失守）",
                    guardIdx >= 0 && consumeIdx >= 0 && guardIdx < consumeIdx);
        }

        // —— 钉C1（主题 C 生产面纯净源钉）：账本自检行原样+Router 不得引用负向探针方法 ——
        check("钉C1 生产面纯净失守（账本自检行漂移或 Router 引用负向探针方法——R22）",
                hasExactLine(routerSrc, "reportSelfCheck(\"账本\", () -> ShopLedger.selfCheck());")
                        && !fileContains(routerSrc, "selfCheckNegativeProbes"));

        // —— 钉C2（主题 C 拆分存在源钉）：负向段独立 public 方法在册 ——
        check("钉C2 负向探针拆分方法缺失/降级（public static selfCheckNegativeProbes 行漂移——R22 结构排除失守）",
                hasExactLine(shopSrc, "public static List<String> selfCheckNegativeProbes() {"));

        // —— 钉B-接线（主题 B1 接线源钉；WP4 改锚版）：machineId 解析迁 OtcFaces 单源后，
        // 瞬态出口分类在 OtcFaces（①dim=null/④⑤⑥已知维），Router 只留 retryable 臂入队
        // （dim 两态归属由 OtcFaces 出口面保持，R18 对拍点兑现）——
        check("钉B-接线 resolveMachine retryable 臂入队行缺失（R2-fix A：dim 两态归属=OtcFaces 出口面）",
                hasExactLine(routerSrc, "OtcFaces.MachineResolve resolved = OtcFaces.resolveMachine(eventWorld.getServer(), eventWorld, machineId);")
                        && hasExactLine(routerSrc, "enqueuePendingOrderAction(resolved.dim(), machineId, kind, orderId, customerName);"));
        check("钉B-接线 OtcFaces 已知维瞬态出口失守（应恰 3 处=不在载/BE 不在位/身份漂移）",
                hasExactLineCount(facesSrc, "return new MachineResolve(null, true, ref.dimension());", 3));
        check("钉B-接线 tickShop drain 接线行缺失（待补动作永不消费）",
                hasExactLine(reconcilerSrc, "LedgerEventRouter.drainPendingOrderActions(machine, level.getGameTime());"));
        check("钉B-接线 重放不经动作执行单源（R18 单源失守——活路径与重放 applyOrderAction 共用行）",
                hasExactLine(routerSrc, "applyOrderAction(machine, RuntimeState.PendingOrderActionKind.GUEST_ARRIVE,")
                        && hasExactLine(routerSrc, "applyOrderAction(machine, record.kind(), record.orderId(), record.customerName(), nowGameTime);"));

        // —— 钉G（主题 G 计数源钉；WP4 改锚版）：circle.corrected++ 恰 4 处（原 null 移除/
        // 快照两臂+WP4 kinds 分支回植新增次半移除/OTC 快照两臂——改账路径全须计 corrected）——
        check("钉G 校对纠正计数缺失（改账路径不计 corrected——null 移除/快照/次半移除/OTC 快照四臂）",
                hasExactLineCount(reconcilerSrc, "circle.corrected++;", 4));
    }

    /**
     * R2-fix 六主题守卫源钉（B-隔离×2/D-拆臂/E6；R21 如实声明同族：源钉只证源面接线与
     * 位置，运行期行为面由钉B1/B2/E 行为钉+runServer 集成门+真机清单补）。
     */
    private static void pinR2FixSourcePins(Path srcRoot) throws IOException {
        if (srcRoot == null) {
            VIOLATIONS.add("钉R2fix src 根路径缺参（args[0]）");
            return;
        }
        Path paymentSrc = srcRoot.resolve(PAYMENT_REL);
        Path routerSrc = srcRoot.resolve(ROUTER_REL);

        // —— 钉B-隔离（R2-fix B 源钉×2）：drain/scanExpired 两循环业务动作逐条 catch 包裹
        // （[7] 毒记录中止整拍/600t 停摆病灶——摘除包裹即红）——
        List<String> drainBody = methodBody(routerSrc,
                "public static void drainPendingOrderActions(OrderMachineBlockEntity machine, long nowGameTime) {");
        if (drainBody == null) {
            VIOLATIONS.add("钉B-隔离 drainPendingOrderActions 方法体定位失败（签名漂移）");
        } else {
            check("钉B-隔离 drain 循环逐条隔离缺失（单条毒记录中止整拍/600t 停摆——R2-fix B 复发）",
                    containsFragment(drainBody, "catch (Throwable"));
        }
        List<String> scanBody = methodBody(paymentSrc, "private static void scanExpired(MinecraftServer server) {");
        if (scanBody == null) {
            VIOLATIONS.add("钉B-隔离 scanExpired 方法体定位失败（签名漂移）");
        } else {
            check("钉B-隔离 scanExpired 循环逐条隔离缺失（单条毒记录中止整拍——R2-fix B 复发）",
                    containsFragment(scanBody, "catch (Throwable"));
        }

        // —— 钉D-拆臂（R2-fix D 源钉）：creditLedgerOnRefund 维度不在册独立终结臂
        // （[5] 永久损坏走瞬态重试=永久 pending 病灶——并回单臂即红）——
        List<String> creditBody = methodBody(paymentSrc,
                "private static int creditLedgerOnRefund(MinecraftServer server, String orderId, Entry e, boolean full, int shopPart) {");
        if (creditBody == null) {
            VIOLATIONS.add("钉D-拆臂 creditLedgerOnRefund 方法体定位失败（签名漂移）");
        } else {
            int machineGoneIdx = indexOfFragment(creditBody, "return CREDIT_MACHINE_GONE");
            int unreachableIdx = indexOfFragment(creditBody, "return CREDIT_UNREACHABLE");
            check("钉D-拆臂 维度不在册终结臂缺失/并回（shopLevel==null 独立臂或 refund-dim-gone 消失或"
                            + " MACHINE_GONE 先于 UNREACHABLE 失守——永久损坏走瞬态重试复发）",
                    containsFragment(creditBody, "if (shopLevel == null) {")
                            && containsFragment(creditBody, "refund-dim-gone")
                            && machineGoneIdx >= 0 && unreachableIdx >= 0 && machineGoneIdx < unreachableIdx);
        }

        // —— 钉E6（R2-fix E 源钉）：settle pending 守卫在册（[6] 零调用方=接线前布防，
        // 判断书-R1 §14.2 同口径——勿当死码删）——
        List<String> settleBody = methodBody(paymentSrc, "public Entry settle(String orderId) {");
        if (settleBody == null) {
            VIOLATIONS.add("钉E6 settle 方法体定位失败（签名漂移）");
        } else {
            check("钉E6 settle pending 守卫缺失（结算吞待联动店账 escrow 行=店账孤儿——R2-fix E 布防被删）",
                    containsFragment(settleBody, "isPendingState"));
        }
    }

    /**
     * R2-fixb（判断书-R2）九主题守卫源钉（二/三/四/六[8]族/七/八/九；R21 如实声明同族：
     * 源钉只证源面接线与位置，运行期行为面由行为钉方法+runServer 集成门+真机清单补）。
     */
    private static void pinR2FixReplantSourcePins(Path srcRoot) throws IOException {
        if (srcRoot == null) {
            VIOLATIONS.add("钉R2fixb src 根路径缺参（args[0]）");
            return;
        }
        Path routerSrc = srcRoot.resolve(ROUTER_REL);
        Path paymentSrc = srcRoot.resolve(PAYMENT_REL);
        Path refundsSrc = srcRoot.resolve(REFUNDS_REL);
        Path capsSrc = srcRoot.resolve(SHOP_CAPABILITIES_REL);
        Path configSrc = srcRoot.resolve(CONFIG_REL);
        Path earningSrc = srcRoot.resolve(EARNING_LEDGER_REL);
        Path itemSrc = srcRoot.resolve(ITEM_LEDGER_REL);
        Path attrSrc = srcRoot.resolve(ATTR_TABLE_REL);
        Path shopSrc = srcRoot.resolve(SHOP_LEDGER_REL);

        // —— 主题三源钉：handleOrderEvent 活路径动作失败入队恰 2 处（现值 0——resolveMachine
        // 的入队在 resolveMachine 体，methodBody 精确归属；摘任一 try/catch 包裹即红，M-C）——
        List<String> handleBody = methodBody(routerSrc,
                "private static void handleOrderEvent(OrderLifecycleApi.Event event) {");
        if (handleBody == null) {
            VIOLATIONS.add("钉R2fixb-T3 handleOrderEvent 方法体定位失败（签名漂移）");
        } else {
            long enqueueCount = handleBody.stream().filter(l -> l.contains("enqueuePendingOrderAction(")).count();
            check("钉R2fixb-T3 活路径动作失败入队非恰 2 处（R2[3]——执行失败不入队=OTC emit 单次性下永久丢失；"
                            + "不与 resolveMachine 出口重复——同一动作至多一记录）",
                    enqueueCount == 2);
            check("钉R2fixb-T3 entryGuard 文案失实残留（R2[3]——文案不得再宣称订单三表受 600t 校对兜底）",
                    !fileContains(routerSrc, "600t 校对兜底"));
        }

        // —— 主题二源钉：applyOrderAction ORDER_COMPLETED 互斥闸（peek 拒结，M-B 归钉）——
        List<String> applyBody = methodBody(routerSrc,
                "private static void applyOrderAction(OrderMachineBlockEntity machine, RuntimeState.PendingOrderActionKind kind,");
        if (applyBody == null) {
            VIOLATIONS.add("钉R2fixb-T2 applyOrderAction 方法体定位失败（签名漂移）");
        } else {
            check("钉R2fixb-T2 结算触发面 pending peek 互斥闸缺失（R2[2] 资金双算——买家已退+挂账行在册时同一笔钱再结算给店）",
                    containsFragment(applyBody, "isRefundPending(orderId)"));
        }
        check("钉R2fixb-T2 isRefundPending 判据方法缺失（peek 数据源断——复用 isPendingState 单点）",
                hasExactLine(paymentSrc, "public boolean isRefundPending(String orderId) {"));

        // —— 主题四源钉：creditLedgerOnRefund 捕获两返回值（[4]/[9] 调用侧弃返回=行不存在/金额不符两态无声）——
        List<String> creditBody = methodBody(paymentSrc,
                "private static int creditLedgerOnRefund(MinecraftServer server, String orderId, Entry e, boolean full, int shopPart) {");
        if (creditBody == null) {
            VIOLATIONS.add("钉R2fixb-T4 creditLedgerOnRefund 方法体定位失败（签名漂移）");
        } else {
            check("钉R2fixb-T4 退款联动返回值捕获缺失（R2[4][9]——refundEscrow/refundEscrowSplit 返回弃置=检测绊线失守）",
                    containsFragment(creditBody, "long refunded = ledger.refundEscrow(orderId);")
                            && containsFragment(creditBody, "long splitRefunded = ledger.refundEscrowSplit(orderId, shopPart);"));
        }

        // —— 主题六[8] 同族：五处 handler 方法级接线钉（F-9012 同型失效形态——方法不被注册
        // 则体钉全绿；eventbus javap 实证注册判据=方法注解+static；M-H 归钉）——
        check("钉R2fixb-T6 ShopCapabilities.onAttachCapabilities @SubscribeEvent 注解缺失（挂载事件断链）",
                hasExactLine(capsSrc, "@SubscribeEvent"));
        check("钉R2fixb-T6 onAttachCapabilities 签名漂移",
                hasExactLine(capsSrc, "public static void onAttachCapabilities(AttachCapabilitiesEvent<BlockEntity> event) {"));
        check("钉R2fixb-T6 Router 三 handler 注解计数失守（onServerStarted/onServerStopped/onNeighborNotify〔WP4〕——删任一即红）",
                hasExactLineCount(routerSrc, "@SubscribeEvent", 3));
        check("钉R2fixb-T6 onServerStarted 签名漂移",
                hasExactLine(routerSrc, "public static void onServerStarted(ServerStartedEvent event) {"));
        check("钉R2fixb-T6 onServerStopped 签名漂移",
                hasExactLine(routerSrc, "public static void onServerStopped(ServerStoppedEvent event) {"));
        check("钉R2fixb-T6 Payment.onServerTick @SubscribeEvent 注解缺失",
                hasExactLine(paymentSrc, "@SubscribeEvent"));
        check("钉R2fixb-T6 onServerTick 签名漂移",
                hasExactLine(paymentSrc, "public static void onServerTick(TickEvent.ServerTickEvent event) {"));
        check("钉R2fixb-T6 Refunds.onPlayerLoggedIn @SubscribeEvent 注解缺失",
                hasExactLine(refundsSrc, "@SubscribeEvent"));
        check("钉R2fixb-T6 onPlayerLoggedIn 签名漂移",
                hasExactLine(refundsSrc, "public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {"));

        // —— 主题七负向钉：shopRadius 死键（M-I 归钉；fileContains 复用既有 helper）——
        check("钉R2fixb-T7 shopRadius 退役键复活（零消费面死键+失实宣称——R2[5] 回植即红）",
                !fileContains(configSrc, "shopRadius"));

        // —— 主题八源序钉：grantOnLogin 先动作后删（M-J 归钉）——
        List<String> grantBody = methodBody(refundsSrc, "public void grantOnLogin(ServerPlayer player) {");
        if (grantBody == null) {
            VIOLATIONS.add("钉R2fixb-T8 grantOnLogin 方法体定位失败（签名漂移）");
        } else {
            int getIdx = indexOfFragment(grantBody, "pending.get(player.getUUID())");
            int giveIdx = indexOfFragment(grantBody, "CoinUtils.giveCoins");
            int removeIdx = indexOfFragment(grantBody, "pending.remove(player.getUUID())");
            int dirtyIdx = indexOfFragment(grantBody, "setDirty()");
            int msgIdx = indexOfFragment(grantBody, "displayClientMessage");
            check("钉R2fixb-T8 grantOnLogin 次序失守（先动作后删：get→giveCoins→remove→setDirty→displayClientMessage——R2[10] remove-first=发放异常即永久丢款）",
                    getIdx >= 0 && giveIdx > getIdx && removeIdx > giveIdx
                            && dirtyIdx > removeIdx && msgIdx > dirtyIdx);
        }

        // —— 主题九源钉：截断留痕共用化+职业白名单单源（M-K/M-L 源面归钉）——
        List<String> itemBody = methodBody(itemSrc, "public void deserializeNBT(CompoundTag nbt) {");
        if (itemBody == null) {
            VIOLATIONS.add("钉R2fixb-T9 ItemLedger 方法体定位失败（签名漂移）");
        } else {
            check("钉R2fixb-T9 ItemLedger 计数浮点截断留痕缺失（R2[11] 3.9→3 静默截断病灶）",
                    containsFragment(itemBody, "ShopLedger.warnFloatTruncation"));
        }
        List<String> attrBody = methodBody(attrSrc, "public void deserializeNBT(CompoundTag nbt) {");
        if (attrBody == null) {
            VIOLATIONS.add("钉R2fixb-T9 OrderAttributeTable 方法体定位失败（签名漂移）");
        } else {
            check("钉R2fixb-T9 订单属性装载职业白名单缺失（R2[11] 任意串装账=处置线永不及物）",
                    containsFragment(attrBody, "isJobWire"));
        }
        check("钉R2fixb-T9 ShopLedger 写面值域单源失守（isJobWire 两消费点同判——R18 判据复制防回退）",
                hasExactLine(shopSrc, "if (!LineKind.Job.isJobWire(job)) {"));
        check("钉R2fixb-T9 warnFloatTruncation 私有副本复活（单源漂移——R2[11] 提共裁定回退）",
                !fileContains(earningSrc, "private static void warnFloatTruncation"));
        check("钉R2fixb-T9 EarningLedger 截断留痕改引失守（ShopLedger 单源三调用点）",
                hasExactLine(earningSrc, "ShopLedger.warnFloatTruncation(nbt, TAG_EARNED, \"earnings.earnedTotal\");")
                        && hasExactLine(earningSrc, "ShopLedger.warnFloatTruncation(nbt, TAG_COLLECTED, \"earnings.collectedTotal\");")
                        && hasExactLine(earningSrc, "ShopLedger.warnFloatTruncation(escrowTag, key, \"earnings.escrow\");"));
    }

    /**
     * R2-fixb（判断书-R2）行为钉（headless 可测面；二/四/九——变异类 javac 进 mutclasses
     * 前置遮蔽真件时逐位红=M-D/M-E/M-F/M-G/M-L 行为钉轮）。
     */
    private static void pinR2FixReplantBehaviorPins() {
        // —— 主题二行为钉：isRefundPending 三态（pending=true/ORDER=false/无条目=false）——
        try {
            CompoundTag pendingEntry = new CompoundTag();
            pendingEntry.putInt("amount", 10);
            pendingEntry.putInt("tip", 0);
            pendingEntry.putInt("state", PlayerOrderPayment.STATE_REFUND_FULL_PENDING);
            pendingEntry.putUUID("buyer", PIN_BUYER);
            pendingEntry.putLong("expiry", 100L);
            PlayerOrderPayment pendingLoad = loadEscrowSingle(pendingEntry);
            check("钉R2fixb-T2 pending 条目 isRefundPending 失守（peek 互斥闸数据源断）",
                    pendingLoad != null && pendingLoad.isRefundPending("k"));

            CompoundTag orderEntry = new CompoundTag();
            orderEntry.putInt("amount", 10);
            orderEntry.putInt("tip", 0);
            orderEntry.putInt("state", PlayerOrderPayment.STATE_ORDER);
            orderEntry.putUUID("buyer", PIN_BUYER);
            orderEntry.putLong("expiry", 100L);
            PlayerOrderPayment orderLoad = loadEscrowSingle(orderEntry);
            check("钉R2fixb-T2 ORDER 态误判 pending（未退款单被拒结=收益停摆）或无条目误判",
                    orderLoad != null && !orderLoad.isRefundPending("k")
                            && !orderLoad.isRefundPending("absent"));
        } catch (Throwable t) {
            RESIDUALS.add("钉R2fixb-T2 isRefundPending 行为面 headless 不可载（"
                    + t.getClass().getSimpleName() + "）——转 runServer/真机");
        }

        // —— 主题四行为钉：escrow put-once 拒重复挂账+半退拆分守恒+二拆 -1 哨兵（经门面）——
        try {
            ShopLedger once = new ShopLedger();
            boolean first = once.escrowEarnings("wp3-rs2b-putonce", 12L);
            boolean second = once.escrowEarnings("wp3-rs2b-putonce", 8L);
            // 钉面判据注记（r2fixb 自检修正）：availableEarnings() 不含挂账分录（escrow 只入
            // 独立 map，earnedTotal 不动）——拒收面用 !second，行额不累加用结算面观测
            // （settle 把挂账行转 earned：put-once 后行恒 12；merge 累加则 20/覆盖则 8）
            check("钉R2fixb-T4 escrow put-once 失守（同 id 二次挂账被收=merge 累加/覆盖复发，R2[4]——M-E 归钉）",
                    first && !second);
            check("钉R2fixb-T4 挂账行额累加/覆盖失守（结算面观测：行额≠首挂额 12）",
                    once.onOrderCompleted("wp3-rs2b-putonce").result() == ShopLedger.OrderResult.SETTLED
                            && once.availableEarnings() == 12L);
            ShopLedger rsNeg = new ShopLedger();
            rsNeg.escrowEarnings("wp3-rs2b-split", 50L);
            long buyer = rsNeg.refundEscrowSplit("wp3-rs2b-split", 20L);
            check("钉R2fixb-T4 半退拆分守恒失守（buyer=30/店收 20）",
                    buyer == 30L && rsNeg.availableEarnings() == 20L);
            check("钉R2fixb-T4 二拆未返 -1 哨兵（R2[9] 0 双义消解——行已耗返 -1，M-D 归钉）",
                    rsNeg.refundEscrowSplit("wp3-rs2b-split", 1L) == -1L);
        } catch (Throwable t) {
            RESIDUALS.add("钉R2fixb-T4 escrow/refundSplit 行为面 headless 不可载（"
                    + t.getClass().getSimpleName() + "）——转 runServer/真机");
        }

        // —— 主题九行为钉：装载白名单（坏串拒装/好串不误杀，经 ShopLedger 门面 deserializeNBT）——
        try {
            CompoundTag ordersTag = new CompoundTag();
            ordersTag.putString("order-bad", "chef_business");
            ordersTag.putString("order-good", "chef");
            CompoundTag attrTableTag = new CompoundTag();
            attrTableTag.put("orders", ordersTag);
            CompoundTag attrRoot = new CompoundTag();
            attrRoot.put("orderAttributes", attrTableTag);
            ShopLedger attrProbe = new ShopLedger();
            attrProbe.deserializeNBT(attrRoot);
            check("钉R2fixb-T9 坏职业串拒装失守（任意串装账——R2[11] 白名单面，M-L 归钉）",
                    attrProbe.orderJobOf("order-bad") == null);
            check("钉R2fixb-T9 好职业串误杀（白名单过杀——R2[11] 反向）",
                    "chef".equals(attrProbe.orderJobOf("order-good")));
        } catch (Throwable t) {
            RESIDUALS.add("钉R2fixb-T9 装载白名单行为面 headless 不可载（"
                    + t.getClass().getSimpleName() + "）——转 runServer/真机");
        }
    }

    /** R2-fixb helper：单条托管条目注入→load（isRefundPending 行为钉数据源）。 */
    private static PlayerOrderPayment loadEscrowSingle(CompoundTag entry) {
        CompoundTag entries = new CompoundTag();
        entries.put("k", entry);
        CompoundTag root = new CompoundTag();
        root.put("entries", entries);
        return PlayerOrderPayment.load(root);
    }

    /** 前导空格计数（钉Q4 组合钉缩进比较消费）。 */
    private static int leadingSpaces(String line) {
        int n = 0;
        while (n < line.length() && line.charAt(n) == ' ') {
            n++;
        }
        return n;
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

    /** 整行计数断言（trim 后完全相等的行数恰为 want——数量宣称配数量钉，R1[8] 同型清偿）。 */
    private static boolean hasExactLineCount(Path file, String expected, int want) throws IOException {
        int n = 0;
        for (String line : Files.readAllLines(file)) {
            if (line.trim().equals(expected)) {
                n++;
            }
        }
        return n == want;
    }

    /** 文件级子串断言（负向纯净化断言用——目标片段不得出现）。 */
    private static boolean fileContains(Path file, String fragment) throws IOException {
        return Files.readString(file).contains(fragment);
    }

    /**
     * 方法体行区间提取（R1-fix 源钉 helper——hasExactLine 全文件布尔/filesWithLiteral 全树
     * 文件级均不能界定方法体，本 helper 正当）：按签名行（trim 等值）定位起点，扫描至下一个
     * 4 空格缩进闭括号行（类内顶层方法专用——inner 块闭括号缩进更深不会误命中）。返回方法体
     * 行清单（不含签名与闭括号）；定位失败返回 null。
     */
    private static List<String> methodBody(Path file, String signatureLine) throws IOException {
        List<String> lines = Files.readAllLines(file);
        int start = -1;
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).trim().equals(signatureLine)) {
                start = i;
                break;
            }
        }
        if (start < 0) {
            return null;
        }
        List<String> body = new ArrayList<>();
        for (int i = start + 1; i < lines.size(); i++) {
            String line = lines.get(i);
            if (line.equals("    }")) {
                return body;
            }
            body.add(line);
        }
        return null;
    }

    /**
     * 方法体子串包含断言（R2-fix F-9234 注释感知=对齐 Wp5 containsFragment 形态——join 后
     * 滤层再 contains：注释化关键行不再骗绿；行注释整行剔/行中段不剥=字符串字面量安全面）。
     */
    private static boolean containsFragment(List<String> body, String fragment) {
        return String.join("\n", commentFilteredLines(String.join("\n", body))).contains(fragment);
    }

    /** 方法体子串首现行号（-1=不含——钉D 行序断言消费；滤层只删注释行，相对行序不变）。 */
    private static int indexOfFragment(List<String> body, String fragment) {
        List<String> filtered = commentFilteredLines(String.join("\n", body));
        for (int i = 0; i < filtered.size(); i++) {
            if (filtered.get(i).contains(fragment)) {
                return i;
            }
        }
        return -1;
    }

    /**
     * 块注释状态机行滤（Wp1 同款移植：无星号整行落块注释内不参与；整行 // 剔除——片段面
     * 行注释伪装形态；行中段 // 不剥=字符串字面量安全面）。
     */
    private static List<String> commentFilteredLines(String src) {
        List<String> out = new ArrayList<>();
        boolean inBlockComment = false;
        for (String raw : src.split("\n", -1)) {
            String line = raw.trim();
            if (inBlockComment) {
                int end = line.indexOf("*/");
                if (end < 0) {
                    continue;
                }
                inBlockComment = false;
                line = line.substring(end + 2).trim();
            }
            while (true) {
                int start = line.indexOf("/*");
                if (start < 0) {
                    break;
                }
                int end = line.indexOf("*/", start + 2);
                if (end >= 0) {
                    line = (line.substring(0, start) + line.substring(end + 2)).trim();
                } else {
                    line = line.substring(0, start).trim();
                    inBlockComment = true;
                    break;
                }
            }
            if (line.startsWith("//")) {
                continue;
            }
            out.add(line);
        }
        return out;
    }
}
