package com.icewolf.maidrestaurant.business.adapter.behavior;

import cn.breezeth.ordertocook.block.entity.DishwasherBlockEntity;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.google.common.collect.ImmutableMap;
import com.icewolf.maidrestaurant.business.adapter.block.ScheduleBoardBlockEntity;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.DishwashingBridge;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.MrbTaskClaimBridge;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.OtcFaces;
import com.icewolf.maidrestaurant.business.domain.RuntimeState;
import com.mastermarisa.maid_restaurant.data.zone.AbstractZone;
import com.mastermarisa.maid_restaurant.init.ModEntities;
import com.mastermarisa.maid_restaurant.maid.behavior.base.MaidCheckRateTask;
import com.mastermarisa.maid_restaurant.utils.MemoryUtil;
import com.mastermarisa.maid_restaurant.utils.PosUtil;
import java.lang.reflect.Field;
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
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 侍者·洗碗（D 档②③，wiki 0.5.8 D 档处置「②洗碗线（V4.1 五段机…OTC 洗碗机进出料全是
 * Player 参数、只自动「机洗」段）」+「③洗碗下限阈值」+机制 4「洗碗链=洗完拿出→净盘归架」；
 * WP12 主题 T3）。两相自观察（实例态＝check→start 同拍传递 probeTarget 瞬态——T2 批B-2/
 * T5/F-9342 同面直迁，stop 尾与五覆写 catch 成对复位；阶段锚 persistentData 面不变）：
 * <ul>
 * <li>投相：背包脏盘≥洗碗下限（D③——{@link ScheduleBoardBlockEntity#minPlatesToWashOf}
 * 分线闸家族读点，0.3.x 缺省 3）→ 找 IDLE 洗碗机（{@code canInsertDirtyPlates()}=
 * state==0 公开判定）→ 走位 → 投盘：先扣背包（实扣数）后反射写机五字段
 * （state/timer/storedPlates+clientPreviewOpen/lastAnimation 两清臂——writeWasherState
 * 单源（F-9249）：storedPlates=实扣/state=2 DIRTY_IN/timer=30——OTC insertDirtyPlates
 * 字节码语义复刻，失败回塞守恒=F-8104 形态直迁）→ 机洗自动段（OTC 原生 tickServer 承载：
 * DIRTY_IN→WASHING→CLEAR_OUT→CLEAR_READY，机线零干预）。</li>
 * <li>取相：CLEAR_READY 机（{@code canTakeCleanPlates()}=state==5&&storedPlates&gt;0）
 * 且背包能收 ≥1 净盘（canReceiveCleanPlate 探针——R2-fix T2 [2] Neo @ 3b05d0d ≥1 量纲
 * 对齐，F-9255 全量可行性闸退役：全量判据下「部分可收」整机静默跳过=洗碗链静默粘滞病灶）
 * 即触发，不依赖当前持盘数——续段语义（V4.1 五段机 WASH_WAIT→WASH_TAKE，F-9242 换序；
 * 不可收∧有 READY 机=washer-no-capacity 观测臂响后不拦投相——投脏盘腾包自愈，Neo detail
 * 同语义）→ 走位 → 取净盘=原生 takeCleanPlates 通道（{@link DishwashingBridge}——
 * 驻留段当场取，观测三响见下段驻留化注）。</li>
 * </ul>
 * D⑤净盘归架=WaiterRestockTask 盘腿既有承载（背包净盘→缺额餐盘架，plates 腿主臂——
 * 洗碗取相产出入背包后 RestockTask 自动接手，零新代码；派遣口径「洗碗机产出归架后天然
 * 被消费」）。归架失败（两区无缺额餐盘架）=净盘滞背包（WLB 判据⑪同语义：归架主路径
 * =RESTOCK 盘腿，滞留非故障零 WARN——补货 check 下窗自会拉走）。
 *
 * <p>形态=前置白拿基类 {@link MaidCheckRateTask} 子类，挂载=TaskWaiter
 * {@code createBrainTasks} 注入（DS I-9）。排班闸=SCHED_AUTO_WASH（数据面先行消费点
 * 本批落位——分线闸家族 R18 单源直调锚=配对机位）。洗碗机发现=两区扫
 * DishwasherBlockEntity（prepZone+storageZone——WaiterRestockTask findDeficitShelf 两区
 * 口径同构；OtcStorage.ShopBlockKind.DISHWASHER 判型面在册）。机忙（WASHING 等）=
 * 等待常态不 WARN（V4.1 busyWait 同语义）；脏盘≥下限而两区全无洗碗机=断供 WARN 节流
 * 可见（F-9148 断供族口径）；R1-fix F-9245-Dishwash 半=zones null 分句 WARN（无执照/
 * 未划区=配置缺失面专句，「两区无洗碗机」原文案只在两区存在时可达——R26 同因不同句）。
 * 失败可见=节流 WARN，禁静默。五覆写 logGuard 家族形态（F-9246 防复发规则；Neo 线
 * 同构对拍）。注册键单源引用（F-9248=R18 键面缺口修复：Restock.CLEAN_PLATE_ID/
 * Collect.DIRTY_PLATE_ID 两 public 常量直引）。</p>
 *
 * <p>七阶段驻留化（T-F9266 核心——0.3.12 V2DishwashingBehavior case4「等洗好」显式
 * 驻留阶段对齐，Neo WaiterWashTask 同形回植 2026-12-04+T-D4 时序重构+T-E2 duration 派生；
 * 用户拍板对齐 0.3.12）：投完不 stop 转「等洗好」驻留相（tick 每 tick 轮询 canTakeCleanPlates——走位续写 10t 粒度〔R3-fix [3] 订正：10t 门只管走位续写，轮询本体每 tick〕，
 * state==5 当场取——动作与结果绑同一段驻留，消「投完即 stop 脑外空闲+READY 后一臂式
 * 单点触发」黑窗）；等待超时 1200t/移动超时 200t=0.3.12 TaskSafetyConfig 同值双超时形态；
 * 驻留相退出臂=BE 消失/机回 IDLE（canInsertDirtyPlates true=洗完被取空或被抢投——相位机
 * 下拍自愈，零 WARN 正常竞态）/等待超时（WARN 必响观测粘滞）。载体=行为 duration=等待
 * 1200+移动 200+余量 100（vanilla timedOut 硬顶须容纳等待超时观测先响——R2[2]；其余
 * 相位 canStillUse false 自然早退不变）+per-maid persistentData 阶段锚（mrb_wash_phase_since——
 * Entity.getPersistentData=forge patch javap 实证+OtcPairing.java:115 在役先例；start 写/
 * 投完重写/驻留终结与 stop 恒清=配对纪律；实例态=probeTarget 瞬态见类注——T2 批B-2
 * 同面直迁后收窄）。
 * 取净盘=原生 takeCleanPlates(FakePlayer) 通道（{@link DishwashingBridge} 直迁 0.3.12
 * takeCleanPlatesFromDishwasher——反射写机取相腿退役=修法单源回归原生：全取+溢出掉地
 * WARN+FakePlayer 背包全量转移；投料通道=反射 writeWasherState 件保形——本线自研件非
 * 镜像且非病灶，fact-check §四-2/§四-3）。观测面三响（F-9266）=取零（判 READY 进场实取 0
 * =竞态漂移，三诊断 BE 状态反推/storedPlates/背包余量）+溢出（桥内 popResource WARN 直迁）
 * +超时（等待 1200t/移动 200t 双面）。归架=WaiterRestockTask 盘腿既有承载不变（本线
 * 无归架相与 putCleanPlateToShelf 件——fact-check §四-4）。</p>
 *
 * <p>API 实证（OTC 1.3.6-forge1.20.1 jar 42b6d9fb javap 全量重取，D2 纪律，取证=
 * maidrest-build\wp12-b2\javap_DishwasherBlockEntity*.txt）：public 直调三法
 * canInsertDirtyPlates()/canTakeCleanPlates()/getStoredPlates()（:24/:25/:29）；反射写
 * 五字段 private int state/timer/storedPlates+private String lastAnimation/private
 * boolean clientPreviewOpen（:17-19/:20-21——D3 模组自有成员生产保原名，javap 实读；
 * V4.1 washerField 同法已验；R1-fix F-9249=writeWasherState setState 五字段等价写
 * 单源，两清臂=交付态漏写病修复）；常量字节码重锚=insertDirtyPlates removeDirtyPlates
 * (player,16) 上限 16（:163-169）+storedPlates=inserted 覆盖+setState(2,30)（:175-179）
 * +takeCleanPlates storedPlates=0/setState(1,14)（:242-261）+状态机 tickServer
 * 2→(3,washingTicks)→(4,24)→(5,0)（:279-321）。clean_plate 注册键=ordertocook:clean_plate
 * （WaiterRestockTask CLEAN_PLATE_ID 同源，jar assets 实证）。V4.1 反射面资产=
 * 158a33f MaidItemPort washerInsertDirty/washerTakeClean/washerField（F-8104 先扣背包
 * 后写反射+失败回塞守恒；F-8126 字段漂移节流 WARN 1200t）直迁形态。</p>
 *
 * <p>shortcut: 反射面只洗碗一处用收进本类私有（0.5.2 结构树 action/MaidItemPort 洗碗机
 * 反射取放「改挂瘦身」——单消费面不立独立 port 类=<非必要不增变量>，<何时升级>=第二
 * 消费面出现（如塞袋机类）提 port），区外机不发现=店界 zone 口径（T2 同注）。</p>
 */
public class WaiterDishwashTask extends MaidCheckRateTask {

    public static final String UID = "MrbDishwash";
    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/WaiterDishwash");
    // 注册键单源引用（F-9248=R18 键面缺口修复）：净盘=WaiterRestockTask.CLEAN_PLATE_ID
    // （public）/脏盘=WaiterCollectTask.DIRTY_PLATE_ID（public）——原「同键独立常量」
    // 三处字面量复制退役，零新类零新常量。
    /** 投盘上限（OTC insertDirtyPlates removeDirtyPlates(player,16) 字节码直取——V4.1 washerInsertCount 同值）。 */
    private static final int WASHER_MAX_INSERT = 16;
    /** 反射写值：DIRTY_IN 态（insertDirtyPlates setState(2,30) 字节码直取——V4.1 st.setInt(2) 同值）。 */
    private static final int WASHER_STATE_DIRTY_IN = 2;
    /** 反射写值：DIRTY_IN 段时长 30t（setState(2,30) 第二参字节码直取）。 */
    private static final int WASHER_DIRTY_IN_TICKS = 30;
    /** 脏盘≥下限而全店无洗碗机=断供 WARN（F-9148 断供族口径）。 */
    private static final long WARN_INTERVAL_TICKS = 200L;
    /** 反射字段漂移 WARN 节流（F-8126 形态直迁 1200t 同值）。 */
    private static final long DRIFT_WARN_INTERVAL_TICKS = 1200L;

    /**
     * 驻留等待超时（0.3.12 TaskSafetyConfig 等待超时 1200t 同值——机洗全程 ≤134t
     * 反编译（DIRTY_IN 30+WASHING 40/80+CLEAR_OUT 24），9 倍余量）。
     */
    private static final long DISHWASH_WAIT_TIMEOUT_TICKS = 1200L;
    /** 走位移动超时（0.3.12 TaskSafetyConfig.moveTimeoutTicks 200t 同值）。 */
    private static final long DISHWASH_MOVE_TIMEOUT_TICKS = 200L;
    /** 洗碗阶段锚键（per-maid persistentData——走位/驻留共用起点；stop 恒清=配对纪律）。 */
    private static final String MRB_WASH_PHASE_SINCE = "mrb_wash_phase_since";

    /** check→start 同拍瞬态目标（T2 批B-2/T5/F-9342——照 WaiterPackTask probe 模板：check 解析成功时写，start 只消费；stop 尾与五覆写 catch 成对复位）。 */
    @Nullable
    private BlockPos probeTarget;

    private final float movementSpeed;
    private final double closeEnoughDistSqr;

    public WaiterDishwashTask(int maxInterval, float movementSpeed, double closeEnoughDist) {
        // duration=等待 1200+移动 200+余量 100（vanilla timedOut 硬顶须容纳等待超时观测
        // 先响——R2[2] 旧 60=两相自观察窗，驻留化后等待超时 WARN 结构性不可达即病灶；
        // 余量内联字面=duration 随阈值自动联动单源；其余相位 canStillUse false 自然早退，
        // 退出时序不变）
        super(ImmutableMap.of(ModEntities.WALK_TARGET.get(), MemoryStatus.VALUE_ABSENT),
                maxInterval, (int) (DISHWASH_WAIT_TIMEOUT_TICKS + DISHWASH_MOVE_TIMEOUT_TICKS + 100L));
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
            // R2-fix T3 [5]：绑店单源（F-9221 绑店链锚 R26 对称——闸与阈值同店，对齐 Neo :129/:215）
            var machine = OtcFaces.waiterPairedMachine(level, maid);
            if (machine == null) {
                return false; // 未绑店/未配对=纯前置店零动作
            }
            if (!ScheduleBoardBlockEntity.isScheduleBoardEnabled(level,
                    machine.getBlockPos(), ScheduleBoardBlockEntity.SCHED_AUTO_WASH)) {
                return false;
            }
            // F-9242 闸序换位：取相判在投相计数之前（V4.1 五段机 WASH_WAIT→WASH_TAKE=
            // 同一条线续段、不依赖当前持盘数——「每窗重评」形态曾把续段判丢=CLEAR_READY
            // 滞机死锁；换序后与 resolveTarget 判据一致化，语义保持）。R2-fix T2 [2]：
            // ≥1 探针（canReceiveCleanPlate）替 F-9255 全量闸——可收∧有 READY 机=取相；
            // 不可收∧有 READY 机=washer-no-capacity 观测臂响后不拦投相（有脏盘达下限落
            // 投相段投脏盘腾包自愈，Neo resolveTarget 臂 detail 同语义）
            BlockPos readyWasher = findWasher(level, maid, false);
            boolean readyExists = readyWasher != null;
            if (readyExists) {
                if (canReceiveCleanPlate(maid)) {
                    this.probeTarget = readyWasher; // 取相在先（F-9242 闸序换位保持——CLEAR_READY 机优先清）；T2 批B-2/F-9342 瞬态记录（start 只消费）
                    return true;
                }
                warnThrottled(level, maid, "washer-no-capacity",
                        "CLEAR_READY 机在场但背包收不下净盘（真堵/待腾包态——有脏盘达下限落投相段投脏盘腾包自愈）");
            }
            int dirty = countHeld(maid, WaiterCollectTask.DIRTY_PLATE_ID);
            if (dirty <= 0) {
                // M2/R1-fix F-9372 出口释放（诊断腿 findWasher 副作用认领随 false 出口清——防滞留锁）
                MrbTaskClaimBridge.releaseAll(maid.getUUID());
                return false; // 只拦投相（取相臂无下限闸——死锁链断根）
            }
            // 投相：脏盘≥下限（D③）+IDLE 机在
            int minPlates = ScheduleBoardBlockEntity.minPlatesToWashOf(level, machine.getBlockPos());
            if (dirty < minPlates) {
                // M2/R1-fix F-9372 出口释放（同上）
                MrbTaskClaimBridge.releaseAll(maid.getUUID());
                return false;
            }
            BlockPos idleWasher = findWasher(level, maid, true);
            if (idleWasher != null) {
                this.probeTarget = idleWasher; // T2 批B-2/F-9342 瞬态记录（start 只消费）
                return true;
            }
            // F-9245-Dishwash 半：zones null 判据前插+文案分句（R26 同因不同句）；W1 换段
            // 2026-12-08 zone 读点=执照工作区单源（原 prepZoneOf/storageZoneOf 店界双语义位随
            // 自动圈废弃退役——无执照工作区=发现面不可用，画区后自愈）
            if (OtcFaces.waiterWorkZone(maid) == null) {
                warnThrottled(level, maid, "zones-missing",
                        "无侍者执照工作区，洗碗机发现面不可用（断供因=执照区未画）");
                // M2/R1-fix F-9372 出口释放（同上）
                MrbTaskClaimBridge.releaseAll(maid.getUUID());
                return false;
            }
            if (!washerExists(level, maid)) {
                warnThrottled(level, maid, "washer-missing",
                        "背包脏盘≥下限但两区无洗碗机（断供可见）");
            }
            // M2/R1-fix F-9372 出口释放（机忙/全店无机=断供 WARN 前的认领清）
            MrbTaskClaimBridge.releaseAll(maid.getUUID());
            return false; // 机忙=等待常态（V4.1 busyWait 同语义）零 WARN
        } catch (Throwable t) {
            resetProbeState();
            // M2 认领释放（check 内发现面认领后异常退出防滞留锁——TTL/总龄兜底前的主动面）
            MrbTaskClaimBridge.releaseAll(maid.getUUID());
            logGuard(level, "check", t);
            return false; // 本拍不启动
        }
    }

    @Override
    protected void start(ServerLevel level, EntityMaid maid, long gameTime) {
        try {
            BlockPos washerPos = this.probeTarget;
            if (washerPos == null) {
                return; // T2 批B-2/F-9342 check 同拍已核（Behavior.tryStart check 真后同次调用内紧接
                // start，中间零游戏状态变化——重解析零正确性价值）漂移瞬态臂零动作自愈
            }
            // T2 批B-1/T3/F-9340 持锁：fork 行为入口写 TARGET_POS（即时动作臂先持锁再动作；stop 尾
            // 与 WALK_TARGET 双清并列释放）
            maid.getBrain().setMemory(ModEntities.TARGET_POS.get(), new BlockPosTracker(washerPos));
            // 阶段锚写入（F-9266——走位移动超时 200t 与驻留等待超时 1200t 共用起点；
            // per-maid persistentData 载体见类注）
            maid.getPersistentData().putLong(MRB_WASH_PHASE_SINCE, gameTime);
            if (isCloseEnough(maid, washerPos)) {
                if (arrive(level, maid, washerPos, gameTime)) {
                    // 腿③ 驻留接力锚（T-D4——投料成功面 walkTarget 重设到机位，下拍 canStillUse
                    // 到点分支驻留；消「投完 walkTarget 从未设置→立即 stop」病灶）
                    MemoryUtil.setWalkAndLookTargetMemories(maid, washerPos, washerPos,
                            this.movementSpeed, 0);
                }
            } else {
                MemoryUtil.setWalkAndLookTargetMemories(maid, washerPos, washerPos,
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
            if (target == null) {
                return false;
            }
            if (!isCloseEnough(maid, target)) {
                // 走位中：移动超时 200t（0.3.12 TaskSafetyConfig.moveTimeoutTicks 形态对齐——超时必响观测）
                if (gameTime - phaseSinceOf(maid) > DISHWASH_MOVE_TIMEOUT_TICKS) {
                    warnThrottled(level, maid, "move-timeout",
                            "洗碗走位超时（200t 未到机/架位，行为退出下拍重探自愈）");
                    return false;
                }
                return true;
            }
            // 到点分相动作（T-D4 腿②——投料提前至到点当拍：READY 竞态当面取；IDLE∧有脏盘=
            // 投料当拍（锚已重写）后驻留；其余走 dwellContinue 既有判（机 IDLE 且无脏盘=false
            // 竞态自愈退出、洗中段=粘滞等待）语义不变）
            if (level.getBlockEntity(target) instanceof DishwasherBlockEntity dw) {
                if (dw.canTakeCleanPlates()) {
                    takeAndReport(level, maid, target);
                    return true;
                }
                if (dw.canInsertDirtyPlates() && countHeld(maid, WaiterCollectTask.DIRTY_PLATE_ID) > 0) {
                    return insertDirtyInto(level, maid, dw, target, gameTime); // T-D4 腿② 投料当拍（R3-fix [2] 返回值消费——写机失败=字段漂移持续态，false=行为退出下窗重探，禁每 tick extract→写→回塞空转与 wait-timeout 结构性短路）
                }
            }
            return dwellContinue(level, maid, target, gameTime);
        } catch (Throwable t) {
            resetProbeState();
            logGuard(level, "canStillUse", t);
            return false; // 降级=本拍不续，行为自然 stop
        }
    }

    /**
     * 驻留相续行判据（F-9266 七阶段驻留化——对齐 0.3.12 V2DishwashingBehavior case4
     * 「等洗好」显式驻留阶段，TaskSafetyConfig 等待超时 1200t 形态）：到点洗碗机位驻留
     * 等待机洗完成。退出臂=BE 消失（false 静默——方块级异动非错误）、机回 IDLE
     * （canInsertDirtyPlates true=洗完被取空/被他人抢投——相位机下拍自愈，零 WARN 正常
     * 竞态）、等待超时 1200t（WARN 必响——观测面三响之一，附 BE 状态反推诊断）；续行=
     * else（BE state 1..4 推进段粘滞等待，tick 轮询当场取承接 ready 面）。
     */
    private boolean dwellContinue(ServerLevel level, EntityMaid maid, BlockPos target,
            long gameTime) {
        if (!(level.getBlockEntity(target) instanceof DishwasherBlockEntity dw)) {
            return false;
        }
        if (dw.canInsertDirtyPlates()) {
            return false; // 机回 IDLE=竞态自愈面（见方法注——零 WARN 正常竞态）
        }
        if (gameTime - phaseSinceOf(maid) > DISHWASH_WAIT_TIMEOUT_TICKS) {
            warnThrottled(level, maid, "wait-timeout",
                    "洗碗驻留等洗超时（1200t 机未达 CLEAR_READY，BE state="
                            + washStateOf(dw) + " storedPlates=" + dw.getStoredPlates() + "，退出观测粘滞）");
            return false;
        }
        return true;
    }

    /** BE 洗碗机状态三态反推诊断面（state private 无 getter——canTake/canInsert 谓词反推，getStoredPlates javap public）。 */
    private static String washStateOf(DishwasherBlockEntity dw) {
        if (dw.canTakeCleanPlates()) {
            return "5(CLEAR_READY)";
        }
        return dw.canInsertDirtyPlates() ? "0(IDLE)" : "1-4(推进段)";
    }

    /** 阶段锚读面（缺=0 起点重置——重启/载体丢失优雅降级，超时判据从 0 起算下拍自愈）。 */
    private static long phaseSinceOf(EntityMaid maid) {
        return maid.getPersistentData().getLong(MRB_WASH_PHASE_SINCE);
    }

    @Override
    protected void tick(ServerLevel level, EntityMaid maid, long gameTime) {
        try {
            BlockPos target = walkTargetOf(maid);
            if (target == null) {
                return;
            }
            if (!isCloseEnough(maid, target)) {
                // 走位中每 10t 续写（vanilla 键 setIfAbsent——原逻辑保形）
                if (gameTime % 10L == 0L) {
                    MemoryUtil.setIfAbsent(maid, MemoryModuleType.WALK_TARGET,
                            new WalkTarget(target, this.movementSpeed, 0));
                }
                return;
            }
            // 驻留相轮询（F-9266——state==5 当场取，动作与结果绑同一段驻留；R3-fix [3] 订正：
            // 每 tick 轮询，远小于机洗全程 134t 上限；走位续写 10t=上方 %10 门行）
            if (level.getBlockEntity(target) instanceof DishwasherBlockEntity dw
                    && dw.canTakeCleanPlates()) {
                takeAndReport(level, maid, target);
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
                // 终结单相（T-D4 腿①——stop 体内无投料调用=钉WASH-STOP-NARROW 负向锚；
                // 本线无归架相与 putCleanPlateToShelf 件=归架 WaiterRestockTask 盘腿既有
                // 承载不变，终结=取盘单相——fact-check §四-4）
                if (level.getBlockEntity(target) instanceof DishwasherBlockEntity dw
                        && dw.canTakeCleanPlates()) {
                    takeAndReport(level, maid, target);
                }
            }
        } catch (Throwable t) {
            resetProbeState();
            logGuard(level, "stop", t); // 记忆双清在 catch 外必达（状态配对纪律）
        }
        this.probeTarget = null; // T2 批B-2/F-9342 瞬态复位（stop 尾，照 Pack:235-252）
        // M2 认领全清（stop 全出口释放单点——终结两相到点臂在前已完成动作；releaseAll
        // 按认领者删，TARGET_POS 锁互斥保证同女仆 stop 时名下认领均属本行为链，无误删面）
        MrbTaskClaimBridge.releaseAll(maid.getUUID());
        // stop 清锚=终结清（投料续不清——投料续锚随驻留自然终结/takeAndReport 清，时序区分见 T-D4）
        maid.getPersistentData().remove(MRB_WASH_PHASE_SINCE); // 阶段锚与注销成对清（F-9266 配对纪律）
        maid.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
        maid.getBrain().eraseMemory(ModEntities.WALK_TARGET.get());
        maid.getBrain().eraseMemory(ModEntities.TARGET_POS.get()); // T2 批B-1/F-9340 持锁释放（start 写 TARGET_POS→stop 释）
        maid.setDeltaMovement(Vec3.ZERO);
    }

    /**
     * 到点动作分相（跨拍漂移容忍面——机态迁移由公开谓词到点复检裁定；返回=true=投料成功
     * 〔驻留面成立——start 接力 walkTarget 使下拍 canStillUse 到点分支驻留，T-D4 腿③〕；
     * false=取盘/BE 缺位一臂式终结〔不接力〕）。取盘面=原生通道（{@link DishwashingBridge}
     * ——T-F9266 反射取相腿退役改形=fact-check §四-3）；投料面={@link #insertDirtyInto}
     * 单源（start 贴机/canStillUse 到点当拍/本方法三调用点共享——R18 单源收敛）。
     */
    private boolean arrive(ServerLevel level, EntityMaid maid, BlockPos washerPos, long gameTime) {
        if (!(level.getBlockEntity(washerPos) instanceof DishwasherBlockEntity washer)) {
            return false; // BE 缺位（拆机竞态）——零动作下窗重扫（原 insertDirty 判面保形）
        }
        if (washer.canTakeCleanPlates()) {
            takeAndReport(level, maid, washerPos);
            return false;
        }
        return insertDirtyInto(level, maid, washer, washerPos, gameTime);
    }

    /**
     * 投料动作单源（T-D4 腿①——原 insertDirty 投料段抽收改名，start 贴机〔经 arrive〕/
     * canStillUse 到点当拍两调用点共享=R18 单源收敛非新增机制；含 swing/INFO/锚重写三件）。
     * 返回=投料成功面（start 接力锚判定载体——腿③）。投料通道=反射 writeWasherState 件
     * 保形（F-8104 直迁：canInsert 复检→投量=min(背包实有,16)→先扣背包实扣→反射写机五
     * 字段[state/timer/storedPlates+两清臂——writeWasherState 单源 F-9249：state=2/timer=30/
     * storedPlates=实扣]→失败回塞守恒→setChanged+sendBlockUpdated；本线自研件非镜像且
     * 非病灶——fact-check §四-2）。锚重写=「等洗好」驻留等待起点（MRB_WASH_PHASE_SINCE
     * 投料续写点，R14 枚举见 stop 注）。下限闸只在 check 触发面（V4.1 reportDishwashIfDue
     * 同语义：线内投背包全量非投下限量）。
     */
    private boolean insertDirtyInto(ServerLevel level, EntityMaid maid,
            DishwasherBlockEntity dw, BlockPos dwPos, long gameTime) {
        if (dw == null || !dw.canInsertDirtyPlates()) {
            return false; // BE 缺位/非 IDLE（竞态或到点重判）——零动作下窗重扫
        }
        int held = countHeld(maid, WaiterCollectTask.DIRTY_PLATE_ID);
        int insert = Math.min(Math.max(0, held), WASHER_MAX_INSERT);
        if (insert <= 0) {
            return false; // 竞态（脏盘已他腿收走）——零动作
        }
        int taken = extractHeld(maid, WaiterCollectTask.DIRTY_PLATE_ID, insert);
        if (taken <= 0) {
            return false; // 背包实扣落空（计数竞态）——反射零写入零副作用
        }
        // F-9249 机态写入等价单源：setState 五字段等价写（含预览/动画两清臂）——失败臂
        // 语义留调用侧（F-8104：已扣盘回塞守恒；细节 WARN 已在 writeWasherState 节流留痕）
        if (!writeWasherState(level, dw, dwPos,
                WASHER_STATE_DIRTY_IN, WASHER_DIRTY_IN_TICKS, taken)) {
            putBackHeld(maid, taken);
            warnThrottled(level, maid, "washer-write-fail",
                    "投盘机态写入未生效（已扣脏盘回塞守恒）");
            return false;
        }
        maid.swing(InteractionHand.OFF_HAND);
        LOGGER.info("[mrb] 洗碗投盘：washer={} taken={}（机洗自动段=OTC 原生承载）",
                dwPos.toShortString(), taken);
        // 投完转「等洗好」驻留相（F-9266 七阶段驻留化核心——动作与结果绑同一段驻留，
        // 消「投完即 stop 脑外空闲」黑窗；锚重写=等待起点对齐 0.3.12 case4 stageSince）
        maid.getPersistentData().putLong(MRB_WASH_PHASE_SINCE, gameTime);
        return true;
    }

    /**
     * 取盘动作+取零必响（F-9266 观测面三响之一）：桥返回实取数，取零=已判 canTake 进场的
     * 竞态漂移信号——三诊断（BE 状态反推+storedPlates+背包余量探针）节流 WARN 禁静默；
     * 取成=清驻留锚+清 walkTarget 双键（行为下拍干净终结，stop 臂零动作）。原反射取相腿
     * 退役=取盘修法单源回归 OTC 原生 takeCleanPlates 通道（{@link DishwashingBridge}——
     * 全取+溢出掉地 WARN+FakePlayer 背包全量转移）；R2-fix T2 [2]：第三诊断探针换
     * canReceiveCleanPlate（F-9255 全量闸退役——check/resolveTarget 换 ≥1 探针、
     * findWasher 闸块删、本诊断换探针，钉WASH-PROBE 三腿；诊断值语义=「背包能否收 ≥1」）。
     */
    private void takeAndReport(ServerLevel level, EntityMaid maid, BlockPos dwPos) {
        int taken = DishwashingBridge.takeCleanPlatesFromDishwasher(level, maid, dwPos);
        if (taken > 0) {
            maid.swing(InteractionHand.OFF_HAND);
            LOGGER.info("[mrb] 洗碗取净盘：taken={} washer={} maid={}", taken,
                    dwPos.toShortString(), maid.getUUID());
            maid.getPersistentData().remove(MRB_WASH_PHASE_SINCE);
            maid.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
            maid.getBrain().eraseMemory(ModEntities.WALK_TARGET.get());
        } else {
            Object beNow = level.getBlockEntity(dwPos);
            if (beNow instanceof DishwasherBlockEntity dwNow) {
                warnThrottled(level, maid, "take-zero",
                        "判 READY 进场但取 0（竞态漂移信号——BE state="
                                + washStateOf(dwNow) + " storedPlates=" + dwNow.getStoredPlates()
                                + "，背包可收净盘=" + canReceiveCleanPlate(maid) + "）");
            } else {
                warnThrottled(level, maid, "take-zero", "判 READY 进场但取 0（竞态漂移信号——BE 缺位）");
            }
        }
    }

    /**
     * 洗碗机发现：两区扫 DishwasherBlockEntity，phase=true=IDLE（canInsertDirtyPlates）
     * /phase=false=CLEAR_READY（canTakeCleanPlates）——公开谓词直调，取最近。
     */
    @Nullable
    private BlockPos findWasher(ServerLevel level, EntityMaid maid, boolean phaseInsert) {
        BlockPos best = null;
        double bestDist = Double.MAX_VALUE;
        for (AbstractZone zone : zonesOf(level, maid)) {
            if (zone == null) {
                continue;
            }
            for (BlockPos pos : zone) {
                if (!level.isLoaded(pos)) {
                    continue;
                }
                if (!(level.getBlockEntity(pos) instanceof DishwasherBlockEntity washer)) {
                    continue;
                }
                boolean hit = phaseInsert ? washer.canInsertDirtyPlates() : washer.canTakeCleanPlates();
                if (!hit) {
                    continue;
                }
                // M2 认领互斥：他人有效认领机即跳过（谓词先行——best 竞争仅收无主/自己认领机）
                if (MrbTaskClaimBridge.claimedByOtherMaid(level.dimension().location().toString(),
                        MrbTaskClaimBridge.DOMAIN_WASH,
                        String.valueOf(pos.asLong()), maid.getUUID(), level.getGameTime())) {
                    continue;
                }
                double d = maid.blockPosition().distSqr(pos);
                if (d < bestDist) {
                    bestDist = d;
                    best = pos;
                }
            }
        }
        if (best != null) {
            // M2 选定即认领（与返回绑定；幂等续认领——TTL 1600t 覆盖驻留等待 1200t+移动 200t 全链）
            MrbTaskClaimBridge.claim(level.dimension().location().toString(),
                    MrbTaskClaimBridge.DOMAIN_WASH,
                    String.valueOf(best.asLong()), maid.getUUID(), level.getGameTime());
        }
        return best;
    }

    /** 两区任意洗碗机存在性（断供 WARN 判据——区分「机忙等待」与「全店无机」）。 */
    private boolean washerExists(ServerLevel level, EntityMaid maid) {
        for (AbstractZone zone : zonesOf(level, maid)) {
            if (zone == null) {
                continue;
            }
            for (BlockPos pos : zone) {
                if (level.isLoaded(pos)
                        && level.getBlockEntity(pos) instanceof DishwasherBlockEntity) {
                    return true;
                }
            }
        }
        return false;
    }

    private static Item cleanPlateItem() {
        return BuiltInRegistries.ITEM.get(WaiterRestockTask.CLEAN_PLATE_ID);
    }

    /**
     * 背包能收 ≥1 净盘判据（R2-fix T2 [2]——Neo 同名件 @ 3b05d0d 同形回植：simulate 探针
     * 探 1 枚余量空=可收；替 F-9255 全量闸 fitsCleanPlates〔量纲换 ≥1 后 washer 参无消费、
     * 方法名失真——替形非新增机制 R18 同形对齐〕）。消费点三处恰形（钉WASH-PROBE 腿 1）：
     * check 取相闸/resolveTarget 取相前置门/takeAndReport take-zero 第三诊断。
     */
    /** public static 化=T3/R1-fix F-9376 同族单源共享（Serve 取盘臂入口容量前提谓词消费——本类两调用点+跨类消费点判据单源 R18）。 */
    public static boolean canReceiveCleanPlate(EntityMaid maid) {
        IItemHandler inv = maid.getAvailableInv(false);
        ItemStack probe = new ItemStack(cleanPlateItem(), 1);
        return ItemHandlerHelper.insertItemStacked(inv, probe, true).isEmpty();
    }

    /** 背包指定物品计数（四件先例 countLeather/countCleanPlates 同构——注册键判型版）。 */
    private static int countHeld(EntityMaid maid, ResourceLocation itemId) {
        IItemHandler inv = maid.getAvailableInv(false);
        int n = 0;
        for (int i = 0; i < inv.getSlots(); i++) {
            ItemStack stack = inv.getStackInSlot(i);
            if (!stack.isEmpty()
                    && BuiltInRegistries.ITEM.getKey(stack.getItem()).equals(itemId)) {
                n += stack.getCount();
            }
        }
        return n;
    }

    /**
     * 背包指定物品实扣（V4.1 extractDirtyPlatesFromInv 直迁——extractItem 实返计数累计，
     * 逐槽扣 min(剩余, count)）。
     */
    private static int extractHeld(EntityMaid maid, ResourceLocation itemId, int max) {
        IItemHandler inv = maid.getAvailableInv(false);
        int remaining = max;
        int removed = 0;
        for (int i = 0; i < inv.getSlots() && remaining > 0; i++) {
            ItemStack stack = inv.getStackInSlot(i);
            if (stack.isEmpty()
                    || !BuiltInRegistries.ITEM.getKey(stack.getItem()).equals(itemId)) {
                continue;
            }
            int take = Math.min(remaining, stack.getCount());
            ItemStack ex = inv.extractItem(i, take, false);
            remaining -= ex.getCount();
            removed += ex.getCount();
        }
        return removed;
    }

    /** 已扣物品回塞守恒臂（F-8104 回滚面——满塞余量 spawnAtLocation 掉落保底可见）。 */
    private static void putBackHeld(EntityMaid maid, int count) {
        ItemStack back = new ItemStack(BuiltInRegistries.ITEM.get(WaiterCollectTask.DIRTY_PLATE_ID), count);
        ItemStack left = ItemHandlerHelper.insertItemStacked(maid.getAvailableInv(false), back, false);
        if (!left.isEmpty()) {
            maid.spawnAtLocation(left);
            LOGGER.warn("[mrb] 洗碗回塞背包满（掉落保底）：count={}", left.getCount());
        }
    }

    /**
     * 洗碗机字段反射（F-8126 形态直迁：getDeclaredField+setAccessible 每次获取——int
     * 字段读取代价低于缓存管理，漂移时自然失败进节流 WARN；键族=行为族「维度|behavior|
     * UID|女仆 UUID|washer-field|字段名」〔V4.1 用 shopKey=port 层无女仆上下文，本类有
     * maid 上下文统一行为族键〕）。
     */
    @Nullable
    private static Field washerField(ServerLevel level, BlockPos pos, String name) {
        try {
            Field f = DishwasherBlockEntity.class.getDeclaredField(name);
            f.setAccessible(true);
            return f;
        } catch (Throwable t) {
            if (RuntimeState.get().shouldLog(level.dimension().location() + "|behavior|" + UID
                    + "|washer-field|" + name, level.getGameTime(), DRIFT_WARN_INTERVAL_TICKS)) {
                LOGGER.warn("[mrb] 洗碗机私有字段反射漂移（field={}——OTC 版本更新面），投取盘拒做",
                        name);
            }
            return null;
        }
    }

    /**
     * 洗碗机态写入收敛单源（F-9249=OTC setState 等价 minus 无音效面——反射写序收敛一处
     * 消两调用点漂移面）：五字段写[state/timer/storedPlates/clientPreviewOpen=false/
     * lastAnimation=""]+setChanged+sendBlockUpdated flag 3（=sync() 等价，OTC setState
     * :162-174 反编译实读——交付态漏两清臂=预览态残留+二轮动画不重播病）。返回语义
     * （F-9256 降级粒度两级）：true=功能三字段[state/timer/storedPlates]已写（外观清臂
     * 尽力）；false=功能三字段未写→既有失败臂兜（守恒语义归调用侧：投相回塞背包、取相
     * 机态零变；细节 WARN=本方法 washer-write 键族节流，maid 无关键族=异常拦截面与
     * logGuard 同形）。字段漂移面两级：功能三字段任一漂移→整组不写返 false（原子组——
     * storedPlates=insertDirty 实扣记账，半写=守恒破 R13）；外观两字段漂移→best-effort
     * 跳过（降级=动画不重播，washerField DRIFT WARN 既有响面）不阻断功能写不改返回值。
     */
    private static boolean writeWasherState(ServerLevel level, DishwasherBlockEntity washer,
            BlockPos pos, int state, int timer, int storedPlates) {
        Field st = washerField(level, pos, "state");
        Field tm = washerField(level, pos, "timer");
        Field pl = washerField(level, pos, "storedPlates");
        Field preview = washerField(level, pos, "clientPreviewOpen");
        Field anim = washerField(level, pos, "lastAnimation");
        // F-9256 功能原子组：state/timer/storedPlates=OTC 状态机迁移不可分单元（storedPlates
        // =insertDirty 实扣记账，半写=守恒破 R13）——任一漂移整组不写返 false（失败臂归调用
        // 侧守恒：投相回塞/取相机态零变）
        if (st == null || tm == null || pl == null) {
            return false;
        }
        try {
            // OTC setState 写序（:162-168 实读）：state/timer/storedPlates 功能组
            st.setInt(washer, state);
            tm.setInt(washer, timer);
            pl.setInt(washer, storedPlates);
        } catch (Throwable t) {
            if (RuntimeState.get().shouldLog(level.dimension().location() + "|behavior|" + UID
                    + "|washer-write", level.getGameTime(), DRIFT_WARN_INTERVAL_TICKS)) {
                LOGGER.warn("[mrb] 洗碗机态五字段写未生效（setState 等价面中断——守恒臂归调用侧）：washer={} type={}",
                        pos.toShortString(), t.getClass().getSimpleName());
            }
            return false;
        }
        // F-9256 外观两清臂 best-effort：缺失只降级为「动画不重播」（washerField DRIFT WARN
        // 既有响面），不阻断功能写、不改返回值
        try {
            if (preview != null) {
                preview.setBoolean(washer, false);
            }
            if (anim != null) {
                anim.set(washer, "");
            }
        } catch (Throwable t) {
            if (RuntimeState.get().shouldLog(level.dimension().location() + "|behavior|" + UID
                    + "|washer-write", level.getGameTime(), DRIFT_WARN_INTERVAL_TICKS)) {
                LOGGER.warn("[mrb] 洗碗机外观清臂写未生效（降级=动画不重播，功能态已写）：washer={} type={}",
                        pos.toShortString(), t.getClass().getSimpleName());
            }
        }
        washer.setChanged();
        level.sendBlockUpdated(pos, washer.getBlockState(), washer.getBlockState(), 3);
        return true;
    }

    /** 发现域单区迭代（W1 换段 2026-12-08 换源=执照工作区单区单源——原 prepZone+storageZone
     * 双区等值折叠迭代随自动圈废弃退役；null=区未画（C-3 B 类无回退，画区后自愈）。 */
    private static Iterable<AbstractZone> zonesOf(ServerLevel level, EntityMaid maid) {
        AbstractZone zone = OtcFaces.waiterWorkZone(maid);
        if (zone == null) {
            return java.util.List.of();
        }
        return java.util.List.of(zone);
    }

    /**
     * 五覆写异常守卫（F-9246 防复发规则：catch(Throwable)+logGuard 家族形态——Neo 线
     * 同构对拍；键族=「维度|behavior|UID|guard-face」与业务暂缓 warnThrottled 键面不同
     * 不合并=R26 分句；跨女仆共享节流键=Neo 形态对齐；arrive/insertDirty/takeClean=
     * start/stop 调用链内已被外层覆盖不加内层；T2 批B-2/F-9342 后本类有 probeTarget
     * 瞬态，五覆写 guard catch 附带复位面=resetProbeState 成对）。
     */
    private static void logGuard(ServerLevel level, String face, Throwable t) {
        if (RuntimeState.get().shouldLog(level.dimension().location() + "|behavior|" + UID
                + "|guard-" + face, level.getGameTime(), WARN_INTERVAL_TICKS)) {
            LOGGER.error("[mrb] 洗碗守卫拦截：face={}", face, t);
        }
    }

    /** 瞬态目标复位（状态配对：写=check 解析成功臂，复位=stop 尾+五覆写 guard catch 成对——T2 批B-2/F-9342 照 WaiterPackTask.resetLegState 模板）。 */
    private void resetProbeState() {
        this.probeTarget = null;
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
     * 行为告警节流闸（F-9044 三句式+F-8302 键文分离——Serve/Greet 家族模板同形收编
     * R2-fix T5 [7]：RuntimeState.shouldLog 按 causeKey 节流；键族=「维度|behavior|
     * 行为 UID|女仆 UUID|causeKey」稳定字面量，动态状态值只进 detail 不入键——旧形态
     * 动态诊断拼 cause=逐组合绕过 200t 节流+throttleAt 随组合无界增长病灶除根）。
     */
    private static void warnThrottled(ServerLevel level, EntityMaid maid, String causeKey,
            String detail) {
        String key = level.dimension().location() + "|behavior|" + UID
                + "|" + maid.getUUID() + "|" + causeKey;
        if (RuntimeState.get().shouldLog(key, level.getGameTime(), WARN_INTERVAL_TICKS)) {
            LOGGER.warn("[mrb] 洗碗暂缓：{}（可见告警非静默回落）", detail);
        }
    }
}
