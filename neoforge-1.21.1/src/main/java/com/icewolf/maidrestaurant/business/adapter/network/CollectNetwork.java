package com.icewolf.maidrestaurant.business.adapter.network;

import cn.breezeth.ordertocook.block.entity.OrderMachineBlockEntity;
import cn.breezeth.ordertocook.screen.OrderMachineScreenHandler;
import com.icewolf.maidrestaurant.business.adapter.ledger.SettlementGateway;
import com.icewolf.maidrestaurant.business.adapter.registry.ModAttachments;
import com.icewolf.maidrestaurant.business.domain.ledger.ShopLedger;
import com.icewolf.maidrestaurant.business.network.CollectActionC2S;
import com.icewolf.maidrestaurant.business.network.CollectQueryC2S;
import com.icewolf.maidrestaurant.business.network.CollectStateS2C;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 收款栏网络面（WP5 A 路线——V4.1 CollectNetwork 直迁）：首个 fork 网络载荷（wire 实现
 * 串 {@link WireVersion} 为握手版本）。三载荷（结构定义=network 中立包单源——presentation
 * 发送口与本注册面共用，消除 presentation→adapter 反向依赖）：收款查询 C2S（开屏）+收款
 * 动作 C2S（点击）+收款状态 S2C（可领余额+店主位+提示消息键——client 侧 CollectBarClient
 * 经 CollectBarBridge 反射桥安全装载，专用服不触 client 类）。
 *
 * <p>服务端全量重验（GUI 隐藏≠入口不存在）：菜单开（containerMenu instanceof
 * OrderMachineScreenHandler——vanilla stillValid 已验在位）+readOwnerName 三态：读取失败
 * WARN 拒收/无主首收领店（setOwnerIfEmpty，OTC :949 公开面实证）/有主≠玩家拒「你不是
 * 店主」。领取面=ShopLedger WP5 收益账（availableEarnings/collectEarnings——WP3 落位）+
 * giveCoinsLongSafe 拆币（判据⑥）。I1/F-8236：消息=键+参数线（S2C messageKey+messageArg
 * ——服务端硬编码中文裸 String 线退役，负向禁形=本源不得再含中文消息字面量）。
 * J2/F-8239：发币补偿腿——giveCoinsLongSafe 返回实发数额，given&lt;amount=领取面回冲
 * （uncollectEarnings）+ERROR 留痕+collect_failed 消息（店主净损失静默化病灶除根）。</p>
 */
public final class CollectNetwork {

    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/CollectNetwork");

    private CollectNetwork() {
    }

