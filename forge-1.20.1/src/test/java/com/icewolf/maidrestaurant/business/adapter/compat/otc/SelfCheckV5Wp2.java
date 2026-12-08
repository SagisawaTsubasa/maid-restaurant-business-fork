package com.icewolf.maidrestaurant.business.adapter.compat.otc;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.jar.JarFile;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * V5forge-WP2 配对识别判别钉自检（src/test plain main；gradle {@code selfCheckV5Wp2}
 * 任务跑〔build.gradle 已挂 check.dependsOn〕）。形态沿 SelfCheckV5Wp1（WP1）方法学+
 * Neo 线 WP2 钉面（c56b2c0）R10 对拍，Forge 换形差异两处：①注册面声明=build.gradle
 * jar/jarJar manifest MixinConfigs 行计数臂+产物 jar MANIFEST 产物面臂（Forge 47 无
 * mods.toml [[mixins]]——fmlloader/fmlcore/javafmllanguage/mapped 四 jar grep -a 零
 * mixin 解析面实证 2026-11-28），无 mods.toml 臂；②组合根 registerConfig 行=
 * ModLoadingContext Forge 形态。
 * R2-fix（2026-11-28 综合判断书-R2 T4/T5）：钉P3 整行化（@Mixin 整行+@Inject/@At 合一
 * 整行+@Shadow/@Final 整行化——contains 可被 javadoc 污染假绿清偿[3]）+归属化（LOADED
 * 门/%20 门/接线/直写四臂 lineInsideBody 方法体归属——挪死方法假绿清偿[6]，helper 同源
 * 自 WP1）+json 容并化（尾逗号归一——WP4 加第二 mixin 条目假红源清偿[7]）+钉P7 产物
 * jar 双臂（reobfJarJar 发布件+jarJar all 件 MANIFEST MixinConfigs——产物面缺口[4]）
 * +钉P6 shouldWarn 四形态行为钉（F-9044 三句式守卫，Neo 钉Q2 同款）+钉P5 label 真值
 * 订正（[9]）。
 * 防护面如实声明（R21）：本钉覆盖 ①ownerMatches 判据行为（五断言：双侧 null/核心空串/
 * 相等/不等/机器 null——判据体改动即红）；②pairingPos 配对位语义（above——方向改即红）；
 * ③mixin 注册面（mixins.json 声明 RestaurantCoreTickMixin+包+required=true 三行〔容并
 * 等值〕；build.gradle manifest MixinConfigs 行计数≥2〔jar+jarJar 双声明，发布件=
 * reobfJarJar 输出须自带声明〕；mixin 源 @Mixin 宿主整行+@Inject/@At 合一整行+@Shadow/
 * @Final 整行锚+配对驱动 %20 门〔mrb$pairingTick 体归属〕+evaluate 接线整行〔体归属〕
 * +otc_paired NBT 直写整行〔体归属〕——删任一即红；package-info R7 整包禁区声明）；
 * ④otc_paired 键面单源（带引号字面量全树仅 OtcPairing.java——复制即红）；⑤三把门行
 * （OtcPairing LOADED 门行〔evaluate 体归属——非 FML 上下文短路=判钉可达面把门，
 * R2-fix T5 真值订正[9]〕/OtcCompat.open() 内 requireLoaded(LOADED) 行〔大声失败链〕
 * /组合根 registerConfig 行〔全局配置注册〕——行归属判定：LOADED 门=本类 lineInsideBody；
 * OtcCompat/主类两件归属=WP1 钉C lineInsideBody 已覆盖，不重复改）；⑥shouldWarn 节流
 * 闸四形态行为（F-9044：首条必响/间隔内静默/间隔到必响/时钟回退必响——删任一子句即红，
 * M22/M23）；⑦产物 jar MANIFEST MixinConfigs 双件等值（jar 缺失/属性缺失/值漂移一律红
 * =非静默跳过——M9 源面臂与产物真件臂解耦：产物臂负向证据由 M24a/b zipfile 剥属性
 * 副本专供，分工防误判）。
 * 不可静态钉面（残余，防线=路线 B 生产服/真机清单）：生产形态 mixin apply、evaluate
 * 端到端（需 ServerLevel+OTC BE）、otc_paired NBT 存档往返（真机）。
 *
 * <p>红变异逐钉命名（R20，不跑红拍=钉不可收；R23 副本制——变异只落临时副本，源文件
 * 零接触；每轮 fresh+单变异=归因单源〔WP1 R1-fix T1 口径〕；期望数=逐位验收口径，
 * R3 复验核对；证据 log=wp2-redpin-evidence-r2fix.log）：</p>
 * <ul>
 * <li>M1 红变异=ownerMatches 改 return true 常驻（RED 4：钉P1 四 false 断言，正臂绿）
 *     （javac 变异副本前置 classpath）；M2=pairingPos 改 corePos.below()（RED 1）
 *     （javac 同上）；</li>
 * <li>M3=mixins.json 撤 RestaurantCoreTickMixin 条目（RED 1——容并臂仍缺条目红）；
 *     M4=required:true→false（RED 1）；M5=%20 门改 %10L（RED 1）；M6=删 evaluate 两行
 *     （RED 1：接线归属臂）；M7=删 putBoolean 行（RED 1：直写归属臂）；M8=mixin 内复制
 *     otc_paired 带引号字面量（RED 1：钉P4）；M9=build.gradle 删一处 MixinConfigs 行
 *     （计数 2→1，RED 1——只守源面臂）；M10=OtcPairing 删 LOADED 门行（RED 1：归属臂
 *     定位失败）；M11=OtcCompat 删 requireLoaded 行（RED 1）；M12=主类删 registerConfig
 *     行（RED 1）；</li>
 * <li>M13=删 @Mixin 宿主行（RED 1：整行臂）；M14=删 @Inject 整行（RED 1：合一整行臂）；
 *     M15=@At("HEAD")→@At("RETURN") 同行改写（RED 1：合一整行臂第二形态）；M16=删
 *     @Shadow 行〔javadoc「@Shadow @Final」串仍在=审查[3] 场景直拍，钉必须红〕（RED 1）；
 *     M17=mixins.json package 值改（RED 1）；M18=副本删 package-info.java（RED 1）；
 *     M19=ownerMatches 比较取反 !equals（RED 3：正臂/异名臂/有值null 臂——equals 对
 *     null 实参返 false 故取反为 true，判断书 M19「2」经独立验算订正为 3）（javac 前置）；</li>
 * <li>M20 反变异=mixins.json 条目尾逗号形态（期望 GREEN——容并化保持绿，[7] 假红源已消
 *     的判别性证据）；</li>
 * <li>M21=OtcPairing LOADED 门块挪入新私有死方法（RED 1：归属臂——[6] 场景直拍）；
 *     M22=shouldWarn 删首条子句（RED 1：钉P6 首条臂）；M23=删回退子句（RED 1：钉P6
 *     回退臂）（均 javac 前置）；</li>
 * <li>M24a/M24b=zipfile 剥产物 jar MANIFEST MixinConfigs 属性副本（发布件/all 件各一轮，
 *     RED 各 1：钉P7 对应臂）；</li>
 * <li>CF-neg=OtcPairing 副本注入语法错误（删 ownerMatches 闭括号）——中止形态：
 *     compile-failed 行在、无 GREEN/RED 判定行（F-9065 WP2 面清偿）。</li>
 * </ul>
 *
 * <p>用法：gradlew selfCheckV5Wp2；args[0]=src/main/java 根，args[1]=build.gradle 路径，
 * args[2]=OtcCompat.java 路径，args[3]=MaidRestaurantBusiness.java 路径，args[4]=发布件
 * jar（reobfJarJar output.jar，钉P7），args[5]=all 件 jar（build/libs/*-all.jar，钉P7）
 * （gradle 任务传；args[4]/args[5] 缺参或 jar 缺失=钉P7 记红，非静默跳过）。</p>
 */
