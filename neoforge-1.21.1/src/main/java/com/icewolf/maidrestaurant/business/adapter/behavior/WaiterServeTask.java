package com.icewolf.maidrestaurant.business.adapter.behavior;

import cn.breezeth.ordertocook.block.entity.FoodPlateBlockEntity;
import cn.breezeth.ordertocook.block.entity.OrderMachineBlockEntity;
import cn.breezeth.ordertocook.block.entity.TakeoutBoxBlockEntity;
import cn.breezeth.ordertocook.util.DataCompat;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.google.common.collect.ImmutableMap;
import com.icewolf.maidrestaurant.business.adapter.block.ScheduleBoardBlockEntity;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.DeliveryBridge;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.MrbTaskClaimBridge;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.OtcFaces;
import com.icewolf.maidrestaurant.business.domain.RuntimeState;
import com.mastermarisa.maid_restaurant.data.zone.AbstractZone;
import com.mastermarisa.maid_restaurant.init.ModEntities;
import com.mastermarisa.maid_restaurant.maid.behavior.base.MaidCheckRateTask;
import com.mastermarisa.maid_restaurant.utils.MemoryUtil;
import com.mastermarisa.maid_restaurant.utils.PosUtil;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.behavior.BlockPosTracker;
import net.minecraft.world.entity.ai.behavior.PositionTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 侍者·送餐（T-F9267b 送餐线重建——真机 debug 修复批 2026-12-03 用户拍板；0.3.12
 * V2DeliveryBehavior+TaskManager 待配送台扫直迁改形，V5 相位机形态承载）。
 *
 * <p>缺口=装盘 FOOD_PLATE 无任何消费者（台账增补⑦四轮单根定性——「到店客人不上菜」
 * 单根=送餐线缺失；0.3.12 有 DeliveryBridge 待配送台扫→择近分配空闲侍者→orderId 匹配
 * 顾客送桌全链，V5 直迁 WP11/12 批丢失）。分流不 regress：①线 WaiterPackTask 现状保持
 * （铃单打包链——PACKED 打包袋面，本行为只消费堂食 FOOD_PLATE 形态）②外卖②线塞站保持
 * （TakeoutBagBlockEntity 形态不进本行为发现面——0.3.12 同款两形态分流）。</p>
 *
 * <p>两臂相位（resolveTarget 单源自观察分相——WaiterWashTask 同族口径）：①持盘送客
 * （先于取盘——已持盘优先闭环）：背包 FOOD_PLATE 盘面 orderId→findCustomerByOrderId
 * 命中→走客交付（{@link DeliveryBridge#deliverToCustomer} 单源）；无客=check false 持盘
 * 滞包节流 WARN（观测面——女仆让出做别的差事，盘面过期处置面挂简报遗留申报）②取盘：
 * 绑店机工作圈扫待配送台（TakeoutBox 上方 {@link FoodPlateBlockEntity} 盘非空——0.3.12
 * TaskManager.updateDeliveryCaches :1729-1744 判据直迁），盘面 orderId 匹配客在场才取
 * （前置校验防「取了没人吃」滞包放大——0.3.12 取盘后找客失败盘滞包语义的 V5 收紧形，
 * 滞台盘堵 isOutputBlocked 危害申报：客 despawn 滞台盘本行为不取，观测面=serve-counter-
 * customer-missing 台扫臂+持盘臂滞包 serve-customer-missing 双承载〔055批B R9 回植订正
 * ——旧文单举持盘臂键失实（台扫 continue 静默）；客检索心亦统一绑店机位 shopCenter，
 * 与客生成域（机心 24 圈垂直 ±8）同心——台/椅分居店界两侧时台心 32 圈覆盖不到的静默
 * 跳过病消根〕），取盘入包=下拍臂①接力（家族 60t 重启口径）。排班闸=
 * SCHED_AUTO_ENABLED 总闸（SCHED_AUTO_DELIVERY 位=铃单改道既有归属不占用——注释
 * ScheduleBoardBlockEntity:247-250 接线表实证）+D-5 显式配对门（机缺位→false——
 * WaiterWashTask :98-102 同款供链传导防御面）。</p>
 *
 * <p>锁键=TARGET_POS VALUE_ABSENT（Neo 1.21.1 家规——T3/F-9340 start 持锁写 TARGET_POS、
 * stop 释放）；五覆写 catch(Throwable)+logGuard
 * 护栏；warnThrottled F-8302 键文分离；实例态＝check→start 同拍传递（probeTarget 瞬态
 * ——T5/F-9342，stop 尾与五覆写 catch 成对复位）。多侍者并发取同台
 * =到点 getPlateStack 竞态零盘 WARN 节流自愈（serve-plate-gone 观测面——取零必响家族
 * 口径；T-D3 后他侍者先取=台在盘位空分支承载〔R2[5] 宣称面补达〕）。发现域=执照工作区
 * 单区单源（{@link OtcFaces#waiterWorkZone}——工作区批 C-2/C-3；沿革=inWaiterZone 机位圈
 * 谓词随工作区批退役）。</p>
 */
public class WaiterServeTask extends MaidCheckRateTask {

    public static final String UID = "MrbServe";
    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/WaiterServe");
    private static final long WARN_INTERVAL_TICKS = 200L;

    private final float movementSpeed;
    private final double closeEnoughDistSqr;

    /** check→start 同拍瞬态目标（T5/F-9342——照 WaiterPackTask probe 模板：check 解析成功时写，start 只消费；stop 尾与五覆写 catch 成对复位）。 */
    @Nullable
    private BlockPos probeTarget;

    public WaiterServeTask(int maxInterval, float movementSpeed, double closeEnoughDist) {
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
            // D-5 显式配对门+排班总闸（WaiterWashTask :98-106 同款——供链传导防御面）
            OrderMachineBlockEntity machine = OtcFaces.waiterPairedMachine(level, maid);
            if (machine == null) {
                return false;
            }
            if (!ScheduleBoardBlockEntity.isScheduleBoardEnabled(level,
                    machine.getBlockPos(), ScheduleBoardBlockEntity.SCHED_AUTO_ENABLED)) {
                return false;
            }
            BlockPos target = resolveTarget(level, maid, machine);
            if (target == null) {
                return false;
            }
            this.probeTarget = target; // T5/F-9342 瞬态目标记录（start 只消费）
            return true;
        } catch (Throwable t) {
            resetProbeState();
            // M3 认领释放（check 内发现面认领后异常退出防滞留锁——TTL/总龄兜底前的主动面）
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
     * 相位解析单源（臂序申报）：①持盘送客（已持盘优先闭环——盘面 orderId 匹配客在场才
     * 启动，无客 check false 让出滞包 WARN 观测）；②zone 扫待配送台取盘（盘面 orderId
     * 匹配客在场前置校验——收紧形申报见类注）；全无=null（零动作）。
     *
     * <p>055批B R9 回植（forge 仓 a78d711 T1/F-9301 已验证形态直迁保形）：机查询前移+
     * 两臂检索心统一绑店机位 shopCenter（持盘臂/台扫臂共用一次 waiterPairedMachine——
     * T5/F-9347 后调用数=check 1：本方法 machine 形参同源传递，start 消费 probeTarget
     * 瞬态不再调用）。行为差申报=持盘臂在「行为激活后机被拆」窗内由
     * 「仍可送」变 null 让出（check 门已要求机在，窗=check/start 间隙边缘态，盘滞包下拍
     * 重探——forge 判书推演同源）；半径不改=DELIVERY_CUSTOMER_RANGE=32 直迁件同常量在位
     * （AABB(center).inflate(32) 以机心覆盖机心 24 圈全店——forge R4 报告 §一[1] 复核
     * 证据同论证，「半径提 48」备选 forge 侧已弃选）。</p>
     */
    @Nullable
    private BlockPos resolveTarget(ServerLevel level, EntityMaid maid,
            OrderMachineBlockEntity machine) {
        if (machine == null) {
            return null; // 防御臂（check 根解析后恒非空——T5/F-9347 machine 形参同源传递）
        }
        BlockPos shopCenter = machine.getBlockPos();
        String carriedOrderId = carriedPlateOrderId(maid);
        if (carriedOrderId != null) {
            LivingEntity customer = DeliveryBridge.findCustomerByOrderId(level,
                    shopCenter, carriedOrderId, DeliveryBridge.DELIVERY_CUSTOMER_RANGE);
            if (customer != null) {
                return customer.blockPosition();
            }
            warnThrottled(level, maid, "serve-customer-missing",
                    "持盘但无匹配顾客（orderId=" + carriedOrderId
                            + "——盘滞包待客归位/过期处置面，让出做别的差事）");
            return null;
        }
        return findServingCounter(level, maid, shopCenter);
    }

    /**
     * 待配送台发现：执照工作区扫 TakeoutBox 上方 FoodPlateBlockEntity 盘非空（0.3.12
     * TaskManager.updateDeliveryCaches 判据直迁）∧盘面 orderId 匹配客在场（前置校验——
     * 类注收紧形申报），取最近；外卖袋形态（TakeoutBagBlockEntity）不进本面=②线塞站
     * 分流不 regress。工作区批 C-3 换源={@link OtcFaces#waiterWorkZone} 单源迭代（绑店
     * 机门+center 入参保留=R9 回植客检索心语义不变 findCustomerByOrderId 消费保形；
     * 执照工作区未画=返 null——C-3 B 类「无回退，没区不干活」拍板）；空号/客不在场
     * 两分句观测臂（R26 同键分句——空号=OTC 数据异常信号禁静默，客不在场=滞台盘待客
     * 归位常态观测）。
     * M3 认领互斥（V5.0 认领互斥批）：他人有效认领该单（DOMAIN_SERVE+orderId 天然键，
     * 键=维度|域|orderId 三元组〔F-9374——orderId per-dimension 发号〕）即跳过继续 best
     * 竞争=「他侍者认领即重挑」事前互斥面、选定即认领与返回绑定；容量前提谓词=入口单次
     * 探针（F-9376——容量是女仆状态非候选状态，满包先腾空再取）；既有
     * 「到台取盘落空零动作自愈」（serve-plate-gone）保留为最后防线=认领+自愈双层纵深
     * 不冲突；释放=check catch+stop 尾 releaseAll（check false 出口可证零认领=claim⟺非空
     * 绑定；桥类注释放契约）。
     */
    @Nullable
    private BlockPos findServingCounter(ServerLevel level, EntityMaid maid, BlockPos center) {
        // F-9376 认领前提谓词：容量是女仆状态非候选状态——入口单次探针（对照 Wash
        // canReceiveCleanPlate 同族判据 public static 单源共享；满包先腾空=消「认领—走位—
        // 取盘落空」固定空转并解挡他侍者；本臂在认领点前零残留）
        if (!WaiterWashTask.canReceiveCleanPlate(maid)) {
            warnThrottled(level, maid, "serve-inventory-full",
                    "满包待腾空后再取净盘（背包容量谓词 false——与 Wash washer-no-capacity 同款观测对称）");
            return null;
        }
        AbstractZone zone = OtcFaces.waiterWorkZone(maid);
        if (zone == null) {
            return null; // 执照工作区未画=发现面空（工作区批 C-3 B 类无回退——画区后自愈）
        }
        BlockPos best = null;
        String bestOrderId = null; // M3 认领键随 best 竞争携带（orderId 循环内已在手，不从 BlockPos 反推）
        double bestDist = Double.MAX_VALUE;
        for (BlockPos pos : zone) {
            if (!level.isLoaded(pos)) {
                continue;
            }
            if (!(level.getBlockEntity(pos) instanceof TakeoutBoxBlockEntity)) {
                continue;
            }
            if (!(level.getBlockEntity(pos.above()) instanceof FoodPlateBlockEntity plateBe)) {
                continue;
            }
            ItemStack plate = plateBe.getPlateStack();
            if (plate == null || plate.isEmpty()) {
                continue;
            }
            CompoundTag tag = DataCompat.copy(plate);
            String orderId = tag != null ? tag.getString("OrderId") : "";
            // 055批B R9 回植：检索心=入参 center（绑店机位）替代台位心（pos.immutable()）
            // ——几何病消根；空号/客不在场两分句观测臂（R26 同键分句）
            if (orderId.isEmpty()) {
                warnThrottled(level, maid, "serve-counter-customer-missing",
                        "台面盘 orderId 缺失未取（数据异常面——OTC 产链恒写单号）：counter="
                                + pos.toShortString());
                continue;
            }
            if (DeliveryBridge.findCustomerByOrderId(level, center, orderId,
                    DeliveryBridge.DELIVERY_CUSTOMER_RANGE) == null) {
                warnThrottled(level, maid, "serve-counter-customer-missing",
                        "台面盘无匹配顾客未取（滞台盘待客归位/过期处置，下拍重探）：counter="
                                + pos.toShortString() + " orderId=" + orderId);
                continue;
            }
            // M3 认领互斥：他人有效认领该单即跳过（谓词先行——best 竞争仅收无主/自己认领单）
            if (MrbTaskClaimBridge.claimedByOtherMaid(level.dimension().location().toString(),
                    MrbTaskClaimBridge.DOMAIN_SERVE,
                    orderId, maid.getUUID(), level.getGameTime())) {
                continue;
            }
            double d = maid.blockPosition().distSqr(pos);
            if (d < bestDist) {
                bestDist = d;
                best = pos;
                bestOrderId = orderId;
            }
        }
        if (best != null) {
            // M3 选定即认领（键=维度|域|orderId 天然键，与返回绑定；零动作自愈 serve-plate-gone 保留最后防线）
            MrbTaskClaimBridge.claim(level.dimension().location().toString(),
                    MrbTaskClaimBridge.DOMAIN_SERVE,
                    bestOrderId, maid.getUUID(), level.getGameTime());
        }
        return best;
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
     * 记忆键配对面（三点=F-9137 锁锚分离纪律，WaiterGreetTask 同构）：写=start 走位三写
     * +tick setIfAbsent vanilla 键；读=canStillUse/walkTargetOf/stop 到点臂；清=stop 双清；
     * 锁=入口 VALUE_ABSENT（TARGET_POS——T3/F-9340 start 持、stop 释）。
     */
    @Override
    protected void stop(ServerLevel level, EntityMaid maid, long gameTime) {
        try {
            BlockPos target = walkTargetOf(maid);
            if (target != null && isCloseEnough(maid, target)) {
                arrive(level, maid, target);
            }
        } catch (Throwable t) {
            resetProbeState();
            logGuard(level, "stop", t);
        }
        this.probeTarget = null; // T5/F-9342 瞬态复位（stop 尾，照 Pack:235-252）
        // M3 认领全清（stop 全出口释放单点——到点臂 arrive 在前已完成动作；releaseAll
        // 按认领者删，TARGET_POS 锁互斥保证同女仆 stop 时名下认领均属本行为链，无误删面）
        MrbTaskClaimBridge.releaseAll(maid.getUUID());
        maid.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
        maid.getBrain().eraseMemory(ModEntities.WALK_TARGET.get());
        maid.getBrain().eraseMemory(ModEntities.TARGET_POS.get()); // T3/F-9340 持锁释放（start 写 TARGET_POS→stop 释）
        maid.setDeltaMovement(Vec3.ZERO);
    }

    // ============ 单点护栏（Neo 线行为类 T1/R3fix 纪律——WaiterGreetTask 同构；无字段态纯日志）============

    /** 护栏日志（键与文案按消费面分句 R26——face=五覆写名；禁静默吞）。 */
    private void logGuard(ServerLevel level, String face, Throwable t) {
        String key = level.dimension().location() + "|behavior|" + UID + "|guard-" + face;
        if (RuntimeState.get().shouldLog(key, level.getGameTime(), WARN_INTERVAL_TICKS)) {
            LOGGER.error("[mrb] WaiterServeTask {} 面异常拦截（行为终止）", face, t);
        }
    }

    /** 瞬态目标复位（状态配对：写=check 解析成功臂，复位=stop 尾+五覆写 guard catch 成对——T5/F-9342 照 WaiterPackTask.resetLegState 模板）。 */
    private void resetProbeState() {
        this.probeTarget = null;
    }

    /**
     * 到点动作分相（与 resolveTarget 臂同源）：目标台上方有 FoodPlateBlockEntity=取盘臂
     * （盘面 orderId 竞态复核——零盘 WARN 节流自愈 serve-plate-gone 观测面；取成入包
     * 满 WARN=盘留台（plate-dropped 观测键，下一拍重试——R2[5] 文案订正，实为留台
     * 非掉落）；取成=清栈+拆块两层状态同收 T-D3——空块残留
     * 堵 isOutputBlocked 病灶除根）；否则=送客臂（DeliveryBridge.deliverToCustomer
     * 单源，false=节流 WARN serve-rejected 盘留包下拍重试）。
     */
    private void arrive(ServerLevel level, EntityMaid maid, BlockPos target) {
        if (level.getBlockEntity(target) instanceof TakeoutBoxBlockEntity
                && level.getBlockEntity(target.above()) instanceof FoodPlateBlockEntity plateBe) {
            ItemStack plate = plateBe.getPlateStack();
            CompoundTag tag = plate != null && !plate.isEmpty() ? DataCompat.copy(plate) : null;
            String orderId = tag != null ? tag.getString("OrderId") : "";
            if (plate == null || plate.isEmpty() || orderId.isEmpty()) {
                warnThrottled(level, maid, "serve-plate-gone",
                        "到台取盘落空（竞态漂移——他侍者先取/盘面 orderId 缺失，零动作自愈）");
                return;
            }
            IItemHandler inv = maid.getAvailableInv(false);
            ItemStack remainder = inv == null ? ItemStack.EMPTY
                    : ItemHandlerHelper.insertItemStacked(inv, plate.copy(), false);
            if (!remainder.isEmpty()) {
                warnThrottled(level, maid, "plate-dropped",
                        "取盘未入包（背包满未取——盘留台，下一拍重试）");
                return;
            }
            plateBe.setPlateStack(ItemStack.EMPTY);
            // T-D3 拆块（真机debug修复批 R1-fix [1]——盘位=BE 盘栈+展示方块两层状态只清一层，
            // 空 FOOD_PLATE 块残留堵 isOutputBlocked=每台送出第一单后永久停摆病灶除根；先清栈
            // 后拆块=onRemove 零二次掉落，CollectTask.collectNow/原生 useWithoutItem 双先例
            // 同序；false=不产生更新级联；背包满分支不拆块保持盘位完整（盘没被拿走））
            level.removeBlock(target.above(), false);
            LOGGER.info("[mrb] 送餐取盘：orderId={} counter={} maid={}", orderId,
                    target.toShortString(), maid.getUUID());
            return;
        }
        // R2[5] 失真一——T-D3 拆块后他侍者先取=块消失，旧形态静默 return（类注宣称面补达）：
        // 台本体在∧上方盘位空（取盘臂各臂均 return，走到此处即盘位空）∧本女仆未持盘=先取
        // 竞态，节流补响（serve-plate-gone 既有键族=R18 单源）；角落误报面=客位恰站餐盒
        // 方块上（节流 WARN 零行为影响——判断书 §五知情取舍登记不修）
        if (level.getBlockEntity(target) instanceof TakeoutBoxBlockEntity
                && carriedPlateOrderId(maid) == null) {
            warnThrottled(level, maid, "serve-plate-gone",
                    "到台取盘落空（他侍者先取已拆块/盘位空——零动作自愈，下拍重探）");
            return;
        }
        String carriedOrderId = carriedPlateOrderId(maid);
        if (carriedOrderId == null) {
            return; // 途中漂移零动作自愈（F-9231 同族——盘被截胡）
        }
        if (DeliveryBridge.deliverToCustomer(level, maid, null, target, carriedOrderId)) {
            maid.swing(InteractionHand.OFF_HAND);
        } else {
            warnThrottled(level, maid, "serve-rejected",
                    "送客交付未成（orderId=" + carriedOrderId + "——盘留包下拍重试，明细见 DeliveryBridge WARN）");
        }
    }

    /**
     * 持盘盘面 orderId 读面（取背包第一张 FOOD_PLATE——fork9 P2 只选绑定盘语义的读侧：
     * 本行为一次只送一单，多盘滞包=臂①逐单消化，orderId 读首张匹配盘）。
     */
    @Nullable
    private static String carriedPlateOrderId(EntityMaid maid) {
        IItemHandler inv = maid.getAvailableInv(false);
        if (inv == null) {
            return null;
        }
        for (int i = 0; i < inv.getSlots(); i++) {
            ItemStack stack = inv.getStackInSlot(i);
            if (stack.isEmpty() || !stack.is(cn.breezeth.ordertocook.registry.ModItems.FOOD_PLATE.get())) {
                continue;
            }
            CompoundTag tag = DataCompat.copy(stack);
            String orderId = tag != null ? tag.getString("OrderId") : "";
            return orderId.isEmpty() ? null : orderId;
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
     * 行为告警节流闸（F-9044 三句式单源收编+F-8302 键文分离——WaiterGreetTask 同款模板）：
     * RuntimeState.shouldLog 按 causeKey 节流；键族=「维度|behavior|行为 UID|女仆 UUID|
     * causeKey」稳定字面量，动点 orderId 只进 detail。
     */
    private static void warnThrottled(ServerLevel level, EntityMaid maid, String causeKey,
            String detail) {
        String key = level.dimension().location() + "|behavior|" + UID
                + "|" + maid.getUUID() + "|" + causeKey;
        if (RuntimeState.get().shouldLog(key, level.getGameTime(), WARN_INTERVAL_TICKS)) {
            LOGGER.warn("[mrb] 送餐暂缓：{}（可见告警非静默回落）", detail);
        }
    }
}
