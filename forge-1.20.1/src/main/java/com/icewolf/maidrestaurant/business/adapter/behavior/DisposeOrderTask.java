package com.icewolf.maidrestaurant.business.adapter.behavior;

import cn.breezeth.ordertocook.block.entity.OrderMachineBlockEntity;
import cn.breezeth.ordertocook.block.entity.TakeoutBoxBlockEntity;
import cn.breezeth.ordertocook.util.DataCompat;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.google.common.collect.ImmutableMap;
import com.icewolf.maidrestaurant.business.adapter.block.OrderClipBlockEntity;
import com.icewolf.maidrestaurant.business.adapter.compat.kaleido.TrashCanBridge;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.OtcFaces;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.OrderTranslator;
import com.icewolf.maidrestaurant.business.domain.RuntimeState;
import com.mastermarisa.maid_restaurant.data.zone.AbstractZone;
import com.mastermarisa.maid_restaurant.init.ModEntities;
import com.mastermarisa.maid_restaurant.maid.behavior.base.MaidCheckRateTask;
import com.mastermarisa.maid_restaurant.utils.MemoryUtil;
import com.mastermarisa.maid_restaurant.utils.PosUtil;
import com.mastermarisa.maid_restaurant.maid.WaiterScheduler;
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
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 过期订单纸处置任务（wiki 0.5.4 机制 2 ⑭「过期纸处置腿」+wiki 0.5.8 结构树「过期纸处置任务
 * DisposeOrder 直迁：EXPIRED/心跳失联时抽打单机过期 OTC 纸→送森罗垃圾桶（配对纸自毁不经此腿）」
 * ——WP4' 勘误批落位；V4.1 fork8 回收链（OrderExpiryBridge 四源扫+无桶回退）与
 * V2DisposeOrderBehavior（寻最近桶+putItem+F-341 回塞对称+F-333 换单回存）双直迁裁形）。
 *
 * <p>处置面四源（施工实证定，授权在案如实申报）：①自包腿（持过期纸自查自清——「女仆自己管
 * 自己的包」fork8.1 语义；ChefTakeOrderTask 落纸过期臂让路的承接面=F-9147 stop-gap 兑现）；
 * ②打单机槽（机制主源——EXPIRED 纸常驻打单机，2026-11-29 用户实证勘误）；③在册操作台槽 0
 * （铃单/堂食过期死纸占专槽=「防死纸堆积卡槽」面）；④挂单夹（toFridge 纸过期面）。容器源裁除
 * （V4.1 fork8.1 SRC_CONTAINER 不迁——V5 合法纸面无容器通道，捕获三路+bll 改道只落台/夹/机）。
 * fork 补货卡（RestockCardBridge 卡面）不经本任务（fork 自产记账品=HeartbeatAuditor 终态臂直接销毁；WP10 机制 2 重构载体换形随迁）。</p>
 *
 * <p>施工定⑭三项（授权在案）：机器源=<b>zone 内配对机</b>（F-9199 nearestZonedPairedMachine
 * 店归属界定；T4 [4] 绑店过滤补齐=R1-fix 2026-12-03——机器源绑店过滤=侍者执照在册时
 * WaiterScheduler.getRestaurantKey uuid 收窄〔isOwnShopPairing 单源=锚机解析同判据〕、
 * 厨执照面无过滤现状保形〔getRestaurantKey null=无过滤两态语义〕；shortcut: zone 外打单机过期纸不处置〔纸留机可见，无停摆无丢失〕，
 * &lt;何时升级&gt;=施工定⑪ zone 多女仆并集/店归属语义落地批）；垃圾桶定位=<b>zone 内扫描</b>
 * （prepZone+storageZone 并查取最近，复用 findCounter 迭代+isLoaded 守卫形态；V4.1 半径缓存面不迁——33³ 级扫描已随 WP7-R1
 * F-9159 判 P3 反面先例禁复刻；shortcut: zone 外垃圾桶不发现，玩家把垃圾桶画进工作区即通，
 * &lt;何时升级&gt;=zone 语义扩展批并入全局缓存面）；无桶回退=<b>留原位</b>（不产腿不丢弃，节流
 * WARN——V4.1 fork8 语义直迁，「掉地上/留机器二选一」取留原位；<b>自包腿例外</b>=无桶降级
 * DROP 丢落女仆脚下可见回收（F-9196——「留原位」对背包源①=接单线停摆，源②③④维持留原位））；
 * 责任归属=<b>厨师+侍者双族
 * 专属任务</b>（TaskChefMixin/TaskWaiterMixin 同优先级 5 挂载——同优先级脑行为互斥单活，
 * V4.1 厨师侍者同权直迁）。</p>
 *
 * <p>形态=前置白拿基类 {@link MaidCheckRateTask} 子类（ChefTakeOrderTask 同构壳：check/start/
 * canStillUse/tick/stop+WALK_TARGET 三点记忆配对+F-9044 shouldLog 节流），实例态＝check→
 * start 同拍传递（probeLeg 瞬态——T2 批B-2/T5/F-9342 同面直迁，行为实例每女仆一份
 * 〔TaskChefMixin/TaskWaiterMixin createBrainTasks 每次新建〕，stop 尾与五覆写 catch 成对
 * 复位；stop 到点臂 deriveLeg 重推导+pos 同闸=跨时段合法保形）；阶段自推导判据不变：
 * 持过期纸=送桶腿，否则=取纸腿；两腿过渡经 stop→重检自然接续，CheckRate 60t 节拍内自愈。
 * 挂载=TaskChef/TaskWaiter {@code createBrainTasks} 注入（DS I-9）。
 * 失败可见=节流 WARN（无桶/背包满/丢桶失败），禁静默回落。五覆写 catch(Throwable)+
 * logGuard 守卫=F-9246 家族形（R2-fix 主题 D 扩面——宣称面=五覆写异常不冒泡至脑 tick，
 * 与钉面自限语 R21 纪律一致）。</p>
 *
 * <p>API 实证（0.5.2-1.20.1 / 1.3.6-forge1.20.1 / libs kaleidoscopecookery 1.5.1 javap）：
 * MaidCheckRateTask 两构造器+abstract getUID；ChefScheduler.getPrepZone/getStorageZone；
 * MemoryUtil.setWalkAndLookTargetMemories/setIfAbsent；PosUtil.distSqrHorizontal；
 * ModEntities.WALK_TARGET；OrderMachineBlockEntity.getItems（ImplementedInventory 面）；
 * TakeoutBoxBlockEntity 槽 0=OTC 纸专槽（宿主 RestockOrderProcessor/BellOrderReroute 同口径）；
 * OrderClipBlockEntity.takeOne/storeOne（F-9169/F-9167 契约）；TrashCanBlockEntity.putItem
 * （反射经 {@link TrashCanBridge}）；过期判据={@link OrderTranslator#isOtcPaperExpired}（R18
 * 单源）。实例态＝check→start 同拍传递（probeLeg 瞬态——T2 批B-2/F-9342，stop 尾与
 * 五覆写 catch 成对复位）。</p>
 */
public class DisposeOrderTask extends MaidCheckRateTask {

    public static final String UID = "MrbDisposeOrder";
    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/DisposeOrder");
    private static final long WARN_INTERVAL_TICKS = 200L;

    private final float movementSpeed;
    private final double closeEnoughDistSqr;

    /** check→start 同拍瞬态腿（T2 批B-2/T5/F-9342——照 WaiterPackTask probe 模板：check 推导成功时写，start 只消费；stop 尾与五覆写 catch 成对复位）。 */
    @Nullable
    private Leg probeLeg;

    public DisposeOrderTask(int maxInterval, float movementSpeed, double closeEnoughDist) {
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
            Leg leg = deriveLeg(level, maid);
            if (leg == null) {
                return false;
            }
            this.probeLeg = leg; // T2 批B-2/F-9342 瞬态腿记录（start 只消费）
            return true;
        } catch (Throwable t) {
            resetProbeState();
            logGuard(level, "check", t);
            return false; // 本拍不启动（F-9246 家族形——外部 API 异常冒泡至脑 tick=炸服面）
        }
    }

    @Override
    protected void start(ServerLevel level, EntityMaid maid, long gameTime) {
        try {
            Leg leg = this.probeLeg;
            if (leg == null) {
                return; // T2 批B-2/F-9342 check 同拍已核（Behavior.tryStart check 真后同次调用内紧接
                // start，中间零游戏状态变化——重推导零正确性价值）漂移瞬态臂零动作自愈
            }
            // T2 批B-1/T3/F-9340 持锁：fork 行为入口写 TARGET_POS（即时动作臂先持锁再动作；stop 尾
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
     * 记忆键配对面（ChefTakeOrderTask 同构三点=F-9137 锁锚分离纪律）：写=start 走位三写；
     * 读=canStillUse/walkTargetOf/stop 到点臂；清=stop 双清（vanilla 键+自定义锚键）；锁=入口
     * VALUE_ABSENT（WALK_TARGET 门族=ModEntities.WALK_TARGET 单键门——与接单任务同键=
     * 同优先级互斥的显式第二道闸；F-10 文书订正 @ 2026-12-03 对拍挂账批，原「自定义锚键」
     * 旧文与门实态不符）；持锁=TARGET_POS 写臂（T2 批B-1/F-9340 同面直迁——start 写、
     * stop 与双清并列释放，门键仍 WALK_TARGET 系本线口径=宿主差申报）。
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
        this.probeLeg = null; // T2 批B-2/F-9342 瞬态复位（stop 尾，照 Pack:235-252；stop 到点臂 deriveLeg 重推导=跨时段合法保形）
        // 记忆双清在 catch 外必达（状态配对纪律——Greet 先例同文）
        maid.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
        maid.getBrain().eraseMemory(ModEntities.WALK_TARGET.get());
        maid.getBrain().eraseMemory(ModEntities.TARGET_POS.get()); // T2 批B-1/F-9340 持锁释放（start 写 TARGET_POS→stop 释）
        maid.setDeltaMovement(Vec3.ZERO);
    }

    /**
     * 五覆写异常守卫（F-9246 防复发规则：catch(Throwable)+logGuard 家族形态——外部
     * machine.getItems/TrashCanBridge.putIntoTrashCan/ensureKaleido 等外部操作异常冒泡至
     * 女仆脑 tick=炸服面；键族=「维度|behavior|UID|guard-face」与业务暂缓 warnThrottled
     * 键面不同不合并=R26 分句；T2 批B-2/F-9342 后本类有 probeLeg 瞬态，五覆写 guard
     * catch 附带复位面（resetProbeState 成对=取 Pack 形）。
     */
    private static void logGuard(ServerLevel level, String face, Throwable t) {
        if (RuntimeState.get().shouldLog(level.dimension().location() + "|behavior|" + UID
                + "|guard-" + face, level.getGameTime(), WARN_INTERVAL_TICKS)) {
            LOGGER.error("[mrb] 处置守卫拦截：face={}", face, t);
        }
    }

    /** 瞬态腿复位（状态配对：写=check 推导成功臂，复位=stop 尾+五覆写 guard catch 成对——T2 批B-2/F-9342 照 WaiterPackTask.resetLegState 模板）。 */
    private void resetProbeState() {
        this.probeLeg = null;
    }

    // ============ 腿推导（无状态阶段机——世界态自推导，禁实例字段）============

    /** 腿种（PUT=持过期纸送桶；DROP=无桶降级丢脚下〔F-9196〕；其余=按源取纸入包）。 */
    private enum Step {
        PUT, DROP, MACHINE, COUNTER, CLIP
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
     * 腿推导单源（check/start/stop 三消费面共用）：持过期纸→PUT（zone 内桶）或无桶降级 DROP
     * （丢脚下=F-9196 自包腿逃生门）；否则打单机槽→zone 操作台槽 0→挂单夹（处置面优先序=
     * 机制主源在先）；全空=null（零动作）。源②③④工作面存在而垃圾桶不可达=null+无桶节流
     * WARN（施工定⑭回退=留原位）。
     */
    @Nullable
    private Leg deriveLeg(ServerLevel level, EntityMaid maid) {
        if (carryingExpiredPaper(maid, level)) {
            BlockPos can = findTrashCan(level, maid);
            if (can == null) {
                // 无桶逃生门（F-9196）：源①的「留原位」=背包即停摆（回退语义只对源②③④成立）——
                // 降级=丢女仆脚下可见回收（旧 stop-gap 语义恢复）
                return new Leg(Step.DROP, maid.blockPosition(), null, 0, null, null);
            }
            return new Leg(Step.PUT, can, null, 0, null, null);
        }
        // W1 换段 2026-12-08：zone 读点=执照工作区单区单源（原 prep/storage 双语义位随自动圈
        // 废弃退役——C-2 单区化同面；nearestZonedPairedMachine 等值折叠=同区扫一遍执行面）
        AbstractZone licenseZone = OtcFaces.waiterWorkZone(maid);
        OrderMachineBlockEntity machine = OtcFaces.nearestZonedPairedMachine(level, maid.blockPosition(),
                licenseZone, licenseZone,
                WaiterScheduler.getRestaurantKey(maid));
        if (machine != null) {
            List<ItemStack> items = machine.getItems();
            for (int i = 0; i < items.size(); i++) {
                if (isExpiredOtcPaper(items.get(i), level)) {
                    BlockPos can = findTrashCan(level, maid);
                    if (can == null) {
                        warnNoCan(level, maid, machine.getBlockPos());
                        return null;
                    }
                    return new Leg(Step.MACHINE, machine.getBlockPos(), machine, i, null, null);
                }
            }
        }
        ZonedPaper zoned = findZonedExpiredPaper(level, maid);
        if (zoned.counter() != null) {
            BlockPos can = findTrashCan(level, maid);
            if (can == null) {
                warnNoCan(level, maid, zoned.counterPos());
                return null;
            }
            return new Leg(Step.COUNTER, zoned.counterPos(), null, 0, zoned.counter(), null);
        }
        if (zoned.clip() != null) {
            BlockPos can = findTrashCan(level, maid);
            if (can == null) {
                warnNoCan(level, maid, zoned.clipPos());
                return null;
            }
            return new Leg(Step.CLIP, zoned.clipPos(), null, 0, null, zoned.clip());
        }
        return null;
    }

    // ============ 动作面（先验后扣——竞态重验过期再取，F-210 同族纪律）============

    /** 动作分发（act 前必经 deriveLeg 同拍重验=先验后扣）。 */
    private void act(ServerLevel level, EntityMaid maid, Leg leg) {
        if (com.icewolf.maidrestaurant.business.adapter.config.GlobalConfig.verboseLog()
                && RuntimeState.get().shouldLog(level.dimension().location() + "|behavior|" + UID
                        + "|leg|" + leg.step(), level.getGameTime(), 200L)) {
            LOGGER.info("[mrb][v] 处置腿动作：step={} pos={}", leg.step(), leg.pos().toShortString());
        }
        switch (leg.step()) {
            case PUT -> putCarriedIntoTrashCan(level, maid, leg.pos());
            case DROP -> dropCarriedExpiredPaper(level, maid);
            case MACHINE -> takeFromMachine(level, maid, leg.machine(), leg.slot());
            case COUNTER -> takeFromCounter(level, maid, leg.counter());
            case CLIP -> takeFromClip(level, maid, leg.clip());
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
        warnThrottled(level, maid, "丢桶失败（纸已回包，塞不下弹桶边）");
    }

    /** 自包腿无桶降级动作（F-9196）：抽包内过期纸→丢女仆脚下（旧 stop-gap 语义恢复=可见回收）。
     *  纸空=竞态零动作面（CheckRate 60t 内纸离包→让路自解→接单线自愈）。 */
    private void dropCarriedExpiredPaper(ServerLevel level, EntityMaid maid) {
        ItemStack paper = extractExpiredCarriedPaper(maid, level);
        if (paper.isEmpty()) {
            return; // 竞态（纸已消失）——零动作面
        }
        Block.popResource(level, maid.blockPosition(), paper);
        warnThrottled(level, maid, "工作区无森罗垃圾桶，过期纸已掉落女仆脚下待玩家回收（可见降级）");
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
            warnThrottled(level, maid, "女仆背包放不下过期订单纸，纸留打单机");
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
            warnThrottled(level, maid, "女仆背包放不下过期订单纸，纸留操作台");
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
            if (!clip.storeOne(stack)) {
                Block.popResource(level, clip.getBlockPos(), stack);
            }
            warnThrottled(level, maid, "女仆背包放不下过期订单纸，纸留挂单夹");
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
     * 垃圾桶发现（施工定⑭=zone 内扫描）：prepZone+storageZone 并查取最近；识别=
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
        // W1 换段 2026-12-08：zone 读点=执照工作区单区（原 prep/storage 双区等值折叠扫描随
        // 自动圈废弃退役——双区本就同圈=storage 臂恒死码，删除优于保留）
        AbstractZone zone = OtcFaces.waiterWorkZone(maid);
        if (zone != null) {
            for (BlockPos pos : zone) {
                if (!level.isLoaded(pos)) {
                    continue;
                }
                if (TrashCanBridge.isTrashCan(level, pos)
                        && pos.distSqr(maid.blockPosition()) < bestDist) {
                    best = pos;
                    bestDist = pos.distSqr(maid.blockPosition());
                }
            }
        }
        return best;
    }

    /** zone 过期纸发现（操作台槽 0/挂单夹 first-hit；isLoaded 守卫=findCounter 同构；W1 换段
     * 2026-12-08 zone 读点=执照工作区单区——原 prep/storage 双区等值折叠随自动圈废弃退役，
     * 双区本就同圈=storage 补扫臂恒死码）。 */
    private static ZonedPaper findZonedExpiredPaper(ServerLevel level, EntityMaid maid) {
        ZonedPaper acc = new ZonedPaper(null, null, null, null);
        AbstractZone zone = OtcFaces.waiterWorkZone(maid);
        if (zone != null) {
            acc = scanZoneInto(level, zone, acc);
        }
        return acc;
    }

    /** 单 zone 扫描（槽 0 过期纸或夹上过期纸 first-hit——命中即短路不再推进）。 */
    private static ZonedPaper scanZoneInto(ServerLevel level, AbstractZone zone, ZonedPaper acc) {
        for (BlockPos pos : zone) {
            if (!level.isLoaded(pos)) {
                continue;
            }
            if (level.getBlockEntity(pos) instanceof TakeoutBoxBlockEntity counter
                    && isExpiredOtcPaper(counter.getItems().get(0), level)) {
                return new ZonedPaper(counter, pos, acc.clip(), acc.clipPos());
            }
            if (level.getBlockEntity(pos) instanceof OrderClipBlockEntity clip
                    && !clip.isEmpty() && isExpiredOtcPaper(clip.content(), level)) {
                return new ZonedPaper(acc.counter(), acc.counterPos(), clip, pos);
            }
        }
        return acc;
    }

    /** 过期纸判据（R18 单源委托——OrderTranslator.isOtcPaperExpired，OTC 原生 NBT 读面）。
     *  非 OrderItem=false——外卖袋/保鲜类带 ExpiryTick 物品不认（F-9195 类型闸）。 */
    private static boolean isExpiredOtcPaper(@Nullable ItemStack stack, ServerLevel level) {
        return OrderTranslator.isOtcOrderPaper(stack)
                && OrderTranslator.isOtcPaperExpired(DataCompat.copy(stack), level.getGameTime());
    }

    /** 纸面幂等键读取（日志自证面）。 */
    private static String orderIdOf(ItemStack stack) {
        CompoundTag tag = DataCompat.copy(stack);
        return tag != null ? tag.getString("OrderId") : "?";
    }

    /** 无桶节流 WARN（施工定⑭回退=留原位可见；键族=维度|behavior|UID|女仆|cause，F-9044 同构）。 */
    private static void warnNoCan(ServerLevel level, EntityMaid maid, BlockPos sourcePos) {
        warnThrottled(level, maid, "发现过期订单纸但工作区内无森罗垃圾桶，放置垃圾桶后自动回收（留原位）：src="
                + sourcePos.toShortString());
    }

    /** 行为告警节流闸（F-9044 三句式单源收编——RuntimeState.shouldLog，禁自造静态时间戳）。 */
    private static void warnThrottled(ServerLevel level, EntityMaid maid, String cause) {
        if (RuntimeState.get().shouldLog(level.dimension().location() + "|behavior|" + UID
                + "|" + maid.getUUID() + "|" + cause, level.getGameTime(), WARN_INTERVAL_TICKS)) {
            LOGGER.warn("[mrb] 过期纸处置暂缓：cause={}（可见告警，下窗重试非静默回落）", cause);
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