public final class SelfCheckV5Wp2 {
    private static final List<String> VIOLATIONS = new ArrayList<>();
    private static final List<String> RESIDUALS = new ArrayList<>();
    // 钉P2 实跑标志（R21 横幅诚实化：BlockPos headless 不可载转残余时，GREEN 横幅不得虚称 P2 覆盖）
    private static boolean pinPairingPosRan = false;

    private static final String OTC_PAIRING_REL =
            "com/icewolf/maidrestaurant/business/adapter/compat/otc/OtcPairing.java";
    private static final String CORE_TICK_MIXIN_REL =
            "com/icewolf/maidrestaurant/business/adapter/mixin/RestaurantCoreTickMixin.java";
    private static final String PACKAGE_INFO_REL =
            "com/icewolf/maidrestaurant/business/adapter/mixin/package-info.java";
    private static final String MIXINS_JSON_NAME = "maid_restaurant_business.mixins.json";
    // MixinConfigs 期望值单源（R18/R2-fix T4-D）：manifest 行与钉P7 产物臂自此取
    private static final String MIXIN_CONFIGS_VALUE = "maid_restaurant_business.mixins.json";
    // 判据串单源（R18）：manifest 行 jar/jarJar 两处字节一致才能过计数≥2 臂（对齐风格让位单源）
    private static final String MIXIN_CONFIGS_LINE = "'MixinConfigs': \"" + MIXIN_CONFIGS_VALUE + "\",";
    private static final String REGISTER_CONFIG_LINE =
            "ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, GlobalConfig.SPEC, GLOBAL_CONFIG_FILE);";
    // R2-fix T4-A/B：整行锚与签名行单源（多臂共用同一期望行时只写一遍——复制面=漂移面）
    private static final String MIXIN_TICK_SIG = "private void mrb$pairingTick(CallbackInfo ci) {";
    private static final String EVALUATE_SIG =
            "public static BlockPos evaluate(ServerLevel level, RestaurantCoreBlockEntity core, boolean previousPaired) {";
    private static final String LOADED_GATE_LINE = "if (!OtcCompat.LOADED) {";
    private static final String MIXIN_GATE_LINE = "if (time % 20L == 0L) {";
    private static final String MIXIN_WIRE_LINE = "BlockPos lockedMachine = OtcPairing.evaluate(serverLevel, self, previous);";
    private static final String MIXIN_PUT_LINE = "self.getPersistentData().putBoolean(OtcPairing.TAG_OTC_PAIRED, paired);";

