package com.icewolf.maidrestaurant.business.adapter.ledger;

import cn.breezeth.ordertocook.api.OrderLifecycleApi;
import cn.breezeth.ordertocook.block.entity.OrderMachineBlockEntity;
import com.icewolf.maidrestaurant.business.MaidRestaurantBusiness;
import com.icewolf.maidrestaurant.business.adapter.registry.ModAttachments;
import com.icewolf.maidrestaurant.business.domain.RuntimeState;
import com.icewolf.maidrestaurant.business.domain.ledger.ShopLedger;
import java.util.List;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 账本事件接入翻译中枢——三入口（机制 8 wiki 0.5.4「事件即记双轨」；V4.1 直迁形态）：
 * <ol>
 * <li>通用 BlockEntity.setChanged 钩子（{@code BlockEntitySetChangedMixin} 调入
 *     {@code onBlockEntityChanged}）——OTC 业务容器变动即记；<b>生产端钩随 WP4 落位</b>：
 *     其消费面=OTC 业务方块分类/快照（OtcStorage kinds）与操作台纸捕获路②（机制 2），
 *     WP3 树内 OTC 分类面未落，通用容器路径在 V5 无店归属判定源（店界=配对模式遵循
 *     zone【施工定】未落、V4.1 半径店界已废），本批不落空转 mixin（死码禁令）；</li>
 * <li>邻居通知（{@code NeighborNotifyEvent}）——BlockState 属性容器（包装架/餐盘架
 *     无 BE，setChanged 覆盖不到）代理信号；同理<b>随 WP4 OTC kinds 落位</b>；</li>
 * <li>订单生命周期（{@link #onOrderEvent}，OTC OrderLifecycleApi 六型订阅；五型有效
 *     +CANCELLED 死枚举防御 WARN——1.3.6 反编译实证零 emit 点）——<b>本批 live</b>。
 *     </li>
 * </ol>
 * 只翻译不决策：事件→领域门面，不藏生意判断；跨存档清理挂本类 ServerStarted/Stopped。
 *
 * <p>订单事件店解析（machineId→打单机 BE）：V4.1 OtcBridge.machineById 逻辑内联
 * （候选集维度优先 F-7975/同维冲突弃事件/isLoaded 纯查询闸 F-7977/身份漂移简形），
 * 自报源=RuntimeState 表 3（配对机器心跳回填，LedgerReconciler）。shortcut: WP4
 * OtcFaces（「按机器编号找 OTC 方块实体」结构树归属）迁移时本面改调 OtcFaces 单源，
 * 本类内联体删除（R18 对拍点）。</p>
 */
@EventBusSubscriber(modid = MaidRestaurantBusiness.MOD_ID)
public final class LedgerEventRouter {

    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/LedgerEventRouter");

    /** 账本 kind：通用容器（暴露物品能力的存储方块）。事件面与校对面共用单源。 */
    public static final String KIND_CONTAINER = "container";

    /**
     * 订单生命周期订阅守卫（JVM 单次，明确不挂 clearRuntimeState——OrderLifecycleApi
     * 同 id 重复注册抛异常；守卫前提已实证（1.3.6 反编译 OrderLifecycleApi.java:19-30）：
     * LISTENERS 为 static final 且全文件无 clear/remove——JVM 内永不清空，跳过重注册安全）。
     */
    private static boolean lifecycleRegistered;

    /**
     * 入口级 Throwable 兜底（F-7974）：注入面/事件面异常禁沿宿主调用链上抛——
     * setChanged 钩子可达方块 tick/区块保存链、生命周期回调可达 OTC emit 链，
     * 审计代码异常=崩服级爆炸半径。节流 ERROR（键=维度+pos/machineId 代位+入口名，
     * 判据⑥注记：订单事件的店坐标以 machineId 代位）——禁吞静默，保留可观测性；
     * 本拍跳过后 600t 校对兜底。public=adapter 内共享护栏面（mixin/reconciler 同口径消费）。
     */
    public static void entryGuard(String entry, ServerLevel level, long posOrId, Runnable body) {
        try {
            body.run();
        } catch (Throwable t) {
            String key = RuntimeState.shopKey(level.dimension().location().toString(), posOrId)
                    + "|entry-guard|" + entry;
            if (RuntimeState.get().shouldLog(key, level.getGameTime(), 1200)) {
                LOGGER.error("[mrb] 账本入口异常拦截（本拍跳过，600t 校对兜底）：entry={} dim={} pos/machineId={}",
                        entry, level.dimension().location(), posOrId, t);
            }
        }
    }

    private LedgerEventRouter() {
    }

    // ============ 入口 3：订单生命周期（本批 live）============

    /** OTC OrderLifecycleApi 订阅回调（ServerStarted 注册；Throwable 兜底，F-7974——OTC emit 侧亦自带拦截，此处为防御深度）。 */
    public static void onOrderEvent(OrderLifecycleApi.Event event) {
        entryGuard("order-" + event.type(), event.world(), event.order().machineId(),
                () -> handleOrderEvent(event));
    }

    private static void handleOrderEvent(OrderLifecycleApi.Event event) {
        if (event.type() == OrderLifecycleApi.Type.CANCELLED) {
            // 死枚举防御：1.3.6 全 jar 无 CANCELLED emit 点——收到即上游行为漂移，响 WARN
            LOGGER.warn("[mrb] 收到 CANCELLED 订单事件（OTC 1.3.6 无该 emit 点=行为漂移信号）：orderId={}",
                    event.order().orderId());
            return;
        }
        OrderLifecycleApi.OrderView order = event.order();
        if (event.type() == OrderLifecycleApi.Type.ACCEPTED) {
            // 堂食单接单即刷客（风险清障偏差 3）；delivery 单无随单客户不入账
            if (!order.delivery() && !order.orderId().isEmpty()) {
                OrderMachineBlockEntity machine = resolveMachine(event.world(), order.machineId());
                if (machine == null) {
                    return;
                }
                ShopLedger ledger = machine.getData(ModAttachments.SHOP_LEDGER);
                ledger.guestArrive(order.orderId(), order.customerName());
                machine.setChanged();
            }
            return;
        }
        if (event.type() != OrderLifecycleApi.Type.COMPLETED && event.type() != OrderLifecycleApi.Type.EXPIRED) {
            // GENERATED/PACKED 无账面消费（GENERATED 无 machineId 不可定位店——F-8091 实证；
            // PACKED 锚=翻译记录清理，随 WP4 OrderLifecycleBridge 消费面落位）
            return;
        }
        OrderMachineBlockEntity machine = resolveMachine(event.world(), order.machineId());
        if (machine == null) {
            return;
        }
        ShopLedger ledger = machine.getData(ModAttachments.SHOP_LEDGER);
        if (event.type() == OrderLifecycleApi.Type.COMPLETED) {
            ShopLedger.OrderCompletion completion = ledger.onOrderCompleted(order.orderId());
            if (completion.result() == ShopLedger.OrderResult.DOUBLE_SETTLE_REJECTED) {
                // F-7988 节流键去 orderId（键=机器自维+pos+|double-settle——throttleAt 无淘汰面，
                // orderId 入键则系统性重复 emit 场景随订单数线性无界增长；orderId 只进消息体自证）
                String key = RuntimeState.shopKey(machine.getLevel().dimension().location().toString(),
                        machine.getBlockPos().asLong()) + "|double-settle";
                if (RuntimeState.get().shouldLog(key, event.world().getGameTime(), 1200)) {
                    LOGGER.warn("[mrb] 同单双结算拒（OTC 重复 emit 信号）：orderId={} machineId={}",
                            order.orderId(), order.machineId());
                }
            }
            if (completion.result() == ShopLedger.OrderResult.SETTLED
                    || completion.result() == ShopLedger.OrderResult.CLEANED_ONLY
                    || (completion.result() == ShopLedger.OrderResult.DOUBLE_SETTLE_REJECTED && completion.cleaned())) {
                // F-7985：DOUBLE 且 cleaned=清账已发生，补标脏防区块卸载不落盘的复活型脏数据
                machine.setChanged();
            }
            return;
        }
        // EXPIRED：属性/客位随单清账；玩家单买家退款权威=PlayerOrderPayment 托管台账超时扫描
        // （唯一退款面，防双退款——本钩不做资金动作；店账挂账退款随退款腿走）
        if (ledger.onOrderExpired(order.orderId())) {
            machine.setChanged();
        }
    }

    /**
     * machineId→打单机 BE（订单生命周期路由；V4.1 OtcBridge.machineById 内联形态）：
     * 候选集维度优先（F-7975：machineId 按 OTC MachineRankingState per-level 分配，
     * 多维同 id 并存真实存在——事件维候选优先，无事件维候选回退其余维度，同维多候选=
     * 冲突弃事件禁错店入账）；isLoaded 纯查询闸（F-7977：未加载区块 getBlockEntity 会
     * 同步加载）；解析成功后校验 getMachineId 一致（同位换新机的身份漂移按失踪处理并删
     * 陈旧自报——心跳回填自愈）。机器不在载时其账本附件同样不可写——节流 WARN 后弃事件。
     */
    @Nullable
    private static OrderMachineBlockEntity resolveMachine(ServerLevel eventWorld, int machineId) {
        String eventDimension = eventWorld.dimension().location().toString();
        List<RuntimeState.MachineRef> candidates = RuntimeState.get().machinesWithId(machineId);
        if (candidates.isEmpty()) {
            String key = RuntimeState.shopKey(eventDimension, machineId) + "|machine-unresolved";
            if (RuntimeState.get().shouldLog(key, eventWorld.getGameTime(), 1200)) {
                LOGGER.warn("[mrb] 订单事件打单机解析失败（未自报在册=不在载，或 machineId={} 无效）", machineId);
            }
            return null;
        }
        RuntimeState.MachineRef ref = null;
        int sameDim = 0;
        for (RuntimeState.MachineRef candidate : candidates) {
            if (candidate.dimension().equals(eventDimension)) {
                sameDim++;
                ref = candidate;
            }
        }
        if (sameDim > 1) {
            String key = RuntimeState.shopKey(eventDimension, machineId) + "|machine-id-conflict";
            if (RuntimeState.get().shouldLog(key, eventWorld.getGameTime(), 1200)) {
                LOGGER.warn("[mrb] 订单事件 machineId 同维 {} 台在册冲突，弃事件防错店：machineId={} dim={}",
                        sameDim, machineId, eventDimension);
            }
            return null;
        }
        if (ref == null) {
            ref = candidates.get(0);
        }
        ServerLevel machineLevel;
        try {
            ResourceKey<Level> dimKey = ResourceKey.create(Registries.DIMENSION,
                    ResourceLocation.parse(ref.dimension()));
            machineLevel = eventWorld.getServer().getLevel(dimKey);
        } catch (RuntimeException e) {
            String key = RuntimeState.shopKey(ref.dimension(), machineId) + "|machine-bad-dim";
            if (RuntimeState.get().shouldLog(key, eventWorld.getGameTime(), 1200)) {
                LOGGER.warn("[mrb] 订单事件维度键解析失败：machineId={} dim={}", machineId, ref.dimension(), e);
            }
            return null;
        }
        BlockPos machinePos = BlockPos.of(ref.posLong());
        if (machineLevel == null || !machineLevel.isLoaded(machinePos)) {
            String key = RuntimeState.shopKey(ref.dimension(), ref.posLong()) + "|machine-missing";
            if (RuntimeState.get().shouldLog(key, eventWorld.getGameTime(), 1200)) {
                LOGGER.warn("[mrb] 订单事件打单机不在载（维度缺失或区块未载，账本附件不可写）：machineId={} dim={} posLong={}",
                        machineId, ref.dimension(), ref.posLong());
            }
            return null;
        }
        if (!(machineLevel.getBlockEntity(machinePos) instanceof OrderMachineBlockEntity machine)) {
            RuntimeState.get().removeMachine(ref.dimension(), ref.posLong());
            String key = RuntimeState.shopKey(ref.dimension(), ref.posLong()) + "|machine-missing";
            if (RuntimeState.get().shouldLog(key, eventWorld.getGameTime(), 1200)) {
                LOGGER.warn("[mrb] 订单事件打单机 BE 不在位，删陈旧自报待心跳回填：cause=block-changed machineId={} dim={} posLong={}",
                        machineId, ref.dimension(), ref.posLong());
            }
            return null;
        }
        if (identityDrifted(machineId, machine.getMachineId())) {
            // 判据④ F-7821 简形（recorded≤0 瞬态不可判；已立身份后不等=同位换新机）：
            RuntimeState.get().removeMachine(ref.dimension(), ref.posLong());
            String key = RuntimeState.shopKey(ref.dimension(), ref.posLong()) + "|machine-missing";
            if (RuntimeState.get().shouldLog(key, eventWorld.getGameTime(), 1200)) {
                LOGGER.warn("[mrb] 订单事件打单机身份漂移（同位换新机），删陈旧自报待心跳回填：cause=id-drifted machineId={} currentId={} dim={} posLong={}",
                        machineId, machine.getMachineId(), ref.dimension(), ref.posLong());
            }
            return null;
        }
        return machine;
    }

    /** 身份漂移判定（F-7821 简形内联——recorded≤0 瞬态不可判；已立身份后不等=漂移）。 */
    private static boolean identityDrifted(int recorded, int current) {
        return recorded > 0 && current > 0 && recorded != current;
    }

    // ============ 生命周期装配（跨存档清理+selfCheck 冒烟）============

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        RuntimeState.clearRuntimeState();
        if (!lifecycleRegistered) {
            try {
                OrderLifecycleApi.register(
                        ResourceLocation.fromNamespaceAndPath(MaidRestaurantBusiness.MOD_ID, "order_ledger"), 0,
                        LedgerEventRouter::onOrderEvent);
                lifecycleRegistered = true;
                LOGGER.info("[mrb] OTC 订单生命周期已订阅（OrderLifecycleApi，listener=order_ledger）");
            } catch (Throwable t) {
                LOGGER.error("[mrb] OTC 订单生命周期订阅失败（重复注册或 API 漂移）——订单事件账面停摆，"
                        + "待重启重试；容器账面不受影响", t);
            }
        } else {
            // 守卫前提实证（1.3.6 反编译）：LISTENERS 无清空面，同 JVM 二次进世界跳过重注册=正确行为
            LOGGER.debug("[mrb] OTC 订单生命周期同 JVM 已订阅，跳过重注册");
        }
        reportSelfCheck("账本", () -> ShopLedger.selfCheck(event.getServer().registryAccess()));
        reportSelfCheck("校对器", LedgerReconciler::selfCheck);
    }

    /**
     * 自检报告统一口（PASS 一行 INFO / FAIL 一行 ERROR；诊断面异常不穿事件
     * 处理器——与 registerLifecycle 同口径 Throwable 包裹，单个自检异常不中断其余自检
     * 与 ServerStarted 处理链）。
     */
    private static void reportSelfCheck(String name, Supplier<List<String>> check) {
        try {
            List<String> violations = check.get();
            if (violations.isEmpty()) {
                LOGGER.info("[mrb] {}自检 PASS（纯逻辑守卫全过）", name);
            } else {
                LOGGER.error("[mrb] {}自检 FAIL：{}", name, violations);
            }
        } catch (Throwable t) {
            LOGGER.error("[mrb] {}自检异常中断（诊断面 Throwable 兜底，不穿 ServerStarted 处理器）", name, t);
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        RuntimeState.clearRuntimeState();
    }
}
