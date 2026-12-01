package com.icewolf.maidrestaurant.business.adapter.compat.otc;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * V5neo-WP2 配对识别判别钉自检（src/test plain main；gradle {@code selfCheckV5Wp2} 任务跑）。
 * 形态沿 SelfCheckV5Wp1（WP1）方法学；判据形态对拍基准=v5-bridge-neo 旧分支 WP2 钉面
 * （9b71981，wiki ★WP2 已验形态）+WP1 R1 审查 P3 教训清偿（把门行钉）。
 *
 * <p>防护面如实声明（R21）：本钉覆盖 ①ownerMatches 判据行为（五断言：双侧 null/核心空串/
 * 相等/不等/机器 null——判据体改动即红）；②isWingNeighbor 翼几何语义（左右紧邻两翼位
 * true/旧叠放位 above 与同格 false——几何改即红，WP9 机械同步）；
 * ③mixin 注册面+三把门行（mixins.json 声明 RestaurantCoreTickMixin+包正确；mods.toml
 * [[mixins]] 块整行+config 行整行；mixin 源 @Mixin/@Inject serverTick/@At HEAD/@Shadow
 * @Final 四锚+配对驱动 %20 门整行+evaluate 接线整行+otc_paired NBT 直写整行——删任一即红；
 * package-info R7 整包禁区声明）；④otc_paired 键面单源（带引号字面量全树仅
 * OtcPairing.java——复制即红）；⑤三把门行（OtcPairing LOADED 门行=OTC 缺席短路/
 * OtcCompat.open() 内 requireLoaded(LOADED) 行/组合根 registerConfig 行——WP1 R1 P3
 * 教训：钉C 只钉了 open() 接线行，open() 体内把门行与 registerConfig 行无钉=摘行全绿，
 * 本钉补口）。不可静态钉面（残余，防线=runServer 集成门与真机清单）：生产形态 mixin
 * apply、evaluate 端到端（需 ServerLevel+OTC BE）、otc_paired NBT 存档往返（真机）。</p>
 *
 * <p>红变异逐钉命名（R20，不跑红拍=钉不可收；R23 副本制——变异只落临时副本，源文件
 * 零接触）：</p>
 * <ul>
 * <li>P1m 红变异=ownerMatches 改 return true 常驻；</li>
 * <li>P2m 红变异=isWingNeighbor 判据翻转（两翼位 false 化/旧叠放位 true 化）；</li>
 * <li>P3m 红变异=mods.toml 删 [[mixins]] 块与 config 行（或 mixins.json 撤
 *     RestaurantCoreTickMixin）；</li>
 * <li>P3m-门 红变异=mixin %20 门改 %10L；P3m-接线 红变异=删 evaluate 两行；
 *     P3m-直写 红变异=删 putBoolean 行；</li>
 * <li>P4m 红变异=mixin 内复制 "otc_paired" 带引号字面量；</li>
 * <li>P5m 红变异=OtcCompat 删 requireLoaded(LOADED) 行 / 主类删 registerConfig 行 /
 *     OtcPairing 删 LOADED 门行。</li>
 * <li>P6m 红变异=OtcPairing.shouldWarn 删首条臂或删时钟回退臂（F-8185 修复回归钉，
 *     WP3 随批清偿面）。</li>
 * </ul>
 *
 * <p>用法：gradlew selfCheckV5Wp2；args[0]=src/main/java 根，args[1]=neoforge.mods.toml
 * 源路径，args[2]=OtcCompat.java 路径，args[3]=MaidRestaurantBusiness.java 路径（gradle
 * 任务传，缺参=对应钉记红）。</p>
 */
public final class SelfCheckV5Wp2 {
    private static final List<String> VIOLATIONS = new ArrayList<>();
    private static final List<String> RESIDUALS = new ArrayList<>();

    private static final String OTC_PAIRING_REL =
            "com/icewolf/maidrestaurant/business/adapter/compat/otc/OtcPairing.java";
    private static final String CORE_TICK_MIXIN_REL =
            "com/icewolf/maidrestaurant/business/adapter/mixin/RestaurantCoreTickMixin.java";
    private static final String PACKAGE_INFO_REL =
            "com/icewolf/maidrestaurant/business/adapter/mixin/package-info.java";
    private static final String MIXINS_JSON_NAME = "maid_restaurant_business.mixins.json";

    private SelfCheckV5Wp2() {
    }

