package com.icewolf.maidrestaurant.business.adapter.behavior;

import cn.breezeth.ordertocook.block.entity.OrderMachineBlockEntity;
import cn.breezeth.ordertocook.block.entity.TakeoutBoxBlockEntity;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.google.common.collect.ImmutableMap;
import com.icewolf.maidrestaurant.business.adapter.block.OrderClipBlockEntity;
import com.icewolf.maidrestaurant.business.adapter.block.ScheduleBoardBlockEntity;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.GreetBridge;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.OtcFaces;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.OrderTranslator;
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
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.behavior.BlockPosTracker;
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
 * →走向迎接→复刻 OTC 玩家右键接待语义；WP12 主题①新写，Neo 基准线；R1-fix T1/F-9242
 * 迎宾腿两段补全=接待+落台（wiki :559——「纸入背包→走向操作台落单」第二段原被截断：
 * 机制 2 既有面承接在 V5 注入形态不存在，落台段由本任务臂②承载）。动作点=
 * {@link GreetBridge#greet}（compat.otc 桥唯一接触面，wiki :516 迎宾拍板形态）+
 * {@link OrderTranslator#placePaperAtCounter}（落台序单源——ChefTakeOrderTask 同契约）。
 *
 * <p>形态=前置白拿基类 {@link MaidCheckRateTask} 子类，挂载=TaskWaiter
 * {@code createBrainTasks} 注入（DS I-9），WaiterPlateTask 同模板。发现面=绑店配对机
 * （{@link OtcFaces#waiterPairedMachine}，F-9221 绑店链单源——未绑店/未配对=纯前置店零
 * 动作不 WARN——OTC walk-in 客只在配对语境出生）为中心 AABB 扫 {@code otc_walkin} 待接待客：半径 24=OTC
 * findEmptyChair（OrderNpcManager :226）客 spawn 圈同值——客必在该圈内，方角差集=发现
 * 面宽容无碍（动作面有 awaitingGreet 精确闸）；T5/F-9246 店归属过滤=客
 * otc_walkin_machine_pos 标签须等于本店配对机位（{@link GreetBridge#machinePosOf}——
 * 缺/坏标签客落选=保守正确：OTC walk-in 客必带标签，缺标签=异常态）。排班闸=
 * SCHED_AUTO_ACCEPT「自动接单」只拦臂①接待入口（数据面 WP10 已恢复，默认关=店主显式
 * 开；T4/F-9245 无板=默认关〔与 autoAccept 字段默认 false 一致——isScheduleBoardEnabled
 * 源头特判〕）；臂②落台不设独立闸（纸已在包，落台是接待闭环收尾）。D-5 显式配对门=
 * check 顶绑店机缺位→false（forge Greet :121-123 形态——臂①臂②同门，纯前置店零动作
 * 全桥总开关语义）。迎宾腿两段=
 * ①接待（纸入包=中途态，wiki :559）②持纸走向操作台落单（findCounter=F-9221 机工作圈
 * 扫，纯侍者持纸滞包 counter-missing 暂缓根因消除；持过期纸
 * 让路 DisposeOrder=ChefTakeOrderTask check 镜像 F-9229 对称保持）+第三去向「夹挂单夹」
 * =D-4 接线（台满/缺台回落 {@link #findClip} 空夹——wiki :559 三去向补全，⑯挂账清偿）。</p>
 *
 * <p>锁键=TARGET_POS VALUE_ABSENT（Neo 1.21.1 家规——上游行为全家同键=同优先级互斥
 * 显式第二道闸；T3/F-9340 start 持锁写 TARGET_POS、stop 释放，宣称与码面归一）；
 * 五覆写 catch(Throwable)+logGuard 护栏（Neo T1/R3fix 纪律）；
 * warnThrottled F-8302 键文分离；verbose 开关=GlobalConfig.verboseLog()。实例态＝
 * check→start 同拍传递（probeCounter/probeClip/probeCustomer 瞬态——T5/F-9342，行为实例
 * 每女仆一份〔TaskWaiterMixin createBrainTasks 每次新建〕，stop 尾与五覆写 catch 成对复位）。
 * 走位中客移动/消失=stop 到点臂原地重发现（空=静默终结，常态
 * 竞态——另一女仆先接/客过期 despawn，checkWalkInDespawn 12000t 既有面兜底）；持纸态
 * 到点=操作台落台臂（ChefTakeOrderTask stop 镜像——落台优先于邻域客重发现）；判断书-R1
 * T9/[9] 对齐=check/start 持纸可落台亦先落台（接待后备——stop 面域语义全生命周期化，
 * 高峰先落台多跑一趟换纸不滞包，知情取舍登记判断书 §八-2）。</p>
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

    /** check→start 同拍瞬态（T5/F-9342——照 WaiterPackTask probe 模板：check 解析成功时写臂别与目标〔台/夹/客三选一互斥〕，start 只消费；stop 尾与五覆写 catch 成对复位）。 */
    @Nullable
    private BlockPos probeCounter;
    @Nullable
    private BlockPos probeClip;
    @Nullable
    private LivingEntity probeCustomer;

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
            // 持过期纸让路 DisposeOrder 处置任务（ChefTakeOrderTask check 顶层镜像——F-9229
            // 对称保持，R1-fix T4/[4]：check 顶层断净防 EXPIRED_HELD 落台空转循环；判据单源
            // =OrderTranslator.carryingExpiredOrderPaper R18；静默=Chef 同形——处置观测链=
            // DisposeOrder 处置 WARN+canPlaceCarriedPaper 死码防御臂+落台到点漂移臂 WARN）
            if (OrderTranslator.carryingExpiredOrderPaper(maid, level.getGameTime())) {
                return false;
            }
            // F-9221 绑店链 gate+D-5 显式配对门（forge Greet :121-123 形态——无执照/未绑店/
            // 店未配对机=纯前置店零动作，臂①臂②同门）
            OrderMachineBlockEntity machine = OtcFaces.waiterPairedMachine(level, maid);
            if (machine == null) {
                return false;
            }
            // 判断书-R1 T9/[9] 落台优先序对齐（stop 面域语义「落台优先于邻域客」全生命周期
            // 化——持纸可落台先落台，接待后备；臂②落台不设独立闸既定口径保持）
            if (OrderTranslator.carryingOrderPaper(maid) && canPlaceCarriedPaper(level, maid, machine)) {
                // T5/F-9342：落台目标已由 canPlaceCarriedPaper 记入 probeCounter/probeClip 瞬态（start 只消费）
                return true;
            }
            // 臂①接待入口（T-D5 腿②闸前置 2026-12-03——SCHED_AUTO_ACCEPT 闸提到
            // findCustomer 之前：闸关=不发现不认领直接 false，认领副作用只发生在确认能走
            // 接待臂之后；无板=默认关 T4/F-9245 口径不变。语义等价：旧序「有客且闸关→false」
            // ≡新序「闸关→false（不触 findCustomer）」；持纸落台段保持在闸前=臂②不设闸
            // 既有口径不变）
            if (!ScheduleBoardBlockEntity.isScheduleBoardEnabled(level,
                    machine.getBlockPos(), ScheduleBoardBlockEntity.SCHED_AUTO_ACCEPT)) {
                return false;
            }
            LivingEntity customer = findCustomer(level, maid, machine); // 臂②判真已前置放行（持纸落台位缺=canPlaceCarriedPaper 内 WARN 已落/无纸无客=本拍不启动）
            if (customer == null) {
                return false;
            }
            this.probeCustomer = customer; // T5/F-9342 瞬态客记录（start 只消费）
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
            // 判断书-R1 T9/[9] 落台优先（check 同构序——持纸先走落台段，无落台位再落接待臂
            // 保持生产力）；T5/F-9342 check 已把臂别与目标记入瞬态（含台与夹分支选择），start 只消费
            BlockPos paperTarget = this.probeCounter != null ? this.probeCounter : this.probeClip;
            if (paperTarget != null) {
                maid.getBrain().setMemory(ModEntities.TARGET_POS.get(),
                        new BlockPosTracker(paperTarget)); // T3/F-9340 持锁（即时动作臂先持锁再动作）
                if (isCloseEnough(maid, paperTarget)) {
                    if (this.probeCounter != null) {
                        placeCarriedPaper(level, maid, paperTarget);
                    } else {
                        placeCarriedPaperAtClip(level, maid, paperTarget);
                    }
                } else {
                    MemoryUtil.setWalkAndLookTargetMemories(maid, paperTarget, paperTarget,
                            this.movementSpeed, 0);
                }
                return;
            }
            LivingEntity customer = this.probeCustomer;
            if (customer != null) {
                BlockPos target = customer.blockPosition();
                maid.getBrain().setMemory(ModEntities.TARGET_POS.get(),
                        new BlockPosTracker(target)); // T3/F-9340 持锁（即时动作臂先持锁再动作）
                if (isCloseEnough(maid, target)) {
                    greetNow(level, maid, customer);
                } else {
                    MemoryUtil.setWalkAndLookTargetMemories(maid, target, target,
                            this.movementSpeed, 0);
                }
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
     * （vanilla 键+自定义锚键——锚键宿主无任何清理方且 ExpirableValue 永不过期，不双清=
     * 同一 Brain 生命周期内锁恒闭）；锁=入口 VALUE_ABSENT（TARGET_POS——T3/F-9340 start 持、stop 释）。
     */
    @Override
    protected void stop(ServerLevel level, EntityMaid maid, long gameTime) {
        try {
            BlockPos target = walkTargetOf(maid);
            if (target != null && isCloseEnough(maid, target)) {
                if (OrderTranslator.carryingOrderPaper(maid)
                        && level.getBlockEntity(target) instanceof TakeoutBoxBlockEntity) {
                    placeCarriedPaper(level, maid, target); // 臂②到点臂（ChefTakeOrderTask stop 镜像——落台优先）
                } else if (OrderTranslator.carryingOrderPaper(maid)
                        && level.getBlockEntity(target) instanceof OrderClipBlockEntity) {
                    placeCarriedPaperAtClip(level, maid, target); // D-4 第三去向到点臂
                } else {
                    OrderMachineBlockEntity machine = OtcFaces.waiterPairedMachine(level, maid);
                    BlockPos center = machine == null ? null : machine.getBlockPos();
                    LivingEntity customer = customerNear(level, center, target);
                    if (customer != null) {
                        // T-D5 腿③——接待未成释放认领（GreetBridge.releaseClaim：客留场他女仆
                        // 可即接，防 claim-without-action 滞留；接待成功不释放=interacted 后
                        // 不再进发现面，tag 随 despawn 自清）
                        if (!greetNow(level, maid, customer)) {
                            GreetBridge.releaseClaim(customer, maid.getUUID());
                        }
                    }
                }
            }
        } catch (Throwable t) {
            resetProbeState();
            logGuard(level, "stop", t);
        }
        this.probeCounter = null;
        this.probeClip = null;
        this.probeCustomer = null; // T5/F-9342 瞬态复位（stop 尾，照 Pack:235-252）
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
            LOGGER.error("[mrb] WaiterGreetTask {} 面异常拦截（行为终止）", face, t);
        }
    }

    /** 瞬态复位（状态配对：写=check 解析成功臂，复位=stop 尾+五覆写 guard catch 成对——T5/F-9342 照 WaiterPackTask.resetLegState 模板）。 */
    private void resetProbeState() {
        this.probeCounter = null;
        this.probeClip = null;
        this.probeCustomer = null;
    }

    /**
     * 接待动作点：GreetBridge 复刻全序（false=客已被接（竞态常态）静默终结不 WARN）；
     * 返回=接待成败收口（T-D5 腿③——stop 到点臂据此释放认领，false=releaseClaim）；
     * 后置持纸基数差值判定（F-9252 收口——R1-fix 存在性布尔在已持纸态恒盲：greet 成功
     * 恰产一张纸，入包⟺after=before+1、纸满包掉脚边⟺after=before〔InvUtil.getItemToMaid
     * 0.5.3 :275-284 返 void 满包静默 spawnAtLocation 实证〕）=paper-dropped WARN（错误
     * 必须响，落台臂无从承接；T1/F-9242 观测意图保持，判定形式取代）。
     */
    private boolean greetNow(ServerLevel level, EntityMaid maid, LivingEntity customer) {
        int papersBefore = OrderTranslator.countCarriedOrderPapers(maid);
        boolean ok = GreetBridge.greet(level, customer, maid);
        if (ok) {
            if (OrderTranslator.countCarriedOrderPapers(maid) != papersBefore + 1) {
                warnThrottled(level, maid, "paper-dropped", "接待产单纸未入包（背包满掉落脚边——待玩家捡拾，女仆落台臂与 DisposeOrder 均不可达该纸）");
            }
            if (GlobalConfig.verboseLog()
                    && RuntimeState.get().shouldLog(level.dimension().location() + "|behavior|" + UID
                            + "|greet-done|" + maid.getUUID(), level.getGameTime(), 60L)) {
                LOGGER.info("[mrb] [verbose] 接待完成 customer={} maid={}",
                        customer.blockPosition().toShortString(), maid.getUUID());
            }
        }
        return ok; // T-D5 腿③载体——stop 到点臂按 false 释放认领
    }

    /**
     * 臂②持纸落台前置闸（T1/F-9242）：持 OTC 订单纸（判据收编 OrderTranslator 单源）∧
     * 非过期纸（持过期纸让路 DisposeOrder——ChefTakeOrderTask.check 镜像，F-9229 对称
     * 保持）∧侍者执照工作区（waiterWorkZone=WORK 段，findCounter/findClip 实读）内
     * 有空位操作台∨空挂单夹（counter∨clip 双目标=F-9403 清偿 2026-12-07——空夹可落台
     * 为真实行为非死路径；无侍者执照=区 null 不借厨师区〔厨师三段回归批 2026-12-06 拍板〕；
     * 纯侍者持纸滞包 counter-missing WARN=F-9221 挂账同语义族，wiki :559 落台段规格既有）。
     * T5/F-9342 本闸升级为目标解析面：命中即记 probeCounter/probeClip 瞬态（machine 形参
     * 同源传递——start 只消费）。
     */
    private boolean canPlaceCarriedPaper(ServerLevel level, EntityMaid maid,
            OrderMachineBlockEntity machine) {
        if (!OrderTranslator.carryingOrderPaper(maid)) {
            return false;
        }
        if (OrderTranslator.isOtcPaperExpired(OrderTranslator.peekCarriedPaper(maid),
                level.getGameTime())) {
            // 持过期纸让路 DisposeOrder 处置任务（自包腿——女仆自己管自己的包）：
            // 落台不再复检循环；DisposeOrder 无桶 DROP 腿保证过期纸不驻留（F-9229 对称保持）。
            // check 顶层镜像落地后常态不可达，防御保留（未来调用方绕过 check 时兜底）
            warnThrottled(level, maid, "expired-held", "持过期纸落台不启动，留包待处置任务回收");
            return false;
        }
        // T5/F-9342 目标记录面（probe 模板——命中即写瞬态，start 只消费；T5(b) machine
        // 形参同源传递=findCounter/findClip 内部重解析消解）
        BlockPos counter = findCounter(level, maid, machine);
        if (counter != null) {
            this.probeCounter = counter;
            this.probeClip = null;
            this.probeCustomer = null;
            return true;
        }
        BlockPos clip = findClip(level, maid, machine);
        if (clip != null) {
            this.probeClip = clip;
            this.probeCounter = null;
            this.probeCustomer = null;
            return true;
        }
        if (OtcFaces.waiterWorkZone(maid) != null) {
            // 区未画时中央 WARN 已响（waiterWorkZone 单源观测，同一调用链内 findCounter
            // 已触发）——不重复不误导，counter-missing 自此只在「区已画而台/夹真满」
            // 语境发（R1-fix T2 2c/[3] 文案分句）
            warnThrottled(level, maid, "counter-missing",
                    "持纸但工作区内无空位操作台且无空挂单夹（前单占台待 PACKED 清槽自愈）");
        }
        return false;
    }

    /** 落夹动作点（D-4 第三去向——OrderTranslator.placePaperAtClip 单源调用）。 */
    private void placeCarriedPaperAtClip(ServerLevel level, EntityMaid maid, BlockPos clipPos) {
        if (!OrderTranslator.placePaperAtClip(level, maid, clipPos)) {
            warnThrottled(level, maid, "clip-refused", "落夹被拒（夹满竞态/过期漂移/捕获链异常——下拍重探自愈，捕获链异常已由 storeOne ERROR 留痕）");
        }
    }

    /** 落台动作点（T1/F-9242 臂②到点臂——OrderTranslator.placePaperAtCounter 单源调用，WARN/INFO 分句 R26）。 */
    private void placeCarriedPaper(ServerLevel level, EntityMaid maid, BlockPos counterPos) {
        switch (OrderTranslator.placePaperAtCounter(level, maid, counterPos)) {
            case COUNTER_MISSING -> warnThrottled(level, maid, "counter-gone", "落台时操作台缺位");
            case SLOT_OCCUPIED -> warnThrottled(level, maid, "slot0-occupied", "纸专槽 0 被占，不覆盖塞纸");
            case EXPIRED_HELD -> warnThrottled(level, maid, "expired-held", "过期纸留包待处置任务回收（check 已让路，到点漂移臂）");
            case NOT_CARRYING -> {
                // 竞态：纸被截胡——零动作自愈
            }
            case SUCCESS -> LOGGER.info("[mrb] 迎宾落台入台：counter={}", counterPos.toShortString());
        }
    }

    /**
     * 操作台发现：执照工作区扫 TakeoutBox 且纸专槽 0 空位（工作区批 C-3 换源=
     * {@link OtcFaces#waiterWorkZone} 单源迭代——绑店机门保留店身份 F-9221 链不变；
     * zone 迭代 immutable（CuboidIterator.next new BlockPos/PointsetZone 集合迭代）——
     * 命中即用；绑店机缺位=返 null gate 前置常态；执照工作区未画=返 null（C-3 B 类
     * 「无回退，没区不干活」拍板，画区后自愈）。
     */
    @Nullable
    private BlockPos findCounter(ServerLevel level, EntityMaid maid,
            OrderMachineBlockEntity machine) {
        if (machine == null) {
            return null; // 防御臂（check 根解析后恒非空——T5/F-9347 machine 形参同源传递）
        }
        AbstractZone zone = OtcFaces.waiterWorkZone(maid);
        if (zone == null) {
            return null; // 执照工作区未画=发现面空（工作区批 C-3 B 类无回退——画区后自愈）
        }
        for (BlockPos pos : zone) {
            if (!level.isLoaded(pos)) {
                continue;
            }
            if (level.getBlockEntity(pos) instanceof TakeoutBoxBlockEntity counter
                    && counter.getItems().get(0).isEmpty()) {
                return pos;
            }
        }
        return null;
    }

    /**
     * 挂单夹发现（D-4 第三去向——wiki :559 三去向）：执照工作区扫 OrderClipBlockEntity
     * 空夹（storeOne 契约前置空位；工作区批 C-3 换源=waiterWorkZone 单源迭代，绑店机
     * 门保留店身份；zone 迭代 immutable 命中即用）。
     */
    @Nullable
    private BlockPos findClip(ServerLevel level, EntityMaid maid,
            OrderMachineBlockEntity machine) {
        if (machine == null) {
            return null; // 防御臂（check 根解析后恒非空——T5/F-9347 machine 形参同源传递）
        }
        AbstractZone zone = OtcFaces.waiterWorkZone(maid);
        if (zone == null) {
            return null; // 执照工作区未画=发现面空（工作区批 C-3 B 类无回退——画区后自愈）
        }
        for (BlockPos pos : zone) {
            if (!level.isLoaded(pos)) {
                continue;
            }
            if (level.getBlockEntity(pos) instanceof OrderClipBlockEntity clip && clip.isEmpty()) {
                return pos;
            }
        }
        return null;
    }

    /**
     * 待接待客发现：最近配对机 24 格圈 AABB 扫（GREET_SCAN_RADIUS/GREET_SCAN_VERTICAL=
     * OTC findEmptyChair :226/:228-229 实证同值），谓词=GreetBridge.awaitingGreet
     * （otc_walkin∧非 interacted）∧店归属过滤（T5/F-9246——{@link GreetBridge#machinePosOf}
     * 须等于本店配对机位；缺/坏标签客落选=保守正确）∧跨女仆认领过滤（F-9265——
     * {@link GreetBridge#claimedByOtherMaid} 他女仆有效认领客不接，真机齐走病灶根治），
     * 取最近；命中即认领（{@link GreetBridge#claimCustomer} 发现即认领——幂等续认领刷新
     * TTL，check 单调用点经本方法单点收口——start 消费 probeCustomer 瞬态〔T5/F-9342〕）；
     * 无配对机=纯前置店返 null（常态零 WARN）。
     */
    @Nullable
    private LivingEntity findCustomer(ServerLevel level, EntityMaid maid,
            OrderMachineBlockEntity machine) {
        BlockPos center = machine.getBlockPos();
        AABB box = new AABB(center).inflate(GREET_SCAN_RADIUS, GREET_SCAN_VERTICAL, GREET_SCAN_RADIUS);
        long now = level.getGameTime();
        LivingEntity best = null;
        double bestDist = Double.MAX_VALUE;
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, box,
                GreetBridge::awaitingGreet)) {
            if (!center.equals(GreetBridge.machinePosOf(entity))) {
                continue; // T5/F-9246 店归属过滤——非本店客不接
            }
            if (GreetBridge.claimedByOtherMaid(entity, maid.getUUID(), now)) {
                continue; // F-9265 跨女仆认领——他女仆有效认领客不接（防复数侍者齐走）
            }
            double d = maid.blockPosition().distSqr(entity.blockPosition());
            if (d < bestDist) {
                bestDist = d;
                best = entity;
            }
        }
        if (best != null) {
            GreetBridge.claimCustomer(best, maid, now); // F-9265 发现即认领（幂等续认领）
        }
        return best;
    }

    /**
     * 走位落点邻域客重发现（stop 到点臂用——走位目标客可能移动，原位 2 格邻域扫）；
     * T5/F-9246 店归属过滤同谓词（center null=无配对机全落选保守）。
     */
    @Nullable
    private static LivingEntity customerNear(ServerLevel level, @Nullable BlockPos center, BlockPos pos) {
        AABB box = new AABB(pos).inflate(2.0, 2.0, 2.0);
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, box,
                GreetBridge::awaitingGreet)) {
            if (center == null || !center.equals(GreetBridge.machinePosOf(entity))) {
                continue; // T5/F-9246 店归属过滤
            }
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

    /**
     * 行为告警节流闸（F-9044 三句式单源收编+F-8302 键文分离——T1/F-9242 臂②信号面载体，
     * 八行为类既有同款模板）：RuntimeState.shouldLog 按 causeKey 节流；键族=「维度|behavior|
     * 行为 UID|女仆 UUID|causeKey」稳定字面量，动点 counter 只进 detail。
     */
    private static void warnThrottled(ServerLevel level, EntityMaid maid, String causeKey,
            String detail) {
        String key = level.dimension().location() + "|behavior|" + UID
                + "|" + maid.getUUID() + "|" + causeKey;
        if (RuntimeState.get().shouldLog(key, level.getGameTime(), WARN_INTERVAL_TICKS)) {
            LOGGER.warn("[mrb] 接待暂缓：{}", detail);
        }
    }
}
