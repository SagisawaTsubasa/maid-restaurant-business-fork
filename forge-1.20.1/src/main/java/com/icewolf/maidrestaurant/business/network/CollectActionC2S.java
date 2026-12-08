package com.icewolf.maidrestaurant.business.network;

import com.icewolf.maidrestaurant.business.MaidRestaurantBusiness;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

/**
 * 收款动作载荷（C2S——点击领取全额；服务端按当时可领余额原子算额，重复包自然幂等=
 * 二次无可领）。F-8170 起居 network 中立包（wire 契约层，同 {@link CollectQueryC2S}）。
 */
public record CollectActionC2S() {

    public static final CollectActionC2S INSTANCE = new CollectActionC2S();

    public static final ResourceLocation ID =
            new ResourceLocation(MaidRestaurantBusiness.MOD_ID, "collect_action");

    public static void encode(CollectActionC2S msg, FriendlyByteBuf buf) {
        // unit 载荷零字段
    }

    public static CollectActionC2S decode(FriendlyByteBuf buf) {
        return INSTANCE;
    }
}
