package com.icewolf.maidrestaurant.business.adapter.behavior;

import cn.breezeth.ordertocook.block.entity.DishwasherBlockEntity;
import cn.breezeth.ordertocook.block.entity.OrderMachineBlockEntity;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.google.common.collect.ImmutableMap;
import com.icewolf.maidrestaurant.business.adapter.block.ScheduleBoardBlockEntity;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.DishwashingBridge;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.MrbDishwasherExt;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.MrbTaskClaimBridge;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.OtcFaces;
import com.icewolf.maidrestaurant.business.adapter.registry.ModAttachments;
import com.icewolf.maidrestaurant.business.domain.RuntimeState;
import com.icewolf.maidrestaurant.business.domain.ShopRules;
import com.mastermarisa.maid_restaurant.data.zone.AbstractZone;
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
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 侍者·洗碗（fork 新增线，wiki :519「洗碗线（背包脏盘≥下限→塞洗碗机→机洗等待→取净盘
 * →归餐盘架）」——0.3 双行为结构之洗碗侧 V5 形态；WP12 主题②洗碗链新写，Neo 基准线；
 * T-F9266 七阶段驻留化改版 2026-12-03，用户拍板对齐 0.3.12 V2DishwashingBehavior）。
 *
 * <p>五段承载（对照 wiki :519 逐段）：①触发=背包脏盘≥洗碗下限阈值（D-2/F-9262——打单机
 * 附件 {@link ShopRules} 现值，无板缺省臂同值）
 * ②塞洗碗机=DishwasherBlockEntityMixin fork 口投料（BE 五段机内部自驱——机洗段 OTC
 * 原生自动化 DIRTY_IN 30t→WASHING 40/80t→CLEAR_OUT 24t，fork 零介入零轮询等待）
 * ③取净盘=原生 takeCleanPlates(FakePlayer) 通道（T-F9266 改版——{@link DishwashingBridge}
 * 直迁 0.3.12 takeCleanPlatesFromDishwasher，mrb$takeCleanPlatesTo 容量内取镜像退役=
 * 修法单源回归原生：全取+溢出掉地 WARN+FakePlayer 背包全量转移）
 * ④归餐盘架=缺额餐盘架两遍法放入（T7/F-9248 收口=WaiterRestockTask 放盘段单源直引）。
 * 相位=resolveTarget 单源自观察分相保持（持净盘→归架；机 ready∧包能收→走机取净盘
 * 腾机优先于投料；脏盘≥阈值→走机投料）。</p>
 *
 * <p>七阶段驻留化（T-F9266 核心——0.3.12 V2DishwashingBehavior case4「等洗好」显式
 * 驻留阶段对齐；T-D4 时序重构 2026-12-03——投料动作从 stop 到点臂前移至 start 贴机/
 * canStillUse 到点当拍（R1-fix [5]「投完即 stop、等待锚被清」错序除根），投完接力
 * walkTarget 驻留，本段宣称自此与实现归一）：投完不 stop 转「等洗好」驻留相（tick 每 tick
 * 轮询 canTakeCleanPlates——无 10t 门，10t 门仅走位分支续写 WALK_TARGET〔F-9375 改述〕，
 * state==5 当场取——动作与结果绑同一段驻留，消「投完即 stop 脑外空闲+READY 后一臂式
 * 单点触发」黑窗）；等待超时 1200t/移动超时 200t=0.3.12 TaskSafetyConfig 同值双超时形态；
 * 驻留相退出臂=BE 消失/机回 IDLE（canInsertDirtyPlates true=洗完被取空或被抢投——相位机
 * 下拍自愈，零 WARN 正常竞态）/等待超时（WARN 必响观测粘滞）。载体=行为 duration=等待
 * 1200+移动 200+余量 100（vanilla timedOut 硬顶须容纳等待超时观测先响——R2[2]；其余
 * 相位 canStillUse false 自然早退不变）+per-maid persistentData 阶段锚（mrb_wash_phase_since——
 * getPersistentData=NeoForge 21.1.251 Entity patch 实证〔V5.0定稿批方案.md:151 BlockEntity
 * patch 同族〕；start 写/投完重写/驻留终结与 stop 恒清=配对纪律；实例态＝check→start
 * 同拍传递（probeTarget 瞬态——T5/F-9342，stop 尾与五覆写 catch 成对复位；阶段锚
 * persistentData 面不变））。</p>
 *
 * <p>阈值=D-2/F-9262 打单机附件现值（排班表 GUI 阈值行编辑视图=同批落位；无板缺省
 * {@link ShopRules#DEFAULT_MIN_PLATES_TO_WASH}=forge GameplayConfig :43 同源）。
 * 发现面=执照工作区单区单源扫（{@link OtcFaces#waiterWorkZone}——工作区批 C-2/C-3；
 * 沿革=inWaiterZone 圈谓词/prepZone+storageZone 双区扫借用随工作区批退役；区外洗碗机
 * 不发现）。排班闸=SCHED_AUTO_WASH
 * 「洗碗」（数据面 WP10 已恢复默认开；D-5 显式配对门=机缺位→false，参照 forge
 * WaiterWashTask :108-110 形态——供链传导防御面）。观测面三响（F-9266）=取零（判 READY
 * 进场实取 0=竞态漂移，三诊断 BE 状态反推/storedPlates/背包余量）+溢出（桥内 popResource
 * WARN 直迁）+超时（等待 1200t/移动 200t 双面）。</p>
 *
 * <p>投取动作=投料 {@link MrbDishwasherExt} 接口 cast（mixin fork 口——T-F9266 后余投料
 * 口单法）；归架段=WaiterRestockTask 放盘段单源直引（T7/F-9248 收口——两遍法 F-9141/
 * F-9149 补偿/T9 compensated 判读语义在 Restock 侧 static 逐行保形承载，键族 taskUid
 * 参数化仍归本类 UID）。锁键=TARGET_POS VALUE_ABSENT（Neo 1.21.1 家规）；五覆写
 * catch(Throwable)+logGuard 护栏；warnThrottled F-8302 键文分离。驻留相与脑优先级：
 * T3/F-9340 后 fork 差事 start 持锁写 TARGET_POS、stop 释放——运行窗同键行为（上游走位
 * 与兄弟差事）被入口 VALUE_ABSENT 闸挡住（原「空闸下可被 start」互斥窗闭合，宣称与码面
 * 归一），锁随 stop 释放后相位机下拍重启自愈（机 ready 臂②重新命中）。
 * 多女仆并发投同一机=后到者 canInsertDirtyPlates false（state!=0）零动作自愈——BE 状态机
 * 仍是投料内容闸；发现/取净面的跨女仆互斥自 M2 起=DOMAIN_WASH 认领承载（findWasher
 * 谓词+claim 与其 javadoc 释放契约同源——F-9375 改述）。</p>
 */
public class WaiterWashTask extends MaidCheckRateTask {

    public static final String UID = "MrbWash";
    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/WaiterWash");
    private static final long WARN_INTERVAL_TICKS = 200L;
    /** 脏盘注册键（OTC ModItems :66 dirty_plate 注册名实证）。 */
    public static final ResourceLocation DIRTY_PLATE_ID = ResourceLocation.fromNamespaceAndPath("ordertocook", "dirty_plate");

    private final float movementSpeed;
    private final double closeEnoughDistSqr;

    /** check→start 同拍瞬态目标（T5/F-9342——照 WaiterPackTask probe 模板：check 解析成功时写，start 只消费；stop 尾与五覆写 catch 成对复位）。 */
    @Nullable
    private BlockPos probeTarget;

    /**
     * 驻留等待超时（0.3.12 TaskSafetyConfig 等待超时 1200t 同值——机洗全程 ≤134t
     * 反编译 :44-48（DIRTY_IN 30+WASHING 40/80+CLEAR_OUT 24），9 倍余量）。
     */
    private static final long DISHWASH_WAIT_TIMEOUT_TICKS = 1200L;
    /** 走位移动超时（0.3.12 TaskSafetyConfig.moveTimeoutTicks 200t 同值）。 */
    private static final long DISHWASH_MOVE_TIMEOUT_TICKS = 200L;
    /** 洗碗阶段锚键（per-maid persistentData——走位/驻留共用起点；stop 恒清=配对纪律）。 */
    private static final String MRB_WASH_PHASE_SINCE = "mrb_wash_phase_since";

    public WaiterWashTask(int maxInterval, float movementSpeed, double closeEnoughDist) {
        // duration=等待 1200+移动 200+余量 100（vanilla timedOut 硬顶须容纳等待超时观测
        // 先响——R2[2] 旧 1200=等待阈值同值，wait-timeout WARN 结构性不可达〔机器卡死
        // 静默退出〕；余量内联字面=duration 随阈值自动联动单源；其余相位 canStillUse
        // false 自然早退，退出时序不变）
        super(ImmutableMap.of(ModEntities.TARGET_POS.get(), MemoryStatus.VALUE_ABSENT),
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
            OrderMachineBlockEntity machine = OtcFaces.waiterPairedMachine(level, maid);
            if (machine == null) {
                // D-5 显式配对门（forge :108-110 形态——防上游腿闸放宽后供链失守；纯前置店零动作）
                return false;
            }
            if (!ScheduleBoardBlockEntity.isScheduleBoardEnabled(level,
                    machine.getBlockPos(), ScheduleBoardBlockEntity.SCHED_AUTO_WASH)) {
                return false;
            }
            BlockPos target = resolveTarget(level, maid, machine);
            if (target == null) {
                // F-9373 出口释放：诊断腿 findWasher(true) 可认领 READY 机后 resolveTarget
                // 返 null（脏盘<阈值），check false 无 stop=认领滞留+check 30-60t 续期 TTL 不封顶
                MrbTaskClaimBridge.releaseAll(maid.getUUID());
                return false;
            }
            this.probeTarget = target; // T5/F-9342 瞬态目标记录（start 只消费）
            return true;
        } catch (Throwable t) {
            resetProbeState();
            // M2 认领释放（check 内发现面认领后异常退出防滞留锁——TTL/总龄兜底前的主动面）
            MrbTaskClaimBridge.releaseAll(maid.getUUID());
            logGuard(level, "check", t);
            return false; // 降级=本拍无差事，不启动行为（guard ERROR 节流留痕——错误必须响）
        }
    }

    @Override
    protected void start(ServerLevel level, EntityMaid maid, long gameTime) {
        try {
            BlockPos target = this.probeTarget;
            if (target == null) {
                return; // T5/F-9342 check 同拍已核（Behavior.tryStart check 真后同次调用内紧接
                // start，中间零游戏状态变化——重解析零正确性价值）漂移瞬态臂零动作自愈
            }
            // T3/F-9340 持锁：fork 行为入口写 TARGET_POS（即时动作臂先持锁再动作；stop 尾
            // 与 WALK_TARGET 双清并列释放）
            maid.getBrain().setMemory(ModEntities.TARGET_POS.get(), new BlockPosTracker(target));
            // 阶段锚写入（F-9266——走位移动超时 200t 与驻留等待超时 1200t 共用起点；
            // per-maid persistentData 载体见类注）
            maid.getPersistentData().putLong(MRB_WASH_PHASE_SINCE, gameTime);
            if (isCloseEnough(maid, target)) {
                if (arrive(level, maid, target, gameTime)) {
                    // 腿③ 驻留接力锚（T-D4——投料成功面 walkTarget 重设到机位，下拍 canStillUse
                    // 到点分支驻留；消「投完 walkTarget 从未设置→立即 stop」病灶）
                    MemoryUtil.setWalkAndLookTargetMemories(maid, target, target,
                            this.movementSpeed, 0);
                }
            } else {
                MemoryUtil.setWalkAndLookTargetMemories(maid, target, target,
                        this.movementSpeed, 0);
            }
        } catch (Throwable t) {
            logGuard(level, "start", t);
        }
    }

    /**
     * 相位解析单源（臂序申报）：①持净盘→缺额餐盘架（归架优先——背包净化先于取机净盘，
     * 防背包净盘滞留放大）；②机内净盘可取∧背包能收 ≥1 净盘〔simulate 探针——F-9251 收口：
     * 缺额架析取支删除，归架由臂①承载；countCleanPlate==0 时缺额架与臂②动作面（取净盘
     * 入包）无交集，R1 判断书 T3-3a 草图缺陷修正〕→最近 READY 机（腾机优先于投料——堵机
     * 自解镜像 0.3 fork10⑤；绕阈值同 0.3 fork10⑥净盘发现腿）。R4-fix/F-9237 可执行目标
     * 判据+T3/F-9244 谓词收紧：臂谓词与 arrive 可动作集逐项相等（常态）；washer-no-capacity
     * 节流 WARN=臂②判据 false 而 READY 机在场（真堵/待腾包态——有脏盘达洗碗下限下探臂③
     * 投脏盘腾包、持净盘且有缺额餐盘架走臂①归架腾位后自愈，观测面恢复=R1 T3-3a 响面
     * 设计原意）；③脏盘≥阈值→
     * 最近 IDLE 机（投料触发）；全无=null（零动作）。到点漂移=内容闸零动作自愈（F-9231
     * 同族；竞态半边由既有零动作自愈+行为重启承载，如实申报）。
     */
    @Nullable
    private BlockPos resolveTarget(ServerLevel level, EntityMaid maid,
            OrderMachineBlockEntity machine) {
        if (WaiterRestockTask.countCleanPlate(maid) > 0) {
            BlockPos shelf = WaiterRestockTask.findDeficitPlateShelf(level, maid, machine, UID);
            if (shelf != null) {
                return shelf;
            }
        }
        BlockPos washerReady = null;
        if (canReceiveCleanPlate(maid)) {
            washerReady = findWasher(level, maid, machine, true);
        } else if (findWasher(level, maid, machine, true) != null) {
            // F-9373 诊断腿副作用分离：本臂 findWasher(true) 只为判空发 WARN，认领副作用与
            // 返回解绑——进分支即释放（此处名下认领仅诊断腿一处，臂①返 null 零认领，releaseAll
            // 等价精准单键释放免新增桥 API），恢复「选定即认领与返回绑定」字面
            MrbTaskClaimBridge.releaseAll(maid.getUUID());
            // F-9254 文案精度（R21 宣称面=钉面——观测文案与臂③阈值≥N/臂①缺额架前置对齐）
            warnThrottled(level, maid, "washer-no-capacity", "洗碗机已备净盘但背包无余量（真堵/待腾包态——有脏盘达洗碗下限则下探臂③投脏盘腾包，持净盘且有缺额餐盘架则臂①归架腾位后自愈；积压上限=背包容量有界）");
        }
        if (washerReady != null) {
            return washerReady;
        }
        if (countDirtyPlate(maid) >= minPlatesToWashOf(level, maid, machine)) {
            return findWasher(level, maid, machine, false);
        }
        return null;
    }

    /**
     * 洗碗下限阈值读面（D-2/F-9262 案 B——打单机附件 ShopRules 现值；机缺位/未配对=
     * {@link ShopRules#DEFAULT_MIN_PLATES_TO_WASH} 缺省臂，与 forge minPlatesToWashOf
     * 无板缺省 3 同口径；写面=排班表 GUI 阈值行 TYPE_MIN_PLATES 包，消费链零改动）。
     */
    private static int minPlatesToWashOf(ServerLevel level, EntityMaid maid,
            OrderMachineBlockEntity machine) {
        // F-9221 绑店链锚（R26 对称——阈值与发现面同店，防多店紧邻读邻店阈值；T5/F-9347
        // machine 形参同源传递——check 根解析单次，本方法不再重解析）
        return machine == null ? ShopRules.DEFAULT_MIN_PLATES_TO_WASH
                : machine.getData(ModAttachments.SHOP_RULES).minPlatesToWash();
    }

    /**
     * 背包能收 ≥1 净盘判据（T3/F-9244 臂②可执行判据——simulate 探针，镜像 Restock
     * canExtract 探针形态 R18 同判据家族：insertItemStacked simulate=true 余量空=可收下，
     * 探针非空/空=可执行；耗材引用=WaiterRestockTask.CLEAN_PLATE_ID 单源直引）。
     * F-9251 收口注：R1-fix 曾并「∨缺额架」析取支，其边际生效面只在包满且无净盘态且与
     * 臂②动作面（取净盘入包）无交集（判据失效残臂）——本批删除，堵态 WARN 恢复可达
     * （R1 判断书 T3-3a 响面设计原意恢复）。
     * 消费方申报（public static 跨类共享先例=countCleanPlate/findDeficitPlateShelf，T5/F-9347
     * 口径）：本类臂②可执行判据/取零诊断+WaiterServeTask 取盘臂入口容量谓词（F-9376——
     * 容量是女仆状态非候选状态，签名不变零回归）。
     */
    public static boolean canReceiveCleanPlate(EntityMaid maid) {
        IItemHandler inv = maid.getAvailableInv(false);
        ItemStack probe = new ItemStack(
                BuiltInRegistries.ITEM.get(WaiterRestockTask.CLEAN_PLATE_ID), 1);
        return ItemHandlerHelper.insertItemStacked(inv, probe, true).isEmpty();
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
                            "洗碗走位超时（200t 未到机/架位——行为退出下拍重探自愈）");
                    return false;
                }
                return true;
            }
            // 到点分相动作（T-D4 腿②——投料提前至到点当拍：READY 竞态当面取；IDLE∧有脏盘=
            // 投料当拍（锚已重写）后驻留；其余走 dwellContinue 既有判（机 IDLE 且无脏盘=false
            // 竞态自愈退出、洗中段=粘滞等待）语义不变）
            Object be = level.getBlockEntity(target);
            if (be instanceof DishwasherBlockEntity dw && be instanceof MrbDishwasherExt ext) {
                if (dw.canTakeCleanPlates()) {
                    takeAndReport(level, maid, target);
                    return true;
                }
                if (dw.canInsertDirtyPlates() && countDirtyPlate(maid) > 0) {
                    insertDirtyInto(level, maid, dw, ext, target, gameTime); // T-D4 腿② 投料当拍
                    return true;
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
     * else（BE state 1..4 推进段粘滞等待，tick 轮询当场取承接 ready 面）。归架目标
     * （非洗碗机 BE）=false 一臂式到点动作（stop 臂承载）不驻留。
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
                    "洗碗驻留等洗超时（1200t 机未达 CLEAR_READY——BE state=" + washStateOf(dw)
                            + " storedPlates=" + dw.getStoredPlates() + "，退出观测粘滞）");
            return false;
        }
        return true;
    }

    /** BE 洗碗机状态三态反推诊断面（state private 无 getter——canTake/canInsert 谓词反推，getStoredPlates :91 public）。 */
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
            // 驻留相轮询（F-9266——state==5 当场取，动作与结果绑同一段驻留；每 tick 无门粒度
            // 远小于机洗全程 134t 上限——F-9375 改述：无 10t 门，与类注宣称同源）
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
     * 记忆键配对面（三点=F-9137 锁锚分离纪律，WaiterPlateTask 同构）：写=start 走位三写
     * +tick setIfAbsent vanilla 键；读=canStillUse/walkTargetOf/stop 到点臂；清=stop 双清
     * （vanilla 键+自定义锚键）；锁=入口 VALUE_ABSENT（TARGET_POS——T3/F-9340 start 持、stop 释）。
     */
    /**
     * 记忆键配对面（三点=F-9137 锁锚分离纪律，WaiterPlateTask 同构）：写=start 走位三写
     * +tick setIfAbsent vanilla 键；读=canStillUse/walkTargetOf/stop 到点臂；清=stop 双清
     * （vanilla 键+自定义锚键）；锁=入口 VALUE_ABSENT（TARGET_POS）。
     * T-D4 腿①收窄申报：stop 到点臂=终结清两相（canTake→取盘/非洗碗机→归架）——投料已
     * 前移至 start 贴机/canStillUse 到点当拍，stop 不再投料，「投完重写锚→本方法恒清」
     * 错序除根。R14 枚举对账：MRB_WASH_PHASE_SINCE 写点=start 起点锚/insertDirtyInto
     * 投料续、读点=canStillUse 走位超时+dwellContinue 等待超时、清点=stop 终结/
     * takeAndReport 取盘成功——接触点集合不变，只改「谁在何时到达清点」。
     */
    @Override
    protected void stop(ServerLevel level, EntityMaid maid, long gameTime) {
        try {
            BlockPos target = walkTargetOf(maid);
            if (target != null && isCloseEnough(maid, target)) {
                // 终结两相（T-D4 腿①——stop 体内无投料调用=钉WASH-STOP-NARROW 负向锚）
                Object be = level.getBlockEntity(target);
                if (be instanceof DishwasherBlockEntity dw && dw.canTakeCleanPlates()) {
                    takeAndReport(level, maid, target);
                } else if (!(be instanceof MrbDishwasherExt)) {
                    WaiterRestockTask.putCleanPlateToShelf(level, maid, target, UID, "洗碗放盘");
                }
            }
        } catch (Throwable t) {
            resetProbeState();
            logGuard(level, "stop", t);
        }
        this.probeTarget = null; // T5/F-9342 瞬态复位（stop 尾，照 Pack:235-252）
        // M2 认领全清（stop 全出口释放单点——终结两相到点臂在前已完成动作；releaseAll
        // 按认领者删，TARGET_POS 锁互斥保证同女仆 stop 时名下认领均属本行为链，无误删面）
        MrbTaskClaimBridge.releaseAll(maid.getUUID());
        // stop 清锚=终结清（投料续不清——投料续锚随驻留自然终结/takeAndReport 清，时序区分见 T-D4）
        maid.getPersistentData().remove(MRB_WASH_PHASE_SINCE); // 阶段锚与注销成对清（F-9266 配对纪律）
        maid.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
        maid.getBrain().eraseMemory(ModEntities.WALK_TARGET.get());
        maid.getBrain().eraseMemory(ModEntities.TARGET_POS.get()); // T3/F-9340 持锁释放（start 写 TARGET_POS→stop 释）
        maid.setDeltaMovement(Vec3.ZERO);
    }

    // ============ 单点护栏（Neo 线行为类 T1/R3fix 纪律——WaiterRestockTask 同构；无字段态纯日志）============

    /** 护栏日志（键与文案按消费面分句 R26——face=五覆写名；禁静默吞）。 */
    private void logGuard(ServerLevel level, String face, Throwable t) {
        String key = level.dimension().location() + "|behavior|" + UID + "|guard-" + face;
        if (RuntimeState.get().shouldLog(key, level.getGameTime(), WARN_INTERVAL_TICKS)) {
            LOGGER.error("[mrb] WaiterWashTask {} 面异常拦截（行为终止）", face, t);
        }
    }

    /** 瞬态目标复位（状态配对：写=check 解析成功臂，复位=stop 尾+五覆写 guard catch 成对——T5/F-9342 照 WaiterPackTask.resetLegState 模板）。 */
    private void resetProbeState() {
        this.probeTarget = null;
    }

    /**
     * 到点动作分相（与 resolveTarget 臂谓词同源——按机状态分相防「取净目标走成投料臂」
     * 相位漂移：canTakeCleanPlates 优先=腾机自解镜像 0.3 case3 先取净腾位语义）；洗碗机
     * 取盘面=原生通道（{@link DishwashingBridge}——T-F9266 mrb$takeCleanPlatesTo 镜像
     * 退役改形）；投料面=mixin fork 口抽 {@link #insertDirtyInto} 单源（T-D4 腿①——
     * start 贴机与 canStillUse 到点当拍两调用点共享，投料不再从 stop 发生）；餐盘架面=
     * 放净盘两遍法（WaiterRestockTask.putCleanPlateToShelf 单源直引 T7/F-9248）。
     * 返回=true=投料成功（驻留面成立——start 接力 walkTarget 使下拍 canStillUse 到点
     * 分支驻留，T-D4 腿③）；false=取盘/归架一臂式终结（不接力）。
     */
    private boolean arrive(ServerLevel level, EntityMaid maid, BlockPos target, long gameTime) {
        Object be = level.getBlockEntity(target);
        // Object 收面先行接口判（编译期 DishwasherBlockEntity 与 mixin 注入接口静态无关联，
        // 原 arrive 同款形态）——cast=mixin 宿主结构自证（MrbDishwasherExt 唯一实现=
        // DishwasherBlockEntityMixin @Mixin(DishwasherBlockEntity.class)）
        if (be instanceof MrbDishwasherExt ext) {
            DishwasherBlockEntity dw = (DishwasherBlockEntity) be;
            if (dw.canTakeCleanPlates()) {
                takeAndReport(level, maid, target);
                return false;
            }
            return insertDirtyInto(level, maid, dw, ext, target, gameTime);
        }
        WaiterRestockTask.putCleanPlateToShelf(level, maid, target, UID, "洗碗放盘");
        return false;
    }

    /**
     * 投料动作单源（T-D4 腿①——原 arrive 投料段抽收，start 贴机/canStillUse 到点当拍
     * 两调用点共享=R18 单源收敛非新增机制；含 swing/INFO/锚重写三件保形）。返回=投料成功
     * 面（start 接力锚判定载体——腿③）。dw=判相上下文（canInsert 判据在调用侧/桥内
     * mrb$insertDirtyPlatesFrom 自带 state==0 守卫）；锚重写=「等洗好」驻留等待起点
     * （MRB_WASH_PHASE_SINCE 投料续写点，R14 枚举见 stop 注）。
     */
    private static boolean insertDirtyInto(ServerLevel level, EntityMaid maid,
            DishwasherBlockEntity dw, MrbDishwasherExt ext, BlockPos dwPos, long gameTime) {
        IItemHandler inv = maid.getAvailableInv(false);
        if (countDirtyPlate(maid) > 0 && ext.mrb$insertDirtyPlatesFrom(inv)) {
            maid.swing(InteractionHand.OFF_HAND);
            LOGGER.info("[mrb] 洗碗投脏盘：washer={} maid={}", dwPos.toShortString(), maid.getUUID());
            // 投完转「等洗好」驻留相（F-9266 七阶段驻留化核心——动作与结果绑同一段驻留，
            // 消「投完即 stop 脑外空闲」黑窗；锚重写=等待起点对齐 0.3.12 case4 stageSince）
            maid.getPersistentData().putLong(MRB_WASH_PHASE_SINCE, gameTime);
            return true;
        }
        return false;
    }

    /**
     * 取盘动作+取零必响（F-9266 观测面三响之一）：桥返回实取数，取零=已判 canTake 进场的
     * 竞态漂移信号——三诊断（BE 状态反推+storedPlates+背包余量探针）节流 WARN 禁静默；
     * 取成=清驻留锚+清 walkTarget 双键（行为下拍干净终结，stop 臂零动作）。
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
            String stateDiag = beNow instanceof DishwasherBlockEntity dwNow
                    ? washStateOf(dwNow) + " storedPlates=" + dwNow.getStoredPlates()
                    : "BE缺位";
            warnThrottled(level, maid, "take-zero",
                    "判 READY 进场但取 0（竞态漂移信号——BE state=" + stateDiag
                            + "，背包可收净盘=" + canReceiveCleanPlate(maid) + "）");
        }
    }

    /**
     * 洗碗机发现：执照工作区扫 DishwasherBlockEntity（ready=true 取 canTakeCleanPlates
     * 机=腾机臂，false 取 canInsertDirtyPlates 机=投料臂；工作区批 C-3 换源=
     * {@link OtcFaces#waiterWorkZone} 单源迭代——绑店机门保留店身份；zone 迭代 immutable
     * 命中即用；F-9221 单源替换 prepZone+storageZone 双区扫先例，C-3 再单区化
     * ——绑店机缺位=返 null gate 前置常态零 WARN；执照工作区未画=返 null 同形态）。
     * M2 认领互斥（V5.0 认领互斥批）：他人有效认领机即跳过（谓词先行契约）、选定即认领
     * 与返回绑定（幂等续认领——resolveTarget 多次调用自然续期）；域=DOMAIN_WASH、
     * 键=维度|域|机位 posLong 三元组（F-9374）；释放=check false 出口+check catch+stop 尾
     * releaseAll（桥类注释放契约）。
     */
    @Nullable
    private BlockPos findWasher(ServerLevel level, EntityMaid maid,
            OrderMachineBlockEntity machine, boolean ready) {
        if (machine == null) {
            return null; // 防御臂（check 根解析后恒非空——T5/F-9347 machine 形参同源传递）
        }
        AbstractZone zone = OtcFaces.waiterWorkZone(maid);
        if (zone == null) {
            return null; // 执照工作区未画=发现面空（工作区批 C-3 B 类无回退——画区后自愈）
        }
        BlockPos best = null;
        double bestDist = Double.MAX_VALUE;
        for (BlockPos pos : zone) {
            if (!level.isLoaded(pos)) {
                continue;
            }
            if (!(level.getBlockEntity(pos) instanceof DishwasherBlockEntity dw)) {
                continue;
            }
            boolean hit = ready ? dw.canTakeCleanPlates() : dw.canInsertDirtyPlates();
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
        if (best != null) {
            // M2 选定即认领（与返回绑定；幂等续认领——TTL 1600t 覆盖驻留等待 1200t+移动 200t 全链）
            MrbTaskClaimBridge.claim(level.dimension().location().toString(),
                    MrbTaskClaimBridge.DOMAIN_WASH,
                    String.valueOf(best.asLong()), maid.getUUID(), level.getGameTime());
        }
        return best;
    }

    /** 持脏盘计数（镜像 WaiterRestockTask.countLeather 形——耗材=ordertocook:dirty_plate，ModItems :66 注册名实证）。 */
    private static int countDirtyPlate(EntityMaid maid) {
        IItemHandler inv = maid.getAvailableInv(false);
        Ingredient plate = Ingredient.of(BuiltInRegistries.ITEM.get(DIRTY_PLATE_ID));
        int n = 0;
        for (int i = 0; i < inv.getSlots(); i++) {
            ItemStack stack = inv.getStackInSlot(i);
            if (!stack.isEmpty() && plate.test(stack)) {
                n += stack.getCount();
            }
        }
        return n;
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
            LOGGER.warn("[mrb] 洗碗暂缓：{}（可见告警非静默回落）", detail);
        }
    }
}
