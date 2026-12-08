package com.icewolf.maidrestaurant.business.adapter.config;

import java.util.List;
import net.minecraftforge.common.ForgeConfigSpec;

/**
 * 0.4 全局配置面（配置分级面的全局层；姊妹篇 C 段「配置分级」——forge 线 WP0f）。
 *
 * <p>载体：config/maid_restaurant_business/global.toml（类型 COMMON；FML 文件监听热重载）。
 * 分级面：全局层=取料黑名单/等级开关/收益流水粒度三键（店界半径键退役已删——R2-fixb
 * 主题七，台账 WP1 记事「退役归 WP3/WP6 域批」裁定的 WP3 清偿点，零代码消费面；用户
 * toml 残留死行由 FML 忽略无害）+takeout 节八键（WP7 速递站配送参数——V4.1 TakeoutConfig
 * 独立 toml 键面同值/同范围直迁）；店级层=每菜保库存 N 与洗碗下限
 * 两阈值，载体=打单机 BE capability（非 toml——排班表 GUI 仅编辑视图），WP1f/WP6f 接入。</p>
 *
 * <p>define 层单源纪律：每个键只在下方 define 层定义一次（键名/默认值/范围/校验单点出现），
 * 消费方一律经 ConfigValue 读取，禁在别处复制默认值常量旁路。</p>
 *
 * <p>热重载语义（F-7757/7758 教训——本注释写实际语义，define 层权威）：COMMON 配置文件
 * 变更触发 ModConfigEvent.Reloading；ConfigValue.get() 每次读当前值，消费方按次读、
 * 禁启动时缓存默认值；越界/错型值由 FML 校正回 define 默认并打 correction 记录。</p>
 *
 * <p>黑名单条目校正语义（forge 47.2.0 ForgeConfigSpec#defineListAllowEmpty correct
 * 实证，源 jar :379-409）：非空表混入非法条目→逐条剔除（correction 记录）+合法条目保留；
 * 剔除后为空→整表回落默认表；用户显式清空（空表且无非法条目）=合法保留，不排除任何容器。</p>
 *
 * <p>[现役键并存迁移说明]（WP0f 判据项）：0.3 配置族（config/maid_restaurant_business/ 下
 * automation/batch_cooking/gameplay/otc_extras/performance/safety/takeout.toml）随 0.4 全量
 * 重做退役：0.4 不再注册这些 spec，文件留存为死文件——不读取、不删改，可手工清理。
 * gameplay.toml:levelBasedProgression 由本类同名键接续（同语义）；0.3 其余键的 0.4 对应面
 * 随消费批并入本文件（店界半径/出池闸=WP1f/WP2f）。本文件若残留旧开发线键，加载时由 FML
 * 校正逐条剔除并打 correction 记录。</p>
 */
public final class GlobalConfig {

    private GlobalConfig() {
    }

    private static final ForgeConfigSpec.Builder BUILDER = new ForgeConfigSpec.Builder();

    /** 取料点黑名单（接缝 2 准入排除表）：店界内暴露容器能力的存储方块默认可取料，命中即排除。 */
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> STORAGE_BLACKLIST = BUILDER
            .comment(
                    "取料点黑名单：店界内一切暴露容器能力的存储方块默认可取料，",
                    "命中本表的方块 ID 或 #标签（双兼容）不作为取料点；不为模组逐个预适配，玩家可扩展。",
                    "默认=熔炉/高炉/烟熏炉/发射器/漏斗/酿造台（姊妹篇拍板⑧默认表）。",
                    "条目语法：ns:path 方块 ID 或 #ns:tag 标签——命名空间限 [a-z0-9_.-]、路径/标签限 [a-z0-9_./-]；",
                    "禁裸路径（缺命名空间）、禁多冒号、禁任何空白（含首尾空格）。",
                    "非法条目处理：define 层 validator 拒绝→FML 加载校正逐条剔除并打 correction 记录",
                    "（合法条目保留；剔除后为空→整表回落默认表；显式空表=合法保留）。",
                    "[迁移期] 本键为 0.4 新面，消费点=WP1f 物品账（通用容器准入排除）+WP3f 接缝 2 取料；",
                    "0.3 取料扩展面随配置族退役。")
            .defineListAllowEmpty("storageBlacklist",
                    List.of("minecraft:furnace", "minecraft:blast_furnace", "minecraft:smoker",
                            "minecraft:dispenser", "minecraft:hopper", "minecraft:brewing_stand"),
                    GlobalConfig::isBlacklistEntry);

