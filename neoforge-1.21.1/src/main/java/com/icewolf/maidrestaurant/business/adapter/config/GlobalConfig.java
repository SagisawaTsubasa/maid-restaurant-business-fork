package com.icewolf.maidrestaurant.business.adapter.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * 全局配置面（V5.0 注入形态——直迁自 V4.1 {@code adapter/config/GlobalConfig}，键集按
 * V5 规格重裁）。
 *
 * <p>键裁定账（V4.1 13 键 → V5+WP10：现役 3 / 退役 10 / 挂账 1，10+3+1=14 自洽——R1[6]/
 * F-8195 两犯同源清偿，2026-11-28 R1-fix；回植键时据账核对键并同步本段）：</p>
 * <ul>
 * <li>现役 3：verboseLog（全链详细日志 verbose 档开关——WP10 日志清单 2026-12-02 用户裁，
 *     默认关；主链恒开 INFO 不依赖本开关）+deliveryFeeFactor（挑纸公式参数——定稿批 §二「deliveryFeeFactor 从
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
     * 全链详细日志 verbose 档开关（WP10 日志清单 2026-12-02 用户裁，默认关）：关=主链
     * 恒开 INFO 照常（配对/捕获/入队/拒绝臂/PACK/DELIVER/心跳动作+配对对话框通知）；
     * 开=verbose 档逐拍观测（轮槽探针/定位链逐级/池快照/处置三腿/mixin 注入首拍自证）。
     * 消费=GlobalConfig.verboseLog() 按次读禁缓存。
     */
    public static final ModConfigSpec.BooleanValue VERBOSE_LOG = BUILDER
            .comment(
                    "Verbose log switch (default off): on = per-tick verbose observations",
                    "(slot probes, resolve chains, pool snapshots, dispose legs, mixin first-shot).",
                    "Main-chain INFO lines are always on regardless of this switch.")
            .define("verboseLog", false);

    private static boolean verboseUnloadWarned = false;

    /**
     * verboseLog 按次读（配置未加载窗【headless 自检/极早 tick】=默认关+一次性 WARN——
     * 禁抛炸调用链；加载后正常读取。静态可变时间戳=lastRejectionWarnGameTime 同款豁免形
     * （R14：自限告警闩非状态缓存，陈旧无害）。
     */
    public static boolean verboseLog() {
        try {
            return VERBOSE_LOG.get();
        } catch (Throwable unloaded) {
            if (!verboseUnloadWarned) {
                verboseUnloadWarned = true;
                org.slf4j.LoggerFactory.getLogger("mrb/GlobalConfig")
                        .warn("[mrb] verboseLog 配置未加载（极早调用窗），本会话 verbose 档默认关", unloaded);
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
