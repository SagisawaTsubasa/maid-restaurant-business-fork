package com.icewolf.maidrestaurant.business.adapter.ledger;

import cn.breezeth.ordertocook.api.OrderLifecycleApi;
import cn.breezeth.ordertocook.block.entity.OrderMachineBlockEntity;
import com.icewolf.maidrestaurant.business.MaidRestaurantBusiness;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.OtcFaces;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.OtcStorage;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.OrderTranslator;
import com.icewolf.maidrestaurant.business.adapter.registry.ModAttachments;
import com.icewolf.maidrestaurant.business.domain.RuntimeState;
import com.icewolf.maidrestaurant.business.domain.ledger.ShopLedger;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.level.BlockEvent;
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
 *     {@code onBlockEntityChanged}，WP4 生产端钩激活）——OTC 业务方块分类/快照
 *     （OtcStorage kinds）变动即记+操作台纸捕获路②（机制 2）；通用容器路径 V5 无店归属
 *     判定源（zone【施工定】未落、V4.1 半径店界已废）不入账（死码禁令延续）；</li>
 * <li>邻居通知（{@code NeighborNotifyEvent}）——BlockState 属性容器（包装架/餐盘架
 *     无 BE，setChanged 覆盖不到）代理信号（WP4 生产端钩激活，双架 kinds only）；</li>
 * <li>订单生命周期（{@link #onOrderEvent}，OTC OrderLifecycleApi 六型订阅；五型有效
 *     +CANCELLED 死枚举防御 WARN——1.3.6 反编译实证零 emit 点）——<b>本批 live</b>，
 *     R1-fix B1：店不可达时动作挂起待补队列（在册表 5）逐拍重投；R2-fix A：出口①
 *     改记 dim=null（目标机未知）+drain 归属唯一门（宁丢不误写）。
 *     </li>
 * </ol>
 * 只翻译不决策：事件→领域门面，不藏生意判断；跨存档清理挂本类 ServerStarted/Stopped。
 *
 * <p>订单事件店解析（machineId→打单机 BE）：解析面=OtcFaces.resolveMachine 单源（六出口
 * 上报——候选集维度优先 F-7975/同维冲突弃事件防错店/isLoaded 纯查询闸 F-7977/身份漂移
 * 简形全在桥面），本类只保留 retryable 臂入队=B1 账本策略单点（R18 对拍点兑现）；
 * 自报源=RuntimeState 表 3（配对机器心跳回填，LedgerReconciler）。R1-fix B1：
 * 解析瞬态失败出口①④⑤⑥（候选空/区块未载或维度缺失/BE 不在位/身份漂移）=「入队+
 * return null」挂起待补（禁静默弃事件——弃即店家收益静默归零/客位属性无界滞留）；
 * 永久性歧义不入队（同维多候选=弃事件防错店是数据完整性决策，重投会死循环；维度键
 * 解析失败=持久损坏，心跳回填同串再败）。重投消费={@link #drainPendingOrderActions}
 * （LedgerReconciler.tickShop 心跳自报后调入），重放与活路径共用 {@link #applyOrderAction}
 * 动作执行单源（R18 禁复制动作逻辑；R2-fix 主题 C：COMPLETED/EXPIRED 撤纸兜底随动作
 * 单源=重放臂同享）。</p>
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
        // B2（F-8229）托管门兜底腿：铃单袋 COMPLETED 的唯一合法结算面=买家拆包（settle
        // 先删条目→hasEscrowEntry false→门不过→照常走完单收益化）；门过=原生完成路径
        // 抑制漏网（漂移信号必须响）——店账不动+节流 WARN（宁丢不误写：托管行留等拆包/
        // 超时扫描）。跨维撞键的他维原生 COMPLETED 事件 dim 不匹配→门不过→原生单照常结算。
        // 全态判据（T1/F-8241 R3-fix——hasEscrowEntry 含 pending）：pending 条目=买家已退，
        // COMPLETED 再入账=店账双收（isActivePackage 活动态判据把 pending 单放进门的病灶除根）
        if (event.type() == OrderLifecycleApi.Type.COMPLETED
                && PlayerOrderPayment.get(event.world().getServer()).hasEscrowEntry(
                        order.orderId(), event.world().dimension().location().toString())) {
            String gateKey = event.world().dimension().location() + "|completed-gate";
            if (RuntimeState.get().shouldLog(gateKey, event.world().getGameTime(), 1200)) {
                LOGGER.warn("[mrb] COMPLETED 事件命中铃单托管条目（原生完成路径抑制漏网信号——店账不动待拆包/超时扫描）：orderId={} dim={}",
                        order.orderId(), event.world().dimension().location());
            }
            return;
        }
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
        if (event.type() == OrderLifecycleApi.Type.PACKED) {
            // 先毁 fork 侧再走 OTC 销毁（用户裁 2026-11-26）：撤配对纸+cancel 在途——OTC
            // 原生时序天然满足（PACKED emit 在清纸槽前，TakeoutBoxBlockEntity.java:182→:185）
            OrderTranslator.withdrawForEvent(event.world(), order.machineId(), order.orderId());
            // WP5 铃单付费线接线：打包完成→托管 entry 订单期→已打包（拆包门 canUnpack 的
            // 状态前提；原生单无 entry=幂等零动作）。machineId 解析失败臂不补 markPacked=
            // 条目留 ORDER 态由超时扫描全退兜底（响面在 withdrawForEvent 节流 WARN）。
            // 事件维度门（T1/F-8245 R3-fix）：OTC orderId per-level 发号——跨维同 id 的他维
            // 原生 PACKED 事件禁翻转本维托管态（markPacked(orderId, eventDim) 维配判据）
            String eventDim = event.world().dimension().location().toString();
            PlayerOrderPayment.get(event.world().getServer()).markPacked(order.orderId(), eventDim);
            return;
        }
        if (event.type() != OrderLifecycleApi.Type.COMPLETED && event.type() != OrderLifecycleApi.Type.EXPIRED) {
            // GENERATED 无账面消费（无 machineId 不可定位店——F-8091 实证）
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
     * 撤纸兜底随动作单源（R2-fix 主题 C）：COMPLETED/EXPIRED 臂内联 withdrawForMachine
     * （原活路径 Router 直呼行删除防双调；drain 重放由此补齐撤纸第二副作用——PACKED
     * 时点纸已被撤=幂等零动作，瞬态失败臂活路径从未撤纸=补齐而非重复）。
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
                // 撤纸兜底随动作单源（COMPLETED 臂——重放臂同享，主题 C）
                OrderTranslator.withdrawForMachine((ServerLevel) machine.getLevel(), machine, orderId);
            }
            case ORDER_EXPIRED -> {
                // 属性/客位随单清账；玩家单买家退款权威=PlayerOrderPayment 托管台账超时扫描
                // （唯一退款面，防双退款——本钩不做资金动作；店账挂账退款随退款腿走）
                if (ledger.onOrderExpired(orderId)) {
                    machine.setChanged();
                }
                // 撤纸兜底随动作单源（EXPIRED 臂——重放臂同享，主题 C）
                OrderTranslator.withdrawForMachine((ServerLevel) machine.getLevel(), machine, orderId);
            }
        }
    }

    /**
     * 待补订单动作重投消费（R1-fix B1 drain 点=店机心跳自报之后，LedgerReconciler.tickShop
     * 调入——机器在载即时在册即消费）：匹配记录经 {@link #applyOrderAction} 单源重放
     * （R2-fix 主题 C：重放含撤纸——COMPLETED/EXPIRED 的 withdrawForMachine 随动作单源
     * 同享，配对纸摘除不再只属活路径），成功后出队。R2-fix A 归属唯一门（F-7975 多维同 id 真实存在）：machineId 相等且——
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
     * machineId→打单机 BE（订单生命周期路由；WP4 迁移=OtcFaces 单源直调，R18 对拍点兑现
     * ——六出口 WARN/节流/身份校验/候选选择全在 OtcFaces.resolveMachine，本方法只承载
     * R1-fix B1 账本策略：瞬态失败=入队挂起待补禁静默弃事件，永久性歧义=弃事件防错店
     * 不入队（重投死循环/再败）。入队记录 dim 两态归属（R2-fix A）：④⑤⑥=候选自身维度
     * （已知）；①=dim=null（候选集空=归属未知，等目标机心跳现身由归属唯一门消费），
     * 见 RuntimeState.PendingOrderAction。钉B-接线守本方法的入队臂行（WP4 改锚版）。
     */
    @Nullable
    private static OrderMachineBlockEntity resolveMachine(ServerLevel eventWorld, int machineId,
                                                          RuntimeState.PendingOrderActionKind kind,
                                                          String orderId, String customerName) {
        OtcFaces.MachineResolve resolved = OtcFaces.resolveMachine(eventWorld.getServer(), eventWorld, machineId);
        if (resolved.machine() != null) {
            return resolved.machine();
        }
        if (resolved.retryable()) {
            enqueuePendingOrderAction(resolved.dim(), machineId, kind, orderId, customerName);
        }
        return null;
    }

    // ============ 入口 1：通用 setChanged 钩子（mixin 调入——WP4 生产端钩激活）============

    /**
     * BlockEntitySetChangedMixin HEAD 调入（入口 1）：OTC 业务方块（OtcStorage kinds）
     * 变动即记+操作台纸捕获路②（机制 2）；通用容器路径不入账（V5 无店归属判定源——
     * zone【施工定】未落，死码禁令延续）；Throwable 兜底禁炸宿主 setChanged 链（F-7974
     * ——setChanged 可达方块 tick/区块保存链）。
     */
    public static void onBlockEntityChanged(BlockEntity be) {
        if (!(be.getLevel() instanceof ServerLevel level) || level.isClientSide) {
            return;
        }
        BlockPos pos = be.getBlockPos();
        entryGuard("set-changed", level, pos.asLong(), () -> {
            OtcStorage.ShopBlockKind kind = OtcStorage.kindOf(be.getBlockState().getBlock());
            if (kind == null) {
                return;
            }
            if (kind == OtcStorage.ShopBlockKind.COUNTERTOP) {
                // 捕获路②（机制 2）：GUI setItem→槽 setChanged→BE setChanged→本钩判在册台槽 0 纸
                // （OTC 台无 IItemHandler capability 无漏斗旁路——ImplementedInventory 纯 Container）
                entryGuard("counter-capture", level, pos.asLong(),
                        () -> OrderTranslator.captureAtCounter(level, pos));
            }
            recordBusiness(level, pos, be.getBlockState(), be, kind);
        });
    }

    // ============ 入口 2：邻居通知（BlockState 属性容器代理信号——WP4 生产端钩激活）============

    /**
     * 包装架/餐盘架无 BE（BlockState PAPERS/PLATES 属性容器，setChanged 覆盖不到）——
     * 邻居变化即记（V4.1 双架 kinds only 形态直迁；非双架 OTC 方块全走入口 1，本口双架
     * 短路=过滤面）。
     */
    @SubscribeEvent
    public static void onNeighborNotify(BlockEvent.NeighborNotifyEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.isClientSide) {
            return;
        }
        OtcStorage.ShopBlockKind kind = OtcStorage.kindOf(event.getState().getBlock());
        if (kind != OtcStorage.ShopBlockKind.SHELF && kind != OtcStorage.ShopBlockKind.PLATE_SHELF) {
            return;
        }
        entryGuard("neighbor-notify", level, event.getPos().asLong(),
                () -> recordBusiness(level, event.getPos(), event.getState(), null, kind));
    }

    /**
     * OTC 业务面记一笔（入口 1/2 共用单源）：店归属解析（OtcFaces.nearestPairedMachine
     * 过渡裁决——zone 施工定未落）→快照→入账→标脏打单机；次半早退（F-7980）；快照失败
     * 不入账不误记（F-7979 桥内节流 WARN 已响，600t 校对兜底）；Throwable 兜底（F-7974）。
     */
    private static void recordBusiness(ServerLevel level, BlockPos pos, BlockState state,
                                       @Nullable BlockEntity be, OtcStorage.ShopBlockKind kind) {
        entryGuard("record-business", level, pos.asLong(), () -> {
            if (OtcStorage.isUpperHalf(state, kind)) {
                return; // F-7980：冰箱次半不扫不记（整台由下半位单条目覆盖）
            }
            OrderMachineBlockEntity machine = OtcFaces.nearestPairedMachine(level, pos);
            if (machine == null) {
                return;
            }
            Map<String, Integer> counts = OtcStorage.snapshot(level, pos, state, be, kind);
            if (counts == null) {
                return;
            }
            ShopLedger ledger = machine.getData(ModAttachments.SHOP_LEDGER);
            if (ledger.applyItemSnapshot(pos.asLong(), kind.ledgerKey(), counts)) {
                LOGGER.info("[mrb] 容器变动即记：dim={} pos={} kind={} counts={}",
                        level.dimension().location(), pos.toShortString(), kind.ledgerKey(), counts);
                machine.setChanged();
            }
        });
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
        reportSelfCheck("补货卡接线", LedgerEventRouter::restockMixinEvidence);
        reportSelfCheck("画区接线", LedgerEventRouter::zoneSelectionMixinEvidence);
        reportSelfCheck("厨师完工让位接线", LedgerEventRouter::cookStepYieldMixinEvidence);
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

    /**
     * 补货卡接线 apply 证据线（055 批 A-2 观测面——v5-inject-055 R1/[1]+[4] 收口；R1-fix
     * runServer 实证降级=合并方法反射扫描腿撤除：ModLauncher dev 环境下 mixin 合并成员对
     * getDeclaredMethods 不可见〔2026-12-04 04:13:22 同秒 Mixing RestockOrderProcessorMixin
     * 行在+两条 @Inject 处理器预检无 InvalidInjectionException+扫描不见=误红实证，判断书
     * 「反射断言」机制假设不成立〕，apply 证据=本腿强制类加载（14/14 的成因）+runServer
     * MIXIN-APPLIED 14/14 日志面双锚）：ServerStarted 时机强制类加载 mixin 目标类
     * RestockOrderProcessor（目标类静态初始化=INSTANCE+常量+空 ConcurrentHashMap 零副作用
     * 实证 0.5.5 树 :29-36，强制加载生产零行为变化；空闲服懒加载不 apply=原 runServer 门
     * 盲区根因，加载目标类=触发 apply 的正道，非 R7 禁的 mixin 配置包内类引用）。加载失败
     * =violation 走 reportSelfCheck FAIL ERROR 行（错误必须响）。残余照旧（真机清单）：
     * process 被真补货卡触达的行为面不在本证据线内。
     */
    private static List<String> restockMixinEvidence() {
        List<String> violations = new ArrayList<>();
        try {
            Class.forName("com.mastermarisa.maid_restaurant.core.order.RestockOrderProcessor");
        } catch (Throwable t) {
            violations.add("RestockOrderProcessor 强制类加载失败：" + t);
        }
        return violations;
    }

    /**
     * 画区接线 apply 证据线（R1-fix T5 5a——v5-inject-055c R1/[1] 残余证据缺口补实证，
     * 裁点一裁定降 P2 与 F-9307 前例同族同档）：C-1 写侧 mixin 宿主=ZoneSelectionHandler
     * 此前无强制加载线，空闲服冒烟期类不加载→force 腿 apply 零证据〔runserver_c2_verdict
     * .txt:5 force=False 同病灶=F-9307 前例 A-2 同性质〕；照 restockMixinEvidence 一比一
     * 平行 runner（一个 runner 两种职责 FAIL 归因不清=判断书否弃项）：ServerStarted 时机
     * 强制类加载宿主类→mixin apply→「Mixing ZoneSelectionSlotForceMixin into
     * ZoneSelectionHandler」落日志=runServer 门对 force 腿从真空变实证，T3 finish-TAIL
     * 第二注入器同宿主类同批覆盖。目标类静态初始化=私有常量 MAX_CORNER_DISTANCE_SQR+
     * 私有构造零副作用实证（0.5.5 树 ZoneSelectionHandler :20-26，与 restockMixinEvidence
     * 对 RestockOrderProcessor :29-36 的同款论证同形；非 R7 禁的 mixin 配置包内类引用——
     * :466 注释先例同口径）。加载失败=violation 走 reportSelfCheck FAIL ERROR 行（错误
     * 必须响）。残余照旧（真机清单）：finish 被真画区触达的行为面不在本证据线内。
     */
    private static List<String> zoneSelectionMixinEvidence() {
        List<String> violations = new ArrayList<>();
        try {
            Class.forName("com.mastermarisa.maid_restaurant.item.ZoneSelectionHandler");
        } catch (Throwable t) {
            violations.add("ZoneSelectionHandler 强制类加载失败：" + t);
        }
        return violations;
    }

    /**
     * 厨师完工让位接线 apply 证据线（055d 批 A——runServer 17/17 门首跑实证同型缺口：
     * ChefCookStepYieldMixin 零 Mixing 痕迹〔16/17——宿主 MaidExecuteCookStepTask=女仆
     * 做菜行为类，idle 服懒加载不类加载→mixin 不 apply，与 055 主册 R1 [1] P2
     * RestockOrderProcessorMixin 前科同型〕；照 zoneSelectionMixinEvidence 一比一平行
     * runner——一个 runner 两种职责 FAIL 归因不清=判断书否弃项保持）：ServerStarted 时机
     * 强制类加载宿主类→mixin apply→「Mixing ChefCookStepYieldMixin into
     * MaidExecuteCookStepTask」落日志=runServer 门对让位腿从真空变实证。目标类静态初始化=
     * 私有常量 DEFAULT_INTERVAL 零副作用实证（0.5.5 树 MaidExecuteCookStepTask :27——
     * 编译期常量无静态块无注册面，与 restockMixinEvidence 对 RestockOrderProcessor
     * :29-36 / zoneSelectionMixinEvidence 对 ZoneSelectionHandler :20-26 同款论证同形；
     * 非本仓 mixin 配置包内类引用——:466/:491 注释先例同口径）。加载失败=violation 走
     * reportSelfCheck FAIL ERROR 行（错误必须响）。残余照旧（真机清单）：stop 被真做菜
     * 收尾触达的行为面不在本证据线内；钉055-APPLY-EVIDENCE 锚零随动（T5 画区腿同先例——
     * 本腿宣称面=类加载在位 R21①，apply 面由 runServer distinct Mixing 17/17 日志行承担）。
     */
    private static List<String> cookStepYieldMixinEvidence() {
        List<String> violations = new ArrayList<>();
        try {
            Class.forName("com.mastermarisa.maid_restaurant.maid.behavior.chef.MaidExecuteCookStepTask");
        } catch (Throwable t) {
            violations.add("MaidExecuteCookStepTask 强制类加载失败：" + t);
        }
        return violations;
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        RuntimeState.clearRuntimeState();
    }
}