    private SelfCheckV5Wp2() {
    }

    public static void main(String[] args) throws Exception {
        Path srcRoot = args.length > 0 ? Path.of(args[0]) : null;
        Path buildGradle = args.length > 1 ? Path.of(args[1]) : null;
        Path otcCompatSrc = args.length > 2 ? Path.of(args[2]) : null;
        Path mainSrc = args.length > 3 ? Path.of(args[3]) : null;
        Path releaseJar = args.length > 4 ? Path.of(args[4]) : null;
        Path allJar = args.length > 5 ? Path.of(args[5]) : null;

        pinOwnerMatches();
        pinPairingPos();
        pinShouldWarn();
        pinGuardCallSites(srcRoot);
        pinMixinRegistration(srcRoot, buildGradle);
        pinTagSingleSource(srcRoot);
        pinGateLines(srcRoot, otcCompatSrc, mainSrc);
        pinArtifactJars(releaseJar, allJar);

        RESIDUALS.add("生产形态 mixin apply/evaluate 端到端/otc_paired NBT 存档往返：headless 不可静态证——防线=路线 B 生产服/真机清单（dev runServer 已按 WP0 判定降级，grep 日志须 -a 防 GBK 假阴性）");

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
        String p2Arm = pinPairingPosRan ? "钉P2 翼几何（左右紧邻）"
                : "钉P2 转残余（headless 不可载，见 residual——不虚称覆盖）";
        System.out.println("SelfCheckV5Wp2 GREEN: 钉P1 ownerMatches 五断言 / " + p2Arm + " / "
                + "钉P6 shouldWarn 四形态（F-9044 三句式） / "
                + "钉P3 mixin 注册面（mixins.json 三行〔容并〕+build.gradle manifest MixinConfigs≥2"
                + "+@Mixin/@Inject+@At/@Shadow+@Final 整行锚+%20 门/接线/直写归属三臂+package-info） / "
                + "钉P4 otc_paired 键面单源 / "
                + "钉P5 OtcPairing LOADED 门行（evaluate 体归属）+OtcCompat requireLoaded 把门行"
                + "+组合根 registerConfig 行 / "
                + "钉P7 产物 jar MANIFEST MixinConfigs 双件（发布件+all 件） / "
                + "钉P6-W shouldWarn 调用点×2+写点×2（WP3 挂账 F-9077 清偿）+钉T1 隔离本体（F-9078 清偿）");
        for (String r : RESIDUALS) {
            System.out.println("  [residual] " + r);
        }
    }

