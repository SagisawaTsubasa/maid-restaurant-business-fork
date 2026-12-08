package com.icewolf.maidrestaurant.business.adapter.network;

import cn.breezeth.ordertocook.block.entity.OrderMachineBlockEntity;
import cn.breezeth.ordertocook.screen.OrderMachineScreenHandler;
import com.icewolf.maidrestaurant.business.MaidRestaurantBusiness;
import com.icewolf.maidrestaurant.business.adapter.ledger.SettlementGateway;
import com.icewolf.maidrestaurant.business.adapter.registry.ShopCapabilities;
import com.icewolf.maidrestaurant.business.domain.RuntimeState;
import com.icewolf.maidrestaurant.business.domain.ledger.ShopLedger;
import com.icewolf.maidrestaurant.business.network.CollectActionC2S;
import com.icewolf.maidrestaurant.business.network.CollectQueryC2S;
import com.icewolf.maidrestaurant.business.network.CollectStateS2C;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 收款栏网络面（WP5 A 路线——V4.1 CollectNetwork@6b26e71 换形直迁，Forge 1.20.1
 * SimpleChannel wire v12）：SimpleChannel 通道版本=WireVersion.IMPLEMENTATION 双端恒等
 * 谓词（混版拒连）；三载荷注册（查询 C2S/收款 C2S/状态 S2C——NetworkDirection 显式
 * 声明双向防串道；id 分配 0/1/2 与 V4.1 同序）。服务端查询/收款共口全量重验（GUI 隐藏
 * ≠入口不存在口径的可达子集=containerMenu instanceof OrderMachineScreenHandler——
 * Handler getMachineIfServer Forge 1.3.6 jar javap 实证）+readOwnerName 三态（判据④：
 * 读取失败 WARN 拒收/无主首收领店 setOwnerIfEmpty〔OTC tryRename 同型，内部自带
 * setChanged〕/有主≠玩家拒「你不是店主」）+超领拒（collectEarnings false=并发二次包）+
 * giveCoinsLongSafe 分块发币（判据⑥）。
 *
 * <p>线程面：Forge SimpleChannel handler 恒网络线程——C2S/S2C 双向显式 enqueueWork
 * （Neo PayloadRegistrar 默认 MAIN 的换形对位，V4.1 F-8160 验真口径保持）；setPacketHandled
 * (true) 标记消费（Forge 网络面惯例）。
 *
 * <p>R14 豁免登记：{@link #channel}=JVM 单次装配静态（类注 RuntimeState 豁免清单同步），
 * 注册口=组合根 commonSetup 单次调用（幂等守卫 reuseLifecycle 同款——重复调用 WARN 返）。
 */
public final class CollectNetwork {

    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/CollectNetwork");

    /**
     * 店账不可用回包文案（WP5-R1 T9 三点同引单源——字面复制=漂移面，R18 精神延伸到文案面）：
     * capability 缺席臂/机器读取失败臂/店主读取失败臂。
     */
    private static final String MSG_LEDGER_UNAVAILABLE = "店账暂不可用";

    /** wire v12 通道（JVM 单次装配——R14 豁免清单登记面）。 */
    private static volatile SimpleChannel channel;

    /** 注册幂等守卫（lifecycleRegistered 同款 JVM 单次形态）。 */
    private static boolean registered;

    private CollectNetwork() {
    }

    /**
     * 通道装配+三载荷注册（组合根 commonSetup 单次调入；enqueueWork 上下文由调用方
     * FMLCommonSetupEvent#enqueueWork 提供——本面只做注册，零 tick 面）。
     */
    public static void register() {
        if (registered) {
            LOGGER.warn("[mrb] CollectNetwork 重复注册拒绝（JVM 单次装配面）");
            return;
        }
        registered = true;
        channel = NetworkRegistry.newSimpleChannel(
                new ResourceLocation(MaidRestaurantBusiness.MOD_ID, "collect_channel"),
                () -> WireVersion.IMPLEMENTATION,
                WireVersion.IMPLEMENTATION::equals,
                WireVersion.IMPLEMENTATION::equals);
        channel.registerMessage(0, CollectQueryC2S.class,
                CollectQueryC2S::encode, CollectQueryC2S::decode,
                CollectNetwork::handleQuery, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        channel.registerMessage(1, CollectActionC2S.class,
                CollectActionC2S::encode, CollectActionC2S::decode,
                CollectNetwork::handleAction, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        channel.registerMessage(2, CollectStateS2C.class,
                CollectStateS2C::encode, CollectStateS2C::decode,
                CollectBarBridge::handleState, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        LOGGER.info("[mrb] 收款栏网络通道已注册（wire v12：query/action C2S+state S2C）");
    }

    /** 开屏查询发送口（adapter.client CollectBarClient 消费——F-9333 迁位随批改述；通道单源，禁摸 channel 字段）。 */
    public static void sendQuery() {
        channel.sendToServer(CollectQueryC2S.INSTANCE);
    }

    /** 收款动作发送口（同上单源纪律）。 */
    public static void sendCollect() {
        channel.sendToServer(CollectActionC2S.INSTANCE);
    }

    /** S2C 回推（respond 单源——available/owner/message 三元组与 V4.1 契约同构）。 */
    private static void respond(ServerPlayer player, long available, boolean owner, String message) {
        channel.send(PacketDistributor.PLAYER.with(() -> player),
                new CollectStateS2C(available, owner, message));
    }

    private static void handleQuery(CollectQueryC2S msg, java.util.function.Supplier<net.minecraftforge.network.NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> handle(ctx.get().getSender(), false));
        ctx.get().setPacketHandled(true);
    }

    private static void handleAction(CollectActionC2S msg, java.util.function.Supplier<net.minecraftforge.network.NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> handle(ctx.get().getSender(), true));
        ctx.get().setPacketHandled(true);
    }

    /**
     * 服务端处理（查询/收款共口；Throwable 兜底禁穿网络链——网络面异常上抛=连接踢断级；
     * 兜底臂回包解除客户端 pending——WP5-R2 T-D）。逻辑=V4.1 handle 逐臂换形直迁（判据④
     * 三态/无主查询臂不领店 F-8161/超领拒/标脏纪律）。
     */
    private static void handle(ServerPlayer player, boolean collect) {
        if (player == null) {
            return;
        }
        long amount = 0L; // collectTarget 上移 try 外（WP5-R2 T-D——异常腿前抛=0=未入账，catch 臂带量观测）
        try {
            if (!(player.containerMenu instanceof OrderMachineScreenHandler handler)) {
                return; // 菜单未开（写口重验）
            }
            OrderMachineBlockEntity machine = handler.getMachineIfServer();
            if (machine == null || !(machine.getLevel() instanceof ServerLevel machineLevel)) {
                // 判据④(a) 读取失败：WARN 拒收禁静默无主（BE 缺位/非服务端面）；respond 补臂
                //（WP5-R1 T9——裸 return=客户端 pending 永不解除，按钮恒「查询中」且再点无回包）
                LOGGER.warn("[mrb] 收款栏机器读取失败（菜单开而 BE 缺位/非服务端）：player={}",
                        player.getName().getString());
                respond(player, 0L, false, MSG_LEDGER_UNAVAILABLE);
                return;
            }
            ShopLedger ledger = ShopCapabilities.ledgerOf(machine);
            if (ledger == null) {
                // D5 换形臂：capability 缺席=收款不可操作——WARN 拒收（响性面，禁静默装正常）
                LOGGER.warn("[mrb] 收款栏店账 capability 载体缺席（D5 换形臂）拒收：player={}",
                        player.getName().getString());
                respond(player, 0L, false, MSG_LEDGER_UNAVAILABLE);
                return;
            }
            // 判据④ readOwnerName 三态（owner 通道=snapshotStats——WP2 OtcPairing 同通道；
            // 读取失败臂=回包拒收〔WP5-R1 T9〕，客户端 pending 可解除）
            String ownerName = machine.snapshotStats().owner();
            if (ownerName == null) {
                LOGGER.warn("[mrb] 收款栏店主读取失败（null 面——防御）：player={}",
                        player.getName().getString());
                respond(player, 0L, false, MSG_LEDGER_UNAVAILABLE);
                return;
            }
            if (ownerName.isEmpty() && !collect) {
                // F-8161：查询臂对无主机只回 owner=false 不写 owner：认领只放 collect 分支
                //（首「收」领店）——查询副作用领店=任意路过玩家开一次 GUI 即占店面领走全部收益
                respond(player, ledger.availableEarnings(), false, "");
                return;
            }
            if (ownerName.isEmpty()) {
                machine.setOwnerIfEmpty(player); // 判据④(b) 无主：首收领店（内部自带 setChanged）
                ownerName = player.getName().getString();
            } else if (!ownerName.equals(player.getName().getString())) {
                // 判据④(c) 非店主拒（姊妹篇 §五4「你不是店主」）
                respond(player, ledger.availableEarnings(), false, "你不是店主");
                return;
            }
            if (!collect) {
                respond(player, ledger.availableEarnings(), true, "");
                return;
            }
            amount = ledger.availableEarnings();
            if (amount <= 0) {
                respond(player, 0L, true, "暂无可领余额");
                return;
            }
            if (!ledger.collectEarnings(amount)) {
                // 超领拒（判据③）——并发二次包面（首包已清零）：拒绝且不重复发币
                LOGGER.warn("[mrb] 收款栏领取被拒（超领/并发二次包）：player={} amount={}",
                        player.getName().getString(), amount);
                respond(player, ledger.availableEarnings(), true, "领取失败（余额已变化）");
                return;
            }
            machine.setChanged(); // 标脏纪律（F-7973——collectedTotal 变更必配）
            SettlementGateway.giveCoinsLongSafe(player, amount); // 判据⑥ long 分块拆币
            LOGGER.info("[mrb] 收款栏领取：player={} machine={} amount={}",
                    player.getName().getString(), machine.getBlockPos().toShortString(), amount);
            respond(player, ledger.availableEarnings(), true, "已领取 " + amount + " 餐费");
        } catch (Throwable t) {
            LOGGER.error("[mrb] 收款栏处理异常（本包跳过，不穿网络链；collectTarget>0 时已入账未发全——人工补偿核对面）：player={} collectTarget={}",
                    player == null ? "?" : player.getName().getString(), amount, t);
            respond(player, 0L, false, "收款处理异常（详见服务器日志）");
        }
    }
}
