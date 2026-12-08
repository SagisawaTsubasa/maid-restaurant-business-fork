package com.icewolf.maidrestaurant.business.adapter.registry;

import com.icewolf.maidrestaurant.business.MaidRestaurantBusiness;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

/**
 * 创造模式页签注册（V5.0 注入形态——组合根装配面之一）。
 *
 * <p>V5 页签 WP7 已落位（2026-11-30）：icon=速递站（V4.1 用菜单物品——⑨菜单隐藏不注册，
 * 换自有方块面）；条目=速递站/排班表/挂单夹三 BlockItem（fork 自产物品不入玩家手——
 * =不进页签）。WP1 空管=零条目=游戏内不出现空页签（刻意形态，非缺漏）。</p>
 *
 * <p>形态源流（R10 对拍登记 2026-11-27）：Neo 线空管形态对拍移植——原版注册键
 * {@code Registries.CREATIVE_MODE_TAB} 两 loader 同形，仅 DeferredRegister 归属包换 Forge。</p>
 */
public final class ModCreativeTabs {

    private ModCreativeTabs() {
    }

    public static final DeferredRegister<CreativeModeTab> CREATIVE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MaidRestaurantBusiness.MOD_ID);

    // V5-WP7 页签（registryName=V4.1 同源 maid_restaurant_business；lang 键
    // itemGroup.maid_restaurant_business=本批 lang 面；displayItems 三件=V4.1 六件减
    // 菜单/健康证〔⑨⑮隐藏〕公示栏〔缓建〕后的 WP7 面）。
    public static final RegistryObject<CreativeModeTab> MAID_RESTAURANT_BUSINESS_TAB =
            CREATIVE_TABS.register("maid_restaurant_business", () ->
                    CreativeModeTab.builder()
                            .icon(() -> new ItemStack(ModItems.JIUHU_STATION.get()))
                            .title(Component.translatable("itemGroup.maid_restaurant_business"))
                            .displayItems((parameters, output) -> {
                                output.accept(ModItems.JIUHU_STATION.get());
                                output.accept(ModItems.SCHEDULE_BOARD.get());
                                output.accept(ModItems.ORDER_CLIP.get());
                            })
                            .build()
            );
}
