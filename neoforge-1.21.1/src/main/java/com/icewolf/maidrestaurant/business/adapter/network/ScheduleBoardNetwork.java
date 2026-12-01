package com.icewolf.maidrestaurant.business.adapter.network;

import com.icewolf.maidrestaurant.business.adapter.network.WireVersion;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/**
 * 排班表网络注册（V5-WP10 主题④——ScheduleBoardUpdatePacket playToServer；挂载=主类
 * 构造期 modBus.addListener，CollectNetwork 同式同口径〔主线程 enqueueWork 防御深度〕；
 * wire=WireVersion.IMPLEMENTATION 同握手串——新增载荷为叠加面，同模组双端同 jar 同版本
 * 无错位窗）。
 */
public final class ScheduleBoardNetwork {

    private ScheduleBoardNetwork() {
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(WireVersion.IMPLEMENTATION);
        registrar.playToServer(ScheduleBoardUpdatePacket.TYPE, ScheduleBoardUpdatePacket.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof ServerPlayer player) {
                        payload.handle(player);
                    }
                }));
    }
}
