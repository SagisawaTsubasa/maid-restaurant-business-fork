package com.icewolf.maidrestaurant.business.presentation;

import com.icewolf.maidrestaurant.business.adapter.registry.ModMenuTypes;
import net.minecraft.client.gui.screens.MenuScreens;

/**
 * 客户端 GUI 挂点（V5 WP10 排班恢复批——全树首个 FMLClientSetupEvent 面）：排班表
 * Screen 注册（MenuScreens.register——Forge 1.20.1 mapped jar javap 实证
 * {@code register(MenuType<? extends M>, ScreenConstructor<M, U>)}；ScheduleBoardScreen
 * 构造（Menu, Inventory, Component）匹配 ScreenConstructor）。本类仅 client 侧经
 * FMLClientSetupEvent 事件臂类初始化（组合根 addListener lambda 体服务端不执行=
 * 方法引用类加载延迟语义，dedicated server 永不触达 client 包）；注册口=client setup
 * enqueueWork 主线程段（Forge 线程面惯例）。
 */
public final class ScheduleBoardClient {

    private ScheduleBoardClient() {
    }

    /** client setup 主线程段——MenuScreens.register（进程级单次；重复注册由 MenuTypes 注册面唯一性保证）。 */
    public static void register() {
        MenuScreens.register(ModMenuTypes.SCHEDULE_BOARD.get(), ScheduleBoardScreen::new);
    }
}
