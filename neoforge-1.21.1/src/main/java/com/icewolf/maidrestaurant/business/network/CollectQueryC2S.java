package com.icewolf.maidrestaurant.business.network;

import com.icewolf.maidrestaurant.business.MaidRestaurantBusiness;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * 收款查询载荷（C2S——开屏/收款后刷新；unit 载荷。WP5 V4.1 直迁）：network 中立包
 * （wire 契约层——不依赖 adapter/domain/presentation 任何一层；adapter 注册面与
 * presentation 发送口共用单源）。
 */
public record CollectQueryC2S() implements CustomPacketPayload {
    public static final CollectQueryC2S INSTANCE = new CollectQueryC2S();
    public static final CustomPacketPayload.Type<CollectQueryC2S> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(
                    MaidRestaurantBusiness.MOD_ID, "collect_query"));
    public static final StreamCodec<ByteBuf, CollectQueryC2S> CODEC =
            StreamCodec.unit(INSTANCE);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
