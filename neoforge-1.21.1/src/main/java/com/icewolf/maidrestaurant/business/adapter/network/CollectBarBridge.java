package com.icewolf.maidrestaurant.business.adapter.network;

import com.icewolf.maidrestaurant.business.MaidRestaurantBusiness;
import com.icewolf.maidrestaurant.business.network.CollectStateS2C;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 收款状态 S2C 客户端桥（WP5——V4.1 CollectBarBridge 直迁；common 类——OTC 同模式）：
 * 专用服不触 client 类，反射调 adapter.client.CollectBarClient（FMLEnvironment.dist 守卫
 * ；F-9333 迁移——原 presentation 位=adapter→presentation 全树唯一反向边消解）。
 */
final class CollectBarBridge {

    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/CollectBarBridge");

    private CollectBarBridge() {
    }

    static void handleState(CollectStateS2C payload, IPayloadContext context) {
        if (FMLEnvironment.dist.isClient()) {
            try {
                Class<?> client = Class.forName("com.icewolf.maidrestaurant.business.adapter.client.CollectBarClient");
                client.getMethod("handleState", long.class, boolean.class, String.class, long.class)
                        .invoke(null, payload.available(), payload.owner(), payload.messageKey(), payload.messageArg());
            } catch (ReflectiveOperationException e) {
                LOGGER.warn("[mrb] 收款状态客户端分发失败（{}）", MaidRestaurantBusiness.MOD_ID, e);
            }
        }
    }
}
