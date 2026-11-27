package com.icewolf.maidrestaurant.business.adapter.registry;

import com.icewolf.maidrestaurant.business.MaidRestaurantBusiness;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.CreativeModeTab;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 创造模式页签注册（V5.0 注入形态——组合根装配面之一）。
 *
 * <p>V5 页签随首个自有获取物进入（WP7 速递站/排班表/挂单夹；配对纸 ForkOrderPaper
 * 不入玩家手=不进页签）。WP1 空管=零条目=游戏内不出现空页签（刻意形态，非缺漏）。</p>
 */
public final class ModCreativeTabs {

    private ModCreativeTabs() {
    }

    public static final DeferredRegister<CreativeModeTab> CREATIVE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MaidRestaurantBusiness.MOD_ID);
}
