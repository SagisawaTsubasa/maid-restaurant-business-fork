package com.icewolf.maidrestaurant.business.adapter.compat.otc;

import cn.breezeth.ordertocook.block.entity.OrderMachineBlockEntity;
import cn.breezeth.ordertocook.block.entity.TakeoutBoxBlockEntity;
import cn.breezeth.ordertocook.util.DataCompat;
import com.icewolf.maidrestaurant.business.adapter.block.OrderClipBlockEntity;
import com.icewolf.maidrestaurant.business.adapter.ledger.LedgerEventRouter;
import com.icewolf.maidrestaurant.business.domain.RuntimeState;
import com.mastermarisa.maid_restaurant.blockentity.RestaurantCoreBlockEntity;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 心跳对账（wiki 0.5.4 机制 2 失败收尾段 ⑭定案——核心心跳第四职；RestaurantCoreTick 100t
 * 周期对每张在册配对纸查对应 OTC 订单的存在性与状态，订单消失或已到时=终态失败收尾）。
 *
 * <p>对账面（配对纸驱动）：核心槽内带执行位的 fork 配对纸（{@code spec.hasExec()}=OTC 捕获
 * 面——预制纸无执行位，幂等键=自生成 UUID 不属 OTC 订单表，归圈末巡检核销面，<b>必须排除</b>
 * 否则每拍误判消失全灭）。探针={@link #probeOtcOrder}：先查执行位（操作台全槽/挂单夹 content
 * ——捕获时点纸所在地=定位链语义，orderId 精确匹配），纸在=ALIVE/到时（isOtcPaperExpired
 * 单源=EXPIRED）；再查配对打单机槽（玩家搬回机槽兜底面）；两处皆无=消失（GONE）。执行位区块
 * 未载=ALIVE（宁误活不误杀——钱面保守：unloaded 不可证伪即不终态）。</p>
 *
 * <p>终态失败收尾链（⑭修订=F-8297/8299/8300/8305 一处收口，WP4p-fix 批）：撤配对纸
 * （{@link OrderTranslator#withdrawForMachine}——fork 自产记账品直接销毁+cancel 双 Bus
 * 在途；返回值捕获，失败=节流 WARN 下拍重试非静默）。<b>退款腿除名</b>：本臂不做资金动作
 * ——买家退款归托管台账超时扫描主锚（scanExpired 按条目维钟 expiryTick 到点幂等全/半退，
 * escrow expiry=订单纸 ExpiryTick 恒等对齐——退款时点承诺收缩为「纸面 expiryTick」，
 * 「消失单早退面」承诺撤销=R21 文书面随批改写非静默缩水；双入口幂等不双退款形态不变，
 * 撤纸后纸面死亡→扫描到点必达）。过期纸处置腿=DisposeOrderTask（女仆送森罗垃圾桶——
 * OTC 纸不由 fork 直删，本臂只撤 fork 侧——从此与代码一致，F-8305）；ledger
 * ORDER_EXPIRED 清账仍归事件主锚（OrderLifecycleApi——本臂不做账面动作，与 Router
 * 「本钩不做资金动作」口径一致）。GONE 疑因漂移观测=type-drift WARN（F-8309 观测腿）。</p>
 *
 * <p>半途边缘情况（锅拆/料截胡/女仆中断）<b>不触发失败</b>——前置原生重试自愈（机制 7 池拉
 * 下一拍自补产，缺口算式读纸面重算）：本钩只对消失/到时终态，在途请求不 cancel 不退款。
 * shortcut: 纸在「执行位间搬运」的瞬态窗会被探针判 GONE 终态——真实窗=玩家从夹上/操作台
 * 取回纸（R1 验真实证；纸放回→captureExec 同键刷新→条目在册→COMPLETED 托管门拦原生完成
 * →结算走拆包 settle，「退款又得餐」套利链已随退款除名闭合）；未来搬运任务落地批仍须先刷
 * exec 再抽纸或给本钩让路窗口，&lt;何时升级&gt;=WaiterPackTask/搬运主题落地批。</p>
 *
 * <p>形态=静态无状态（每店每拍独立求值）；入口=RestaurantCoreTickMixin 第四职（同一注入点
 * ——禁另开 tick 钩，R2-fixb 复合闸纪律）；节拍=mixin 相位错峰时间 {@code % 100}（与配对职
 * 同相位源）；配对总开关门=getPersistentData TAG_OTC_PAIRED 常量读（R18 键面——字符串字面量
 * 单源钉P4 约束）；护栏=LedgerEventRouter.entryGuard（Throwable 兜底节流 ERROR，本职失败
 * 不炸宿主 tick 不碍余职）。javadoc 头四职口径=wiki 0.5.8 结构树「核心心跳四职=配对+心跳
 * 对账 100t+600t 校对+圈末巡检」。</p>
 */
public final class HeartbeatAuditor {

    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/HeartbeatAuditor");

    /** 心跳对账周期（⑭定案 100t——mixin 相位错峰时间取模）。 */
    public static final long AUDIT_PERIOD_TICKS = 100L;

    private static final long WARN_INTERVAL_TICKS = 1200L;

    /** 探针三态（ALIVE=订单在且未到时；EXPIRED=纸在但已到时；GONE=两定位面皆无纸）。 */
    private enum Probe {
        ALIVE, EXPIRED, GONE
    }

    private HeartbeatAuditor() {
    }

    /**
     * 核心心跳入口（RestaurantCoreTickMixin 第四职调入；phaseTime=mixin 相位错峰时间）。
     * 未配对=纯前置店零动作（全桥总开关语义）；100t 门外零成本早退。
     */
    public static void onCoreTick(ServerLevel level, RestaurantCoreBlockEntity core, long phaseTime) {
        if (phaseTime % AUDIT_PERIOD_TICKS != 0L) {
            return;
        }
        if (!core.getPersistentData().getBoolean(OtcPairing.TAG_OTC_PAIRED)) {
            return;
        }
        LedgerEventRouter.entryGuard("heartbeat-audit", level, core.getBlockPos().asLong(),
                () -> auditCore(level, core));
    }

    /** 对账执行体（护栏内）：配对纸逐张探针，终态臂=撤纸+cancel（退款归托管台账到期扫描主锚——F-8297 族收口）。 */
    private static void auditCore(ServerLevel level, RestaurantCoreBlockEntity core) {
        OrderMachineBlockEntity machine = OtcPairing.pairedMachineOf(level, core);
        if (machine == null) {
            // 配对态翻新由配对职每 20t 评估；机器缺席=瞬态跳过（LedgerReconciler 同口径观测面）
            debugThrottled(level, core.getBlockPos().asLong(), "audit-no-machine",
                    "心跳对账机器缺席跳过（配对评估翻新中）core={}", core.getBlockPos());
            return;
        }
        var inventory = core.getInventory();
        for (int i = 0; i < inventory.getSlots(); i++) {
            ItemStack paper = inventory.getStackInSlot(i);
            if (!(paper.getItem() instanceof ForkOrderPaper)) {
                continue;
            }
            ForkOrderPaper.PaperSpec spec = ForkOrderPaper.readSpec(paper, level.getGameTime());
            if (spec == null) {
                // F-8298 拆臂：坏纸（解析失败≠预制纸）占槽无自动清理（EXPIRED 臂/圈末巡检核销/
                // 让位臂三兜底全部跳过 spec==null），待玩家/拆机清理——WARN 观测禁静默跳过
                //（违 readSpec WARN 契约，F-8249 同族；稳定键 slot 只进消息体=F-8302 键纪律）
                warnThrottled(level, core.getBlockPos().asLong(), "audit-bad-paper",
                        "心跳对账坏配对纸（规格解析失败）占槽无自动清理，待玩家/拆机清理：orderId={} slot={} core={}",
                        ForkOrderPaper.orderIdOf(paper), i, core.getBlockPos().toShortString());
                continue;
            }
            if (!spec.hasExec()) {
                continue; // 预制纸不属 OTC 对账面（幂等键=自生成 UUID，归圈末巡检核销）——静默保持（预制纸语义正确）
            }
            Probe probe = probeOtcOrder(level, machine, spec);
            if (probe == Probe.ALIVE) {
                continue;
            }
            if (probe == Probe.GONE) {
                for (ItemStack slot : machine.getItems()) {
                    if (OrderTranslator.isOtcTypeDriftSuspect(slot)) {
                        warnThrottled(level, core.getBlockPos().asLong(), "type-drift",
                                "GONE 疑因 OTC 类型面漂移（机槽纸形栈非 OTC 纸类，配对/处置判据已跳过）：orderId={} core={}",
                                spec.orderId(), core.getBlockPos());
                        break;
                    }
                }
                // F-8310 随批清偿（WP9-fix）：执行位漂移观测补面——GONE 主因=执行位纸被类型闸
                // 滤掉（probeOtcOrder 执行位面 matchesOrderId 先过 isOtcOrderPaper），机槽观测
                // 面与之几乎互斥（机槽空而漂移纸停执行位=观测静默）。GONE 前提=执行位区块已载
                // （probeOtcOrder unloaded=ALIVE 早退），此处直查 BE 无同步载入面；同键
                // type-drift 节流（同店共窗折叠，首条必响）
                BlockPos execPos = BlockPos.of(spec.execPosLong());
                if (level.getBlockEntity(execPos) instanceof TakeoutBoxBlockEntity execCounter) {
                    for (ItemStack slot : execCounter.getItems()) {
                        if (OrderTranslator.isOtcTypeDriftSuspect(slot)) {
                            warnThrottled(level, core.getBlockPos().asLong(), "type-drift",
                                    "GONE 疑因 OTC 类型面漂移（执行位操作台纸形栈非 OTC 纸类，配对/处置判据已跳过）：orderId={} core={}",
                                    spec.orderId(), core.getBlockPos());
                            break;
                        }
                    }
                } else if (level.getBlockEntity(execPos) instanceof OrderClipBlockEntity execClip
                        && OrderTranslator.isOtcTypeDriftSuspect(execClip.content())) {
                    warnThrottled(level, core.getBlockPos().asLong(), "type-drift",
                            "GONE 疑因 OTC 类型面漂移（执行位挂单夹纸形栈非 OTC 纸类，配对/处置判据已跳过）：orderId={} core={}",
                            spec.orderId(), core.getBlockPos());
                }
            }
            // 终态失败收尾链（⑭修订）：撤配对纸（直接销毁+cancel 双 Bus，返回值捕获——失败
            // 下拍重试非静默）；退款归托管台账到期扫描主锚（本臂零资金动作——F-8297 GONE 首拍
            // 退款套利窗/F-8299 退款不等撤纸/F-8300 跨维退款/F-8305 类注矛盾一处收口）
            if (!OrderTranslator.withdrawForMachine(level, machine, spec.orderId())) {
                warnThrottled(level, core.getBlockPos().asLong(), "audit-withdraw-failed",
                        "心跳对账撤纸失败（店关窗/拓扑瞬态），下拍重试（退款归托管到期扫描）：orderId={} core={}",
                        spec.orderId(), core.getBlockPos());
                continue;
            }
            LOGGER.info("[mrb] 心跳对账终态撤纸收尾（退款由托管台账到期扫描承接）：orderId={} probe={} core={} machine={}",
                    spec.orderId(), probe, core.getBlockPos().toShortString(),
                    machine.getBlockPos().toShortString());
        }
    }

    /**
     * 订单存在性/状态探针（单源）：执行位（操作台全槽/挂单夹）→配对打单机槽，orderId 精确
     * 匹配；纸在=ALIVE，纸在但 isOtcPaperExpired=EXPIRED，两面皆无=GONE。执行位区块未载=
     * ALIVE（宁误活不误杀——钱面保守，unloaded 不可证伪即不终态）。
     */
    private static Probe probeOtcOrder(ServerLevel level, OrderMachineBlockEntity machine,
                                       ForkOrderPaper.PaperSpec spec) {
        BlockPos execPos = BlockPos.of(spec.execPosLong());
        if (level.isLoaded(execPos)) {
            ItemStack found = findPaperAtExec(level, execPos, spec.orderId());
            if (!found.isEmpty()) {
                return isExpired(found, level) ? Probe.EXPIRED : Probe.ALIVE;
            }
        } else {
            return Probe.ALIVE; // 执行位不可达=保守不终态（重试语义，非静默——下拍重探）
        }
        for (ItemStack slot : machine.getItems()) {
            if (matchesOrderId(slot, spec.orderId())) {
                return isExpired(slot, level) ? Probe.EXPIRED : Probe.ALIVE;
            }
        }
        return Probe.GONE;
    }

    /** 执行位取纸（操作台全槽扫/挂单夹 content——orderId 精确匹配，非本单纸不误判）。 */
    @Nullable
    private static ItemStack findPaperAtExec(ServerLevel level, BlockPos execPos, String orderId) {
        if (level.getBlockEntity(execPos) instanceof TakeoutBoxBlockEntity counter) {
            for (ItemStack slot : counter.getItems()) {
                if (matchesOrderId(slot, orderId)) {
                    return slot;
                }
            }
            return ItemStack.EMPTY;
        }
        if (level.getBlockEntity(execPos) instanceof OrderClipBlockEntity clip) {
            ItemStack content = clip.content();
            return matchesOrderId(content, orderId) ? content : ItemStack.EMPTY;
        }
        return ItemStack.EMPTY;
    }

    /** orderId 精确匹配（F-8295 类型闸前件——OrderTranslator.isOtcOrderPaper，袋/非纸物不再可冒充纸；
     * DataCompat NBT 读面——空栈/无键=不匹配）。 */
    private static boolean matchesOrderId(ItemStack stack, String orderId) {
        if (!OrderTranslator.isOtcOrderPaper(stack)) {
            return false;
        }
        CompoundTag nbt = DataCompat.copy(stack);
        return nbt != null && orderId.equals(nbt.getString("OrderId"));
    }

    /** 纸面到时判定（R18 单源——OrderTranslator.isOtcPaperExpired 栈面版，F-8295 类型闸+时点两级）。 */
    private static boolean isExpired(ItemStack stack, ServerLevel level) {
        return OrderTranslator.isOtcPaperExpired(stack, level.getGameTime());
    }

    private static void debugThrottled(ServerLevel level, long posLong, String cause,
                                       String format, Object... args) {
        if (RuntimeState.get().shouldLog(RuntimeState.shopKey(
                level.dimension().location().toString(), posLong) + "|audit|" + cause,
                level.getGameTime(), WARN_INTERVAL_TICKS)) {
            LOGGER.debug("[mrb] " + format, args);
        }
    }

    /** warn 镜像（T1/F-8298——与 debugThrottled 同形：键=shopKey(dim,posLong)|audit|cause 稳定键，F-8302 键纪律）。 */
    private static void warnThrottled(ServerLevel level, long posLong, String cause,
                                      String format, Object... args) {
        if (RuntimeState.get().shouldLog(RuntimeState.shopKey(
                level.dimension().location().toString(), posLong) + "|audit|" + cause,
                level.getGameTime(), WARN_INTERVAL_TICKS)) {
            LOGGER.warn("[mrb] " + format, args);
        }
    }
}
