package com.icewolf.maidrestaurant.business.adapter.ledger;

import cn.breezeth.ordertocook.block.entity.OrderMachineBlockEntity;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.RestockCardBridge;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.OtcPairing;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.OtcStorage;
import com.icewolf.maidrestaurant.business.adapter.registry.ShopCapabilities;
import com.icewolf.maidrestaurant.business.domain.RuntimeState;
import com.icewolf.maidrestaurant.business.domain.ledger.ShopLedger;
import com.mastermarisa.maid_restaurant.blockentity.RestaurantCoreBlockEntity;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.items.IItemHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 600t 校对分帧（V4.1 直迁重裁；姊妹篇开放问题 2 拍板：事件驱动记账为主，全量校对
 * 兜底纠偏——每拍扫一部分滚完一圈，圈末=全量可信时刻，圈中不决策）。
 *
 * <p><b>V5 校对面重裁（本批形态）</b>：扫描宇宙=账本在册条目（ledger-driven），非 V4.1
 * 的半径立方体扫描。裁定依据：①半径店界已废（⑧店界=配对模式遵循 zone；ShopBounds
 * 退役；GlobalConfig.shopRadius 退役——WP1 键裁定账）；②zone 为女仆侧任务数据
 * （ChefScheduler.getStorageZone(maid)，0.5.2 反编译实证——非店铺数据，多女仆 zone
 * 并集语义=【施工定】未落，WP6 行为面落位时定）；③V5 事件即记为唯一发现面（入口 1/2
 * 随 WP4 OTC kinds 激活），校对面=纠偏+清陈旧条目。V4.1 扫描发现面中「OTC 业务方块/
 * 森罗锅」分支随 WP4 OtcStorage kinds 回植本类 reconcileEntry（shortcut 注记）。
 * escrow/guests/orderAttributes 三表不在校对宇宙（600t 圈只扫物品账在册条目）——其
 * 账实不符防线=R1-fix B1/B2 两条补账机制：店不可达事件重投队列（RuntimeState 在册
 * 表 5，drain 点=本类 tickShop 心跳自报后）+退款 pending 态逐 tick 重试
 * （PlayerOrderPayment 超时扫描）。</p>
 *
 * <p>驱动=RestaurantCoreTickMixin 校对职（注入钩内 20t 配对门外逐 tick 直调——R2-fixb
 * 主题一复合闸除根：外闸相位不再约束校对职，600t 节拍=本类 30t 拍闸单独承担；四职
 * 单点纪律，禁另开 tick 钩）；店卸载即停（tick 停即校对停，R4#8）。节奏=30t 一拍
 * （打单机相位偏移摊帧）×20 拍=600t 一圈；每拍对账本在册条目切片（floor 分区无重叠）
 * 重读现实纠偏+清不再受管条目；出整圈累计报告（判据⑧：分列发现/纠正+degraded 分档；
 * tracked=账本在册数）。</p>
 *
 * <p>圈状态挂 RuntimeState（R14 配对清理——ServerStarted/Stopped 整清）。</p>
 *
 * <p>R10 对拍换形登记（Forge 1.20.1，WP3 批记；WP4 增补）：①容器能力查询=BE 面
 * {@code be.getCapability(ForgeCapabilities.ITEM_HANDLER, null)}（Neo
 * {@code Capabilities.ItemHandler.BLOCK} 块级能力面换形——47.4.10 无块级能力 API
 * javap 实证，1.20.1 Forge 容器能力恒由 BE 暴露；OTC kinds 分支已随 WP4 回植——
 * 双架 state 属性面走 OtcStorage.stateContainerCounts）；②店账取面=D5 换形臂
 * （capability 缺席=节流 WARN 跳拍不推进）。</p>
 */
public final class LedgerReconciler {

    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/LedgerReconciler");

    /** 拍周期（tick）。 */
    public static final int BEAT_PERIOD = 30;
    /** 每圈拍数（20 拍×30t=600t 一圈）。 */
    public static final int BEATS_PER_CIRCLE = 20;

    /** 连续失败圈 WARN 阈值（F-7998 圈级口径：5 圈×600t≈2.5 分钟持续异常）。 */
    private static final int CIRCLE_FAIL_WARN_THRESHOLD = 5;

    private LedgerReconciler() {
    }

