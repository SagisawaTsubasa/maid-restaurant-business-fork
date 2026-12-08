package com.icewolf.maidrestaurant.business.adapter.compat.otc;

import net.minecraftforge.fml.ModList;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * OTC 总闸（V5 WP1 ★新写——wiki 0.5.2 树 compat.otc 条目「LOADED 门+故障隔离+大声失败，
 * 照前置 runCompat 模板；OTC mandatory 无『没装』分支」）。
 *
 * <p>模板实证：前置 0.5.2 runCompat=CommonRegistry.java:62-73（反编译副本
 * temp\v5-api-autopsy\src-maid_restaurant-0.5.2\）——ModList.isLoaded 门+try/catch 隔离
 * +三句式日志（Skipping/Enabled/Failed）。本类两处纪律性偏离（OTC mandatory 使然，
 * 非模板复刻）：①无「Skipping integration」静默分支——OTC 在 mods.toml 为 mandatory
 * （1.3.6-forge jar mods.toml 原文），缺席=半桥废态，requireLoaded 大声抛
 * IllegalStateException 拒绝构造期启动（错误必须响）；②隔离面随消费批（WP4 起各
 * register 方法自带 try/catch+Enabled/Failed 三句式日志，本 WP 无挂载动作不预置空壳）。
 * 包位置 compat.otc=0.5.1 定裁（R10 差异登记项：Neo 吸收态在 mastermarisa.compat.ordertocook）。</p>
 *
 * <p>OTC_MOD_ID 单源（F-9046 同族教训：判据串复制=漂移面）——compat.otc 各件与
 * SelfCheckV5Wp1 钉自此取，禁另写字面量。</p>
 *
 * <p>LOADED 初始化防御（SelfCheckV5Wp1 红拍前置修）：裸 JVM（判别钉 JavaExec）无 FML，
 * ModList.get() 返 null——resolveLoaded 记 WARN 落 LOADED=false（可见状态），false 链路
 * 终态=open()→requireLoaded 大声抛（响链路，非静默降级）；生产 FML 下恒走 isLoaded 真值。</p>
 */
public final class OtcCompat {

    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/OtcCompat");

    /** OTC modId 单源。 */
    public static final String OTC_MOD_ID = "ordertocook";

    /** LOADED 门（类加载期定值）：普通代码面判据；OTC mandatory 下生产恒 true。 */
    public static final boolean LOADED = resolveLoaded();

    private OtcCompat() {
    }

    /** LOADED 解析：ModList 缺席/初始化异常（非 FML 上下文）=false+WARN（响链路见类注）。 */
    private static boolean resolveLoaded() {
        try {
            ModList modList = ModList.get();
            if (modList == null) {
                // 非 FML 上下文（裸 JVM/判别钉 JavaExec）——WARN 落可见状态（WP1 R1#1：
                // null 臂静默=三处宣称 WARN 未落地；get() javap=裸字段读返 INSTANCE，null
                // 走返回不抛，catch 永不进入——两臂各自响）
                LOGGER.warn("ModList unavailable (non-FML context, e.g. selfCheck JavaExec)"
                        + " —— LOADED=false; open() will fail loudly via requireLoaded");
                return false;
            }
            return modList.isLoaded(OTC_MOD_ID);
        } catch (Throwable t) {
            LOGGER.warn("ModList unavailable (non-FML context, e.g. selfCheck JavaExec) —— LOADED=false;"
                    + " open() will fail loudly via requireLoaded", t);
            return false;
        }
    }

    /** 大声失败校验（纯函数=R21 可钉面）：loaded=false 即抛（拒绝半桥静默启动）。 */
    static void requireLoaded(boolean loaded) {
        if (!loaded) {
            throw new IllegalStateException("OTC '" + OTC_MOD_ID
                    + "' is mandatory (mods.toml mandatory=true) but not loaded —— 拒绝半桥启动（大声失败纪律，禁静默降级）");
        }
    }

    /** 开总闸（组合根构造期调用——wiki 0.5.2 组合根序「注册五件→开 OTC 总闸」）。 */
    public static void open() {
        requireLoaded(LOADED);
        LOGGER.info("Enabled integration with '{}' (bridge master gate open)", OTC_MOD_ID);
    }
}