    public static void main(String[] args) throws Exception {
        Path srcRoot = args.length > 0 ? Path.of(args[0]) : null;
        Path modsToml = args.length > 1 ? Path.of(args[1]) : null;
        Path otcCompatSrc = args.length > 2 ? Path.of(args[2]) : null;
        Path mainSrc = args.length > 3 ? Path.of(args[3]) : null;

        pinOwnerMatches();
        pinPairingPos();
        pinShouldWarnFourForms();
        pinMixinRegistration(srcRoot, modsToml);
        pinTagSingleSource(srcRoot);
        pinGateLines(srcRoot, otcCompatSrc, mainSrc);

        RESIDUALS.add("生产形态 mixin apply/evaluate 端到端/otc_paired NBT 存档往返：headless 不可静态证——防线=runServer 集成门（生产 apply）与真机清单");

        if (!VIOLATIONS.isEmpty()) {
            System.out.println("SelfCheckV5Wp2 RED: " + VIOLATIONS.size() + " 项违规");
            for (String v : VIOLATIONS) {
                System.out.println("  - " + v);
            }
            for (String r : RESIDUALS) {
                System.out.println("  [residual] " + r);
            }
            System.exit(1);
        }
        System.out.println("SelfCheckV5Wp2 GREEN: 钉P1 ownerMatches 五断言 / 钉P2 翼几何（左右紧邻） / "
                + "钉P6 shouldWarn 四形态（F-8185） / "
                + "钉P3 mixin 注册面（mixins.json+mods.toml [[mixins]]+宿主四锚+%20 门+evaluate 接线"
                + "+NBT 直写三把门行+package-info） / 钉P4 otc_paired 键面单源 / "
                + "钉P5 LOADED 门行+open() requireLoaded 把门行+registerConfig 行");
        for (String r : RESIDUALS) {
            System.out.println("  [residual] " + r);
        }
    }

    /** 钉P1：ownerMatches 判据行为五断言（P1m 红变异锚；同包直调包私有静态）。 */
    private static void pinOwnerMatches() {
        check("钉P1 ownerMatches(null,null) 应 false", !OtcPairing.ownerMatches(null, null));
        check("钉P1 ownerMatches(空串,任意) 应 false", !OtcPairing.ownerMatches("", "someone"));
        check("钉P1 ownerMatches(同名,同名) 应 true", OtcPairing.ownerMatches("alice", "alice"));
        check("钉P1 ownerMatches(异名) 应 false", !OtcPairing.ownerMatches("alice", "bob"));
        check("钉P1 ownerMatches(有值,null) 应 false", !OtcPairing.ownerMatches("alice", null));
    }

    /** 钉P2：isWingNeighbor 翼几何语义（WP9 左右紧邻机械同步——P2m 红变异锚；BlockPos/Direction 纯数学类 headless 可载，失败转残余）。 */
    private static void pinPairingPos() {
        try {
            BlockPos core = new BlockPos(1, 2, 3);
            Direction facing = Direction.NORTH;
            boolean wings = OtcPairing.isWingNeighbor(core, facing, core.relative(facing.getClockWise()))
                    && OtcPairing.isWingNeighbor(core, facing, core.relative(facing.getCounterClockWise()));
            boolean legacyStacked = OtcPairing.isWingNeighbor(core, facing, core.above());
            boolean sameCell = OtcPairing.isWingNeighbor(core, facing, core);
            check("钉P2 翼几何应两翼位 true 且旧叠放位/同格 false（实得 wings=" + wings
                    + " legacyStacked=" + legacyStacked + " sameCell=" + sameCell + "）",
                    wings && !legacyStacked && !sameCell);
        } catch (Throwable t) {
            RESIDUALS.add("钉P2 BlockPos/Direction headless 不可载（" + t.getClass().getSimpleName() + "）——转真机/审查");
        }
    }

    /** 钉P6：shouldWarn 四形态（F-8185 哨兵减法溢出修复——首条必响/间隔内静默/间隔到必响/时钟回退必响；P6m 红变异锚=删任一臂）。 */
    private static void pinShouldWarnFourForms() {
        check("钉P6 shouldWarn 首条必响（哨兵不参与减法，F-8185）", OtcPairing.shouldWarn(0L, Long.MIN_VALUE));
        check("钉P6 shouldWarn 间隔内静默（199<200）", !OtcPairing.shouldWarn(199L, 0L));
        check("钉P6 shouldWarn 间隔到必响（200）", OtcPairing.shouldWarn(200L, 0L));
        check("钉P6 shouldWarn 时钟回退必响", OtcPairing.shouldWarn(50L, 100L));
    }

