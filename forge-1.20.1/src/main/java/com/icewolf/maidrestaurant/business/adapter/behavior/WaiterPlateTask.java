package com.icewolf.maidrestaurant.business.adapter.behavior;

import cn.breezeth.ordertocook.api.CountertopAutomationApi;
import cn.breezeth.ordertocook.block.entity.TakeoutBoxBlockEntity;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.google.common.collect.ImmutableMap;
import com.mastermarisa.maid_restaurant.data.zone.AbstractZone;
import com.mastermarisa.maid_restaurant.init.ModEntities;
import com.mastermarisa.maid_restaurant.maid.behavior.base.MaidCheckRateTask;
import com.mastermarisa.maid_restaurant.utils.MemoryUtil;
import com.mastermarisa.maid_restaurant.utils.PosUtil;
import com.icewolf.maidrestaurant.business.adapter.block.ScheduleBoardBlockEntity;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.MrbTaskClaimBridge;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.OtcFaces;
import com.icewolf.maidrestaurant.business.domain.RuntimeState;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.ai.behavior.BlockPosTracker;
import net.minecraft.world.entity.ai.behavior.PositionTracker;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 侍者·装盘（fork 新增线，wiki 0.5.4 工作线总表「装盘（fork 新增）」；WP6 主题 2）。
 * 链=操作台餐齐（CountertopAutomationApi simulate=true=SUCCESS 判齐官方语义）→ 走位
 * → {@link CountertopAutomationApi#execute}(PLATE, null, false) 官方通道装盘
 * （Player 形参 @Nullable 实证——API javap+Neo 反编译 CountertopAutomationApi.java:11
 * 直接注解；非 simulate 分支仅 tryPlateOrder(player) 消费）。
 *
 * <p>形态=前置白拿基类 {@link MaidCheckRateTask} 子类，挂载=TaskWaiter
 * {@code createBrainTasks} 注入（DS I-9）。操作台发现=prepZone 内扫
 * TakeoutBoxBlockEntity 且 simulate 判齐（shortcut: 仅 zone 内台，zone 外台不发现
 * ——施工定⑪ 同 ChefTakeOrderTask 口径）。装盘结果非 SUCCESS=节流 WARN 带状态名
 * （MISSING_FOOD/MISSING_PLATE/OUTPUT_BLOCKED 等八态——错误必须响，禁静默）；
 * NO_ORDER=本拍无事属常态，不 WARN。实例态＝check→start 同拍传递（probeTarget 瞬态——
 * T2 批B-2/T5/F-9342 同面直迁，行为实例每女仆一份〔TaskWaiterMixin createBrainTasks 每次
 * 新建〕，stop 尾与五覆写 catch 成对复位；实例 final 字段=movementSpeed/closeEnoughDistSqr）。
 * 五覆写 catch(Throwable)+logGuard 守卫=F-9246 家族形
 * （R2-fix 主题 D 扩面——宣称面=五覆写异常不冒泡至脑 tick，与钉面自限语 R21 纪律一致）。</p>
 */
public class WaiterPlateTask extends MaidCheckRateTask {

    public static final String UID = "MrbPlate";
    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/WaiterPlate");
    private static final long WARN_INTERVAL_TICKS = 200L;

    private final float movementSpeed;
    private final double closeEnoughDistSqr;

    /** check→start 同拍瞬态目标（T2 批B-2/T5/F-9342——照 WaiterPackTask probe 模板：check 解析成功时写，start 只消费；stop 尾与五覆写 catch 成对复位）。 */
    @Nullable
    private BlockPos probeTarget;

    public WaiterPlateTask(int maxInterval, float movementSpeed, double closeEnoughDist) {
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
            // 排班分线闸（T3 必修腿=R2-fix F-9230，判断书 §3.3 修法第 1 条落地：家族形态同
            // ChefTakeOrderTask :204-207 R18 单源直调；machine==null 不拦=「无板默认启用」0.3.x 语义；
            // R2-fix T3 同族：绑店单源对齐 Neo :78/:99——SCHED_AUTO_PACKAGING 闸禁读邻店）
            var machine = OtcFaces.waiterPairedMachine(level, maid);
            if (machine != null && !ScheduleBoardBlockEntity.isScheduleBoardEnabled(level,
                    machine.getBlockPos(), ScheduleBoardBlockEntity.SCHED_AUTO_PACKAGING)) {
                return false;
            }
            BlockPos counterPos = findPlateCounter(level, maid);
            if (counterPos == null) {
                return false;
            }
            this.probeTarget = counterPos; // T2 批B-2/F-9342 瞬态目标记录（start 只消费）
            return true;
        } catch (Throwable t) {
            resetProbeState();
            // M1 认领释放（check 内发现面认领后异常退出防滞留锁——TTL/总龄兜底前的主动面）
            MrbTaskClaimBridge.releaseAll(maid.getUUID());
            logGuard(level, "check", t);
            return false; // 本拍不启动（F-9246 家族形——外部 API 异常冒泡至脑 tick=炸服面）
        }
    }

    @Override
    protected void start(ServerLevel level, EntityMaid maid, long gameTime) {
        try {
            BlockPos counterPos = this.probeTarget;
            if (counterPos == null) {
                return; // T2 批B-2/F-9342 check 同拍已核（Behavior.tryStart check 真后同次调用内紧接
                // start，中间零游戏状态变化——重解析零正确性价值）漂移瞬态臂零动作自愈
            }
            // T2 批B-1/T3/F-9340 持锁：fork 行为入口写 TARGET_POS（即时动作臂先持锁再动作；stop 尾
            // 与 WALK_TARGET 双清并列释放）
            maid.getBrain().setMemory(ModEntities.TARGET_POS.get(), new BlockPosTracker(counterPos));
            if (isCloseEnough(maid, counterPos)) {
                plateNow(level, maid, counterPos);
            } else {
                MemoryUtil.setWalkAndLookTargetMemories(maid, counterPos, counterPos,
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
     * walkTargetOf；清=stop 双清（vanilla+自定义锚键——锚键宿主无清理方，不双清=同一
     * Brain 生命周期内锁恒闭）；锁=入口 VALUE_ABSENT（自定义锚键）；持锁=TARGET_POS 写臂
     * （T2 批B-1/F-9340 同面直迁——start 写、stop 与双清并列释放）。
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
        this.probeTarget = null; // T2 批B-2/F-9342 瞬态复位（stop 尾，照 Pack:235-252）
        // M1 认领全清（stop 全出口释放单点——到点臂 plateNow 在前已完成动作；releaseAll
        // 按认领者删，TARGET_POS 锁互斥保证同女仆 stop 时名下认领均属本行为链，无误删面）
        MrbTaskClaimBridge.releaseAll(maid.getUUID());
        // 记忆双清在 catch 外必达（状态配对纪律——Greet 先例同文）
        maid.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
        maid.getBrain().eraseMemory(ModEntities.WALK_TARGET.get());
        maid.getBrain().eraseMemory(ModEntities.TARGET_POS.get()); // T2 批B-1/F-9340 持锁释放（start 写 TARGET_POS→stop 释）
        maid.setDeltaMovement(Vec3.ZERO);
    }

    /**
     * 五覆写异常守卫（F-9246 防复发规则：catch(Throwable)+logGuard 家族形态——外部
     * CountertopAutomationApi 异常冒泡至女仆脑 tick=炸服面；键族=「维度|behavior|UID|
     * guard-face」与业务暂缓 warnThrottled 键面不同不合并=R26 分句；T2 批B-2/F-9342 后
     * 本类有 probeTarget 瞬态，五覆写 guard catch 附带复位面（resetProbeState 成对=取 Pack 形）。
     */
    private static void logGuard(ServerLevel level, String face, Throwable t) {
        if (RuntimeState.get().shouldLog(level.dimension().location() + "|behavior|" + UID
                + "|guard-" + face, level.getGameTime(), WARN_INTERVAL_TICKS)) {
            LOGGER.error("[mrb] 装盘守卫拦截：face={}", face, t);
        }
    }

    /** 瞬态目标复位（状态配对：写=check 解析成功臂，复位=stop 尾+五覆写 guard catch 成对——T2 批B-2/F-9342 照 WaiterPackTask.resetLegState 模板）。 */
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
                warnThrottled(level, maid, counterPos, "装盘被拒 status=" + status);
            }
        }
    }

    /** 判齐台发现：执照工作区内扫 TakeoutBox 且 simulate=true 成功（餐齐官方语义；W1 换段
     * 2026-12-08 zone 读点=waiterWorkZone 单源，原店界自动圈废弃）。 */
    @Nullable
    private BlockPos findPlateCounter(ServerLevel level, EntityMaid maid) {
        AbstractZone zone = OtcFaces.waiterWorkZone(maid);
        if (zone == null) {
            return null;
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
            if (com.icewolf.maidrestaurant.business.adapter.config.GlobalConfig.verboseLog()
                    && RuntimeState.get().shouldLog(level.dimension().location() + "|behavior|" + UID
                            + "|probe|" + pos.asLong(), level.getGameTime(), 60L)) {
                LOGGER.info("[mrb][v] 装盘 probe：counter={} status={}（逐拍 verbose 节流 60t）",
                        pos.toShortString(), result.status());
            }
            if (result.success()) {
                // M1 认领互斥：他人有效认领台即跳过选下一台（谓词先行契约）；认领成功才返回
                // （同拍 now 单取——谓词判定与 claim 必须同一 gameTime 语义，防毫厘窗误判）；
                // 域=DOMAIN_PLATE、键=台位 posLong；释放=check catch+stop 尾 releaseAll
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
     * 行为告警节流闸（F-9044 三句式单源收编：RuntimeState.shouldLog 按 key 节流；
     * 键族=「维度|behavior|行为 UID|女仆 UUID|cause」，同 ChefTakeOrderTask 注）。
     */
    private static void warnThrottled(ServerLevel level, EntityMaid maid, BlockPos pos,
            String cause) {
        if (RuntimeState.get().shouldLog(level.dimension().location() + "|behavior|" + UID
                + "|" + maid.getUUID() + "|" + cause, level.getGameTime(), WARN_INTERVAL_TICKS)) {
            LOGGER.warn("[mrb] 装盘暂缓：cause={} counter={}（可见告警非静默回落）",
                    cause, pos.toShortString());
        }
    }
}