    /**
     * 配对核心 tick 心跳（RestaurantCoreTickMixin 校对职调入；客户端侧/mixin 已滤）。
     * paired=false 早退（校对面以配对为前提——纯前置店零扩展生效）；Throwable 兜底禁炸
     * 核心 tick（entryGuard——审计异常=崩服级爆炸半径，F-7974）。
     */
    public static void onCoreTick(ServerLevel level, RestaurantCoreBlockEntity core, BlockPos corePos, boolean paired) {
        if (!paired) {
            return;
        }
        LedgerEventRouter.entryGuard("core-reconcile", level, corePos.asLong(),
                () -> tickShop(level, core, corePos));
    }

    private static void tickShop(ServerLevel level, RestaurantCoreBlockEntity core, BlockPos corePos) {
        // 锁机位单源（R18 键面，WP9a 左右紧邻重绑定）=OtcPairing.pairedMachineOf；机器与核心
        // 左右紧邻（核心 FACING 翼位），核心 tick 中即已加载——无 isLoaded 闸必要
        OrderMachineBlockEntity machine = OtcPairing.pairedMachineOf(level, core);
        if (machine == null) {
            // 配对态翻新由配对职每 20t 评估；本拍机器缺席=无账本载体，静默跳过（观测面 DEBUG）
            if (RuntimeState.get().shouldLog(
                    RuntimeState.shopKey(level.dimension().location().toString(), corePos.asLong()) + "|reconcile-no-machine",
                    level.getGameTime(), 1200)) {
                LOGGER.debug("[mrb] 校对心跳机器缺席跳过（配对评估翻新中）core={}", corePos);
            }
            return;
        }
        String dimension = level.dimension().location().toString();
        // 店机自报（每 tick 幂等 put）：在载即册——订单事件路由的 machineId 解析数据源
        RuntimeState.get().reportMachine(dimension, machine.getBlockPos().asLong(), machine.getMachineId());
        // 待补订单动作重投消费（R1-fix B1 drain=心跳后：机器在载即时在册即消费——经
        // applyOrderAction 动作执行单源重放，同 id 跨维禁误写他店账，匹配单点在 Router）
        LedgerEventRouter.drainPendingOrderActions(machine, level.getGameTime());
        long now = level.getGameTime();
        if (now % BEAT_PERIOD != phaseOf(machine.getBlockPos())) {
            return;
        }
        String shopKey = RuntimeState.shopKey(dimension, machine.getBlockPos().asLong());
        RuntimeState.CircleState circle = RuntimeState.get().circle(shopKey);
        ShopLedger ledger = ShopCapabilities.ledgerOf(machine);
        if (ledger == null) {
            // D5 换形臂：capability 载体缺席=本拍无账本可校——节流 WARN 后跳过本拍（拍不推进，
            // 下拍重试；扫描面无数据丢失向，禁静默装正常）
            if (RuntimeState.get().shouldLog(shopKey + "|reconcile-cap-absent", now, 1200)) {
                LOGGER.warn("[mrb] 校对心跳店账 capability 载体缺席跳过本拍：shop={}", shopKey);
            }
            return;
        }
        try {
            scanBeat(level, machine, ledger, circle, shopKey);
        } finally {
            circle.beat++; // F-7995：拍推进与扫描配对（R18）——扫描残余异常不得卡圈（圈停摆=600t 永久）
        }
        if (circle.beat >= BEATS_PER_CIRCLE) {
            finishCircle(level, machine, ledger, circle, shopKey);
        }
    }

    /** 打单机相位（0~29，posLong 取模）：多机错拍摊帧。 */
    static int phaseOf(BlockPos pos) {
        return Math.floorMod(pos.asLong(), BEAT_PERIOD);
    }

    /**
     * 一拍条目切片扫描：在册条目快照（拷贝防迭代并发修改）按 beat 分区（floor 切片，
     * 20 拍并集=[0,size) 无重叠——selfCheck 带划分钉守面）；位置级异常 per-position 隔离
     * （F-7995：只废本位，同拍其余位置照扫）；纠偏即标脏打单机（F-7973：每拍至多一次——
     * chunk 卸载前落盘）。
     */
    private static void scanBeat(ServerLevel level, OrderMachineBlockEntity machine, ShopLedger ledger,
                                 RuntimeState.CircleState circle, String shopKey) {
        List<Long> entries = new ArrayList<>(ledger.itemContainerPositions());
        int[] bounds = sliceBounds(entries.size(), circle.beat);
        boolean corrected = false;
        for (int i = bounds[0]; i < bounds[1]; i++) {
            BlockPos p = BlockPos.of(entries.get(i));
            if (!level.isLoaded(p)) {
                circle.degradedBlocks++;
                continue;
            }
            try {
                corrected |= reconcileEntry(level, p, ledger, circle);
            } catch (Throwable t) {
                // F-7995 异常隔离：第三方能力面位级异常只废本位，进 degraded 档
                circle.snapshotFailed++;
                if (RuntimeState.get().shouldLog(shopKey + "|reconcile-throw", level.getGameTime(), 1200)) {
                    LOGGER.error("[mrb] 校对位扫描异常隔离跳过 pos={} shop={}", p, shopKey, t);
                }
            }
        }
        if (corrected) {
            machine.setChanged();
        }
    }