    /** 钉P1：ownerMatches 判据行为五断言（M1/M19 红变异锚；同包直调包私有静态）。 */
    private static void pinOwnerMatches() {
        check("钉P1 ownerMatches(null,null) 应 false", !OtcPairing.ownerMatches(null, null));
        check("钉P1 ownerMatches(空串,任意) 应 false", !OtcPairing.ownerMatches("", "someone"));
        check("钉P1 ownerMatches(同名,同名) 应 true", OtcPairing.ownerMatches("alice", "alice"));
        check("钉P1 ownerMatches(异名) 应 false", !OtcPairing.ownerMatches("alice", "bob"));
        check("钉P1 ownerMatches(有值,null) 应 false", !OtcPairing.ownerMatches("alice", null));
    }

    /** 钉P2：isWingNeighbor 翼几何语义（WP9a 左右紧邻机械同步——M2 红变异锚；BlockPos/Direction
     * 纯数学类 headless 可载，失败转残余；两翼位 true+旧叠放位/同格 false）。 */
    private static void pinPairingPos() {
        try {
            BlockPos core = new BlockPos(1, 2, 3);
            Direction facing = Direction.NORTH;
            boolean wings = OtcPairing.isWingNeighbor(core, facing, core.relative(facing.getClockWise()))
                    && OtcPairing.isWingNeighbor(core, facing, core.relative(facing.getCounterClockWise()));
            boolean legacyStacked = OtcPairing.isWingNeighbor(core, facing, core.above());
            boolean sameCell = OtcPairing.isWingNeighbor(core, facing, core);
            pinPairingPosRan = true;
            check("钉P2 翼几何应两翼位 true 且旧叠放位/同格 false（实得 wings=" + wings
                    + " legacyStacked=" + legacyStacked + " sameCell=" + sameCell + "）",
                    wings && !legacyStacked && !sameCell);
        } catch (Throwable t) {
            RESIDUALS.add("钉P2 BlockPos/Direction headless 不可载（" + t.getClass().getSimpleName() + "）——转真机/审查");
        }
    }

    /**
     * 钉P6：shouldWarn 节流闸四形态行为（F-9044 守卫，R2-fix T2；同包直调包私有静态，
     * 与钉P1 ownerMatches 同形态；Neo 线 SelfCheckV5Wp3 钉Q2 同款四断言；M22/M23 红变异
     * 锚——删首条子句/删回退子句即红）。
     */
    private static void pinShouldWarn() {
        check("钉P6 shouldWarn 首条必响（哨兵不参与减法，F-9044）", OtcPairing.shouldWarn(0L, Long.MIN_VALUE));
        check("钉P6 shouldWarn 间隔内静默（199<200）", !OtcPairing.shouldWarn(199L, 0L));
        check("钉P6 shouldWarn 间隔到必响（200）", OtcPairing.shouldWarn(200L, 0L));
        check("钉P6 shouldWarn 时钟回退必响（跨世界时基）", OtcPairing.shouldWarn(50L, 100L));
    }

