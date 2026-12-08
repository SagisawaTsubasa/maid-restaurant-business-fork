package com.icewolf.maidrestaurant.business.adapter.client;

import com.icewolf.maidrestaurant.business.adapter.network.CollectNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * 收款栏 client 面（WP5 A 路线呈现层——V4.1 CollectBarClient@6b26e71 换形直迁；T2 批C
 * F-9333 同面直迁：迁 presentation→adapter/client——adapter→presentation 全树唯一反向边
 * 消解〔Neo 222749c 单源，对拍 Neo adapter/client 先例〕；迁位后本包首件）：OTC
 * 打单机 GUI 收款栏的客户端状态与发送口。只读领域状态（S2C 同步的可领余额——pending
 * query 生命周期键控，F-8169：init 重置置 loading，切店不显上一店余额）+转递玩家命令
 * （C2S 查询/收款），不产生业务决策（分层：呈现→adapter.network 发送口单源→network
 * 中立包）。client-only（CollectBarBridge 反射触达——专用服不加载）。
 *
 * <p>R14 豁免登记：{@link #available}=client UI 缓存静态（类注 RuntimeState 豁免清单
 * 同步——Neo 侧同类字段已登，Forge 换形同纪律）。</p>
 *
 * <p>lang 资产声明（WP5-R1 T8）：两键 gui.maid_restaurant_business.collect_bar_loading/
 * collect_bar 真源=src/main/resources/assets/maid_restaurant_business/lang/{en_us,zh_cn}
 * .json（键面与本类 buttonLabel 逐字对拍——缺键渲染原始键串且金额不可见；钉面=SelfCheckV5Wp5
 * pinLang 资源钉）。</p>
 */
public final class CollectBarClient {

    /** loading 哨兵（负值=开屏查询未回——pending 生命周期起点）。 */
    private static final long PENDING = -1L;

    private static volatile long available = PENDING;

    private CollectBarClient() {
    }

    /**
     * S2C 状态消费（CollectBarBridge 反射调入）：余额更新+可选提示消息。owner 位不落
     * 客户端状态（F-8169：非店主语义由服务端 message「你不是店主」承载；参数保留=S2C
     * 三元组桥反射签名稳定）。
     */
    public static void handleState(long stateAvailable, boolean stateOwner, String message) {
        available = stateAvailable;
        Minecraft client = Minecraft.getInstance();
        if (message != null && !message.isEmpty() && client != null && client.player != null) {
            client.player.displayClientMessage(Component.literal(message), false);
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

    /** 开屏查询（screen init 发起——S2C 回推刷新标签；发送口=CollectNetwork 单源）。 */
    public static void sendQuery() {
        CollectNetwork.sendQuery();
    }

    /** 收款动作（按钮点击——服务端全量重验+原子全额领取）。 */
    public static void sendCollect() {
        CollectNetwork.sendCollect();
    }
}
