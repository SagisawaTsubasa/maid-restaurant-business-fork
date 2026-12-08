package com.icewolf.maidrestaurant.business.network;

import com.icewolf.maidrestaurant.business.MaidRestaurantBusiness;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

/**
 * 收款查询载荷（C2S——开屏/收款后刷新；unit 载荷零字段）。F-8170 起居 network 中立包
 * （wire 契约层——不依赖四层任何一层）：本类只携 ByteBuf 编解码与注册名，行为面在
 * CollectNetwork 注册口（R18：三个中立包消息与 adapter 注册面/presentation 发送口共用
 * 单源，禁在消息类内藏业务）。Forge 1.20.1 SimpleChannel 形态（encode/decode 静态对），
 * unit 载荷 encode 零写 decode 返 INSTANCE。
 */
public record CollectQueryC2S() {

    public static final CollectQueryC2S INSTANCE = new CollectQueryC2S();

    public static final ResourceLocation ID =
            new ResourceLocation(MaidRestaurantBusiness.MOD_ID, "collect_query");

    public static void encode(CollectQueryC2S msg, FriendlyByteBuf buf) {
        // unit 载荷零字段（动作语义=点击即全额收款，服务端按当时余额原子算额）
    }

    public static CollectQueryC2S decode(FriendlyByteBuf buf) {
        return INSTANCE;
    }
}
