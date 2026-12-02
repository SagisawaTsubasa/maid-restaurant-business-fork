package com.icewolf.maidrestaurant.business.adapter.behavior;

import cn.breezeth.ordertocook.block.FoodPlateBlock;
import cn.breezeth.ordertocook.block.entity.FoodPlateBlockEntity;
import cn.breezeth.ordertocook.block.entity.OrderMachineBlockEntity;
import cn.breezeth.ordertocook.registry.ModItems;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.google.common.collect.ImmutableMap;
import com.icewolf.maidrestaurant.business.adapter.block.ScheduleBoardBlockEntity;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.OtcFaces;
import com.icewolf.maidrestaurant.business.adapter.config.GlobalConfig;
import com.icewolf.maidrestaurant.business.domain.RuntimeState;
import com.mastermarisa.maid_restaurant.init.ModEntities;
import com.mastermarisa.maid_restaurant.maid.behavior.base.MaidCheckRateTask;
import com.mastermarisa.maid_restaurant.utils.InvUtil;
import com.mastermarisa.maid_restaurant.utils.MemoryUtil;
import com.mastermarisa.maid_restaurant.utils.PosUtil;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.behavior.PositionTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 侍者·收盘（fork 新增线，wiki :519「收盘线（餐桌脏盘→收进侍者背包攒盘）」+:732
 * 机制 4「收盘=堂食链尾段不立独立线」；WP12 主题②洗碗链之收盘尾段新写，Neo 基准线）。
 * 客吃完=FoodPlateBlockEntity 100t 吃毕动画（:65-83）转 plateStack=dirty_plate 脏盘态
 * ——本任务收走脏盘入女仆背包（背包缓冲=收盘线与洗碗线两线交接，wiki :519/:562）。
 *
 * <p>发现面=最近配对机（{@link OtcFaces#nearestPairedMachine}，未配对店返 null 常态零
 * WARN）为中心 24×±8 格体扫 FoodPlateBlock 脏盘态（水平 24=OTC findEmptyChair :226
 * 客 spawn 圈同值、垂直 ±8=:228-229 同值；shortcut: 区圈外脏盘不发现，<何时升级>=
 * 施工定⑪ 店界/定位链落地批改按 zone）。脏盘态判定=state.hasProperty(STAGE)∧
 * {@link FoodPlateBlock#isDirtyStage}（public static，:59 实证——(stage-1)%4==3 吃毕
 * 段）∧BE 非吃动画中（isEatingSequenceActive=false 双保险——该态时 eatingTicks 已=-1
 * 〔FoodPlateBlockEntity :78〕，plateStack 恒=dirty_plate）。</p>
 *
 * <p>动作面=镜像 OTC FoodPlateBlock.useWithoutItem 收取序（:113-157，fork 自写无
 * Player 通道——0.3 DishwashingBridge.collectDirtyPlate 的 FakePlayer 通道 V5 采纳账
 * 明确不采纳〔0.5.6 采纳账不采纳 6〕，反射通道 DS I-8 仅限探针）：读 BE getPlateStack
 * （:40 public）→dirty_plate 入女仆背包（InvUtil.getItemToMaid :275 public——满则脚边
 * 掉落可见）→setPlateStack(EMPTY)（:52 public——先清后拆=onRemove :160-175 不二次
 * 掉落，防双份）→removeBlock。内容闸=拆前复查 isDirtyStage+plateStack（途中漂移
 * 零动作自愈，WaiterRestockTask arrive 内容闸 F-9231 同族）。早取 penalty（triggerEarly
 * TakePenalty :151-153）不触发=结构性豁免（只收吃毕脏盘态，动画态不选）。</p>
 *
 * <p>形态=WaiterPlateTask 同模板：锁键=TARGET_POS VALUE_ABSENT（Neo 1.21.1 家规）；
 * 五覆写 catch(Throwable)+logGuard 护栏；排班闸=SCHED_AUTO_COLLECT「收盘」（数据面
 * WP10 已恢复默认开——本批落行为消费点；machine null=跳闸同 WaiterPlateTask 口径）。
 * 实例无状态（跨女仆共享安全）。音效腿省略=外观面（行为面等价，Restock 先例）。</p>
 */
public class WaiterCollectTask extends MaidCheckRateTask {

    public static final String UID = "MrbCollect";
    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/WaiterCollect");
    private static final long WARN_INTERVAL_TICKS = 200L;
    /** 发现圈水平半径（OTC OrderNpcManager.findEmptyChair :226 radius=24 实证同值——客活动圈）。 */
    public static final int COLLECT_SCAN_RADIUS = 24;
    /** 发现圈垂直半径（同 :228-229 minY/maxY ±8 同值）。 */
    public static final int COLLECT_SCAN_VERTICAL = 8;

    private final float movementSpeed;
    private final double closeEnoughDistSqr;

    public WaiterCollectTask(int maxInterval, float movementSpeed, double closeEnoughDist) {
        super(ImmutableMap.of(ModEntities.TARGET_POS.get(), MemoryStatus.VALUE_ABSENT),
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
            OrderMachineBlockEntity machine = OtcFaces.nearestPairedMachine(level, maid.blockPosition());
            if (machine != null && !ScheduleBoardBlockEntity.isScheduleBoardEnabled(level,
                    machine.getBlockPos(), ScheduleBoardBlockEntity.SCHED_AUTO_COLLECT)) {
                return false;
            }
            return findDirtyPlate(level, maid) != null;
        } catch (Throwable t) {
            logGuard(level, "check", t);
            return false; // 降级=本拍无差事，不启动行为（guard ERROR 节流留痕——错误必须响）
        }
    }

    @Override
    protected void start(ServerLevel level, EntityMaid maid, long gameTime) {
        try {
            BlockPos target = findDirtyPlate(level, maid);
            if (target == null) {
                return;
            }
            if (isCloseEnough(maid, target)) {
                collectNow(level, maid, target);
            } else {
                MemoryUtil.setWalkAndLookTargetMemories(maid, target, target,
                        this.movementSpeed, 0);
            }
        } catch (Throwable t) {
            logGuard(level, "start", t);
        }
    }

    @Override
    protected boolean canStillUse(ServerLevel level, EntityMaid maid, long gameTime) {
        try {
            BlockPos target = walkTargetOf(maid);
            return target != null && !isCloseEnough(maid, target);
        } catch (Throwable t) {
            logGuard(level, "canStillUse", t);
            return false; // 降级=本拍不续，行为自然 stop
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
            logGuard(level, "tick", t);
        }
    }

    /**
     * 记忆键配对面（三点=F-9137 锁锚分离纪律，WaiterPlateTask 同构）：写=start 走位三写
     * +tick setIfAbsent vanilla 键；读=canStillUse/walkTargetOf/stop 到点臂；清=stop 双清
     * （vanilla 键+自定义锚键）；锁=入口 VALUE_ABSENT（TARGET_POS）。
     */
    @Override
    protected void stop(ServerLevel level, EntityMaid maid, long gameTime) {
        try {
            BlockPos target = walkTargetOf(maid);
            if (target != null && isCloseEnough(maid, target)
                    && level.getBlockEntity(target) instanceof FoodPlateBlockEntity) {
                collectNow(level, maid, target);
            }
        } catch (Throwable t) {
            logGuard(level, "stop", t);
        }
        maid.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
        maid.getBrain().eraseMemory(ModEntities.WALK_TARGET.get());
        maid.setDeltaMovement(Vec3.ZERO);
    }

    // ============ 单点护栏（Neo 线行为类 T1/R3fix 纪律——WaiterPlateTask 同构；无字段态纯日志）============

    /** 护栏日志（键与文案按消费面分句 R26——face=五覆写名；禁静默吞）。 */
    private void logGuard(ServerLevel level, String face, Throwable t) {
        String key = level.dimension().location() + "|behavior|" + UID + "|guard-" + face;
        if (RuntimeState.get().shouldLog(key, level.getGameTime(), WARN_INTERVAL_TICKS)) {
            LOGGER.error("[mrb] WaiterCollectTask {} 面异常拦截（行为终止）", face, t);
        }
    }

    /**
     * 收取动作点（镜像 useWithoutItem 收取序 :119-156）：内容闸（isDirtyStage+BE 非吃
     * 动画+plateStack 恒=dirty_plate）→入女仆包→清 plateStack→拆方块（先清后拆=onRemove
     * 不双份）；内容闸否决=零动作自愈（F-9231 同族——途中被玩家收走/方块漂移）。
     */
    private void collectNow(ServerLevel level, EntityMaid maid, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof FoodPlateBlock)
                || !state.hasProperty(FoodPlateBlock.STAGE)
                || !FoodPlateBlock.isDirtyStage(state.getValue(FoodPlateBlock.STAGE))) {
            return; // 内容闸：途中被收/漂移——零动作自愈
        }
        if (!(level.getBlockEntity(pos) instanceof FoodPlateBlockEntity plateBe)
                || plateBe.isEatingSequenceActive()) {
            return; // 内容闸：动画中不收（早取语义排除）
        }
        ItemStack plateStack = plateBe.getPlateStack();
        if (plateStack.isEmpty()
                || !plateStack.is(ModItems.DIRTY_PLATE.get())) {
            warnThrottled(level, maid, "plate-stack-mismatch",
                    "脏盘态方块内 plateStack 非 dirty_plate（OTC 语义漂移，跳过防误收）pos=" + pos.toShortString());
            return;
        }
        InvUtil.getItemToMaid(maid, plateStack.copy());
        plateBe.setPlateStack(ItemStack.EMPTY);
        level.removeBlock(pos, false);
        maid.swing(InteractionHand.OFF_HAND);
        if (GlobalConfig.verboseLog()
                && RuntimeState.get().shouldLog(level.dimension().location() + "|behavior|" + UID
                        + "|collect-done|" + maid.getUUID(), level.getGameTime(), 60L)) {
            LOGGER.info("[mrb] [verbose] 收盘完成 pos={} maid={}", pos.toShortString(), maid.getUUID());
        }
    }

    /**
     * 脏盘发现：最近配对机 24×±8 格体扫 FoodPlateBlock 脏盘态（BlockPos.betweenClosed
     * 产出可复用 MutableBlockPos——best 必 immutable()）；无配对机=返 null（常态零 WARN）。
     */
    @Nullable
    private BlockPos findDirtyPlate(ServerLevel level, EntityMaid maid) {
        OrderMachineBlockEntity machine = OtcFaces.nearestPairedMachine(level, maid.blockPosition());
        if (machine == null) {
            return null;
        }
        BlockPos center = machine.getBlockPos();
        BlockPos best = null;
        double bestDist = Double.MAX_VALUE;
        for (BlockPos pos : BlockPos.betweenClosed(
                center.offset(-COLLECT_SCAN_RADIUS, -COLLECT_SCAN_VERTICAL, -COLLECT_SCAN_RADIUS),
                center.offset(COLLECT_SCAN_RADIUS, COLLECT_SCAN_VERTICAL, COLLECT_SCAN_RADIUS))) {
            if (!level.isLoaded(pos)) {
                continue;
            }
            BlockState state = level.getBlockState(pos);
            if (!(state.getBlock() instanceof FoodPlateBlock)
                    || !state.hasProperty(FoodPlateBlock.STAGE)
                    || !FoodPlateBlock.isDirtyStage(state.getValue(FoodPlateBlock.STAGE))) {
                continue;
            }
            double d = maid.blockPosition().distSqr(pos);
            if (d < bestDist) {
                bestDist = d;
                best = pos.immutable();
            }
        }
        return best;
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
     * 行为告警节流闸（F-9044 三句式单源收编+F-8302 键文分离：RuntimeState.shouldLog 按
     * causeKey 节流；键族=「维度|behavior|行为 UID|女仆 UUID|causeKey」稳定字面量，动点
     * counter 只进 detail，同 WaiterRestockTask 注）。
     */
    private static void warnThrottled(ServerLevel level, EntityMaid maid, String causeKey,
            String detail) {
        String key = level.dimension().location() + "|behavior|" + UID
                + "|" + maid.getUUID() + "|" + causeKey;
        if (RuntimeState.get().shouldLog(key, level.getGameTime(), WARN_INTERVAL_TICKS)) {
            LOGGER.warn("[mrb] 收盘暂缓：{}（可见告警非静默回落）", detail);
        }
    }
}
