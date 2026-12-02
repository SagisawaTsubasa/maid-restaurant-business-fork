package com.icewolf.maidrestaurant.business.adapter.behavior;

import cn.breezeth.ordertocook.block.entity.OrderMachineBlockEntity;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.google.common.collect.ImmutableMap;
import com.icewolf.maidrestaurant.business.adapter.block.ScheduleBoardBlockEntity;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.GreetBridge;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.OtcFaces;
import com.icewolf.maidrestaurant.business.adapter.config.GlobalConfig;
import com.icewolf.maidrestaurant.business.domain.RuntimeState;
import com.mastermarisa.maid_restaurant.init.ModEntities;
import com.mastermarisa.maid_restaurant.maid.behavior.base.MaidCheckRateTask;
import com.mastermarisa.maid_restaurant.utils.MemoryUtil;
import com.mastermarisa.maid_restaurant.utils.PosUtil;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.behavior.PositionTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 侍者·接待（fork 新增线，wiki 0.5.4 工作线总表「接待（fork 新增）」——OTC 客流到店
 * →走向迎接→复刻 OTC 玩家右键接待语义；WP12 主题①新写，Neo 基准线）。动作点=
 * {@link GreetBridge#greet}（compat.otc 桥唯一接触面，wiki :516 迎宾拍板形态）。
 *
 * <p>形态=前置白拿基类 {@link MaidCheckRateTask} 子类，挂载=TaskWaiter
 * {@code createBrainTasks} 注入（DS I-9），WaiterPlateTask 同模板。发现面=最近配对机
 * （{@link OtcFaces#nearestPairedMachine}，未配对店=纯前置店零动作不 WARN——OTC walk-in
 * 客只在配对语境出生）为中心 AABB 扫 {@code otc_walkin} 待接待客，半径 24=OTC
 * findEmptyChair（OrderNpcManager :226）客 spawn 圈同值——客必在该圈内，方角差集=发现
 * 面宽容无碍（动作面有 awaitingGreet 精确闸）。排班闸=SCHED_AUTO_ACCEPT「自动接单」
 * （数据面 WP10 已恢复，默认关=店主显式开——本批落行为消费点；闸锚=最近配对机，
 * machine null=跳闸与 isScheduleBoardEnabled 无板默认启用语义一致，WaiterPlateTask
 * 同口径）。客流到店→走向迎接→到点接待（纸入女仆包）——本任务只到「纸入包」为止
 * （wiki :559 迎宾腿流程终点；纸落执行位后续=机制 2 既有面承接）。</p>
 *
 * <p>锁键=TARGET_POS VALUE_ABSENT（Neo 1.21.1 家规——上游行为全家同键=同优先级互斥
 * 显式第二道闸）；五覆写 catch(Throwable)+logGuard 护栏（Neo T1/R3fix 纪律）；
 * warnThrottled F-8302 键文分离；verbose 开关=GlobalConfig.verboseLog()。实例无状态
 * （跨女仆共享安全）。走位中客移动/消失=stop 到点臂原地重发现（空=静默终结，常态
 * 竞态——另一女仆先接/客过期 despawn，checkWalkInDespawn 12000t 既有面兜底）。</p>
 */
public class WaiterGreetTask extends MaidCheckRateTask {

    public static final String UID = "MrbGreet";
    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/WaiterGreet");
    private static final long WARN_INTERVAL_TICKS = 200L;
    /** 发现圈水平半径（OTC OrderNpcManager.findEmptyChair :226 radius=24 实证同值——客 spawn 圈）。 */
    public static final int GREET_SCAN_RADIUS = 24;
    /** 发现圈垂直半径（同 :228-229 minY/maxY ±8 同值）。 */
    public static final int GREET_SCAN_VERTICAL = 8;

    private final float movementSpeed;
    private final double closeEnoughDistSqr;

    public WaiterGreetTask(int maxInterval, float movementSpeed, double closeEnoughDist) {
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
                    machine.getBlockPos(), ScheduleBoardBlockEntity.SCHED_AUTO_ACCEPT)) {
                return false;
            }
            return findCustomer(level, maid) != null;
        } catch (Throwable t) {
            logGuard(level, "check", t);
            return false; // 降级=本拍无差事，不启动行为（guard ERROR 节流留痕——错误必须响）
        }
    }

    @Override
    protected void start(ServerLevel level, EntityMaid maid, long gameTime) {
        try {
            LivingEntity customer = findCustomer(level, maid);
            if (customer == null) {
                return;
            }
            BlockPos target = customer.blockPosition();
            if (isCloseEnough(maid, target)) {
                greetNow(level, maid, customer);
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
     * （vanilla 键+自定义锚键——锚键宿主无任何清理方且 ExpirableValue 永不过期，不双清=
     * 同一 Brain 生命周期内锁恒闭）；锁=入口 VALUE_ABSENT（TARGET_POS）。
     */
    @Override
    protected void stop(ServerLevel level, EntityMaid maid, long gameTime) {
        try {
            BlockPos target = walkTargetOf(maid);
            if (target != null && isCloseEnough(maid, target)) {
                LivingEntity customer = customerNear(level, target);
                if (customer != null) {
                    greetNow(level, maid, customer);
                }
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
            LOGGER.error("[mrb] WaiterGreetTask {} 面异常拦截（行为终止）", face, t);
        }
    }

    /** 接待动作点：GreetBridge 复刻全序（false=客已被接（竞态常态）静默终结不 WARN）。 */
    private void greetNow(ServerLevel level, EntityMaid maid, LivingEntity customer) {
        boolean ok = GreetBridge.greet(level, customer, maid);
        if (ok && GlobalConfig.verboseLog()
                && RuntimeState.get().shouldLog(level.dimension().location() + "|behavior|" + UID
                        + "|greet-done|" + maid.getUUID(), level.getGameTime(), 60L)) {
            LOGGER.info("[mrb] [verbose] 接待完成 customer={} maid={}",
                    customer.blockPosition().toShortString(), maid.getUUID());
        }
    }

    /**
     * 待接待客发现：最近配对机 24 格圈 AABB 扫（GREET_SCAN_RADIUS/GREET_SCAN_VERTICAL=
     * OTC findEmptyChair :226/:228-229 实证同值），谓词=GreetBridge.awaitingGreet
     * （otc_walkin∧非 interacted），取最近；无配对机=纯前置店返 null（常态零 WARN）。
     */
    @Nullable
    private LivingEntity findCustomer(ServerLevel level, EntityMaid maid) {
        OrderMachineBlockEntity machine = OtcFaces.nearestPairedMachine(level, maid.blockPosition());
        if (machine == null) {
            return null;
        }
        BlockPos center = machine.getBlockPos();
        AABB box = new AABB(center).inflate(GREET_SCAN_RADIUS, GREET_SCAN_VERTICAL, GREET_SCAN_RADIUS);
        LivingEntity best = null;
        double bestDist = Double.MAX_VALUE;
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, box,
                GreetBridge::awaitingGreet)) {
            double d = maid.blockPosition().distSqr(entity.blockPosition());
            if (d < bestDist) {
                bestDist = d;
                best = entity;
            }
        }
        return best;
    }

    /** 走位落点邻域客重发现（stop 到点臂用——走位目标客可能移动，原位 2 格邻域扫）。 */
    @Nullable
    private static LivingEntity customerNear(ServerLevel level, BlockPos pos) {
        AABB box = new AABB(pos).inflate(2.0, 2.0, 2.0);
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, box,
                GreetBridge::awaitingGreet)) {
            return entity;
        }
        return null;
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
}
