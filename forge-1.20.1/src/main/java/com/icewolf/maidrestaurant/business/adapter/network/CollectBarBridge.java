package com.icewolf.maidrestaurant.business.adapter.network;

import com.icewolf.maidrestaurant.business.MaidRestaurantBusiness;
import com.icewolf.maidrestaurant.business.network.CollectStateS2C;
import java.util.function.Supplier;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.network.NetworkEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 收款状态 S2C 客户端桥（common 类——V4.1 CollectBarBridge@6b26e71 换形直迁）：专用服
 * 不触 client 类，反射调 adapter.client.CollectBarClient（F-9333 迁位同步——原
 * presentation 位=adapter→presentation 全树唯一反向边消解；FMLEnvironment.dist 守卫——
 * Forge fml.loading 同包路径）。handler 恒网络线程——enqueueWork 主线程派发后反射入。
 */
final class CollectBarBridge {

    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/CollectBarBridge");

    private CollectBarBridge() {
    }

    static void handleState(CollectStateS2C msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> dispatch(msg));
        ctx.get().setPacketHandled(true);
    }

    private static void dispatch(CollectStateS2C msg) {
        if (FMLEnvironment.dist.isClient()) {
            try {
                Class<?> client = Class.forName("com.icewolf.maidrestaurant.business.adapter.client.CollectBarClient");
                client.getMethod("handleState", long.class, boolean.class, String.class)
                        .invoke(null, msg.available(), msg.owner(), msg.message());
            } catch (ReflectiveOperationException e) {
                LOGGER.warn("[mrb] 收款状态客户端分发失败（{}）", MaidRestaurantBusiness.MOD_ID, e);
            }
        }
    }
}
