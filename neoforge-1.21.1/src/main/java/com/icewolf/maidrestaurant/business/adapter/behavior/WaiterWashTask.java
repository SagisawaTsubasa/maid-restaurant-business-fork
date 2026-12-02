package com.icewolf.maidrestaurant.business.adapter.behavior;

import cn.breezeth.ordertocook.block.entity.DishwasherBlockEntity;
import cn.breezeth.ordertocook.block.entity.OrderMachineBlockEntity;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.google.common.collect.ImmutableMap;
import com.icewolf.maidrestaurant.business.adapter.block.ScheduleBoardBlockEntity;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.OtcFaces;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.MrbDishwasherExt;
import com.icewolf.maidrestaurant.business.domain.RuntimeState;
import com.mastermarisa.maid_restaurant.data.zone.AbstractZone;
import com.mastermarisa.maid_restaurant.init.ModEntities;
import com.mastermarisa.maid_restaurant.maid.behavior.base.MaidCheckRateTask;
import com.mastermarisa.maid_restaurant.utils.ChefScheduler;
import com.mastermarisa.maid_restaurant.utils.MemoryUtil;
import com.mastermarisa.maid_restaurant.utils.PosUtil;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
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
 * →归餐盘架）」——0.3 双行为结构之洗碗侧 V5 形态；WP12 主题②洗碗链新写，Neo 基准线）。
 *
 * <p>五段承载（对照 wiki :519 逐段）：①触发=背包脏盘≥{@link #WASH_MIN_PLATES}
 * ②塞洗碗机=DishwasherBlockEntityMixin fork 口投料（BE 五段机内部自驱——机洗段 OTC
 * 原生自动化 DIRTY_IN 30t→WASHING 40/80t→CLEAR_OUT 24t，fork 零介入零轮询等待）
 * ③取净盘=fork 口取料（canTakeCleanPlates=state==5∧有盘判定天然承载「机洗等待」）
 * ④归餐盘架=缺额餐盘架两遍法放入（T7/F-9248 收口=WaiterRestockTask 放盘段单源直引）。
 * 相位=resolveTarget 单源自观察分相（无实例状态，跨女仆共享安全——同 WaiterRestockTask
 * 口径）：持净盘→走缺额餐盘架归架；机内净盘可取且可执行（T3/F-9244 谓词收紧=背包能收
 * ≥1 净盘〔simulate 探针〕——F-9251 收口：缺额架析取支删除，零动作环消失）→走机取净盘
 * （腾机优先于投料——堵机自解镜像 0.3 fork10⑤「先取净盘腾位再回插」语义，V5 无任务上下文=下一拍
 * check 天然续走投料臂）；脏盘≥阈值→走机投料。0.3 TaskManager 断点续做/认领放行面
 * 不迁移（V5 行为任务打断=stop，下一拍 check 相位机天然重启——认领制已退役零对应面）。</p>
 *
 * <p>阈值=3（0.3 排班表默认值同源——forge GameplayConfig :43「排班表默认3、UI 上限10」
 * 实证；shortcut: V5 编辑面=两阈值编辑视图批〔排班表 GUI 阈值区已裁形——
 * ScheduleBoardScreen :18-19 裁形注〕，<何时升级>=编辑视图批接打单机附件阈值数据）。
 * 发现面=prepZone+storageZone 双区扫（洗碗机/餐盘架=厨房设施在 zone 内——同
 * WaiterRestockTask 口径；shortcut: 区外洗碗机不发现，<何时升级>=施工定⑪ 定位链批）。
 * 排班闸=SCHED_AUTO_WASH「洗碗」（数据面 WP10 已恢复默认开——本批落行为消费点；
 * machine null=跳闸同 WaiterPlateTask 口径）。</p>
 *
 * <p>投取动作={@link MrbDishwasherExt} 接口 cast（DishwasherBlockEntityMixin fork 口
 * ——interface 注入通道：BE 宿主实例即接口实现，调用点 instanceof pattern 编译期
 * 合法面）；归架段=WaiterRestockTask 放盘段单源直引（T7/F-9248 收口——两遍法 F-9141/
 * F-9149 补偿/T9 compensated 判读语义在 Restock 侧 static 逐行保形承载，键族 taskUid
 * 参数化仍归本类 UID；本类原 WASHER_MAX_PLATES 死件删除=真实上限在 mixin MRB$MAX_PLATES
 * 同值实证）。锁键=TARGET_POS VALUE_ABSENT（Neo 1.21.1 家规）；五覆写 catch(Throwable)
 * +logGuard 护栏；warnThrottled F-8302 键文分离。实例无状态（跨女仆共享安全）。多女仆
 * 并发投同一机=后到者 canInsertDirtyPlates false（state!=0）零动作自愈——BE 状态机天然
 * 互斥，零 fork 侧锁需求。</p>
 */
public class WaiterWashTask extends MaidCheckRateTask {

    public static final String UID = "MrbWash";
    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/WaiterWash");
    private static final long WARN_INTERVAL_TICKS = 200L;
    /** 洗碗触发阈值（0.3 排班表默认值同源——GameplayConfig :43「排班表默认3」实证）。 */
    public static final int WASH_MIN_PLATES = 3;
    /** 脏盘注册键（OTC ModItems :66 dirty_plate 注册名实证）。 */
    public static final ResourceLocation DIRTY_PLATE_ID = ResourceLocation.fromNamespaceAndPath("ordertocook", "dirty_plate");

    private final float movementSpeed;
    private final double closeEnoughDistSqr;

    public WaiterWashTask(int maxInterval, float movementSpeed, double closeEnoughDist) {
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
                    machine.getBlockPos(), ScheduleBoardBlockEntity.SCHED_AUTO_WASH)) {
                return false;
            }
            return resolveTarget(level, maid) != null;
        } catch (Throwable t) {
            logGuard(level, "check", t);
            return false; // 降级=本拍无差事，不启动行为（guard ERROR 节流留痕——错误必须响）
        }
    }

    @Override
    protected void start(ServerLevel level, EntityMaid maid, long gameTime) {
        try {
            BlockPos target = resolveTarget(level, maid);
            if (target == null) {
                return;
            }
            if (isCloseEnough(maid, target)) {
                arrive(level, maid, target);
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
     * 节流 WARN=臂②判据 false 而 READY 机在场（真堵/待腾包态——有脏盘下探臂③投脏盘腾包、
     * 持净盘走臂①归架腾位后自愈，观测面恢复=R1 T3-3a 响面设计原意）；③脏盘≥阈值→
     * 最近 IDLE 机（投料触发）；全无=null（零动作）。到点漂移=内容闸零动作自愈（F-9231
     * 同族；竞态半边由既有零动作自愈+行为重启承载，如实申报）。
     */
    @Nullable
    private BlockPos resolveTarget(ServerLevel level, EntityMaid maid) {
        if (WaiterRestockTask.countCleanPlate(maid) > 0) {
            BlockPos shelf = WaiterRestockTask.findDeficitPlateShelf(level, maid, UID);
            if (shelf != null) {
                return shelf;
            }
        }
        BlockPos washerReady = null;
        if (canReceiveCleanPlate(maid)) {
            washerReady = findWasher(level, maid, true);
        } else if (findWasher(level, maid, true) != null) {
            warnThrottled(level, maid, "washer-no-capacity", "洗碗机已备净盘但背包无余量（真堵/待腾包态——有脏盘则下探臂③投脏盘腾包，持净盘则臂①归架腾位后自愈；积压上限=背包容量有界）");
        }
        if (washerReady != null) {
            return washerReady;
        }
        if (countDirtyPlate(maid) >= WASH_MIN_PLATES) {
            return findWasher(level, maid, false);
        }
        return null;
    }

    /**
     * 背包能收 ≥1 净盘判据（T3/F-9244 臂②可执行判据——simulate 探针，镜像 Restock
     * canExtract 探针形态 R18 同判据家族：insertItemStacked simulate=true 余量空=可收下，
     * 探针非空/空=可执行；耗材引用=WaiterRestockTask.CLEAN_PLATE_ID 单源直引）。
     * F-9251 收口注：R1-fix 曾并「∨缺额架」析取支，其边际生效面只在包满且无净盘态且与
     * 臂②动作面（取净盘入包）无交集（判据失效残臂）——本批删除，堵态 WARN 恢复可达
     * （R1 判断书 T3-3a 响面设计原意恢复）。
     */
    private static boolean canReceiveCleanPlate(EntityMaid maid) {
        IItemHandler inv = maid.getAvailableInv(false);
        ItemStack probe = new ItemStack(
                BuiltInRegistries.ITEM.get(WaiterRestockTask.CLEAN_PLATE_ID), 1);
        return ItemHandlerHelper.insertItemStacked(inv, probe, true).isEmpty();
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
            if (target != null && isCloseEnough(maid, target)) {
                arrive(level, maid, target);
            }
        } catch (Throwable t) {
            logGuard(level, "stop", t);
        }
        maid.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
        maid.getBrain().eraseMemory(ModEntities.WALK_TARGET.get());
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

    /**
     * 到点动作分相（与 resolveTarget 臂谓词同源——按机状态分相防「取净目标走成投料臂」
     * 相位漂移：canTakeCleanPlates 优先=腾机自解镜像 0.3 case3 先取净腾位语义）；洗碗机
     * 面动作=mixin fork 口（MrbDishwasherExt 接口 cast）；餐盘架面=放净盘两遍法
     * （WaiterRestockTask.putCleanPlateToShelf 单源直引 T7/F-9248）。
     * fork 口 false/0=途中漂移零动作自愈（F-9231 同族——机被玩家先投/背包被截胡）。
     */
    private void arrive(ServerLevel level, EntityMaid maid, BlockPos target) {
        Object be = level.getBlockEntity(target);
        if (be instanceof MrbDishwasherExt ext) {
            IItemHandler inv = maid.getAvailableInv(false);
            if (ext.mrb$takeCleanPlatesTo(inv) > 0) {
                maid.swing(InteractionHand.OFF_HAND);
                LOGGER.info("[mrb] 洗碗取净盘：washer={} maid={}", target.toShortString(), maid.getUUID());
            } else if (countDirtyPlate(maid) > 0 && ext.mrb$insertDirtyPlatesFrom(inv)) {
                maid.swing(InteractionHand.OFF_HAND);
                LOGGER.info("[mrb] 洗碗投脏盘：washer={} maid={}", target.toShortString(), maid.getUUID());
            }
            return;
        }
        WaiterRestockTask.putCleanPlateToShelf(level, maid, target, UID, "洗碗放盘");
    }

    /**
     * 洗碗机发现：prepZone+storageZone 双区扫 DishwasherBlockEntity（ready=true 取
     * canTakeCleanPlates 机=腾机臂，false 取 canInsertDirtyPlates 机=投料臂）；两区均
     * null=no-chef-zone 节流 WARN（F-9221 同族——机制半边挂账 WP12/施工定⑪）。
     */
    @Nullable
    private BlockPos findWasher(ServerLevel level, EntityMaid maid, boolean ready) {
        AbstractZone prep = ChefScheduler.getPrepZone(maid);
        AbstractZone storage = ChefScheduler.getStorageZone(maid);
        if (prep == null && storage == null) {
            warnThrottled(level, maid, "no-chef-zone", "无厨师执照或工作区未设（prep/storage zone 均无），洗碗发现面为空（侍者惰性面已登记挂账——纯侍者需厨师执照提供工作区，同 WaiterRestockTask 口径）");
            return null;
        }
        BlockPos best = scanZoneWasher(level, maid, prep, ready, null);
        double bestDist = best == null ? Double.MAX_VALUE : maid.blockPosition().distSqr(best);
        if (storage != null) {
            for (BlockPos pos : storage) {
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
                double d = maid.blockPosition().distSqr(pos);
                if (d < bestDist) {
                    bestDist = d;
                    best = pos;
                }
            }
        }
        return best;
    }

    /** 单区洗碗机扫描（发现双区扫描的 prep 侧臂）。 */
    @Nullable
    private BlockPos scanZoneWasher(ServerLevel level, EntityMaid maid, @Nullable AbstractZone zone,
            boolean ready, @Nullable BlockPos best) {
        if (zone == null) {
            return best;
        }
        double d0 = best == null ? Double.MAX_VALUE : maid.blockPosition().distSqr(best);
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
            double d = maid.blockPosition().distSqr(pos);
            if (d < d0) {
                d0 = d;
                best = pos;
            }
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
