package com.icewolf.maidrestaurant.business.network;

import com.icewolf.maidrestaurant.business.MaidRestaurantBusiness;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

/**
 * 收款状态载荷（S2C）：可领余额+店主位+提示消息（空串=无提示）。F-8170 起居 network
 * 中立包（wire 契约层，同 {@link CollectQueryC2S}）。编解码面=VAR_LONG/BOOL/UTF 三段
 * （Neo ByteBufCodecs.VAR_LONG/BOOL/STRING_UTF8 同构换形——V4.1 CollectStateS2C 契约
 * 键面逐字段保持，readIndex/writeIndex 对称）。
 */
public record CollectStateS2C(long available, boolean owner, String message) {

    public static final ResourceLocation ID =
            new ResourceLocation(MaidRestaurantBusiness.MOD_ID, "collect_state");

    public static void encode(CollectStateS2C msg, FriendlyByteBuf buf) {
        buf.writeVarLong(msg.available());
        buf.writeBoolean(msg.owner());
        buf.writeUtf(msg.message());
    }

    public static CollectStateS2C decode(FriendlyByteBuf buf) {
        return new CollectStateS2C(buf.readVarLong(), buf.readBoolean(), buf.readUtf());
    }
}
