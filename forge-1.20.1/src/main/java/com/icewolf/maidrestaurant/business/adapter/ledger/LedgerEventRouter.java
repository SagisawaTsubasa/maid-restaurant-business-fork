package com.icewolf.maidrestaurant.business.adapter.ledger;

import cn.breezeth.ordertocook.api.OrderLifecycleApi;
import cn.breezeth.ordertocook.block.entity.OrderMachineBlockEntity;
import com.icewolf.maidrestaurant.business.MaidRestaurantBusiness;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.OtcFaces;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.OtcStorage;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.OrderTranslator;
import com.icewolf.maidrestaurant.business.adapter.registry.ShopCapabilities;
import com.icewolf.maidrestaurant.business.domain.RuntimeState;
import com.icewolf.maidrestaurant.business.domain.ledger.ShopLedger;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 账本事件接入翻译中枢——三入口（机制 8 wiki 0.5.4「事件即记双轨」；V4.1 直迁形态）：
 * <ol>
 * <li>通用 BlockEntity.setChanged 钩子（{@code BlockEntitySetChangedMixin} 调入
 *     {@code onBlockEntityChanged}，<b>WP4 生产端钩激活</b>）——OTC 业务方块分类/快照
 *     （OtcStorage kinds）变动即记+操作台纸捕获路②（机制 2）；通用容器路径 V5 无店归属
 *     判定源（zone【施工定】未落、V4.1 半径店界已废）不入账（死码禁令延续）；</li>
 * <li>邻居通知（{@code NeighborNotifyEvent}）——BlockState 属性容器（包装架/餐盘架
 *     无 BE，setChanged 覆盖不到）代理信号（<b>WP4 生产端钩激活</b>，双架 kinds only）；</li>
 * <li>订单生命周期（{@link #onOrderEvent}，OTC OrderLifecycleApi 六型订阅；五型有效
 *     +CANCELLED 死枚举防御 WARN——1.3.6 反编译实证零 emit 点）——<b>本批 live</b>，
 *     R1-fix B1：店不可达时动作挂起待补队列（在册表 5）逐拍重投；R2-fix A：出口①
 *     改记 dim=null（目标机未知）+drain 归属唯一门（宁丢不误写）。
 *     </li>
 * </ol>
 * 只翻译不决策：事件→领域门面，不藏生意判断；跨存档清理挂本类 ServerStarted/Stopped。
 *
 * <p>R10 对拍换形登记（Forge 1.20.1，本批）：①事件总线=@Mod.EventBusSubscriber(bus=FORGE)
 * 注解形态（Neo @EventBusSubscriber 换形，javafmllanguage javap 实证）；②店账取面=
 * {@code ShopCapabilities.ledgerOf(machine)}（Neo getData 附件恒有 vs Forge capability
 * 事件时序可缺——缺席=IllegalStateException 抛入毒记录隔离面，响性不丢动作）；
 * ③{@code ShopLedger.selfCheck()} 无 provider 参（1.20.1 INBTSerializable 签名）；
 * ④ResourceLocation 双线 API 形态（1.20.1 公开构造器 vs 1.21.1 静态工厂）。</p>
 *
 * <p>订单事件店解析（machineId→打单机 BE）：V4.1 OtcBridge.machineById 逻辑内联
 * （候选集维度优先 F-7975/同维冲突弃事件防错店/isLoaded 纯查询闸 F-7977/身份漂移
 * 简形），自报源=RuntimeState 表 3（配对机器心跳回填，LedgerReconciler）。R1-fix B1：
 * 解析瞬态失败出口①④⑤⑥（候选空/区块未载或维度缺失/BE 不在位/身份漂移）=「入队+
 * return null」挂起待补（禁静默弃事件——弃即店家收益静默归零/客位属性无界滞留）；
 * 永久性歧义不入队（同维多候选=弃事件防错店是数据完整性决策，重投会死循环；维度键
 * 解析失败=持久损坏，心跳回填同串再败）。重投消费={@link #drainPendingOrderActions}
 * （LedgerReconciler.tickShop 心跳自报后调入），重放与活路径共用 {@link #applyOrderAction}
 * 动作执行单源（R18 禁复制动作逻辑）。WP4 OtcFaces 迁移已落位：解析面=OtcFaces 单源
 * （六出口 WARN/节流/身份校验收桥），本类只留 retryable 臂入队=B1 账本策略单点（R18
 * 对拍点兑现）。</p>
 */
@Mod.EventBusSubscriber(modid = MaidRestaurantBusiness.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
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
     * 本拍跳过——校对兜底仅覆盖物品账（订单三表不在校对宇宙），订单动作失败已入待补
     * 队列重试（R2-fixb 主题三文案如实化：判据=不得宣称订单三表在校对兜底宇宙内）。
     * public=adapter 内共享护栏面（mixin/reconciler/
     * PlayerOrderPayment 超时扫描三消费点同口径）。
     */
    public static void entryGuard(String entry, ServerLevel level, long posOrId, Runnable body) {
        try {
            body.run();
        } catch (Throwable t) {
            String key = RuntimeState.shopKey(level.dimension().location().toString(), posOrId)
                    + "|entry-guard|" + entry;
            if (RuntimeState.get().shouldLog(key, level.getGameTime(), 1200)) {
            // F-9092（WP3 R2 P3 挂账清偿，R26 文案按消费点分句）：本护栏为全入口共用面——
            // 原文案「订单动作已入待补队列重试」只对 applyOrderAction 内层 try 失败成立
            // （那类异常已在内层入队不达此处）；逃逸到本护栏的异常（含订单动作内层入队本身
            // 失败/撤纸/记账面）未经重投，文案如实化=只宣称隔离与各路径既有兜底归属
            LOGGER.error("[mrb] 账本入口异常拦截（本拍跳过，禁沿宿主链上抛；物品账走校对兜底纠偏，"
                    + "订单动作失败由内层 try 入待补队列/撤纸锚兜底——本护栏只隔离不重投）：entry={} dim={} pos/machineId={}",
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
                try {
                    applyOrderAction(machine, RuntimeState.PendingOrderActionKind.GUEST_ARRIVE,
                            order.orderId(), order.customerName(), event.world().getGameTime());
                } catch (Throwable t) {
                    // R2-fixb 主题三：活路径动作执行失败入待补队列（OTC emit 单次性=不入队
                    // 即永久丢失，B1 纪律对「执行失败」同适用）；重放安全前提=applyOrderAction
                    // 既有幂等闸；节流键去 orderId（F-7988 节流键纪律——orderId 只进消息体自证）
                    enqueuePendingOrderAction(machine.getLevel().dimension().location().toString(), order.machineId(),
                            RuntimeState.PendingOrderActionKind.GUEST_ARRIVE, order.orderId(), order.customerName());
                    String failKey = RuntimeState.shopKey(machine.getLevel().dimension().location().toString(), order.machineId())
                            + "|order-action-apply-fail";
                    if (RuntimeState.get().shouldLog(failKey, event.world().getGameTime(), 1200)) {
                        LOGGER.error("[mrb] 订单动作执行失败（已入待补队列重投）：kind={} orderId={} machineId={}",
                                RuntimeState.PendingOrderActionKind.GUEST_ARRIVE, order.orderId(), order.machineId(), t);
                    }
                }
            }
            return;
        }
        if (event.type() == OrderLifecycleApi.Type.PACKED) {
            // 先毁 fork 侧再走 OTC 销毁（用户裁 2026-11-26）：撤配对纸+cancel 在途——OTC
            // 原生时序天然满足（PACKED emit 在清纸槽前，1.3.6 反编译 TakeoutBoxBlockEntity
            // :182→:185/:336→:339 实证）
            OrderTranslator.withdrawForEvent(event.world(), order.machineId(), order.orderId());
            // WP5 铃单（乙）接线：托管台账打包标记（ORDER→PACKED——半退语义与拆包门 canUnpack
            // 的状态前提；幂等=markPacked 只在 STATE_ORDER 臂迁移，重复 emit/堂食单无条目
            // =零动作零标脏；WP6 送包裹腿的失败半退以本标记为分界）
            if (event.world().getServer() != null) {
                PlayerOrderPayment.get(event.world().getServer()).markPacked(order.orderId());
            }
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
        try {
            applyOrderAction(machine, kind, order.orderId(), null, event.world().getGameTime());
        } catch (Throwable t) {
            // R2-fixb 主题三：同 ACCEPTED 臂——执行失败入队+节流 ERROR（键去 orderId，带堆栈）
            enqueuePendingOrderAction(machine.getLevel().dimension().location().toString(), order.machineId(),
                    kind, order.orderId(), null);
            String failKey = RuntimeState.shopKey(machine.getLevel().dimension().location().toString(), order.machineId())
                    + "|order-action-apply-fail";
            if (RuntimeState.get().shouldLog(failKey, event.world().getGameTime(), 1200)) {
                LOGGER.error("[mrb] 订单动作执行失败（已入待补队列重投）：kind={} orderId={} machineId={}",
                        kind, order.orderId(), order.machineId(), t);
            }
        }
        // 撤纸兜底（机制 2 清理锚：COMPLETED/EXPIRED——PACKED 主锚在上方独立臂；账本动作
        // 失败已入待补队列与撤纸无关）
        OrderTranslator.withdrawForMachine(event.world(), machine, order.orderId());
    }

    /**
     * 订单账面动作执行单源（R1-fix B1；R18——活路径 handleOrderEvent 与待补队列 drain
     * 重放都只经此执行，禁复制动作逻辑）：GUEST_ARRIVE=客位入账；ORDER_COMPLETED=完单
     * （托管 pending 互斥闸前置——R2-fixb 主题二 isRefundPending peek 拒结：买家已退款
     * 则收益永不该结算，拒结记录照常消费=终局拒；F-7988 双结算节流 WARN+setChanged
     * 条件面随动作单源）；ORDER_EXPIRED=属性/客位随单清账。幂等性由既有账面闸保证
     * （settle 先查 settled=F-7987 判序/arrive 幂等 put/depart 幂等 remove）——重放安全，
     * 重复 emit 不另建去重结构（非必要不增加）。执行异常恢复：活路径两调用点 try/catch
     * 入待补队列（R2-fixb 主题三），本单源内不入队（同时服务 drain 重放——单源内入队=
     * drain 失败记录自我复制）。
     */
    private static void applyOrderAction(OrderMachineBlockEntity machine, RuntimeState.PendingOrderActionKind kind,
                                         String orderId, String customerName, long nowGameTime) {
        ShopLedger ledger = ShopCapabilities.ledgerOf(machine);
        if (ledger == null) {
            // D5 换形臂（Forge capability；Neo getData 恒有 vs Forge 事件时序可缺——响性面）：
            // 载体缺席=挂账动作不可执行——抛入既有毒记录隔离面（drain 留队重试/活路径
            // entryGuard 节流 ERROR），禁静默弃动作
            throw new IllegalStateException("shop ledger capability absent on order machine: "
                    + machine.getBlockPos());
        }
        switch (kind) {
            case GUEST_ARRIVE -> {
                ledger.guestArrive(orderId, customerName);
                machine.setChanged();
            }
            case ORDER_COMPLETED -> {
                // R2-fixb 主题二：托管退款 pending 互斥闸（peek 拒结；备选 B「完成路径统一收敛
                // settle 单点」已弃——会把托管条目生命周期从拆包确认提前到完单，与 settle
                // 双口幂等布防契约冲突）。买家已退款（条目 pending 态）时收益永不该结算：
                // 拒结不结算不标脏，挂账行与托管条目双保留（退款联动腿=R1-fix B2 重试面，
                // 其检测绊线=R2-fixb 主题四 ERROR）；终局拒非瞬态——drain 重放记录照常消费
                // （毒记录隔离面只防瞬态，pending 永不可逆留队反成永久毒记录）。
                // level 非 ServerLevel 技术异态并入同臂以 cause 区分留 WARN（resolveMachine
                // 已保证 isLoaded，本臂实际不可达=防御深度）。
                if (!(machine.getLevel() instanceof ServerLevel paymentLevel)) {
                    LOGGER.warn("[mrb] 完单结算前机位维度异态（非 ServerLevel，按拒结处理）：orderId={} machineId={}",
                            orderId, machine.getMachineId());
                    return;
                }
                if (PlayerOrderPayment.get(paymentLevel.getServer()).isRefundPending(orderId)) {
                    String key = RuntimeState.shopKey(paymentLevel.dimension().location().toString(),
                            machine.getBlockPos().asLong()) + "|refund-pending-reject";
                    if (RuntimeState.get().shouldLog(key, nowGameTime, 1200)) {
                        LOGGER.warn("[mrb] 完单结算拒：托管退款 pending 中（买家已退款，收益不结算）"
                                + "：orderId={} machineId={}", orderId, machine.getMachineId());
                    }
                    return;
                }
                // WP5-R1 T2：完单终态化托管条目（peek 闸后=退款 pending 拒结臂不销条目，
                // 生命周期原样；onOrderCompleted 前=店账结算失败入待补队列时条目已终态化，
                // drain 重放窗内不存在「已完单条目又过期退款」窗——宁丢不误写，方向保守）。
                // 对 WP3 R2-fixb 主题二拍板=部分取代（托管条目生命周期实质归完单；settle 与
                // 钉E6 字面零触碰）——依据=综合判断书-WP5-R1 §3 T2；WP6 拆包确认腿对原生链
                // 铃单幂等空转（防御深度定位，settle javadoc 契约不动）。
                PlayerOrderPayment.get(paymentLevel.getServer()).markCompleted(orderId);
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
                // （唯一退款面，防双退款——本钩不做资金动作；店账挂账退款随退款腿走；
                // WP4' 心跳对账终态臂同走 PlayerOrderPayment.reportDeliveryFailure 本面=双入口幂等）
                if (ledger.onOrderExpired(orderId)) {
                    machine.setChanged();
                }
            }
        }
    }

    /**
     * 待补订单动作重投消费（R1-fix B1 drain 点=店机心跳自报之后，LedgerReconciler.tickShop
     * 调入——机器在载即时在册即消费）：匹配记录经 {@link #applyOrderAction} 单源重放，
     * 成功后出队。R2-fix A 归属唯一门（钱面正确性硬判据，F-7975 多维同 id 真实存在）：
     * machineId 相等且——记录维已知→本机维相同且同维候选唯一；记录维 null（出口①目标机
     * 未知）→该 id 全局唯一（候选总数==1=唯一在册的同 id 机就是本机）——才消费；归属歧义
     * 记录留队（宁丢不误写，滞留至容量淘汰 WARN 在位），dim 不匹配的记录留给其目标机器
     * 自己的心跳消费。R2-fix B 逐条隔离：单条重放异常毒记录留队待下拍重试（单条重试而非
     * 整循环重试——节流 ERROR 留痕，1200t），异常不再逸出 tickShop。
     */
    public static void drainPendingOrderActions(OrderMachineBlockEntity machine, long nowGameTime) {
        String shopDim = machine.getLevel() != null
                ? machine.getLevel().dimension().location().toString()
                : "";
        int shopMachineId = machine.getMachineId();
        for (RuntimeState.PendingOrderAction record : RuntimeState.get().pendingOrderActionsSnapshot()) {
            List<RuntimeState.MachineRef> candidatesForId = RuntimeState.get().machinesWithId(record.machineId());
            int sameDimCandidates = 0;
            for (RuntimeState.MachineRef candidate : candidatesForId) {
                if (candidate.dimension().equals(shopDim)) {
                    sameDimCandidates++;
                }
            }
            if (!matchesDrain(record.dim(), shopDim, record.machineId(), shopMachineId,
                    candidatesForId.size(), sameDimCandidates)) {
                continue;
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
     * R2-fix A 归属唯一门）：已知维=同维且同维候选唯一；null=全局候选唯一（该 id 只此
     * 一台在册=唯一在册的同 id 机就是本机）。两计数由 drain 每记录经 machinesWithId 实测
     * 传入——纯函数保钉面直调（R1-fix 拍板形态延续）。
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
     * R1-fix B1 账本策略：瞬态失败=入队挂起待补禁静默弃事件（心跳回填后由
     * drainPendingOrderActions 重投消费），永久性歧义=弃事件防错店不入队（重投会死循环/
     * 再败）。入队记录 dim 两态归属（R2-fix A）：④⑤⑥=候选自身维度（已知）；①=dim=null
     * （候选集空=归属未知，等目标机心跳现身由归属唯一门消费），见 RuntimeState.
     * PendingOrderAction。钉B-接线守本方法的入队臂行（WP4 改锚版）。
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
                // 捕获路②（机制 2）：GUI setItem→槽 setChanged→BE setChanged→本钩判在册
                // 台槽 0 纸（OTC 台无 IItemHandler capability 无漏斗旁路——ImplementedInventory
                // 纯 Container）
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
     * 不入账不误记（F-7979 桥内节流 WARN 已响，校对面纠偏兜底）。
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
            ShopLedger ledger = ShopCapabilities.ledgerOf(machine);
            if (ledger == null) {
                // D5 换形臂：capability 缺席=本事件无账本可记（响性面——校对面/下个事件重记，
                // 禁静默装正常）
                if (RuntimeState.get().shouldLog(RuntimeState.shopKey(level.dimension().location().toString(),
                        pos.asLong()) + "|record-cap-absent", level.getGameTime(), 1200)) {
                    LOGGER.warn("[mrb] 业务面记账店账 capability 载体缺席跳过：dim={} pos={}",
                            level.dimension().location(), pos.toShortString());
                }
                return;
            }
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
                        new ResourceLocation(MaidRestaurantBusiness.MOD_ID, "order_ledger"), 0,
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
        reportSelfCheck("账本", () -> ShopLedger.selfCheck());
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
