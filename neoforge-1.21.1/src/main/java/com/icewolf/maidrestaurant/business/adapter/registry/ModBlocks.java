package com.icewolf.maidrestaurant.business.adapter.registry;

import com.icewolf.maidrestaurant.business.MaidRestaurantBusiness;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 方块注册（V5.0 注入形态——组合根装配面之一；主类构造器统一 {@code register(modEventBus)}）。
 *
 * <p>V5 方块面按 WP 批次进入：速递站+BE、排班表、挂单夹（WP7 block 面）；公示栏缓建
 * 先不做（⑯定案 2026-11-26，仅展示功能整体缓建）。WP1 只建注册管：条目随归属 WP 落。</p>
 */
public final class ModBlocks {

    private ModBlocks() {
    }

    public static final DeferredRegister.Blocks BLOCKS =
            DeferredRegister.createBlocks(MaidRestaurantBusiness.MOD_ID);
}
