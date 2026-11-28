package com.icewolf.maidrestaurant.business.network;

import com.icewolf.maidrestaurant.business.MaidRestaurantBusiness;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * 收款动作载荷（C2S——点击领取全额；服务端按当时可领余额原子算额，重复包自然幂等=
 * 二次无可领。WP5 V4.1 直迁）：network 中立包（wire 契约层——不依赖任何一层）。
 */
public record CollectActionC2S() implements CustomPacketPayload {
    public static final CollectActionC2S INSTANCE = new CollectActionC2S();
    public static final CustomPacketPayload.Type<CollectActionC2S> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(
                    MaidRestaurantBusiness.MOD_ID, "collect_action"));
    public static final StreamCodec<ByteBuf, CollectActionC2S> CODEC = StreamCodec.unit(INSTANCE);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
