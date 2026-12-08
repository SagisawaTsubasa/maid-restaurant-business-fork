package com.icewolf.maidrestaurant.business.adapter.behavior;

import cn.breezeth.ordertocook.block.entity.FoodPlateBlockEntity;
import cn.breezeth.ordertocook.block.entity.OrderMachineBlockEntity;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.google.common.collect.ImmutableMap;
import com.icewolf.maidrestaurant.business.adapter.block.ScheduleBoardBlockEntity;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.OtcFaces;
import com.icewolf.maidrestaurant.business.domain.RuntimeState;
import com.mastermarisa.maid_restaurant.init.ModEntities;
import com.mastermarisa.maid_restaurant.maid.behavior.base.MaidCheckRateTask;
import com.mastermarisa.maid_restaurant.utils.MemoryUtil;
import com.mastermarisa.maid_restaurant.utils.PosUtil;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.behavior.BlockPosTracker;
import net.minecraft.world.entity.ai.behavior.PositionTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 侍者·收盘（D 档①，wiki 0.5.8 D 档处置「①收盘线」+机制 4 堂食链尾段；WP12 主题 T2；
 * R1-fix F-9241 发现面回归机锚圈扫口径）。
 * 链=打单机锚机锚圈扫盘位（水平 25 圆+Y±9=OTC findEmptyChair 椅位圈 24/±8+盘位偏移
 * 推导（getCustomerPlateDisplayPos=椅位朝向邻格+above，F-9258）；chunk 单遍扫
 * F-9162 既有模式——OTC 堂食盘位=顾客椅位邻位，结构性不在厨房两区；发现面与 zone 解耦
 * =F-9245-Collect 消解路径，无执照/未划区侍者照常收盘）发现可收脏盘 → 走位 →
 * 到点取盘入女仆背包（OTC 玩家收取语义复刻：
 * FoodPlateBlock.useWithoutItem 序=取栈→setPlateStack(EMPTY)→removeBlock——Neo 反编译
 * 实证；V4.1 takePlateAt F-8106 直读盘位 BE 同形态）→ 背包缓冲两线交接（攒盘待洗碗线）。
 *
 * <p>可收判定三件套：BE 在位+非进食中（{@code !isEatingSequenceActive()}）+盘栈=
 * dirty_plate（{@link FoodPlateBlockEntity#getPlateStack} item 身份判——只收吃完脏盘，
 * 未吃盘/进食中盘不碰=0.4 语义「收盘线（餐桌脏盘→收进侍者背包攒盘）」，早收惩罚面
 * 不做=女仆不触发 OTC triggerEarlyTakeTakePenalty 语义）。形态=前置白拿基类
 * {@link MaidCheckRateTask} 子类，挂载=TaskWaiter createBrainTasks 注入（DS I-9）。
 * 排班闸=SCHED_AUTO_COLLECT（数据面先行消费点本批落位——ScheduleBoardBlockEntity
 * 分线闸家族 R18 单源直调，锚=配对机位；家族形态同 WaiterPlateTask SCHED_AUTO_PACKAGING
 * R2-fix F-9230）。插包预判=模拟插入（left 空才动手——守恒零中间态，比 V4.1 取出回塞
 * 更稳）；模拟失败=WARN 节流（脏盘留桌下窗重试，禁静默）。实例态＝check→start 同拍传递
 * （probeTarget 瞬态——T2 批B-2/T5/F-9342 同面直迁，行为实例每女仆一份〔TaskWaiterMixin
 * createBrainTasks 每次新建〕，stop 尾与五覆写 catch 成对复位）。</p>
 *
 * <p>API 实证（OTC 1.3.6-forge1.20.1 jar 42b6d9fb javap 全量重取，D2 纪律，取证=
 * maidrest-build\wp12-b2\javap_FoodPlateBlockEntity.txt）：FoodPlateBlockEntity
 * .getPlateStack()/setPlateStack(ItemStack)/isEatingSequenceActive() public（:35/:36/:38
 * ——Forge 1.3.6 与 Neo 副本同签名；V4.1 takePlateAt 写法直迁面）；dirty_plate 注册键=
 * ordertocook:dirty_plate（jar assets items/dirty_plate.json 实证，CLEAN_PLATE_ID 先例
 * 同源）；REMOVE 序=Neo 反编译 FoodPlateBlock.useWithoutItem（取栈→setPlateStack(EMPTY)
 * →removeBlock(pos,false)——onRemove 因栈空不掉落=守恒；拆除失败臂=boolean 返回值接
 * （F-9253——false=回塞恢复盘位原态+WARN 下窗重试，先 EMPTY 后 removeBlock 序守恒））；
 * OtcFaces.nearestPairedMachine/PosUtil.distSqrHorizontal（先例同源）。
 * chunk 单遍扫=ScheduleBoardBlockEntity.getNearbyScheduleBoard :493-516 同款
 * （getChunkNow 未加载 null 跳过+getBlockEntities().values() 遍历）。</p>
 *
 * <p>shortcut: 店归属校验=最近配对机判（盘位归属=距其最近配对机，仅命中盘才查——盘数
 * 个位量级）；多店紧邻（两配对机距离&lt;48 格）重叠圈=最近机判保守正确，两机等距罕见态
 * 先到 bestDist 判（残余=登记不设修复臂，<何时升级>=真机出现等距抢盘投诉再议）。</p>
 */
public class WaiterCollectTask extends MaidCheckRateTask {

    public static final String UID = "MrbCollect";
    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/WaiterCollect");
    /** 收盘耗材（OTC DIRTY_PLATE 注册键——ModItems.DIRTY_PLATE，jar assets items 实证）。 */
    public static final ResourceLocation DIRTY_PLATE_ID = new ResourceLocation("ordertocook", "dirty_plate");
    /** 收盘发现面水平圆半径：OTC findEmptyChair 椅位圈 24（F-9241 机锚圈扫，与 Greet 对称）
     * +盘位朝向邻格偏移 1（getCustomerPlateDisplayPos=chairPos.relative(facing).above()，
     * OTC 反编译 :1352）→水平 25 全覆盖（F-9258）。 */
    private static final int COLLECT_SCAN_RADIUS = 25;
    /** 收盘发现面 Y 半径：椅位圈 Y±8 上界+above 1→Y+9（下界 -9 宽一格无害：OTC 无下方
     * 放盘面+归属校验兜）（F-9258）。 */
    private static final int COLLECT_SCAN_Y_RANGE = 9;
    private static final long WARN_INTERVAL_TICKS = 200L;

    private final float movementSpeed;
    private final double closeEnoughDistSqr;

    /** check→start 同拍瞬态目标（T2 批B-2/T5/F-9342——照 WaiterPackTask probe 模板：check 解析成功时写，start 只消费；stop 尾与五覆写 catch 成对复位）。 */
    @Nullable
    private BlockPos probeTarget;

    public WaiterCollectTask(int maxInterval, float movementSpeed, double closeEnoughDist) {
        super(ImmutableMap.of(ModEntities.WALK_TARGET.get(), MemoryStatus.VALUE_ABSENT),
                maxInterval, 60);
        this.movementSpeed = movementSpeed;
        this.closeEnoughDistSqr = closeEnoughDist * closeEnoughDist;
    }

    @Override
    public String getUID() {
        return UID;
    }

    @Override
    protected boolean checkExtraStartConditions(ServerLevel level, EntityMaid maid) {
        try {
            if (!super.checkExtraStartConditions(level, maid)) {
                return false;
            }
            // 排班分线闸（家族形态同 WaiterPlateTask :69-73 R2-fix F-9230：machine==null 不拦=
            // 「无板默认启用」0.3.x 语义由 isScheduleBoardEnabled 内承载——null 机=无锚直 false；
            // R2-fix T3 同族：绑店单源对齐 Neo :104——多店相邻闸读邻店失准病灶除根）
            var machine = OtcFaces.waiterPairedMachine(level, maid);
            if (machine == null) {
                return false; // 未绑店/未配对=纯前置店零动作
            }
            if (!ScheduleBoardBlockEntity.isScheduleBoardEnabled(level,
                    machine.getBlockPos(), ScheduleBoardBlockEntity.SCHED_AUTO_COLLECT)) {
                return false;
            }
            BlockPos plate = findDirtyPlate(level, maid, machine);
            if (plate == null) {
                return false;
            }
            this.probeTarget = plate; // T2 批B-2/F-9342 瞬态目标记录（start 只消费）
            return true;
        } catch (Throwable t) {
            resetProbeState();
            logGuard(level, "check", t);
            return false; // 本拍不启动
        }
    }

    @Override
    protected void start(ServerLevel level, EntityMaid maid, long gameTime) {
        try {
            BlockPos platePos = this.probeTarget;
            if (platePos == null) {
                return; // T2 批B-2/F-9342 check 同拍已核（Behavior.tryStart check 真后同次调用内紧接
                // start，中间零游戏状态变化——重解析零正确性价值）漂移瞬态臂零动作自愈
            }
            // T2 批B-1/T3/F-9340 持锁：fork 行为入口写 TARGET_POS（即时动作臂先持锁再动作；stop 尾
            // 与 WALK_TARGET 双清并列释放）
            maid.getBrain().setMemory(ModEntities.TARGET_POS.get(), new BlockPosTracker(platePos));
            if (isCloseEnough(maid, platePos)) {
                collectNow(level, maid, platePos);
            } else {
                MemoryUtil.setWalkAndLookTargetMemories(maid, platePos, platePos,
                        this.movementSpeed, 0);
            }
        } catch (Throwable t) {
            resetProbeState();
            logGuard(level, "start", t);
        }
    }

    @Override
    protected boolean canStillUse(ServerLevel level, EntityMaid maid, long gameTime) {
        try {
            BlockPos target = walkTargetOf(maid);
            return target != null && !isCloseEnough(maid, target);
        } catch (Throwable t) {
            resetProbeState();
            logGuard(level, "canStillUse", t);
            return false; // 行为自然 stop
        }
    }

    @Override
    protected void tick(ServerLevel level, EntityMaid maid, long gameTime) {
        try {
            if (gameTime % 10L == 0L) {
                BlockPos pos = walkTargetOf(maid);
                if (pos != null) {
                    MemoryUtil.setIfAbsent(maid, MemoryModuleType.WALK_TARGET,
                            new WalkTarget(pos, this.movementSpeed, 0));
                }
            }
        } catch (Throwable t) {
            resetProbeState();
            logGuard(level, "tick", t);
        }
    }

    /**
     * 记忆键配对面（F-9137，同 ChefTakeOrderTask 注）：写=start/tick；读=canStillUse/
     * walkTargetOf/stop 到点臂；清=stop 双清（vanilla+自定义锚键——锚键宿主无清理方，
     * 不双清=同一 Brain 生命周期内锁恒闭）；锁=入口 VALUE_ABSENT（自定义锚键）；持锁=
     * TARGET_POS 写臂（T2 批B-1/F-9340 同面直迁——start 写、stop 与双清并列释放）。
     */
    @Override
    protected void stop(ServerLevel level, EntityMaid maid, long gameTime) {
        try {
            BlockPos target = walkTargetOf(maid);
            if (target != null && isCloseEnough(maid, target)) {
                collectNow(level, maid, target);
            }
        } catch (Throwable t) {
            resetProbeState();
            logGuard(level, "stop", t); // 记忆双清在 catch 外必达（状态配对纪律）
        }
        this.probeTarget = null; // T2 批B-2/F-9342 瞬态复位（stop 尾，照 Pack:235-252）
        maid.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
        maid.getBrain().eraseMemory(ModEntities.WALK_TARGET.get());
        maid.getBrain().eraseMemory(ModEntities.TARGET_POS.get()); // T2 批B-1/F-9340 持锁释放（start 写 TARGET_POS→stop 释）
        maid.setDeltaMovement(Vec3.ZERO);
    }

    /**
     * 收盘动作点：可收复检（竞态面）→模拟插入预判→setPlateStack(EMPTY)→removeBlock
     * →实插（OTC useWithoutItem 序复刻——先 EMPTY 后 removeBlock=onRemove 不掉落守恒；
     * F-9253 拆除失败臂=返回值 false 回塞恢复盘位原态+WARN 下窗重试，不实插背包）。
     */
    private void collectNow(ServerLevel level, EntityMaid maid, BlockPos platePos) {
        if (!(level.getBlockEntity(platePos) instanceof FoodPlateBlockEntity plateBe)) {
            return; // 盘位消失/已非盘（玩家代收等竞态）——零动作下窗重扫
        }
        ItemStack stack = plateBe.getPlateStack();
        if (plateBe.isEatingSequenceActive() || stack.isEmpty() || !isDirtyPlate(stack)) {
            return; // 进食中/未吃盘/栈空——零动作（只收吃完脏盘，见类注三件套）
        }
        IItemHandler inv = maid.getAvailableInv(false);
        if (!ItemHandlerHelper.insertItemStacked(inv, stack.copy(), true).isEmpty()) {
            warnThrottled(level, maid, "背包放不下脏盘（盘留桌下窗重试）");
            return;
        }
        plateBe.setPlateStack(ItemStack.EMPTY);
        boolean removed = level.removeBlock(platePos, false);
        if (!removed) {
            // F-9253：拆除失败=区块态竞态窄面——回塞恢复盘位原态+WARN 下窗重试（不实插）；
            // 保持先 EMPTY 后 removeBlock 序不变（颠倒会让 onRemove 见非空栈掉落=双份掉落）
            plateBe.setPlateStack(stack);
            warnThrottled(level, maid, "盘位拆除未生效（区块态竞态——盘留桌下窗重试）");
            return;
        }
        ItemStack left = ItemHandlerHelper.insertItemStacked(inv, stack, false);
        if (!left.isEmpty()) {
            // 预判后竞态防御臂（主线程同窗理论不可达——守恒掉落保底非静默）
            maid.spawnAtLocation(left);
            warnThrottled(level, maid, "收盘实插残量（掉落保底）");
            LOGGER.info("[mrb] 收盘完成（残量掉落保底）：plate={} left={}",
                    platePos.toShortString(), left.getCount());
            return;
        }
        maid.swing(InteractionHand.OFF_HAND);
        LOGGER.info("[mrb] 收盘入背包：plate={}", platePos.toShortString());
    }

    /**
     * 可收脏盘发现（F-9241 主改：机锚圈扫回归计划原稿口径——交付改两区扫=未申报收窄，
     * OTC 堂食盘位=顾客椅位邻位结构性不在厨房两区）：chunk 单遍扫（F-9162 既有模式——
     * getNearbyScheduleBoard 同款，禁 33³ 逐点扫复刻先例）扫 FoodPlateBlockEntity。
     * T2 批B-1/T6(ii)/F-9344 同面直迁（Neo 单源）：判据腿收编 acceptCollectCandidate 单源
     * （R18）。宿主差申报：Neo 形态含非 ServerLevel 逐格防御回落分支（findNearbyStation
     * 客户端兜底先例）——本线签名恒 ServerLevel，同型 instanceof 模式 Java 17 编译器拒
     * 〔模式类型=表达式类型子型〕，回落分支不可达故不落（Neo Java 21 同型容忍）。
     * 发现面与 zone 解耦（F-9245-Collect 消解路径——无执照/未划区侍者照常收盘；
     * 扫不到盘=真无盘非静默，不需 WARN）。
     */
    @Nullable
    private BlockPos findDirtyPlate(ServerLevel level, EntityMaid maid,
            OrderMachineBlockEntity machine) {
        BlockPos anchor = machine.getBlockPos();
        BlockPos best = null;
        int minCX = (anchor.getX() - COLLECT_SCAN_RADIUS) >> 4;
        int maxCX = (anchor.getX() + COLLECT_SCAN_RADIUS) >> 4;
        int minCZ = (anchor.getZ() - COLLECT_SCAN_RADIUS) >> 4;
        int maxCZ = (anchor.getZ() + COLLECT_SCAN_RADIUS) >> 4;
        for (int cx = minCX; cx <= maxCX; cx++) {
            for (int cz = minCZ; cz <= maxCZ; cz++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) {
                    continue; // 未加载，跳过（与逐格扫 isLoaded=false 落选等价）
                }
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    if (!(be instanceof FoodPlateBlockEntity)) {
                        continue; // 可收脏盘恒为盘位 BE（谓词的 BE 面预滤）
                    }
                    best = acceptCollectCandidate(level, maid, anchor, be.getBlockPos(), best);
                }
            }
        }
        return best;
    }

    /**
     * 收盘候选判据腿（T2 批B-1/T6(ii)/F-9344 同面直迁——chunk BE 表扫与逐格回落两形态
     * 共用单源 R18：圆判据+垂直界+可收三件套+归属判据+最近者胜；严格更近才替换=原
     * bestDist 语义）。归属判据保持本线 2 参无界形态=宿主差申报（Neo 四参圆柱界属
     * 055c 归属域批未迁面不随批）。
     */
    @Nullable
    private BlockPos acceptCollectCandidate(ServerLevel level, EntityMaid maid, BlockPos anchor,
            BlockPos pos, @Nullable BlockPos best) {
        int dx = pos.getX() - anchor.getX();
        int dz = pos.getZ() - anchor.getZ();
        if (dx * dx + dz * dz > (double) COLLECT_SCAN_RADIUS * COLLECT_SCAN_RADIUS) {
            return best; // 圆判据（OTC 椅位圈 24/±8+盘位偏移推导：水平圆 25，F-9258）
        }
        if (Math.abs(pos.getY() - anchor.getY()) > COLLECT_SCAN_Y_RANGE) {
            return best; // 垂直界（|dy|<=9，F-9258 同源）
        }
        if (!(level.getBlockEntity(pos) instanceof FoodPlateBlockEntity plateBe)) {
            return best; // BE 面预滤（逐格回落腿；chunk 腿已 instanceof 预滤）
        }
        ItemStack stack = plateBe.getPlateStack();
        if (plateBe.isEatingSequenceActive() || stack.isEmpty() || !isDirtyPlate(stack)) {
            return best; // 可收三件套（进食中/未吃/栈空皆跳过）
        }
        // 归属校验：盘位归属=距其最近配对机==锚机（多店紧邻防抢邻店盘；仅命中盘才查）
        var nearest = OtcFaces.nearestPairedMachine(level, pos);
        if (nearest == null || !nearest.getBlockPos().equals(anchor)) {
            return best;
        }
        if (best != null
                && maid.blockPosition().distSqr(best) <= maid.blockPosition().distSqr(pos)) {
            return best; // 取最近（严格更近才替换）
        }
        return pos.immutable(); // chunk BE 表键/zone 迭代位可为复用实例——best 必 immutable
    }

    /** 瞬态目标复位（状态配对：写=check 解析成功臂，复位=stop 尾+五覆写 guard catch 成对——T2 批B-2/F-9342 照 WaiterPackTask.resetLegState 模板）。 */
    private void resetProbeState() {
        this.probeTarget = null;
    }

    private static boolean isDirtyPlate(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).equals(DIRTY_PLATE_ID);
    }

    /**
     * 五覆写异常守卫（F-9246 防复发规则：catch(Throwable)+logGuard 家族形态——Neo 线
     * 同构对拍；键族=「维度|behavior|UID|guard-face」与业务暂缓 warnThrottled 键面不同
     * 不合并=R26 分句；跨女仆共享节流键=Neo 形态对齐；T2 批B-2/F-9342 后本类有
     * probeTarget 瞬态，五覆写 guard catch 附带复位面=resetProbeState 成对）。
     */
    private static void logGuard(ServerLevel level, String face, Throwable t) {
        if (RuntimeState.get().shouldLog(level.dimension().location() + "|behavior|" + UID
                + "|guard-" + face, level.getGameTime(), WARN_INTERVAL_TICKS)) {
            LOGGER.error("[mrb] 收盘守卫拦截：face={}", face, t);
        }
    }

    @Nullable
    private static BlockPos walkTargetOf(EntityMaid maid) {
        return maid.getBrain().getMemory(ModEntities.WALK_TARGET.get())
                .<BlockPos>map(PositionTracker::currentBlockPosition)
                .orElse(null);
    }

    private boolean isCloseEnough(EntityMaid maid, BlockPos pos) {
        double distHorizontal = PosUtil.distSqrHorizontal(maid, pos);
        double distVertical = Math.abs(maid.getY() - pos.getY());
        return distHorizontal <= this.closeEnoughDistSqr && distVertical <= 4.0D;
    }

    /**
     * 行为告警节流闸（F-9044 三句式单源收编：RuntimeState.shouldLog 按 key 节流；
     * 键族=「维度|behavior|行为 UID|女仆 UUID|cause」，同 ChefTakeOrderTask 注）。
     */
    private static void warnThrottled(ServerLevel level, EntityMaid maid, String cause) {
        if (RuntimeState.get().shouldLog(level.dimension().location() + "|behavior|" + UID
                + "|" + maid.getUUID() + "|" + cause, level.getGameTime(), WARN_INTERVAL_TICKS)) {
            LOGGER.warn("[mrb] 收盘暂缓：cause={}（可见告警非静默回落）", cause);
        }
    }
}
