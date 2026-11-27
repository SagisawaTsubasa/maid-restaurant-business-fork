package com.icewolf.maidrestaurant.business.adapter.compat.otc;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * V5 WP1 判别钉自检（src/test 镜像包——package-private requireLoaded 可直调；plain main
 * 零测试框架依赖，gradle selfCheckV5Wp1 任务跑〔build.gradle 已挂 check.dependsOn〕）。
 * 形态=forge 线 WP1（f463a31）三钉对拍移植（loader 形态差异豁免）+R19 注册面对拍钉扩展。
 * 防护面如实声明（R21，逐钉=）：
 * <ul>
 * <li>钉A 大声失败纯函数：requireLoaded(false) 必抛 IllegalStateException 且消息含
 *     OTC_MOD_ID（吞抛/换类型/丢 modId 必红）；requireLoaded(true) 正常返回（误抛必红）。</li>
 * <li>钉B OTC_MOD_ID 单源值：反射读字段防常量折叠假绿（值互换必红）。</li>
 * <li>钉C 接线面行级整行断言+R19 注册面对拍（F-9048 教训——contains 口径可被注释骗过，
 *     改整行等值）：①OtcCompat.java 含 LOADED 门解析整行+ModList 真值判定整行（门形态
 *     漂移必红）；②MaidRestaurantBusiness.java 含 OtcCompat.open() 接线整行（组合根摘除
 *     开闸接线必红）；③注册序对拍（R19：组合根序=注册五件→开总闸，wiki 0.5.2）——五件
 *     register 行各存在且行号均早于 open() 行（摘任一 register/乱序必红）；④依赖前置
 *     存在性对拍（R19）：neoforge.mods.toml ordertocook 块含 type="required"+
 *     versionRange="[1.3.6,)"（LOADED 门契约面翻面/降版必红——WP0 注册面双证的 WP1 回归钉）。</li>
 * </ul>
 * 红拍纪律（R23 修订版副本制，2026-11-27 用户裁）：被检文件复制临时副本，钉读副本、
 * 变异改副本，源文件与构建产物零接触（禁改源码再 restore）；红拍证据落 gates 日志。
 * 不在本钉覆盖（防线如实声明）：LOADED 字段 FML 运行时真实值（裸 JVM 判别钉下恒 false
 * ——clinit 防御设计见 OtcCompat 类注；防线=dev 集成/真机日志「Enabled integration」行，
 * runServer 集成门随 WP2+ 消费批与真机清单承担）；WP4 起各 register 方法隔离面（随批加钉）。
 *
 * <p>用法：gradlew selfCheckV5Wp1；或 java -cp &lt;classes&gt; \
 *     com.icewolf.maidrestaurant.business.adapter.compat.otc.SelfCheckV5Wp1 \
 *     &lt;OtcCompat.java 源路径&gt; &lt;MaidRestaurantBusiness.java 源路径&gt; &lt;neoforge.mods.toml 路径&gt;</p>
 */
public final class SelfCheckV5Wp1 {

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

        // 钉C：接线面整行断言+R19 注册面对拍
        //（args[0]=OtcCompat.java args[1]=MaidRestaurantBusiness.java args[2]=neoforge.mods.toml）
        if (args.length < 3) {
            violations.add("钉C 用法: 缺参数（args[0]=OtcCompat.java args[1]=MaidRestaurantBusiness.java"
                    + " args[2]=neoforge.mods.toml）");
        } else {
            Path otcCompatSrc = Path.of(args[0]);
            Path mainSrc = Path.of(args[1]);
            Path modsToml = Path.of(args[2]);

            if (!hasExactLine(otcCompatSrc,
                    "public static final boolean LOADED = resolveLoaded();")) {
                violations.add("钉C OtcCompat LOADED 门解析整行漂移");
            }
            if (!hasExactLine(otcCompatSrc,
                    "return modList != null && modList.isLoaded(OTC_MOD_ID);")) {
                violations.add("钉C ModList 真值判定整行漂移（LOADED 门形态失守）");
            }
            int openLine = exactLineIndex(mainSrc, "OtcCompat.open();");
            if (openLine < 0) {
                violations.add("钉C 组合根 OtcCompat.open() 接线整行缺失（开闸接线被摘除）");
            }
            // R19 注册序对拍：注册五件→开总闸（wiki 0.5.2 组合根序）——五 register 行各存在且早于 open() 行
            String[] registerLines = {
                    "ModBlocks.BLOCKS.register(modEventBus);",
                    "ModItems.ITEMS.register(modEventBus);",
                    "ModBlockEntities.BLOCK_ENTITIES.register(modEventBus);",
                    "ModCreativeTabs.CREATIVE_TABS.register(modEventBus);",
                    "ModAttachments.ATTACHMENT_TYPES.register(modEventBus);",
            };
            for (String rl : registerLines) {
                int idx = exactLineIndex(mainSrc, rl);
                if (idx < 0) {
                    violations.add("钉C(R19 注册序) 组合根 register 整行缺失: " + rl);
                } else if (openLine >= 0 && idx > openLine) {
                    violations.add("钉C(R19 注册序) register 行晚于 OtcCompat.open()（组合根序失守）: " + rl);
                }
            }
            // R19 依赖前置存在性对拍：ordertocook 块 type=required + versionRange=[1.3.6,)
            //（块作用域断言：锚行后 6 行窗内——防「别块 required」假绿）
            if (exactLineIndex(modsToml, "modId = \"ordertocook\"") < 0) {
                violations.add("钉C(R19 依赖前置) neoforge.mods.toml 缺 ordertocook 依赖块锚行");
            } else {
                if (!hasLineWithinAfter(modsToml, "modId = \"ordertocook\"", "type = \"required\"")) {
                    violations.add("钉C(R19 依赖前置) ordertocook 块 type=required 漂移（LOADED 门契约面失守）");
                }
                if (!hasLineWithinAfter(modsToml, "modId = \"ordertocook\"", "versionRange = \"[1.3.6,)\"")) {
                    violations.add("钉C(R19 依赖前置) ordertocook versionRange 漂移（期望 [1.3.6,)）");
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
                + "钉B OTC_MOD_ID 单源=ordertocook / 钉C LOADED 门解析+ModList 判定+组合根开闸接线"
                + "+R19 注册序（五件先于开闸）+依赖前置存在性（ordertocook required [1.3.6,)）整行在位");
    }

    /** 整行等值断言（trim 后任一行完全相等——防注释骗过 contains 口径）。 */
    private static boolean hasExactLine(Path file, String expected) throws Exception {
        return exactLineIndex(file, expected) >= 0;
    }

    /** 整行等值定位（trim 后完全相等的行号，0-based；无=-1）。 */
    private static int exactLineIndex(Path file, String expected) throws Exception {
        List<String> lines = Files.readAllLines(file);
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).trim().equals(expected)) {
                return i;
            }
        }
        return -1;
    }

    /** 锚行（首个 trim 等值处）之后 6 行窗内是否存在 expected 整行——依赖块作用域断言。 */
    private static boolean hasLineWithinAfter(Path file, String anchor, String expected) throws Exception {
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
        for (int i = anchorIdx + 1; i < Math.min(lines.size(), anchorIdx + 6); i++) {
            if (lines.get(i).trim().equals(expected)) {
                return true;
            }
        }
        return false;
    }
}
