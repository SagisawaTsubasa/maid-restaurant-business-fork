package com.icewolf.maidrestaurant.business.adapter.behavior;

import cn.breezeth.ordertocook.api.MenuFoodCompatApi;
import cn.breezeth.ordertocook.api.OrderLifecycleApi;
import cn.breezeth.ordertocook.block.entity.OrderMachineBlockEntity;
import cn.breezeth.ordertocook.block.entity.TakeoutBoxBlockEntity;
import cn.breezeth.ordertocook.util.DataCompat;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.google.common.collect.ImmutableMap;
import com.icewolf.maidrestaurant.business.adapter.block.JiuhuStationBlockEntity;
import com.icewolf.maidrestaurant.business.adapter.block.OrderClipBlockEntity;
import com.icewolf.maidrestaurant.business.adapter.block.ScheduleBoardBlockEntity;
import com.icewolf.maidrestaurant.business.adapter.config.GlobalConfig;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.OtcFaces;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.OtcPairing;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.OrderSpawnBridge;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.OrderTranslator;
import com.icewolf.maidrestaurant.business.adapter.ledger.LedgerEventRouter;
import com.icewolf.maidrestaurant.business.domain.OrderScore;
import com.icewolf.maidrestaurant.business.domain.RuntimeState;
import com.mastermarisa.maid_restaurant.data.zone.AbstractZone;
import com.mastermarisa.maid_restaurant.init.ModEntities;
import com.mastermarisa.maid_restaurant.maid.behavior.base.MaidCheckRateTask;
import com.mastermarisa.maid_restaurant.utils.MemoryUtil;
import com.mastermarisa.maid_restaurant.utils.PosUtil;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.behavior.BlockPosTracker;
import net.minecraft.world.entity.ai.behavior.PositionTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 厨师·接单（fork 新增线，wiki 0.5.4 工作线总表「接单（fork 新增）」；WP11 主题①回植——
 * Neo WP6 静默缩水欠账补齐，设计源=Forge 线 v5.0-forge @5578369 同名类直迁，挑纸语义与
 * 行为逐字保形，用户玩法拍板「女仆接单」2026-12-02）。
 * 链=打单机待取纸 → OrderScore 挑纸+落纸双点复检（isExpired 单源——§1 勘误：OTC 过期=
 * 标记 EXPIRED 纸不消失，过期判据=纸面 {@code ExpiryTick <= gameTime}，与 OTC 自身到期臂
 * OrderItem.inventoryTick 同判；过期判据本体=OrderTranslator.isOtcPaperExpired 单源 R18）
 * → 取纸入女仆背包 → 走位操作台 → 落台序单源（R1-fix T1/F-9242：
 * {@link OrderTranslator#placePaperAtCounter}——迎宾腿第二段 WaiterGreetTask 臂②与接单
 * 落台同契约收口，本类消费=两调用点改调共享核心行为等价；captureAtCounter 在核心内直呼
 * =捕获路①声明形态保持，BellOrderReroute 同契约：直呼在先 setChanged 在后）。
 *
 * <p>形态=前置白拿基类 {@link MaidCheckRateTask} 子类（CheckRate 节流），挂载=TaskChef
 * {@code createBrainTasks} 注入（DS I-9）。挑纸公式=V4.1 OrderScore 直迁零发明（
 * {@link OrderScore} 直迁件）；饱和度分母=纸面 FoodList 全件营养和（OTC 产单侧
 * OrderGenerator 同式：MenuFoodCompatApi.resolve(...).nutrition() × 份数累和），未知
 * 食物键零贡献=营养缺失退化保序（分母可为 0 走 OrderScore 内以 1 代退化臂）。
 * MachineDiscovery={@link OtcFaces#nearestPairedMachine}（未配对店=纯前置店零动作，
 * 全桥总开关语义）；操作台发现=执照工作区（chefWorkZone=WORK）内扫 TakeoutBoxBlockEntity
 * 且纸专槽 0 空位（shortcut: 仅发现 zone 内操作台，zone 外台不发现——施工定⑪
 * counter→machine→core 定位链直迁未落，<何时升级>=施工定⑪ 落地批）。失败可见=节流
 * WARN（持纸无台/有单无台/槽 0 被占/背包放不下），禁静默回落；本批（厨师三段回归批
 * R1-fix）改单源单响：zone=null 死法归 OtcFaces.chefWorkZone 中央观测位（按成因二分句：
 * 执照在而未画=WARN／无执照=INFO，键级详见该单点 javadoc），本类局部执照区键退役，
 * counter-missing 只承担「有区无空位」。</p>
 *
 * <p>055批B B-1 夹→台搬运腿回植（蓝本=0.3.12.3 tag {@code v2/V2FetchOrderBehavior}
 * SRC_CLIP 直传语义+V4.1 冻结树 6b26e71 OrderFetchBridge javadoc 同语义互证）：pickTarget
 * 挑纸源扩挂单夹（域=执照工作区（chefWorkZone=WORK）与 findCounter 同域——蓝本
 * 「夹单只需覆盖操作台」；zone 外
 * 夹不发现=台发现同族 shortcut 施工定⑪），夹单同 OrderScore 打分（选纸序作用点语义=
 * wiki fork 页 0.5 章机制 2「挑纸=OrderScore 唯一使用点⑥」，翻译〔订单出生〕与搬运
 * 〔接单节奏〕解耦），胜出夹单=直传差事：夹纸不落背包、只走位操作台，到点臂 stop 面
 * {@link OrderTranslator#transferClipToCounter} 直传（夹→台不落背包+放台失败回滚原夹；
 * CLIP_EMPTY 竞态零动作自愈；无状态重挑语义=实例共享安全不持腿态——到点时 pickTarget
 * 现值重挑，挑中夹单且已到台=直传执行）；夹单不 emit ACCEPTED 不刷顾客（walk-in 客
 * 接待段已存在——蓝本 javadoc「挂单夹上的 walk-in 订单顾客在接待阶段已存在，不再生成」
 * +WaiterGreetTask 落台臂②同口径）。夹→台搬运幂等=captureAtCounter 差集判+复合卡
 * exec 刷新既有面承接（OrderTranslator :447-460 承接面——不刷新则心跳按 exec 位探纸
 * 两面皆无判 GONE 撤卡）。</p>
 *
 * <p>055批B B-2 站闸 A 方案（用户裁 2026-12-03「每次挑外卖单查速递站在场，没站不接
 * 不建卡；建站后自然恢复」）：pickTarget 两源挑纸中，外卖纸（Delivery=true）接单前查
 * 速递站在场——判据单源={@link JiuhuStationBlockEntity#findNearbyStation}（方界 24/±16
 * +空槽过滤），圆心=配对机位（塞站腿 F-9259 店界锚同族）；半径引用 zone 单源
 * {@link OtcFaces#WAITER_ZONE_RADIUS}（STATION_SCAN_RADIUS 家族 R18 禁字面量）。没站=
 * 节流 WARN（station-absent 观测面）不接；堂食纸恒放行。对账 F-9259 已修面
 * （WaiterPackTask 塞站腿=送时面）语义不打架：本闸=接时面（上游），站满=findNearbyStation
 * 空槽过滤同闸不接新外卖单（在途袋照走塞站腿 WARN 落 PACK 腿既有语义）。</p>
 *
 * <p>API 实证（0.5.3 Neo 反编译树 src-maid_restaurant-0.5.3
 * +OTC 1.3.6 反编译树 src-ordertocook-1.3.6）：MaidCheckRateTask(Map,int,int) 构造器+
 * abstract getUID（DisposeOrderTask 同款在役）；OtcFaces.chefWorkZone（R2-fix T-A
 * [1] 读侧单点——读源=ChefScheduler.getWorkZone〔厨师三段回归批 2026-12-06 换源〕，
 * 护栏/观测在单点内收口）；
 * MemoryUtil.setWalkAndLookTargetMemories/setIfAbsent；PosUtil.distSqrHorizontal；
 * ModEntities.TARGET_POS/WALK_TARGET；OrderMachineBlockEntity.getItems（DisposeOrderTask
 * :240 同款）；MenuFoodCompatApi.resolve(ItemStack,Purpose).nutrition()（1.3.6
 * MenuFoodCompatApi :28/:79-83 Purpose.REWARD 反编译实证；OTC 产单侧 OrderGenerator
 * :50/:268 同式）；OrderItem 纸面键 Prestige/Delivery/ExpiryTick（OrderGenerator :58/:64
 * 写侧实证）；InvUtil 无涉。实例态＝check→start 同拍传递（probePick/probeTarget
 * 瞬态——T5/F-9342，行为实例每女仆一份〔TaskChefMixin createBrainTasks 每次新建〕，
 * stop 尾与五覆写 catch 成对复位），在制态=背包持纸自观察
 * （禁前置 TARGET_TYPE 记忆键——防 StoreDish 系 isTarget 撞面）。</p>
 *
 * <p>Neo 形态适配（forge 实形态差三笔，逐笔申报在 plan.reason）：①锁键=TARGET_POS
 * VALUE_ABSENT（forge 锁 WALK_TARGET 系其线口径；Neo 1.21.1 上游 chef/waiter 全家同键
 * TARGET_POS=同优先级互斥显式第二道闸，DisposeOrderTask 家规先例——T3/F-9340 start 持、
 * stop 释）；②五覆写
 * catch(Throwable)+logGuard 护栏（Neo 行为类 T1/R3fix 纪律——forge 无护栏）；③warnThrottled
 * F-8302 键文分离（causeKey 稳定字面+detail 动点文案）。其余逻辑与 forge 逐字同形。</p>
 */
public class ChefTakeOrderTask extends MaidCheckRateTask {

    public static final String UID = "MrbTakeOrder";
    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/ChefTakeOrder");
    private static final long WARN_INTERVAL_TICKS = 200L;
    /** station-absent 键专用重提醒间隔（0.5.5-W3 噪音治理：行为不变=无站不接，纯日志面——
     * 首次即响+300s 重提醒；alpha 真机 10s 档 229 条→300s 档预估 ~8 条=降 ≥95% 验收锚）。 */
    private static final long STATION_ABSENT_REMIND_INTERVAL_TICKS = 6000L;

    private final float movementSpeed;
    private final double closeEnoughDistSqr;

    /** check→start 同拍瞬态（T5/F-9342——照 WaiterPackTask probe 模板：check 解析成功时写挑纸四联与目标位，start 只消费；stop 尾与五覆写 catch 成对复位）。 */
    @Nullable
    private Pick probePick;
    @Nullable
    private BlockPos probeTarget;

    public ChefTakeOrderTask(int maxInterval, float movementSpeed, double closeEnoughDist) {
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
            if (OrderTranslator.carryingExpiredOrderPaper(maid, level.getGameTime())) {
                // 持过期纸让路 DisposeOrder 处置任务（自包腿——女仆自己管自己的包，WP4'）：
                // 接单不再复检循环（pickTarget 挑纸本就跳过期纸，此处只断持纸停摆回路；
                // DisposeOrder 无桶 DROP 腿保证过期纸不驻留——R2-fix T-B/F-9229，让路≤一处置周期）
                // 判据单源=OrderTranslator.carryingExpiredOrderPaper（R1-fix T4——R18 与
                // WaiterGreetTask check 顶层镜像同源防复制）
                return false;
            }
            if (OrderTranslator.carryingOrderPaper(maid)) {
                AbstractZone zone = OtcFaces.chefWorkZone(maid);
                BlockPos counter = zone == null ? null : findCounter(level, zone);
                if (counter == null) {
                    if (zone != null) {
                        warnThrottled(level, maid, "counter-missing", "持纸但 zone 内无空位操作台（停摆可见）");
                    }
                    // zone==null 死法本层不响——中央 chefWorkZone 观测位已响（单源单响分工，
                    // 厨师三段回归批 R1-fix T2；形态=WaiterGreetTask 落台闸同款）
                    return false;
                }
                // T5/F-9342 瞬态目标记录（持纸落台臂 pick=null——start 只消费）
                this.probeTarget = counter;
                this.probePick = null;
                return true;
            }
            Pick pick = pickTarget(level, maid);
            if (pick == null) {
                return false;
            }
            this.probePick = pick; // T5/F-9342 瞬态记录（start 只消费——夹直传/机取纸/落台全由 pick 承载）
            this.probeTarget = pick.counterPos();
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
            BlockPos counterPos = this.probeTarget;
            if (counterPos == null) {
                return; // T5/F-9342 check 同拍已核（原 shortcut 不可达臂同语义——漂移瞬态臂零动作自愈）
            }
            // T3/F-9340 持锁：fork 行为入口写 TARGET_POS（查锁不持锁修法——先持锁再走
            // 取纸盖章/落台动作，同拍互斥完整；stop 尾与 WALK_TARGET 双清并列释放）
            maid.getBrain().setMemory(ModEntities.TARGET_POS.get(), new BlockPosTracker(counterPos));
            Pick pick = this.probePick;
            if (pick == null) {
                // 持纸落台臂（check 记录时已核持纸与台位——start 只消费）
                if (isCloseEnough(maid, counterPos)) {
                    placePaper(level, maid, counterPos);
                } else {
                    MemoryUtil.setWalkAndLookTargetMemories(maid, counterPos, counterPos,
                            this.movementSpeed, 0);
                }
                return;
            }
            if (pick.clipPos() != null) {
                // 055批B B-1 夹→台直传差事（SRC_CLIP 蓝本——夹纸不落背包：只走位操作台，
                // 到点臂 stop 面 transferClipIfPicked 执行直传）
                MemoryUtil.setWalkAndLookTargetMemories(maid, counterPos, counterPos,
                        this.movementSpeed, 0);
                return;
            }
            ItemStack paper = pick.machine().getItems().get(pick.slot());
            if (!OrderTranslator.isOtcOrderPaper(paper)) {
                return;
            }
            // 盖章（下称盖章=把打单机编号/坐标/维度写进订单纸）：取纸时先写三键再入背包——
            // fork 直接改机槽不经原版 onTake（OrderMachineScreenHandler:162-192），纸面缺这三
            // 个字段时完单记账找不到店、钱会退给临时假人而丢失；先盖章后插包=入包纸带章，
            // 下游捕获/完单/顾客生成自动继承。三键构造走 stampOtcMachineFields 单源（R18，T-D2）
            ItemStack stampedPaper = paper.copy();
            CompoundTag stampedNbt = DataCompat.copy(stampedPaper);
            if (stampedNbt == null) {
                stampedNbt = new CompoundTag(); // OTC 纸恒带 NBT（产单写 OrderId）——null=防御臂，空 tag 承接盖章
            }
            OrderTranslator.stampOtcMachineFields(level, pick.machine(),
                    pick.machine().getBlockPos(), stampedNbt);
            DataCompat.set(stampedPaper, stampedNbt);
            IItemHandler inv = maid.getAvailableInv(false);
            ItemStack carried = ItemHandlerHelper.insertItemStacked(inv, stampedPaper, false);
            if (!carried.isEmpty()) {
                warnThrottled(level, maid, "inv-full", "女仆背包放不下订单纸，纸留打单机");
                return;
            }
            pick.machine().getItems().set(pick.slot(), ItemStack.EMPTY);
            pick.machine().setChanged();
            LOGGER.info("[mrb] 接单挑纸入背包：orderId={} counter={}",
                    orderIdOf(paper), counterPos.toShortString());
            if (isCloseEnough(maid, counterPos)) {
                placePaper(level, maid, counterPos);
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
     * 记忆键配对面（三点=F-9137 锁锚分离纪律，DisposeOrderTask 同构）：写=start 走位三写
     * （vanilla WALK_TARGET+自定义锚键——MemoryUtil.setWalkAndLookTargetMemories 双写）+
     * tick setIfAbsent vanilla 键；读=canStillUse/walkTargetOf/stop 到点臂（自定义锚键）；
     * 清=stop 双清（vanilla 键+自定义锚键——锚键宿主无任何清理方且 ExpirableValue 永不过期，
     * 不双清=同一 Brain 生命周期内锁恒闭三行为只跑一次）；锁=入口 VALUE_ABSENT（TARGET_POS——
     * 上游行为全家同键=同优先级互斥的显式第二道闸，Neo 1.21.1 口径；T3/F-9340 start 持、stop 释）。
     */
    @Override
    protected void stop(ServerLevel level, EntityMaid maid, long gameTime) {
        try {
            BlockPos target = walkTargetOf(maid);
            if (target != null && isCloseEnough(maid, target)
                    && level.getBlockEntity(target) instanceof TakeoutBoxBlockEntity) {
                if (OrderTranslator.carryingOrderPaper(maid)) {
                    placePaper(level, maid, target);
                } else {
                    // 055批B B-1 夹→台直传差事到点臂（不落背包——无持纸态=夹源重挑面）
                    transferClipIfPicked(level, maid);
                }
            }
        } catch (Throwable t) {
            resetProbeState();
            logGuard(level, "stop", t);
        }
        this.probePick = null;
        this.probeTarget = null; // T5/F-9342 瞬态复位（stop 尾，照 Pack:235-252）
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
            LOGGER.error("[mrb] ChefTakeOrderTask {} 面异常拦截（行为终止）", face, t);
        }
    }

    /** 瞬态复位（状态配对：写=check 解析成功臂，复位=stop 尾+五覆写 guard catch 成对——T5/F-9342 照 WaiterPackTask.resetLegState 模板）。 */
    private void resetProbeState() {
        this.probePick = null;
        this.probeTarget = null;
    }

    /**
     * 挑纸单源：配对机待取纸+执照工作区（chefWorkZone=WORK）挂单夹（055批B B-1 双源）
     * 中按 OrderScore 择优（跳过到时纸；外卖纸先过 B-2 站闸），返回机+槽+台+夹源四联
     * （clipPos 非空=夹→台直传差事，machine/slot 退役 null/-1；null=打单机源）。
     */
    @Nullable
    private Pick pickTarget(ServerLevel level, EntityMaid maid) {
        OrderMachineBlockEntity machine = OtcFaces.nearestPairedMachine(level, maid.blockPosition());
        if (machine == null) {
            diagnosePairedMachineFar(level, maid);
            return null;
        }
        // 排班分线闸（0.3.x CookingBridge.tickCooking 语义——自动烹饪关=跳过接单挑纸；
        // R18 闸判据单源=ScheduleBoardBlockEntity.isScheduleBoardEnabled（WP11 随迁家族），
        // 锚=配对机位）
        if (!ScheduleBoardBlockEntity.isScheduleBoardEnabled(level, machine.getBlockPos(),
                ScheduleBoardBlockEntity.SCHED_AUTO_COOKING)) {
            return null;
        }
        long now = level.getGameTime();
        double bestScore = Double.NEGATIVE_INFINITY;
        int bestSlot = -1;
        BlockPos bestClip = null;
        var items = machine.getItems();
        for (int i = 0; i < items.size(); i++) {
            ItemStack paper = items.get(i);
            if (!OrderTranslator.isOtcOrderPaper(paper)) {
                continue;
            }
            CompoundTag nbt = DataCompat.copy(paper);
            if (isExpired(nbt, now)) {
                continue;
            }
            if (!deliveryStationGate(level, maid, machine, nbt)) {
                continue;
            }
            double score = scorePaper(nbt);
            if (score > bestScore) {
                bestScore = score;
                bestSlot = i;
                bestClip = null;
            }
        }
        // 055批B B-1 夹→台搬运腿：挂单夹源扫描（域=执照工作区经 chefWorkZone 单源
        // （中央观测+尺寸护栏——R2-fix T-A/[1]）与 findCounter 同域——蓝本
        // 「夹单只需覆盖操作台」；zone 外夹不发现=台发现同族 shortcut 施工定⑪；
        // immutable()=zone 迭代位保形取幂等）
        AbstractZone zone = OtcFaces.chefWorkZone(maid);
        if (zone != null) {
            for (BlockPos pos : zone) {
                if (!level.isLoaded(pos)) {
                    continue;
                }
                if (!(level.getBlockEntity(pos) instanceof OrderClipBlockEntity clip) || clip.isEmpty()) {
                    continue;
                }
                ItemStack clipPaper = clip.content();
                if (!OrderTranslator.isOtcOrderPaper(clipPaper)) {
                    continue;
                }
                CompoundTag nbt = DataCompat.copy(clipPaper);
                if (isExpired(nbt, now)) {
                    continue;
                }
                if (!deliveryStationGate(level, maid, machine, nbt)) {
                    continue;
                }
                double score = scorePaper(nbt);
                if (score > bestScore) {
                    bestScore = score;
                    bestSlot = -1;
                    bestClip = pos.immutable();
                }
            }
        }
        if (bestSlot < 0 && bestClip == null) {
            return null;
        }
        BlockPos counterPos = findCounter(level, zone);
        if (counterPos == null) {
            // 单源单响分工（厨师三段回归批 R1-fix T2——原局部执照区死法臂退役）：
            // zone==null 死法由 chefWorkZone 中央观测位承担（waiter-work-zone 键族，按成因
            // 二分句：执照在而未画=WARN／无执照=INFO），本类局部键只响
            // 「有区无空位」——形态=WaiterGreetTask 落台闸同款（区未画时中央已响，本层不
            // 重复不误导）。节流键族形态不变（F-8302 causeKey 稳定字面+detail 动点）。
            if (zone != null) {
                warnThrottled(level, maid, "counter-missing", "有单可接但 zone 内无空位操作台");
            }
            return null;
        }
        return bestClip != null ? new Pick(null, -1, counterPos, bestClip)
                : new Pick(machine, bestSlot, counterPos, null);
    }

    /**
     * 超距配对机诊断（R1-fix T1/F-9225——发现面 miss 分支信号半边）：nearestPairedMachine
     * null 时区分「未配对店」（正常零动作=全桥总开关语义，禁误报）与「店已配对但最近机超
     * 归属界」——在册机只读扫描（RuntimeState#machinePositionsIn 拷贝快照，禁
     * removeMachine 写面）逐台 wingCoreOf+isLockedPairing 谓词单源判型取最小距离平方，
     * 存在锁定配对机且全机均超 zone 圆柱域=节流 WARN（zone 内有锁定机=归属可达——
     * 20t 配对翻新窗内 nearest 瞬态 null 不误报，R1-fix T3 同源化）。归属域源=D-13
     * 2026-12-03 拍板 zone 圆柱（水平 24 圈+垂直 ±8——OtcFaces.inWaiterZone 谓词单源
     * 同构；原 16 格卫生界退役=施工定⑪「zone 归属取代卫生界」挂账于此批兑现）。
     */
    private void diagnosePairedMachineFar(ServerLevel level, EntityMaid maid) {
        String dimension = level.dimension().location().toString();
        BlockPos maidPos = maid.blockPosition();
        double nearestDistSqr = Double.MAX_VALUE;
        for (Long machinePosLong : RuntimeState.get().machinePositionsIn(dimension)) {
            BlockPos machinePos = BlockPos.of(machinePosLong);
            if (!level.isLoaded(machinePos)) {
                continue;
            }
            if (!(level.getBlockEntity(machinePos) instanceof OrderMachineBlockEntity)) {
                continue; // 只读诊断：陈旧在册项不删（清理面=nearestPairedMachine 自身心跳）
            }
            if (!OtcPairing.isLockedPairing(OtcPairing.wingCoreOf(level, machinePos), machinePos)) {
                continue;
            }
            if (OtcFaces.inWaiterZone(machinePos, maidPos)) {
                return; // zone 内有锁定机=归属可达（配对翻新窗内 nearest 瞬态 null 不误报）
            }
            int dx = machinePos.getX() - maidPos.getX();
            int dz = machinePos.getZ() - maidPos.getZ();
            nearestDistSqr = Math.min(nearestDistSqr, dx * dx + dz * dz); // 水平项（zone 圆柱量纲——文案距离参考）
        }
        if (nearestDistSqr != Double.MAX_VALUE) {
            warnThrottled(level, maid, "paired-machine-far",
                    "店已配对但最近打单机超 zone 归属界（水平 24 圈/垂直 ±8=OTC CHAIR_SCAN_RADIUS/SCAN_VERTICAL——D-13 拍板），接单不触发：nearest="
                            + String.format("%.1f", Math.sqrt(nearestDistSqr)) + " 格");
        }
    }

    /**
     * 打分单源：币值×配送因子÷饱和度（营养和）；判据单点=OrderScore 直迁件。
     * FoodList 解析=OrderTranslator.readFoodList 单源复用（R18：TAG_INT 精确判型+count&gt;0
     * 面——错型 DEBUG 跳过=热路径静默形态，响面归 capture 源头一次 R17 源收口）；
     * Prestige/Delivery=TAG_INT/TAG_BYTE 精确判型（R1-fix T8/F-9226——与 readFoodList 同
     * 语义禁截断装正常：vanilla Long&gt;2^31 位回绕变负→按 0 计、Double 0.5→getBoolean=false
     * 已实证；OTC 1.3.6 产单侧写 Int/Boolean〔OrderGenerator :58/:64〕当前无碍=换版风险面，
     * 错型 DEBUG 跳过与 readFoodList 同款热路径形态）。
     */
    private static double scorePaper(@Nullable CompoundTag nbt) {
        int prestige = 0;
        boolean delivery = false;
        int saturation = 0;
        if (nbt != null) {
            if (nbt.contains("Prestige", Tag.TAG_INT)) {
                prestige = nbt.getInt("Prestige");
            } else {
                LOGGER.debug("[mrb] 纸面 Prestige 字段类型不对（需 TAG_INT），按缺失跳过、不做静默截断");
            }
            if (nbt.contains("Delivery", Tag.TAG_BYTE)) {
                delivery = nbt.getBoolean("Delivery");
            } else {
                LOGGER.debug("[mrb] 纸面 Delivery 字段类型不对（需 TAG_BYTE），按缺失跳过、不做静默截断");
            }
            for (Map.Entry<String, Integer> e : OrderTranslator.readFoodList(nbt).entrySet()) {
                ResourceLocation foodId = ResourceLocation.tryParse(e.getKey());
                Item food = foodId == null ? null : BuiltInRegistries.ITEM.get(foodId);
                if (food == null || food == Items.AIR) {
                    continue;
                }
                saturation += MenuFoodCompatApi.resolve(new ItemStack(food),
                        MenuFoodCompatApi.Purpose.REWARD).nutrition() * e.getValue();
            }
        }
        return OrderScore.score(prestige, saturation, delivery,
                GlobalConfig.DELIVERY_FEE_FACTOR.get());
    }

    /**
     * 落纸动作点（R1-fix T1/F-9242 改薄调用：落台序整段迁 {@link OrderTranslator#placePaperAtCounter}
     * 单源——迎宾腿第二段同契约消费；本侧只承载 WARN/INFO 分句 R26 与观测面）。护栏=entryGuard
     * 共享面 F-9200（键面单源在核心内），捕获失败本拍跳过 setChanged 钩自愈重试
     * （BellOrderReroute 契约序保持）；orderId 日志=核心调用前 peek 读。
     */
    private void placePaper(ServerLevel level, EntityMaid maid, BlockPos counterPos) {
        CompoundTag paperNbt = DataCompat.copy(OrderTranslator.peekCarriedPaper(maid));
        String orderId = paperNbt != null ? paperNbt.getString("OrderId") : "?";
        switch (OrderTranslator.placePaperAtCounter(level, maid, counterPos)) {
            case COUNTER_MISSING -> warnThrottled(level, maid, "counter-gone", "落纸时操作台缺位");
            case SLOT_OCCUPIED -> warnThrottled(level, maid, "slot0-occupied", "纸专槽 0 被占，不覆盖塞纸");
            case EXPIRED_HELD -> warnThrottled(level, maid, "expired-held", "过期纸留包待处置任务回收");
            case NOT_CARRYING -> {
                // 竞态：持纸判定后被截胡——零动作自愈（原 extract 空静默语义保形）
            }
            case SUCCESS -> {
                LOGGER.info("[mrb] 接单落纸入台：orderId={} counter={}",
                        orderId, counterPos.toShortString());
                // T-F9264 接单三件套补腿（fact-check FC-3；FC-3 勘误落地=收益结论经 T-D2 重新
                // 成立——纸面三键已于取纸时补盖（T-D2），ACCEPTED/COMPLETED machineId 链自此有效）：
                // ①ACCEPTED emit——原生 GUI 手接同构
                // 事件（监听面=LedgerEventRouter GUEST_ARRIVE 客位入账，幂等 put；女仆接单链
                // 当前零触发=入账缺失面，emit player=null 同 OTC GENERATED 原生先例）；
                // ②顾客 NPC 生成（0.3.12 spawnCustomerForOrder 直迁改形——桥内 delivery 跳过/
                // orderId WARN/锚解析；第三件 recordAcceptedOrder=OTC 仅 setChanged 不补无损）。
                if (level.getBlockEntity(counterPos) instanceof TakeoutBoxBlockEntity counter) {
                    ItemStack placedPaper = counter.getItems().get(0);
                    LedgerEventRouter.entryGuard("maid-order-accepted", level, counterPos.asLong(),
                            () -> OrderLifecycleApi.emit(OrderLifecycleApi.Type.ACCEPTED, level, null,
                                    placedPaper));
                } else {
                    warnThrottled(level, maid, "accepted-emit-skip", "落台成功但台缺位，ACCEPTED emit 跳过");
                }
                OrderSpawnBridge.spawnCustomerForOrder(level, counterPos, paperNbt);
            }
        }
    }

    /**
     * 夹→台直传差事到点臂（055批B B-1——蓝本「到达交互时直接传送」）：无状态重挑语义
     * （实例共享安全不持腿态）=到点时 pickTarget 现值重挑，挑中夹单=直传执行；挑中机单=
     * 非本臂零动作（背包腿 stop 面自有承接）。orderId 日志=核心调用前 peek 读
     * （placePaper 同形）。落台中纸被玩家取走=CLIP_EMPTY 竞态零动作自愈。
     */
    private void transferClipIfPicked(ServerLevel level, EntityMaid maid) {
        Pick pick = pickTarget(level, maid);
        if (pick == null || pick.clipPos() == null) {
            return;
        }
        String orderId = orderIdOf(level.getBlockEntity(pick.clipPos()) instanceof OrderClipBlockEntity clip
                ? clip.content() : ItemStack.EMPTY);
        switch (OrderTranslator.transferClipToCounter(level, pick.clipPos(), pick.counterPos())) {
            case CLIP_MISSING -> warnThrottled(level, maid, "clip-gone",
                    "落台时挂单夹缺位或夹面非订单纸（竞态漂移，下拍重探）");
            case CLIP_EMPTY -> {
                // 竞态截胡——零动作自愈（placePaper NOT_CARRYING 同口径）
            }
            case COUNTER_MISSING -> warnThrottled(level, maid, "counter-gone", "落台时操作台缺位");
            case SLOT_OCCUPIED -> warnThrottled(level, maid, "slot0-occupied",
                    "纸专槽 0 被占，不覆盖塞纸（夹纸回滚原夹）");
            case EXPIRED_HELD -> warnThrottled(level, maid, "expired-held", "过期纸留夹待处置任务回收");
            case SUCCESS -> LOGGER.info("[mrb] 接单夹→台直传：orderId={} counter={}",
                    orderId, pick.counterPos().toShortString());
        }
    }

    /**
     * 055批B B-2 站闸（A 方案挑纸级——用户裁「每次挑外卖单查速递站在场，没站不接不建卡；
     * 建站后自然恢复」）：外卖纸（Delivery=true）接单前查速递站在场——判据单源=
     * JiuhuStationBlockEntity.findNearbyStation（方界 24/±16+空槽过滤），圆心=配对机位
     * （塞站腿 F-9259 店界锚同族）；半径引用 zone 单源 OtcFaces.WAITER_ZONE_RADIUS
     * （STATION_SCAN_RADIUS 家族 R18 禁字面量）。没站=节流 WARN（station-absent 观测面）
     * 不接；Delivery 错型按非外卖放行（scorePaper 同判型 TAG_BYTE 精确闸，语义一致=
     * 错型纸无配送因子同面）；非外卖纸恒放行（true）。
     */
    private boolean deliveryStationGate(ServerLevel level, EntityMaid maid,
            OrderMachineBlockEntity machine, CompoundTag nbt) {
        boolean delivery = nbt.contains("Delivery", Tag.TAG_BYTE) && nbt.getBoolean("Delivery");
        if (!delivery) {
            return true;
        }
        if (JiuhuStationBlockEntity.findNearbyStation(level, machine.getBlockPos(),
                OtcFaces.WAITER_ZONE_RADIUS) != null) {
            return true;
        }
        warnThrottled(level, maid, "station-absent",
                "外卖单暂缓接单：店界内无空位速递站（没站不接不建卡——建站后自然恢复；塞站腿 F-9259 同族锚=配对机位）");
        return false;
    }

    /** 操作台发现：给定执照工作区（chefWorkZone=WORK）内扫 TakeoutBox 且纸专槽 0 空位
     * （zone 外台不发现=施工定⑪ 未落；区由调用方持有传入——chefWorkZone 单源调用收在
     * 臂级显式一处〔R18 判据零复制〕，中央观测+尺寸护栏在单点内收口 R2-fix T-A/[1]；
     * zone==null 死法观测归中央观测位，本方法 null 守卫只 gate 不响=单源单响）。 */
    @Nullable
    private BlockPos findCounter(ServerLevel level, AbstractZone zone) {
        if (zone == null) {
            return null;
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
     * causeKey 节流，键族=「维度|behavior|行为 UID|女仆 UUID|causeKey」稳定字面量，动点
     * 只进 detail；禁自造静态时间戳——Long.MIN_VALUE 溢出永哑+跨女仆互吞已修先例）。
     */
    private static void warnThrottled(ServerLevel level, EntityMaid maid, String causeKey, String detail) {
        String key = level.dimension().location() + "|behavior|" + UID
                + "|" + maid.getUUID() + "|" + causeKey;
        // station-absent 单键拉长（0.5.5-W3——其余自愈可见面键保持 200L 短档，键判据字面量
        // 与 deliveryStationGate 调用点同文件 R18 邻接）
        long interval = "station-absent".equals(causeKey)
                ? STATION_ABSENT_REMIND_INTERVAL_TICKS : WARN_INTERVAL_TICKS;
        if (RuntimeState.get().shouldLog(key, level.getGameTime(), interval)) {
            LOGGER.warn("[mrb] 接单暂缓：{}", detail);
        }
    }

    /**
     * 过期判据委托（F-9136 单源迁移 WP4'：本体=OrderTranslator.isOtcPaperExpired——
     * DisposeOrderTask 处置任务/HeartbeatAuditor 心跳对账跨包消费方共用，判据禁复制）；
     * 本类消费点=pickTarget 挑纸+placePaper 落纸双点复检不变。
     */
    private static boolean isExpired(@Nullable CompoundTag nbt, long now) {
        return OrderTranslator.isOtcPaperExpired(nbt, now);
    }

    /** 纸面幂等键读取（日志自证面——DisposeOrderTask.orderIdOf :485-488 同款；NeoForge 1.21.1 无 ItemStack.getTag=数据组件化，OTC 兼容读走 DataCompat.copy 本类 pickTarget 既有用法）。 */
    private static String orderIdOf(ItemStack stack) {
        CompoundTag tag = DataCompat.copy(stack);
        return tag != null ? tag.getString("OrderId") : "?";
    }

    /** 挑纸结果四联（机引用+纸槽位+落位台坐标+挂单夹源坐标——clipPos 非空=夹→台直传差事〔055批B B-1，machine/slot 退役 null/-1〕；null=打单机源）。 */
    private record Pick(OrderMachineBlockEntity machine, int slot, BlockPos counterPos,
            @Nullable BlockPos clipPos) {
    }
}
