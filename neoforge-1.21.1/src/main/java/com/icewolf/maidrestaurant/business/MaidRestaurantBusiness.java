package com.icewolf.maidrestaurant.business;

import com.mojang.logging.LogUtils;
import net.neoforged.fml.common.Mod;
import org.slf4j.Logger;

/**
 * 女仆餐厅：营业中——V5.0 桥梁（注入形态）入口（组合根）。
 *
 * <p>V5.0 定位=OTC 餐厅 × 女仆餐厅的桥梁：让女仆经营带 OTC 设备的餐厅。
 * 形态=注入（2026-11-26 终裁）：前置 maid_restaurant 0.5.2 / OTC 1.3.6 / TLM 均为
 * 运行时依赖（独立 jar，不在本 jar），本模组=独立模组，通过前置公开 API + mixin
 * 注入扩展前置能力（分层=结构树 v3：门面 presentation / 跑腿 adapter / 账房 domain）。
 * WP0 仅为装配点占位：只声明 mod id 与加载日志（无头冒烟证据点），不注册任何内容；
 * 组合根总装（注册五件→开 OTC 总闸→挂账本入口）随 WP1+ 逐批接入。</p>
 *
 * <p>V4.1 树与旧 V5 尝试全史不在本分支（R24 版本代际分离，2026-11-27 用户裁）：恢复/参照路径=v5-bridge-neo 分支（6ce0563=V4.1 冻结 revert 点）与 backup/v5-beta-wip-20261127（前次 WP0+α 施工全史=参照蓝本）。</p>
 */
@Mod(MaidRestaurantBusiness.MOD_ID)
public final class MaidRestaurantBusiness {

    public static final String MOD_ID = "maid_restaurant_business";

    private static final Logger LOGGER = LogUtils.getLogger();

    public MaidRestaurantBusiness() {
        LOGGER.info("[mrb] V5 bridge entry loaded (injection form: maid_restaurant 0.5.2 / OTC 1.3.6 / TLM as runtime deps)");
    }
}