    /** 等级解锁开关：开=按 OTC 打单机等级×线阈值闸；关=全部线直接解锁。 */
    public static final ForgeConfigSpec.BooleanValue LEVEL_BASED_PROGRESSION = BUILDER
            .comment(
                    "等级解锁开关（默认开）：开=按打单机等级×线阈值闸（isUnlocked）；关=全部线直接解锁。",
                    "等级数据源=OTC 打单机等级（非女仆等级）；五阈值表随 WP2f/WP3f 消费批并入本文件。",
                    "[迁移期] 0.3 现役键 gameplay.toml:levelBasedProgression 同名同语义，由本键接续；",
                    "gameplay.toml 整族随 0.4 全量重做退役（不再读取，文件留存可手删）。")
            .define("levelBasedProgression", true);

    /**
     * 收益流水粒度开关（V4.1 同名键直迁，V5 WP3 回植，默认关）：关=收益账只记累计与领取
     * （最小集）；开=直记/结算/退款/收款四写面记单笔流水（金额+来源标签，上限 1024 有界
     * 丢最老）。挂账分录恒存不受本开关影响（R3#16）；消费=ShopLedger.installFlowDetail
     * 供给器注入（组合根构造期，domain 禁依赖 adapter）。
     */
    public static final ForgeConfigSpec.BooleanValue EARNINGS_FLOW_DETAIL = BUILDER
            .comment(
                    "Earning flow detail switch (default off): off = totals and collection only;",
                    "on = per-transaction flows (amount + source label, ring buffer, oldest dropped).",
                    "Escrow entries are always kept regardless of this switch.")
            .define("earningsFlowDetail", false);

    // ==== takeout 面（V5-WP7：V4.1 TakeoutConfig 独立 toml 8 键直迁——默认值/范围同源，
    // ConfigValue 按次读禁缓存；消费=JiuhuStationBlockEntity initDelivery/tryUpgrade。
    // 顶层裸键与现三键同构，toml 注释行标 takeout 归属）====
    public static final ForgeConfigSpec.IntValue TAKEOUT_BASE_DELIVERY_SPEED = BUILDER
            .comment("[takeout] 基础配送速度（格/秒，默认2）")
            .defineInRange("baseDeliverySpeed", 2, 1, 20);
    public static final ForgeConfigSpec.IntValue TAKEOUT_SPEED_PER_LEVEL = BUILDER
            .comment("[takeout] 速递站每升一级增加的配送速度（默认2）")
            .defineInRange("speedPerLevel", 2, 0, 10);
    public static final ForgeConfigSpec.IntValue TAKEOUT_MIN_DELIVERY_SECONDS = BUILDER
            .comment("[takeout] 最短配送时长（秒，默认10）")
            .defineInRange("minDeliverySeconds", 10, 1, 600);
    public static final ForgeConfigSpec.IntValue TAKEOUT_MAX_DELIVERY_SECONDS = BUILDER
            .comment("[takeout] 最长配送时长（秒，默认900）")
            .defineInRange("maxDeliverySeconds", 900, 10, 3600);
    public static final ForgeConfigSpec.DoubleValue TAKEOUT_BASE_FEE = BUILDER
            .comment("[takeout] 基础手续费比例（0-1.0，默认0.4=40%）")
            .defineInRange("baseFee", 0.4, 0.0, 1.0);
    public static final ForgeConfigSpec.DoubleValue TAKEOUT_FEE_PER_LEVEL = BUILDER
            .comment("[takeout] 速递站每升一级减免的手续费比例（0-1.0，默认0.05=5%）")
            .defineInRange("feePerLevel", 0.05, 0.0, 0.5);
    public static final ForgeConfigSpec.DoubleValue TAKEOUT_MIN_FEE = BUILDER
            .comment("[takeout] 手续费下限比例（0-1.0，默认0.2=20%）")
            .defineInRange("minFee", 0.2, 0.0, 1.0);
    public static final ForgeConfigSpec.IntValue TAKEOUT_MAX_UPGRADE_LEVEL = BUILDER
            .comment("[takeout] 速递站可升到的最高等级（手持 OTC 升级装置右键速递站升一级，默认5）")
            .defineInRange("maxUpgradeLevel", 5, 0, 20);

