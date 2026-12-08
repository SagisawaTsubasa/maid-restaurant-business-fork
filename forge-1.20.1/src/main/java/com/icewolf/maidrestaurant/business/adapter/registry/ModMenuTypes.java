package com.icewolf.maidrestaurant.business.adapter.registry;

import com.icewolf.maidrestaurant.business.MaidRestaurantBusiness;
import net.minecraft.world.inventory.MenuType;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * MenuType 注册（V5.0 注入形态——组合根装配面之一）。
 *
 * <p>R10 对拍差异声明（第五管 loader 分叉，2026-11-27）：Neo 线 WP1 第五件=ModAttachments
 * （账本载体数据附件管，条目随 WP3）；Forge 1.20.1 无数据附件系统——账本载体=capability
 * 挂 OTC 打单机 BE（D5：AttachCapabilitiesEvent+CapabilityProvider，随 WP3 落，不经注册
 * 管），故本线第五管=MenuType（GUI 面：排班表开屏容器）。WP1 空管=零条目；WP10 排班恢复批
 * 落首条目 SCHEDULE_BOARD（2026-12-02——GUI 三件之一，工厂=Menu 客户端构造读 BlockPos
 * buf）；速递站无 MenuType 面（OTC 原生 ScreenHandler，收款栏=HUD overlay 非 Menu）。</p>
 */
public final class ModMenuTypes {

    private ModMenuTypes() {
    }

    public static final DeferredRegister<MenuType<?>> MENU_TYPES =
            DeferredRegister.create(ForgeRegistries.MENU_TYPES, MaidRestaurantBusiness.MOD_ID);

    /**
     * 排班表开屏容器（V5 WP10 排班恢复批——注册名=0.3.x 同名 schedule_board；工厂签名=
     * IContainerFactory (windowId, inv, buf)→{@link ScheduleBoardMenu} 客户端构造，
     * IForgeMenuType.create javap 实证）。
     */
    public static final RegistryObject<MenuType<ScheduleBoardMenu>> SCHEDULE_BOARD =
            MENU_TYPES.register("schedule_board", () -> IForgeMenuType.create(ScheduleBoardMenu::new));
}