    /**
     * 钉P6-W/钉T1（WP3 批挂账清偿——修复本体判别钉纪律，R3 两 P3 同根教训）：shouldWarn
     * 纯函数行为钉（钉P6）绿而调用点/写点/隔离体静默丢失不可辨=假绿源。守卫面=
     * ①F-9077 调用点=warnThrottled/logCrashThrottled 两闸体恒 2 处（新增第三调用点须同步
     * 本计数钉）；②F-9077 写点=时间戳推进恒 2 处（两闸共用时间戳，状态配对纪律）；③F-9078
     * T1 隔离本体=mrb$pairingTick 体 lineInsideBody catch(Throwable)+logCrashThrottled
     * 调用行（钩级隔离修复被摘=静默丢失即红）。变异锚=wp3 红拍谱 M16/M17。
     */
    private static void pinGuardCallSites(Path srcRoot) throws IOException {
        if (srcRoot == null) {
            VIOLATIONS.add("钉P6-W src 根路径缺参（args[0]）");
            return;
        }
        Path pairingSrc = srcRoot.resolve(OTC_PAIRING_REL);
        if (!Files.exists(pairingSrc)) {
            VIOLATIONS.add("钉P6-W OtcPairing 源缺失：" + OTC_PAIRING_REL);
            return;
        }
        check("钉P6-W shouldWarn 调用点计数≠2（warnThrottled/logCrashThrottled 两闸体——闸调用点断链即红）",
                countExactLines(pairingSrc, "if (shouldWarn(gameTime, lastRejectionWarnGameTime)) {") == 2);
        check("钉P6-W 时间戳写点计数≠2（lastRejectionWarnGameTime 推进恒 2 处——状态配对失守即红）",
                countExactLines(pairingSrc, "lastRejectionWarnGameTime = gameTime;") == 2);
        Path mixinSrc = srcRoot.resolve(CORE_TICK_MIXIN_REL);
        if (!Files.exists(mixinSrc)) {
            VIOLATIONS.add("钉P6-W mixin 源缺失：" + CORE_TICK_MIXIN_REL);
            return;
        }
        check("钉T1 隔离本体缺失（mrb$pairingTick 体无 catch(Throwable)——钩级隔离修复丢失）",
                lineInsideBody(mixinSrc, "private void mrb$pairingTick(CallbackInfo ci) {", "} catch (Throwable t) {"));
        check("钉T1 隔离臂调用行缺失（logCrashThrottled 未在 pairingTick 体接线——节流 ERROR 断链）",
                lineInsideBody(mixinSrc, "private void mrb$pairingTick(CallbackInfo ci) {",
                        "OtcPairing.logCrashThrottled(serverLevel.getGameTime(), self.getBlockPos(), t);"));
    }