    /**
     * 日志档位（0.5.5-W2 正式版批——原 verboseLog 布尔键收编换形，用户裁 2026-12-05
     * 「日志等级配置文件可配置性：正式版默认安静，开发时可开 verbose」；对齐 Neo
     * 同面直迁形态）：quiet=正式版默认（主链恒开 INFO 照常+观测臂 WARN 保留〔无区不干活/
     * 接单暂缓/纸槽/复合卡处置族〕，verbose 档逐拍观测全静）；verbose=开发全开（WP10
     * verbose 档逐拍观测照旧）。ConfigValue 按次读禁缓存（热重载语义 F-7757）。
     *
     * <p>键迁移注：toml 键 verboseLog→logLevel（旧 toml 残留 verboseLog 死行由 FML
     * 忽略无害——迁移说明同类注既有口径）。枚举常量小写=配置值字面 quiet/verbose，
     * NAME_IGNORECASE 容错大小写（forge 47.4.10 ForgeConfigSpec defineEnum 默认转换器
     * :409→:415→:443 实证）。消费面单源={@link #verboseLog()}（六文件调用点经本口，
     * 禁直读 EnumValue——R18 键面单源）。</p>
     */
    public static final ForgeConfigSpec.EnumValue<LogLevel> LOG_LEVEL = BUILDER
            .comment("[log] 日志档位（默认 quiet）：quiet=正式版默认（仅主链 INFO+观测臂 WARN，verbose 逐拍观测全静）；",
                    "verbose=开发全开（捕获各臂/定位链/池快照等 verbose 面输出）。真机排障时临时开启。")
            .defineEnum("logLevel", LogLevel.quiet);

    /** 日志档位枚举（键面单源=本类 R18；小写常量=配置值字面）。 */
    public enum LogLevel {
        quiet, verbose
    }

    private static boolean verboseUnloadWarned = false;

    /**
     * verbose 档按次读单源（logLevel==verbose 判据——配置未加载窗【headless 自检/极早
     * tick】=按 quiet 档+一次性 WARN，禁抛炸调用链；加载后正常读取。静态可变闩=自限
     * 告警豁免形（R14：陈旧无害，非状态缓存）。
     */
    public static boolean verboseLog() {
        try {
            return LOG_LEVEL.get() == LogLevel.verbose;
        } catch (Throwable unloaded) {
            if (!verboseUnloadWarned) {
                verboseUnloadWarned = true;
                org.slf4j.LoggerFactory.getLogger("mrb/GlobalConfig")
                        .warn("[mrb] logLevel 配置未加载（极早调用窗），本会话按 quiet 档（verbose 观测全静）", unloaded);
            }
            return false;
        }
    }

    public static final ForgeConfigSpec SPEC = BUILDER.build();

    /**
     * 黑名单条目语法校验（define 层单源）：ns:path 方块 ID 或 #ns:tag 标签。
     * 行为与 toml comment 一一对应——非法即 false，由 FML 加载校正逐条剔除。
     */
    static boolean isBlacklistEntry(Object entry) {
        if (!(entry instanceof String raw)) {
            return false;
        }
        boolean tag = raw.startsWith("#");
        String id = tag ? raw.substring(1) : raw;
        int separator = id.indexOf(':');
        return separator > 0 && id.indexOf(':', separator + 1) < 0
                && isNamespaceSegment(id.substring(0, separator))
                && isPathSegment(id.substring(separator + 1));
    }

    private static boolean isNamespaceSegment(String segment) {
        return !segment.isEmpty() && segment.chars().allMatch(
                c -> (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_' || c == '-' || c == '.');
    }

    private static boolean isPathSegment(String segment) {
        return !segment.isEmpty() && segment.chars().allMatch(
                c -> (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_' || c == '-' || c == '.' || c == '/');
    }
}
