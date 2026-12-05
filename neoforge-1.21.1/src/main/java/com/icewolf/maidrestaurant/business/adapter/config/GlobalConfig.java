package com.icewolf.maidrestaurant.business.adapter.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * 全局配置面（V5.0 注入形态——直迁自 V4.1 {@code adapter/config/GlobalConfig}，键集按
 * V5 规格重裁）。
 *
 * <p>键裁定账（V4.1 13 键 → V5+WP10+0.5.5-W2：现役 3 / 退役 10+1 / 挂账 1，11+3+1=15
 * 自洽——R1[6]/F-8195 两犯同源清偿，2026-11-28 R1-fix；回植键时据账核对键并同步本段）：</p>
 * <ul>
 * <li>现役 3：logLevel（日志档位枚举 quiet/verbose——0.5.5-W2 正式版批收编原 verboseLog
 *     布尔键，用户裁「日志等级配置文件可配置：正式版默认安静，开发时可开 verbose」；
 *     消费面 {@link #verboseLog()} 读形不变=15 调用点零动）+deliveryFeeFactor（挑纸公式参数——定稿批 §二「deliveryFeeFactor 从
 *     GlobalConfig 按次读入传入（禁缓存）」；唯一使用点=OrderScore 配送加权，消费批
 *     WP11〔R1-fix T3/F-9223 接线——ChefTakeOrderTask.scorePaper 按次读〕）+ earningsFlowDetail（收益流水粒度开关——WP3 已回植，见
 *     {@link #EARNINGS_FLOW_DETAIL}，主类 installFlowDetail 接线）。</li>
 * <li>退役 10（实列）：shopRadius（⑧店界=配对模式遵循 OTC zone，ShopBounds 一同退役
 *     候选）/ storageBlacklist（判定面收进 OtcStorage.isValid，WP4）/ levelBasedProgression
 *     与 unlockAuto/Cook/Delivery/Dishwash/Precook 五键（⑩等级闸砍除）/ maxConcurrentOrders
 *     （⑦并发上限闸=不设，池拉模式天然上限）/ taskQueueCapacity（编排五件退役）。</li>
 * <li>takeout 8（WP7 2026-11-30 回植）：baseDeliverySpeed/speedPerLevel/minDeliverySeconds/
 *     maxDeliverySeconds/baseFee/feePerLevel/minFee/maxUpgradeLevel（V4.1 TakeoutConfig
 *     独立 toml 键面同值/同范围直迁；消费=JiuhuStationBlockEntity initDelivery/tryUpgrade）。</li>
 * <li>挂账 1（随消费批回植）：temporaryFailureCooldown（⑭失败模型三分类迁移=施工定；
 *     V4.1 值 13200t 在案，消费者 WP6 行为面——WP6 回植时据账核对并更新本段）。</li>
 * </ul>
 *
 * <p>define 层单源纪律（V4.1 直迁）：每个键只在 define 层定义一次（键名/默认值/范围单点），
 * 消费方一律经 ConfigValue 按次读取，禁复制默认值常量旁路。</p>
 */
public final class GlobalConfig {

    private GlobalConfig() {
    }

    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    /** 配送加权因子：配送单 prestige 乘数（V4.1 同名键直迁；默认 1=无偏好；消费批 WP11——ChefTakeOrderTask.scorePaper 按次读入传入）。 */
    public static final ModConfigSpec.DoubleValue DELIVERY_FEE_FACTOR = BUILDER
            .comment(
                    "Delivery fee factor: delivery orders multiply their prestige by this value",
                    "when the chef order-picking task scores papers (V5 OrderScore, ported from V4.1).",
                    "Default 1.0 = no delivery preference. Read per-use, never cached.")
            .defineInRange("deliveryFeeFactor", 1.0, 0.1, 10.0);

    /**
     * 收益流水粒度开关（V4.1 同名键直迁，默认关）：关=收益账只记累计与领取（最小集）；
     * 开=直记/结算/退款/收款四写面记单笔流水（金额+来源标签，上限 1024 有界丢最老）。
     * 挂账分录恒存不受本开关影响（R3#16）；消费=ShopLedger.installFlowDetail 供给器
     * 注入（组合根构造期，domain 禁依赖 adapter）。
     */
    public static final ModConfigSpec.BooleanValue EARNINGS_FLOW_DETAIL = BUILDER
            .comment(
                    "Earning flow detail switch (default off): off = totals and collection only;",
                    "on = per-transaction flows (amount + source label, ring buffer, oldest dropped).",
                    "Escrow entries are always kept regardless of this switch.")
            .define("earningsFlowDetail", false);

    /**
     * 日志档位（0.5.5-W2 正式版批——原 verboseLog 布尔键收编换形，用户裁 2026-12-05
     * 「日志等级配置文件可配置性：正式版默认安静，开发时可开 verbose」）：
     * quiet=正式版默认（主链恒开 INFO 照常+观测臂 WARN 保留〔无区不干活/接单暂缓/纸槽/
     * 复合卡处置族〕，verbose 档逐拍观测全静）；verbose=开发全开（WP10 verbose 档逐拍
     * 观测照旧；VERBOSE 捕获循环〔捕获入口+同执行位同子〕移 DEBUG 级落 debug.log，
     * latest.log 不含）。消费=GlobalConfig.verboseLog() 按次读禁缓存。
     * 枚举常量小写=配置值字面「quiet」/「verbose」（NAME_IGNORECASE 容错大小写——
     * NeoForge 21.1.251 ModConfigSpec.java:678 默认转换器实证）。
     */
    public static final ModConfigSpec.EnumValue<LogLevel> LOG_LEVEL = BUILDER
            .comment(
                    "Log level (default quiet): quiet = release default, observation WARN arms stay,",
                    "verbose observations silent. verbose = development, all verbose observations on",
                    "(VERBOSE capture-cycle lines land in debug.log at DEBUG level).",
                    "Main-chain INFO lines and observation WARN arms are always on regardless.")
            .defineEnum("logLevel", LogLevel.quiet);

    /** 日志档位枚举（键面单源=本类 R18；小写常量=配置值字面）。 */
    public enum LogLevel {
        quiet, verbose
    }

    private static boolean verboseUnloadWarned = false;

    /**
     * verbose 档按次读（logLevel==verbose 判据；配置未加载窗【headless 自检/极早 tick】
     * =默认 quiet 档+一次性 WARN——禁抛炸调用链；加载后正常读取。静态可变时间戳
     * =lastRejectionWarnGameTime 同款豁免形（R14：自限告警闩非状态缓存，陈旧无害）。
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

    // ==== takeout 面（V5-WP7：V4.1 TakeoutConfig 独立 toml 8 键直迁——默认值/范围同源，
    // ConfigValue 按次读禁缓存；消费=JiuhuStationBlockEntity initDelivery/tryUpgrade。
    // 顶层裸键与现三键同构，toml 注释行标 takeout 归属）====
    public static final ModConfigSpec.IntValue TAKEOUT_BASE_DELIVERY_SPEED = BUILDER
            .comment("[takeout] 基础配送速度（格/秒，默认2）")
            .defineInRange("baseDeliverySpeed", 2, 1, 20);
    public static final ModConfigSpec.IntValue TAKEOUT_SPEED_PER_LEVEL = BUILDER
            .comment("[takeout] 速递站每升一级增加的配送速度（默认2）")
            .defineInRange("speedPerLevel", 2, 0, 10);
    public static final ModConfigSpec.IntValue TAKEOUT_MIN_DELIVERY_SECONDS = BUILDER
            .comment("[takeout] 最短配送时长（秒，默认10）")
            .defineInRange("minDeliverySeconds", 10, 1, 600);
    public static final ModConfigSpec.IntValue TAKEOUT_MAX_DELIVERY_SECONDS = BUILDER
            .comment("[takeout] 最长配送时长（秒，默认900）")
            .defineInRange("maxDeliverySeconds", 900, 10, 3600);
    public static final ModConfigSpec.DoubleValue TAKEOUT_BASE_FEE = BUILDER
            .comment("[takeout] 基础手续费比例（0-1.0，默认0.4=40%）")
            .defineInRange("baseFee", 0.4, 0.0, 1.0);
    public static final ModConfigSpec.DoubleValue TAKEOUT_FEE_PER_LEVEL = BUILDER
            .comment("[takeout] 速递站每升一级减免的手续费比例（0-1.0，默认0.05=5%）")
            .defineInRange("feePerLevel", 0.05, 0.0, 0.5);
    public static final ModConfigSpec.DoubleValue TAKEOUT_MIN_FEE = BUILDER
            .comment("[takeout] 手续费下限比例（0-1.0，默认0.2=20%）")
            .defineInRange("minFee", 0.2, 0.0, 1.0);
    public static final ModConfigSpec.IntValue TAKEOUT_MAX_UPGRADE_LEVEL = BUILDER
            .comment("[takeout] 速递站可升到的最高等级（手持 OTC 升级装置右键速递站升一级，默认5）")
            .defineInRange("maxUpgradeLevel", 5, 0, 20);

    public static final ModConfigSpec SPEC = BUILDER.build();
}
