package com.icewolf.maidrestaurant.business.adapter.compat.otc;

import com.icewolf.maidrestaurant.business.domain.OrderPaperPort;
import com.icewolf.maidrestaurant.business.domain.PrecookTargets;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.ToIntFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * V5neo-WP4 OTC 桥件面判别钉自检（src/test plain main；gradle {@code selfCheckV5Wp4} 任务跑；
 * 形态沿 SelfCheckV5Wp1/Wp2/Wp3 方法学，红拍纪律=R23 副本制——变异只落临时副本，源文件与
 * 构建产物零接触）。
 *
 * <p>防护面（R21 如实声明）：①端口行为面（headless 直调）=<b>缺口算式 gap 三态+超满足/
 * 超在途钳正</b>（OrderPaperPort.gap——账房端口表裁决单点）、<b>垫底让位判据四格真值表</b>
 * （precookYields）、<b>幂等键 UUID 派生确定性</b>（requestSource——UUID 直解/nameUUIDFromBytes
 * 双臂+空参大声抛）、PrecookTargets 自检（读写/NBT 往返/坏档三型+数值但非 int 截断面
 * ——直迁件自带钉面）；②桥件源钉（文本面）=OtcFaces 六出口形态（①dim-null retryable 恰 1/
 * ④⑤⑥已知维 retryable 恰 3/②③永久恰 2+isLoaded 闸+身份漂移臂+归属卫生界）、双拦 mixin
 * （mayPlace/mayPickup 双守卫+双 setReturnValue+json 双条目声明）、捕获三路（captureAtCounter/
 * captureAtClip 入口行+Router 捕获接线行+幂等刷新臂）、撤纸锚（PACKED 独立臂+COMPLETED/
 * EXPIRED 兜底臂随动作单源+静默臂 WARN+摘纸循环+双 Bus cancel）、圈末巡检接缝（Reconciler
 * 接线行+audit 核销双 cancel+产单行+圈楔死弃圈守卫）、读写分流（冰箱全开三闸/操作台禁取
 * 禁报/纸专槽拒收/槽 1..12/priority 6）、kinds 七键+七组 if↔return 相邻对（互换防，R3-fix
 * 主题 L 重建——原计数形态对互换零区分力见 F-8221）+每 return 恰 1 处计数（替换/重复防）、
 * 配对几何（WP9 机械同步=isWingNeighbor 翼几何恒等式+translator/faces/reconciler wingCoreOf
 * 接线行+四生产文件禁形 NOCOMPOSE，R3-fix 主题 I 后继；PROC-getID/SETUP-处理器注册两钉随
 * 0.5.3 C6 注册路由概念废除登记不重建——getProcessor 通道防线=runServer 门宿主直调生效）、
 * 撤纸空 id 防御闸（R3-fix 主题 J）、入口 1/2（kind null
 * 早退/counter 臂/双架短路/店归属解析/次半早退/recordBusiness 接线）、注册面（ForkOrderPaper
 * 物品行/PRECOOK_TARGETS 行/OtcSetup enqueueWork+mod bus 自动推断〔21.1.251〕）、纸面
 * NBT 键五常量+readSpec 幂等键校验+foods 精确判型+foods 跳过 DEBUG 观测腿（R3-fix 主题 K）、
 * 账本读面（positionsOfKind/countOfKind 双层声明+counts 精确判型）。不可静态钉面（残余，防线=runServer 集成门/真机清单）：生产面
 * mixin apply（SlotItemHandler 映射）、GUI 放/拿/换三动作与 creative 行为（施工定⑫真机）、
 * 捕获①③动作点（WP6/WP7）、配方树真世界配方面（RecipeCacheBuilder 依赖数据包）、预制巡检
 * 端到端、撤纸真机时序（PACKED 先于清纸槽）、让位行为面与毒纸注入（需 BE/宿主）。</p>
 *
 * <p>红变异逐钉命名（WP4 红拍 harness M1..M16 实跑定版账面；2026-11-28 红拍 16 轮全绿=归钉精确）：
 * M1 gap 正门 if(g&gt;0)→if(true)=钉PORT-gap 两格（超满足+超在途）+2；M2 gap 算式减→加=正缺口格 +1；
 * M3 yield 删合取=钉PORT-yield +1；M4 requestSource UUID 直解臂改派生=钉PORT-source 直解格 +1；
 * M5 空参守卫 if(false)=钉PORT-source 空参格 +1；M6 PrecookTargets put 值域守卫=钉PRECOOK +1；
 * M7 OtcStorage count 不报告行改写=钉STORAGE-count +1；M8 GuardMixin 删 mayPickup 守卫体=钉GUARD
 * mayPickup 格+双拒计数格 +2；M9 Router 删 retryable 入队臂=Wp3 钉B-接线改锚版 +1（Wp4 零增量）；
 * M10 OtcSetup 删处理器注册行=钉SETUP +1；M11 Reconciler 删巡检接线行（finishCircle seam 行）=
 * 钉AUDIT-接缝 +1；M12 OrderTranslator 删摘纸行=钉WITHDRAW 摘纸计数格 +1；M13 mixins.json 删
 * GuardMixin 条目=钉GUARD-json +1；M14 readSpec 幂等键校验 if(false)=钉PAPER-NBT +1；M15 次半
 * 判定行改写=钉KINDS-次半 +1；M16 captureAtCounter 双文件重命名（签名行+Router 调用点同步）=
 * 钉CAPTURE-路①②+钉CAPTURE-Router 接线行双锚 +2。原拟「零需求键」格=复合门钉（d≤0 需求门与
 * g&gt;0 正门联合排除，单一变异不可红=R23 判别力不达标）随批摘除；两轮实证校正留痕（错账修账面
 * 不修钉）：钉PORT-gap 用例断言初版误写 apple=2（在途=0 应为 3）；钉AUDIT-接缝初版只锚内层
 * 调用行（外层 seam 行删除不红）改双锚。</p>
 *
 * <p>R2-fix 新增变异账面（M17..M27，同日红拍续谱；主题 A~H+随批钉面）：M17 纸面判据三连
 * （isCounterCapture 判据体改 hasExec+satisfiedOf 回退 !hasExec+deliveryTargets 回退组合式）
 * =钉PAPER-CAPTURE 源钉+真值表+钉PROC-CAPTURE+钉PROC-TARGETS +4；M18 insertPaper 删让位臂=
 * 钉PROC-INSERT-YIELD +1；M19 OtcFaces 删归属卫生界块=钉OtcFaces-RADIUS +1；M20 Router 删
 * COMPLETED 撤纸臂=钉WITHDRAW-COMPLETED/EXPIRED 计数格 +1；M21 OrderTranslator 删 core 缺位臂
 * WARN=钉WITHDRAW-SILENT 计数格 +1；M22 process 改直调（摘 entryGuard 包裹）=钉PROC-GUARD +1；
 * M23 判型三连（PrecookTargets/ItemLedger/ForkOrderPaper readSpec TAG_INT→TAG_ANY_NUMERIC）=
 * 钉LEDGER-TAGINT+钉PAPER-FOODS-TAGINT +2（钉PRECOOK 截断用例并入 M6 起已红的聚合检查
 * =增量零——实证校正留痕：截断路径红证=首跑 joml 缺类栈轨迹证明 DoubleTag.getAsInt 经
 * deserializeNBT 执行+钉PRECOOK 聚合红在位；错账修账面不修钉）；M24 Reconciler 删 catch 内
 * dropCircle=钉RECON-DROPCIRCLE 计数格 +1；M25 注释化/翻转四连（GUARD mayPlace 行注释化+
 * SETUP 注册行注释化+count/extract 双闸条件翻转）=四源钉 +4；M26 补钉四连（删 recordBusiness
 * 接线行+删 request.source 行+captureAtCounter false→true+snapshotMiss 臂改 null）=四源钉 +4；
 * M27 MAX_N 16→15+KINDS return 替换（ORDER_MACHINE→COUNTERTOP）=钉PRECOOK-MAXN+钉KINDS-RETURN
 * 计数腿 +2，终态累积 Wp4 RED=40（Wp3 恒 1 自 M10 起）。〔R3-fix 勘误 F-8221：本段原记「KINDS
 * return 行互换」有误——R2 验真 harness 源码实证=替换型，真互换在旧计数钉下恒绿；历史 +2/40
 * 数值=旧单检口径的原样记录不改写，钉KINDS-RETURN 已重建为相邻对+计数双腿（见下段）。</p>
 *
 * <p>R3-fix 新增变异账面（M28..M37，主题 I/J/K/L 钉面）：M28 translator 撤纸链条件行改回
 * pairingPos().below() 错形=钉COREPOS-SITES+钉PAIRING-NOCOMPOSE-TR +2；M29 捕获链条件行同改=
 * 同两钉已红增量零（先红保持，RED=43）；M30 corePosOf 返回改 above=钉COREPOS-INV +1；M31
 * Reconciler 改回 raw below=钉COREPOS-AUDIT+钉PAIRING-NOCOMPOSE-RECON +2；M32 OtcFaces 同改=
 * 钉COREPOS-FACES+钉PAIRING-NOCOMPOSE-FACES +2；M33 ForkOrderProcessor 注入 pairingPos(machine
 * 字面=钉PAIRING-NOCOMPOSE-PROC +1；M34 withdraw-no-id 守卫 if(false)=钉WITHDRAW-NOID-GUARD
 * 计数 2→1 +1；M35 删 foodsOf 错型 DEBUG 行=钉PAPER-FOODS-DEBUG +1（累积终态 51）。M36/M37=
 * <b>对照轮</b>（副本全量重置后单变异实跑，非累积阶梯）：M36 真·互换（SHELF↔PLATE_SHELF
 * return 行对调）=钉KINDS-RETURN-PAIR 红、计数腿恒绿（RED=1——R20 命名变异「行互换」自此可红
 * 的区分力直接证明）；M37 替换型重跑（M27 的 KINDS 元组原样）=相邻对+计数双腿红（RED=2，
 * 订正后账面与实现自洽的对照）。钉KINDS-RETURN 拆双腿后 M27 替换变异连带相邻对腿：累积账面
 * M27=41（MAXN+COUNT+PAIR 各 +1；历史 40=旧单检口径不改写，错账修账面留痕）。</p>
 *
 * <p>用法：gradlew selfCheckV5Wp4；args[0]=src/main/java 根（红拍副本树传副本根，缺参=
 * 接线钉记红）；args[1]=maid_restaurant_business.mixins.json 路径。</p>
 */
public final class SelfCheckV5Wp4 {
    private static final List<String> VIOLATIONS = new ArrayList<>();
    private static final List<String> RESIDUALS = new ArrayList<>();

    private static final String PKG = "com/icewolf/maidrestaurant/business";
    private static final String PORT_REL = PKG + "/domain/OrderPaperPort.java";
    private static final String PRECOOK_REL = PKG + "/domain/PrecookTargets.java";
    private static final String RUNTIME_REL = PKG + "/domain/RuntimeState.java";
    private static final String ITEM_LEDGER_REL = PKG + "/domain/ledger/ItemLedger.java";
    private static final String SHOP_LEDGER_REL = PKG + "/domain/ledger/ShopLedger.java";
    private static final String OTC_REL = PKG + "/adapter/compat/otc";
    private static final String MIXIN_REL = PKG + "/adapter/mixin";
    private static final String LEDGER_REL = PKG + "/adapter/ledger";
    private static final String REGISTRY_REL = PKG + "/adapter/registry";

    private SelfCheckV5Wp4() {
    }

    /** 单钉断言（违例记名）。 */
    private static void check(String name, boolean ok) {
        if (!ok) {
            VIOLATIONS.add(name);
        }
    }

    /**
     * 源文件整行等值断言（trim 后任一行完全相等——防注释骗过 contains 口径，F-9048；
     * R2-fix 主题 G：自 Wp2 :230-238 口径回退修复，碎片段锚一律改整行）。
     */
    private static boolean hasExactLine(String src, String line) {
        return src.lines().map(String::trim).anyMatch(line::equals);
    }

    /** 源文件整行计数断言（trim 后整行相等计数——同 F-9048 口径）。 */
    private static int countLines(String src, String line) {
        int n = 0;
        for (String s : src.lines().toArray(String[]::new)) {
            if (s.trim().equals(line)) {
                n++;
            }
        }
        return n;
    }

    /**
     * 相邻对断言（R3-fix 主题 L）：if 行的下一非空行恰为 return 行（trim 整行等值——F-9048
     * 整行口径延伸）。countLines 位置无关故对 return 行互换零区分力（F-8221），本助手补齐
     * 相邻维；if 行按首现一处判定（kindOf 七组 if 行各恰 1 处由钉KINDS 计数面保）。
     */
    private static boolean hasAdjacentPair(String src, String ifLine, String returnLine) {
        String[] lines = src.lines().toArray(String[]::new);
        for (int i = 0; i < lines.length - 1; i++) {
            if (lines[i].trim().equals(ifLine)) {
                for (int j = i + 1; j < lines.length; j++) {
                    if (!lines[j].trim().isEmpty()) {
                        return lines[j].trim().equals(returnLine);
                    }
                }
            }
        }
        return false;
    }

    /**
     * 首个语句片段前禁提前 return（F-8226 随批清偿——kindOf 首部 {@code if(true)return null}
     * 零区分力病灶：签名行后至首个 if 行之间不得出现 return 开头行，方法首部短路=七组
     * if-return 对全部死码而既有相邻对/计数腿恒绿）。签名缺失=false（定位失败响面）。
     */
    private static boolean noEarlyReturnBefore(String src, String signatureLine, String firstStmtFrag) {
        String[] lines = src.lines().toArray(String[]::new);
        int sig = -1;
        for (int i = 0; i < lines.length; i++) {
            if (lines[i].trim().equals(signatureLine)) {
                sig = i;
                break;
            }
        }
        if (sig < 0) {
            return false;
        }
        for (int i = sig + 1; i < lines.length; i++) {
            String t = lines[i].trim();
            if (t.startsWith(firstStmtFrag)) {
                return true;
            }
            if (t.startsWith("return")) {
                return false;
            }
        }
        return false;
    }

    public static void main(String[] args) throws Exception {
        Path srcRoot = args.length > 0 ? Path.of(args[0]) : null;
        Path mixinsJson = args.length > 1 ? Path.of(args[1]) : null;

        pinPortBehavior();
        pinPrecookTargets();
        pinPairingCorePos();
        pinOtcFaces(srcRoot);
        pinStorage(srcRoot);
        pinPaperAndProcessor(srcRoot);
        pinTranslator(srcRoot);
        pinEntry12(srcRoot);
        pinGuardMixin(srcRoot, mixinsJson);
        pinSetupAndRegistry(srcRoot);
        pinLedgerReadFaces(srcRoot);

        RESIDUALS.add("生产面 mixin apply/GUI 放拿换三动作+creative（施工定⑫）/捕获①③动作点（WP6/WP7）/"
                + "配方树真世界配方面/预制巡检端到端/撤纸真机时序/让位行为面与毒纸注入（需 BE 与宿主）/"
                + "readSpec 错型行为面（ItemStack 载荷需 FML 上下文——Bootstrap/裸 Item 双拍实证 headless 不可构造，R3-fix T7 源钉+M23 截断路径红证代偿）/"
                + "卫生界 16 格真机校准：headless 不可静态证——"
                + "防线=runServer 集成门与真机清单（WP8）");

        if (VIOLATIONS.isEmpty()) {
            System.out.println("SelfCheckV5Wp4 GREEN: 0 项违规（" + RESIDUALS.size() + " 项残余声明）");
        } else {
            for (String v : VIOLATIONS) {
                System.out.println("  [RED] " + v);
            }
            System.out.println("SelfCheckV5Wp4 RED: " + VIOLATIONS.size() + " 项违规");
        }
        for (String r : RESIDUALS) {
            System.out.println("  [RESIDUAL] " + r);
        }
        if (!VIOLATIONS.isEmpty()) {
            System.exit(1);
        }
    }

    // ============ ①端口行为面（headless 直调）============

    private static void pinPortBehavior() {
        Map<String, Integer> demand = new LinkedHashMap<>();
        demand.put("minecraft:apple", 5);
        demand.put("minecraft:bread", 0);
        demand.put("minecraft:cookie", 3);
        ToIntFunction<String> satisfied = id -> "minecraft:apple".equals(id) ? 2 : 0;
        Map<String, Integer> inflight = Map.of("minecraft:cookie", 1);
        Map<String, Integer> g = OrderPaperPort.gap(demand, satisfied, inflight);
        check("钉PORT-gap 正缺口算式失守（需求−已满足−在途：apple=5−2−0=3，cookie=3−0−1=2）", g.size() == 2
                && g.get("minecraft:apple") != null && g.get("minecraft:apple") == 3
                && g.get("minecraft:cookie") != null && g.get("minecraft:cookie") == 2);
        check("钉PORT-gap 超满足未钳正（已满足≥需求应无格）", OrderPaperPort.gap(
                Map.of("minecraft:apple", 5), id -> 7, Map.of()).isEmpty());
        check("钉PORT-gap 超在途未钳正（在途≥净缺口应无格）", OrderPaperPort.gap(
                Map.of("minecraft:apple", 5), id -> 2, Map.of("minecraft:apple", 3)).isEmpty());

        check("钉PORT-yield 真值表失守（预制∧有未清 OTC 纸才让位）",
                OrderPaperPort.precookYields(true, true)
                        && !OrderPaperPort.precookYields(true, false)
                        && !OrderPaperPort.precookYields(false, true)
                        && !OrderPaperPort.precookYields(false, false));

        UUID parsed = OrderPaperPort.requestSource("00000000-0000-0000-0000-00000000abcd");
        check("钉PORT-source UUID 串直解臂失守", parsed.equals(UUID.fromString("00000000-0000-0000-0000-00000000abcd")));
        UUID derived = OrderPaperPort.requestSource("dd000001");
        check("钉PORT-source 非串派生确定性失守（同键恒同 UUID）",
                derived.equals(UUID.nameUUIDFromBytes("dd000001".getBytes(java.nio.charset.StandardCharsets.UTF_8)))
                        && derived.equals(OrderPaperPort.requestSource("dd000001")));
        boolean threw = false;
        try {
            OrderPaperPort.requestSource("");
        } catch (IllegalArgumentException expected) {
            threw = true;
        }
        check("钉PORT-source 空参未大声抛（IllegalArgumentException）", threw);
    }

    private static void pinPrecookTargets() {
        List<String> violations = PrecookTargets.selfCheck();
        check("钉PRECOOK 直迁件自检失守（读写/NBT 往返/坏档三型+数值但非 int 截断面任一红）", violations.isEmpty());
    }

    /** 配对几何行为钉（WP9 左右紧邻机械同步——headless 纯数学直调；先例=Wp2 钉P2 翼几何直调形态）。 */
    private static void pinPairingCorePos() {
        BlockPos core = new BlockPos(1, 2, 3);
        Direction facing = Direction.NORTH;
        check("钉COREPOS-INV 翼几何恒等式失守（WP9——两翼位 true/旧叠放位 above 与同格与非翼邻 false）",
                OtcPairing.isWingNeighbor(core, facing, core.relative(facing.getClockWise()))
                        && OtcPairing.isWingNeighbor(core, facing, core.relative(facing.getCounterClockWise()))
                        && !OtcPairing.isWingNeighbor(core, facing, core.above())
                        && !OtcPairing.isWingNeighbor(core, facing, core)
                        && !OtcPairing.isWingNeighbor(core, facing, core.relative(facing)));
    }

    // ============ ②桥件源钉（文本面）============

    private static String readOrNull(Path p) {
        try {
            return Files.readString(p);
        } catch (IOException e) {
            return null;
        }
    }

    private static void pinOtcFaces(Path srcRoot) throws IOException {
        if (srcRoot == null) {
            VIOLATIONS.add("钉ROUTER-MIG src 根路径缺参（args[0]）");
            return;
        }
        String faces = readOrNull(srcRoot.resolve(OTC_REL + "/OtcFaces.java"));
        String router = readOrNull(srcRoot.resolve(LEDGER_REL + "/LedgerEventRouter.java"));
        check("钉ROUTER-MIG OtcFaces 文件缺失", faces != null && router != null);
        if (faces == null || router == null) {
            return;
        }
        check("钉ROUTER-MIG Router 未走 OtcFaces 单源调用行", hasExactLine(faces,
                "public static MachineResolve resolveMachine(MinecraftServer server, ServerLevel eventWorld,")
                && hasExactLine(router, "OtcFaces.MachineResolve resolved = OtcFaces.resolveMachine(eventWorld.getServer(), eventWorld, machineId);"));
        check("钉OtcFaces-出口① dim=null retryable 臂形态失守（应恰 1 处=候选空归属未知）",
                countLines(faces, "return new MachineResolve(null, true, null);") == 1);
        check("钉OtcFaces-出口②③永久歧义臂失守（应恰 3 处=同维真冲突+无信号歧义+helper 维度键坏，弃事件不入队——WP9-fix T-B 对称化后）",
                countLines(faces, "return new MachineResolve(null, false, null);") == 3);
        check("钉OtcFaces-出口④⑤⑥已知维 retryable 臂失守（应恰 3 处）",
                countLines(faces, "return new MachineResolve(null, true, ref.dimension());") == 3);
        check("钉OtcFaces-isLoaded 纯查询闸缺失（F-7977）",
                hasExactLine(faces, "if (machineLevel == null || !machineLevel.isLoaded(machinePos)) {"));
        check("钉OtcFaces-身份漂移臂缺失（F-7821 简形）",
                hasExactLine(faces, "if (machineId > 0 && machine.getMachineId() > 0 && machineId != machine.getMachineId()) {"));
        check("钉OtcFaces-冰箱反射单点探针缺失（upperInventory 私有字段名漂移）",
                hasExactLine(faces, "upper = RefrigeratorBlockEntity.class.getDeclaredField(\"upperInventory\");"));
        check("钉OtcFaces-店归属配对判据缺失（WP9-fix T-A isLockedPairing 锁定判据谓词单行形态）",
                hasExactLine(faces, "if (!OtcPairing.isLockedPairing(core, machinePos)) {"));
        check("钉OtcFaces-最近配对机平局取小 posLong 失守",
                hasExactLine(faces, "if (dist < bestDist || (dist == bestDist && machinePosLong < bestPosLong)) {"));
        check("钉OtcFaces-RADIUS 归属卫生界缺失/漂移（主题 B——16 格过渡裁决非店界，越界不选）",
                countLines(faces, "private static final int ATTRIBUTION_RADIUS_SQR = 16 * 16;") == 1
                        && countLines(faces, "if (dist > ATTRIBUTION_RADIUS_SQR) {") == 1);
        check("钉COREPOS-FACES 归属校对反查改引失守（主题 I 同族收编后 WP9 机械同步——machine→core=wingCoreOf 单源）",
                hasExactLine(faces, "RestaurantCoreBlockEntity core = OtcPairing.wingCoreOf(level, machinePos);"));
        check("钉PAIRING-NOCOMPOSE-FACES 配对几何散写禁形失守（.below()/.above()/pairingPos(machine 字面——几何只住 OtcPairing）",
                !faces.contains(".below()") && !faces.contains(".above()") && !faces.contains("pairingPos(machine"));
    }

    private static void pinStorage(Path srcRoot) throws IOException {
        if (srcRoot == null) {
            return;
        }
        String storage = readOrNull(srcRoot.resolve(OTC_REL + "/OtcStorage.java"));
        check("钉STORAGE OtcStorage 文件缺失", storage != null);
        if (storage == null) {
            return;
        }
        check("钉STORAGE-register 双面注册行缺失（otc_fridge+otc_counter）",
                hasExactLine(storage, "new FaceStorage(Face.REFRIGERATOR));")
                        && hasExactLine(storage, "new FaceStorage(Face.COUNTERTOP));"));
        check("钉STORAGE-count 操作台不报告臂缺失（禁取存储不进 source 候选——静默蒸发链防线）",
                hasExactLine(storage, "return 0; // 操作台不报告可服务菜品 count（禁取存储不进前置 source 候选——防静默蒸发链）"));
        check("钉STORAGE-COUNT-GATE count 闸条件行缺失（操作台/非服维度恒 0——翻转即入前台候选面）",
                hasExactLine(storage, "if (face != Face.REFRIGERATOR || !(level instanceof ServerLevel serverLevel)) {"));
        check("钉STORAGE-extract 操作台禁取臂缺失",
                hasExactLine(storage, "return List.of(); // 操作台禁取（分流矩阵）；amount<=0 空集"));
        check("钉STORAGE-EXTRACT-GATE extract 闸条件行缺失（操作台/amount<=0 空集）",
                hasExactLine(storage, "if (face != Face.REFRIGERATOR || amount <= 0) {"));
        check("钉STORAGE-insert 纸专槽拒收臂缺失（OTC ORDER 纸永不入存储面）",
                hasExactLine(storage, "if (stack.is(cn.breezeth.ordertocook.registry.ModItems.ORDER.get())) {"));
        check("钉STORAGE-insert 冰箱食物闸缺失（OTC isAllowedFoodStorage 判据）",
                hasExactLine(storage, "if (!RefrigeratorBlockEntity.isAllowedFoodStorage(stack)) {"));
        check("钉STORAGE-insert 操作台槽 1..12 面（槽 0=纸专槽永拒）",
                hasExactLine(storage, "firstFitInsert(slots, remain, simulate, 1, slots.size());"));
        check("钉STORAGE-priority 殿后值漂移（采纳账=6 殿后 CommonStorage(5)）",
                hasExactLine(storage, "return 6; // 殿后 CommonStorage(5)/CreativeCrate(4)——采纳账"));
        check("钉KINDS 七键分类面缺失（ORDER_MACHINE/COUNTERTOP/REFRIGERATOR/DISHWASHER/SHELF/PLATE_SHELF/FOOD_PLATE）",
                hasExactLine(storage, "if (block == ModBlocks.ORDER_MACHINE.get()) {")
                        && hasExactLine(storage, "if (block == ModBlocks.COUNTERTOP.get()) {")
                        && hasExactLine(storage, "if (block == ModBlocks.REFRIGERATOR.get()) {")
                        && hasExactLine(storage, "if (block == ModBlocks.DISHWASHER.get()) {")
                        && hasExactLine(storage, "if (block == ModBlocks.SHELF.get()) {")
                        && hasExactLine(storage, "if (block == ModBlocks.PLATE_SHELF.get()) {")
                        && hasExactLine(storage, "if (block == ModBlocks.FOOD_PLATE_DISPLAY.get()) {"));
        check("钉KINDS-RETURN-PAIR 七组 if↔return 相邻对失守（互换防——R3-fix 主题 L 重建，原计数形态对互换零区分力见 F-8221）",
                hasAdjacentPair(storage, "if (block == ModBlocks.ORDER_MACHINE.get()) {", "return ShopBlockKind.ORDER_MACHINE;")
                        && hasAdjacentPair(storage, "if (block == ModBlocks.COUNTERTOP.get()) {", "return ShopBlockKind.COUNTERTOP;")
                        && hasAdjacentPair(storage, "if (block == ModBlocks.REFRIGERATOR.get()) {", "return ShopBlockKind.REFRIGERATOR;")
                        && hasAdjacentPair(storage, "if (block == ModBlocks.DISHWASHER.get()) {", "return ShopBlockKind.DISHWASHER;")
                        && hasAdjacentPair(storage, "if (block == ModBlocks.SHELF.get()) {", "return ShopBlockKind.SHELF;")
                        && hasAdjacentPair(storage, "if (block == ModBlocks.PLATE_SHELF.get()) {", "return ShopBlockKind.PLATE_SHELF;")
                        && hasAdjacentPair(storage, "if (block == ModBlocks.FOOD_PLATE_DISPLAY.get()) {", "return ShopBlockKind.FOOD_PLATE;"));
        check("钉KINDS-RETURN-COUNT 每 return 恰 1 处失守（替换/重复防——与相邻对腿互补，各守各宣称的变异形态）",
                countLines(storage, "return ShopBlockKind.ORDER_MACHINE;") == 1
                        && countLines(storage, "return ShopBlockKind.COUNTERTOP;") == 1
                        && countLines(storage, "return ShopBlockKind.REFRIGERATOR;") == 1
                        && countLines(storage, "return ShopBlockKind.DISHWASHER;") == 1
                        && countLines(storage, "return ShopBlockKind.SHELF;") == 1
                        && countLines(storage, "return ShopBlockKind.PLATE_SHELF;") == 1
                        && countLines(storage, "return ShopBlockKind.FOOD_PLATE;") == 1);
        check("钉KINDS-NOEARLY kindOf 首部提前 return 禁形失守（F-8226 随批清偿——首部短路=七组 if-return 对全死码而相邻对/计数腿恒绿）",
                noEarlyReturnBefore(storage, "public static ShopBlockKind kindOf(Block block) {", "if (block =="));
        check("钉KINDS-ledgerKey 单源方法缺失", hasExactLine(storage, "public String ledgerKey() {"));
        check("钉KINDS-次半判定缺失（F-7980 冰箱 UPPER 半）",
                hasExactLine(storage, "&& state.getValue(RefrigeratorBlock.HALF) == DoubleBlockHalf.UPPER;"));
        check("钉STORAGE-snapshotMiss BE 缺位/类型不符快照失败臂缺失（F-7979 节流 WARN 面）",
                hasExactLine(storage, "? stackCounts(machine.getItems()) : snapshotMiss(level, pos, kind, be);"));
    }

    private static void pinPaperAndProcessor(Path srcRoot) throws IOException {
        if (srcRoot == null) {
            return;
        }
        String paper = readOrNull(srcRoot.resolve(OTC_REL + "/ForkOrderPaper.java"));
        String processor = readOrNull(srcRoot.resolve(OTC_REL + "/ForkOrderProcessor.java"));
        String reconciler = readOrNull(srcRoot.resolve(LEDGER_REL + "/LedgerReconciler.java"));
        check("钉PAPER/PROC 文件缺失", paper != null && processor != null && reconciler != null);
        if (paper == null || processor == null || reconciler == null) {
            return;
        }
        check("钉PAPER-NBT 键面五常量缺失/漂移",
                hasExactLine(paper, "public static final String TAG_ORDER_ID = \"fork_order_id\";")
                        && hasExactLine(paper, "public static final String TAG_FOODS = \"fork_foods\";")
                        && hasExactLine(paper, "public static final String TAG_EXEC = \"fork_exec\";")
                        && hasExactLine(paper, "public static final String TAG_CORE = \"fork_core\";")
                        && hasExactLine(paper, "public static final String TAG_TO_FRIDGE = \"fork_to_fridge\";"));
        check("钉PAPER-NBT readSpec 幂等键校验缺失（缺键=解析失败大声面）",
                hasExactLine(paper, "if (!tag.contains(TAG_ORDER_ID, CompoundTag.TAG_STRING)) {"));
        check("钉PAPER-NBT 预制纸无 exec 构造臂缺失",
                hasExactLine(paper, "return build(orderId.toString(), snapshotFoods, null, corePosLong, true);"));
        check("钉PAPER-CAPTURE isCounterCapture 判据单源失守（主题 A——操作台捕获纸=hasExec∧!toFridge）",
                countLines(paper, "return this.hasExec && !this.toFridge;") == 1);
        check("钉PAPER-FOODS-TAGINT foods 判型精度失守（主题 E——精确 TAG_INT 禁数值非 int 截断装正常）",
                countLines(paper, "if (list.contains(key, CompoundTag.TAG_INT)) {") == 2);
        check("钉PAPER-FOODS-DEBUG foods 跳过观测腿缺失（主题 K——错型/非正值 DEBUG 留痕四处，宣称成真）",
                hasExactLine(paper, "LOGGER.debug(\"[mrb] 配对纸 foods 条目错型跳过（非 TAG_INT，禁截断装正常）：orderId={} key={}\", orderId, key);")
                        && hasExactLine(paper, "LOGGER.debug(\"[mrb] 配对纸 foods 条目非正值跳过：orderId={} key={} count={}\", orderId, key, count);")
                        && hasExactLine(paper, "LOGGER.debug(\"[mrb] 配对纸 foods 条目错型跳过（非 TAG_INT，禁截断装正常）：key={}\", key);")
                        && hasExactLine(paper, "LOGGER.debug(\"[mrb] 配对纸 foods 条目非正值跳过：key={} count={}\", key, count);"));
        // R3-fix T7/F-8248 判型精度源钉（P3g 同款形态——变异 TAG_LONG 退 ANY_NUMERIC→红；
        // fork_core/fork_exec 两正向锚+两回退形态行级禁形〔负向不限行会误触 readSpec javadoc
        // 的病灶记载字样——build_r3fix-r2 首拍实证〕）
        check("钉PAPER-CORE-EXEC-TAGLONG core/exec 判型精度失守（T7/F-8248——精确 TAG_LONG 两锚在+两回退形态行级禁形）",
                countLines(paper, "if (orderId.isEmpty() || !tag.contains(TAG_CORE, CompoundTag.TAG_LONG)) {") == 1
                        && hasExactLine(paper, "boolean hasExec = tag.contains(TAG_EXEC, CompoundTag.TAG_LONG);")
                        && countLines(paper, "if (orderId.isEmpty() || !tag.contains(TAG_CORE, CompoundTag.TAG_ANY_NUMERIC)) {") == 0
                        && countLines(paper, "boolean hasExec = tag.contains(TAG_EXEC, CompoundTag.TAG_ANY_NUMERIC);") == 0);
        check("钉PAPER-CAPTURE-TRUTH PaperSpec 三态真值表失守（操作台 true/挂夹 false/预制 false）",
                new ForkOrderPaper.PaperSpec("t", Map.of(), 1L, true, 2L, false).isCounterCapture()
                        && !new ForkOrderPaper.PaperSpec("t", Map.of(), 1L, true, 2L, true).isCounterCapture()
                        && !new ForkOrderPaper.PaperSpec("t", Map.of(), 0L, false, 2L, true).isCounterCapture());
        check("钉PROC-yield 垫底让位接线缺失（端口判据未入 process——WP9-fix T-F 带 level 形参）",
                hasExactLine(processor, "if (OrderPaperPort.precookYields(spec.isPrecook(), hasUnresolvedOtcPaper(level, core))) {"));
        check("钉PROC-gap 缺口算式接线缺失（端口单点未接）",
                hasExactLine(processor, "Map<String, Integer> gaps = OrderPaperPort.gap(spec.foods(),"));
        check("钉PROC-CAPTURE satisfiedOf 判据行失守（挂夹单走冰箱存量臂=isCounterCapture 单源）",
                countLines(processor, "if (!spec.isCounterCapture()) {") == 1);
        check("钉PROC-TARGETS deliveryTargets 判据行失守（操作台单 target 臂=同源判据）",
                countLines(processor, "if (spec.isCounterCapture()) {") == 1);
        check("钉PROC-INSERT-YIELD OTC 纸让位臂缺失（主题 A 垫底语义兑现——无空槽让位预制纸原位插入+WARN 臂）",
                countLines(processor, "if (incoming != null && !incoming.isPrecook()) {") == 1
                        && countLines(processor, "LOGGER.info(\"[mrb] OTC 捕获纸让位预制纸入核心槽 {}：dish={} orderId={} 让位预制 orderId={}\",") == 1
                        && countLines(processor, "LOGGER.warn(\"[mrb] 核心槽满配对纸滞留（OTC 单优先占用语义）：dish={} orderId={}\",") == 1);
        check("钉PROC-GUARD process 宿主回调护栏缺失（主题 D=F-7974 第 4 消费点——解析早退留外+entryGuard 包 processInner）",
                countLines(processor, "LedgerEventRouter.entryGuard(\"fork-process\", level, spec.corePosLong(),") == 1
                        && countLines(processor, "private boolean processInner(ServerLevel level, RestaurantKey restaurant, ItemStack stack,") == 1);
        check("钉PROC-SOURCE request.source 幂等键接线行缺失（在途匹配重入前提）",
                hasExactLine(processor, "request.source = OrderPaperPort.requestSource(spec.orderId());"));
        check("钉PROC-一菜一请求入池行缺失（BellMenuItem 先例接线；WP9 C3 键 UUID 化机械同步）",
                hasExactLine(processor, "CookingRequestBus.getInstance(level).enqueue(restaurant.uuid(), request);"));
        check("钉AUDIT-核销双 cancel 行缺失（履约完成撤纸在途；WP9 C3 键 UUID 化机械同步）",
                countLines(processor, "CookingRequestBus.getInstance(level).cancel(core.getRestaurant().uuid(),") == 1
                        && countLines(processor, "ServingRequestBus.getInstance(level).cancel(core.getRestaurant().uuid(),") == 1);
        check("钉AUDIT-产单行缺失（圈末缺口快照单）",
                hasExactLine(processor, "ItemStack paper = ForkOrderPaper.createForPrecook(UUID.randomUUID(), snapshot,"));
        check("钉AUDIT-接缝接线行缺失（finishCircle→runPrecookAudit→precookAudit——禁另开 tick 钩的兑现行）",
                hasExactLine(reconciler, "runPrecookAudit(level, machine, ledger, shopKey);")
                        && hasExactLine(reconciler, "ForkOrderProcessor.precookAudit(level, core, machine, ledger);"));
        check("钉AUDIT-异常隔离缺失（巡检 Throwable 节流 ERROR 本圈跳过）",
                hasExactLine(reconciler, "LOGGER.error(\"[mrb] 预制巡检异常（本圈跳过，600t 后重试）：shop={}\", shopKey, t);"));
        check("钉RECON-DROPCIRCLE 圈楔死不变量守卫缺失（主题 F——finishCircle 失败强制弃圈 beat 不滞留）",
                hasExactLine(reconciler, "RuntimeState.get().dropCircle(shopKey);")
                        && countLines(reconciler, "RuntimeState.get().dropCircle(shopKey);") == 2
                        && countLines(reconciler, "} catch (Throwable circleFailure) {") == 1);
        check("钉COREPOS-AUDIT 巡检反查改引失守（主题 I 同族收编后 WP9 机械同步——machine→core=wingCoreOf 单源）",
                hasExactLine(reconciler, "RestaurantCoreBlockEntity core = OtcPairing.wingCoreOf(level, machine.getBlockPos());"));
        check("钉PAIRING-NOCOMPOSE-RECON 配对几何散写禁形失守（LedgerReconciler——几何只住 OtcPairing）",
                !reconciler.contains(".below()") && !reconciler.contains(".above()") && !reconciler.contains("pairingPos(machine"));
        check("钉PAIRING-NOCOMPOSE-PROC 配对几何散写禁形失守（ForkOrderProcessor——几何只住 OtcPairing）",
                !processor.contains(".below()") && !processor.contains(".above()") && !processor.contains("pairingPos(machine"));
    }

    private static void pinTranslator(Path srcRoot) throws IOException {
        if (srcRoot == null) {
            return;
        }
        String translator = readOrNull(srcRoot.resolve(OTC_REL + "/OrderTranslator.java"));
        String router = readOrNull(srcRoot.resolve(LEDGER_REL + "/LedgerEventRouter.java"));
        String processor = readOrNull(srcRoot.resolve(OTC_REL + "/ForkOrderProcessor.java"));
        check("钉TRANSLATOR 文件缺失", translator != null && router != null && processor != null);
        if (translator == null || router == null || processor == null) {
            return;
        }
        check("钉CAPTURE-路①②操作台入口行缺失（女仆动作点直呼/钩判共用单源）",
                hasExactLine(translator, "public static boolean captureAtCounter(ServerLevel level, BlockPos counterPos) {"));
        check("钉CAPTURE-路③挂夹入口行缺失（WP7 storeOne 动作点）",
                hasExactLine(translator, "public static boolean captureAtClip(ServerLevel level, ItemStack otcPaper, BlockPos clipPos) {"));
        check("钉CAPTURE-幂等刷新臂缺失（夹→台搬运 orderId 不重建=仅刷新执行位）",
                hasExactLine(translator, "LOGGER.info(\"[mrb] 配对纸执行位刷新（夹→台搬运幂等不重建）：orderId={} exec={} toFridge={}\","));
        check("钉CAPTURE-FALSE-ARG captureAtCounter toFridge 实参行缺失（操作台路 toFridge=false）",
                hasExactLine(translator, "? counter.getItems().get(0) : ItemStack.EMPTY, counterPos.asLong(), false);"));
        check("钉CAPTURE-Router 捕获路②接线行缺失（入口 1 钩内 counter 臂）",
                hasExactLine(router, "() -> OrderTranslator.captureAtCounter(level, pos));"));
        check("钉WITHDRAW-PACKED 主锚臂缺失（先毁 fork 侧再走 OTC 销毁）",
                hasExactLine(router, "OrderTranslator.withdrawForEvent(event.world(), order.machineId(), order.orderId());"));
        check("钉WITHDRAW-COMPLETED/EXPIRED 兜底臂缺失（主题 C——撤纸随动作单源，两臂各恰 1 处）",
                countLines(router, "OrderTranslator.withdrawForMachine((ServerLevel) machine.getLevel(), machine, orderId);") == 2);
        check("钉WITHDRAW-SILENT 撤纸静默臂 WARN 缺失（错误必须响——core 缺位/店未开零动作臂节流 WARN 恰 2 处）",
                countLines(translator, "warnThrottled(level, machine.getBlockPos().asLong(), \"withdraw-silent\",") == 2);
        check("钉WITHDRAW-摘纸循环行缺失（同 orderId 核心槽摘除）",
                countLines(translator, "inventory.setStackInSlot(i, ItemStack.EMPTY);") == 1);
        check("钉WITHDRAW-双 Bus cancel 行缺失（撤纸在途；WP9 C3 键 UUID 化机械同步）",
                hasExactLine(translator, "cancelled |= CookingRequestBus.getInstance(level).cancel(restaurant.uuid(), source);")
                        && hasExactLine(translator, "cancelled |= ServingRequestBus.getInstance(level).cancel(restaurant.uuid(), source);"));
        check("钉COREPOS-SITES 机位反查核心改引失守（主题 I 后 WP9 机械同步——捕获/撤纸两接线行同文恰 2 处）",
                countLines(translator, "RestaurantCoreBlockEntity core = OtcPairing.wingCoreOf(level, machine.getBlockPos());") == 2);
        check("钉PAIRING-NOCOMPOSE-TR 配对几何散写禁形失守（OrderTranslator——旧「pairingPos 逆=below」组合惯例禁形）",
                !translator.contains(".below()") && !translator.contains(".above()") && !translator.contains("pairingPos(machine"));
        check("钉WITHDRAW-NOID-GUARD 空 id 防御闸缺失（主题 J——withdrawForEvent 既有闸+withdrawForMachine 原语闸同文恰 2 处）",
                countLines(translator, "if (orderId == null || orderId.isEmpty()) {") == 2);
        check("钉WITHDRAW-NOID-GUARD-VENT 裸守卫相邻对失守（F-8227 随批清偿——withdrawForEvent if→return; 相邻，掏空体/删 return 即红）",
                hasAdjacentPair(translator, "if (orderId == null || orderId.isEmpty()) {", "return;"));
        check("钉WITHDRAW-NOID-GUARD-MACHINE 守卫体观测腿失守（F-8227 随批清偿——withdrawForMachine 守卫体 debugThrottled withdraw-no-id 恰 1，掏空守卫体即红）",
                countLines(translator, "debugThrottled(level, machine.getBlockPos().asLong(), \"withdraw-no-id\",") == 1);
        // R3-fix T7/F-8249 captureExec 坏纸臂（序断言 R25① 形态——「删臂退回刷新」变异即红：
        // capture-bad-paper WARN 臂必须在 ItemData.get(paper) 刷新写之前——捕获报真而纸已死禁形）
        int badPaper = translator.indexOf("capture-bad-paper");
        int refreshWrite = translator.indexOf("CompoundTag tag = ItemData.get(paper);");
        check("钉PAPER-CAPTURE-BAD 同键坏纸拒刷臂缺失（T7/F-8249——capture-bad-paper WARN 臂在刷新写之前）",
                badPaper >= 0 && refreshWrite > badPaper);
    }

    private static void pinEntry12(Path srcRoot) throws IOException {
        if (srcRoot == null) {
            return;
        }
        String router = readOrNull(srcRoot.resolve(LEDGER_REL + "/LedgerEventRouter.java"));
        String mixin = readOrNull(srcRoot.resolve(MIXIN_REL + "/BlockEntitySetChangedMixin.java"));
        check("钉ENTRY12 Router/mixin 文件缺失", router != null && mixin != null);
        if (router == null || mixin == null) {
            return;
        }
        check("钉ENTRY1-mixin 调入行缺失（setChanged HEAD→路由器）",
                hasExactLine(mixin, "LedgerEventRouter.onBlockEntityChanged((BlockEntity) (Object) this);"));
        check("钉ENTRY1-通用容器早退臂缺失（V5 无店归属判定源不入账——死码禁令）",
                hasExactLine(router, "if (kind == null) {"));
        check("钉ENTRY1-counter 捕获臂缺失",
                hasExactLine(router, "if (kind == OtcStorage.ShopBlockKind.COUNTERTOP) {"));
        check("钉ENTRY1-recordBusiness 调用行缺失（入口 1 记账面接线）",
                hasExactLine(router, "recordBusiness(level, pos, be.getBlockState(), be, kind);"));
        check("钉ENTRY2-双架短路缺失（包装架/餐盘架 only）",
                hasExactLine(router, "if (kind != OtcStorage.ShopBlockKind.SHELF && kind != OtcStorage.ShopBlockKind.PLATE_SHELF) {"));
        check("钉ENTRY12-店归属解析行缺失（nearestPairedMachine 过渡裁决）",
                hasExactLine(router, "OrderMachineBlockEntity machine = OtcFaces.nearestPairedMachine(level, pos);"));
        check("钉ENTRY12-次半早退臂缺失（F-7980）",
                hasExactLine(router, "if (OtcStorage.isUpperHalf(state, kind)) {"));
    }

    private static void pinGuardMixin(Path srcRoot, Path mixinsJson) throws IOException {
        String guard = srcRoot == null ? null : readOrNull(srcRoot.resolve(MIXIN_REL + "/SlotItemHandlerGuardMixin.java"));
        check("钉GUARD mixin 文件缺失", guard != null);
        if (guard != null) {
            check("钉GUARD-宿主锚漂移（SlotItemHandler 非 NeoForge 类）",
                    hasExactLine(guard, "@Mixin(SlotItemHandler.class)"));
            check("钉GUARD-mayPlace 守卫缺失（放=入栈 fork 纸拒）",
                    hasExactLine(guard, "private void mrb$blockPaperPlace(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {")
                            && hasExactLine(guard, "if (stack.getItem() instanceof ForkOrderPaper) {"));
            check("钉GUARD-mayPickup 守卫缺失（拿=槽位 fork 纸拒）",
                    hasExactLine(guard, "private void mrb$blockPaperPickup(Player player, CallbackInfoReturnable<Boolean> cir) {")
                            && hasExactLine(guard, "if (this.itemHandler.getStackInSlot(this.index).getItem() instanceof ForkOrderPaper) {"));
            check("钉GUARD-双拒返回面失守（应恰 2 处 setReturnValue(false)）",
                    countLines(guard, "cir.setReturnValue(false);") == 2);
        }
        if (mixinsJson == null || !Files.exists(mixinsJson)) {
            VIOLATIONS.add("钉GUARD-json mixins.json 缺参或缺失（args[1]）");
        } else {
            String json = Files.readString(mixinsJson);
            check("钉GUARD-json mixins.json 未声明 BlockEntitySetChangedMixin",
                    json.contains("\"BlockEntitySetChangedMixin\""));
            check("钉GUARD-json mixins.json 未声明 SlotItemHandlerGuardMixin",
                    json.contains("\"SlotItemHandlerGuardMixin\""));
        }
    }

    private static void pinSetupAndRegistry(Path srcRoot) throws IOException {
        if (srcRoot == null) {
            return;
        }
        String setup = readOrNull(srcRoot.resolve(OTC_REL + "/OtcSetup.java"));
        String modItems = readOrNull(srcRoot.resolve(REGISTRY_REL + "/ModItems.java"));
        String attachments = readOrNull(srcRoot.resolve(REGISTRY_REL + "/ModAttachments.java"));
        String runtime = readOrNull(srcRoot.resolve(RUNTIME_REL));
        check("钉SETUP 文件缺失", setup != null && modItems != null && attachments != null && runtime != null);
        if (setup == null || modItems == null || attachments == null || runtime == null) {
            return;
        }
        check("钉SETUP-注解行缺失（EventBusSubscriber modid 声明——FMLCommonSetup 归属；21.1.251 bus 自动推断=非废弃形态）",
                hasExactLine(setup, "@EventBusSubscriber(modid = MaidRestaurantBusiness.MOD_ID)"));
        check("钉SETUP-enqueueWork 缺失（串行域注册；WP9 C6 机械同步=处理器注册步骤消失后单挂载）",
                hasExactLine(setup, "event.enqueueWork(OtcSetup::registerFaces);"));
        check("钉REG-物品注册行缺失（fork_order_paper——BE 存档往返前提）",
                hasExactLine(modItems, "ITEMS.registerItem(\"fork_order_paper\", com.icewolf.maidrestaurant.business.adapter.compat.otc.ForkOrderPaper::new,"));
        check("钉REG-附件注册行缺失（precook_targets——圈末巡检目标项载体）",
                hasExactLine(attachments, "ATTACHMENT_TYPES.register(\"precook_targets\","));
        check("钉REG-表 3 同维枚举读面缺失（machinePositionsIn——店归属解析数据源）",
                hasExactLine(runtime, "public java.util.List<Long> machinePositionsIn(String dimension) {"));
        check("钉PRECOOK-MAXN 硬值失守（0.3 PreCookUnits int(0-16) 口径——破测试与被测共用常量自证）",
                PrecookTargets.MAX_N == 16);
    }

    private static void pinLedgerReadFaces(Path srcRoot) throws IOException {
        if (srcRoot == null) {
            return;
        }
        String itemLedger = readOrNull(srcRoot.resolve(ITEM_LEDGER_REL));
        String shopLedger = readOrNull(srcRoot.resolve(SHOP_LEDGER_REL));
        check("钉LEDGER-READ 账本文件缺失", itemLedger != null && shopLedger != null);
        if (itemLedger == null || shopLedger == null) {
            return;
        }
        check("钉LEDGER-READ positionsOfKind 双层声明缺失（内账+门面）",
                hasExactLine(itemLedger, "java.util.List<Long> positionsOfKind(String kind) {")
                        && hasExactLine(shopLedger, "public java.util.List<Long> positionsOfKind(String kind) {"));
        check("钉LEDGER-READ countOfKind 双层声明缺失（内账+门面——判定只准读账本）",
                hasExactLine(itemLedger, "int countOfKind(String kind, String itemKey) {")
                        && hasExactLine(shopLedger, "public int countOfKind(String kind, String itemKey) {"));
        check("钉LEDGER-TAGINT counts 判型精度失守（主题 E 同族——精确 TAG_INT 禁截断计数入账）",
                countLines(itemLedger, "if (!counts.contains(item, Tag.TAG_INT)) {") == 1);
    }
}