    /**
     * 载荷注册（主类构造期 modBus.addListener 挂载——OTC ModNetworking 同式；组合根接线=
     * MaidRestaurantBusiness 构造器）。C2S/S2C handler 恒主线程（PayloadRegistrar 默认
     * HandlerThread.MAIN 无条件包 MainThreadPayloadHandler 主线程派发——V4.1 F-8160 验真
     * 实证）；C2S 显式 enqueueWork=防御深度。
     */
    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(WireVersion.IMPLEMENTATION);
        registrar.playToServer(CollectQueryC2S.TYPE, CollectQueryC2S.CODEC,
                (payload, context) -> context.enqueueWork(() -> handle(context, false)));
        registrar.playToServer(CollectActionC2S.TYPE, CollectActionC2S.CODEC,
                (payload, context) -> context.enqueueWork(() -> handle(context, true)));
        registrar.playToClient(CollectStateS2C.TYPE, CollectStateS2C.CODEC, CollectBarBridge::handleState);
    }

    /** 服务端处理（查询/收款共口；Throwable 兜底禁穿网络链）。 */
    private static void handle(IPayloadContext context, boolean collect) {
        if (!(context.player() instanceof ServerPlayer player)) {
            return;
        }
        try {
            if (!(player.containerMenu instanceof OrderMachineScreenHandler handler)) {
                return; // 菜单未开（写口重验——GUI 隐藏≠入口不存在口径的可达子集）
            }
            OrderMachineBlockEntity machine = handler.getMachineIfServer();
            if (machine == null || !(machine.getLevel() instanceof ServerLevel machineLevel)) {
                // 读取失败：WARN 拒收禁静默无主（BE 缺位/非服务端面）
                LOGGER.warn("[mrb] 收款栏机器读取失败（菜单开而 BE 缺位/非服务端）：player={}",
                        player.getGameProfile().getName());
                return;
            }
            ShopLedger ledger = machine.getData(ModAttachments.SHOP_LEDGER);
            // readOwnerName 三态
            String ownerName = machine.snapshotStats().owner();
            if (ownerName == null) {
                LOGGER.warn("[mrb] 收款栏店主读取失败（null 面——防御）：player={}", player.getGameProfile().getName());
                return;
            }
            if (ownerName.isEmpty() && !collect) {
                // 查询臂（开屏自动 query——OrderMachineScreenMixin init 无条件发）对无主机只回
                // owner=false 不写 owner：认领只放 collect 分支（首「收」领店）——查询副作用
                // 领店=任意路过玩家开一次 GUI 即占店面领走全部收益。F-9355：available 传 0
                // ——无主臂不回真实余额（数据不发=最小修，S2C 四元组格式/WireVersion 不动）
                respond(player, 0L, false, "", 0L);
                return;
            }
            if (ownerName.isEmpty()) {
                machine.setOwnerIfEmpty(player); // 无主：首收领店（内部自带 setChanged——OTC :949 实证）
                ownerName = player.getGameProfile().getName();
            } else if (!ownerName.equals(player.getGameProfile().getName())) {
                // 非店主拒（I1/F-8236：键+参数线）。F-9355：available 传 0——非店主臂不回真实余额
                respond(player, 0L, false,
                        "message.business.collect.not_owner", 0L);
                return;
            }
            if (!collect) {
                respond(player, ledger.availableEarnings(), true, "", 0L);
                return;
            }
            long amount = ledger.availableEarnings();
            if (amount <= 0) {
                respond(player, 0L, true, "message.business.collect.no_balance", 0L);
                return;
            }
            if (!ledger.collectEarnings(amount)) {
                // 超领拒——并发二次包面（首包已清零）：拒绝且不重复发币
                LOGGER.warn("[mrb] 收款栏领取被拒（超领/并发二次包）：player={} amount={}",
                        player.getGameProfile().getName(), amount);
                respond(player, ledger.availableEarnings(), true,
                        "message.business.collect.collect_failed", 0L);
                return;
            }
            machine.setChanged(); // 附件标脏纪律（collectedTotal 变更必配）
            long given = SettlementGateway.giveCoinsLongSafe(player, amount); // 判据⑥ long 分块拆币
            if (given < amount) {
                // J2/F-8239 补偿腿（R26 多腿对称收口）：发币部分失败=店主账面已领而币未发
                // ——回冲领取面（uncollectEarnings 与 collectEarnings 对称）+ERROR 留痕
                // （欠额自证），消息回 collect_failed
                ledger.uncollectEarnings(amount - given);
                machine.setChanged();
                LOGGER.error("[mrb] 收款发币部分失败（领取面已回冲——欠额=店主可再领净额）：player={} machine={} amount={} given={} owed={}",
                        player.getGameProfile().getName(), machine.getBlockPos().toShortString(),
                        amount, given, amount - given);
                respond(player, ledger.availableEarnings(), true,
                        "message.business.collect.collect_failed", 0L);
                return;
            }
            LOGGER.info("[mrb] 收款栏领取：player={} machine={} amount={}",
                    player.getGameProfile().getName(), machine.getBlockPos().toShortString(), amount);
            respond(player, ledger.availableEarnings(), true,
                    "message.business.collect.collected", amount);
        } catch (Throwable t) {
            LOGGER.error("[mrb] 收款栏处理异常（本包跳过，不穿网络链）：player={}",
                    player.getGameProfile().getName(), t);
        }
    }

    private static void respond(ServerPlayer player, long available, boolean owner, String messageKey, long messageArg) {
        PacketDistributor.sendToPlayer(player, new CollectStateS2C(available, owner, messageKey, messageArg));
    }
}
