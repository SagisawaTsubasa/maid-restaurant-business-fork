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
import net.minecraft.core.BlockPos;

import java.util.function.ToIntFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.nbt.CompoundTag;

/**
 * V5forge-WP4 OTC 桥件面判别钉自检（src/test plain main；gradle {@code selfCheckV5Wp4}
 * 任务跑；形态沿 SelfCheckV5Wp1/Wp2/Wp3 方法学，红拍纪律=R23 副本制——变异只落临时副本，
 * 源文件与构建产物零接触）。
 *
 * <p>防护面（R21 如实声明）：①端口行为面（headless 直调）=<b>缺口算式 gap 三态+超满足/
 * 超在途钳正</b>（OrderPaperPort.gap——账房端口表裁决单点）、<b>垫底让位判据四格真值表</b>
 * 〔WP10：precookYields 钉随端口退役撤〕、<b>幂等键 UUID 派生确定性</b>（requestSource——UUID 直解/nameUUIDFromBytes
 * 双臂+空参大声抛）、PrecookTargets 自检（读写/NBT 往返/坏档三型——直迁件自带钉面）；
 * ②桥件源钉（文本面）=OtcFaces 六出口形态（①dim-null retryable 恰 1/④⑤⑥已知维
 * retryable 恰 3/②③永久恰 2+isLoaded 闸+身份漂移臂）、双拦 mixin（mayPlace/mayPickup
 * 双守卫+双 setReturnValue+json 双条目声明）、捕获三路（captureAtCounter/captureAtClip
 * 入口行+Router 捕获接线行+幂等刷新臂〔WP10 换锚=执行位面比对行〕）、撤纸锚（PACKED 独立臂
 * +COMPLETED/EXPIRED 兜底臂——摘纸循环/双 Bus cancel 两钉随载体退役撤，收口单源移
 * RestockCardBridge〔WP10 禁新钉不补，防线=审查循环+runServer〕）、圈末巡检接缝（Reconciler
 * 接线行+audit 异常隔离——核销双 cancel/产单行两钉随载体退役撤）、
 * 读写分流（冰箱全开三闸/操作台禁取禁报/纸专槽拒收/槽 1..12/priority 6）、kinds 七键、
 * 入口 1/2（kind null 早退/counter 臂/双架短路/店归属解析/次半早退）、注册面（PRECOOK_TARGETS
 * 行/OtcSetup enqueueWork+Bus.MOD——fork_order_paper 物品行/处理器注册行两钉=C6 路由废除随撤，
 * Neo WP9 同型先例）、账本读面（positionsOfKind 双层声明；countOfKind 已随 2026-12-08 T5 丙
 * 换源裁撤——钉LEDGER-READ countOfKind 检查项同批退役）、<b>refmap 资源面</b>
 * （vanilla 锚 SRG 别名钉——手写 refmap 资源，缺件/零 SRG 别名/锚名漂移=RED）。〔WP10 机制 2
 * 重构：纸面 NBT 五常量/readSpec/空单契约/护栏四钉对象消亡随撤；守卫钉判据换新按涉改面
 * 机械同步口径执行。〕
 * 不可静态钉面（残余，WP4-R2-fix 表述订正——dev runServer 目录容器无 MANIFEST 可读不装配
 * 本模组 mixin〔实证在案〕，不作防线宣称与 WP0 裁定对齐）：生产面 mixin apply（SRG 别名
 * 真实解析——防线=refmap 键值对拍钉〔静态面〕+生产 jar 服务器实测〔路线 B/WP8 真机清单：
 * Mixing apply grep 冒烟，apply 失败即 RED〕）、GUI 放/拿/换三动作与 creative 行为（施工定⑫
 * 真机）、捕获①③动作点（WP6/WP7）、配方树真世界配方面（RecipeCacheBuilder 依赖数据包）、
 * 预制巡检端到端、撤纸真机时序（PACKED 先于清纸槽）。</p>
 *
 * <p>红变异逐钉命名（WP4 红拍 harness M1..M16，账面先行；历史谱·旧轮红拍账目，M 号语义
 * 以本段为准，现行账目=R1F 域）：M1 gap 删 ≤0 continue=钉PORT-gap
 * +1；M2 gap 减法改加法=钉PORT-gap +1（增量）；M4 requestSource 去 UUID 直解臂=钉PORT-source
 * +1；M5 PrecookTargets 摘值域守卫=钉PRECOOK +1；M6 OtcStorage count 分流臂删除=钉STORAGE-count
 * +1；M7 GuardMixin 删 mayPickup 守卫体=钉GUARD +1；M8 mixins.json 删 GuardMixin 条目=
 * 钉GUARD-json +1；M9 Router retryable 入队臂删除=钉B-接线（Wp3 改锚版）+钉ROUTER-MIG 两格
 * +2；M11 Reconciler 删巡检接线行=钉AUDIT +1；M14 refmap 删 SRG 别名数据（副本面）=钉REFMAP
 * +1；M15 Router 删 counter 捕获臂=钉ENTRY1 +1；M16 Reconciler 删 kinds 分支=钉RECON-KINDS
 * +1。R1-fix（mrbf-对拍挂账批-forge 2026-12-03）新钉六枚：钉SUB-PARSE（T1 行为钉——R1F-M1
 * 删 ≤0 臂 shadow 编译红）+钉CARD-SYM（R1F-M2）/钉ZONE-MISSING（R1F-M3）/钉WD-CANCEL
 * （R1F-M4）/钉CAPTURE-CHG（R1F-M7）/钉ZONED-BOUND（R1F-M8）五枚文本锚（pinR1fixPins）；
 * R1F-M5/R1F-M6 行为面谱归 SelfCheckV5Wp6。R2-fix 新增（WP4-R1 修复轮 M17..M28）：M17 resolveCore 改回 pairingPos(machine) 反用=
 * 钉PAIRING-NEG+POS；M18 withdrawForMachine corePosOf 改坏=钉PAIRING-POS；M19 Reconciler
 * 收编行回退内联 below=钉PAIRING-SINGLE；M20 corePosOf 内部 below→above=钉PAIRING-MATH
 * 〔WP9a：M17..M20 变异注记随钉换锚退役——锚面已换 wingCoreOf 族，历史注记〕
 * （行为轮）；M24 refmap setChanged 值改错号 m_6597_=钉REFMAP-KV；M25 副本删 data.searge 段=
 * 钉REFMAP-KV 双段同构；M26 PrecookTargets TAG_INT 回退 TAG_ANY_NUMERIC=钉FLOAT-TAG+
 * 钉PRECOOK 浮点用例双响（行为轮）；M27 删 readFoodList warnFloatTruncation 行=钉FLOAT-TAG
 * （历史注，M17..M28 旧谱号）；R2-fix 增补 R1F-M10 删 parseSubEntry 份数响臂行=钉FLOAT-TAG
 * 第三 clause（R1F 域现行账目）；M28 删 resolveCore TAG_STRING 第二参=钉DIM-TYPE。〔WP10 机制 2 重构死钉撤除（对象消亡=
 * 登记不重建，Neo WP9 C6 同型先例；防线=审查循环+runServer 门宿主直调）：M3/M10/M12/M13/
 * M21/M22/M23 六变异所钉对象（precookYields 端口/处理器注册行/摘纸行/readSpec 族/坏纸
 * continue/entryGuard 包裹）随入队段退役消失，钉与 M 注记同撤。〕</p>
 *
 * <p>真机debug修复批 R1-fix 钉面增补（2026-12-03 Neo 面同形回植 2026-12-04，五钉五变异
 * F-9239 三方一致：javadoc 账面=实际钉数=变异期望红集）：钉PAPER-STAMP（T-D2/[3][4 主臂]
 * ——ChefTakeOrderTask 盖章段整行锚+序锚「盖章行在 insertItemStacked 行之前」；M-S2a 删
 * 盖章段=红）/钉STAMP-SINGLE（T-D2——OrderTranslator helper 定义行恰 1+order_machine.id 键
 * 写点恰 1+三写点改调行各恰 1〔Chef/Bell/Greet〕；M-S2b 任一写点恢复内联三行=计数红）/
 * 钉SPAWN-CONFIRM（T-D1/[2]——OrderSpawnBridge 确认臂序锚 spawn→INFO→ERROR 文案本体+
 * 回查调用恰 3〔定义+查重+确认，删任一调用即红〕；M-D1a 删确认臂 INFO 恢复无条件=双红）/
 * 钉SPAWN-IDEM（T-D1/[7]——spawn-duplicate 键串+查重臂序锚；M-D1b 删前置查重臂=红）/
 * 钉DELIVERY-RECYCLE（T-D6/[4]——DeliveryBridge 差值/tryConsume/refund 三行锚+序；M-D6
 * 删 refund 腿留差值行=红；R2-fix 改形见下段）。逐钉「删行为留串是否仍绿」过表：锚日志
 * 文案本体与键串+调用计数（R25②③口径）。forge 差值一笔：bell 读面=本线件名
 * BellOrderReroute.java（Neo=BellOrderRedirect.java）。</p>
 *
 * <p>真机debug修复批 R2-fix 钉面增补（2026-12-03 Neo 面同形回植 2026-12-04，F-9239 三方
 * 一致重建：javadoc 账面=实际钉数=变异期望红集；R1-fix §六「11 变异」账面失守句随 M-D6
 * 补跑订正归档——实物当轮 10 支，M-D6 从未定义）：钉FAKEPLAYER-STABLE（T-E1/R2[1]——两桥
 * randomUUID 代码行 0 禁形+nameUUIDFromBytes 各恰 1 正形；M-E1 任一桥回退随机身份=禁形腿
 * 红）/钉PAPER-STAMP 扩腿（T-E4/R2[4]——DataCompat.set 落盘行在场守卫+序锚三链 stamp 调用
 * &lt;DataCompat.set&lt;insertItemStacked；M-S2c 删落盘行=红，M-S2a 旧靶仍红）/钉
 * DELIVERY-RECYCLE 改形（C.2——tryConsume 锚换 if 包裹新行形+序链子串去尾分号+防双计
 * 文案腿「跳过回收防双计」恰 1；M-D6 补跑删 refund 两行=序链断红）。锚现值=修后码面
 * 实取（「以实取订正窗口」条款）。红拍（mutations.py 变异执行）不在回植批——归
 * mrbf-真机debug修复批-forge 审查轮任务书（钉面回植先绿，变异谱随审查批执行）。</p>
 *
 * <p>R2-fix 修复轮钉面增补（2026-12-04 判断书 T1/T6/T7）：钉DELIVERY-GUEST-PRED（T1 [1]）
 * /钉SPAWN-ANCHOR-PAPER（T7 [11]）两新钉+钉STAMP-SINGLE（T6 [8]）与钉DELIVERY-RECYCLE
 * （T6 [9]）两扩腿——变异账面=M-T1a/b、M-T6a/b、M-T7a/b（详见 pinR1FixDebugBatch javadoc）；
 * 红拍=M-T1a..M-T7b 十八枚副本制 R23（判书 §七「17 枚」计数笔误——枚举 18 ID 为准，
 * R27 对账按枚举；钉读副本、变异落副本、源与构建产物零接触）。</p>
 *
 * <p>v5-forge-align3 R1-fix 钉面增补（2026-12-08 综合判断书-R1 主题 C/[5]——W1 批新三 mixin
 * 声明+4 手工锚只同步了 mixins.json/refmap 两份平行面，钉面零覆盖缺口闭合；mixins.json 本体
 * 与 refmap 值零改动）：钉REFMAP-KV-MR 四臂（use/init/render/mouseClicked 键值全串+双段恰 2
 * ——M24 副本删 use 任一段即红）+钉MIX-DECL-MR 三臂（mixins 节×2+client 节×1 段级正则，
 * 数组归属幂等——M23 副本删 client 节 WaiterLicenseScreenZoneMixin 声明即红）；随批申报=
 * refmap SRG 命中对账现值 26（mappings 13+searge 13，非 R1 报告叙述的 24，阈值 >=3 结论
 * 不变）/类注计件订正 ZoneSelectionSlotForceMixin「12→15」→「12→14（总 15→18）」（mixins.json
 * 14+4=18 声明对齐=声明面零改动，不加计件基数钉——键值/段级声明钉已覆盖故障面）。</p>
 *
 * <p>用法：gradlew selfCheckV5Wp4；args[0]=src/main/java 根（红拍副本树传副本根，缺参=
 * 接线钉记红）；args[1]=maid_restaurant_business.mixins.json 路径；args[2]=
 * maid_restaurant_business.refmap.json 手写资源真源路径（WP4-R2-fix F-9097——gradle 任务
 * args 指源+inputs.file 同路径，改源必脏任务防 UP-TO-DATE 假绿）。</p>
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
    private static final String BEHAVIOR_REL = PKG + "/adapter/behavior";
    // 055h 备菜阈值批钉面相对路径（T4——BE/Packet/Menu/Screen 四文件族）
    private static final String BOARD_BE_REL = PKG + "/adapter/block/ScheduleBoardBlockEntity.java";
    private static final String BOARD_PACKET_REL = PKG + "/network/ScheduleBoardUpdatePacket.java";
    private static final String BOARD_MENU_REL = PKG + "/adapter/registry/ScheduleBoardMenu.java";
    private static final String BOARD_SCREEN_REL = PKG + "/presentation/ScheduleBoardScreen.java";

    private SelfCheckV5Wp4() {
    }

    /** 单钉断言（违例记名）。 */
    private static void check(String name, boolean ok) {
        if (!ok) {
            VIOLATIONS.add(name);
        }
    }

    /**
     * 源文件整行等值断言（T9 量具诚实化 F-9224——对齐 Wp1 exactLineIndex 注释感知基线：
     * 块注释状态机+非注释行 trim 等值；裸 contains 被注释化关键行骗绿=R8/R20 假绿源族）。
     */
    private static boolean hasExactLine(String src, String line) {
        return exactLineIndexOf(src, line) >= 0;
    }

    /** 整行等值定位（trim 后首个非注释等值行 0-based 行号，无=-1——Wp1 同款状态机移植）。 */
    private static int exactLineIndexOf(String src, String line) {
        List<String> lines = commentFilteredLines(src);
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).equals(line)) {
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

    /**
     * 源文件子串计数断言（T9 注释滤层——计数只作用于非注释行：refmap JSON 面零注释=行为
     * 不变，Java 面注释化关键行不再计入=诚实化同族）。
     */
    private static int countLines(String src, String line) {
        int n = 0;
        for (String l : commentFilteredLines(src)) {
            int idx = 0;
            while ((idx = l.indexOf(line, idx)) >= 0) {
                n++;
                idx += line.length();
            }
        }
        return n;
    }

    public static void main(String[] args) throws Exception {
        Path srcRoot = args.length > 0 ? Path.of(args[0]) : null;
        Path mixinsJson = args.length > 1 ? Path.of(args[1]) : null;
        Path refmap = args.length > 2 ? Path.of(args[2]) : null;

        pinPortBehavior();
        pinPrecookTargets();
        pinSubParse();
        pinOtcFaces(srcRoot);
        pinR1fixPins(srcRoot);
        pinStorage(srcRoot);
        pinAuditSeam(srcRoot);
        pinTranslator(srcRoot);
        pinR1FixDebugBatch(srcRoot);
        pinEntry12(srcRoot);
        pinGuardMixin(srcRoot, mixinsJson);
        pinR2fixPins(srcRoot);
        pinRefmap(refmap);
        pinSetupAndRegistry(srcRoot);
        pinLedgerReadFaces(srcRoot);
        pinStockThresholdChain(srcRoot);

        RESIDUALS.add("生产面 mixin apply（SRG 别名真实解析）/GUI 放拿换三动作+creative（施工定⑫）/"
                + "捕获①③动作点（WP6/WP7）/配方树真世界配方面/预制巡检端到端/撤纸真机时序："
                + "headless 不可静态证——防线=refmap 键值对拍钉（静态面）+生产 jar 服务器实测"
                + "（WP8 真机清单：Mixing apply grep 冒烟，apply 失败即 RED；dev runServer 不装配"
                + "本模组 mixin 不作防线宣称——WP0 裁定对齐）");
        // T7'/F-9228（R1-fix）：WP11 新面静态覆盖缺口登记（R21 残余登记形态——非新钉，钉制度全砍）
        RESIDUALS.add("WP11 新 mixin 声明面（OrderMachineMenuFoodsMixin）/refmap 锚（m_41720_ 双段）未静态钉"
                + "（钉制度全砍登记不补钉裁定）：防线=审查循环（触 mixins.json/refmap 批次 diff 必经）"
                + "+WP8 真机翻译功能观察（添加指南→打单机产单 FoodList 键=成品 id 非 cooking_guide，"
                + "翻译腿死该观察必红）+mixins.json required:true+defaultRequire:1 生产 apply 失败即响");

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
        check("钉PORT-gap 零需求键未钳除（bread=0 应无缺口格）", !g.containsKey("minecraft:bread"));
        check("钉PORT-gap 超满足未钳正（已满足≥需求应无格）", OrderPaperPort.gap(
                Map.of("minecraft:apple", 5), id -> 7, Map.of()).isEmpty());
        check("钉PORT-gap 超在途未钳正（在途≥净缺口应无格）", OrderPaperPort.gap(
                Map.of("minecraft:apple", 5), id -> 2, Map.of("minecraft:apple", 3)).isEmpty());

        // WP10 载体退役：钉PORT-yield 随 precookYields 端口删除撤（垫底判据随 2026-12-08 T5
        // 跃迁改形=insertCard OTC 让位臂承载——hasUnresolvedOtcCards 整轮早退臂退役，禁新钉）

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
        check("钉PRECOOK 直迁件自检失守（读写/NBT 往返/坏档四型含浮点 F-9098 任一红）", violations.isEmpty());
    }

    /**
     * 钉SUB-PARSE 行为钉（T1/[1]——parseSubEntry 纯 NBT 直调，Wp4 同包；R25 型③跨型用例
     * =count 键错型 putString）。红变异 R1F-M1=删 ≤0 臂（count=-1 用例期望 COUNT_KEY 即红；
     * 副本制 shadow 编译承载行为面——R23）。R2-fix 增 float 两用例（putFloat(3.7f)→floor
     * 计 3 fault=null 截断如实进判据/putFloat(-2.5f)→floor -3→COUNT_KEY 负值不漏判——
     * FloatTag.getAsInt=Mth.floor javap 字节码实证，R2 [4] 响臂留痕不改制）。
     */
    private static void pinSubParse() {
        CompoundTag ok = new CompoundTag();
        ok.putString(RestockCardBridge.TAG_SUB_DISH, "minecraft:apple");
        ok.putInt(RestockCardBridge.TAG_SUB_COUNT, 3);
        ok.putString(RestockCardBridge.TAG_SUB_CHILD, "00000000-0000-0000-0000-00000000abcd");
        RestockCardBridge.SubParse okP = RestockCardBridge.parseSubEntry(ok);
        check("钉SUB-PARSE 全键合法失守（fault=null+count 保真/dish/childId 三值）", okP.fault() == null
                && okP.count() == 3 && "minecraft:apple".equals(okP.dish())
                && okP.childId() != null
                && "00000000-0000-0000-0000-00000000abcd".equals(okP.childId().toString()));
        check("钉SUB-PARSE 缺 COUNT 键判失守（COUNT_KEY）",
                parseFault(subEntry("minecraft:apple", null, "00000000-0000-0000-0000-00000000abcd"))
                        == RestockCardBridge.SubFault.COUNT_KEY);
        check("钉SUB-PARSE 份数 ≤0 坏档判失守（putInt(-1)→COUNT_KEY——R1F-M1 删 ≤0 臂即红）",
                parseFault(subEntry("minecraft:apple", -1, "00000000-0000-0000-0000-00000000abcd"))
                        == RestockCardBridge.SubFault.COUNT_KEY);
        RestockCardBridge.SubParse floatPos = RestockCardBridge.parseSubEntry(
                subEntry("minecraft:apple", 3.7f, "00000000-0000-0000-0000-00000000abcd"));
        check("钉SUB-PARSE float 正值截断如实进判据（putFloat(3.7f)→floor 计 3 fault=null——"
                + "R2 [4] 响臂 ERROR 留痕后判据不变）",
                floatPos.fault() == null && floatPos.count() == 3);
        check("钉SUB-PARSE float 负值不漏判（putFloat(-2.5f)→floor -3→COUNT_KEY——float 负值"
                + "绕过 ≤0 臂面封堵）",
                parseFault(subEntry("minecraft:apple", -2.5f, "00000000-0000-0000-0000-00000000abcd"))
                        == RestockCardBridge.SubFault.COUNT_KEY);
        check("钉SUB-PARSE 份数键错型判失守（putString(\"3\")→非 ANY_NUMERIC→COUNT_KEY，R25 型③）",
                parseFault(subEntry("minecraft:apple", "3", "00000000-0000-0000-0000-00000000abcd"))
                        == RestockCardBridge.SubFault.COUNT_KEY);
        check("钉SUB-PARSE 缺 DISH 键判失守（DISH_ID）",
                parseFault(subEntry(null, 3, "00000000-0000-0000-0000-00000000abcd"))
                        == RestockCardBridge.SubFault.DISH_ID);
        check("钉SUB-PARSE childId 串坏判失守（串坏→DISH_ID）",
                parseFault(subEntry("minecraft:apple", 3, "not-a-uuid"))
                        == RestockCardBridge.SubFault.DISH_ID);
    }

    /** 子条目 NBT 构造（dish=null=键缺；count Integer=正常/String=错型/Float=截断注入；child=null=键缺）。 */
    private static CompoundTag subEntry(String dish, Object count, String child) {
        CompoundTag sub = new CompoundTag();
        if (dish != null) {
            sub.putString(RestockCardBridge.TAG_SUB_DISH, dish);
        }
        if (count instanceof Integer i) {
            sub.putInt(RestockCardBridge.TAG_SUB_COUNT, i);
        } else if (count instanceof Float f) {
            sub.putFloat(RestockCardBridge.TAG_SUB_COUNT, f);
        } else if (count instanceof String s) {
            sub.putString(RestockCardBridge.TAG_SUB_COUNT, s);
        }
        if (child != null) {
            sub.putString(RestockCardBridge.TAG_SUB_CHILD, child);
        }
        return sub;
    }

    /** parseSubEntry fault 取面（null 安全——bad entry fault 恒非 null，占位无 NPE 面）。 */
    private static RestockCardBridge.SubFault parseFault(CompoundTag sub) {
        return RestockCardBridge.parseSubEntry(sub).fault();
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
        check("钉OtcFaces-出口②③永久歧义臂失守（应恰 2 处=同维冲突+维度键坏，弃事件不入队）",
                countLines(faces, "return new MachineResolve(null, false, null);") == 2);
        check("钉OtcFaces-出口④⑤⑥已知维 retryable 臂失守（应恰 3 处）",
                countLines(faces, "return new MachineResolve(null, true, ref.dimension());") == 3);
        check("钉OtcFaces-isLoaded 纯查询闸缺失（F-7977）",
                hasExactLine(faces, "if (machineLevel == null || !machineLevel.isLoaded(machinePos)) {"));
        check("钉OtcFaces-身份漂移臂缺失（F-7821 简形）",
                hasExactLine(faces, "if (machineId > 0 && machine.getMachineId() > 0 && machineId != machine.getMachineId()) {"));
        check("钉OtcFaces-冰箱反射单点探针缺失（upperInventory 私有字段名漂移）",
                hasExactLine(faces, "upper = RefrigeratorBlockEntity.class.getDeclaredField(\"upperInventory\");"));
        check("钉OtcFaces-店归属配对判据缺失（锁定判据，F-9199 判据收编 isPairedShopMachine 单源+WP9-fix T-A isLockedPairing——WP9a 换锚）",
                hasExactLine(faces, "return OtcPairing.isLockedPairing(OtcPairing.wingCoreOf(level, machine.getBlockPos()),"));
        check("钉OtcFaces-最近配对机平局取小 posLong 失守",
                hasExactLine(faces, "if (dist < bestDist || (dist == bestDist && machinePosLong < bestPosLong)) {"));
        check("钉ROUTER-B1 Router retryable 臂入队行缺失（瞬态失败禁静默弃事件——B1 账本策略 WP4 归属钉；M9 归钉）",
                hasExactLine(router, "enqueuePendingOrderAction(resolved.dim(), machineId, kind, orderId, customerName);"));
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
        check("钉STORAGE-register 双面注册行缺失（otc_fridge+otc_counter——T9 整行等值锚）",
                hasExactLine(storage, "new FaceStorage(Face.REFRIGERATOR));")
                        && hasExactLine(storage, "new FaceStorage(Face.COUNTERTOP));"));
        check("钉STORAGE-count 操作台不报告臂缺失（禁取存储不进 source 候选——静默蒸发链防线）",
                hasExactLine(storage, "return 0; // 操作台不报告可服务菜品 count（禁取存储不进前置 source 候选——防静默蒸发链）"));
        check("钉STORAGE-extract 操作台禁取臂缺失",
                hasExactLine(storage, "return List.of(); // 操作台禁取（分流矩阵）；amount<=0 空集"));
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
        check("钉KINDS-ledgerKey 单源方法缺失", hasExactLine(storage, "public String ledgerKey() {"));
        check("钉KINDS-次半判定缺失（F-7980 冰箱 UPPER 半）",
                hasExactLine(storage, "&& state.getValue(RefrigeratorBlock.HALF) == DoubleBlockHalf.UPPER;"));
    }

    /**
     * 圈末巡检接缝钉（WP10 机制 2 重构裁形：原 pinPaperAndProcessor 纸/处理器面十一钉随
     * 入队段退役撤除〔载体消亡=登记不重建，防线=审查循环+runServer〕；存活面=接缝接线行
     * 〔判据换新=卡面桥调用〕+异常隔离+kinds 感知三钉在 Reconciler 收拢）。
     */
    private static void pinAuditSeam(Path srcRoot) throws IOException {
        if (srcRoot == null) {
            return;
        }
        String reconciler = readOrNull(srcRoot.resolve(LEDGER_REL + "/LedgerReconciler.java"));
        String bridge = readOrNull(srcRoot.resolve(OTC_REL + "/RestockCardBridge.java"));
        check("钉AUDIT 接缝源缺失", reconciler != null);
        if (reconciler == null) {
            return;
        }
        check("钉AUDIT-接缝接线行缺失（finishCircle→precookAudit——禁另开 tick 钩的兑现行）",
                hasExactLine(reconciler, "RestockCardBridge.precookAudit(level, core, machine, ledger);"));
        check("钉AUDIT-异常隔离缺失（巡检 Throwable 节流 ERROR 本圈跳过——T9 整行等值锚）",
                hasExactLine(reconciler, "LOGGER.error(\"[mrb] 预制巡检异常（本圈跳过，600t 后重试）：shop={}\", shopKey, t);"));
        check("钉RECON-KINDS 校对面 kinds 感知分支缺失（WP3 shortcut 兑现行）",
                hasExactLine(reconciler, "OtcStorage.ShopBlockKind kind = OtcStorage.kindOf(state.getBlock());"));
        // —— T5 2026-12-08 圈末巡检面钉（Neo 51c766d [5]/[6] 量具判别力同面直迁——存在性锚
        // 不辨行为变体（R21② 残余声明），防线=本组静态存在锚+runServer 集成+真机清单）——
        check("钉AUDIT-REINJ-ISO 重投臂异常隔离独立承接缺失（Neo 51c766d [6]——reinjection 独立 try 新 ERROR 行整行锚：precook 抛出不再连带跳过撤纸臂；删 catch/注释化即红）",
                hasExactLine(reconciler, "LOGGER.error(\"[mrb] 重投巡检异常（本圈跳过，600t 后重试）：shop={}\", shopKey, t);"));
        check("钉COREPOS-AUDIT 巡检反查改引失守（主题 I 同族收编后 WP9 机械同步——machine→core=wingCoreOf 单源；锚串随 [6] 两职各自 catch 声明外提机械重锚，钉语义不变）",
                hasExactLine(reconciler, "core = OtcPairing.wingCoreOf(level, machine.getBlockPos());"));
        if (bridge == null) {
            return;
        }
        check("钉CARD-RESCAN-WIN 备菜区缓存窗失守（Neo 51c766d [1]——常量行+判据片段双锚防只改一端：常量改回 600L/判据比较符漂移均红；窗必须严格大于审计间隔 600t——600t 同拍曾致命中臂恒 miss）",
                hasExactLine(bridge, "private static final long PREP_ZONE_RESCAN_TICKS = 1200L;")
                        && countCodeOccurrences(bridge, "now - cached.builtAt < PREP_ZONE_RESCAN_TICKS") == 1);
        check("钉CARD-BOARD-DIRECT 立牌模板位直读臂缺失（Neo 51c766d [5] 组 3 守乙枚举面——直读立牌 BE 原始指南栈；同形行计件恰 2=乙枚举臂+捕获查表臂〔findGuideRecipe 同形行，forge 捕获面既有〕各 1，删任一即红——量具差申报=Neo 单行存在锚在本线不判别〔捕获臂同形行常在〕，改计数式）",
                countLines(bridge, "for (ItemStack template : board.getItems()) {") == 2);
        check("钉CARD-PRECOOK 产单构造臂缺失（圈末缺口快照卡——count 实参=全局阈值相邻对锚定，改值/换源/拆行即红；区实参名=prepPosLongs〔丙 换源第四代〕；量具差申报=hasAdjacentPair 邻接对锚 helper 本仓 Wp4 无——existence+uniqueness 双锚承载，邻接腿=审查循环残余）",
                hasExactLine(bridge, "ItemStack card = buildPrecookCard(UUID.randomUUID(), dishId, guide, prepPosLongs,")
                        && countCodeOccurrences(bridge, "buildPrecookCard(UUID.randomUUID(), dishId, guide, prepPosLongs,") == 1);
    }

    private static void pinTranslator(Path srcRoot) throws IOException {
        if (srcRoot == null) {
            return;
        }
        String translator = readOrNull(srcRoot.resolve(OTC_REL + "/OrderTranslator.java"));
        String router = readOrNull(srcRoot.resolve(LEDGER_REL + "/LedgerEventRouter.java"));
        check("钉TRANSLATOR 文件缺失", translator != null && router != null);
        if (translator == null || router == null) {
            return;
        }
        check("钉CAPTURE-路①②操作台入口行缺失（女仆动作点直呼/钩判共用单源）",
                hasExactLine(translator, "public static boolean captureAtCounter(ServerLevel level, BlockPos counterPos) {"));
        check("钉CAPTURE-路③挂夹入口行缺失（WP7 storeOne 动作点）",
                hasExactLine(translator, "public static boolean captureAtClip(ServerLevel level, ItemStack otcPaper, BlockPos clipPos) {"));
        check("钉CAPTURE-幂等刷新臂缺失（夹→台搬运 OTC 单号不重建=执行位面比对——T9 锚对象换幂等臂代码行：javadoc 文本锚在注释感知量具下不可达，防护对象不变）",
                hasExactLine(translator, "} else if (covered.keySet().containsAll(foods.keySet())) {"));
        check("钉CAPTURE-Router 捕获路②接线行缺失（入口 1 钩内 counter 臂）",
                hasExactLine(router, "() -> OrderTranslator.captureAtCounter(level, pos));"));
        check("钉WITHDRAW-PACKED 主锚臂缺失（先毁 fork 侧再走 OTC 销毁）",
                hasExactLine(router, "OrderTranslator.withdrawForEvent(event.world(), order.machineId(), order.orderId());"));
        check("钉WITHDRAW-COMPLETED/EXPIRED 兜底臂缺失",
                hasExactLine(router, "OrderTranslator.withdrawForMachine(event.world(), machine, order.orderId());"));
        // WP10 载体退役：摘纸循环/双 Bus cancel 两钉对象消亡随撤（收口单源移 RestockCardBridge，
        // 禁新钉不补——防线=审查循环+runServer）
    }

    /**
     * 真机debug修复批 R1-fix 桥面五钉+R2-fix 增补（T-D2/T-D1/T-D6/T-E1——2026-12-03 Neo 面
     * 同形回植 2026-12-04）+R2-fix 修复轮增补两钉两扩腿（2026-12-04 判断书 T1/T6/T7）：
     * 钉DELIVERY-GUEST-PRED（T1 [1]——otc_npc 谓词恰 1+isChairCustomer 禁形 0，
     * countCodeOccurrences 注释行豁免=类注退役实证句不毒化；M-T1a 谓词回就座形=双腿红/
     * M-T1b 删 otc_npc 腿=腿 1 红）/钉STAMP-SINGLE 扩腿（T6 [8]——pos_long/dimension 两写行
     * 恰 1 各；M-T6a 删写行=红）/钉DELIVERY-RECYCLE 扩腿（T6 [9]——调用块整行+调用行恰 1
     * +序锚调用块先于方法体；M-T6b 删调用块=红）/钉SPAWN-ANCHOR-PAPER（T7 [11]——纸面臂
     * 双键读点各恰 2〔contains 判型+typed 读，以实取订正窗口条款按落码面实取订正判书预取
     * ==1〕+序锚纸面臂先于兜底〔&gt;=0 真空假绿防——M-D1b 同款教训〕；M-T7a 删纸面臂=双计数
     * 腿红/M-T7b 移兜底后=序锚红）。锚现值=修后码面实取（「以实取订正窗口」条款）。
     */
    private static void pinR1FixDebugBatch(Path srcRoot) throws IOException {
        if (srcRoot == null) {
            return;
        }
        String translator = readOrNull(srcRoot.resolve(OTC_REL + "/OrderTranslator.java"));
        String chefTask = readOrNull(srcRoot.resolve(BEHAVIOR_REL + "/ChefTakeOrderTask.java"));
        String bell = readOrNull(srcRoot.resolve(OTC_REL + "/BellOrderReroute.java"));
        String greetBridge = readOrNull(srcRoot.resolve(OTC_REL + "/GreetBridge.java"));
        String spawnBridge = readOrNull(srcRoot.resolve(OTC_REL + "/OrderSpawnBridge.java"));
        String deliveryBridge = readOrNull(srcRoot.resolve(OTC_REL + "/DeliveryBridge.java"));
        String dishwashingBridge = readOrNull(srcRoot.resolve(OTC_REL + "/DishwashingBridge.java"));
        check("钉PAPER-STAMP/钉STAMP-SINGLE 读写面缺失", translator != null && chefTask != null
                && bell != null && greetBridge != null && spawnBridge != null && deliveryBridge != null
                && dishwashingBridge != null);
        if (translator == null || chefTask == null || bell == null || greetBridge == null
                || spawnBridge == null || deliveryBridge == null || dishwashingBridge == null) {
            return;
        }
        // 钉PAPER-STAMP（T-D2/R2-fix [4] 扩腿）：盖章段整行锚+落盘行在场守卫+序锚三链
        // 「stamp 调用<DataCompat.set<insertItemStacked」——M-S2a 删盖章段=整行锚红；
        // M-S2c 删 DataCompat.set 落盘行=在场守卫+序链双红（原形态只锚 helper 调用行+
        // 两点序，「删落盘行留 helper 调用」仍绿=R25② 缺口，扩腿闭合）
        check("钉PAPER-STAMP ChefTakeOrderTask 盖章段缺失/落盘行缺失/序倒（T-D2——[3]/[4 主臂]；M-S2a 删盖章段=红；M-S2c 删 DataCompat.set 落盘行=红）",
                hasExactLine(chefTask, "OrderTranslator.stampOtcMachineFields(level, pick.machine(),")
                        && hasExactLine(chefTask, "DataCompat.set(stampedPaper, stampedNbt);")
                        && chefTask.indexOf("OrderTranslator.stampOtcMachineFields(level, pick.machine(),") >= 0
                        && chefTask.indexOf("OrderTranslator.stampOtcMachineFields(level, pick.machine(),")
                                < chefTask.indexOf("DataCompat.set(stampedPaper, stampedNbt);")
                        && chefTask.indexOf("DataCompat.set(stampedPaper, stampedNbt);")
                                < chefTask.indexOf("ItemHandlerHelper.insertItemStacked(inv, stampedPaper, false);"));
        // 钉STAMP-SINGLE（T-D2/R18 单源+R2-fix T6 [8] 扩腿）：helper 定义行恰 1+id 键写点恰 1
        // +pos_long/dimension 两写行恰 1 各+三写点改调行各恰 1
        // ——M-S2b 任一写点恢复内联三行=对应计数红（R25 删行为留串自问：内联三行含 id 键字面
        // →id 键恰 1 腿同红）；M-T6a 删 pos_long/dimension 写行=对应计数红（R25②「删行为留串
        // 仍绿」缺口闭合——SettlementGateway/resolveTarget 直查链权威机址守卫）
        check("钉STAMP-SINGLE 盖章单源失守（T-D2+T6 [8]——helper 定义+id 键+pos_long/dimension 两写行+三写点改调恰 1 各；M-S2b 恢复内联复制=红；M-T6a 删两写行=红）",
                countLines(translator, "public static CompoundTag stampOtcMachineFields(ServerLevel level,") == 1
                        && countCodeOccurrences(translator, "nbt.putInt(\"order_machine.id\"") == 1
                        && countCodeOccurrences(translator, "nbt.putLong(\"order_machine.pos_long\"") == 1
                        && countCodeOccurrences(translator, "nbt.putString(\"order_machine.dimension\"") == 1
                        && countLines(chefTask, "OrderTranslator.stampOtcMachineFields(level, pick.machine(),") == 1
                        && countLines(bell, "OrderTranslator.stampOtcMachineFields(level, machine, machine.getBlockPos(), nbt);") == 1
                        && countCodeOccurrences(greetBridge, "OrderTranslator.stampOtcMachineFields(level,") == 1);
        // 钉SPAWN-CONFIRM/钉SPAWN-IDEM（T-D1）：确认臂序锚 spawn→INFO→ERROR+回查恰 3+
        // spawn-duplicate 键串——M-D1a 删确认臂=计数 3→2+spawn-fail 文案缺失双红；
        // M-D1b 删前置查重臂=spawn-duplicate 键串红
        check("钉SPAWN-CONFIRM spawn 后确认臂缺失/序倒（T-D1——[2]；M-D1a 删确认臂=红）",
                countCodeOccurrences(spawnBridge, "hasTaggedCustomerNear(") == 3
                        && spawnBridge.indexOf("NormalOrderNpcManager.spawn(level, fakePlayer, anchorPos, orderId, customerName,")
                                < spawnBridge.indexOf("接单顾客生成：orderId=")
                        && spawnBridge.indexOf("接单顾客生成：orderId=")
                                < spawnBridge.indexOf("spawn-fail：顾客生成未确认"));
        check("钉SPAWN-IDEM spawn 前查重臂缺失（T-D1——[7]；M-D1b 删前置查重臂=红——键串在场腿+序腿双闸防 indexOf=-1 真空假绿，M-D1b 红拍实证后补强）",
                spawnBridge.indexOf("spawn-duplicate") >= 0
                        && spawnBridge.indexOf("spawn-duplicate")
                                < spawnBridge.indexOf("NormalOrderNpcManager.spawn(level, fakePlayer, anchorPos, orderId, customerName,"));
        // 钉DELIVERY-RECYCLE（T-D6/R2-fix C.2 改形+T6 [9] 调用点扩腿）：差值行+tryConsume
        // if 包裹新行形（返回值已消费）+refund 序链（子串口径去尾分号=对 if 前缀鲁棒）+
        // 防双计文案腿+调用块整行恰 1+调用行恰 1+序锚调用块先于方法体
        // ——M-D6 删 refund 两行=序链断红；回退无条件 tryConsume=整行锚+防双计腿双红；
        // M-T6b 删调用块/改无条件调用=调用腿红（R25②「删调用腿离线回收静默失效仍绿」缺口闭合）
        check("钉DELIVERY-RECYCLE 离线回收腿缺失/序倒/防双计臂缺失/调用块解耦（T-D6——[4] 残余+R2-fix C.2+T6 [9]；M-D6 删 refund 腿=红；M-T6b 删调用块=红）",
                hasExactLine(deliveryBridge, "int gain = CoinUtils.countCoins(deliverPlayer) - coinsBefore;")
                        && hasExactLine(deliveryBridge, "if (CoinUtils.tryConsume(deliverPlayer.getInventory(), gain)) {")
                        && deliveryBridge.indexOf("int gain = CoinUtils.countCoins(deliverPlayer) - coinsBefore;")
                                < deliveryBridge.indexOf("CoinUtils.tryConsume(deliverPlayer.getInventory(), gain)")
                        && deliveryBridge.indexOf("CoinUtils.tryConsume(deliverPlayer.getInventory(), gain)")
                                < deliveryBridge.indexOf("PlayerRefunds.get(level.getServer()).refund(level.getServer(), ownerUuid,")
                        && countCodeOccurrences(deliveryBridge, "跳过回收防双计") == 1
                        && hasExactLine(deliveryBridge, "if (offlineDelivery) {")
                        && hasExactLine(deliveryBridge, "recycleOfflinePayout(level, deliverPlayer, maid.getOwnerUUID(), coinsBefore,")
                        && deliveryBridge.indexOf("if (offlineDelivery) {")
                                < deliveryBridge.indexOf("int gain = CoinUtils.countCoins(deliverPlayer) - coinsBefore;"));
        // 钉FAKEPLAYER-STABLE（R2-fix [1]/C.2 同批）：两桥随机身份禁形（代码行 0——
        // countCodeOccurrences 注释行豁免面）+nameUUIDFromBytes 正形各恰 1——M-E1 任一桥
        // 回退随机身份=禁形腿红（R25 自问：删常量改内联确定性表达式=正形腿红+禁形腿绿
        // 半红可接受——病灶不复发，钉面守「随机身份禁入」非守「常量形在位」）
        check("钉FAKEPLAYER-STABLE 两桥假人稳定身份失守（R2-fix [1]；M-E1 回退随机身份=红）",
                countCodeOccurrences(spawnBridge, "UUID.randomUUID()") == 0
                        && countCodeOccurrences(dishwashingBridge, "UUID.randomUUID()") == 0
                        && countCodeOccurrences(spawnBridge, "nameUUIDFromBytes") == 1
                        && countCodeOccurrences(dishwashingBridge, "nameUUIDFromBytes") == 1);
        // 钉DELIVERY-GUEST-PRED（R2-fix T1 [1]）：otc_npc 谓词恰 1+就座判据禁形 0
        // （countCodeOccurrences 注释行豁免——类注/javadoc 退役实证句不毒化）
        check("钉DELIVERY-GUEST-PRED 送餐客谓词失守（T1——[1] P1 非就座客送餐断链；M-T1a 谓词回就座形=双腿红；M-T1b 删 otc_npc 腿=腿 1 红）",
                countCodeOccurrences(deliveryBridge, "c.getTags().contains(TAG_NPC)") == 1
                        && countCodeOccurrences(deliveryBridge, "isChairCustomer(") == 0);
        // 钉SPAWN-ANCHOR-PAPER（R2-fix T7 [11]）：纸面臂双键读点在案（contains 判型+typed 读
        // 各 1=各恰 2——以实取订正窗口条款按落码面实取订正判书预取 ==1）+序锚纸面臂先于兜底
        // （&gt;=0 真空假绿防——M-D1b 同款教训：删臂=计数腿红非序锚假绿）
        check("钉SPAWN-ANCHOR-PAPER spawn 锚纸面机址臂缺失/序倒（T7——[11]；M-T7a 删纸面臂=双计数腿红；M-T7b 纸面臂移兜底之后=序锚红）",
                countCodeOccurrences(spawnBridge, "order_machine.pos_long") == 2
                        && countCodeOccurrences(spawnBridge, "order_machine.dimension") == 2
                        && spawnBridge.indexOf("order_machine.pos_long") >= 0
                        && spawnBridge.indexOf("order_machine.pos_long")
                                < spawnBridge.indexOf("OtcFaces.nearestPairedMachine(level, counterPos)"));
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
        check("钉ENTRY1-宿主描述符消歧缺失（类内另有静态 3 参重载——裸名歧义防；T9 整行等值锚）",
                hasExactLine(mixin, "@Inject(method = \"setChanged()V\", at = @At(\"HEAD\"))"));
        check("钉ENTRY1-通用容器早退臂缺失（V5 无店归属判定源不入账——死码禁令）",
                hasExactLine(router, "if (kind == null) {"));
        check("钉ENTRY1-counter 捕获臂缺失",
                hasExactLine(router, "if (kind == OtcStorage.ShopBlockKind.COUNTERTOP) {"));
        check("钉ENTRY2-双架短路缺失（包装架/餐盘架 only）",
                hasExactLine(router, "if (kind != OtcStorage.ShopBlockKind.SHELF && kind != OtcStorage.ShopBlockKind.PLATE_SHELF) {"));
        check("钉ENTRY12-店归属解析行缺失（nearestPairedMachine 过渡裁决）",
                hasExactLine(router, "OrderMachineBlockEntity machine = OtcFaces.nearestPairedMachine(level, pos);"));
        check("钉ENTRY12-次半早退臂缺失（F-7980）",
                hasExactLine(router, "if (OtcStorage.isUpperHalf(state, kind)) {"));
    }

    /**
     * 代码行子串计数（注释行豁免——R25②/R2-fix F-9234 同族：javadoc/注释行 skip，键串只数
     * 代码行；一行多现计 1。Neo Wp4 同名量具同文回植——本线原缺此量具）。
     */
    private static int countCodeOccurrences(String src, String fragment) {
        int n = 0;
        for (String s : src.lines().toArray(String[]::new)) {
            String t = s.trim();
            if (t.isEmpty() || t.startsWith("//") || t.startsWith("*") || t.startsWith("/*")) {
                continue;
            }
            if (t.contains(fragment)) {
                n++;
            }
        }
        return n;
    }

    private static void pinGuardMixin(Path srcRoot, Path mixinsJson) throws IOException {
        String guard = srcRoot == null ? null : readOrNull(srcRoot.resolve(MIXIN_REL + "/SlotItemHandlerGuardMixin.java"));
        check("钉GUARD mixin 文件缺失", guard != null);
        if (guard != null) {
            check("钉GUARD-宿主锚漂移（SlotItemHandler 非 net.minecraftforge.items 类）",
                    hasExactLine(guard, "import net.minecraftforge.items.SlotItemHandler;")
                            && hasExactLine(guard, "@Mixin(SlotItemHandler.class)"));
            check("钉GUARD-mayPlace 守卫缺失（放=入栈 fork 卡拒）",
                    hasExactLine(guard, "private void mrb$blockCardPlace(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {")
                            && hasExactLine(guard, "if (RestockCardBridge.isForkCard(stack)) {"));
            check("钉GUARD-mayPickup 守卫缺失（拿=槽位 fork 卡拒）",
                    hasExactLine(guard, "private void mrb$blockCardPickup(Player player, CallbackInfoReturnable<Boolean> cir) {")
                            && hasExactLine(guard, "if (RestockCardBridge.isForkCard(((Slot) (Object) this).getItem())) {"));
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
            check("钉GUARD-json mixins.json refmap 键缺失（WP2 shortcut 兑现行）",
                    json.contains("\"refmap\": \"maid_restaurant_business.refmap.json\""));
            // v5-forge-align3 R1-fix 段级声明钉（2026-12-08 综合判断书-R1 主题 C/[5]——W1 批
            // 新三 mixin 只同步了 mixins.json/refmap 两份平行面，钉面零覆盖缺口闭合：段级正则
            // 承载数组归属幂等，归属错段/整条删除即红；Pattern/Matcher 已 import 在役，
            // mixins.json 数组无嵌套数组=[^\]] 锚定安全）
            check("钉MIX-DECL-MR mixins 节缺 WaiterLicenseItemZoneMixin 段级声明（\"mixins\" 数组归属幂等——移入 client/整条删即红，M23 同族）",
                    Pattern.compile("\"mixins\"\\s*:\\s*\\[[^\\]]*\"WaiterLicenseItemZoneMixin\"").matcher(json).find());
            check("钉MIX-DECL-MR mixins 节缺 ZoneSelectionSlotForceMixin 段级声明（归属幂等同上）",
                    Pattern.compile("\"mixins\"\\s*:\\s*\\[[^\\]]*\"ZoneSelectionSlotForceMixin\"").matcher(json).find());
            check("钉MIX-DECL-MR client 节缺 WaiterLicenseScreenZoneMixin 段级声明（\"client\" 数组归属幂等——M23 副本删声明/挪 mixins 节即红）",
                    Pattern.compile("\"client\"\\s*:\\s*\\[[^\\]]*\"WaiterLicenseScreenZoneMixin\"").matcher(json).find());
        }
    }

    /**
     * R2-fix 新钉八枚（WP4-R1 修复轮，M17..M28 账面——判断书 §3/§5）：主题 A 配对位逆映射
     * 单源（负向/计数/收编/headless 行为四型）、主题 B 空单纸契约（null 臂+continue 臂源钉）、
     * 主题 C 宿主护栏（包裹行+processInner 签名源钉）、主题 E 判型精度（TAG_INT×2+
     * warnFloatTruncation+TAG_STRING 源钉）。R25①②自检：计数+负向+行为混编无首现序断言；
     * 负向钉锚错误形态字面（M17 复现原病即红）；行为钉=corePosOf 纯 BlockPos 数学+PrecookTargets
     * 浮点用例（静默截断必变值即红，R25③跨型）。
     */
    private static void pinR2fixPins(Path srcRoot) throws IOException {
        if (srcRoot == null) {
            return;
        }
        String translator = readOrNull(srcRoot.resolve(OTC_REL + "/OrderTranslator.java"));
        String reconciler = readOrNull(srcRoot.resolve(LEDGER_REL + "/LedgerReconciler.java"));
        String faces = readOrNull(srcRoot.resolve(OTC_REL + "/OtcFaces.java"));
        String pairing = readOrNull(srcRoot.resolve(OTC_REL + "/OtcPairing.java"));
        String precook = readOrNull(srcRoot.resolve(PRECOOK_REL));
        String bridge = readOrNull(srcRoot.resolve(OTC_REL + "/RestockCardBridge.java"));
        check("钉R2FIX 源文件缺失（translator/reconciler/faces/pairing〔WP9a 翼几何钉源〕/precook/bridge）",
                translator != null && reconciler != null
                        && faces != null && pairing != null && precook != null && bridge != null);
        if (translator == null || reconciler == null
                || faces == null || pairing == null || precook == null || bridge == null) {
            return;
        }
        // —— 主题 A：配对位逆映射单源（F-9093 P0；M17..M20）——
        check("钉PAIRING-NEG 叠放反查残留禁形（WP9a——旧 pairingPos/corePosOf 随叠放拓扑退役，消费点反传再现即红）",
                countLines(translator, "OtcPairing.pairingPos(") == 0
                        && countLines(translator, "OtcPairing.corePosOf(") == 0);
        check("钉PAIRING-POS wingCoreOf 两腿同判据失守（捕获 resolveTarget+撤卡 withdrawForMachine 各 1，R26 对称；WP9a 换锚）",
                countLines(translator, "RestaurantCoreBlockEntity core = OtcPairing.wingCoreOf(level, machine.getBlockPos());") == 2);
        check("钉PAIRING-SINGLE 收编面失守（Reconciler 内联反查复发=恰 1 处 wingCoreOf；OtcFaces=配对谓词+zone 绑店+绑店侍者三收编点恰 3 处〔随批沿革：T-F9221 zone 面 1→2=waiterShopZone 绑店→核心反查；W1 换段 2026-12-08 2→3=findBoundWaiter 绑店侍者两步解析（C-4/R1-fix T1 1c 同面）——钉PAIRED-SINGLE 意图=防内联扩散非禁合法新消费；WP9a 换锚〕）",
                countLines(reconciler, "OtcPairing.wingCoreOf(") == 1
                        && countLines(faces, "OtcPairing.wingCoreOf(") == 3);
        check("钉PAIRING-SINGLE 定义点缺失（wingCoreOf 本体须在 OtcPairing——禁消费点另写；WP9a 换锚）",
                hasExactLine(pairing, "public static RestaurantCoreBlockEntity wingCoreOf(ServerLevel level, BlockPos machinePos) {"));
        // WP9a：钉PAIRING-MATH 随 pairingPos/corePosOf 退役撤（对象消亡=登记不重建，翼几何
        // 行为钉=SelfCheckV5Wp2 钉P2 承载——禁新钉不补）
        // 〔WP10 载体退役：主题 B 空单纸契约三钉（readFoods 单源/readSpec 空表 null 臂/
        // captureExec 坏纸 continue）与主题 C 宿主护栏钉（entryGuard 包裹+processInner）随
        // ForkOrderPaper/ForkOrderProcessor 入队段退役消亡=登记不重建，防线=审查循环+runServer；
        // F-9094 契约由 RestockCardBridge.readCard 解析源收口承载（禁新钉）。〕
        // —— 主题 E：判型精度（F-9098 P3；M26..M28；readFoods 腿随载体退役撤）——
        check("钉FLOAT-TAG PrecookTargets TAG_INT 精确判型缺失（数值非 int=截断装正常面）",
                hasExactLine(precook, "if (!map.contains(key, Tag.TAG_INT)) {"));
        check("钉FLOAT-TAG readFoodList 外方面 warnFloatTruncation 缺失（外方格式响而不拒）",
                hasExactLine(translator, "ShopLedger.warnFloatTruncation(list, key, \"otc.foodlist\");"));
        check("钉FLOAT-TAG parseSubEntry 份数面 warnFloatTruncation 缺失（float 截断静默装正常面"
                + "——R1F-M10 删响臂行即红）",
                hasExactLine(bridge, "ShopLedger.warnFloatTruncation(sub, TAG_SUB_COUNT, \"otc.subcount\");"));
        check("钉DIM-TYPE 纸面机维键 TAG_STRING 判型缺失/否定算子反转面（非串 getString 静默装空串；WP5-R1 F-9105 清偿——锚=resolveCore 复合条件两键续行整体含 if(nbt!=null&& 前缀〔WP5-R2 T-B 同族候选收口：翻转/绕过 if 门均失配；else-if 拆臂行续行含 ! 不串染〕，F-9100 拆臂行不串染归钉）",
                translator.contains("if (nbt != null && nbt.contains(\"order_machine.dimension\", CompoundTag.TAG_STRING)\n"
                        + "                && nbt.contains(\"order_machine.pos_long\", CompoundTag.TAG_ANY_NUMERIC)) {"));
        check("钉DIM-SPLIT capture-dim-badtype 两臂文案各在位（WP5-R1 F-9100 随批清偿——合并臂拆二，缺任一臂=真因掩盖回潮；T9 整行等值锚）",
                hasExactLine(translator, "\"纸面机址缺 pos_long（纸面不完整），跳过纸面直查走最近配对机兜底：exec={}\", execPosLong);")
                        && hasExactLine(translator, "\"纸面机维键类型不符（非串），跳过纸面直查走最近配对机兜底：exec={}\", execPosLong);"));
    }

    /**
     * R1-fix（mrbf-对拍挂账批-forge 2026-12-03）新钉五枚（T1×3+T3×1+T4×1——判断书 §3/§7；
     * 钉SUB-PARSE 行为钉另节 pinSubParse）。红变异谱 R1F-M1..R1F-M8 账面（每枚先红后绿，
     * R23 副本制——变异只落临时副本，源文件与构建产物零接触）：R1F-M1 删 parseSubEntry
     * ≤0 臂=钉SUB-PARSE 红（shadow 编译行为面）；R1F-M2 expandCard 回退内联两键判据=钉
     * CARD-SYM 红；R1F-M3 Mixin 早退行删=钉ZONE-MISSING 红；R1F-M4 撤卡腿回退 expandCard
     * 形=钉WD-CANCEL 红；R1F-M7 faceChanged 分支回插 return true 并删落穿赋值（R2 [1]
     * 回归形重放）=钉CAPTURE-CHG 红；R1F-M8 zone 循环删 boundShop 合取子句=钉ZONED-BOUND
     * 红。R2-fix 增补：R1F-M9 captureExec 末尾聚合返回改恒真=钉CAPTURE-CHG 红（保位聚合
     * 锚专响，(b)(c) 绿判别互斥）；R1F-M10 删 parseSubEntry 份数响臂行=钉FLOAT-TAG 红
     * （第三 clause，行为面不变判别互斥）。R1F-M5/R1F-M6 行为面谱=SelfCheckV5Wp6
     * （钉BAD-BAG-FILTER/钉POS-USABLE）。R3-fix 增补：R1F-M14 ledger 缺席臂回退
     * return false（R3 [3] 回归形重放——修后形=return faceChanged 刷新事实保留短路）
     * =钉CAPTURE-CHG (e) 红（旧四条件绿判别互斥）；R1F-M11/M12/M13 行为面谱
     * =SelfCheckV5Wp6（钉ESCROW-GATE）。
     */
    private static void pinR1fixPins(Path srcRoot) throws IOException {
        if (srcRoot == null) {
            return;
        }
        String bridge = readOrNull(srcRoot.resolve(OTC_REL + "/RestockCardBridge.java"));
        String mixin = readOrNull(srcRoot.resolve(MIXIN_REL + "/RestockOrderProcessorMixin.java"));
        String faces = readOrNull(srcRoot.resolve(OTC_REL + "/OtcFaces.java"));
        check("钉R1FIX 源文件缺失（bridge/mixin/faces）",
                bridge != null && mixin != null && faces != null);
        if (bridge == null || mixin == null || faces == null) {
            return;
        }
        String translator = readOrNull(srcRoot.resolve(OTC_REL + "/OrderTranslator.java"));
        // —— T1：复合卡子条目判据单源化+四 WARN（[1] P1）——
        check("钉CARD-SYM 解析单源双消费面失守（parseSubEntry 调用恰 2=expandCard 复合分支+"
                + "buildSubcard/Math.max(1 静默份数清零——R1F-M2 expandCard 回退内联判据即红）",
                countLines(bridge, "parseSubEntry(sub") == 2
                        && countLines(bridge, "Math.max(1, subTag.getInt") == 0);
        check("钉ZONE-MISSING Mixin 整卡早退失守（compositeZoneAbsent 调用恰 1+cir.setReturnValue"
                + "(false) 早退形恰 1——R1F-M3 早退行删即红）",
                countLines(mixin, "RestockCardBridge.compositeZoneAbsent(level, warnKey, order)") == 1
                        && countLines(mixin, "cir.setReturnValue(false);") == 1);
        check("钉WD-CANCEL 撤卡腿 childId 直读失守（parseChildId(sub) 双消费面恰 2=解析单源+撤卡"
                + "直读/withdraw-sub-no-dish WARN 恰 1/UUID.fromString 单源恰 1——R1F-M4 撤卡腿回退 "
                + "expandCard 形即红）",
                countLines(bridge, "parseChildId(sub)") == 2
                        && countLines(bridge, "withdraw-sub-no-dish") == 1
                        && countLines(bridge, "UUID.fromString(") == 1);
        // —— T3：captureExec 变化契约回填+面变臂补建落穿（[3]+R2 [1] 合看——四条件臂形断言，
        // (b)(c) 专锚分支内截断形态防 R2 [1] 回归，R25 型②臂体全形补齐）——
        int refreshIdx = translator == null ? -1 : translator.indexOf(
                "RestockCardBridge.refreshCardFaces(target.core(), orderId, execPosLong, toFridge);");
        int elseIdx = refreshIdx >= 0 ? translator.indexOf("} else if", refreshIdx) : -1;
        int badIdx = refreshIdx >= 0 ? translator.indexOf("return true;", refreshIdx) : -1;
        int fallThroughIdx = refreshIdx >= 0
                ? translator.indexOf("skipDishes = covered.keySet();", refreshIdx) : -1;
        check("钉CAPTURE-CHG faceChanged 臂形失守（refresh 在位+skipDishes 双臂恰 2 且分支内"
                + "落穿+分支内禁 return true+末尾聚合返回在位+ledger 缺席臂 return faceChanged "
                + "短路恰 1〔R3-fix 条件 (e)——R1F-M14 回退 return false 即红〕——R1F-M7 分支内"
                + "回插 return true（R2[1] 回归形）即红；R1F-M9 末尾聚合改恒真即红）",
                refreshIdx >= 0 && elseIdx > refreshIdx
                        && countLines(translator, "skipDishes = covered.keySet();") == 2
                        && fallThroughIdx >= 0 && fallThroughIdx < elseIdx
                        && (badIdx < 0 || badIdx > elseIdx)
                        && countLines(translator, "return faceChanged || inserted > 0;") == 1
                        && countLines(translator, "return faceChanged;") == 1);
        // —— T4：zone 扫机绑店过滤补齐（[4] P3）——
        check("钉ZONED-BOUND zone 扫机绑店过滤失守（nearestZonedPairedMachine 签名 boundShop 尾参+"
                + "两循环 boundShop 合取子句恰 2+锚机腿收编点恰 1——R1F-M8 zone 循环删 boundShop 合取子句"
                + "即红）",
                hasExactLine(faces,
                        "@Nullable AbstractZone prep, @Nullable AbstractZone storage, @Nullable RestaurantKey boundShop) {")
                        && countLines(faces,
                                "(boundShop == null || isOwnShopPairing(level, machine, boundShop))") == 2
                        && countLines(faces,
                                "!isOwnShopPairing(level, machine, boundShop)") == 1);
    }

    /** refmap 资源面钉（WP4 Forge 特有——vanilla 锚 SRG 别名=手写 refmap 资源）。 */
    private static void pinRefmap(Path refmap) throws IOException {
        if (refmap == null || !Files.exists(refmap)) {
            VIOLATIONS.add("钉REFMAP refmap 资源缺失（vanilla 锚生产面 apply 会失败，args[2]）");
            return;
        }
        String json = Files.readString(refmap);
        Matcher srg = Pattern.compile("m_\\d+_").matcher(json);
        int srgHits = 0;
        while (srg.find()) {
            srgHits++;
        }
        check("钉REFMAP refmap 零 SRG 别名（m_\\d+_ 命中 0——AP 未出别名，vanilla 锚生产 apply 会失败）",
                srgHits >= 3);
        check("钉REFMAP refmap 未覆盖三 vanilla 锚（setChanged/mayPlace/mayPickup 键面）",
                json.contains("setChanged") && json.contains("mayPlace") && json.contains("mayPickup"));
        // R2-fix 键值对拍钉（F-9096——真值来源=build.gradle dependencies 块实证注记：output.tsrg
        // 官方映射+forge-47.4.10-universal.jar javap 生产覆写；错别名/双段漂移=生产加载故障源）。
        String setChangedKv = "\"setChanged()V\": \"Lnet/minecraft/world/level/block/entity/BlockEntity;m_6596_()V\"";
        String mayPlaceKv = "\"mayPlace(Lnet/minecraft/world/item/ItemStack;)Z\": \"Lnet/minecraftforge/items/SlotItemHandler;m_5857_(Lnet/minecraft/world/item/ItemStack;)Z\"";
        String mayPickupKv = "\"mayPickup(Lnet/minecraft/world/entity/player/Player;)Z\": \"Lnet/minecraftforge/items/SlotItemHandler;m_8010_(Lnet/minecraft/world/entity/player/Player;)Z\"";
        check("钉REFMAP-KV setChanged 键值对拍失守（期望 SRG 全名——错别名钉形不钉义面消解）",
                json.contains(setChangedKv));
        check("钉REFMAP-KV mayPlace 键值对拍失守（期望 SRG 全名）", json.contains(mayPlaceKv));
        check("钉REFMAP-KV mayPickup 键值对拍失守（期望 SRG 全名）", json.contains(mayPickupKv));
        check("钉REFMAP-KV 双段同构失守（mappings/data.searge 逐键相等——三对键值各恰 2 处）",
                countLines(json, setChangedKv) == 2 && countLines(json, mayPlaceKv) == 2
                        && countLines(json, mayPickupKv) == 2);
        // v5-forge-align3 R1-fix 键值对拍扩四臂（2026-12-08 综合判断书-R1 主题 C/[5]——W1 批
        // 新 4 锚 use/init/render/mouseClicked 同 setChangedKv 形态补钉：错别名/任一段删改=
        // 生产 apply 故障源面消解；「删键值七 selfCheck 仍全绿」缺口闭合；refmap 本体零改动）
        String useKv = "\"use\": \"Lcom/mastermarisa/maid_restaurant/item/WaiterLicenseItem;m_7203_(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResultHolder;\"";
        String initKv = "\"init()V\": \"Lcom/mastermarisa/maid_restaurant/client/gui/screen/WaiterLicenseScreen;m_7856_()V\"";
        String renderKv = "\"render(Lnet/minecraft/client/gui/GuiGraphics;IIF)V\": \"Lcom/mastermarisa/maid_restaurant/client/gui/screen/WaiterLicenseScreen;m_88315_(Lnet/minecraft/client/gui/GuiGraphics;IIF)V\"";
        String mouseKv = "\"mouseClicked(DDI)Z\": \"Lcom/mastermarisa/maid_restaurant/client/gui/screen/WaiterLicenseScreen;m_6375_(DDI)Z\"";
        check("钉REFMAP-KV-MR use 键值对拍失守（WaiterLicenseItem;m_7203_ 全名+双段恰 2——错别名/任一段删改即红，M24）",
                json.contains(useKv) && countLines(json, useKv) == 2);
        check("钉REFMAP-KV-MR init 键值对拍失守（WaiterLicenseScreen;m_7856_ 全名+双段恰 2——与 OrderMachineScreen init 串宿主类前缀不同=全串唯一无误伤）",
                json.contains(initKv) && countLines(json, initKv) == 2);
        check("钉REFMAP-KV-MR render 键值对拍失守（WaiterLicenseScreen;m_88315_ 全名+双段恰 2）",
                json.contains(renderKv) && countLines(json, renderKv) == 2);
        check("钉REFMAP-KV-MR mouseClicked 键值对拍失守（WaiterLicenseScreen;m_6375_ 全名+双段恰 2）",
                json.contains(mouseKv) && countLines(json, mouseKv) == 2);
    }

    private static void pinSetupAndRegistry(Path srcRoot) throws IOException {
        if (srcRoot == null) {
            return;
        }
        String setup = readOrNull(srcRoot.resolve(OTC_REL + "/OtcSetup.java"));
        String modItems = readOrNull(srcRoot.resolve(REGISTRY_REL + "/ModItems.java"));
        String capabilities = readOrNull(srcRoot.resolve(REGISTRY_REL + "/ShopCapabilities.java"));
        String runtime = readOrNull(srcRoot.resolve(RUNTIME_REL));
        check("钉SETUP 文件缺失", setup != null && modItems != null && capabilities != null && runtime != null);
        if (setup == null || modItems == null || capabilities == null || runtime == null) {
            return;
        }
        check("钉SETUP-注解行缺失（EventBusSubscriber bus=MOD 声明——FMLCommonSetupEvent 归 mod bus）",
                hasExactLine(setup, "@Mod.EventBusSubscriber(modid = MaidRestaurantBusiness.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)"));
        check("钉SETUP-enqueueWork 缺失（串行域注册）",
                hasExactLine(setup, "event.enqueueWork(OtcSetup::registerFaces);"));
        // WP10 载体退役：钉SETUP-处理器注册行+钉REG-物品注册行两钉=C6 注册路由废除随撤
        // （Neo WP9 同型先例；防线=runServer 门宿主直调）
        check("钉REG-预制表 capability 行缺失（precook_targets——圈末巡检目标项载体）",
                hasExactLine(capabilities, "public static final Capability<PrecookTargets> PRECOOK_TARGETS_CAP =")
                        && hasExactLine(capabilities, "event.addCapability(PRECOOK_TARGETS_KEY, new PrecookProvider(new PrecookTargets()));"));
        check("钉REG-表 3 同维枚举读面缺失（machinePositionsIn——店归属解析数据源）",
                hasExactLine(runtime, "public List<Long> machinePositionsIn(String dimension) {"));
    }

    /**
     * 055h 备菜阈值批钉面（T4 直迁——全链四文件族；R25 逐钉自问过表：BE 拒写臂守卫行=
     * 删臂即红〔M-T4a〕/Packet TYPE 常量值锚 11=改值即红〔M-T4b〕/Screen 底部带 bounds 整行
     * =移位回魂即红〔M-T4c〕；「备菜: 」标签计数=init+setMessage 两写点〔R21 宣称=UI 面
     * 在位，值域语义行为面=钉THRESHOLD-BE 拒写臂承载；生产链端到端=RESIDUALS 既有
     * 「预制巡检端到端」承载〕）。钉名前缀 THRESHOLD 三枚=跨线 grep 对账锚 R10
     * （Neo 055h 同族钉=Wp4 组 3/5 新锚形态）。
     */
    private static void pinStockThresholdChain(Path srcRoot) throws IOException {
        if (srcRoot == null) {
            return;
        }
        String be = readOrNull(srcRoot.resolve(BOARD_BE_REL));
        String packet = readOrNull(srcRoot.resolve(BOARD_PACKET_REL));
        String menu = readOrNull(srcRoot.resolve(BOARD_MENU_REL));
        String screen = readOrNull(srcRoot.resolve(BOARD_SCREEN_REL));
        check("钉THRESHOLD-BE 055h 阈值链 BE 面失守（键常量/缺省与值域上界常量/域外拒写臂守卫行+WARN 文案/readBoundedInt 单源定义/stockThresholdOf 家族读点/读档实参行/落档 putInt 行任一缺或漂移——M-T4a 删守卫臂即红）",
                be != null
                        && countLines(be, "public static final String TAG_STOCK_THRESHOLD = \"StockThreshold\";") == 1
                        && countLines(be, "public static final int DEFAULT_STOCK_THRESHOLD = 0;") == 1
                        && countLines(be, "public static final int STOCK_THRESHOLD_CEIL = PrecookTargets.MAX_N;") == 1
                        && countLines(be, "if (v < STOCK_THRESHOLD_FLOOR || v > STOCK_THRESHOLD_CEIL) {") == 1
                        && countLines(be, "[mrb] 备菜阈值值域外拒写") == 1
                        && countLines(be, "private static int readBoundedInt(CompoundTag tag, String key, int def,") == 1
                        && countLines(be, "public static int stockThresholdOf(ServerLevel level, BlockPos machinePos) {") == 1
                        && countLines(be, "STOCK_THRESHOLD_FLOOR, STOCK_THRESHOLD_CEIL, \"备菜阈值\");") == 1
                        && countLines(be, "tag.putInt(TAG_STOCK_THRESHOLD, this.stockThreshold);") == 1);
        check("钉THRESHOLD-PACKET 055h 写通道失守（TYPE=11 常量值锚/decode int 分支判据/handle case 写行任一缺或漂移——M-T4b 改 11→12 即红）",
                packet != null
                        && countLines(packet, "public static final int TYPE_STOCK_THRESHOLD = 11;") == 1
                        && countLines(packet, "type == TYPE_STOCK_THRESHOLD") == 1
                        && countLines(packet, "case TYPE_STOCK_THRESHOLD: board.setStockThreshold(msg.intValue); break;") == 1);
        check("钉THRESHOLD-MENU 055h GUI 读面失守（getStockThreshold 现取家族行缺——缺席窗=0 关态真值）",
                menu != null
                        && countLines(menu, "public int getStockThreshold() { ScheduleBoardBlockEntity b = board(); return b == null ? 0 : b.getStockThreshold(); }") == 1);
        check("钉THRESHOLD-SCREEN 055h UI 面失守（备菜标签 init+setMessage 两写点/stock ± TYPE 写点恰 2/底部带五 bounds 整行锚/两阈值标签 draw 行任一缺或漂移——M-T4c bounds 移位回魂即红）",
                screen != null
                        && countLines(screen, "Component.literal(\"备菜: \" + getOnOff(menu.isAutoPreCooking()))") == 1
                        && countLines(screen, "Component.literal(\"备菜: \" + getOnOff(newVal))") == 1
                        && countLines(screen, "TYPE_STOCK_THRESHOLD, newVal") == 2
                        && hasExactLine(screen, "}).bounds(x + 16, washBtnY, 18, smallBtnHeight).build());")
                        && hasExactLine(screen, "}).bounds(x + 58, washBtnY, 18, smallBtnHeight).build());")
                        && hasExactLine(screen, "}).bounds(x + 90, washBtnY, 40, smallBtnHeight).build());")
                        && hasExactLine(screen, "}).bounds(x + 144, washBtnY, 18, smallBtnHeight).build());")
                        && hasExactLine(screen, "}).bounds(x + 186, washBtnY, 18, smallBtnHeight).build());")
                        && countLines(screen, "Component.literal(\"§7备菜阈值\")") == 1
                        && countLines(screen, "Component.literal(\"§7洗碗阈值\")") == 1);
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
                hasExactLine(itemLedger, "List<Long> positionsOfKind(String kind) {")
                        && hasExactLine(shopLedger, "public List<Long> positionsOfKind(String kind) {"));
        // 钉LEDGER-READ countOfKind 检查项退役（2026-12-08 T5 丙 换源随批=countOfKind 生产
        // 调用 0 处后裁撤——Neo 51c766d [5] 同面申报；账本聚合读口在活读形态无业务语义）
    }
}