    /**
     * 拍切片分区（floor 语义单点实现）：beat∈[0,BEATS_PER_CIRCLE) 的 20 拍并集恰为
     * [0,size)、无重叠、无越界——selfCheck 带划分钉消费（枚举边界漂移即红）。
     */
    static int[] sliceBounds(int size, int beat) {
        int from = size * beat / BEATS_PER_CIRCLE;
        int to = size * (beat + 1) / BEATS_PER_CIRCLE;
        return new int[]{from, to};
    }

    /**
     * 单条目发现+纠偏：重读现实快照入账（applyItemSnapshot 差值口径）或清不再受管条目。
     * 返回本点是否改账（F-7973 聚合标脏）。
     *
     * <p>WP4 OTC 业务面分支回植（shortcut 兑现）：otc.* kind 条目走 OtcStorage.kind 感知
     * 快照（BE 种类面/双架状态面），次半=不再受管（F-7980 自愈路径）；通用容器分支照旧
     * （handler==null=不再受管清账）。</p>
     */
    private static boolean reconcileEntry(ServerLevel level, BlockPos p, ShopLedger ledger,
                                          RuntimeState.CircleState circle) {
        BlockState state = level.getBlockState(p);
        BlockEntity be = level.getBlockEntity(p);
        OtcStorage.ShopBlockKind kind = OtcStorage.kindOf(state.getBlock());
        if (kind != null) {
            if (OtcStorage.isUpperHalf(state, kind)) {
                // F-7980：次半位=不再受管（UPPER 无 BE 不会入册——防御臂，误入条目自愈）
                circle.found++;
                circle.corrected++;
                return ledger.removeItemContainer(p.asLong());
            }
            Map<String, Integer> counts = OtcStorage.snapshot(level, p, state, be, kind);
            if (counts == null) {
                // 快照失败=本点降级（不入账不误记不删——F-7979 桥内 WARN 已响，下圈重试）
                circle.degradedBlocks++;
                return false;
            }
            if (ledger.applyItemSnapshot(p.asLong(), kind.ledgerKey(), counts)) {
                circle.found++;
                circle.corrected++;
                return true;
            }
            return false;
        }
        IItemHandler handler = be == null ? null
                : be.getCapability(ForgeCapabilities.ITEM_HANDLER, null).resolve().orElse(null);
        if (handler == null) {
            // 通用容器判定失败=不再受管（OTC 业务方块已在上方 kind 分支处置）
            circle.found++;
            // 移除条目=实际改写账本（R1[7]：items.remove+setChanged 链在案——与 corrected 定义对齐）
            circle.corrected++;
            return ledger.removeItemContainer(p.asLong());
        }
        Map<String, Integer> counts = handlerCounts(handler);
        if (ledger.applyItemSnapshot(p.asLong(), LedgerEventRouter.KIND_CONTAINER, counts)) {
            circle.found++;
            circle.corrected++;
            return true;
        }
        return false;
    }

