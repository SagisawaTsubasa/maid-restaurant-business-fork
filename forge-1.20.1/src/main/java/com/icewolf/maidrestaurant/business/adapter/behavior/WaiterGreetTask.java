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
import com.icewolf.maidrestaurant.business.adapter.compat.otc.OrderTranslator.CounterPlaceResult;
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
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 侍者·接待（fork 新增线，wiki 0.5.4 工作线总表「接待（fork 新增）」；WP12 主题 T1）。
 * 链=OTC walk-in 客到店（spawn 即落座客身无纸——WalkInNpcManager.spawn :33-67 反编译
 * 实证）→ 走位迎接 → 复刻 OTC 玩家右键接待链（OrderToCookMod.handleWalkInNpc 七步语义
 * ——Neo 反编译逐行实证；V4.1 greetBuildPaper 直迁形态+F-8110 tag 后置）：建纸
 * → otc_walkin_interacted tag → 纸 NBT 补 order_machine 三键（D1=Forge 原生 NBT 载体）
 * → tagNpc(null,...)（Player 形参仅 devMode 消息用、null 安全——tagNpc 字节码 null 判
 * 分支实证）→ changeToNormalTeam 切队伍 → 纸入女仆背包（F-9244 插包预检在先=失败不
 * tag 可重推）。两段机（wiki 0.4 迎宾腿拍板形态「走向目标接待→纸入背包→走向操作台落
 * 单」）：一段建纸入包→二段持纸相位（在制态=背包持纸自观察，ChefTakeOrderTask 同款
 * 模式）走位目标→placePaperAtTarget 落纸（D-3/D-4 落台单源薄调用）→捕获=订单出生
 * （机制 2 捕获路①/③）。判据面全走既有单源（R18
 * isOtcOrderPaper/isOtcPaperExpired/captureAtCounter 零复制）；掉落保底臂=预检后并发
 * 残量防御深度（构造序差异申报保留：OTC 玩家版 tag 先于 add；tag 时点 F-8110 后置=
 * 女仆链失败面防不可逆占位，原生右键无失败面）。
 *
 * <p><b>D-3 桥收编（真机清偿批 2026-12-03——对拍 §2 D-3 同形回植）</b>：OTC 内部类
 * 直调（OrderGenerator/OrderNpcManager/DataCompat）收进 compat.otc 桥唯一接触面——
 * 产纸/补丁+通知/切队/三读面={@link GreetBridge}，本类零该三类直调（判型面
 * OrderMachineBlockEntity/TakeoutBoxBlockEntity 保留=对拍 Neo 薄壳同面）；行为语义
 * 零改（F-8110 tag 后置/F-9244 预检保形——对拍 D-02/D-04/D-05 已申报偏离非本批对象）。
 * <b>T-F9221 zone 替换</b>（真机清偿批）：作业区读点 ChefScheduler.getPrepZone→
 * {@link OtcFaces#waiterWorkZone}（执照工作区单源——W1 换段 2026-12-08，原店界自动圈废弃）。
 * <b>D-4 落台第三去向</b>：落台={@link OrderTranslator#placePaperAtTarget} 薄调用
 * （操作台满→店内空夹→storeOne=captureAtClip 路③； wiki :559 三去向「放台=入池/夹挂
 * 单夹/等待改道」——原域裁「NPC 单已由机制 2 路③承载不接线」翻案=用户并入拍即规格
 * 语境变更授权）。
 *
 * <p>形态=前置白拿基类 {@link MaidCheckRateTask} 子类，挂载=TaskWaiter
 * {@code createBrainTasks} 注入（DS I-9）。找客=打单机锚 OTC findEmptyChair 口径圈扫
 * （半径 24 水平圆+Y±8——findEmptyChair 字节码常量直取；F-9251 订正切比雪夫盒口径失真
 * 与跨层误扫面）；店归属校验=客身 otc_walkin_machine_pos: 权威 tag 判本店锚机位
 * （F-9243 绑店权威——spawn 无条件写入，多店相邻 24 格内防抢邻店客）；
 * {@link OtcFaces#waiterPairedMachine} 未绑店/未配对=null 不接待=纯前置店零动作
 * （F-9221 绑店链——R2-fix T3 [4] 三点对齐 Neo :99/:127/:210）。
 * 接待闸面=0.3.x 原样无迎宾开关（排班表七开关无 greet 族——isScheduleBoardEnabled
 * case 全集实证），仅配对门。插包失败臂=spawnAtLocation 掉落保底+WARN（守恒可见，
 * V4.1 F-8110 定谳形态——原裸 return=每窗重建纸再掉落刷纸面已修）。失败可见=节流
 * WARN，禁静默。实例态＝check→start 同拍传递（probePaperTarget/probeGuest 双瞬态——T2
 * 批B-2/T5/F-9342 同面直迁，行为实例每女仆一份〔TaskWaiterMixin createBrainTasks 每次
 * 新建〕，stop 尾与五覆写 catch 成对复位；持纸臂/接待臂各存其一互斥写入）。</p>
 *
 * <p>API 实证（OTC 1.3.6-forge1.20.1 jar 42b6d9fb javap 全量重取，D2 纪律，取证=
 * maidrest-build\wp12-b2\javap_*.txt）：generateWalkInOrder/tagNpc/changeToNormalTeam/
 * getBoundBoardMenuFoods/ensureMachineId/DataCompat 面=GreetBridge 类注（桥收编后
 * 实证申报随桥）；tag 体系统名收口=GreetBridge 常量面（forge 件 OrderNpcManager TAG
 * 族 private=javap 实证，字面收口申报）。spawnTick 读取序=spawn_time 标签→spawn_sys
 * 换算→gameTime（原生三臂同序；-1 哨兵语义=F-9252 对齐原生变量模式）。</p>
 */
public class WaiterGreetTask extends MaidCheckRateTask {

    public static final String UID = "MrbGreet";
    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/WaiterGreet");
    /** 找客水平圆半径（OTC OrderNpcManager.findEmptyChair 字节码 bipush 24 直取——椅子搜索常量）。 */
    /** 迎宾发现圈半径（public=OrderSpawnBridge spawn 查重/回查圈查复用——Neo 同形 R18 单源；24=OTC findEmptyChair 椅圈同值）。 */
    public static final int GUEST_SCAN_RADIUS = 24;
    /** 找客 Y 半径（OTC findEmptyChair 口径 Y±8——F-9251 圆+柱口径，与半径常量对称）。 */
    private static final int GUEST_SCAN_Y_RANGE = 8;
    private static final long WARN_INTERVAL_TICKS = 200L;

    private final float movementSpeed;
    private final double closeEnoughDistSqr;

    /** check→start 同拍瞬态（T2 批B-2/T5/F-9342——照 WaiterPackTask probe 模板：check 记录臂别与目标，start 只消费；stop 尾与五覆写 catch 成对复位；持纸臂/接待臂各存其一互斥写入）。 */
    @Nullable
    private BlockPos probePaperTarget;
    @Nullable
    private LivingEntity probeGuest;

    public WaiterGreetTask(int maxInterval, float movementSpeed, double closeEnoughDist) {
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
            // R2-fix T3 [4]：绑店单源（waiterPairedMachine）替未绑店最近机——多店相邻时
            // 闸/发现面读邻店=静默不接待/错店盖章病灶除根
            OrderMachineBlockEntity machine = OtcFaces.waiterPairedMachine(level, maid);
            if (machine == null) {
                return false; // 未绑店/未配对=纯前置店零动作
            }
            // 相位分流（F-9240 二段机——臂别与目标 check 记入瞬态〔T2 批B-2/F-9342〕，
            // 状态载体=女仆背包持纸自观察不变）
            if (OrderTranslator.carryingOrderPaper(level, maid)) {
                BlockPos drop = findPaperDropTarget(level, maid);
                if (drop == null) {
                    warnThrottled(level, maid, "持纸无空位操作台亦无空夹（二段停摆可见）");
                    return false;
                }
                this.probePaperTarget = drop; // T2 批B-2/F-9342 瞬态目标记录（start 只消费）
                this.probeGuest = null;
                return true;
            }
            // 臂①接待入口（T-D5 腿②闸前置 2026-12-03 Neo 同形回植 2026-12-04——
            // SCHED_AUTO_ACCEPT 闸提到 findGreetableGuest 之前：闸关=不发现不认领直接
            // false，认领副作用只发生在确认能走接待臂之后；无板=默认关 T4/F-9245 口径
            // 不变。语义等价：旧序「有客且闸关→false」≡新序「闸关→false（不触
            // findGreetableGuest）」；持纸落台段保持在闸前=臂②不设闸既有口径不变）
            if (!ScheduleBoardBlockEntity.isScheduleBoardEnabled(level,
                    machine.getBlockPos(), ScheduleBoardBlockEntity.SCHED_AUTO_ACCEPT)) {
                return false;
            }
            LivingEntity guest = findGreetableGuest(level, maid, machine);
            if (guest == null) {
                return false;
            }
            this.probeGuest = guest; // T2 批B-2/F-9342 瞬态客记录（start 只消费）
            this.probePaperTarget = null;
            return true;
        } catch (Throwable t) {
            resetProbeState();
            logGuard(level, "check", t);
            return false; // 本拍不启动
        }
    }

    @Override
    protected void start(ServerLevel level, EntityMaid maid, long gameTime) {
        try {
            // 相位分流（F-9240 二段机）：持纸相位走落台目标，找客相位走接待（现状）；
            // T2 批B-2/F-9342 check 已把臂别与目标记入瞬态，start 只消费
            if (OrderTranslator.carryingOrderPaper(level, maid)) {
                BlockPos targetPos = this.probePaperTarget;
                if (targetPos == null) {
                    return; // T2 批B-2/F-9342 check 同拍已核（Behavior.tryStart check 真后同次调用内紧接
                    // start，中间零游戏状态变化——重解析零正确性价值）漂移瞬态臂零动作自愈
                }
                // T2 批B-1/T3/F-9340 持锁：fork 行为入口写 TARGET_POS（即时动作臂先持锁再动作；
                // stop 尾与 WALK_TARGET 双清并列释放；guest 臂无持锁写=Neo 终态如实迁）
                maid.getBrain().setMemory(ModEntities.TARGET_POS.get(),
                        new BlockPosTracker(targetPos));
                if (isCloseEnough(maid, targetPos)) {
                    placeCarriedPaper(level, maid, targetPos);
                } else {
                    MemoryUtil.setWalkAndLookTargetMemories(maid, targetPos, targetPos,
                            this.movementSpeed, 0);
                }
                return;
            }
            LivingEntity guest = this.probeGuest;
            if (guest == null) {
                return; // T2 批B-2/F-9342 check 同拍已核（同上——漂移瞬态臂零动作自愈）
            }
            if (isCloseEnough(maid, guest.blockPosition())) {
                greetNow(level, maid, guest);
            } else {
                MemoryUtil.setWalkAndLookTargetMemories(maid, guest.blockPosition(), guest.blockPosition(),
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
     * walkTargetOf/stop 到点臂；清=stop 双清（vanilla+自定义锚键——锚键宿主无清理方，
     * 不双清=同一 Brain 生命周期内锁恒闭）；锁=入口 VALUE_ABSENT（自定义锚键）；持锁=
     * TARGET_POS 写臂（T2 批B-1/F-9340 同面直迁——持纸臂 start 写、stop 与双清并列释放；
     * guest 臂无持锁写=Neo 终态如实迁）。
     */
    @Override
    protected void stop(ServerLevel level, EntityMaid maid, long gameTime) {
        try {
            BlockPos target = walkTargetOf(maid);
            if (target != null && isCloseEnough(maid, target)) {
                // 相位分流（F-9240 二段机）：持纸相位到点=落台，找客相位到点=接待
                if (OrderTranslator.carryingOrderPaper(level, maid)) {
                    placeCarriedPaper(level, maid, target);
                } else {
                    LivingEntity guest = currentTarget(level, maid);
                    if (guest != null && isCloseEnough(maid, guest.blockPosition())) {
                        // T-D5 腿③——接待未成释放认领（GreetBridge.releaseClaim：客留场他女仆
                        // 可即接，防 claim-without-action 滞留；接待成功不释放=interacted 后
                        // 不再进发现面，tag 随 despawn 自清）
                        if (!greetNow(level, maid, guest)) {
                            GreetBridge.releaseClaim(guest, maid.getUUID());
                        }
                    }
                }
            }
        } catch (Throwable t) {
            resetProbeState();
            logGuard(level, "stop", t); // 记忆双清在 catch 外必达（状态配对纪律）
        }
        this.probePaperTarget = null;
        this.probeGuest = null; // T2 批B-2/F-9342 瞬态复位（stop 尾，照 Pack:235-252）
        maid.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
        maid.getBrain().eraseMemory(ModEntities.WALK_TARGET.get());
        maid.getBrain().eraseMemory(ModEntities.TARGET_POS.get()); // T2 批B-1/F-9340 持锁释放（start 写 TARGET_POS→stop 释）
        maid.setDeltaMovement(Vec3.ZERO);
    }

    /** 瞬态复位（状态配对：写=check 解析成功臂，复位=stop 尾+五覆写 guard catch 成对——T2 批B-2/F-9342 照 WaiterPackTask.resetLegState 模板）。 */
    private void resetProbeState() {
        this.probePaperTarget = null;
        this.probeGuest = null;
    }

    /** 当前可接待目标（stop 到点臂复检=check 后竞态面——客被接待/消失即 null 零动作）。 */
    @Nullable
    private LivingEntity currentTarget(ServerLevel level, EntityMaid maid) {
        // R2-fix T3 [4] 绑店单源（对齐 Neo :127）
        OrderMachineBlockEntity machine = OtcFaces.waiterPairedMachine(level, maid);
        if (machine == null) {
            return null;
        }
        return findGreetableGuest(level, maid, machine);
    }

    /**
     * 接待动作点：复刻 handleWalkInNpc 七步（D-3 桥面承载——建纸→F-8110 tag 后置→NBT 补丁+tagNpc→切队→插包）。
     * 返回=接待成败收口（T-D5 腿③——stop 到点臂据此释放认领，false=releaseClaim；
     * 掉落保底臂=true=接待事实已发生〔interacted/tagNpc/切队全落〕不释放——Neo 同形语义）。
     */
    private boolean greetNow(ServerLevel level, EntityMaid maid, LivingEntity guest) {
        if (!GreetBridge.awaitingGreet(guest)) {
            return false; // 触发源消失类（他女仆/玩家已接待或客亡）——零动作下窗重扫
        }
        // F-9243 绑店权威：先解析客身 otc_walkin_machine_pos: tag（spawn 无条件写入，
        // 本时点在 tagNpc/stripWalkInTags 之前=时序窗口安全）；无效回落女仆绑店配对机
        // （R2-fix T3 [4]——兜底写产纸三键禁邻店机，对齐 Neo :210）
        OrderMachineBlockEntity machine = GreetBridge.resolveGuestMachine(level, guest);
        if (machine == null) {
            machine = OtcFaces.waiterPairedMachine(level, maid);
        }
        if (machine == null) {
            warnThrottled(level, maid, "接待时配对机缺位（拆机竞态）");
            return false;
        }
        BlockPos machinePos = machine.getBlockPos();
        String customerName = guest.getCustomName() != null ? guest.getCustomName().getString() : "";
        if (customerName.isEmpty()) {
            // F-8110 同源：名面缺失拒接待（数据缺陷未 tag 可重推）——WARN 节流可见
            warnThrottled(level, maid, "客名面缺失拒接待（未 tag 可重推）");
            return false;
        }
        long spawnTick = GreetBridge.readSpawnTick(level, guest);
        int guestLevel = GreetBridge.readGuestLevel(guest);
        ItemStack order = GreetBridge.buildWalkInOrder(level, machinePos, guest,
                guestLevel, spawnTick, customerName);
        if (order.isEmpty()) {
            warnThrottled(level, maid, "建纸失败（OTC 产单空返——数据面未 tag 可重推）");
            return false;
        }
        // F-9244 插包预检（模拟插入 simulate=true——Collect 同形先例）：失败=不 tag 不
        // tagNpc 不掉落，客保持 otc_walkin 下窗重试
        IItemHandler inv = maid.getAvailableInv(false);
        if (!ItemHandlerHelper.insertItemStacked(inv, order.copy(), true).isEmpty()) {
            warnThrottled(level, maid, "建纸背包满（未 tag 可重推）");
            return false;
        }
        // F-8110：建纸成功时点才落迎宾幂等 tag（先 tag 后失败=客永不再被迎宾不可逆面）
        guest.addTag(GreetBridge.TAG_WALKIN_INTERACTED);
        // 纸 NBT 补 order_machine 三键+tagNpc（handleWalkInNpc 同序；D1=Forge 原生 NBT 载体）
        CompoundTag nbt = GreetBridge.bindAndNotify(level, order, machinePos, machine, guest);
        GreetBridge.switchToNormalTeam(level, guest);
        // 纸入背包（预检已在先——本臂=预检后并发残量防御深度，掉落保底守恒可见）
        ItemStack left = ItemHandlerHelper.insertItemStacked(inv, order, false);
        maid.swing(InteractionHand.OFF_HAND);
        if (!left.isEmpty()) {
            maid.spawnAtLocation(left);
            warnThrottled(level, maid, "建纸背包满（掉落保底——纸可拾取守恒）");
            LOGGER.info("[mrb] 接待建纸完成（纸掉落保底）：orderId={} guest={}",
                    nbt != null ? nbt.getString("OrderId") : "?", guest.getUUID());
            return true; // 接待事实已发生（interacted/tagNpc/切队全落）——不释放认领
        }
        // 实插成功=任务转二段（持纸相位下窗 check 分流走位落台 placePaperAtTarget 落纸）
        LOGGER.info("[mrb] 接待建纸入背包：orderId={} guest={}（二段落台=持纸相位 placePaperAtTarget）",
                nbt != null ? nbt.getString("OrderId") : "?", guest.getUUID());
        return true;
    }

    /**
     * 可接待客发现（V4.1 unreceivedWalkIns 同判三件套+最近优先）：打单机锚 OTC
     * findEmptyChair 口径圈扫（半径 24 水平圆+Y±8——F-9251 订正切比雪夫盒跨层误扫面；
     * 实体 AABB 扫=纯几何查询无越界面，Y 钳界省略=OTC 方块遍历钳界需求不适用）
     * LivingEntity 扫，谓词=GreetBridge.awaitingGreet 单源；店归属校验=客身
     * otc_walkin_machine_pos: 权威 tag 判本店锚机位（F-9243 同族——多店相邻防抢客）
     * ∧跨女仆认领过滤（F-9265——GreetBridge.claimedByOtherMaid 他女仆有效认领客不接，
     * 真机齐走病灶根治），取最近；命中即认领（GreetBridge.claimCustomer 发现即认领——
     * 幂等续认领刷新 TTL，check/start 两调用点经本方法单点收口）。
     */
    @Nullable
    private LivingEntity findGreetableGuest(ServerLevel level, EntityMaid maid,
            OrderMachineBlockEntity machine) {
        BlockPos machinePos = machine.getBlockPos();
        long now = level.getGameTime();
        AABB box = new AABB(machinePos.getX() - GUEST_SCAN_RADIUS,
                machinePos.getY() - GUEST_SCAN_Y_RANGE, machinePos.getZ() - GUEST_SCAN_RADIUS,
                machinePos.getX() + 1 + GUEST_SCAN_RADIUS,
                machinePos.getY() + 1 + GUEST_SCAN_Y_RANGE,
                machinePos.getZ() + 1 + GUEST_SCAN_RADIUS);
        LivingEntity best = null;
        double bestDist = Double.MAX_VALUE;
        for (LivingEntity npc : level.getEntitiesOfClass(LivingEntity.class, box)) {
            if (!npc.isAlive() || !GreetBridge.awaitingGreet(npc)) {
                continue;
            }
            if (GreetBridge.claimedByOtherMaid(npc, maid.getUUID(), now)) {
                continue; // F-9265 跨女仆认领——他女仆有效认领客不接（防复数侍者齐走）
            }
            // 店归属校验：spawn 必写 machine_pos tag（无条件实证），解析失败=世界异常态
            // 跳过保守正确（两店相邻 24 格内防抢邻店客）
            OrderMachineBlockEntity guestMachine = GreetBridge.resolveGuestMachine(level, npc);
            if (guestMachine == null || !guestMachine.getBlockPos().equals(machinePos)) {
                continue;
            }
            // OTC findEmptyChair 口径=水平圆判（半径 24 非盒角——切比雪夫盒角误扫面消解）
            double dx = npc.getX() - (machinePos.getX() + 0.5);
            double dz = npc.getZ() - (machinePos.getZ() + 0.5);
            if (dx * dx + dz * dz > (double) GUEST_SCAN_RADIUS * GUEST_SCAN_RADIUS) {
                continue;
            }
            double d = maid.blockPosition().distSqr(npc.blockPosition());
            if (d < bestDist) {
                bestDist = d;
                best = npc;
            }
        }
        if (best != null) {
            GreetBridge.claimCustomer(best, maid, now); // F-9265 发现即认领（幂等续认领）
        }
        return best;
    }

    /**
     * 落台目标发现（check/start/stop 三臂一致=R26 对称；W1 换段 2026-12-08 zone 读点
     * OtcFaces.waiterWorkZone——执照工作区单源，原 prepZone 语义位随自动圈废弃退役）：
     * 工作区首轮即返空槽操作台（优先级 1=入池捕获路①），循环毕回落首空夹（优先级 2=
     * 挂单夹第三去向 D-4）；null=双满（停摆 WARN 语义=「等待改道」承载）。执行面承接=
     * placePaperAtTarget 夹目标臂（R2-fix 主题 B 修后主路径可达）。
     */
    @Nullable
    private BlockPos findPaperDropTarget(ServerLevel level, EntityMaid maid) {
        AbstractZone zone = OtcFaces.waiterWorkZone(maid);
        if (zone == null) {
            return null;
        }
        BlockPos clipPos = null;
        for (BlockPos pos : zone) {
            if (!level.isLoaded(pos)) {
                continue;
            }
            if (level.getBlockEntity(pos) instanceof TakeoutBoxBlockEntity counter
                    && counter.getItems().get(0).isEmpty()) {
                return pos;
            }
            if (clipPos == null && level.getBlockEntity(pos) instanceof OrderClipBlockEntity clip
                    && clip.isEmpty()) {
                clipPos = pos;
            }
        }
        return clipPos;
    }

    /**
     * 二段落台动作点（F-9240 主改——D-3/D-4 薄调用形态：编排单源
     * {@link OrderTranslator#placePaperAtTarget}（夹目标臂 D-4 主路径+操作台臂+夹回落臂
     * 内聚，capture 路①/③各归其位），本壳只承载结果态观测（R26 按态分句——R2-fix 主题 B
     * 文案订正：必现主路径事件不再标「相位竞态」观测误导面）；判据面全走既有单源=R18。
     */
    private void placeCarriedPaper(ServerLevel level, EntityMaid maid, BlockPos targetPos) {
        CounterPlaceResult result = OrderTranslator.placePaperAtTarget(level, maid, targetPos);
        switch (result) {
            case SUCCESS -> LOGGER.info("[mrb] 接待落纸完成：target={}", targetPos.toShortString());
            case SLOT_OCCUPIED -> warnThrottled(level, maid, "纸专槽被占且店内无空夹（等待改道停摆）");
            case EXPIRED_HELD -> warnThrottled(level, maid, "持纸已过期（留包让路处置腿，零动作下窗）");
            case NOT_CARRYING -> warnThrottled(level, maid, "落纸相位竞态（NOT_CARRYING，零动作下窗重评）");
            case COUNTER_MISSING -> warnThrottled(level, maid, "落纸目标失效（拆机/替换——零动作下窗重评）");
            case CLIP_MISS -> warnThrottled(level, maid, "落夹拒绝（纸已落女仆脚下守恒，下窗重评）");
        }
    }

    /**
     * 五覆写异常守卫（F-9246 防复发规则：catch(Throwable)+logGuard 家族形态——Neo 线
     * 同构对拍；键族=「维度|behavior|UID|guard-face」与业务暂缓 warnThrottled 键面不同
     * 不合并=R26 分句；节流=同 WARN_INTERVAL_TICKS；跨女仆共享节流键=Neo 形态对齐）。
     */
    private static void logGuard(ServerLevel level, String face, Throwable t) {
        if (RuntimeState.get().shouldLog(level.dimension().location() + "|behavior|" + UID
                + "|guard-" + face, level.getGameTime(), WARN_INTERVAL_TICKS)) {
            LOGGER.error("[mrb] 接待守卫拦截：face={}", face, t);
        }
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
    private static void warnThrottled(ServerLevel level, EntityMaid maid, String cause) {
        if (RuntimeState.get().shouldLog(level.dimension().location() + "|behavior|" + UID
                + "|" + maid.getUUID() + "|" + cause, level.getGameTime(), WARN_INTERVAL_TICKS)) {
            LOGGER.warn("[mrb] 接待暂缓：cause={}（可见告警非静默回落）", cause);
        }
    }
}
