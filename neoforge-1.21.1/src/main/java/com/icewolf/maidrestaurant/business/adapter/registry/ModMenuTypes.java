package com.icewolf.maidrestaurant.business.adapter.registry;

import com.icewolf.maidrestaurant.business.MaidRestaurantBusiness;
import com.icewolf.maidrestaurant.business.adapter.menu.ScheduleBoardMenu;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 菜单类型注册（V5-WP10 主题④排班表恢复——0.3.x GUI 抽回；WP7 裁除的「GUI 菜单供给方法面」
 * 于本批恢复）。IMenuTypeExtension.create(IContainerFactory)=NeoForge 21.1.251 universal jar
 * javap 实证（create(int,Inventory,RegistryFriendlyByteBuf)——buf 带 BlockPos，撤 0.3.0
 * 客户端静态 pendingBlockPos 网段黑科技=标准网络菜单形态）。
 */
public final class ModMenuTypes {

    public static final DeferredRegister<MenuType<?>> MENU_TYPES =
            DeferredRegister.create(Registries.MENU, MaidRestaurantBusiness.MOD_ID);

    public static final DeferredHolder<MenuType<?>, MenuType<ScheduleBoardMenu>> SCHEDULE_BOARD =
            MENU_TYPES.register("schedule_board",
                    () -> IMenuTypeExtension.create((id, inv, buf) -> new ScheduleBoardMenu(id, inv, buf.readBlockPos())));

    private ModMenuTypes() {
    }
}
