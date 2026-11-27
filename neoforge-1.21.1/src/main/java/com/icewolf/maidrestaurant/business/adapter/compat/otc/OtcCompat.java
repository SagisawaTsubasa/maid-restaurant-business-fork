package com.icewolf.maidrestaurant.business.adapter.compat.otc;

import net.neoforged.fml.ModList;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * OTC 总闸（V5 WP1 ★新写——wiki 0.5.2 树 compat.otc 条目「LOADED 门+故障隔离+大声失败，
 * 照前置 runCompat 模板；OTC mandatory 无『没装』分支」）。
 *
 * <p>模板实证：前置 0.5.2 runCompat=CommonRegistry.java:62-73（反编译副本
 * temp/v5-api-autopsy/src-maid_restaurant-0.5.2/，ModList.get().isLoaded 门+try/catch 隔离
 * +三句式日志 Skipping/Enabled/Failed）。本类两处纪律性偏离（OTC mandatory 使然，
 * 非模板复刻）：①无「Skipping integration」静默分支——OTC 在 neoforge.mods.toml 为
 * type=required（WP0 契约，SelfCheckV5Wp1 钉C 依赖前置存在性锚定），缺席=半桥废态，
 * requireLoaded 大声抛 IllegalStateException 拒绝构造期启动（错误必须响）；②隔离面随
 * 消费批（WP4 起各 register 方法自带 try/catch+Enabled/Failed 三句式日志，本 WP 无挂载
 * 动作不预置空壳）。包位置 compat.otc=0.5.1 定裁。</p>
 *
 * <p>形态源流（对拍登记）：本形态=forge 线 WP1（f463a31）复审后形态移植（NeoForge
 * official 映射直连，loader 形态差异豁免）；α 蓝本（backup/v5-beta-wip-20261127@0880eb9）
 * 曾用调用时求值 isLoaded() 方法形态规避 clinit NPE，本形态以 resolveLoaded try/catch
 * 裸 JVM 防御达到同一目标且多出可钉纯函数 requireLoaded（R21 钉面）——语义等价升级。</p>
 *
 * <p>OTC_MOD_ID 单源（F-9046 同族教训：判据串复制=漂移面）——compat.otc 各件与
 * SelfCheckV5Wp1 钉自此取，禁另写字面量。</p>
 *
 * <p>LOADED 初始化防御：裸 JVM（判别钉 JavaExec）无 FML 运行时，ModList.get() 返 null
 * 或初始化异常（α 线 WP2 门实证 NPE 同源）——resolveLoaded 记 WARN 落 LOADED=false
 * （可见状态），false 链路终态=open()→requireLoaded 大声抛（响链路，非静默降级）；
 * 生产 FML 下恒走 isLoaded 真值。</p>
 */
public final class OtcCompat {

    private static final Logger LOGGER = LoggerFactory.getLogger("MaidRestaurantBusiness/OtcCompat");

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
            return modList != null && modList.isLoaded(OTC_MOD_ID);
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
                    + "' is mandatory (neoforge.mods.toml type=required) but not loaded"
                    + " —— 拒绝半桥启动（大声失败纪律，禁静默降级）");
        }
    }

    /** 开总闸（组合根构造期调用——wiki 0.5.2 组合根序「注册五件→开 OTC 总闸」）。 */
    public static void open() {
        requireLoaded(LOADED);
        LOGGER.info("Enabled integration with '{}' (bridge master gate open)", OTC_MOD_ID);
    }
}
