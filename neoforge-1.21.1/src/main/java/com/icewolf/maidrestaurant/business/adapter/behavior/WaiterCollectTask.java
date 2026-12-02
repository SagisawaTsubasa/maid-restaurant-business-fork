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
import com.mastermarisa.maid_restaurant.utils.ChefScheduler;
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
 * WARN）为中心 16×±8 圆判据体扫 FoodPlateBlock 脏盘态（水平 16=T5/F-9246 归属卫生界
 * 收紧=OtcFaces.ATTRIBUTION_RADIUS_SQR 派生单源；圆判据 dx²+dz² 先于方块读=OTC
 * findEmptyChair :226-242 同形态 T3/F-9250 性能腿，垂直 ±8=:228-229 同值；
 * shortcut: 盘无归属标签，16 格=归属卫生界收紧非精确限店（<32 格双店仍可能互扫重叠）,
 * <何时升级>=施工定⑪ 店界/定位链批；区圈外脏盘不发现同挂⑪）。可收判据=
 * {@link #isCollectibleDirtyPlate} 谓词单源（T3/F-9250 收口——state.hasProperty(STAGE)∧
 * {@link FoodPlateBlock#isDirtyStage}（public static，:59 实证——(stage-1)%4==3 吃毕
 * 段）∧BE 非吃动画中∧plateStack=dirty_plate 五判据一体；幽灵盘〔脏盘态+空 BE 栈〕
 * 发现面落选=复选环断根）。</p>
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
 * WP10 已恢复默认开——本批落行为消费点；machine null=跳闸同 WaiterPlateTask 口径）；
 * 执照面前置=T6/F-9247（prep/storage zone 均无则收盘不启动——洗碗链入口与 Wash/Restock
 * 执照面同口径，脏盘留桌=显式残余非静默）。实例无状态（跨女仆共享安全）。音效腿省略=
 * 外观面（行为面等价，Restock 先例）。</p>
 */
public class WaiterCollectTask extends MaidCheckRateTask {

    public static final String UID = "MrbCollect";
    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/WaiterCollect");
    private static final long WARN_INTERVAL_TICKS = 200L;
    /** 发现圈水平半径（T5/F-9246 归属卫生界收紧=OtcFaces.ATTRIBUTION_RADIUS_SQR 派生 16 格——禁复制字面量 R18 单源；OTC findEmptyChair :226 原 24 收紧）。 */
    public static final int COLLECT_SCAN_RADIUS = (int) Math.sqrt(OtcFaces.ATTRIBUTION_RADIUS_SQR);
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
            // T6/F-9247 执照面前置（Wash findWasher/Restock find 族同口径——收盘是洗碗链入口，
            // 洗碗链有执照面则入口同面；纯侍者收盘无洗碗出口=脏盘留桌，F-9221 同族挂账不清偿本体）
            if (ChefScheduler.getPrepZone(maid) == null && ChefScheduler.getStorageZone(maid) == null) {
                warnThrottled(level, maid, "no-chef-zone", "无厨师执照或工作区未设（prep/storage zone 均无），收盘不启动（纯侍者收盘无洗碗出口——F-9221 同族挂账，脏盘留桌待有执照侍者/玩家处理）");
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
     * 收取动作点（镜像 useWithoutItem 收取序 :119-156）：拆前复查={@link
     * #isCollectibleDirtyPlate} 谓词单源（T3/F-9250 收口——发现面同谓词，途中漂移/幽灵盘
     * 零动作自愈 F-9231 同族）→入女仆包→清 plateStack→拆方块（先清后拆=onRemove 不双份）。
     * plate-stack-mismatch WARN 随谓词收口退役（偏差申报：复选环断根后该观测面失锚——幽灵
     * 盘不进 discover；BE 缺失臂零 WARN 保留防假警=F-9250 判断书口径）。
     */
    private void collectNow(ServerLevel level, EntityMaid maid, BlockPos pos) {
        if (!isCollectibleDirtyPlate(level, pos)) {
            return; // 内容闸：途中漂移/幽灵盘——零动作自愈（T3/F-9250 谓词单源）
        }
        FoodPlateBlockEntity plateBe = (FoodPlateBlockEntity) level.getBlockEntity(pos);
        ItemStack plateStack = plateBe.getPlateStack();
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
     * 可收脏盘判据单源（T3/F-9250 收口——发现面与拆前复查同谓词 R18：FoodPlateBlock+
     * STAGE dirty 段+BE 存在且非吃动画+plateStack=dirty_plate 五判据一体；幽灵盘〔脏盘态
     * +空 BE 栈——FoodPlateBlockEntity.loadAdditional 缺 PlateStack 键回落 EMPTY :120-130
     * 机制通道〕发现面落选=复选环断根）。静默 boolean=零动作自愈面（BE 缺失/动画臂零
     * WARN 保留——到点漂移自愈常态，不设新 WARN 防假警 R22）。
     */
    static boolean isCollectibleDirtyPlate(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof FoodPlateBlock)
                || !state.hasProperty(FoodPlateBlock.STAGE)
                || !FoodPlateBlock.isDirtyStage(state.getValue(FoodPlateBlock.STAGE))) {
            return false;
        }
        if (!(level.getBlockEntity(pos) instanceof FoodPlateBlockEntity plateBe)
                || plateBe.isEatingSequenceActive()) {
            return false;
        }
        ItemStack plateStack = plateBe.getPlateStack();
        return !plateStack.isEmpty() && plateStack.is(ModItems.DIRTY_PLATE.get());
    }

    /**
     * 脏盘发现：最近配对机 16×±8 圆判据体扫（T5/F-9246 半径收紧+T3/F-9250 圆判据先于
     * 方块读——OTC findEmptyChair :226-242 同形态省角区方块读；BlockPos.betweenClosed
     * 产出可复用 MutableBlockPos——best 必 immutable()）；可收判据=
     * {@link #isCollectibleDirtyPlate} 谓词单源（幽灵盘不选=复选环发现面断根）；
     * 无配对机=返 null（常态零 WARN）。
     * shortcut: 逐格扫描=模板形态, <何时升级>=施工定⑪ 定位链批（zone/客位索引化或
     * chunk getBlockEntities 遍历）。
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
            int dx = pos.getX() - center.getX();
            int dz = pos.getZ() - center.getZ();
            if (dx * dx + dz * dz > COLLECT_SCAN_RADIUS * COLLECT_SCAN_RADIUS) {
                continue; // 圆判据（T3/F-9250 性能腿——省角区 ~21% 方块读）
            }
            if (!level.isLoaded(pos)) {
                continue;
            }
            if (!isCollectibleDirtyPlate(level, pos)) {
                continue; // T3/F-9250 谓词收口——幽灵盘不选，复选环发现面断根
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
