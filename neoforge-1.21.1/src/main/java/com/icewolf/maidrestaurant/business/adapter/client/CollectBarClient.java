package com.icewolf.maidrestaurant.business.adapter.client;

import com.icewolf.maidrestaurant.business.network.CollectActionC2S;
import com.icewolf.maidrestaurant.business.network.CollectQueryC2S;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 收款栏 client 面（WP5 A 路线呈现层——V4.1 CollectBarClient 直迁；F-9333 迁
 * presentation→adapter/client——adapter→presentation 全树唯一反向边消解，落位=本包
 * ScheduleBoardClient/WaiterZoneOverlayRenderer 同包先例）：OTC 打单机 GUI 收款
 * 栏的客户端状态与发送口。只读领域状态（S2C 同步的可领余额——pending query 生命周期键控：
 * init 重置置 loading，切店不显上一店余额）+转递玩家命令（C2S 查询/收款），不产生业务
 * 决策（分层：呈现→契约[network 中立包]/领域）。client-only（CollectBarBridge 反射触达
 * ——专用服不加载）。R14 静态可变字段豁免面：available=单值时间性状态非跨存档缓存。
 * I1/F-8236：提示消息=translatable(key, arg) 按 locale 渲染（服务端硬编码中文裸 String
 * 线退役——messageKey 空串=无提示判据保留）。
 */
public final class CollectBarClient {

    /** loading 哨兵（负值=开屏查询未回——pending 生命周期起点）。 */
    private static final long PENDING = -1L;

    private static volatile long available = PENDING;

    private CollectBarClient() {
    }

    /**
     * S2C 状态消费（CollectBarBridge 反射调入）：余额更新+可选提示消息（键+参数线）。
     * owner 位不落客户端状态（全仓无读面死字段不设——非店主语义由服务端 messageKey
     * 承载；参数保留=S2C 四元组桥反射签名稳定）。
     */
    public static void handleState(long stateAvailable, boolean stateOwner, String messageKey, long messageArg) {
        available = stateAvailable;
        Minecraft client = Minecraft.getInstance();
        if (messageKey != null && !messageKey.isEmpty() && client != null && client.player != null) {
            client.player.displayClientMessage(Component.translatable(messageKey, messageArg), false);
        }
    }

    /** 按钮标签（containerTick 逐帧刷——S2C 到达即更新；pending 态显查询中文案）。 */
    public static String buttonLabel() {
        return available == PENDING
                ? Component.translatable("gui.maid_restaurant_business.collect_bar_loading").getString()
                : Component.translatable("gui.maid_restaurant_business.collect_bar", available).getString();
    }

    /** 开屏重置（screen init 起点——pending query 生命周期键控：清上一店残留余额置 loading）。 */
    public static void resetForScreenInit() {
        available = PENDING;
    }

    /** 开屏查询（screen init 发起——S2C 回推刷新标签）。 */
    public static void sendQuery() {
        PacketDistributor.sendToServer(CollectQueryC2S.INSTANCE);
    }

    /** 收款动作（按钮点击——服务端全量重验+原子全额领取）。 */
    public static void sendCollect() {
        PacketDistributor.sendToServer(CollectActionC2S.INSTANCE);
    }
}
