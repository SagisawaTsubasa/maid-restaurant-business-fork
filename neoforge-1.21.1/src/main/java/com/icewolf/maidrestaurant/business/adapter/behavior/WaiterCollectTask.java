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
import net.minecraft.world.entity.ai.behavior.BlockPosTracker;
import net.minecraft.world.entity.ai.behavior.PositionTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 侍者·收盘（fork 新增线，wiki :519「收盘线（餐桌脏盘→收进侍者背包攒盘）」+:732
 * 机制 4「收盘=堂食链尾段不立独立线」；WP12 主题②洗碗链之收盘尾段新写，Neo 基准线）。
 * 客吃完=FoodPlateBlockEntity 100t 吃毕动画（:65-83）转 plateStack=dirty_plate 脏盘态
 * ——本任务收走脏盘入女仆背包（背包缓冲=收盘线与洗碗线两线交接，wiki :519/:562）。
 *
 * <p>发现面=绑店配对机（{@link OtcFaces#waiterPairedMachine}，F-9221 绑店链单源——
 * 执照绑店→本店核心→锁定配对机；多店相邻防串店=绑店链语义）为中心 25×±9 圆判据体扫
 * FoodPlateBlock 脏盘态（D-1 升圈——OTC 盘位生成全域水平 25=椅位圈 24 含边界+朝向邻格
 * 1（getCustomerPlateDisplayPos=chairPos.relative(facing).above()，OTC 反编译 :1352）
 * /垂直+9=椅位圈 ±8 上界+above；圆判据 dx²+dz² 先于方块读=T3/F-9250 性能腿保形）；
 * 归属判据=盘位最近配对机==锚机（D-1——参照 forge WaiterCollectTask :274-278 形态，
 * 多店紧邻防互收）。可收判据={@link #isCollectibleDirtyPlate} 谓词单源（T3/F-9250
 * 收口——state.hasProperty(STAGE)∧{@link FoodPlateBlock#isDirtyStage}（public static，
 * :59 实证——(stage-1)%4==3 吃毕段）∧BE 非吃动画中∧plateStack=dirty_plate 五判据
 * 一体；幽灵盘〔脏盘态+空 BE 栈〕发现面落选=复选环断根）。</p>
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
 * <p>形态=WaiterPlateTask 同模板：锁键=TARGET_POS VALUE_ABSENT（Neo 1.21.1 家规——
 * T3/F-9340 start 持锁写 TARGET_POS、stop 与 WALK_TARGET 双清并列释放）；
 * 五覆写 catch(Throwable)+logGuard 护栏；排班闸=SCHED_AUTO_COLLECT「收盘」（数据面
 * WP10 已恢复默认开——本批落行为消费点；machine null=跳闸同 WaiterPlateTask 口径）；
 * 入口前置=F-9221 绑店链 gate（无执照/未绑店/店未配对机→收盘不启动——T6/F-9247
 * ChefScheduler 厨师执照门借用的单源替换，纯侍者店结构性死锁根除；脏盘留桌=显式残余
 * 非静默）。实例态＝check→start 同拍传递（probeTarget 瞬态——T5/F-9342，行为实例每女仆
 * 一份〔TaskWaiterMixin createBrainTasks 每次新建〕，stop 尾与五覆写 catch 成对复位）。
 * 音效腿省略=外观面（行为面等价，Restock 先例）。</p>
 */
public class WaiterCollectTask extends MaidCheckRateTask {

    public static final String UID = "MrbCollect";
    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/WaiterCollect");
    private static final long WARN_INTERVAL_TICKS = 200L;
    /**
     * 发现圈水平半径（D-1 收盘线覆盖完备升圈——OTC 盘位生成全域水平可达 25=椅位圈 24
     * 含边界+朝向邻格 1（getCustomerPlateDisplayPos=chairPos.relative(facing).above()，
     * OTC 反编译 :1352）；旧 16=T5/F-9246 归属卫生界收紧面退役——覆盖差=16-25 环带盘位
     * 永久漏收（对拍 D-1），防串店由发现环归属判据承接）。
     */
    public static final int COLLECT_SCAN_RADIUS = 25;
    /** 发现圈垂直半径（椅位圈 ±8 上界+盘位 above 1→+9，D-1 同源；下界 -9 宽一格无害）。 */
    public static final int COLLECT_SCAN_VERTICAL = 9;

    private final float movementSpeed;
    private final double closeEnoughDistSqr;

    /** check→start 同拍瞬态目标（T5/F-9342——照 WaiterPackTask probe 模板：check 解析成功时写，start 只消费；stop 尾与五覆写 catch 成对复位）。 */
    @Nullable
    private BlockPos probeTarget;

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
            // F-9221 绑店链 gate（无执照/未绑店/店未配对机——纯前置店=结构性常态，单源替换
            // T6/F-9247 ChefScheduler 厨师执照门借用；真机 23:54-24:00 窗四差事 100+ 次
            // 暂缓根因消除）。脏盘留桌=显式残余非静默。
            OrderMachineBlockEntity machine = OtcFaces.waiterPairedMachine(level, maid);
            if (machine == null) {
                warnThrottled(level, maid, "no-waiter-zone", "无侍者执照绑店或店未配对机（绑店→核心→配对机链未通——F-9221 单源替换 ChefScheduler 借用），收盘不启动（脏盘留桌待玩家/有照侍者处理）");
                return false;
            }
            if (!ScheduleBoardBlockEntity.isScheduleBoardEnabled(level,
                    machine.getBlockPos(), ScheduleBoardBlockEntity.SCHED_AUTO_COLLECT)) {
                return false;
            }
            BlockPos plate = findDirtyPlate(level, maid, machine);
            if (plate == null) {
                return false;
            }
            this.probeTarget = plate; // T5/F-9342 瞬态目标记录（start 只消费）
            return true;
        } catch (Throwable t) {
            resetProbeState();
            logGuard(level, "check", t);
            return false; // 降级=本拍无差事，不启动行为（guard ERROR 节流留痕——错误必须响）
        }
    }

    @Override
    protected void start(ServerLevel level, EntityMaid maid, long gameTime) {
        try {
            BlockPos target = this.probeTarget;
            if (target == null) {
                return; // T5/F-9342：check 与 start 在同一次 Behavior.tryStart 调用内紧接连跑，
                // 中间零游戏状态变化——check 刚校验过，此处无需重解析；target 为空只可能是
                // 瞬时状态，直接跳过本轮，下一轮 check 自动重探（零动作自恢复）
            }
            // T3/F-9340 持锁：fork 行为入口写 TARGET_POS（查锁不持锁修法——即时动作臂先持锁
            // 再动作=同拍互斥完整；stop 尾与 WALK_TARGET 双清并列释放）
            maid.getBrain().setMemory(ModEntities.TARGET_POS.get(), new BlockPosTracker(target));
            if (isCloseEnough(maid, target)) {
                collectNow(level, maid, target);
            } else {
                MemoryUtil.setWalkAndLookTargetMemories(maid, target, target,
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
            resetProbeState();
            logGuard(level, "tick", t);
        }
    }

    /**
     * 记忆键配对面（三点=F-9137 锁锚分离纪律，WaiterPlateTask 同构）：写=start 走位三写
     * +tick setIfAbsent vanilla 键；读=canStillUse/walkTargetOf/stop 到点臂；清=stop 双清
     * （vanilla 键+自定义锚键）；锁=入口 VALUE_ABSENT（TARGET_POS——T3/F-9340 start 持、stop 释）。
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
            resetProbeState();
            logGuard(level, "stop", t);
        }
        this.probeTarget = null; // T5/F-9342 瞬态复位（stop 尾，照 Pack:235-252）
        maid.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
        maid.getBrain().eraseMemory(ModEntities.WALK_TARGET.get());
        maid.getBrain().eraseMemory(ModEntities.TARGET_POS.get()); // T3/F-9340 持锁释放（start 写 TARGET_POS→stop 释）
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

    /** 瞬态目标复位（状态配对：写=check 解析成功臂，复位=stop 尾+五覆写 guard catch 成对——T5/F-9342 照 WaiterPackTask.resetLegState 模板）。 */
    private void resetProbeState() {
        this.probeTarget = null;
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
     * 脏盘发现（T6(ii)/F-9344 扫描域收口：可收脏盘恒有方块实体——{@link
     * #isCollectibleDirtyPlate} 谓词自身要求 BE 在位——逐格 51×19×51 体扫改「圆柱相交
     * 已载 chunk 的 BE 表扫」，照 {@link JiuhuStationBlockEntity#findNearbyStation} 先例
     * 形态：getChunkNow 不强制加载，未载 chunk 与逐格 isLoaded=false 落选等价；单次从
     * 约 3.7 万格降到几十个 BE）。判据链保形：instanceof FoodPlateBlockEntity 预滤
     * →既有圆判据（dx²+dz²≤COLLECT_SCAN_RADIUS²）+垂直界（|dy|≤COLLECT_SCAN_VERTICAL）
     * →{@link #isCollectibleDirtyPlate} 谓词单源（幽灵盘不选=复选环发现面断根）
     * →归属判据两行原样（钉T1-ATTRIB-CALLSITE 锚）→女仆距最近取其一；非 ServerLevel
     * 分支保留逐格回落（判断书 T6(ii) 照 findNearbyStation:733-746 先例——现签名恒
     * ServerLevel，本分支=防御回落）。machine 形参=check 根解析同源传递（F-9221 绑店链
     * 单次解析复用——T5/F-9342 后本方法仅 check 调用，start 消费 probeTarget 瞬态）。
     */
    @Nullable
    private BlockPos findDirtyPlate(ServerLevel level, EntityMaid maid,
            OrderMachineBlockEntity machine) {
        BlockPos center = machine.getBlockPos();
        if (level instanceof ServerLevel serverLevel) {
            BlockPos best = null;
            int minCX = (center.getX() - COLLECT_SCAN_RADIUS) >> 4;
            int maxCX = (center.getX() + COLLECT_SCAN_RADIUS) >> 4;
            int minCZ = (center.getZ() - COLLECT_SCAN_RADIUS) >> 4;
            int maxCZ = (center.getZ() + COLLECT_SCAN_RADIUS) >> 4;
            for (int cx = minCX; cx <= maxCX; cx++) {
                for (int cz = minCZ; cz <= maxCZ; cz++) {
                    LevelChunk chunk = serverLevel.getChunkSource().getChunkNow(cx, cz);
                    if (chunk == null) {
                        continue; // 未载区块跳过（与逐格扫 isLoaded=false 落选等价）
                    }
                    for (BlockEntity be : chunk.getBlockEntities().values()) {
                        if (!(be instanceof FoodPlateBlockEntity)) {
                            continue; // 可收脏盘恒为盘位 BE（谓词五判据的 BE 面预滤）
                        }
                        best = acceptCollectCandidate(level, maid, center, be.getBlockPos(), best);
                    }
                }
            }
            return best;
        }
        // 非 ServerLevel 逐格回落（判断书 T6(ii) 保留分支——照 findNearbyStation 客户端
        // 兜底形态；圆/垂直判据在候选腿单源内复用）
        BlockPos best = null;
        for (BlockPos pos : BlockPos.betweenClosed(
                center.offset(-COLLECT_SCAN_RADIUS, -COLLECT_SCAN_VERTICAL, -COLLECT_SCAN_RADIUS),
                center.offset(COLLECT_SCAN_RADIUS, COLLECT_SCAN_VERTICAL, COLLECT_SCAN_RADIUS))) {
            if (!level.isLoaded(pos)) {
                continue;
            }
            best = acceptCollectCandidate(level, maid, center, pos, best);
        }
        return best;
    }

    /**
     * 收盘候选判据腿（T6(ii)/F-9344——chunk BE 表扫与逐格回落两形态共用单源 R18：
     * 圆判据+垂直界+{@link #isCollectibleDirtyPlate} 谓词+归属判据两行（钉
     * T1-ATTRIB-CALLSITE 锚原样）+女仆距最近取其一；严格更近才替换=原 bestDist 语义）。
     */
    @Nullable
    private BlockPos acceptCollectCandidate(ServerLevel level, EntityMaid maid, BlockPos center,
            BlockPos pos, @Nullable BlockPos best) {
        int dx = pos.getX() - center.getX();
        int dz = pos.getZ() - center.getZ();
        if (dx * dx + dz * dz > COLLECT_SCAN_RADIUS * COLLECT_SCAN_RADIUS) {
            return best; // 圆判据（T3/F-9250 性能腿——省角区谓词读）
        }
        if (Math.abs(pos.getY() - center.getY()) > COLLECT_SCAN_VERTICAL) {
            return best; // 垂直界（±9——发现盒垂直轴，D-1 同源）
        }
        if (!isCollectibleDirtyPlate(level, pos)) {
            // T3/F-9250：复选前用与发现阶段同一个「可收脏盘」判定再查一遍——空壳脏盘
            // （看着是脏盘、内容为空）不选，防止收盘白跑一趟
            return best;
        }
        // D-1 归属判据：盘位归属=距其最近配对机==锚机（多店紧邻防抢邻店盘；域=发现盒
        // 双轴派生——R1-fix T3 四参签名锁定，zone 圆柱默认重载（24/8——D-13 拍板）仅其余四消费者用）
        OrderMachineBlockEntity nearest = OtcFaces.nearestPairedMachine(level, pos,
                (double) COLLECT_SCAN_RADIUS * COLLECT_SCAN_RADIUS, COLLECT_SCAN_VERTICAL);
        if (nearest == null || !nearest.getBlockPos().equals(center)) {
            return best;
        }
        if (best != null
                && maid.blockPosition().distSqr(best) <= maid.blockPosition().distSqr(pos)) {
            return best; // 取最近（严格更近才替换）
        }
        return pos.immutable(); // BE 表键/zone 迭代位可为复用实例——best 必 immutable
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
            LOGGER.warn("[mrb] 收盘暂缓：{}", detail);
        }
    }
}