    /**
     * 圈末结算：整圈累计报告（判据⑧；tracked=账本在册数与实扫切片数分列）+失败圈连续
     * 告警（F-7998 圈级口径：本圈含位置级/读取级异常→连续失败圈 +1 跨圈持久，净圈清零）
     * +圈末巡检职（WP4 接缝兑现——机制 6「600t 圈末单一产单点」：RestockCardBridge.
     * precookAudit 调入〔WP10 机制 2 重构载体迁移——预制卡面〕，四职单点纪律禁另开 tick
     * 钩；巡检异常 per-circle 隔离=本圈跳过下圈重试，禁沿 tickShop 链上抛）。
     */
    private static void finishCircle(ServerLevel level, OrderMachineBlockEntity machine, ShopLedger ledger,
                                     RuntimeState.CircleState circle, String shopKey) {
        LOGGER.info("[mrb] 600t 校对圈完成 shop={} found={} corrected={} snapshotFailed={} "
                        + "degradedBlocks={} tracked={}",
                shopKey, circle.found, circle.corrected, circle.snapshotFailed,
                circle.degradedBlocks, ledger.itemContainerCount());
        // F-7998 圈级口径：净圈清零、异常圈累积（毒块/能力面漂移长存信号——阈值可达）
        if (circle.snapshotFailed > 0) {
            int streak = RuntimeState.get().circleFailed(shopKey);
            if (streak >= CIRCLE_FAIL_WARN_THRESHOLD
                    && RuntimeState.get().shouldLog(shopKey + "|circle-degraded", level.getGameTime(), 1200)) {
                LOGGER.warn("[mrb] 校对连续 {} 圈含位置级/读取级异常（圈级口径）：shop={}", streak, shopKey);
            }
        } else {
            RuntimeState.get().circleClean(shopKey);
        }
        runPrecookAudit(level, machine, ledger, shopKey);
        RuntimeState.get().dropCircle(shopKey);
    }

    /**
     * 圈末巡检职接入（WP4；异常隔离形态——输入构造/巡检面 Throwable 节流 ERROR 本圈跳过
     * 600t 后重试，禁沿 tickShop 链上抛；核心=机器→核心反查单源 OtcPairing.wingCoreOf
     * 〔WP9a 左右紧邻重绑定回植——锁定核优先，旧 corePosOf 随叠放拓扑退役〕。R1 [6] 粒度
     * 细化 @ 2026-12-08 T5=预制巡检面与重投巡检面两职各自 catch 承接，见方法体注）。
     */
    private static void runPrecookAudit(ServerLevel level, OrderMachineBlockEntity machine,
                                        ShopLedger ledger, String shopKey) {
        // R1 [6] 粒度细化（2026-12-08 T5 同面直迁 Neo 51c766d——输入构造/预制巡检面与重投
        // 巡检面两职各自 catch 承接——一职异常不再拖死另一职）：core 反查声明外提 try 外
        // （重投分支需在独立 try 内复用本值；COREPOS-AUDIT 锚串随声明外提机械重锚=Wp4）
        RestaurantCoreBlockEntity core = null;
        try {
            core = OtcPairing.wingCoreOf(level, machine.getBlockPos());
            if (core == null || core.getRestaurant() == null) {
                return;
            }
            // WP10 verbose 四点补落（钉PAIRING-SINGLE 收编复用修——圈末池快照自 finishCircle
            // 搬入本职责复用本方法 wingCoreOf 反查值：Reconciler 全文件恰 1 处反查=R18 单源
            // 维持，快照语义不变〔核/店缺席同跳过、先于巡检打点〕；FQN 内联零 import churn=
            // 施工申报维持）
            if (com.icewolf.maidrestaurant.business.adapter.config.GlobalConfig.verboseLog()) {
                var restaurant = core.getRestaurant();
                com.mastermarisa.maid_restaurant.core.request.RequestPool<com.mastermarisa.maid_restaurant.core.request.CookingRequest> cookingPool =
                        com.mastermarisa.maid_restaurant.core.request.CookingRequestBus.getInstance(level).pool(restaurant.uuid());
                com.mastermarisa.maid_restaurant.core.request.RequestPool<com.mastermarisa.maid_restaurant.core.request.ServingRequest> servingPool =
                        com.mastermarisa.maid_restaurant.core.request.ServingRequestBus.getInstance(level).pool(restaurant.uuid());
                int cookRequests = 0;
                int cookCountSum = 0;
                String cookHead = "-";
                if (cookingPool != null) {
                    for (var entry : cookingPool.getEntries()) {
                        if (cookRequests == 0) {
                            cookHead = String.valueOf(entry.getRequest().source);
                        }
                        cookCountSum += entry.getRequest().root.getCount();
                        cookRequests++;
                    }
                }
                int serveCount = servingPool == null ? 0 : servingPool.getEntries().size();
                if (RuntimeState.get().shouldLog(shopKey + "|pool-snapshot", level.getGameTime(), 600)) {
                    LOGGER.info("[mrb][v] 池快照：cookingRequests={} 份数={} 队首source={} servingRequests={}",
                            cookRequests, cookCountSum, cookHead, serveCount);
                }
            }
            RestockCardBridge.precookAudit(level, core, machine, ledger);
        } catch (Throwable t) {
            // 错误必须响：巡检异常=圈级异常（毒块同族）——节流 ERROR 后本圈跳过（下圈重试）
            if (RuntimeState.get().shouldLog(shopKey + "|precook-audit-throw", level.getGameTime(), 1200)) {
                LOGGER.error("[mrb] 预制巡检异常（本圈跳过，600t 后重试）：shop={}", shopKey, t);
            }
        }
        if (core != null && core.getRestaurant() != null) {
            try {
                // T-F9263 圈末重投臂（差集补齐——捕获不完整面巡检补齐，captureExec 幂等承载；
                // 异常隔离=两职各自 catch 承接（R1 [6] 粒度细化——丙臂重活入列后，撤纸臂不再
                // 被预制臂异常连带跳过；决策本体「异常不炸核心 tick」保持））
                RestockCardBridge.reinvestAudit(level, core, machine, ledger);
            } catch (Throwable t) {
                // 错误必须响：重投巡检异常=独立职承接（键独立于 precook 防节流键互吞）
                if (RuntimeState.get().shouldLog(shopKey + "|reinjection-audit-throw", level.getGameTime(), 1200)) {
                    LOGGER.error("[mrb] 重投巡检异常（本圈跳过，600t 后重试）：shop={}", shopKey, t);
                }
            }
        }
    }

