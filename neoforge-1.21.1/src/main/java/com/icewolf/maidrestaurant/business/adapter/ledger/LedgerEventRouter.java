package com.icewolf.maidrestaurant.business.adapter.ledger;

import cn.breezeth.ordertocook.api.OrderLifecycleApi;
import cn.breezeth.ordertocook.block.entity.OrderMachineBlockEntity;
import com.icewolf.maidrestaurant.business.MaidRestaurantBusiness;
import com.icewolf.maidrestaurant.business.adapter.registry.ModAttachments;
import com.icewolf.maidrestaurant.business.domain.RuntimeState;
import com.icewolf.maidrestaurant.business.domain.ledger.ShopLedger;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
 *     +CANCELLED 死枚举防御 WARN——1.3.6 反编译实证零 emit 点）——<b>本批 live</b>，
 *     R1-fix B1：店不可达时动作挂起待补队列（在册表 5）逐拍重投；R2-fix A：出口①
 *     改记 dim=null（目标机未知）+drain 归属唯一门（宁丢不误写）。
 *     </li>
 * </ol>
 * 只翻译不决策：事件→领域门面，不藏生意判断；跨存档清理挂本类 ServerStarted/Stopped。
 *
 * <p>订单事件店解析（machineId→打单机 BE）：V4.1 OtcBridge.machineById 逻辑内联
 * （候选集维度优先 F-7975/同维冲突弃事件防错店/isLoaded 纯查询闸 F-7977/身份漂移
 * 简形），自报源=RuntimeState 表 3（配对机器心跳回填，LedgerReconciler）。R1-fix B1：
 * 解析瞬态失败出口①④⑤⑥（候选空/区块未载或维度缺失/BE 不在位/身份漂移）=「入队+
 * return null」挂起待补（禁静默弃事件——弃即店家收益静默归零/客位属性无界滞留）；
 * 永久性歧义不入队（同维多候选=弃事件防错店是数据完整性决策，重投会死循环；维度键
 * 解析失败=持久损坏，心跳回填同串再败）。重投消费={@link #drainPendingOrderActions}
 * （LedgerReconciler.tickShop 心跳自报后调入），重放与活路径共用 {@link #applyOrderAction}
 * 动作执行单源（R18 禁复制动作逻辑）。shortcut: WP4 OtcFaces（「按机器编号找 OTC 方块
 * 实体」结构树归属）迁移时本面改调 OtcFaces 单源，本类内联体删除（R18 对拍点）。</p>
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
     * 本拍跳过后 600t 校对兜底。public=adapter 内共享护栏面（mixin/reconciler/
     * PlayerOrderPayment 超时扫描三消费点同口径）。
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

    // ============ 入口 3：订单生命周期（本批 live；R1-fix B1 待补重投）============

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
                OrderMachineBlockEntity machine = resolveMachine(event.world(), order.machineId(),
                        RuntimeState.PendingOrderActionKind.GUEST_ARRIVE, order.orderId(), order.customerName());
                if (machine == null) {
                    return;
                }
                applyOrderAction(machine, RuntimeState.PendingOrderActionKind.GUEST_ARRIVE,
                        order.orderId(), order.customerName(), event.world().getGameTime());
            }
            return;
        }
        if (event.type() != OrderLifecycleApi.Type.COMPLETED && event.type() != OrderLifecycleApi.Type.EXPIRED) {
            // GENERATED/PACKED 无账面消费（GENERATED 无 machineId 不可定位店——F-8091 实证；
            // PACKED 锚=翻译记录清理，随 WP4 OrderLifecycleBridge 消费面落位）
            return;
        }
        // OTC Type→domain 动作种映射（账房禁碰 OTC 依赖——domain 队列元素只认自有枚举）
        RuntimeState.PendingOrderActionKind kind = event.type() == OrderLifecycleApi.Type.COMPLETED
                ? RuntimeState.PendingOrderActionKind.ORDER_COMPLETED
                : RuntimeState.PendingOrderActionKind.ORDER_EXPIRED;
        OrderMachineBlockEntity machine = resolveMachine(event.world(), order.machineId(), kind,
                order.orderId(), null);
        if (machine == null) {
            return;
        }
        applyOrderAction(machine, kind, order.orderId(), null, event.world().getGameTime());
    }

    /**
     * 订单账面动作执行单源（R1-fix B1；R18——活路径 handleOrderEvent 与待补队列 drain
     * 重放都只经此执行，禁复制动作逻辑）：GUEST_ARRIVE=客位入账；ORDER_COMPLETED=完单
     * （F-7988 双结算节流 WARN+setChanged 条件面随动作单源）；ORDER_EXPIRED=属性/客位
     * 随单清账。幂等性由既有账面闸保证（settle 先查 settled=F-7987 判序/arrive 幂等
     * put/depart 幂等 remove）——重放安全，重复 emit 不另建去重结构（非必要不增加）。
     */
    private static void applyOrderAction(OrderMachineBlockEntity machine, RuntimeState.PendingOrderActionKind kind,
                                         String orderId, String customerName, long nowGameTime) {
        ShopLedger ledger = machine.getData(ModAttachments.SHOP_LEDGER);
        switch (kind) {
            case GUEST_ARRIVE -> {
                ledger.guestArrive(orderId, customerName);
                machine.setChanged();
            }
            case ORDER_COMPLETED -> {
                ShopLedger.OrderCompletion completion = ledger.onOrderCompleted(orderId);
                if (completion.result() == ShopLedger.OrderResult.DOUBLE_SETTLE_REJECTED) {
                    // F-7988 节流键去 orderId（键=机器自维+pos+|double-settle——throttleAt 无淘汰面，
                    // orderId 入键则系统性重复 emit 场景随订单数线性无界增长；orderId 只进消息体自证）
                    String key = RuntimeState.shopKey(machine.getLevel().dimension().location().toString(),
                            machine.getBlockPos().asLong()) + "|double-settle";
                    if (RuntimeState.get().shouldLog(key, nowGameTime, 1200)) {
                        LOGGER.warn("[mrb] 同单双结算拒（OTC 重复 emit 信号）：orderId={} machineId={}",
                                orderId, machine.getMachineId());
                    }
                }
                if (completion.result() == ShopLedger.OrderResult.SETTLED
                        || completion.result() == ShopLedger.OrderResult.CLEANED_ONLY
                        || (completion.result() == ShopLedger.OrderResult.DOUBLE_SETTLE_REJECTED && completion.cleaned())) {
                    // F-7985：DOUBLE 且 cleaned=清账已发生，补标脏防区块卸载不落盘的复活型脏数据
                    machine.setChanged();
                }
            }
            case ORDER_EXPIRED -> {
                // 属性/客位随单清账；玩家单买家退款权威=PlayerOrderPayment 托管台账超时扫描
                // （唯一退款面，防双退款——本钩不做资金动作；店账挂账退款随退款腿走）
                if (ledger.onOrderExpired(orderId)) {
                    machine.setChanged();
                }
            }
        }
    }

    /**
     * 待补订单动作重投消费（R1-fix B1 drain 点=店机心跳自报之后，LedgerReconciler.tickShop
     * 调入——机器在载即时在册即消费）：匹配记录经 {@link #applyOrderAction} 单源重放，
     * 成功后出队。R2-fix A 归属唯一门（F-7975 多维同 id 真实存在）：machineId 相等且——
     * 记录维已知→本机维相同且同维候选唯一；记录维 null（出口①目标机未知）→该 id 全局
     * 候选唯一——才消费；归属歧义记录留队（宁丢不误写，滞留至容量淘汰 WARN 在位），dim
     * 不匹配的记录留给其目标机器自己的心跳消费。R3-fix 归属证据力降级（R21 宣称面）：
     * null 记录「候选总数==1」=唯一候选=<b>必要非充分归属证据，非目标归属证明</b>——
     * 真目标机未在册而异维同 id 机先醒的竞争窗内会误领取并删记录（残余在案：真店失重放/
     * GUEST_ARRIVE 幽灵客位；观测面=消费时 drain-null-owner 节流 WARN；复评挂点 WP4
     * OtcFaces 归属迁移），歧义留队禁误写语义不变。R2-fix B 逐条隔离：单条重放异常毒记录
     * 留队待下拍重试（单条重试而非整循环重试——节流 ERROR 留痕，1200t），异常不再逸出
     * tickShop。计数面 R3-fix：候选按 id 惰性 memo（复用 machinesWithId 单源，每 distinct
     * id 一次全表枚举——逐记录直调的 O(队列×机器) 病灶除根，判据语义零变化）。
     */
    public static void drainPendingOrderActions(OrderMachineBlockEntity machine, long nowGameTime) {
        String shopDim = machine.getLevel() != null
                ? machine.getLevel().dimension().location().toString()
                : "";
        int shopMachineId = machine.getMachineId();
        Map<Integer, int[]> countsById = new HashMap<>(); // R3-fix：按 id 惰性 memo（方法局部——非字段非 static；drain 期间 machines 表不变=等价前提）
        for (RuntimeState.PendingOrderAction record : RuntimeState.get().pendingOrderActionsSnapshot()) {
            int[] counts = countsById.computeIfAbsent(record.machineId(), id -> {
                List<RuntimeState.MachineRef> cs = RuntimeState.get().machinesWithId(id);
                int sameDim = 0;
                for (RuntimeState.MachineRef candidate : cs) {
                    if (candidate.dimension().equals(shopDim)) {
                        sameDim++;
                    }
                }
                return new int[]{cs.size(), sameDim};
            });
            if (!matchesDrain(record.dim(), shopDim, record.machineId(), shopMachineId,
                    counts[0], counts[1])) {
                continue;
            }
            if (record.dim() == null) {
                // R3-fix 主题一：null 记录消费节流 WARN（全局唯一=唯一候选非目标归属证明——
                // 竞争窗误领取取证面；节流键去 orderId 防 throttleAt 无淘汰面线性增长，
                // F-7988 节流键判先例；插在 try 外=毒记录异常时领取事实已留痕）
                String key = RuntimeState.shopKey(shopDim, machine.getBlockPos().asLong()) + "|drain-null-owner";
                if (RuntimeState.get().shouldLog(key, nowGameTime, 1200)) {
                    LOGGER.warn("[mrb] 待补订单动作 null 记录消费（全局唯一=唯一候选，非目标归属证明——竞争窗误领取观测）：kind={} orderId={} machineId={} 消费机 dim={}",
                            record.kind(), record.orderId(), record.machineId(), shopDim);
                }
            }
            try {
                applyOrderAction(machine, record.kind(), record.orderId(), record.customerName(), nowGameTime);
            } catch (Throwable poison) {
                // R2-fix B 逐条隔离：毒记录留队重试（节流键去 orderId 防 throttleAt 无淘汰面
                // 线性增长——orderId 只进消息体自证，F-7988 节流键判先例）
                String key = RuntimeState.shopKey(shopDim, machine.getBlockPos().asLong()) + "|drain-poison";
                if (RuntimeState.get().shouldLog(key, nowGameTime, 1200)) {
                    LOGGER.error("[mrb] 待补订单动作重放异常（毒记录留队待下拍重试）：kind={} orderId={} machineId={}",
                            record.kind(), record.orderId(), record.machineId(), poison);
                }
                continue;
            }
            RuntimeState.get().removePendingOrderAction(record);
        }
    }

    /**
     * 重投消费匹配（B1 钱面正确性硬判据的单点实现——headless 行为钉钉B2 矩阵消费；
     * R2-fix A 归属唯一门）：已知维=同维且同维候选唯一；null=全局候选唯一——唯一候选=
     * 必要非充分归属证据，非目标归属证明（竞争窗残余见 drain javadoc，观测面=消费
     * WARN；R3-fix 降级）。两计数由 drain 按 id memo 经 machinesWithId 单源实测传入
     * ——纯函数保钉面直调（R1-fix 拍板形态延续）。
     */
    static boolean matchesDrain(String recordDim, String shopDim, int recordMachineId, int shopMachineId,
                                int candidatesForId, int sameDimCandidates) {
        if (recordMachineId != shopMachineId) {
            return false;
        }
        if (recordDim == null) {
            return candidatesForId == 1;
        }
        return recordDim.equals(shopDim) && sameDimCandidates == 1;
    }

    /**
     * 待补订单动作入队（B1：店不可达=挂起待补禁静默放弃；≤0 拒收与容量淘汰最老+WARN
     * 均在 RuntimeState 单点）。
     */
    private static void enqueuePendingOrderAction(String dim, int machineId,
                                                  RuntimeState.PendingOrderActionKind kind,
                                                  String orderId, String customerName) {
        RuntimeState.get().enqueuePendingOrderAction(
                new RuntimeState.PendingOrderAction(machineId, dim, kind, orderId, customerName));
    }

    /**
     * machineId→打单机 BE（订单生命周期路由；V4.1 OtcBridge.machineById 内联形态）：
     * 候选集维度优先（F-7975：machineId 按 OTC MachineRankingState per-level 分配，
     * 多维同 id 并存真实存在——事件维候选优先，无事件维候选回退其余维度，同维多候选=
     * 冲突弃事件禁错店入账）；isLoaded 纯查询闸（F-7977：未加载区块 getBlockEntity 会
     * 同步加载）；解析成功后校验 getMachineId 一致（同位换新机的身份漂移按失踪处理并删
     * 陈旧自报——心跳回填自愈）。机器不在载时其账本附件同样不可写——节流 WARN 后弃事件。
     *
     * <p>R1-fix B1：瞬态失败出口①（候选空）④（区块未载/维度缺失）⑤（BE 不在位）
     * ⑥（身份漂移）=「入队+return null」挂起待补（禁静默弃事件——心跳回填后由
     * drainPendingOrderActions 重投消费）；永久性歧义出口②（同维多候选）③（维度键
     * 解析失败）不入队（重投会死循环/再败，弃事件防错店=数据完整性决策，WARN 在位）。
     * 入队记录 dim=目标机器维度，两态归属（R2-fix A）：④⑤⑥=候选自身维度（已知）；
     * ①=dim=null（候选集空=归属未知——事件维≠目标维的伪归因已废，等目标机心跳现身由
     * 归属唯一门消费），见 RuntimeState.PendingOrderAction。</p>
     */
    @Nullable
    private static OrderMachineBlockEntity resolveMachine(ServerLevel eventWorld, int machineId,
                                                          RuntimeState.PendingOrderActionKind kind,
                                                          String orderId, String customerName) {
        String eventDimension = eventWorld.dimension().location().toString();
        List<RuntimeState.MachineRef> candidates = RuntimeState.get().machinesWithId(machineId);
        if (candidates.isEmpty()) {
            String key = RuntimeState.shopKey(eventDimension, machineId) + "|machine-unresolved";
            if (RuntimeState.get().shouldLog(key, eventWorld.getGameTime(), 1200)) {
                LOGGER.warn("[mrb] 订单事件打单机解析失败（未自报在册=不在载，或 machineId={} 无效）", machineId);
            }
            enqueuePendingOrderAction(null, machineId, kind, orderId, customerName);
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
            enqueuePendingOrderAction(ref.dimension(), machineId, kind, orderId, customerName);
            return null;
        }
        if (!(machineLevel.getBlockEntity(machinePos) instanceof OrderMachineBlockEntity machine)) {
            RuntimeState.get().removeMachine(ref.dimension(), ref.posLong());
            String key = RuntimeState.shopKey(ref.dimension(), ref.posLong()) + "|machine-missing";
            if (RuntimeState.get().shouldLog(key, eventWorld.getGameTime(), 1200)) {
                LOGGER.warn("[mrb] 订单事件打单机 BE 不在位，删陈旧自报待心跳回填：cause=block-changed machineId={} dim={} posLong={}",
                        machineId, ref.dimension(), ref.posLong());
            }
            enqueuePendingOrderAction(ref.dimension(), machineId, kind, orderId, customerName);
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
            enqueuePendingOrderAction(ref.dimension(), machineId, kind, orderId, customerName);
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
