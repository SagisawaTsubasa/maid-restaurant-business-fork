package com.icewolf.maidrestaurant.business.adapter.compat.otc;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * V5 WP1 判别钉自检（src/test 镜像包——package-private requireLoaded 可直调；plain main
 * 零测试框架依赖，gradle selfCheckV5Wp1 任务跑〔build.gradle 已挂 check.dependsOn〕）。
 * 形态=forge 线 WP1 四钉净基线（8b63eb2）+R1-fix（2026-11-28 综合判断书-R1 T2/T3/T4）：
 * 钉C 升格方法体归属+组合根全序+GLOBAL_CONFIG_FILE 值面（T2）；钉C④ 块界化+forge 块区间
 * 臂+声明面↔编译面配对臂（T3+F-9048）；钉D 基数+必备件断言（T4）；+R2-fix（2026-11-28
 * 综合判断书-R2 T4）：C④ forge 块增节头归属臂（F-9067 清偿，纯增臂无既有臂改写）。
 * 防护面如实声明（R21，逐钉=）：
 * <ul>
 * <li>钉A 大声失败纯函数：requireLoaded(false) 必抛 IllegalStateException 且消息含
 *     OTC_MOD_ID（吞抛/换类型/丢 modId 必红）；requireLoaded(true) 正常返回（误抛必红）。</li>
 * <li>钉B OTC_MOD_ID 单源值：反射读字段防常量折叠假绿（值互换必红）。</li>
 * <li>钉C 接线面整行断言（整行等值+块注释状态机，防注释骗过 contains 口径）：
 *     ①OtcCompat.java LOADED 门解析整行（字段声明=整行钉正确形态）；ModList 真值判定
 *     整行且必须在 resolveLoaded 方法体内（花括号深度扫描归属判定——行挪入未调用方法=
 *     LOADED 类加载期恒 true=闸门静默失效，R1 反例1 补口）；requireLoaded(LOADED) 链路
 *     把门整行且必须在 open() 方法体内（挪死方法=只打日志不校验，R1 反例2 补口）；
 *     ②MaidRestaurantBusiness.java registerConfig 把门整行+OtcCompat.open() 接线整行且
 *     两行都必须在构造器体内（挪上方死 helper=组合根未接线，R1 反例3 补口；F-8194 整行
 *     教训沿守）；GLOBAL_CONFIG_FILE 常量整行值面钉（声明行含值——摘行/改值一臂双抓，
 *     配置静默换文件面）；
 *     ③R19 注册序全序对拍（wiki 0.5.2 组合根序 registerConfig→五件→open）：registerConfig
 *     行早于五件 register 行（R1 反例4 补口）、五件早于 open、registerConfig 早于 open
 *     ——摘行/乱序必红；
 *     ④依赖前置块界化断言（R1 反例1/2 补口——行数窗退役）：mods.toml ordertocook 锚行
 *     上邻节头必须等值 [[dependencies.maid_restaurant_business]]，mandatory=true 与
 *     versionRange="[1.3.6,)" 断言限定锚行所在块（下界=下一 [[ 行或 EOF）——别块行/
 *     整块换节必红；forge 块同机制钉 versionRange="[47.4.0,48)"+节头归属臂（R2-fix T4，
 *     F-9067 清偿——forge 块与 OTC 块同属一 mod 依赖节，同节头常量零新串；M19=forge 块
 *     内容挪 [[mods]] 节即红）（F-9048 前半——OTC 硬闸下界声明面，mods.toml 注释
 *     「一致性断言钉随 WP1 判别钉落位」承诺兑现，注释零改动）；
 *     ⑤声明面↔编译面配对臂（F-9048 后半+R1 反例3，args[4]=build.gradle）：
 *     compileOnly/runtimeOnly fg.deobf('blank:ordertocook:1.3.6') 两行+minecraft forge
 *     1.20.1-47.4.10 行整行等值——编译面坐标升版而声明面区间未动必红。配对钉=校验器非
 *     事实源（mods.toml:1「版本区间唯一事实源」不受侵蚀，钉只读不写无双源复发）；
 *     maid_restaurant 配对臂+mods.toml [0.5.5,) 区间臂（节头归属臂复用 OTC_SECTION_HEADER
 *     零新串）+闸行键面钉+启动 INFO 值面钉随 055 升版批 R1-fix 提前清偿（2026-12-08 综合
 *     判断书-R1 主题 A——F-9059 该腿已咬人一次：闸校验退役 0.5.3 件/0.5.5 裸奔/README 干净
 *     构建必败三后果面）；TLM/geckolib 两腿+SHA map 其余键行仍挂 F-9059/WP7 单源化一次
 *     成型（知情取舍登记在案）。</li>
 * <li>钉D 森罗零类型引用产物级探针+基数断言（R1-fix T4 补口）：扫 args[3]=main classes
 *     目录全树 .class——.class 计数必须&gt;0 且 MaidRestaurantBusiness.class/OtcCompat.class
 *     两必备件存在（零 .class/空目录/指错目录必红，R20「0 compared」空集假绿封堵）；
 *     全树无一含 com/github/ysbbbbbb 包串（引用森罗类型的类其常量池必含该串——常量池
 *     探针语义）。本 JVM classpath 不含 kaleido jar=天然「缺森罗宿主」；回植森罗类型
 *     引用（import+compileOnly 双行同加）→对应 .class 含包串→RED；只回 import 不回
 *     compileOnly 则编译期即红（双保险）。基数断言不针对 class 内容伪造面（超宣称范围）。</li>
 * </ul>
 * 红变异逐钉命名（R20，不跑红拍=钉不可收；R23 副本制——被检文件复制临时副本，钉读副本、
 * 变异改副本，源文件与构建产物零接触；全谱重拍逐轮归因表=综合判断书-R1 批次节）：
 * M1=删 registerConfig 行→钉C② 缺失臂；M2=删 requireLoaded(LOADED) 行→钉C① 缺失臂；
 * M3=ordertocook mandatory=true→false→钉C④ 块内臂；M4=OtcCompat 值换+no-op 变异源
 * 编译替换 class→钉A 红绿双臂+钉B；M5=删 CREATIVE_TABS register 行→钉C③ 缺失臂；
 * M6=registerConfig 挪五件后 open 前→C③ 全序臂×5；M7=registerConfig 挪构造器上方死
 * helper→C② 归属臂；M8=OTC 块压缩→C④ 块内 mandatory 臂；M9=OTC 节头换别节→C④ 节头臂；
 * M10=build.gradle OTC 坐标 1.3.6→1.3.7→C⑤ 配对双臂；M11=classes 清空→钉D 计数臂；
 * M12=build.gradle forge 坐标漂移→C⑤ 配对臂；M13=forge 块 versionRange 漂移→C④ 区间臂；
 * M14=GLOBAL_CONFIG_FILE 值改→C② 值面臂；M15=isLoaded 行挪死 probe()→C① 归属臂；
 * M16=requireLoaded 行挪死 deadGate()→C① 归属臂。R2-fix 增轮（综合判断书-R2 T4
 * /F-9066/F-9067/F-9065 清偿）：M17=主类构造器签名行变异→C② 归属臂×7 红（registerConfig
 * /open/register×5——命名变异负向证据）；M18=open() 签名行变异→C① requireLoaded 归属臂
 * 红 1；M19=forge 块内容（modId..side 五行）挪 [[mods]] 节→C④ forge 节头臂红 1；
 * CF-neg=OtcCompat 副本注入语法错误（删 requireLoaded 方法闭括号）→compile-failed 中止
 * 形态（javac 非零、无 GREEN/RED 判定行）。v5-forge-align3 R1-fix 增轮（2026-12-08 综合
 * 判断书-R1 主题 A）：M20=build.gradle maid_restaurant 坐标 0.5.5→0.5.6→C⑤(配对·MR) 双臂红；
 * M21=闸行键值改一位→C⑤(MR·闸键) 红；M22=INFO 字面 0.5.5→0.5.6→C⑤(MR·INFO) 红
 * （副本制 R23，源与构建产物零接触）。
 * 不在本钉覆盖（防线如实声明）：LOADED 字段 FML 运行时真实值（裸 JVM 判别钉下恒 false
 * ——clinit 防御设计见 OtcCompat 类注；防线=dev 集成/真机日志「Enabled integration」行，
 * runServer 门已按 WP0 判定降级归 WP8）；WP4 起各 register 方法隔离面（随批加钉）。
 *
 * <p>用法：gradlew selfCheckV5Wp1；或 java -cp &lt;test-classes&gt;:&lt;main-classes&gt; \
 *     com.icewolf.maidrestaurant.business.adapter.compat.otc.SelfCheckV5Wp1 \
 *     &lt;OtcCompat.java 源路径&gt; &lt;MaidRestaurantBusiness.java 源路径&gt; \
 *     &lt;mods.toml 源路径&gt; &lt;build/classes/java/main 目录&gt; &lt;build.gradle 路径&gt;</p>
 */
public final class SelfCheckV5Wp1 {

    // 判据串单源（R18：多臂共用同一期望行时只写一遍——复制面=漂移面）
    private static final String REGISTER_CONFIG_LINE =
            "ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, GlobalConfig.SPEC, GLOBAL_CONFIG_FILE);";
    private static final String OPEN_CALL_LINE = "OtcCompat.open();";
    private static final String ISLOADED_LINE = "return modList.isLoaded(OTC_MOD_ID);";
    private static final String REQUIRE_LOADED_LINE = "requireLoaded(LOADED);";
    private static final String MAIN_CTOR_SIG = "public MaidRestaurantBusiness() {";
    private static final String RESOLVE_LOADED_SIG = "private static boolean resolveLoaded() {";
    private static final String OPEN_SIG = "public static void open() {";
    private static final String OTC_ANCHOR = "modId=\"ordertocook\"";
    private static final String OTC_SECTION_HEADER = "[[dependencies.maid_restaurant_business]]";
    private static final String FORGE_ANCHOR = "modId=\"forge\"";
    private static final String GLOBAL_CONFIG_FILE_LINE =
            "public static final String GLOBAL_CONFIG_FILE = \"maid_restaurant_business/global.toml\";";
    // 055-1201 宿主升版 R1-fix（2026-12-08 综合判断书-R1 主题 A）判据串：maid_restaurant
    // mods.toml 锚行/闸行键值整行/启动 INFO 整行（R18 单源——各臂共用只写一遍）
    private static final String MAID_ANCHOR = "modId=\"maid_restaurant\"";
    private static final String MAID_GATE_LINE =
            "'maid_restaurant-0.5.5-1.20.1' : 'bdb6abe1917a7e775b03de4926c3cdf64c6d01cf780a248a43cf73cadd328c82',";
    private static final String MAID_INFO_LINE =
            "LOGGER.info(\"[mrb] V5 bridge entry loaded (injection form: maid_restaurant 0.5.5 / OTC 1.3.6 / TLM as runtime deps)\");";

    public static void main(String[] args) throws Exception {
        List<String> violations = new ArrayList<>();

        // 钉A：大声失败纯函数（吞抛/换类型必红）
        try {
            OtcCompat.requireLoaded(true);
        } catch (Throwable t) {
            violations.add("钉A requireLoaded(true) 误抛: " + t);
        }
        try {
            OtcCompat.requireLoaded(false);
            violations.add("钉A requireLoaded(false) 未抛（大声失败失守=半桥可静默启动）");
        } catch (IllegalStateException expected) {
            String msg = String.valueOf(expected.getMessage());
            if (!msg.contains(OtcCompat.OTC_MOD_ID)) {
                violations.add("钉A 大声失败消息缺 OTC_MOD_ID（可定位性失守）");
            }
        } catch (Throwable wrong) {
            violations.add("钉A requireLoaded(false) 抛错类型（期望 IllegalStateException）: " + wrong);
        }

        // 钉B：OTC_MOD_ID 单源值（反射防常量折叠，R21 同族口径）
        try {
            Object modId = OtcCompat.class.getField("OTC_MOD_ID").get(null);
            if (!"ordertocook".equals(modId)) {
                violations.add("钉B OTC_MOD_ID 漂移: 期望=ordertocook 实际=" + modId);
            }
        } catch (ReflectiveOperationException e) {
            violations.add("钉B OTC_MOD_ID 字段缺失: " + e);
        }

        // 钉C：接线面整行断言+方法体归属+组合根全序+依赖块界+坐标配对
        //（args[0]=OtcCompat.java args[1]=MaidRestaurantBusiness.java args[2]=mods.toml
        //  args[4]=build.gradle〔配对臂，R1-fix T3〕）
        if (args.length < 3) {
            violations.add("钉C 用法: 缺参数（args[0]=OtcCompat.java args[1]=MaidRestaurantBusiness.java"
                    + " args[2]=mods.toml）");
        } else {
            Path otcCompatSrc = Path.of(args[0]);
            Path mainSrc = Path.of(args[1]);
            Path modsToml = Path.of(args[2]);

            // C① LOADED 门解析整行（字段声明=整行钉正确形态）
            if (!hasExactLine(otcCompatSrc,
                    "public static final boolean LOADED = resolveLoaded();")) {
                violations.add("钉C OtcCompat LOADED 门解析整行漂移");
            }
            // C① ModList 真值判定整行+resolveLoaded 体归属（R1 反例1：挪死方法=闸门静默失效）
            if (!hasExactLine(otcCompatSrc, ISLOADED_LINE)) {
                violations.add("钉C ModList 真值判定整行漂移（LOADED 门形态失守）");
            } else if (!lineInsideBody(otcCompatSrc, RESOLVE_LOADED_SIG, ISLOADED_LINE)) {
                violations.add("钉C(归属) ModList 真值判定行不在 resolveLoaded 方法体内（行挪体外=LOADED 恒 true 面）");
            }
            // C① open()→requireLoaded 链路把门整行+open() 体归属（R1 反例2）
            if (!hasExactLine(otcCompatSrc, REQUIRE_LOADED_LINE)) {
                violations.add("钉C open()→requireLoaded 链路把门整行缺失（大声失败执行链被摘除，WP1 R1#2）");
            } else if (!lineInsideBody(otcCompatSrc, OPEN_SIG, REQUIRE_LOADED_LINE)) {
                violations.add("钉C(归属) requireLoaded 链路把门行不在 open() 方法体内（挪死方法=只打日志不校验）");
            }
            // C② registerConfig 把门整行+构造器体归属（F-8194+R1 反例3）
            if (!hasExactLine(mainSrc, REGISTER_CONFIG_LINE)) {
                violations.add("钉C 组合根 registerConfig 把门整行缺失（全局配置注册被摘除——F-8194 教训补口）");
            } else if (!lineInsideBody(mainSrc, MAIN_CTOR_SIG, REGISTER_CONFIG_LINE)) {
                violations.add("钉C(归属) registerConfig 行不在构造器体内（把门行挪出组合根接线面）");
            }
            // C② OtcCompat.open() 接线整行+构造器体归属（R1 反例3 open 变体由序臂误触升正钉）
            int openLine = exactLineIndex(mainSrc, OPEN_CALL_LINE);
            if (openLine < 0) {
                violations.add("钉C 组合根 OtcCompat.open() 接线整行缺失（开闸接线被摘除）");
            } else if (!lineInsideBody(mainSrc, MAIN_CTOR_SIG, OPEN_CALL_LINE)) {
                violations.add("钉C(归属) OtcCompat.open() 行不在构造器体内（开闸挪出组合根接线面）");
            }
            // C② GLOBAL_CONFIG_FILE 常量整行值面钉（声明行含值——摘行/改值一臂双抓）
            if (!hasExactLine(mainSrc, GLOBAL_CONFIG_FILE_LINE)) {
                violations.add("钉C(值面) GLOBAL_CONFIG_FILE 常量整行漂移（期望 maid_restaurant_business/global.toml——配置静默换文件面）");
            }
            // C③ R19 注册序全序对拍：registerConfig→五件→open()（wiki 0.5.2 组合根序）
            //（摘行/乱序必红；R1 反例4 补口=registerConfig 与五件之间相对序臂）
            String[] registerLines = {
                    "ModBlocks.BLOCKS.register(modEventBus);",
                    "ModItems.ITEMS.register(modEventBus);",
                    "ModBlockEntities.BLOCK_ENTITIES.register(modEventBus);",
                    "ModCreativeTabs.CREATIVE_TABS.register(modEventBus);",
                    "ModMenuTypes.MENU_TYPES.register(modEventBus);",
            };
            int cfgLine = exactLineIndex(mainSrc, REGISTER_CONFIG_LINE);
            for (String rl : registerLines) {
                int idx = exactLineIndex(mainSrc, rl);
                if (idx < 0) {
                    violations.add("钉C(R19 注册序) 组合根 register 整行缺失: " + rl);
                } else {
                    if (openLine >= 0 && idx > openLine) {
                        violations.add("钉C(R19 注册序) register 行晚于 OtcCompat.open()（组合根序失守）: " + rl);
                    }
                    if (cfgLine >= 0 && idx < cfgLine) {
                        violations.add("钉C(R19 注册序) register 行早于 registerConfig 行（组合根序失守——registerConfig 必先于五件）: " + rl);
                    }
                    if (!lineInsideBody(mainSrc, MAIN_CTOR_SIG, rl)) {
                        violations.add("钉C(归属) register 行不在构造器体内: " + rl);
                    }
                }
            }
            if (cfgLine >= 0 && openLine >= 0 && cfgLine > openLine) {
                violations.add("钉C(R19 注册序) registerConfig 行晚于 OtcCompat.open()（组合根序失守）");
            }
            // C④ 依赖前置块界化断言（R1 反例1/2 补口——hasLineWithinAfter 行数窗退役）：
            // ordertocook 锚行归属节头必须等值，mandatory/versionRange 断言限定锚行所在块
            //（下界=下一 [[ 行或 EOF）——别块行/整块换节必红
            if (exactLineIndex(modsToml, OTC_ANCHOR) < 0) {
                violations.add("钉C(R19 依赖前置) mods.toml 缺 ordertocook 依赖块锚行");
            } else {
                String otcHeader = sectionHeaderAbove(modsToml, OTC_ANCHOR);
                if (!OTC_SECTION_HEADER.equals(otcHeader)) {
                    violations.add("钉C(依赖前置·节头) ordertocook 锚行归属节头漂移（期望 " + OTC_SECTION_HEADER
                            + "，实际 " + (otcHeader.isEmpty() ? "<无节头>" : otcHeader) + "——整块换节必红）");
                }
                if (!blockContainsLine(modsToml, OTC_ANCHOR, "mandatory=true")) {
                    violations.add("钉C(R19 依赖前置) ordertocook 块 mandatory=true 漂移（LOADED 门契约面失守）");
                }
                if (!blockContainsLine(modsToml, OTC_ANCHOR, "versionRange=\"[1.3.6,)\"")) {
                    violations.add("钉C(R19 依赖前置) ordertocook versionRange 漂移（期望 [1.3.6,)）");
                }
            }
            // C④ forge 块区间臂（F-9048 前半——OTC 硬闸下界声明面，与编译面 forge 坐标配对见 C⑤）
            //+节头归属臂（R2-fix T4/F-9067：forge 块与 OTC 块同属一 mod 依赖节=同一期望
            //常量 OTC_SECTION_HEADER，零新串；整块换节/内容挪别节必红——镜像 OTC 块节头臂形态）
            if (exactLineIndex(modsToml, FORGE_ANCHOR) < 0) {
                violations.add("钉C(F-9048) mods.toml 缺 forge 依赖块锚行");
            } else {
                String forgeHeader = sectionHeaderAbove(modsToml, FORGE_ANCHOR);
                if (!OTC_SECTION_HEADER.equals(forgeHeader)) {
                    violations.add("钉C(依赖前置·节头) forge 锚行归属节头漂移（期望 " + OTC_SECTION_HEADER
                            + "，实际 " + (forgeHeader.isEmpty() ? "<无节头>" : forgeHeader) + "——整块换节必红，F-9067）");
                }
                if (!blockContainsLine(modsToml, FORGE_ANCHOR, "versionRange=\"[47.4.0,48)\"")) {
                    violations.add("钉C(F-9048) forge 块 versionRange 漂移（期望 [47.4.0,48)——OTC 硬闸下界声明面）");
                }
            }
            // C⑤ 声明面↔编译面配对臂（F-9048 后半+R1 反例3；args[4]=build.gradle）
            if (args.length < 5) {
                violations.add("钉C(配对) 用法: 缺参数（args[4]=build.gradle 路径——声明面↔编译面配对臂输入面）");
            } else {
                Path buildGradle = Path.of(args[4]);
                if (!hasExactLine(buildGradle, "compileOnly fg.deobf('blank:ordertocook:1.3.6')")) {
                    violations.add("钉C(配对) build.gradle compileOnly OTC 坐标漂移（期望 blank:ordertocook:1.3.6——mods.toml [1.3.6,)↔编译面配对失守）");
                }
                if (!hasExactLine(buildGradle, "runtimeOnly fg.deobf('blank:ordertocook:1.3.6')")) {
                    violations.add("钉C(配对) build.gradle runtimeOnly OTC 坐标漂移（期望 blank:ordertocook:1.3.6）");
                }
                if (!hasExactLine(buildGradle, "minecraft 'net.minecraftforge:forge:1.20.1-47.4.10'")) {
                    violations.add("钉C(配对) build.gradle forge 坐标漂移（期望 1.20.1-47.4.10——mods.toml [47.4.0,48)↔编译面配对失守，F-9048）");
                }
                // 055-1201 宿主升版 R1-fix（2026-12-08 综合判断书-R1 主题 A——F-9059
                // maid_restaurant 腿提前清偿，TLM/geckolib 两腿仍挂 WP7）：构建坐标配对臂
                //+mods.toml 区间臂+闸行键面钉+启动 INFO 值面钉——闸行键与接线坐标版本名失步
                //（本批病灶：闸校验退役 0.5.3 件）/坐标升版声明区间未动/日志字面漂移（本批
                // 病灶第二型）三面必红
                if (!hasExactLine(buildGradle, "compileOnly fg.deobf('blank:maid_restaurant:0.5.5-1.20.1')")) {
                    violations.add("钉C(配对·MR) build.gradle compileOnly maid_restaurant 坐标漂移（期望 blank:maid_restaurant:0.5.5-1.20.1——声明面 [0.5.5,)↔编译面配对失守，M20）");
                }
                if (!hasExactLine(buildGradle, "runtimeOnly fg.deobf('blank:maid_restaurant:0.5.5-1.20.1')")) {
                    violations.add("钉C(配对·MR) build.gradle runtimeOnly maid_restaurant 坐标漂移（期望 blank:maid_restaurant:0.5.5-1.20.1，M20）");
                }
                if (!hasExactLine(buildGradle, MAID_GATE_LINE)) {
                    violations.add("钉C(MR·闸键) libSha256 maid_restaurant 闸行键值漂移（期望 maid_restaurant-0.5.5-1.20.1=bdb6abe1…——闸行键与接线坐标失步/闸校验退役件面即红，M21）");
                }
                if (!hasExactLine(mainSrc, MAID_INFO_LINE)) {
                    violations.add("钉C(MR·INFO) 启动 INFO 版本字面漂移（期望 maid_restaurant 0.5.5——日志字面与坐标漂移面，M22）");
                }
                if (exactLineIndex(modsToml, MAID_ANCHOR) < 0) {
                    violations.add("钉C(MR·区间) mods.toml 缺 maid_restaurant 依赖块锚行");
                } else {
                    String maidHeader = sectionHeaderAbove(modsToml, MAID_ANCHOR);
                    if (!OTC_SECTION_HEADER.equals(maidHeader)) {
                        violations.add("钉C(MR·区间·节头) maid_restaurant 锚行归属节头漂移（期望 " + OTC_SECTION_HEADER
                                + "，实际 " + (maidHeader.isEmpty() ? "<无节头>" : maidHeader) + "——整块换节必红）");
                    }
                    if (!blockContainsLine(modsToml, MAID_ANCHOR, "versionRange=\"[0.5.5,)\"")) {
                        violations.add("钉C(MR·区间) maid_restaurant versionRange 漂移（期望 [0.5.5,)——宿主 0.5.5 声明面区间失守）");
                    }
                }
            }
        }

        // 钉D：森罗零类型引用产物级探针+基数断言（args[3]=build/classes/java/main；
        // R1-fix T1 删桥守卫；R1-fix T4 基数补口——零 .class/空目录/指错目录必红显形）
        if (args.length < 4) {
            violations.add("钉D 用法: 缺参数（args[3]=build/classes/java/main 目录路径）");
        } else {
            Path classesDir = Path.of(args[3]);
            if (!Files.isDirectory(classesDir)) {
                violations.add("钉D classes 目录缺失（args[3]=" + args[3] + "——编译产物面异常）");
            } else {
                List<Path> classFiles;
                try (Stream<Path> walk = Files.walk(classesDir)) {
                    classFiles = walk.filter(p -> p.toString().endsWith(".class")).toList();
                }
                if (classFiles.isEmpty()) {
                    violations.add("钉D classes 树零 .class（计数=0——空目录/指错目录空转假绿封堵，R20『0 compared』显形）");
                }
                if (!Files.exists(classesDir.resolve("com/icewolf/maidrestaurant/business/MaidRestaurantBusiness.class"))) {
                    violations.add("钉D 必备件缺失: com/icewolf/maidrestaurant/business/MaidRestaurantBusiness.class（产物树不完整/指错目录）");
                }
                if (!Files.exists(classesDir.resolve("com/icewolf/maidrestaurant/business/adapter/compat/otc/OtcCompat.class"))) {
                    violations.add("钉D 必备件缺失: adapter/compat/otc/OtcCompat.class（产物树不完整/指错目录）");
                }
                boolean hit = false;
                for (Path p : classFiles) {
                    try {
                        // ISO-8859-1=字节 1:1 映射 char——二进制常量池安全字符串化探针
                        if (new String(Files.readAllBytes(p), StandardCharsets.ISO_8859_1)
                                .contains("com/github/ysbbbbbb")) {
                            hit = true;
                            break;
                        }
                    } catch (IOException e) {
                        throw new UncheckedIOException("钉D class 读取失败（响，禁静默跳过）: " + p, e);
                    }
                }
                if (hit) {
                    violations.add("钉D 森罗类型引用回植: classes 树含 com/github/ysbbbbbb 包串"
                            + "（0.5.7 定裁桥删——jar 内零森罗类型引用失守，缺失态 NCDFE 复活面）");
                }
            }
        }

        if (!violations.isEmpty()) {
            System.out.println("SelfCheckV5Wp1 RED: " + violations.size() + " 项违规");
            for (String v : violations) {
                System.out.println("  - " + v);
            }
            System.exit(1);
        }
        System.out.println("SelfCheckV5Wp1 GREEN: 钉A requireLoaded 大声失败红绿双臂 / "
                + "钉B OTC_MOD_ID 单源=ordertocook / 钉C LOADED 门解析+ModList 判定行归属 resolveLoaded 体"
                + "+requireLoaded 链路把门行归属 open() 体+registerConfig 把门行与开闸行归属构造器体"
                + "+GLOBAL_CONFIG_FILE 值面+R19 注册序全序（registerConfig→五件→open）"
                + "+依赖前置块界化（ordertocook 节头归属/块内 mandatory+versionRange+forge [47.4.0,48)）"
                + "+声明面↔编译面配对（OTC 两坐标+forge 坐标整行等值）"
                + "+055 升版四臂（maid_restaurant 配对双坐标/[0.5.5,) 区间+节头/闸行键值/INFO 字面）"
                + " / 钉D main classes 基数>0+两必备件在位+全树森罗零类型引用（com/github/ysbbbbbb 零命中）");
    }

    /**
     * 整行等值断言（trim 后任一非注释行完全相等——防注释骗过 contains 口径；块注释状态机
     * =WP1 R1#3 补面：无星号整行落块注释内不参与等值，防「块注释禁用一行仍判绿」假绿）。
     */
    private static boolean hasExactLine(Path file, String expected) throws Exception {
        return exactLineIndex(file, expected) >= 0;
    }

    /**
     * 整行等值定位（trim 后首个非注释等值行的 0-based 行号，无=-1；块注释状态机同
     * hasExactLine——注释内行不参与等值，保证行号序对拍不被注释骗过）。
     */
    private static int exactLineIndex(Path file, String expected) throws Exception {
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
     * 方法体归属判定（R1-fix T2 新增——exactLineIndex 把源文件当扁平行表，行挪入未调用
     * 方法仍判「在位」假绿）：以签名行为界做花括号深度扫描，签名行 `{` 起深度 1，逐行
     * 累计至 expected 行，深度归零早于 expected 行=行在体外=false。
     * shortcut: 深度扫描不识别注释/字符串内的花括号——当前三个受检方法体（主类构造器/
     * resolveLoaded/open()）无含括号注释与串字面量；误判方向=误红（响，安全向），注释带
     * 括号时升级为注释感知。签名行/expected 行任一定位失败（idx&lt;0）=false（响向安全，
     * 缺失面由各缺失臂独立红）。
     */
    private static boolean lineInsideBody(Path file, String signature, String expected) throws Exception {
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

    /**
     * TOML 节头归属（R1-fix T3 块界化——hasLineWithinAfter 行数窗无节头/块界概念，块压缩
     * 与整块换节假绿）：锚行上扫最近 trim 后以 [[ 起头的行=归属节头文本（无=[[空串〕）。
     */
    private static String sectionHeaderAbove(Path file, String anchor) throws Exception {
        List<String> lines = Files.readAllLines(file);
        int anchorIdx = -1;
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).trim().equals(anchor)) {
                anchorIdx = i;
                break;
            }
        }
        if (anchorIdx < 0) {
            return "";
        }
        for (int i = anchorIdx - 1; i >= 0; i--) {
            String t = lines.get(i).trim();
            if (t.startsWith("[[")) {
                return t;
            }
        }
        return "";
    }

    /**
     * TOML 块界化包含断言（R1-fix T3——替代退役的 hasLineWithinAfter 行数窗）：
     * expected 必须落在锚行所在块内（锚行+1 至下一 [[ 行或 EOF 开区间），别块行不参与。
     */
    private static boolean blockContainsLine(Path file, String anchor, String expected) throws Exception {
        List<String> lines = Files.readAllLines(file);
        int anchorIdx = -1;
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).trim().equals(anchor)) {
                anchorIdx = i;
                break;
            }
        }
        if (anchorIdx < 0) {
            return false;
        }
        int end = lines.size();
        for (int i = anchorIdx + 1; i < lines.size(); i++) {
            if (lines.get(i).trim().startsWith("[[")) {
                end = i;
                break;
            }
        }
        for (int i = anchorIdx + 1; i < end; i++) {
            if (lines.get(i).trim().equals(expected)) {
                return true;
            }
        }
        return false;
    }
}
