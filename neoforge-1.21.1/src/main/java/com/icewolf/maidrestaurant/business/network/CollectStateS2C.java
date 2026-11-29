package com.icewolf.maidrestaurant.business.network;

import com.icewolf.maidrestaurant.business.MaidRestaurantBusiness;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * 收款状态载荷（S2C）：可领余额+店主位+提示消息（I1/F-8236 契约扩展=键+参数线：
 * message=服务端硬编码中文裸 String 线退役——messageKey=lang 键（空串=无提示）+
 * messageArg=消息参数（long，collected 键 %1$s 占位），客户端 Component.translatable
 * 按 locale 渲染。WP5 V4.1 直迁）：network 中立包（wire 契约层——adapter 注册/S2C 桥
 * 与 presentation 状态消费共用单源）。载荷结构变更=wire 语义变更，同批 bump
 * {@link com.icewolf.maidrestaurant.business.adapter.network.WireVersion}（"12"→"13"）。
 */
public record CollectStateS2C(long available, boolean owner, String messageKey, long messageArg) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<CollectStateS2C> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(
                    MaidRestaurantBusiness.MOD_ID, "collect_state"));
    public static final StreamCodec<ByteBuf, CollectStateS2C> CODEC =
            StreamCodec.composite(ByteBufCodecs.VAR_LONG, CollectStateS2C::available,
                    ByteBufCodecs.BOOL, CollectStateS2C::owner,
                    ByteBufCodecs.STRING_UTF8, CollectStateS2C::messageKey,
                    ByteBufCodecs.VAR_LONG, CollectStateS2C::messageArg,
                    CollectStateS2C::new);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
