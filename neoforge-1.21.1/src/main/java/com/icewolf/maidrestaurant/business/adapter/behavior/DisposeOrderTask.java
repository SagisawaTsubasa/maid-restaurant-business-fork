package com.icewolf.maidrestaurant.business.adapter.behavior;

import cn.breezeth.ordertocook.block.entity.OrderMachineBlockEntity;
import cn.breezeth.ordertocook.block.entity.TakeoutBoxBlockEntity;
import cn.breezeth.ordertocook.util.DataCompat;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.google.common.collect.ImmutableMap;
import com.icewolf.maidrestaurant.business.adapter.block.OrderClipBlockEntity;
import com.icewolf.maidrestaurant.business.adapter.compat.kaleido.TrashCanBridge;
import com.icewolf.maidrestaurant.business.adapter.config.GlobalConfig;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.OtcFaces;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.OrderTranslator;
import com.mastermarisa.maid_restaurant.data.zone.AbstractZone;
import com.mastermarisa.maid_restaurant.init.ModEntities;
import com.mastermarisa.maid_restaurant.maid.behavior.base.MaidCheckRateTask;
import com.mastermarisa.maid_restaurant.utils.MemoryUtil;
import com.mastermarisa.maid_restaurant.utils.PosUtil;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.behavior.BlockPosTracker;
import net.minecraft.world.entity.ai.behavior.PositionTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 过期订单纸处置任务（wiki 0.5.4 机制 2 ⑭「过期纸处置腿」+wiki 0.5.8 结构树「过期纸处置任务
 * DisposeOrder 直迁：EXPIRED/心跳失联时抽打单机过期 OTC 纸→送森罗垃圾桶（配对纸自毁不经此腿）」
 * ——WP4' 勘误批 Neo 线回植；设计源=Forge 线 b8d45ee 同名类；V4.1 fork8 回收链（OrderExpiryBridge
 * 四源扫+无桶回退）与 V2DisposeOrderBehavior（寻最近桶+putItem+F-341 回塞对称+F-333 换单回存）
 * 双直迁裁形）。
 *
 * <p>处置面四源（施工实证定，授权在案如实申报）：①自包腿（持过期纸自查自清——「女仆自己管
 * 自己的包」fork8.1 语义）；②打单机槽（机制主源——EXPIRED 纸常驻打单机，2026-11-29 用户实证
 * 勘误）；③在册操作台槽 0（铃单/堂食过期死纸占专槽=「防死纸堆积卡槽」面）；④挂单夹（toFridge
 * 纸过期面）。容器源裁除（V4.1 fork8.1 SRC_CONTAINER 不迁——V5 合法纸面无容器通道，捕获三路
 * +bll 改道只落台/夹/机）。fork 补货卡（B 方案承载面）不经本任务（fork 自产记账品=HeartbeatAuditor
 * 终态臂直接销毁）。stop-gap 取代注记：Neo 线开工时 grep 实证零 stop-gap 残留（无 ChefTakeOrderTask
 * /无过期纸出包掉落臂/无 shortcut 声明位——Forge 线 F-9147 stop-gap 系其线先行面，本类即该
 * 声明的正式承接），本批=纯新增非取代。</p>
 *
 * <p>施工定⑭三项（授权在案，Neo 同语义）：垃圾桶定位=<b>执照工作区内扫描</b>（
 * OtcFaces.waiterWorkZone 单区单源——工作区批 C-2/C-3，本类注下方 :67 段 C-2 换源说明
 * 与此句的矛盾即此消除；沿革=prepZone+storageZone 并查取最近随工作区批退役，复用
 * findCounter 迭代+isLoaded 守卫形态；V4.1 半径缓存面不迁——33³ 级扫描已随
 * WP7-R1 F-9159 判 P3 反面先例禁复刻；shortcut: zone 外垃圾桶不发现，玩家把垃圾桶画进工作区
 * 即通，&lt;何时升级&gt;=zone 语义扩展批并入全局缓存面）；无桶回退=<b>取纸腿去桶闸</b>（F-8296
 * 逃生——施工定⑭「留原位（不产腿不丢弃）」半边修订，主会话三裁批准在案〔Forge F-9196 DROP
 * 先例、Neo 背包优先形态，对拍差异申报〕：过期纸从生产槽迁入女仆背包暂存（桶随后出现→PUT 腿
 * 自然送达），背包满=popResource 落地释放槽位+无桶 DROP 腿落地清包〔R2-fix T-B/F-9229——
 * 清除出口不以桶在场为唯一前提，先例=dropDeadBellBag/F-8296 落地家族〕（OrderItem 6000t 自消+
 * 买家退款由托管到期扫描兜底）；PUT 腿仍保桶闸）；责任归属=<b>厨师+侍者双族专属任务</b>（TaskChefMixin/TaskWaiterMixin
 * 同优先级 5 挂载——同优先级脑行为互斥单活，V4.1 厨师侍者同权直迁）〔F-8306 声明订正：侍者半面
 * zone/寻桶依赖厨师执照（ChefScheduler.getPrepZone/getStorageZone 先验 chef license——
 * getChefLicense :34-38 源头行，无执照=EMPTY→getStorageZone :53-55/getPrepZone :64-66
 * license.isEmpty() 直判 null——0.5.2 反编译完整口径，F-8308 验真备注），纯侍者=机器源取纸
 * +自包暂存有效、counter/clip 源与送桶惰性——挂账 WP9 批；055 适配批 A-4 已闭环=licenseZone
 * 换源（侍者执照 zones NBT 优先+厨师执照借用链回退，ZoneStorage.get :15-23 实证）+侍者执照
 * IZoneHolder mixin 注入（WaiterLicenseItemZoneMixin），纯侍者划区/寻桶面闭合；
 * 工作区批 C-2 再换源=OtcFaces.waiterWorkZone 单区单源（侍者执照 WORK 段优先〔0.5.5-W1
 * 换段原 PREP〕/无侍者执照=
 * 厨师快照读点，跨执照借用回退删——「无回退，没区不干活」B 类拍板+C-1 写读闭环）〕。</p>
 *
 * <p>形态=前置白拿基类 {@link MaidCheckRateTask} 子类（check/start/canStillUse/tick/stop 同构壳
 * +WALK_TARGET 三点记忆配对+F-9044 shouldLog 节流），实例态＝check→start 同拍传递
 * （probeLeg 瞬态——T5/F-9342，stop 尾与五覆写 catch 成对复位；stop 到点臂 deriveLeg
 * 重推导+pos 同闸=跨时段合法保形）；阶段自推导判据不变：
 * 持过期纸=送桶腿，否则=取纸腿；两腿过渡经 stop→重检自然接续，CheckRate 60t 节拍内自愈。
 * 挂载=TaskChef/TaskWaiter {@code createBrainTasks} 注入（DS I-9；TaskChefMixin 本批新建——
 * Neo 线此前无厨师差事注入面，宿主 0.5.2-1.21.1 TaskChef.createBrainTasks 反编译 :46-55
 * Lists.newArrayList 可变 List 实证）。护栏=五覆写 catch(Throwable)+logGuard（Neo 线行为类
 * T1/R3fix 既定纪律，WaiterPackTask 同构——T5/F-9342 后本类有 probeLeg 瞬态，护栏
 * catch 附带复位面（resetProbeState 成对））。
 * 失败可见=节流 WARN（无桶/背包满/丢桶失败/类型漂移疑似），禁静默回落。</p>
 *
 * <p>Neo 1.21.1 API 适配（0.5.2-1.21.1 javap 归档 WP4-prime/javap/mr052-neo.txt+vanilla 1.21.1
 * decompile）：锁键=上游行为全家同款 {@code ModEntities.TARGET_POS} VALUE_ABSENT（Forge 设计
 * 锁 WALK_TARGET 系其线 ChefTakeOrderTask 同键口径；0.5.2-1.21.1 上游 chef/waiter 六行为与
 * WaiterPackTask 全部锁 TARGET_POS——同键=同优先级互斥的显式第二道闸，本线同键即此
 * （T3/F-9340 start 持锁写 TARGET_POS、stop 释放——宣称与码面归一））；走位
 * 写读=MemoryUtil.setWalkAndLookTargetMemories（vanilla WALK_TARGET+ModEntities.WALK_TARGET
 * 双写，0.5.2 反编译 MemoryUtil:14-17）/setIfAbsent（:34）；读回=ModEntities.WALK_TARGET
 * 记忆 PositionTracker.currentBlockPosition（vanilla 1.21.1 PositionTracker.java 实证）；
 * MaidCheckRateTask(Map,int,int) 构造器+abstract getUID（javap）；ChefScheduler.getPrepZone/
 * getStorageZone（javap）；AbstractZone implements Iterable&lt;BlockPos&gt;（javap）；
 * PosUtil.distSqrHorizontal(EntityMaid,BlockPos)（javap）；TrashCanBlockEntity.putItem
 * （反射经 {@link TrashCanBridge}，kaleido 1.6.0-neo javap=历史实证，当前接线 1.7.0）；过期判据=
 * {@link OrderTranslator#isOtcPaperExpired(ItemStack, long)} 栈面版（R18 单源+F-8295
 * 类型闸两级=OTC 订单纸四源识别——带 ExpiryTick 非纸物〔铃单外卖袋〕不入处置链）。
 * 实例态＝check→start 同拍传递（probeLeg 瞬态——T5/F-9342，stop 尾与五覆写 catch 成对复位）。
 */
public class DisposeOrderTask extends MaidCheckRateTask {

    public static final String UID = "MrbDisposeOrder";
    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/DisposeOrder");
    private static final long WARN_INTERVAL_TICKS = 200L;

    private final float movementSpeed;
    private final double closeEnoughDistSqr;

    /** check→start 同拍瞬态腿（T5/F-9342——照 WaiterPackTask probe 模板：check 推导成功时写，start 只消费；stop 尾与五覆写 catch 成对复位）。 */
    @Nullable
    private Leg probeLeg;

    public DisposeOrderTask(int maxInterval, float movementSpeed, double closeEnoughDist) {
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
            Leg leg = deriveLeg(level, maid);
            if (leg == null) {
                return false;
            }
            this.probeLeg = leg; // T5/F-9342 瞬态腿记录（start 只消费）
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
            Leg leg = this.probeLeg;
            if (leg == null) {
                return; // T5/F-9342 check 同拍已核（Behavior.tryStart check 真后同次调用内紧接
                // start，中间零游戏状态变化——重推导零正确性价值）漂移瞬态臂零动作自愈
            }
            // T3/F-9340 持锁：fork 行为入口写 TARGET_POS（即时动作臂先持锁再动作；stop 尾
            // 与 WALK_TARGET 双清并列释放）
            maid.getBrain().setMemory(ModEntities.TARGET_POS.get(), new BlockPosTracker(leg.pos()));
            if (isCloseEnough(maid, leg.pos())) {
                act(level, maid, leg);
            } else {
                MemoryUtil.setWalkAndLookTargetMemories(maid, leg.pos(), leg.pos(),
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
     * 记忆键配对面（三点=F-9137 锁锚分离纪律）：写=start 走位三写（vanilla WALK_TARGET+
     * 自定义锚键——MemoryUtil.setWalkAndLookTargetMemories 双写）；读=canStillUse/walkTargetOf/
     * stop 到点臂；清=stop 双清（vanilla 键+自定义锚键）；锁=入口 VALUE_ABSENT（TARGET_POS——
     * 上游行为全家同键=同优先级互斥的显式第二道闸，Neo 1.21.1 口径；T3/F-9340 start 持、stop 释）。
     */
    @Override
    protected void stop(ServerLevel level, EntityMaid maid, long gameTime) {
        try {
            BlockPos target = walkTargetOf(maid);
            if (target != null && isCloseEnough(maid, target)) {
                Leg leg = deriveLeg(level, maid);
                if (leg != null && leg.pos().equals(target)) {
                    act(level, maid, leg);
                }
            }
        } catch (Throwable t) {
            resetProbeState();
            logGuard(level, "stop", t);
        }
        this.probeLeg = null; // T5/F-9342 瞬态复位（stop 尾，照 Pack:235-252；stop 到点臂 deriveLeg 重推导=跨时段合法保形）
        maid.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
        maid.getBrain().eraseMemory(ModEntities.WALK_TARGET.get());
        maid.getBrain().eraseMemory(ModEntities.TARGET_POS.get()); // T3/F-9340 持锁释放（start 写 TARGET_POS→stop 释）
        maid.setDeltaMovement(Vec3.ZERO);
    }

    // ============ 单点护栏（Neo 线行为类 T1/R3fix 纪律——WaiterPackTask 同构；无字段态纯日志）============

    /** 护栏日志（键与文案按消费面分句 R26——face=五覆写名；禁静默吞）。 */
    private void logGuard(ServerLevel level, String face, Throwable t) {
        String key = level.dimension().location() + "|behavior|" + UID + "|guard-" + face;
        if (com.icewolf.maidrestaurant.business.domain.RuntimeState.get()
                .shouldLog(key, level.getGameTime(), WARN_INTERVAL_TICKS)) {
            LOGGER.error("[mrb] DisposeOrderTask {} 面异常拦截（行为终止）", face, t);
        }
    }

    /** 瞬态腿复位（状态配对：写=check 推导成功臂，复位=stop 尾+五覆写 guard catch 成对——T5/F-9342 照 WaiterPackTask.resetLegState 模板）。 */
    private void resetProbeState() {
        this.probeLeg = null;
    }

    // ============ 腿推导（无状态阶段机——世界态自推导，禁实例字段）============

    /** 腿种（PUT=持过期纸送桶；DROP=无桶持过期纸落地清包〔R2-fix T-B/F-9229——先例=dropDeadBellBag/F-8296 落地家族〕；其余=按源取纸入包）。 */
    private enum Step {
        PUT, MACHINE, COUNTER, CLIP, DROP
    }

    /** 腿三元（动作点坐标+源引用；machine/counter/clip 按 step 任一在用）。 */
    private record Leg(Step step, BlockPos pos, @Nullable OrderMachineBlockEntity machine,
                       int slot, @Nullable TakeoutBoxBlockEntity counter,
                       @Nullable OrderClipBlockEntity clip) {
    }

    /** zone 面扫结果（操作台/挂单夹各一 expired 纸槽位；first-hit=Chef findCounter 同口径）。 */
    private record ZonedPaper(@Nullable TakeoutBoxBlockEntity counter, @Nullable BlockPos counterPos,
                              @Nullable OrderClipBlockEntity clip, @Nullable BlockPos clipPos) {
    }

    /**
     * 腿推导单源（check/start/stop 三消费面共用）：持过期纸→PUT（桶在即 PUT=优先序最高；
     * 无桶=warnNoCan 告警+DROP 落地清包腿〔R2-fix T-B/F-9229——先例=dropDeadBellBag/
     * F-8296 落地家族；F-9217 语义保持：阻断性为零仅一拍延迟，下轮 take 腿照常推导〕）；
     * 否则打单机槽→zone 操作台槽 0→挂单夹（处置面优先序=机制主源在先；take 腿无桶闸=
     * F-8296：过期纸迁背包暂存/背包满落地，槽位释放不依赖桶在）；全空=null（零动作）。
     */
    @Nullable
    private Leg deriveLeg(ServerLevel level, EntityMaid maid) {
        if (carryingExpiredPaper(maid, level)) {
            BlockPos can = findTrashCan(level, maid);
            if (can != null) {
                return new Leg(Step.PUT, can, null, 0, null, null);
            }
            // 无桶=告警+DROP 清包腿（R2-fix T-B/F-9229——F-9217 未覆盖的对称路径：PUT 是唯一
            // 无前提清包臂而它以桶在场为前提，死纸驻留使接单线让路臂永久停摆）；DROP 动作在
            // act 执行（deriveLeg 保持纯推导——类契约「世界态自推导」+先验后扣纪律）；落地可
            // 捡回/6000t 自消+托管退款承接，桶出现后 PUT 腿自动恢复（下窗 deriveLeg 重推导）
            warnNoCan(level, maid, maid.blockPosition());
            return new Leg(Step.DROP, maid.blockPosition(), null, 0, null, null);
        }
        // F-8296：take 腿（MACHINE/COUNTER/CLIP）去桶闸——原三段 can-gate（寻桶失败=null 不产腿）
        // =死纸锁生产槽病灶除根；桶只定 PUT 腿优先序（can!=null 即 PUT；无桶=DROP 清包〔R2-fix
        // T-B/F-9229〕下轮 take 腿照常推导，warnNoCan 全文件仅剩此一处调用）
        OrderMachineBlockEntity machine = OtcFaces.nearestPairedMachine(level, maid.blockPosition());
        if (machine != null) {
            List<ItemStack> items = machine.getItems();
            for (int i = 0; i < items.size(); i++) {
                if (isExpiredOtcPaper(items.get(i), level)) {
                    return new Leg(Step.MACHINE, machine.getBlockPos(), machine, i, null, null);
                } else if (OrderTranslator.isOtcTypeDriftSuspect(items.get(i))) {
                    warnThrottled(level, maid, "type-drift",
                            "打单机槽纸形栈非 OTC 纸类（疑似 OTC 换版类型面漂移，处置判据已跳过）：machine="
                                    + machine.getBlockPos().toShortString() + " slot=" + i);
                }
            }
        }
        ZonedPaper zoned = findZonedExpiredPaper(level, maid);
        if (zoned.counter() != null) {
            return new Leg(Step.COUNTER, zoned.counterPos(), null, 0, zoned.counter(), null);
        }
        if (zoned.clip() != null) {
            return new Leg(Step.CLIP, zoned.clipPos(), null, 0, null, zoned.clip());
        }
        return null;
    }

    // ============ 动作面（先验后扣——竞态重验过期再取，F-210 同族纪律）============

    /** 动作分发（act 前必经 deriveLeg 同拍重验=先验后扣）。 */
    private void act(ServerLevel level, EntityMaid maid, Leg leg) {
        mrbVerbose(level, maid, "act-" + leg.step().name(),
                "处置腿动作：step={} pos={}", leg.step(), leg.pos().toShortString());
        switch (leg.step()) {
            case PUT -> putCarriedIntoTrashCan(level, maid, leg.pos());
            case MACHINE -> takeFromMachine(level, maid, leg.machine(), leg.slot());
            case COUNTER -> takeFromCounter(level, maid, leg.counter());
            case CLIP -> takeFromClip(level, maid, leg.clip());
            case DROP -> dropExpiredCarriedPaper(level, maid);
        }
    }

    /** 自包腿动作：抽包内过期纸→丢桶（putItem）；失败=回塞不吞余量（F-341 对称，弹回桶边）。 */
    private void putCarriedIntoTrashCan(ServerLevel level, EntityMaid maid, BlockPos canPos) {
        ItemStack paper = extractExpiredCarriedPaper(maid, level);
        if (paper.isEmpty()) {
            return; // 竞态（纸已消失）——零动作面
        }
        if (TrashCanBridge.putIntoTrashCan(level, canPos, paper)) {
            LOGGER.info("[mrb] 过期订单纸已送森罗垃圾桶：orderId={} can={}",
                    orderIdOf(paper), canPos.toShortString());
            return;
        }
        IItemHandler inv = maid.getAvailableInv(false);
        ItemStack rem = ItemHandlerHelper.insertItemStacked(inv, paper, false);
        if (!rem.isEmpty()) {
            Block.popResource(level, canPos, rem);
        }
        warnThrottled(level, maid, "put-failed", "丢桶失败（纸已回包，塞不下弹桶边）");
    }

    /** 打单机槽腿动作：重验过期→入包→清槽（接单取纸同构形态；失败纸留机）。 */
    private void takeFromMachine(ServerLevel level, EntityMaid maid, OrderMachineBlockEntity machine,
                                 int slot) {
        ItemStack paper = machine.getItems().get(slot);
        if (!isExpiredOtcPaper(paper, level)) {
            return; // 竞态（他任务先取/纸已变）——重扫面下轮再认领
        }
        IItemHandler inv = maid.getAvailableInv(false);
        ItemStack carried = ItemHandlerHelper.insertItemStacked(inv, paper.copy(), false);
        if (!carried.isEmpty()) {
            // F-8296 逃生：背包放不下=槽位仍须释放——纸落地未销毁（可捡回；OrderItem 6000t 自消，
            // 买家退款由托管到期扫描承接）。shortcut: 本臂按 OrderItem stacksTo(1)（OTC 1.3.6
            // ModItems:73）无部分插入面；OTC 若改堆叠数，copy-then-clear 须改「先取后清」对称形，
            // <何时升级>=OTC 升版批。
            Block.popResource(level, machine.getBlockPos(), paper);
            machine.getItems().set(slot, ItemStack.EMPTY);
            machine.setChanged();
            warnThrottled(level, maid, "inv-full", "女仆背包放不下过期订单纸，纸落地未销毁（未送桶，可捡回）");
            return;
        }
        machine.getItems().set(slot, ItemStack.EMPTY);
        machine.setChanged();
        LOGGER.info("[mrb] 处置任务抽打单机过期纸：orderId={} machine={}",
                orderIdOf(paper), machine.getBlockPos().toShortString());
    }

    /**
     * 操作台腿动作：槽 0 重验过期→入包→清槽（死纸占专槽解卡）。纸被抽走后其配对纸若仍在
     * 核心槽=由 HeartbeatAuditor 心跳对账（订单消失→终态收尾）接手——处置/对账两链自闭合。
     */
    private void takeFromCounter(ServerLevel level, EntityMaid maid, TakeoutBoxBlockEntity counter) {
        ItemStack paper = counter.getItems().get(0);
        if (!isExpiredOtcPaper(paper, level)) {
            return; // 竞态——零动作面
        }
        IItemHandler inv = maid.getAvailableInv(false);
        ItemStack carried = ItemHandlerHelper.insertItemStacked(inv, paper.copy(), false);
        if (!carried.isEmpty()) {
            // F-8296 逃生（同 takeFromMachine 形态：OrderItem stacksTo(1) 无部分插入面）——纸落地未销毁可捡回
            Block.popResource(level, counter.getBlockPos(), paper);
            counter.getItems().set(0, ItemStack.EMPTY);
            counter.setChanged();
            warnThrottled(level, maid, "inv-full", "女仆背包放不下过期订单纸，纸落地未销毁（未送桶，可捡回）");
            return;
        }
        counter.getItems().set(0, ItemStack.EMPTY);
        counter.setChanged();
        LOGGER.info("[mrb] 处置任务抽操作台过期纸：orderId={} counter={}",
                orderIdOf(paper), counter.getBlockPos().toShortString());
    }

    /** 挂单夹腿动作：takeOne→非过期回存原夹（F-333 换单回存，禁静默蒸发）→过期入包。 */
    private void takeFromClip(ServerLevel level, EntityMaid maid, OrderClipBlockEntity clip) {
        ItemStack stack = clip.takeOne();
        if (stack.isEmpty()) {
            return; // 竞态（夹空）——零动作面
        }
        if (!isExpiredOtcPaper(stack, level)) {
            if (!clip.storeOne(stack)) {
                Block.popResource(level, clip.getBlockPos(), stack);
            }
            return;
        }
        IItemHandler inv = maid.getAvailableInv(false);
        ItemStack carried = ItemHandlerHelper.insertItemStacked(inv, stack, false);
        if (!carried.isEmpty()) {
            // F-8296 逃生：storeOne 回存=死纸占夹——落地释放（守恒：stack 已 takeOne 出夹，落地即世界侧）
            Block.popResource(level, clip.getBlockPos(), stack);
            warnThrottled(level, maid, "inv-full", "女仆背包放不下过期订单纸，纸落地未销毁（未送桶，可捡回）");
            return;
        }
        LOGGER.info("[mrb] 处置任务抽挂单夹过期纸：orderId={} clip={}",
                orderIdOf(stack), clip.getBlockPos().toShortString());
    }

    // ============ 发现面（zone 单源迭代+isLoaded 守卫，findCounter 同构）============

    /** 持过期纸判定（自包腿触发面——第一张过期 OrderItem 即真，与 extract 单张口径一致）。 */
    private static boolean carryingExpiredPaper(EntityMaid maid, ServerLevel level) {
        IItemHandler inv = maid.getAvailableInv(false);
        for (int i = 0; i < inv.getSlots(); i++) {
            ItemStack stack = inv.getStackInSlot(i);
            if (isExpiredOtcPaper(stack, level)) {
                return true;
            }
        }
        return false;
    }

    /** 抽包内第一张过期纸（自包腿动作面——单张口径）。 */
    private static ItemStack extractExpiredCarriedPaper(EntityMaid maid, ServerLevel level) {
        IItemHandler inv = maid.getAvailableInv(false);
        for (int i = 0; i < inv.getSlots(); i++) {
            ItemStack stack = inv.getStackInSlot(i);
            if (isExpiredOtcPaper(stack, level)) {
                return inv.extractItem(i, stack.getCount(), false);
            }
        }
        return ItemStack.EMPTY;
    }

    /**
     * 无桶落地清包腿动作（R2-fix T-B/F-9229——dropDeadBellBag 镜像形；落地可捡回/
     * OrderItem 6000t 自消+买家退款由托管到期扫描承接=与 F-8296 落地同一守恒家族；DROP 只
     * 清死纸新鲜纸不动）。
     */
    private void dropExpiredCarriedPaper(ServerLevel level, EntityMaid maid) {
        ItemStack paper = extractExpiredCarriedPaper(maid, level);
        if (paper.isEmpty()) {
            return; // 竞态（纸已消失/已被他腿清出）——零动作面
        }
        Block.popResource(level, maid.blockPosition(), paper);
        warnThrottled(level, maid, "expired-paper-drop", "无桶工作区过期订单纸落地清出（可捡回/6000t 自消+托管退款承接，接单线不因死纸停摆）：orderId=" + orderIdOf(paper));
    }

    /**
     * 垃圾桶发现（施工定⑭=zone 内扫描；工作区批 C-2 单区化=执照工作区单源
     * {@link OtcFaces#waiterWorkZone}——PREP+STORAGE 并查双区随 C-1 单源退役，老档
     * STORAGE 段区不迁移重画即得=计划书 5b 风险区既认）：识别=
     * {@link TrashCanBridge#isTrashCan(BlockEntity)} 反射谓词（零类型引用）。zone 全无桶=null
     * （调用方无桶回退臂）。
     */
    @Nullable
    private static BlockPos findTrashCan(ServerLevel level, EntityMaid maid) {
        if (!TrashCanBridge.ensureKaleido()) {
            return null; // 森罗缺席（一次性 WARN 已在桥内响）——链禁用面
        }
        BlockPos best = null;
        double bestDist = Double.MAX_VALUE;
        AbstractZone zone = OtcFaces.waiterWorkZone(maid);
        if (zone != null) {
            for (BlockPos pos : zone) {
                if (TrashCanBridge.isTrashCan(level, pos)
                        && pos.distSqr(maid.blockPosition()) < bestDist) {
                    best = pos;
                    bestDist = pos.distSqr(maid.blockPosition());
                }
            }
        }
        return best;
    }

    /** zone 过期纸发现（操作台槽 0/挂单夹 first-hit；isLoaded 守卫=findCounter 同构；
     * 工作区批 C-2 单区化=执照工作区单源）。 */
    private static ZonedPaper findZonedExpiredPaper(ServerLevel level, EntityMaid maid) {
        ZonedPaper acc = new ZonedPaper(null, null, null, null);
        AbstractZone zone = OtcFaces.waiterWorkZone(maid);
        if (zone != null) {
            acc = scanZoneInto(level, maid, zone, acc);
        }
        return acc;
    }

    /** 单 zone 扫描（槽 0 过期纸或夹上过期纸 first-hit——命中即短路不再推进；maid=type-drift
     * 观测锚告警键成员，F-8309/R3-T3）。 */
    private static ZonedPaper scanZoneInto(ServerLevel level, EntityMaid maid, AbstractZone zone,
                                           ZonedPaper acc) {
        for (BlockPos pos : zone) {
            if (!level.isLoaded(pos)) {
                continue;
            }
            if (level.getBlockEntity(pos) instanceof TakeoutBoxBlockEntity counter
                    && isExpiredOtcPaper(counter.getItems().get(0), level)) {
                return new ZonedPaper(counter, pos, acc.clip(), acc.clipPos());
            } else if (level.getBlockEntity(pos) instanceof TakeoutBoxBlockEntity driftBox
                    && OrderTranslator.isOtcTypeDriftSuspect(driftBox.getItems().get(0))) {
                warnThrottled(level, maid, "type-drift",
                        "操作台槽 0 纸形栈非 OTC 纸类（疑似 OTC 换版类型面漂移，处置判据已跳过）：counter="
                                + pos.toShortString() + " 槽 0");
            }
            if (level.getBlockEntity(pos) instanceof OrderClipBlockEntity clip
                    && !clip.isEmpty() && isExpiredOtcPaper(clip.content(), level)) {
                return new ZonedPaper(acc.counter(), acc.counterPos(), clip, pos);
            } else if (level.getBlockEntity(pos) instanceof OrderClipBlockEntity driftClip
                    && OrderTranslator.isOtcTypeDriftSuspect(driftClip.content())) {
                // F-8311 随批清偿（WP9-fix）：夹面漂移观测对称腿——写闸（storeOne/isOrderItem）
                // 只拦新写入，loadAdditional parseOptional 按注册名重建=换版旧纸以新类型实例
                // 复活绕过写闸；过期腿被类型闸滤掉后夹内漂移纸零观测零处置=补此腿（同键
                // type-drift 节流；只观测不产腿——处置判据 isExpiredOtcPaper 仍滤非过期面）
                warnThrottled(level, maid, "type-drift",
                        "挂单夹纸形栈非 OTC 纸类（疑似 OTC 换版类型面漂移，处置判据已跳过）：clip=" + pos.toShortString());
            }
        }
        return acc;
    }

    /** 过期纸判据（R18 单源委托——OrderTranslator.isOtcPaperExpired 栈面版，F-8295 类型闸+时点两级）。 */
    private static boolean isExpiredOtcPaper(@Nullable ItemStack stack, ServerLevel level) {
        return OrderTranslator.isOtcPaperExpired(stack, level.getGameTime());
    }

    /** 纸面幂等键读取（日志自证面）。 */
    private static String orderIdOf(ItemStack stack) {
        CompoundTag tag = DataCompat.copy(stack);
        return tag != null ? tag.getString("OrderId") : "?";
    }

    /** 无桶节流 WARN（R26 按消费点分句：森罗缺席=链禁用面、有森罗无桶=补桶面；键文分离 F-8302——动点 src 只进 detail）。 */
    private static void warnNoCan(ServerLevel level, EntityMaid maid, BlockPos sourcePos) {
        String src = "src=" + sourcePos.toShortString();
        if (!TrashCanBridge.ensureKaleido()) {
            warnThrottled(level, maid, "no-kaleido",
                    "森罗未安装，过期纸处置链禁用（过期纸落地清出——可捡回/自消+托管退款承接，新鲜纸与桶路径不受影响）；安装森罗或手动清理：" + src);
            return;
        }
        if (OtcFaces.waiterWorkZone(maid) == null) {
            warnThrottled(level, maid, "no-zone",
                    "该女仆执照工作区未画（侍者执照 WORK 段〔0.5.5-W1 换段，原 PREP〕/厨师执照佩戴快照均无——手持执照开屏画区，画一次全店生效）——送桶腿扫描面为空，放置垃圾桶不生效"
                            + "（过期纸落地清出——可捡回/自消+托管退款承接，新鲜纸与桶路径不受影响）：" + src);
            return;
        }
        warnThrottled(level, maid, "no-can",
                "发现过期订单纸但工作区内无森罗垃圾桶，放置垃圾桶后自动回收（过期纸落地清出——可捡回/自消+托管退款承接，新鲜纸与桶路径不受影响）：" + src);
    }

    /** 行为告警节流闸（F-9044 三句式单源收编+F-8302 键文分离——键族=dim|behavior|UID|maidUUID|causeKey
     * 稳定字面量，动点坐标只进 detail〔F-7988 稳定键纪律〕；RuntimeState.shouldLog 禁自造静态时间戳）。 */
    private static void warnThrottled(ServerLevel level, EntityMaid maid, String causeKey, String detail) {
        String key = level.dimension().location() + "|behavior|" + UID
                + "|" + maid.getUUID() + "|" + causeKey;
        if (com.icewolf.maidrestaurant.business.domain.RuntimeState.get()
                .shouldLog(key, level.getGameTime(), WARN_INTERVAL_TICKS)) {
            LOGGER.warn("[mrb] 过期纸处置暂缓：{}（可见告警，下窗重试非静默回落）", detail);
        }
    }

    /** verbose 档观测行（清单 verbose 面——GlobalConfig.verboseLog 门+600t 节流；键族与 warnThrottled 同构）。 */
    private static void mrbVerbose(ServerLevel level, EntityMaid maid, String causeKey, String format, Object... args) {
        if (!GlobalConfig.verboseLog()) {
            return;
        }
        String key = level.dimension().location() + "|behavior|" + UID + "|v|" + maid.getUUID() + "|" + causeKey;
        if (com.icewolf.maidrestaurant.business.domain.RuntimeState.get()
                .shouldLog(key, level.getGameTime(), 600L)) {
            LOGGER.info("[mrb] [verbose] " + format, args);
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
}