    /** 钉P3：mixin 注册面（M3..M9/M13..M18 红变异锚）。 */
    private static void pinMixinRegistration(Path srcRoot, Path buildGradle) throws IOException {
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
            // json 三臂容并等值（R2-fix T4-C：剥一个尾逗号再 trim 等值——期望串去逗号，
            // WP4 加第二 mixin 条目（现有条目必带尾逗号）不再假红，末成员无逗号形态亦兼容）
            if (!hasExactLineInString(json, "\"RestaurantCoreTickMixin\"")) {
                VIOLATIONS.add("钉P3 mixins.json 未声明 RestaurantCoreTickMixin");
            }
            if (!hasExactLineInString(json, "\"package\": \"com.icewolf.maidrestaurant.business.adapter.mixin\"")) {
                VIOLATIONS.add("钉P3 mixins.json 包声明漂移");
            }
            if (!hasExactLineInString(json, "\"required\": true")) {
                VIOLATIONS.add("钉P3 mixins.json required=true 漂移（声明面大声失败失守=R5 分级）");
            }
        }
        if (buildGradle == null || !Files.exists(buildGradle)) {
            VIOLATIONS.add("钉P3 build.gradle 路径缺参或不存在（args[1]=" + buildGradle + "）");
        } else {
            int count = countExactLines(buildGradle, MIXIN_CONFIGS_LINE);
            if (count < 2) {
                VIOLATIONS.add("钉P3 build.gradle manifest MixinConfigs 声明计数=" + count
                        + "（期望≥2=jar 与 jarJar 双声明——发布件=reobfJarJar 输出须自带声明，"
                        + "Forge 47 无 mods.toml [[mixins]]；产物面臂=钉P7，M9 只红此源面臂）");
            }
        }
        Path mixinSrc = srcRoot.resolve(CORE_TICK_MIXIN_REL);
        if (!Files.exists(mixinSrc)) {
            VIOLATIONS.add("钉P3 mixin 类缺失：" + CORE_TICK_MIXIN_REL);
        } else {
            String src = Files.readString(mixinSrc);
            // 四锚整行化（R2-fix T4-A：contains 可被 javadoc 污染假绿清偿[3]——exactLineIndex
            // 注释感知+trim 等值使 javadoc 长行恒不匹配）
            check("钉P3 mixin 缺 @Mixin 宿主锚（整行）",
                    hasExactLine(mixinSrc, "@Mixin(RestaurantCoreBlockEntity.class)"));
            check("钉P3 mixin 缺 serverTick @Inject+HEAD 注入点（合一整行——注解单行=语义单位）",
                    hasExactLine(mixinSrc, "@Inject(method = \"serverTick()V\", at = @At(\"HEAD\"))"));
            check("钉P3 mixin 缺 phase @Shadow/@Final 精确锚（整行化）",
                    hasExactLine(mixinSrc, "@Shadow") && hasExactLine(mixinSrc, "@Final"));
            // 把门行三件归属化（R2-fix T4-B：[6] 挪死方法假绿清偿——整行定位+mrb$pairingTick
            // 体深度扫描；%20 门/接线/直写三行同签名归属）
            check("钉P3 配对驱动 %20 门漂移或挪出 mrb$pairingTick 体（wiki 机制 1 红拍验证形态）",
                    lineInsideBody(mixinSrc, MIXIN_TICK_SIG, MIXIN_GATE_LINE));
            check("钉P3 evaluate 接线缺失或挪出 mrb$pairingTick 体（配对职被摘）",
                    lineInsideBody(mixinSrc, MIXIN_TICK_SIG, MIXIN_WIRE_LINE));
            check("钉P3 otc_paired NBT 直写缺失或挪出 mrb$pairingTick 体",
                    lineInsideBody(mixinSrc, MIXIN_TICK_SIG, MIXIN_PUT_LINE));
        }
        check("钉P3 mixin 包缺 package-info（R7 整包禁区声明）",
                Files.exists(srcRoot.resolve(PACKAGE_INFO_REL)));
    }

    /** 钉P4：otc_paired 键面单源（M8 红变异锚；带引号字面量全树仅 OtcPairing.java）。 */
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
     * 钉P5：三把门行（WP1 R1 审查 P3 教训清偿沿守——摘行全绿面收口；LOADED 门=方法体
     * 归属（R2-fix T4-B，[6] 挪死方法假绿清偿），OtcCompat/主类两件归属=WP1 钉C
     * lineInsideBody 已覆盖不重复改）：①OtcPairing LOADED 门行（非 FML 上下文短路=判钉
     * 可达面把门行，R2-fix T5 真值订正[9]）②OtcCompat.open() 内 requireLoaded(LOADED)
     * 行（大声失败链）③组合根 registerConfig 行（全局配置注册，Forge=ModLoadingContext
     * 形态）。
     */
    private static void pinGateLines(Path srcRoot, Path otcCompatSrc, Path mainSrc) throws IOException {
        if (srcRoot == null) {
            VIOLATIONS.add("钉P5 src 根路径缺参（args[0]）");
        } else {
            Path pairingSrc = srcRoot.resolve(OTC_PAIRING_REL);
            if (!Files.exists(pairingSrc)) {
                VIOLATIONS.add("钉P5 OtcPairing 源缺失：" + OTC_PAIRING_REL);
            } else {
                check("钉P5 OtcPairing LOADED 门把门行缺失或挪出 evaluate 体（非 FML 上下文短路被摘/挪死方法=判钉可达面失守）",
                        lineInsideBody(pairingSrc, EVALUATE_SIG, LOADED_GATE_LINE));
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
                    hasExactLine(mainSrc, REGISTER_CONFIG_LINE));
        }
    }

    /**
     * 钉P7：产物 jar MANIFEST MixinConfigs 双件等值（R2-fix T4-D，审查[4]——Forge 47
     * 声明面=MANIFEST（sponge MixinPlatformAgentDefault 承接），丢属性=运行期零 mixin
     * 零异常静默失效；jar 缺失/属性缺失/值漂移一律红=非静默跳过（F-9064「空 classes 树
     * 空转假绿」同族教训前置封堵）。与钉P3 源面计数臂解耦：M9 只红源面臂（副本制下产物
     * 真件不变），产物臂负向证据由 M24a/b zipfile 剥属性副本专供——分工防误判）。
     */
    private static void pinArtifactJars(Path releaseJar, Path allJar) throws IOException {
        check("钉P7 发布件 jar 路径缺参（args[4]=reobfJarJar output.jar）", releaseJar != null);
        check("钉P7 all 件 jar 路径缺参（args[5]=build/libs/*-all.jar）", allJar != null);
        if (releaseJar != null) {
            check("钉P7 发布件 MANIFEST MixinConfigs 缺失或漂移（期望 " + MIXIN_CONFIGS_VALUE + "）: " + releaseJar,
                    manifestMixinConfigsEquals(releaseJar));
        }
        if (allJar != null) {
            check("钉P7 all 件 MANIFEST MixinConfigs 缺失或漂移（期望 " + MIXIN_CONFIGS_VALUE + "）: " + allJar,
                    manifestMixinConfigsEquals(allJar));
        }
    }

    /** 产物 jar main attributes MixinConfigs 等值断言：jar 不存在/无 manifest/属性缺失
     * /值漂移=false（红）。java.util.jar.JarFile=JDK 标准库（零新依赖）。 */
    private static boolean manifestMixinConfigsEquals(Path jar) throws IOException {
        if (!Files.exists(jar)) {
            return false;
        }
        try (JarFile jf = new JarFile(jar.toFile())) {
            if (jf.getManifest() == null) {
                return false;
            }
            String v = jf.getManifest().getMainAttributes().getValue("MixinConfigs");
            return MIXIN_CONFIGS_VALUE.equals(v);
        }
    }

    private static void check(String label, boolean condition) {
        if (!condition) {
            VIOLATIONS.add(label);
        }
    }

    /**
     * 字符串版整行等值+尾逗号容并（R2-fix T4-C：trim 后剥一个尾逗号再等值——json 成员行
     * 逗号形态兼容：现有尾逗号/末成员无逗号均匹配，[7]「WP4 加第二 mixin 条目=现有条目
     * 行必带尾逗号→假红」假红源清消；mixins.json 臂用）。
     */
    private static boolean hasExactLineInString(String content, String expected) {
        for (String line : content.split("\r\n|\r|\n", -1)) {
            String t = line.trim();
            if (t.endsWith(",")) {
                t = t.substring(0, t.length() - 1).trim();
            }
            if (t.equals(expected)) {
                return true;
            }
        }
        return false;
    }

    /** 整行等值断言（trim 后任一非注释行完全相等——防注释骗过 contains 口径，F-9048）。 */
    private static boolean hasExactLine(Path file, String expected) throws IOException {
        return exactLineIndex(file, expected) >= 0;
    }

    /** 整行等值定位（trim 后首个非注释等值行的 0-based 行号，无=-1；块注释状态机同 WP1）。 */
    private static int exactLineIndex(Path file, String expected) throws IOException {
        List<String> lines = Files.readAllLines(file);
        boolean inBlockComment = false;
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i).trim();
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
            if (line.equals(expected)) {
                return i;
            }
        }
        return -1;
    }

    /**
     * 方法体归属判定（R2-fix T4-B 新增——exactLineIndex 把源文件当扁平行表，行挪入未调用
     * 方法仍判「在位」假绿[6]）：以签名行为界做花括号深度扫描，签名行 `{` 起深度 1，逐行
     * 累计至 expected 行，深度归零早于 expected 行=行在体外=false。
     * 同源 helper=SelfCheckV5Wp1 lineInsideBody（WP1 R1-fix T2 形态直迁）。
     * shortcut: 深度扫描不识别注释/字符串内的花括号——当前受检方法体（evaluate/
     * mrb$pairingTick）无含括号注释与串字面量；误判方向=误红（响，安全向），注释带括号
     * 时升级为注释感知。三自检类各持同源 helper，WP3 落地或下次触面时抽公共件
     * （R2 判断书 §六-3 升级条件）。签名行/expected 行任一定位失败（idx&lt;0）=false
     * （响向安全，缺失面由各缺失臂独立红）。
     */
    private static boolean lineInsideBody(Path file, String signature, String expected) throws IOException {
        int sigIdx = exactLineIndex(file, signature);
        int expIdx = exactLineIndex(file, expected);
        if (sigIdx < 0 || expIdx < 0 || expIdx <= sigIdx) {
            return false;
        }
        List<String> lines = Files.readAllLines(file);
        int depth = 0;
        for (int i = sigIdx; i < expIdx; i++) {
            for (int ci = 0; ci < lines.get(i).length(); ci++) {
                char c = lines.get(i).charAt(ci);
                if (c == '{') {
                    depth++;
                } else if (c == '}') {
                    depth--;
                }
            }
            if (depth <= 0) {
                return false; // 方法体在 expected 行之前已闭合（或签名行无开括号）=体外
            }
        }
        return true;
    }

    /** 整行等值计数（钉P3 manifest 双声明计数臂用；块注释状态机同 exactLineIndex）。 */
    private static int countExactLines(Path file, String expected) throws IOException {
        List<String> lines = Files.readAllLines(file);
        boolean inBlockComment = false;
        int count = 0;
        for (String raw : lines) {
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
            if (line.equals(expected)) {
                count++;
            }
        }
        return count;
    }
}