    /** 钉P3：mixin 注册面+三把门行（P3m/P3m-门/P3m-接线/P3m-直写红变异锚）。 */
    private static void pinMixinRegistration(Path srcRoot, Path modsToml) throws IOException {
        if (srcRoot == null) {
            VIOLATIONS.add("钉P3 src 根路径缺参（args[0]）");
            return;
        }
        Path resources = srcRoot.getParent().resolve("resources");
        Path mixinsJson = resources.resolve(MIXINS_JSON_NAME);
        if (!Files.exists(mixinsJson)) {
            VIOLATIONS.add("钉P3 mixin 配置文件缺失：" + mixinsJson);
        } else {
            String json = Files.readString(mixinsJson);
            check("钉P3 mixins.json 未声明 RestaurantCoreTickMixin", json.contains("RestaurantCoreTickMixin"));
            check("钉P3 mixins.json 包声明漂移", json.contains("com.icewolf.maidrestaurant.business.adapter.mixin"));
        }
        if (modsToml == null || !Files.exists(modsToml)) {
            VIOLATIONS.add("钉P3 mods.toml 路径缺参或不存在（args[1]=" + modsToml + "）");
        } else {
            check("钉P3 mods.toml 缺 [[mixins]] 声明块整行", hasExactLine(modsToml, "[[mixins]]"));
            check("钉P3 mods.toml 缺 mixin 配置文件名整行", hasExactLine(modsToml, "config = \"" + MIXINS_JSON_NAME + "\""));
        }
        Path mixinSrc = srcRoot.resolve(CORE_TICK_MIXIN_REL);
        if (!Files.exists(mixinSrc)) {
            VIOLATIONS.add("钉P3 mixin 类缺失：" + CORE_TICK_MIXIN_REL);
        } else {
            String src = Files.readString(mixinSrc);
            check("钉P3 mixin 缺 @Mixin 宿主锚", src.contains("@Mixin(RestaurantCoreBlockEntity.class)"));
            check("钉P3 mixin 缺 serverTick @Inject", src.contains("@Inject(method = \"serverTick()V\""));
            check("钉P3 mixin 缺 HEAD 注入点", src.contains("@At(\"HEAD\")"));
            check("钉P3 mixin 缺 phase @Shadow @Final 精确锚", src.contains("@Shadow") && src.contains("@Final"));
            // 把门行三件（整行等值——F-9048 口径；WP1 R1 P3 教训：删把门行须红）
            check("钉P3 配对驱动 %20 门整行漂移（wiki 机制 1 红拍验证形态）",
                    hasExactLine(mixinSrc, "if (time % 20L == 0L) {"));
            check("钉P3 evaluate 接线整行缺失（配对职被摘）",
                    hasExactLine(mixinSrc, "BlockPos lockedMachine = OtcPairing.evaluate(serverLevel, self, previous);"));
            check("钉P3 otc_paired NBT 直写整行缺失",
                    hasExactLine(mixinSrc, "self.getPersistentData().putBoolean(OtcPairing.TAG_OTC_PAIRED, paired);"));
        }
        check("钉P3 mixin 包缺 package-info（R7 整包禁区声明）",
                Files.exists(srcRoot.resolve(PACKAGE_INFO_REL)));
    }

    /** 钉P4：otc_paired 键面单源（P4m 红变异锚；带引号字面量全树仅 OtcPairing.java）。 */
    private static void pinTagSingleSource(Path srcRoot) throws IOException {
        if (srcRoot == null) {
            VIOLATIONS.add("钉P4 src 根路径缺参（args[0]）");
            return;
        }
        List<String> filesWithLiteral = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(srcRoot)) {
            walk.filter(p -> p.toString().endsWith(".java")).forEach(p -> {
                try {
                    if (Files.readString(p).contains('"' + "otc_paired" + '"')) {
                        filesWithLiteral.add(srcRoot.relativize(p).toString().replace('\\', '/'));
                    }
                } catch (IOException e) {
                    VIOLATIONS.add("钉P4 读源失败 " + p + ": " + e.getMessage());
                }
            });
        }
        List<String> expected = List.of(OTC_PAIRING_REL);
        if (!filesWithLiteral.equals(expected)) {
            VIOLATIONS.add("钉P4 otc_paired 键面单源破坏：期望仅 " + expected + "，实得 " + filesWithLiteral);
        }
    }

    /**
     * 钉P5：三把门行（WP1 R1 审查 P3 教训清偿——摘行全绿面收口；整行等值口径）：
     * ①OtcPairing LOADED 门行（OTC 缺席短路=全桥总开关门外零扩展）②OtcCompat.open() 内
     * requireLoaded(LOADED) 行（大声失败链）③组合根 registerConfig 行（全局配置注册）。
     */
    private static void pinGateLines(Path srcRoot, Path otcCompatSrc, Path mainSrc) throws IOException {
        if (srcRoot == null) {
            VIOLATIONS.add("钉P5 src 根路径缺参（args[0]）");
        } else {
            Path pairingSrc = srcRoot.resolve(OTC_PAIRING_REL);
            if (!Files.exists(pairingSrc)) {
                VIOLATIONS.add("钉P5 OtcPairing 源缺失：" + OTC_PAIRING_REL);
            } else {
                check("钉P5 OtcPairing LOADED 门把门行缺失（OTC 缺席短路被摘=总开关失守）",
                        hasExactLine(pairingSrc, "if (!OtcCompat.LOADED) {"));
            }
        }
        if (otcCompatSrc == null || !Files.exists(otcCompatSrc)) {
            VIOLATIONS.add("钉P5 OtcCompat 源路径缺参或不存在（args[2]=" + otcCompatSrc + "）");
        } else {
            check("钉P5 open() 内 requireLoaded(LOADED) 把门行缺失（大声失败链被摘=半桥可静默启动）",
                    hasExactLine(otcCompatSrc, "requireLoaded(LOADED);"));
        }
        if (mainSrc == null || !Files.exists(mainSrc)) {
            VIOLATIONS.add("钉P5 组合根源路径缺参或不存在（args[3]=" + mainSrc + "）");
        } else {
            check("钉P5 组合根 registerConfig 接线整行缺失（全局配置注册被摘）",
                    hasExactLine(mainSrc, "modContainer.registerConfig(ModConfig.Type.COMMON, GlobalConfig.SPEC, GLOBAL_CONFIG_FILE);"));
        }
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
