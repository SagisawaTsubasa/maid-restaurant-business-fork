package com.icewolf.maidrestaurant.business.adapter.behavior;

import cn.breezeth.ordertocook.api.MenuFoodCompatApi;
import cn.breezeth.ordertocook.api.OrderLifecycleApi;
import cn.breezeth.ordertocook.block.entity.OrderMachineBlockEntity;
import cn.breezeth.ordertocook.block.entity.TakeoutBoxBlockEntity;
import cn.breezeth.ordertocook.item.OrderItem;
import cn.breezeth.ordertocook.util.DataCompat;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.google.common.collect.ImmutableMap;
import com.icewolf.maidrestaurant.business.adapter.block.JiuhuStationBlockEntity;
import com.icewolf.maidrestaurant.business.adapter.block.OrderClipBlockEntity;
import com.icewolf.maidrestaurant.business.adapter.block.ScheduleBoardBlockEntity;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.OtcFaces;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.OrderSpawnBridge;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.OrderTranslator;
import com.icewolf.maidrestaurant.business.adapter.ledger.LedgerEventRouter;
import com.icewolf.maidrestaurant.business.domain.OrderScore;
import com.icewolf.maidrestaurant.business.domain.RuntimeState;
import com.mastermarisa.maid_restaurant.data.zone.AbstractZone;
import com.mastermarisa.maid_restaurant.init.ModEntities;
import com.mastermarisa.maid_restaurant.maid.behavior.base.MaidCheckRateTask;
import com.mastermarisa.maid_restaurant.maid.ChefScheduler;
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
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.ai.behavior.BlockPosTracker;
import net.minecraft.world.entity.ai.behavior.PositionTracker;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 厨师·接单（fork 新增线，wiki 0.5.4 工作线总表「接单（fork 新增）」；WP6 主题 2）。
 * 链=打单机待取纸 → OrderScore 挑纸+落纸双点复检（isExpired 单源——§1 勘误：OTC 过期=
 * 标记 EXPIRED 纸不消失，过期判据=纸面 {@code ExpiryTick <= gameTime}，与 OTC 自身到期臂
 * OrderItem.inventoryTick 同判；过期纸处置腿=DisposeOrder 直迁已落（WP4' 2026-12-01，
 * F-9147 stop-gap 兑现：持过期纸让路 {@link DisposeOrderTask} 自包腿回收，判据本体
 * 迁 OrderTranslator.isOtcPaperExpired 单源=R18））→ 取纸入女仆背包
 * → 走位操作台 → 插纸专槽 0 → {@link OrderTranslator#captureAtCounter} 自家动作点直呼
 * （捕获路①声明形态，BellOrderReroute 同契约：直呼在先 setChanged 在后）。
 *
 * <p>形态=前置白拿基类 {@link MaidCheckRateTask} 子类（0.5.6 采纳账 CheckRate 节流），
 * 挂载=TaskChef {@code createBrainTasks} 注入（DS I-9）。挑纸公式=V4.1 OrderScore
 * 直迁零发明（0.5.8 定稿批裁决）；饱和度分母=纸面 FoodList 全件营养和（OTC 产单侧
 * OrderGenerator 同式：MenuFoodCompatApi.resolve(...).nutrition() × 份数累和），未知
 * 食物键零贡献=营养缺失退化保序（V4.1 OrderScore javadoc 契约，非吞错：分母可为 0 走
 * OrderScore 内以 1 代退化臂）。MachineDiscovery={@link OtcFaces#nearestPairedMachine}
 * （未配对店=纯前置店零动作，全桥总开关语义）；操作台发现=执照工作区内扫（T6 读源换接）
 * TakeoutBoxBlockEntity 且纸专槽 0 空位（shortcut: 仅发现 zone 内操作台，zone 外台
 * 不发现——施工定⑪ counter→machine→core 定位链直迁未落，<何时升级>=施工定⑪ 落地批）。
 * 失败可见=节流 WARN（持纸无台/有单无台/
 * 槽 0 被占/背包放不下），禁静默回落。</p>
 *
 * <p>055批B B-1 夹→台搬运腿回植（蓝本=0.3.12.3 tag {@code v2/V2FetchOrderBehavior}
 * SRC_CLIP 直传语义+V4.1 冻结树 6b26e71 OrderFetchBridge javadoc 同语义互证）：pickTarget
 * 挑纸源扩挂单夹（域=prepZone 与 findCounter 同域——蓝本「夹单只需覆盖操作台」；zone 外
 * 夹不发现=台发现同族 shortcut 施工定⑪），夹单同 OrderScore 打分（选纸序作用点语义=
 * wiki fork 页 0.5 章机制 2「挑纸=OrderScore 唯一使用点⑥」，翻译〔订单出生〕与搬运
 * 〔接单节奏〕解耦），胜出夹单=直传差事：夹纸不落背包、只走位操作台，到点臂 stop 面
 * {@link OrderTranslator#transferClipToCounter} 直传（夹→台不落背包+放台失败回滚原夹；
 * CLIP_EMPTY 竞态零动作自愈；无状态重挑语义=实例共享安全不持腿态——到点时 pickTarget
 * 现值重挑（仅重挑夹源），挑中夹单且已到台=直传执行：落位=到达台（stop walk target
 * 实参直传——守卫已验 isCloseEnough+TakeoutBox 在位，与持纸臂 placePaper(target) 同
 * 落位=R26 对称收口；占位/缺位走 SLOT_OCCUPIED/COUNTER_MISSING WARN+纸回滚原夹，
 * 禁异地落纸，R1-fix [2] 宣称面改真）；夹单不 emit ACCEPTED 不刷顾客（walk-in 客
 * 接待段已存在——蓝本 javadoc「挂单夹上的 walk-in 订单顾客在接待阶段已存在，不再生成」
 * +WaiterGreetTask 落台臂②同口径）。夹→台搬运幂等=captureAtCounter 差集判+D-11 面变
 * 保卡 exec 刷新既有面承接（captureExec 刷新臂——不刷新则心跳按 exec 位探纸两面皆无
 * 判 GONE 撤卡）。</p>
 *
 * <p>055批B B-2 站闸 A 方案（用户裁 2026-12-03「每次挑外卖单查速递站在场，没站不接
 * 不建卡；建站后自然恢复」）：pickTarget 两源挑纸中，外卖纸（Delivery=true）接单前查
 * 速递站在场——判据单源={@link JiuhuStationBlockEntity#findNearbyStation}（方界
 * 24/±16+空槽过滤），圆心=配对机位（塞站腿 F-9259 店界锚同族）；半径引用站闸+店界圆
 * 同源载体 {@link OtcFaces#WAITER_ZONE_RADIUS}（STATION_SCAN_RADIUS 家族 R18 禁字面量）。没站=
 * 节流 WARN（「外卖单暂缓接单」文案观测面——本线 warnThrottled 键文合一三参形态）
 * 不接；堂食纸恒放行。对账 F-9259 已修面（WaiterPackTask 塞站腿=送时面）语义不打架：
 * 本闸=接时面（上游），站满=findNearbyStation 空槽过滤同闸不接新外卖单（在途袋照走
 * 塞站腿 WARN 落 PACK 腿既有语义）。</p>
 *
 * <p>API 实证（Forge jar javap，0.5.2-1.20.1 / 1.3.6-forge1.20.1）：MaidCheckRateTask
 * 两构造器+abstract getUID+checkExtraStartConditions(ServerLevel,EntityMaid)、
 * ChefScheduler.getWorkZone（经 OtcFaces.chefWorkZone 单源=T6 读源换接）、MemoryUtil.setWalkAndLookTargetMemories/setIfAbsent、
 * PosUtil.distSqrHorizontal（MaidStoreDishTask 同式平方距对照）、
 * ModEntities.WALK_TARGET（Supplier&lt;MemoryModuleType&lt;PositionTracker&gt;&gt;）、
 * OrderMachineBlockEntity.getItems（ImplementedInventory 面）、
 * MenuFoodCompatApi.resolve(ItemStack,Purpose).nutrition()（Forge jar javap+Neo 反编译
 * OrderItem 纸面键 Prestige/Delivery/ExpiryTick（Neo 反编译
 * OrderItem:109/OrderGenerator:58 实证）。机器纸槽=遍历 getItems() 找 OrderItem 槽位
 * （无专槽 API——拿取按槽位落位）。实例态＝check→start 同拍传递（probePick/probeTarget
 * 瞬态——T2 批B-2/T5/F-9342 同面直迁，行为实例每女仆一份〔TaskChefMixin createBrainTasks
 * 每次新建〕；本类无五覆写 catch 家族=复位面仅 stop 尾，forge 形态如实申报），在制态=
 * 背包持纸自观察（禁前置 TARGET_TYPE 记忆键——防 StoreDish 系 isTarget 撞面）。</p>
 */
public class ChefTakeOrderTask extends MaidCheckRateTask {

    public static final String UID = "MrbTakeOrder";
    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/ChefTakeOrder");
    /** shortcut: 配送加权因子暂无配置键（D 档 config 面未落批），恒 1.0 无加权, <何时升级>=D 档 toml/店级阈值批并入 GlobalConfig 时接键直读（V4.1 口径=按次读入禁缓存） */
    private static final double DELIVERY_FEE_FACTOR = 1.0D;
    private static final long WARN_INTERVAL_TICKS = 200L;
    /** station-absent 键专用重提醒间隔（0.5.5-W3 噪音治理直迁——行为不变=无站不接，纯日志面：
     * 首次即响+300s 重提醒；alpha 真机 10s 档 229 条→300s 档预估 ~8 条=降 ≥95% 验收锚。
     * forge 适配=三参键文合一形态，判据=cause 文案前缀「外卖单暂缓接单」（全类唯一调用点
     * :469 R18 邻接；Neo 形=四参 causeKey "station-absent" 判据——宿主差值申报）。 */
    private static final long STATION_ABSENT_REMIND_INTERVAL_TICKS = 6000L;

    private final float movementSpeed;
    private final double closeEnoughDistSqr;

    /** check→start 同拍瞬态（T2 批B-2/T5/F-9342——照 WaiterPackTask probe 模板：check 解析成功时写挑纸四联与目标位，start 只消费；本类无 guard catch=复位面仅 stop 尾）。 */
    @Nullable
    private Pick probePick;
    @Nullable
    private BlockPos probeTarget;

    public ChefTakeOrderTask(int maxInterval, float movementSpeed, double closeEnoughDist) {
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
        if (!super.checkExtraStartConditions(level, maid)) {
            return false;
        }
        if (carryingOrderPaper(maid)) {
            if (OrderTranslator.isOtcPaperExpired(DataCompat.copy(peekCarriedPaper(maid)),
                    level.getGameTime())) {
                // 持过期纸让路 DisposeOrder 处置任务（自包腿——女仆自己管自己的包，WP4'）：
                // 接单不再复检循环（pickTarget 挑纸本就跳过期纸，此处只断持纸停摆回路）
                return false;
            }
            // T6 中央观测单源（08b4c8c R1-fix T2 二分句——no-chef-license INFO/no-work-zone
            // WARN 在 chefWorkZone 内单响；本臂 counter-missing 只在「区在而台满」语境发=防双响）
            AbstractZone zone = OtcFaces.chefWorkZone(maid);
            if (zone == null) {
                return false;
            }
            BlockPos counter = findCounter(level, zone);
            if (counter == null) {
                warnThrottled(level, maid, "持纸但执照工作区内无空位操作台（停摆可见——区在而台满，无区观测在 chefWorkZone 单源）");
                return false;
            }
            // T2 批B-2/F-9342 瞬态目标记录（持纸落台臂 pick=null——start 只消费）
            this.probeTarget = counter;
            this.probePick = null;
            return true;
        }
        Pick pick = pickTarget(level, maid);
        if (pick == null) {
            return false;
        }
        this.probePick = pick; // T2 批B-2/F-9342 瞬态记录（start 只消费——夹直传/机取纸/落台全由 pick 承载）
        this.probeTarget = pick.counterPos();
        return true;
    }

    @Override
    protected void start(ServerLevel level, EntityMaid maid, long gameTime) {
        BlockPos counterPos = this.probeTarget;
        if (counterPos == null) {
            return; // T2 批B-2/F-9342 check 同拍已核（原 shortcut 不可达臂同语义——漂移瞬态臂零动作自愈）
        }
        // T2 批B-1/T3/F-9340 持锁：fork 行为入口写 TARGET_POS（查锁不持锁修法——先持锁再走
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
        if (!carryingOrderPaper(maid)) {
            if (pick.clipPos() != null) {
            // 055批B B-1 夹→台直传差事（SRC_CLIP 蓝本——夹纸不落背包：只走位操作台，
                // 到点臂 stop 面 transferClipIfPicked 执行直传）
                MemoryUtil.setWalkAndLookTargetMemories(maid, counterPos, counterPos,
                        this.movementSpeed, 0);
                return;
            }
            ItemStack paper = pick.machine().getItems().get(pick.slot());
            if (paper.isEmpty() || !(paper.getItem() instanceof OrderItem)) {
                return;
            }
            // T-D2 纸面三键盖章（真机debug修复批 R1-fix [3]/[4 主臂]——fork 直改机槽绕原生
            // onTake（OrderMachineScreenHandler:162-192），缺章=ACCEPTED/COMPLETED
            // machineId=0 客位/完单/进度链失效+截断网关不可路由回退原发钱进假人；序锚=
            // 盖章在插包之前=入包纸带章，capture/emit/spawn 全下游自动继承；三键构造
            // 单源=OrderTranslator.stampOtcMachineFields（R18）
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
                warnThrottled(level, maid, "女仆背包放不下订单纸，纸留打单机");
                return;
            }
            pick.machine().getItems().set(pick.slot(), ItemStack.EMPTY);
            pick.machine().setChanged();
            LOGGER.info("[mrb] 接单挑纸入背包：orderId={} counter={}",
                    paper.getTag() != null ? paper.getTag().getString("OrderId") : "?",
                    counterPos.toShortString());
        }
        if (isCloseEnough(maid, counterPos)) {
            placePaper(level, maid, counterPos);
        } else {
            MemoryUtil.setWalkAndLookTargetMemories(maid, counterPos, counterPos,
                    this.movementSpeed, 0);
        }
    }

    @Override
    protected boolean canStillUse(ServerLevel level, EntityMaid maid, long gameTime) {
        BlockPos target = walkTargetOf(maid);
        return target != null && !isCloseEnough(maid, target);
    }

    @Override
    protected void tick(ServerLevel level, EntityMaid maid, long gameTime) {
        if (gameTime % 10L == 0L) {
            BlockPos pos = walkTargetOf(maid);
            if (pos != null) {
                MemoryUtil.setIfAbsent(maid, MemoryModuleType.WALK_TARGET,
                        new WalkTarget(pos, this.movementSpeed, 0));
            }
        }
    }

    /**
     * 记忆键配对面（F-9137 锁锚分离修正，R14/R18 清理配对）：写=start 三写
     * （MemoryUtil.setWalkAndLookTargetMemories 自定义锚键+tick setIfAbsent vanilla 键）；
     * 读=canStillUse/walkTargetOf/stop 到点臂（自定义锚键）；清=stop 双清（vanilla 键+
     * 自定义锚键——锚键宿主无任何清理方且 ExpirableValue 永不过期，不双清=同一 Brain
     * 生命周期内锁恒闭三行为只跑一次）；锁=入口 VALUE_ABSENT（自定义锚键，防宿主行为
     * 并发三写覆盖）；持锁=TARGET_POS 写臂（T2 批B-1/F-9340 同面直迁——start 写、stop 与
     * 双清并列释放）。
     */
    @Override
    protected void stop(ServerLevel level, EntityMaid maid, long gameTime) {
        BlockPos target = walkTargetOf(maid);
        if (target != null && isCloseEnough(maid, target)
                && level.getBlockEntity(target) instanceof TakeoutBoxBlockEntity) {
            if (carryingOrderPaper(maid)) {
                placePaper(level, maid, target);
            } else {
                // 055批B B-1 夹→台直传差事到点臂（不落背包——无持纸态=夹源重挑面）；
                // 落位=到达台 target 直传（R1-fix [2]——与持纸臂 placePaper(target) 同落位）
                transferClipIfPicked(level, maid, target);
            }
        }
        this.probePick = null;
        this.probeTarget = null; // T2 批B-2/F-9342 瞬态复位（stop 尾，照 Pack:235-252）
        maid.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
        maid.getBrain().eraseMemory(ModEntities.WALK_TARGET.get());
        maid.getBrain().eraseMemory(ModEntities.TARGET_POS.get()); // T2 批B-1/F-9340 持锁释放（start 写 TARGET_POS→stop 释）
        maid.setDeltaMovement(Vec3.ZERO);
    }

    /**
     * 挑纸单源：配对机待取纸+prepZone 挂单夹（055批B B-1 双源）中按 OrderScore 择优
     * （跳过到时纸；外卖纸先过 B-2 站闸），返回机+槽+台+夹源四联（clipPos 非空=夹→台
     * 直传差事，machine/slot 退役 null/-1；null=打单机源）。
     */
    @Nullable
    private Pick pickTarget(ServerLevel level, EntityMaid maid) {
        OrderMachineBlockEntity machine = OtcFaces.nearestPairedMachine(level, maid.blockPosition());
        if (machine == null) {
            return null;
        }
        // 排班分线闸（T3 案 X——接单闸换 SCHED_AUTO_ACCEPT 对齐行为名：原挂 SCHED_AUTO_COOKING
        // 名下=fork 机器自烹饪无独立可闸面的一行为双开关二义，WP10 映射拍板随裁推翻；自动接单
        // 关=跳过接单挑纸；R18 闸判据单源=ScheduleBoardBlockEntity.isScheduleBoardEnabled，
        // 锚=配对机位）
        if (!ScheduleBoardBlockEntity.isScheduleBoardEnabled(level, machine.getBlockPos(),
                ScheduleBoardBlockEntity.SCHED_AUTO_ACCEPT)) {
            return null;
        }
        long now = level.getGameTime();
        double bestScore = Double.NEGATIVE_INFINITY;
        int bestSlot = -1;
        BlockPos bestClip = null;
        var items = machine.getItems();
        for (int i = 0; i < items.size(); i++) {
            ItemStack paper = items.get(i);
            if (paper.isEmpty() || !(paper.getItem() instanceof OrderItem)) {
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
        // 055批B B-1 夹→台搬运腿：挂单夹源扫描（域=prepZone 与 findCounter 同域——蓝本
        // 「夹单只需覆盖操作台」；zone 外夹不发现=台发现同族 shortcut 施工定⑪；
        // immutable()=zone 迭代位保形取幂等）——R1-fix [3] 同趟双收集：夹源评分与首空台
        // 发现（原 findCounter 二次全遍历）并进本循环（首空台判据=findCounter 逐字保形）
        // T6 读源换接：getPrepZone→chefWorkZone 单源（工作区识别拍板；null 二分句观测在单源内）
        AbstractZone zone = OtcFaces.chefWorkZone(maid);
        BlockPos counterPos = null;
        if (zone != null) {
            for (BlockPos pos : zone) {
                if (!level.isLoaded(pos)) {
                    continue;
                }
                // R1-fix [3] 首空台收集（findCounter 逐字保形判据——迭代序首个 TakeoutBox
                // 且槽 0 空；counterPos == null 只记首个）
                if (level.getBlockEntity(pos) instanceof TakeoutBoxBlockEntity counter
                        && counter.getItems().get(0).isEmpty() && counterPos == null) {
                    counterPos = pos.immutable();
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
        if (counterPos == null) {
            return null; // T6/08b4c8c：重复 WARN 臂删除（同拍双响面——持纸停摆观测由 check 持纸臂 counter-missing 单响承载）
        }
        return bestClip != null ? new Pick(null, -1, counterPos, bestClip)
                : new Pick(machine, bestSlot, counterPos, null);
    }

    /**
     * 打分单源：币值×配送因子÷饱和度（营养和）；判据单点=OrderScore 直迁件。
     * FoodList 解析=OrderTranslator.readFoodList 单源复用（R18：判型三件套
     * TAG_ANY_NUMERIC+warnFloatTruncation+count&gt;0 永不漂移）；Prestige/Delivery 同口径
     * 判型（TAG_ANY_NUMERIC+非数值按 0 计，与 readFoodList count 同语义）；打分臂传
     * reportMalformed=false（静默）=热路径观测密度错配修（F-9152：0.7~1.5 条/秒/键
     * 永不收敛面消除），响面归 capture 源头一次（R17 源收口）。
     */
    private static double scorePaper(@Nullable CompoundTag nbt) {
        int prestige = 0;
        boolean delivery = false;
        int saturation = 0;
        if (nbt != null) {
            prestige = nbt.contains("Prestige", Tag.TAG_ANY_NUMERIC)
                    ? nbt.getInt("Prestige") : 0;
            delivery = nbt.contains("Delivery", Tag.TAG_ANY_NUMERIC)
                    && nbt.getBoolean("Delivery");
            for (Map.Entry<String, Integer> e : OrderTranslator.readFoodList(nbt, false).entrySet()) {
                ResourceLocation foodId = ResourceLocation.tryParse(e.getKey());
                Item food = foodId == null ? null : BuiltInRegistries.ITEM.get(foodId);
                if (food == null || food == Items.AIR) {
                    continue;
                }
                saturation += MenuFoodCompatApi.resolve(new ItemStack(food),
                        MenuFoodCompatApi.Purpose.REWARD).nutrition() * e.getValue();
            }
        }
        return OrderScore.score(prestige, saturation, delivery, DELIVERY_FEE_FACTOR);
    }

    /** 落纸动作点：插台纸专槽 0 → 直呼捕获（路①；护栏=entryGuard 共享面 F-9200，捕获失败
     *  本拍跳过，setChanged 钩自愈重试）→ setChanged（BellOrderReroute 契约序）。 */
    private void placePaper(ServerLevel level, EntityMaid maid, BlockPos counterPos) {
        if (!(level.getBlockEntity(counterPos) instanceof TakeoutBoxBlockEntity counter)) {
            warnThrottled(level, maid, "落纸时操作台缺位");
            return;
        }
        if (!counter.getItems().get(0).isEmpty()) {
            warnThrottled(level, maid, "纸专槽 0 被占，不覆盖塞纸");
            return;
        }
        ItemStack carried = peekCarriedPaper(maid);
        if (isExpired(DataCompat.copy(carried), level.getGameTime())) {
            // 过期纸处置腿（F-9147 stop-gap 兑现——DisposeOrder 落地批 WP4' 2026-12-01）：
            // 纸留背包交 DisposeOrderTask 自包腿回收，禁落台禁掉地；接单入口已让路
            // （check 持过期纸拒启=无复检循环）
            warnThrottled(level, maid, "过期纸留包待处置任务回收");
            return;
        }
        ItemStack paper = extractCarriedPaper(maid);
        if (paper.isEmpty()) {
            return;
        }
        counter.getItems().set(0, paper);
        LedgerEventRouter.entryGuard("maid-counter-capture", level, counterPos.asLong(),
                () -> OrderTranslator.captureAtCounter(level, counterPos));
        counter.setChanged();
        LOGGER.info("[mrb] 接单落纸入台：orderId={} counter={}",
                paper.getTag() != null ? paper.getTag().getString("OrderId") : "?",
                counterPos.toShortString());
        // T-F9264 接单三件套补腿（fact-check FC-3；FC-3 勘误落地=收益结论经 T-D2 重新
        // 成立——纸面三键已于取纸时补盖（T-D2），ACCEPTED/COMPLETED machineId 链自此有效）：
        // ①ACCEPTED emit——原生 GUI 手接同构事件（监听面=LedgerEventRouter GUEST_ARRIVE
        // 客位入账，幂等 put；女仆接单链当前零触发=入账缺失面，emit player=null 同 OTC
        // GENERATED 原生先例）；②顾客 NPC 生成（0.3.12 spawnCustomerForOrder 直迁改形——
        // 桥内 delivery 跳过/orderId WARN/锚解析；第三件 recordAcceptedOrder=OTC 仅
        // setChanged 不补无损）。forge 形态差值申报：Neo 同腿在 placePaperAtCounter 单源
        // switch SUCCESS 臂且 emit 台槽纸重读（本线 placePaper=私有直落台形，counter 引用
        // 在作用域=extract 原纸同引用直用，emit/spawn 语义同形）
        LedgerEventRouter.entryGuard("maid-order-accepted", level, counterPos.asLong(),
                () -> OrderLifecycleApi.emit(OrderLifecycleApi.Type.ACCEPTED, level, null, paper));
        OrderSpawnBridge.spawnCustomerForOrder(level, counterPos, DataCompat.copy(paper));
    }

    /**
     * 夹→台直传差事到点臂（055批B B-1——蓝本「到达交互时直接传送」）：无状态重挑语义
     * （实例共享安全不持腿态）=到点时 pickTarget 现值重挑（仅重挑夹源），挑中夹单=直传
     * 执行，落位=到达台 arrivalCounter（stop walk target——守卫已验 isCloseEnough+
     * TakeoutBox 在位；与持纸臂 placePaper(target) 同落位=R26 对称收口，占位/缺位走
     * SLOT_OCCUPIED/COUNTER_MISSING WARN 分句+纸回滚原夹，禁异地落纸，R1-fix [2]）；
     * 挑中机单=非本臂零动作（背包腿 stop 面自有承接）。orderId 日志=核心调用前 peek 读
     * （placePaper 同形）。落台中纸被玩家取走=CLIP_EMPTY 竞态零动作自愈。
     */
    private void transferClipIfPicked(ServerLevel level, EntityMaid maid, BlockPos arrivalCounter) {
        Pick pick = pickTarget(level, maid);
        if (pick == null || pick.clipPos() == null) {
            return;
        }
        CompoundTag clipTag = DataCompat.copy(level.getBlockEntity(pick.clipPos()) instanceof OrderClipBlockEntity clip
                ? clip.content() : ItemStack.EMPTY);
        String orderId = clipTag != null ? clipTag.getString("OrderId") : "?";
        switch (OrderTranslator.transferClipToCounter(level, pick.clipPos(), arrivalCounter)) {
            case CLIP_MISSING -> warnThrottled(level, maid, "落台时挂单夹缺位或夹面非订单纸（竞态漂移，下拍重探）");
            case CLIP_EMPTY -> {
                // 竞态截胡——零动作自愈（placePaper NOT_CARRYING 同口径）
            }
            case COUNTER_MISSING -> warnThrottled(level, maid, "落台时操作台缺位");
            case SLOT_OCCUPIED -> warnThrottled(level, maid, "纸专槽 0 被占，不覆盖塞纸（夹纸回滚原夹）");
            case EXPIRED_HELD -> warnThrottled(level, maid, "过期纸留夹待处置任务回收");
            case SUCCESS -> LOGGER.info("[mrb] 接单夹→台直传：orderId={} counter={}",
                    orderId, arrivalCounter.toShortString());
        }
    }

    /**
     * 055批B B-2 站闸（A 方案挑纸级——用户裁「每次挑外卖单查速递站在场，没站不接不建卡；
     * 建站后自然恢复」）：外卖纸（Delivery=true）接单前查速递站在场——判据单源=
     * JiuhuStationBlockEntity.findNearbyStation（方界 24/±16+空槽过滤），圆心=配对机位
     * （塞站腿 F-9259 店界锚同族）；半径引用站闸+店界圆同源载体 OtcFaces.WAITER_ZONE_RADIUS
     * （STATION_SCAN_RADIUS 家族 R18 禁字面量）。没站=节流 WARN（「外卖单暂缓接单」
     * 文案观测面）不接；Delivery 错型按非外卖放行（scorePaper 同语义面=错型纸无配送
     * 因子，gate 判型 TAG_BYTE 精确闸与 scorePaper TAG_ANY_NUMERIC 宽闸的差异=错型纸
     * 落 scorePaper 同面零配送分）；非外卖纸恒放行（true）。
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
        warnThrottled(level, maid, "外卖单暂缓接单：店界内无空位速递站（没站不接不建卡——建站后自然恢复；塞站腿 F-9259 同族锚=配对机位）");
        return false;
    }

    /** 操作台发现（T6 签名收紧=08b4c8c R1-fix 破双响形态——区由调用方 chefWorkZone 单源取，本方法不再自取）：执照工作区内扫 TakeoutBox 且纸专槽 0 空位（zone 外台不发现=施工定⑪ 未落）。 */
    @Nullable
    private BlockPos findCounter(ServerLevel level, AbstractZone zone) {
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

    private static boolean carryingOrderPaper(EntityMaid maid) {
        IItemHandler inv = maid.getAvailableInv(false);
        for (int i = 0; i < inv.getSlots(); i++) {
            if (inv.getStackInSlot(i).getItem() instanceof OrderItem) {
                return true;
            }
        }
        return false;
    }

    private static ItemStack extractCarriedPaper(EntityMaid maid) {
        IItemHandler inv = maid.getAvailableInv(false);
        for (int i = 0; i < inv.getSlots(); i++) {
            ItemStack stack = inv.getStackInSlot(i);
            if (stack.getItem() instanceof OrderItem) {
                return inv.extractItem(i, stack.getCount(), false);
            }
        }
        return ItemStack.EMPTY;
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
     * 行为告警节流闸（F-9044 三句式单源收编：RuntimeState.shouldLog 按 key 节流，
     * 禁自造静态时间戳——Long.MIN_VALUE 溢出永哑+跨女仆互吞已修先例）。键族=
     * 「维度|behavior|行为 UID|女仆 UUID|cause」（行为 WARN 无店坐标——shouldLog
     * javadoc 判据⑥族别注明；女仆有界=entry 有界，clearRuntimeState 换实例整清
     * 零新增清理点）。
     */
    private static void warnThrottled(ServerLevel level, EntityMaid maid, String cause) {
        // station-absent 单键拉长（0.5.5-W3——其余自愈可见面键保持 200L 短档，前缀判据与
        // deliveryStationGate 调用点同文件 R18 邻接；共享常量不动=R18 十一 causes 影响面申报）
        long interval = cause.startsWith("外卖单暂缓接单")
                ? STATION_ABSENT_REMIND_INTERVAL_TICKS : WARN_INTERVAL_TICKS;
        if (RuntimeState.get().shouldLog(level.dimension().location() + "|behavior|" + UID
                + "|" + maid.getUUID() + "|" + cause, level.getGameTime(), interval)) {
            LOGGER.warn("[mrb] 接单暂缓：cause={}（可见告警，下窗重试非静默回落）", cause);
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

    /** 持纸窥视：背包内第一张订单纸只读不取（placePaper 落纸前过期复检用，不动库存）。 */
    private static ItemStack peekCarriedPaper(EntityMaid maid) {
        IItemHandler inv = maid.getAvailableInv(false);
        for (int i = 0; i < inv.getSlots(); i++) {
            ItemStack stack = inv.getStackInSlot(i);
            if (stack.getItem() instanceof OrderItem) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    /** 挑纸结果四联（机引用+纸槽位+落位台坐标+挂单夹源坐标——clipPos 非空=夹→台直传差事〔055批B B-1，machine/slot 退役 null/-1〕；null=打单机源）。 */
    private record Pick(OrderMachineBlockEntity machine, int slot, BlockPos counterPos,
            @Nullable BlockPos clipPos) {
    }
}
