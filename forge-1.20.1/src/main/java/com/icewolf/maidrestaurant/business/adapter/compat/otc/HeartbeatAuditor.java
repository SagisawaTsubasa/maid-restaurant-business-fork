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
 * 周期对每张在册 OTC 捕获补货卡查对应 OTC 订单的存在性与状态，订单消失或已到时=终态失败
 * 收尾。WP10 机制 2 重构换载体：对账锚=补货卡+OTC 单号〔mrb_order_id〕，用户裁 2026-12-02）。
 *
 * <p>对账面（补货卡驱动）：核心槽内 fork 捕获补货卡（{@code isOtcCaptured()}=OTC 捕获面
 * ——预制卡无 OTC 单号锚，幂等键=自生成 UUID 不属 OTC 订单表，归圈末巡检核销面，<b>必须
 * 排除</b>否则每拍误判消失全灭）。探针={@link #probeOtcOrder}：先查执行位（操作台全槽/
 * 挂单夹 content——捕获时点纸所在地=定位链语义，orderId 精确匹配），纸在=ALIVE/到时
 * （isOtcPaperExpired 单源=EXPIRED）；再查配对打单机槽（玩家搬回机槽兜底面）；两处皆无=
 * 消失（GONE）。执行位区块未载=ALIVE（宁误活不误杀——钱面保守：unloaded 不可证伪即不终态）。</p>
 *
 * <p>终态收尾链（⑭修订 F-9197）：撤配对纸（{@link OrderTranslator#withdrawForMachine}——fork
 * 自产记账品直接销毁+cancel 双 Bus 在途）=停产；<b>退款权威=托管到期扫描单源</b>
 * （PlayerOrderPayment javadoc 契约：销毁/复制单到期退款只发生一次——escrow expiry=订单纸
 * ExpiryTick 恒等对齐，EXPIRED 探针成立的拍扫描同拍退款，审计侧退款纯冗余已拆除；审计不再
 * 调用 reportDeliveryFailure=退款单源化）。玩家取纸窗无害化：纸回归操作台 capture 自动重建
 * 复产（captureExec orderId 幂等），escrow 未动=完单照常收款。过期纸处置腿=DisposeOrderTask
 * （女仆送森罗垃圾桶——OTC 纸不由 fork 直删，本臂只撤 fork 侧）；ledger ORDER_EXPIRED 清账
 * 仍归事件主锚（OrderLifecycleApi——本臂不做账面动作，与 Router「本钩不做资金动作」口径
 * 一致）。</p>
 *
 * <p>半途边缘情况（锅拆/料截胡/女仆中断）<b>不触发失败</b>——前置原生重试自愈（机制 7 池拉
 * 下一拍自补产，缺口算式读纸面重算）：本钩只对消失/到时终态，在途请求不 cancel 不退款。
 * shortcut: 玩家取纸窗天然存在（F-9197 前提订正：原判「窗不存在」错误——玩家取纸&gt;100t 即
 * 入窗），后果=探针判 GONE→撤纸停产（退款权威=托管到期扫描不动，撤纸不退款）+纸回归
 * capture 自动重建复产=无害；搬运任务落地批仍须先刷 exec 再抽纸或给本钩让路窗口，
 * &lt;何时升级&gt;=WaiterPackTask/搬运主题落地批。</p>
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

    /** 对账执行体（护栏内）：配对纸逐张探针，终态臂=撤纸停产（退款权威=托管到期扫描 F-9197；INFO 节流收口非静默）。 */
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
            RestockCardBridge.CardSpec spec = RestockCardBridge.readCard(inventory.getStackInSlot(i));
            if (spec == null || !spec.isOtcCaptured()) {
                continue; // 预制卡不属 OTC 对账面（幂等键=自生成 UUID，归圈末巡检核销）
            }
            Probe probe = probeOtcOrder(level, machine, spec.otcOrderId(), spec.execPosLong());
            if (probe == Probe.ALIVE) {
                continue;
            }
            // 终态收尾（⑭修订 F-9197）：撤补货卡停产；退款权威=托管到期扫描（PlayerOrderPayment
            // javadoc 契约：销毁/复制单到期退款只发生一次）——玩家取纸窗无害化：纸回归 capture
            // 自动重建复产卡（captureExec OTC 单号幂等），escrow 未动=完单照常收款
            OrderTranslator.withdrawForMachine(level, machine, spec.otcOrderId());
            infoThrottled(level, core.getBlockPos().asLong(), "audit-terminal",
                    "[mrb] 心跳对账终态收尾（撤补货卡停产，退款归托管到期扫描）：orderId={} probe={} core={} machine={}",
                    spec.otcOrderId(), probe, core.getBlockPos().toShortString(),
                    machine.getBlockPos().toShortString());
        }
    }

    /**
     * 订单存在性/状态探针（单源）：执行位（操作台全槽/挂单夹）→配对打单机槽，orderId 精确
     * 匹配；纸在=ALIVE，纸在但 isOtcPaperExpired=EXPIRED，两面皆无=GONE。执行位区块未载=
     * ALIVE（宁误活不误杀——钱面保守，unloaded 不可证伪即不终态）。
     */
    private static Probe probeOtcOrder(ServerLevel level, OrderMachineBlockEntity machine,
                                       String orderId, long execPosLong) {
        BlockPos execPos = BlockPos.of(execPosLong);
        if (level.isLoaded(execPos)) {
            ItemStack found = findPaperAtExec(level, execPos, orderId);
            if (!found.isEmpty()) {
                return isExpired(found, level) ? Probe.EXPIRED : Probe.ALIVE;
            }
        } else {
            return Probe.ALIVE; // 执行位不可达=保守不终态（重试语义，非静默——下拍重探）
        }
        for (ItemStack slot : machine.getItems()) {
            if (matchesOrderId(slot, orderId)) {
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

    /** OTC 订单纸类型闸（F-9195）+orderId 精确匹配（DataCompat NBT 读面——空栈/非 OTC 纸/无键=不匹配）。 */
    private static boolean matchesOrderId(ItemStack stack, String orderId) {
        if (stack.isEmpty() || !OrderTranslator.isOtcOrderPaper(stack)) {
            return false;
        }
        CompoundTag nbt = DataCompat.copy(stack);
        return nbt != null && orderId.equals(nbt.getString("OrderId"));
    }

    /** 纸面到时判定（R18 单源——OrderTranslator.isOtcPaperExpired）。 */
    private static boolean isExpired(ItemStack stack, ServerLevel level) {
        return OrderTranslator.isOtcPaperExpired(DataCompat.copy(stack), level.getGameTime());
    }

    private static void debugThrottled(ServerLevel level, long posLong, String cause,
                                       String format, Object... args) {
        if (RuntimeState.get().shouldLog(RuntimeState.shopKey(
                level.dimension().location().toString(), posLong) + "|audit|" + cause,
                level.getGameTime(), WARN_INTERVAL_TICKS)) {
            LOGGER.debug("[mrb] " + format, args);
        }
    }

    /**
     * 终态收尾可见日志（F-9197——镜像 debugThrottled 形态 INFO 级）：debugThrottled 落 DEBUG
     * 级默认日志不可见，终态收尾是经济相关事件必须可见（错误必须响）；WARN 级则 overstating
     * （非错误）。节流键/间隔与 debug 同源（WARN_INTERVAL_TICKS 复用 :59）。
     */
    private static void infoThrottled(ServerLevel level, long posLong, String cause,
                                      String format, Object... args) {
        if (RuntimeState.get().shouldLog(RuntimeState.shopKey(
                level.dimension().location().toString(), posLong) + "|audit|" + cause,
                level.getGameTime(), WARN_INTERVAL_TICKS)) {
            LOGGER.info("[mrb] " + format, args);
        }
    }
}