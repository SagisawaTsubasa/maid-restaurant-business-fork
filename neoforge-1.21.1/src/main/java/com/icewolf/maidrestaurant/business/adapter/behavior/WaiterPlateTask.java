package com.icewolf.maidrestaurant.business.adapter.behavior;

import cn.breezeth.ordertocook.api.CountertopAutomationApi;
import cn.breezeth.ordertocook.block.entity.OrderMachineBlockEntity;
import cn.breezeth.ordertocook.block.entity.TakeoutBoxBlockEntity;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.google.common.collect.ImmutableMap;
import com.icewolf.maidrestaurant.business.adapter.block.ScheduleBoardBlockEntity;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.MrbTaskClaimBridge;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.OtcFaces;
import com.icewolf.maidrestaurant.business.adapter.config.GlobalConfig;
import com.icewolf.maidrestaurant.business.domain.RuntimeState;
import com.mastermarisa.maid_restaurant.data.zone.AbstractZone;
import com.mastermarisa.maid_restaurant.init.ModEntities;
import com.mastermarisa.maid_restaurant.maid.behavior.base.MaidCheckRateTask;
import com.mastermarisa.maid_restaurant.utils.MemoryUtil;
import com.mastermarisa.maid_restaurant.utils.PosUtil;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.behavior.BlockPosTracker;
import net.minecraft.world.entity.ai.behavior.PositionTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 侍者·装盘（fork 新增线，wiki 0.5.4 工作线总表「装盘（fork 新增）」；WP11 主题②回植——
 * Neo WP6 静默缩水欠账补齐，设计源=Forge 线 v5.0-forge @5578369 同名类直迁，装盘链逐字保形）。
 * 链=操作台餐齐（CountertopAutomationApi simulate=true=SUCCESS 判齐官方语义）→ 走位
 * → {@link CountertopAutomationApi#execute}(PLATE, null, false) 官方通道装盘
 * （Player 形参 @Nullable 实证——OTC 1.3.6 反编译 CountertopAutomationApi :10-15 直接注解；
 * 非 simulate 分支仅 tryPlateOrder(player) 消费）。
 *
 * <p>形态=前置白拿基类 {@link MaidCheckRateTask} 子类，挂载=TaskWaiter
 * {@code createBrainTasks} 注入（DS I-9）。操作台发现=执照工作区单区单源（
 * {@link OtcFaces#waiterWorkZone}——工作区批 C-2/C-3，区未画=返 null 不干活画区后自愈；
 * 沿革=F-9221 机 pos 中心店界圈（24 格=OTC CHAIR_SCAN_RADIUS——D-13 拍板）×±8 圈谓词
 * inWaiterZone/prepZone 借用单源，随工作区批退役）扫 TakeoutBoxBlockEntity 且 simulate 判齐。装盘结果非 SUCCESS=节流 WARN 带状态名
 * （MISSING_FOOD/MISSING_PLATE/OUTPUT_BLOCKED 等十态——错误必须响，禁静默）；
 * NO_ORDER=本拍无事属常态，不 WARN。实例态＝check→start 同拍传递（probeTarget 瞬态——
 * T5/F-9342，行为实例每女仆一份〔TaskWaiterMixin createBrainTasks 每次新建〕，stop 尾与
 * 五覆写 catch 成对复位）。</p>
 *
 * <p>Neo 形态适配（forge 实形态差四笔，逐笔申报在 plan.reason）：①锁键=TARGET_POS
 * VALUE_ABSENT（Neo 1.21.1 家规——上游 chef/waiter 全家同键=同优先级互斥显式第二道闸；
 * T3/F-9340 start 持锁写 TARGET_POS、stop 释放）；
 * ②五覆写 catch(Throwable)+logGuard 护栏（Neo 行为类 T1/R3fix 纪律）；③warnThrottled
 * F-8302 键文分离；④verbose 开关=GlobalConfig.verboseLog()（forge VERBOSE_LOG ConfigValue
 * 面的 Neo 家规形态）。probe 节流行（60t/dimension|behavior|UID|probe|pos 键族）与 forge
 * 逐字同形。</p>
 */
public class WaiterPlateTask extends MaidCheckRateTask {

    public static final String UID = "MrbPlate";
    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/WaiterPlate");
    private static final long WARN_INTERVAL_TICKS = 200L;

    private final float movementSpeed;
    private final double closeEnoughDistSqr;

    /** check→start 同拍瞬态目标（T5/F-9342——照 WaiterPackTask probe 模板：check 解析成功时写，start 只消费；stop 尾与五覆写 catch 成对复位）。 */
    @Nullable
    private BlockPos probeTarget;

    public WaiterPlateTask(int maxInterval, float movementSpeed, double closeEnoughDist) {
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
            // F-9221 绑店链 gate（无执照/未绑店/店未配对机——单源替换 ChefScheduler prepZone
            // 借用，纯侍者店暂缓根因消除；餐齐台留台待配对/绑店=显式残余非静默）
            OrderMachineBlockEntity machine = OtcFaces.waiterPairedMachine(level, maid);
            if (machine == null) {
                warnThrottled(level, maid, "no-waiter-zone", "无侍者执照绑店或店未配对机（绑店→核心→配对机链未通——F-9221 单源替换 ChefScheduler 借用），装盘发现面为空（餐齐台不发现待配对/绑店）");
                return false;
            }
            // 排班分线闸（R1-fix T3/F-9224——GUI「装盘」键=SCHED_AUTO_PACKAGING 行为面对齐；
            // 锚=F-9221 绑店机）
            if (!ScheduleBoardBlockEntity.isScheduleBoardEnabled(level,
                    machine.getBlockPos(), ScheduleBoardBlockEntity.SCHED_AUTO_PACKAGING)) {
                return false;
            }
            BlockPos counterPos = findPlateCounter(level, maid, machine);
            if (counterPos == null) {
                return false;
            }
            this.probeTarget = counterPos; // T5/F-9342 瞬态目标记录（start 只消费）
            return true;
        } catch (Throwable t) {
            resetProbeState();
            // M1 认领释放（check 内发现面认领后异常退出防滞留锁——TTL/总龄兜底前的主动面）
            MrbTaskClaimBridge.releaseAll(maid.getUUID());
            logGuard(level, "check", t);
            return false; // 降级=本拍无差事，不启动行为（guard ERROR 节流留痕——错误必须响）
        }
    }

    @Override
    protected void start(ServerLevel level, EntityMaid maid, long gameTime) {
        try {
            BlockPos counterPos = this.probeTarget;
            if (counterPos == null) {
                return; // T5/F-9342 check 同拍已核（Behavior.tryStart check 真后同次调用内紧接
                // start，中间零游戏状态变化——重解析零正确性价值）漂移瞬态臂零动作自愈
            }
            // T3/F-9340 持锁：fork 行为入口写 TARGET_POS（即时动作臂先持锁再动作；stop 尾
            // 与 WALK_TARGET 双清并列释放）
            maid.getBrain().setMemory(ModEntities.TARGET_POS.get(), new BlockPosTracker(counterPos));
            if (isCloseEnough(maid, counterPos)) {
                plateNow(level, maid, counterPos);
            } else {
                MemoryUtil.setWalkAndLookTargetMemories(maid, counterPos, counterPos,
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
     * 记忆键配对面（三点=F-9137 锁锚分离纪律，DisposeOrderTask 同构）：写=start 走位三写+
     * tick setIfAbsent vanilla 键；读=canStillUse/walkTargetOf/stop 到点臂（自定义锚键）；
     * 清=stop 双清（vanilla 键+自定义锚键——锚键宿主无任何清理方且 ExpirableValue 永不过期，
     * 不双清=同一 Brain 生命周期内锁恒闭）；锁=入口 VALUE_ABSENT（TARGET_POS——上游行为
     * 全家同键=同优先级互斥的显式第二道闸，Neo 1.21.1 口径；T3/F-9340 start 持、stop 释）。
     */
    @Override
    protected void stop(ServerLevel level, EntityMaid maid, long gameTime) {
        try {
            BlockPos target = walkTargetOf(maid);
            if (target != null && isCloseEnough(maid, target)
                    && level.getBlockEntity(target) instanceof TakeoutBoxBlockEntity) {
                plateNow(level, maid, target);
            }
        } catch (Throwable t) {
            resetProbeState();
            logGuard(level, "stop", t);
        }
        this.probeTarget = null; // T5/F-9342 瞬态复位（stop 尾，照 Pack:235-252）
        // M1 认领全清（stop 全出口释放单点——到点臂 plateNow 在前已完成动作；releaseAll
        // 按认领者删，TARGET_POS 锁互斥保证同女仆 stop 时名下认领均属本行为链，无误删面）
        MrbTaskClaimBridge.releaseAll(maid.getUUID());
        maid.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
        maid.getBrain().eraseMemory(ModEntities.WALK_TARGET.get());
        maid.getBrain().eraseMemory(ModEntities.TARGET_POS.get()); // T3/F-9340 持锁释放（start 写 TARGET_POS→stop 释）
        maid.setDeltaMovement(Vec3.ZERO);
    }

    // ============ 单点护栏（Neo 线行为类 T1/R3fix 纪律——DisposeOrderTask 同构；无字段态纯日志）============

    /** 护栏日志（键与文案按消费面分句 R26——face=五覆写名；禁静默吞）。 */
    private void logGuard(ServerLevel level, String face, Throwable t) {
        String key = level.dimension().location() + "|behavior|" + UID + "|guard-" + face;
        if (RuntimeState.get().shouldLog(key, level.getGameTime(), WARN_INTERVAL_TICKS)) {
            LOGGER.error("[mrb] WaiterPlateTask {} 面异常拦截（行为终止）", face, t);
        }
    }

    /** 瞬态目标复位（状态配对：写=check 解析成功臂，复位=stop 尾+五覆写 guard catch 成对——T5/F-9342 照 WaiterPackTask.resetLegState 模板）。 */
    private void resetProbeState() {
        this.probeTarget = null;
    }

    /** 装盘动作点：CountertopAutomationApi 官方通道（simulate=false 实做；maid=节流闸键面）。 */
    private void plateNow(ServerLevel level, EntityMaid maid, BlockPos counterPos) {
        CountertopAutomationApi.Result result = CountertopAutomationApi.execute(level,
                counterPos, CountertopAutomationApi.Action.PLATE, null, false);
        if (!result.success()) {
            CountertopAutomationApi.Status status = result.status();
            if (status != CountertopAutomationApi.Status.NO_ORDER) {
                warnThrottled(level, maid, "plate-rejected", "装盘被拒 status=" + status
                        + " counter=" + counterPos.toShortString());
            }
        }
    }

    /**
     * 判齐台发现：执照工作区扫 TakeoutBox 且 simulate=true 成功（餐齐官方语义；工作区批
     * C-3 换源={@link OtcFaces#waiterWorkZone} 单源迭代——绑店机门保留店身份；zone 迭代
     * immutable 命中即用；执照工作区未画=返 null（C-3 B 类无回退））。
     * M1 认领互斥（V5.0 认领互斥批——GreetBridge 发现即认领形态迁移）：他人有效认领台
     * 即跳过选下一台（谓词先行契约）、认领成功才返回=选定与认领绑定；域=DOMAIN_PLATE、
     * 键=维度|域|台位 posLong 三元组（F-9374）；释放=check catch+stop 尾 releaseAll
     * （check false 出口可证零认领=claim⟺非空绑定；桥类注释放契约）。
     */
    @Nullable
    private BlockPos findPlateCounter(ServerLevel level, EntityMaid maid,
            OrderMachineBlockEntity machine) {
        AbstractZone zone = OtcFaces.waiterWorkZone(maid);
        if (zone == null) {
            return null; // 执照工作区未画=发现面空（工作区批 C-3 B 类无回退——画区后自愈）
        }
        for (BlockPos pos : zone) {
            if (!level.isLoaded(pos)) {
                continue;
            }
            if (!(level.getBlockEntity(pos) instanceof TakeoutBoxBlockEntity)) {
                continue;
            }
            CountertopAutomationApi.Result result = CountertopAutomationApi.execute(level,
                    pos, CountertopAutomationApi.Action.PLATE, null, true);
            if (GlobalConfig.verboseLog()
                    && RuntimeState.get().shouldLog(level.dimension().location() + "|behavior|" + UID
                            + "|probe|" + pos.asLong(), level.getGameTime(), 60L)) {
                LOGGER.info("[mrb] [verbose] 装盘 probe：counter={} status={}（逐拍 verbose 节流 60t）",
                        pos.toShortString(), result.status());
            }
            if (result.success()) {
                // M1 认领互斥：他人有效认领即跳过选下一台；认领成功才返回（同拍 now 单取——
                // 谓词判定与 claim 必须同一 gameTime 语义，防毫厘窗误判）
                long now = level.getGameTime();
                if (MrbTaskClaimBridge.claimedByOtherMaid(level.dimension().location().toString(),
                        MrbTaskClaimBridge.DOMAIN_PLATE,
                        String.valueOf(pos.asLong()), maid.getUUID(), now)) {
                    continue;
                }
                MrbTaskClaimBridge.claim(level.dimension().location().toString(),
                        MrbTaskClaimBridge.DOMAIN_PLATE,
                        String.valueOf(pos.asLong()), maid.getUUID(), now);
                return pos;
            }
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

    /**
     * 行为告警节流闸（F-9044 三句式单源收编+F-8302 键文分离：RuntimeState.shouldLog 按
     * causeKey 节流；键族=「维度|behavior|行为 UID|女仆 UUID|causeKey」稳定字面量，动点
     * counter 只进 detail，同 ChefTakeOrderTask 注）。
     */
    private static void warnThrottled(ServerLevel level, EntityMaid maid, String causeKey,
            String detail) {
        String key = level.dimension().location() + "|behavior|" + UID
                + "|" + maid.getUUID() + "|" + causeKey;
        if (RuntimeState.get().shouldLog(key, level.getGameTime(), WARN_INTERVAL_TICKS)) {
            LOGGER.warn("[mrb] 装盘暂缓：{}（可见告警非静默回落）", detail);
        }
    }
}
