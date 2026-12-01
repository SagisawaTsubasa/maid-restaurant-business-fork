package com.icewolf.maidrestaurant.business.adapter.client;

import com.icewolf.maidrestaurant.business.MaidRestaurantBusiness;
import com.icewolf.maidrestaurant.business.adapter.registry.ModMenuTypes;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

/**
 * 排班表 GUI 客户端注册（V5-WP10 主题④——RegisterMenuScreensEvent 形态，NeoForge 21.1.251
 * universal jar javap 实证 register(MenuType, ScreenConstructor)；OTC OrderToCookModClient
 * :128 同事件先例）。Dist.CLIENT+mod bus——专用服零加载。
 */
@EventBusSubscriber(modid = MaidRestaurantBusiness.MOD_ID, value = Dist.CLIENT)
public final class ScheduleBoardClient {

    private ScheduleBoardClient() {
    }

    @SubscribeEvent
    public static void onRegisterScreens(RegisterMenuScreensEvent event) {
        event.register(ModMenuTypes.SCHEDULE_BOARD.get(), ScheduleBoardScreen::new);
    }
}