    /**
     * 纯逻辑自检（headless 可跑）：切片分区钉（floor 分区并集=[0,size) 无重叠无越界，
     * 空表/单拍/越量三态）+相位钉（floorMod 非负+周期内）+失败圈计数钉（累积/清零）。
     */
    public static List<String> selfCheck() {
        List<String> violations = new ArrayList<>();

        // 带划分钉：floor 分区三性质（连续/不重叠/恰覆盖）对多 size 断言
        for (int size : new int[]{0, 1, 7, 19, 20, 21, 157, 811}) {
            int cursor = 0;
            for (int beat = 0; beat < BEATS_PER_CIRCLE; beat++) {
                int[] b = sliceBounds(size, beat);
                if (b[0] != cursor || b[0] > b[1] || b[1] > size) {
                    violations.add("scan:size=" + size + " beat=" + beat + " 切片边界失守（["
                            + b[0] + "," + b[1] + ") 期望 from=" + cursor + " 且 ≤" + size + "）");
                    break;
                }
                cursor = b[1];
            }
            if (cursor != size) {
                violations.add("scan:size=" + size + " 20 拍并集≠[0," + size + ")（实至 " + cursor + "）");
            }
        }

        // 相位钉：floorMod 非负（负 posLong 不出负相位）+周期内
        int phase = phaseOf(new BlockPos(-17, 64, -3));
        if (phase < 0 || phase >= BEAT_PERIOD) {
            violations.add("scan:相位越界（" + phase + "∉[0," + BEAT_PERIOD + "）——负坐标 floorMod 失守）");
        }
        int phase2 = phaseOf(new BlockPos(402, 100, -777));
        if (phase2 < 0 || phase2 >= BEAT_PERIOD) {
            violations.add("scan:相位越界（" + phase2 + "∉[0," + BEAT_PERIOD + "））");
        }

        // F-7998 圈级计数钉：失败圈累积/净圈清零（自净收尾）
        String circleKey = "selfcheck|circle-fail";
        RuntimeState.get().circleClean(circleKey);
        RuntimeState.get().circleFailed(circleKey);
        if (RuntimeState.get().circleFailed(circleKey) != 2) {
            violations.add("circle:失败圈计数未累积");
        }
        RuntimeState.get().circleClean(circleKey);
        if (RuntimeState.get().circleFailed(circleKey) != 1) {
            violations.add("circle:净圈清零失守");
        }
        RuntimeState.get().circleClean(circleKey);
        return violations;
    }

    /** IItemHandler → 物品计数图（通用容器快照单源：事件面与校对面同口径，判据⑱同族）。 */
    public static Map<String, Integer> handlerCounts(IItemHandler handler) {
        Map<String, Integer> counts = new java.util.LinkedHashMap<>();
        for (int i = 0; i < handler.getSlots(); i++) {
            var stack = handler.getStackInSlot(i);
            if (stack == null || stack.isEmpty()) { // F-7995：null 防御（getStackInSlot 契约外返 null 的 buggy handler 会 NPE）
                continue;
            }
            counts.merge(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), stack.getCount(), Integer::sum);
        }
        return counts;
    }
}
