package com.icewolf.maidrestaurant.business.adapter.compat.otc;

import cn.breezeth.ordertocook.block.entity.OrderMachineBlockEntity;
import cn.breezeth.ordertocook.block.entity.TakeoutBoxBlockEntity;
import cn.breezeth.ordertocook.item.OrderItem;
import com.icewolf.maidrestaurant.business.adapter.block.OrderClipBlockEntity;
import cn.breezeth.ordertocook.util.DataCompat;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.icewolf.maidrestaurant.business.adapter.config.GlobalConfig;
import com.icewolf.maidrestaurant.business.adapter.ledger.LedgerEventRouter;
import com.icewolf.maidrestaurant.business.adapter.registry.ModAttachments;
import com.icewolf.maidrestaurant.business.domain.RuntimeState;
import com.icewolf.maidrestaurant.business.domain.ledger.ShopLedger;
import com.mastermarisa.maid_restaurant.blockentity.RestaurantCoreBlockEntity;
import com.mastermarisa.maid_restaurant.core.storage.MaidStorageRegistry;
import com.mastermarisa.maid_restaurant.data.zone.AbstractZone;
import com.mastermarisa.maid_restaurant.utils.ItemData;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 翻译器（机制 2 重构=补货卡驱动 B 方案，计划书 §3c 2026-12-02 用户裁——WP10 落位重写：
 * 「翻译=OTC 纸入执行位→构造前置原生补货卡（RestockOrderItem）入核心槽」，槽处理全
 * 前置白拿=RestockOrderProcessor.INSTANCE；退役前形态=构造 ForkOrderPaper 配对纸，随
 * ForkOrderProcessor 入队段一并退役）。本类承载捕获/撤卡两锚 + OTC 纸判据单源族。
 *
 * <p><b>捕获三路</b>（时点=订单纸进入执行位之时——用户裁，B 方案不变）：①女仆放纸=
 * 接单行为任务放纸成功后直呼 {@link #captureAtCounter}；②玩家放纸=GUI setItem→BE
 * setChanged→LedgerEventRouter 入口 1 钩判在册操作台槽 0 带单纸→同口直呼；③挂单夹=
 * {@link #captureAtClip}（OrderClipBlockEntity.storeOne 直呼）。夹→台搬运按子单幂等
 * 不重建（只刷执行位坐标；工作区批 C-4 起夹→台=「重新做配对单」两段转换——幂等臂
 * 让位，见 {@link #transferClipToCounter}；R1-fix T1 1b 起撤卡判据与捕获同链=先撤同父
 * 卡再重建恒同机）。<b>C-4 分段填区</b>（用户拍板 2026-12-04「挂单夹单填备货区+转台
 * 执行重新做配对单」；R1-fix T1 1a 容器化——夹卡区面=「工作区∩可备货容器点集」≤128
 * 截断告警：来源两步解析=绑店侍者 {@link OtcFaces#findBoundWaiter}→执照工作区
 * {@link OtcFaces#waiterWorkZone}，宿主 collect 同判据 {@link MaidStorageRegistry#tryGetAt}
 * 预过滤=非容器位不占卡面点集——无侍者/无区/空集=捕获拒绝臂节流 WARN 纸留夹，
 * reinjectionAudit 重投巡检自愈〔24 格外夹自此可重投〕）；台卡区面=该机账本操作台点集
 * （现状保形）。
 * 捕获执行面见 {@link #captureExec}：立牌桥查指南
 * （{@link OtcBoardBridge#findGuideForDish}）→逐菜建卡（多菜拆卡，子单号派生见
 * {@link OtcRestockCards} 类注）→核心槽入卡（OTC 先行让位）。</p>
 *
 * <p><b>撤卡锚</b>（机制 2 生命周期联动，「打包/装盘完成=先毁 fork 侧再走 OTC 销毁」）：
 * {@link #withdrawForEvent} 挂 PACKED（Router 主锚直调）；COMPLETED/EXPIRED 撤卡随动作
 * 单源=applyOrderAction→Router 两臂内联 {@link #withdrawForMachine}——OTC 原生时序天然
 * 满足先毁 fork 侧（PACKED emit 在清纸槽前，TakeoutBoxBlockEntity.java:182→:185 实证）；
 * 撤卡=核心槽内 {@link OtcRestockCards#TAG_PARENT} 同父单号 fork 卡全摘+逐卡子单号双 Bus
 * cancel 在途（幂等：卡不在=零动作）。配对解除/拆机清理链=机制 1（触发源=配对职迁移与
 * BE 销毁点；拆核心防掉落=RestaurantCoreDropMixin 保护态）。</p>
 */
public final class OrderTranslator {

    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/OrderTranslator");

    private static final long WARN_INTERVAL_TICKS = 1200L;

    private OrderTranslator() {
    }

    // ============ 捕获三路（①③=公开动作点，②=入口 1 钩判调）============

    /** 操作台捕获（路①女仆放纸直呼=路②玩家放纸钩判共用单源）：读操作台槽 0 OTC 纸→建卡
     * （fromClip=false→区面=该机账本操作台点集——工作区批 C-4 前后语义不变）。 */
    public static boolean captureAtCounter(ServerLevel level, BlockPos counterPos) {
        return captureExec(level, level.getBlockEntity(counterPos) instanceof TakeoutBoxBlockEntity counter
                ? counter.getItems().get(0) : ItemStack.EMPTY, counterPos.asLong(), false);
    }

    /**
     * 挂单夹捕获（路③；OrderClipBlockEntity.storeOne 直呼——纸=夹上 OTC 纸栈）。
     * 工作区批 C-4：fromClip=true→captureExec 夹分支（区面=执照工作区∩可备货容器点集
     * ——解析在 captureExec 内 resolveCore 拿到机后进行=与纸面机字段同链防多店错配）。
     */
    public static boolean captureAtClip(ServerLevel level, ItemStack otcPaper, BlockPos clipPos) {
        return captureExec(level, otcPaper, clipPos.asLong(), true);
    }

    /**
     * OTC 订单纸类型判据单源（R18 配对判据单源——判断书-WP7-R1 T3/F-9166：写口判据与
     * 捕获判据双源漂移消解；消费者=本类 captureExec+HeartbeatAuditor matchesOrderId
     * +OrderClipBlock.isOrderItem（写口类型闸）+viewHandler.isItemValid 经委托收紧
     * +本类持纸四方法〔carrying/extract/peek/count〕委托+ChefTakeOrderTask 挑纸两闸
     * （R2-fix T-R2-C/F-9253 收编——start 挑纸复检闸与 pickTarget 扫描闸内联判型副本
     * 直换单源））。
     * @Nullable 契约=F-8295 null 安全（原 stack.isEmpty() 对 null 形参 NPE——审查报告指认属实）。
     */
    public static boolean isOtcOrderPaper(@Nullable ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.getItem() instanceof OrderItem;
    }

    /**
     * OTC 订单纸过期判据单源（WP4' 勘误批——R18 键面家族，isOtcOrderPaper 配对谓词；
     * 本体自 Forge 线 ChefTakeOrderTask.isExpired 逐字迁入，生产消费方=本类栈面版
     * isOtcPaperExpired(ItemStack,long)（F-8295：类型闸已并入栈面谓词——本 NBT primitive
     * 生产直呼归零，仅栈面版组合调用；栈面版消费方=DisposeOrderTask 处置任务 8 点
     * +HeartbeatAuditor 心跳对账 2 点+matchesOrderId 类型闸）：纸面
     * {@code ExpiryTick <= now}=到时（OTC OrderItem.inventoryTick 到期臂同判，TAG_LONG
     * 精确判型）。
     *
     * <p>勘误注记（wiki 0.5.4 机制 2，2026-11-29 用户实证）：OTC 过期=标记 EXPIRED 不消失——
     * 纸面 {@code ExpiryExpiredNotified} 为 OTC 持有者通知闩（仅玩家背包 inventoryTick 置位，
     * 打单机/操作台纸槽不跑该 tick=机器侧恒时间到时面），本判据=全位置一致判据。</p>
     */
    public static boolean isOtcPaperExpired(@Nullable CompoundTag nbt, long now) {
        return nbt != null && nbt.contains("ExpiryTick", CompoundTag.TAG_LONG)
                && nbt.getLong("ExpiryTick") <= now;
    }

    /**
     * OTC 订单纸过期判据·栈面版（F-8295 类型闸上收判据源头单点——R18：物品类型判据与
     * NBT 时点判据合流单谓词，消费方零逐点补闸自动受益）：{@link #isOtcOrderPaper}
     * 类型闸+NBT 时点两级——带 ExpiryTick 的非纸物（铃单外卖袋带 ExpiryTick+OrderId）
     * 不再可冒充订单纸过闸。非纸物品/null=null-safe false。
     */
    public static boolean isOtcPaperExpired(@Nullable ItemStack stack, long now) {
        return isOtcOrderPaper(stack) && isOtcPaperExpired(DataCompat.copy(stack), now);
    }

    /**
     * OTC 纸形错型嫌疑（F-8309 漂移观测腿——非闸，只供观测锚；「带订单纸 NBT 形但非 OTC
     * 纸类」=疑似 OTC 换版类型面漂移）。组合 {@link #isOtcOrderPaper} 单源——钉OTC-TYPE
     * 三计数构造性不破：本谓词零新增类型字面判据、零同名签名（钉锚约束见 SelfCheckV5Wp7）。
     * 消费方=DisposeOrderTask deriveLeg 机槽扫+scanZoneInto 槽 0、HeartbeatAuditor
     * auditCore GONE 臂（R21 声明面）。背包面不消费（袋=合法载体防误报）。
     */
    public static boolean isOtcTypeDriftSuspect(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty() || isOtcOrderPaper(stack)) {
            return false;
        }
        CompoundTag nbt = DataCompat.copy(stack);
        return nbt != null && nbt.contains("ExpiryTick", CompoundTag.TAG_LONG)
                && !nbt.getString("OrderId").isEmpty();
    }

    // ============ OTC 纸面机址盖章单源（T-D2——真机debug修复批 [3]/[4 主臂]+同族两内联收编）============

    /**
     * 纸面机址三键盖章单源（T-D2 2026-12-03——R18 键面单源收编三写点：女仆接单取纸
     * ChefTakeOrderTask.start、铃单产单 BellOrderRedirect、迎宾产单 GreetBridge.greet）。
     * 三键序照原生接单槽 onTake（OrderMachineScreenHandler.java:171-175 实证同键同序
     * id→pos_long→dimension；:192 DataCompat.set 先落盘=盖章先于一切消费）。fork 直改机槽
     * /直插产单不经 GUI=纸面缺三键→ACCEPTED/COMPLETED machineId=0 链路失效（客位入账/
     * 完单收益/店面进度）+截断网关不可路由回退原发钱进假人（SettlementGateway.machineByNbt
     * 第一闸+resolveCore 定位链首选臂同键面消费）。machine=null 臂（GreetBridge 客位兜底
     * 锚且 BE 非机）只盖 pos_long/dimension 两键（id 无源——原内联同语义保形）。
     */
    public static CompoundTag stampOtcMachineFields(ServerLevel level,
            @Nullable OrderMachineBlockEntity machine, BlockPos machinePos, CompoundTag nbt) {
        if (machine != null) {
            nbt.putInt("order_machine.id", machine.ensureMachineId(level));
        }
        nbt.putLong("order_machine.pos_long", machinePos.asLong());
        nbt.putString("order_machine.dimension", level.dimension().location().toString());
        return nbt;
    }

    // ============ 落台序单源（R1-fix T1/F-9242 迎宾腿第二段收口——ChefTakeOrderTask/WaiterGreetTask 两消费侧）============

    /**
     * 落台核心收口状态（T1/F-9242——两消费侧按状态各自 warnThrottled/INFO 分句 R26；
     * NOT_CARRYING=持纸判定后竞态截胡，零动作自愈面）。
     */
    public enum CounterPlaceResult {
        /** 操作台缺位（BE 非操作台/漂移）。 */
        COUNTER_MISSING,
        /** 纸专槽 0 被占（不覆盖塞纸）。 */
        SLOT_OCCUPIED,
        /** 持过期纸（纸留包交 DisposeOrder 回收——禁落台禁掉地）。 */
        EXPIRED_HELD,
        /** 包内已无订单纸（竞态截胡——静默零动作自愈）。 */
        NOT_CARRYING,
        /** 落台成功（槽 0 已置纸+captureAtCounter 已行+setChanged 已落）。 */
        SUCCESS
    }

    /**
     * 落台核心单源（T1/F-9242——ChefTakeOrderTask.placePaper 契约序整段迁入 static：
     * 台缺/槽 0 占/过期三闸→取自包纸→set(0,paper)→entryGuard("maid-counter-capture")
     * captureAtCounter→setChanged。entryGuard 键共用=F-9200 既有防双计面键面单源保持；
     * WARN/INFO 分句归两消费侧（R26）；行为等价申报=Chef 两调用点（start/stop 到点臂）
     * 改调共享核心零语义变化（过期闸从 NBT 版换栈面版——peek 载体恒 OTC 纸=类型闸恒真
     * 等价）。第三去向「夹挂单夹」=D-4 接线（真机清偿批——{@link #placePaperAtClip}
     * 迎宾臂②台满回落臂；厨师线落台不接夹=域语义〔接单落台=入池前置，forge R1 判断书
     * §九-1 同裁〕；打单机=纯生产订单不收纸=用户域规则，本核心落位面仅操作台〔instanceof
     * TakeoutBoxBlockEntity 结构自证〕）。
     */
    public static CounterPlaceResult placePaperAtCounter(ServerLevel level, EntityMaid maid,
            BlockPos counterPos) {
        if (!(level.getBlockEntity(counterPos) instanceof TakeoutBoxBlockEntity counter)) {
            return CounterPlaceResult.COUNTER_MISSING;
        }
        if (!counter.getItems().get(0).isEmpty()) {
            return CounterPlaceResult.SLOT_OCCUPIED;
        }
        ItemStack carried = peekCarriedPaper(maid);
        if (isOtcPaperExpired(carried, level.getGameTime())) {
            // 过期纸处置腿（F-9147 stop-gap 兑现——DisposeOrder 落地批 WP4'）：纸留背包交
            // DisposeOrderTask 自包腿回收，禁落台禁掉地；接单/迎宾入口已让路（check 持过期纸拒启）
            return CounterPlaceResult.EXPIRED_HELD;
        }
        ItemStack paper = extractCarriedPaper(maid);
        if (paper.isEmpty()) {
            return CounterPlaceResult.NOT_CARRYING;
        }
        counter.getItems().set(0, paper);
        LedgerEventRouter.entryGuard("maid-counter-capture", level, counterPos.asLong(),
                () -> captureAtCounter(level, counterPos));
        counter.setChanged();
        return CounterPlaceResult.SUCCESS;
    }

    /**
     * 挂单夹落纸单源（D-4 第三去向——wiki :559 三去向补全，真机清偿批步骤 4）：夹缺/夹
     * 满=false（发现面已核空位——竞态臂）；过期纸=false 留包交 DisposeOrder（
     * placePaperAtCounter 同口径）；序=提取先于存入（storeOne 失败=纸回包守恒 R13——
     * 同拍回插无损耗窗，回插残量=背包满 popResource 落脚边可见）；storeOne 自带
     * captureAtClip 捕获路③（OrderClipBlockEntity 契约②③⑤=true 面——未配对店存入照行、
     * 坏纸 WARN 留痕为既有知情边界 F-8282 残余）。
     */
    public static boolean placePaperAtClip(ServerLevel level, EntityMaid maid, BlockPos clipPos) {
        if (!(level.getBlockEntity(clipPos) instanceof OrderClipBlockEntity clip) || !clip.isEmpty()) {
            return false;
        }
        ItemStack carried = peekCarriedPaper(maid);
        if (isOtcPaperExpired(carried, level.getGameTime())) {
            return false; // 过期纸留包交 DisposeOrder 处置（落台同口径，禁落夹禁掉地）
        }
        ItemStack paper = extractCarriedPaper(maid);
        if (paper.isEmpty()) {
            return false; // 竞态截胡——零动作
        }
        if (clip.storeOne(paper)) {
            LOGGER.info("[mrb] 迎宾落夹：clip={}", clipPos.toShortString());
            return true;
        }
        // 契约①④失败（夹满竞态/捕获链异常）——纸回包守恒（R13）
        IItemHandler inv = maid.getAvailableInv(false);
        ItemStack left = ItemHandlerHelper.insertItemStacked(inv, paper, false);
        if (!left.isEmpty()) {
            Block.popResource(level, maid.blockPosition(), left);
            warnThrottled(level, clipPos.asLong(), "clip-refund-drop",
                    "落夹失败且回包失败（背包满掉落脚边——待玩家捡拾）：clip={}", clipPos.toShortString());
        }
        return false;
    }

    // ============ 夹→台直传单源（055批B B-1 夹→台搬运腿回植）============

    /**
     * 夹→台转移收口状态（055批B B-1——消费侧按状态各自 warnThrottled/INFO 分句 R26；
     * CLIP_EMPTY=夹面纸被截胡竞态，零动作自愈面〔placePaperAtCounter NOT_CARRYING
     * 同口径〕）。
     */
    public enum ClipTransferResult {
        /** 挂单夹缺位/漂移，或夹面已非订单纸（发现面后竞态）。 */
        CLIP_MISSING,
        /** 夹内纸已被截胡（takeOne 空臂竞态——零动作自愈面）。 */
        CLIP_EMPTY,
        /** 操作台缺位（BE 非操作台/漂移）。 */
        COUNTER_MISSING,
        /** 纸专槽 0 被占（不覆盖塞纸；takeOne 后竞态臂=回滚原夹）。 */
        SLOT_OCCUPIED,
        /** 夹面纸已过期（留夹交 DisposeOrder 回收——禁落台禁掉地，placePaperAtCounter 口径）。 */
        EXPIRED_HELD,
        /** 转移成功（槽 0 已置纸+同父备货区卡已撤+captureAtCounter 重建 COUNTERTOP 区卡+setChanged 已落——工作区批 C-4「重新做配对单」两段转换）。 */
        SUCCESS
    }

    /**
     * 夹→台直传单源（055批B B-1 夹→台搬运腿回植——ChefTakeOrderTask 到点臂消费）：
     * 蓝本=0.3.12.3 tag {@code v2/V2FetchOrderBehavior} SRC_CLIP 原子转移段（夹→台不落
     * 背包+放台失败回滚原夹；V4.1 冻结树 6b26e71 OrderFetchBridge javadoc 同语义互证——
     * 「厨师只寻路到空闲操作台，到达交互时直接把挂单夹上的订单传送到操作台槽 0（夹→台，
     * 不经过背包、不落地）；放台失败则回滚到原夹」）。序=台缺/槽 0 占/夹缺/过期四闸→
     * takeOne→槽 0 占复检（竞态臂=storeOne 回滚原夹，回滚失败 popResource 落夹位=蓝本
     * 逐字）→set(0,paper)→工作区批 C-4 撤同父备货区卡（R1-fix T1 1b 撤卡判据与捕获同链：
     * resolveCore(level,paper,counterPos) 取机=「重新做配对单」拍板语义在多店近邻场景
     * 成立〔先撤同父卡、后 captureAtCounter 重建恒同机；纸面机字段缺失时两腿同样落
     * nearestPairedMachine(execPos) 兜底；resolved==null=跳过撤卡，此时捕获臂同样不重建
     * =两腿同失败面，resolveCore 内 debug 观测既有——旧 nearestPairedMachine(clipPos)
     * 夹位近邻判据退役——钉COREPOS wingCoreOf 恰 2 计数不破=本腿不直写 wingCoreOf 行〕）
     * →entryGuard("maid-counter-capture") captureAtCounter（F-9200
     * 键面单源——captureExec 幂等臂让位=同父卡已撤不命中→COUNTERTOP 区重建）→
     * setChanged。夹单不 emit ACCEPTED 不刷顾客（0.3.12.3
     * OrderFetchBridge javadoc「挂单夹上的 walk-in 订单顾客在接待阶段已存在，不再生成」
     * +WaiterGreetTask 落台臂②同口径）；夹面纸不补 T-D2 三键章（greet 产单
     * GreetBridge.greet 盖章/玩家 GUI 取纸原生 onTake 盖章=夹面纸恒带机址键，接单 start
     * 补章面只覆盖 fork 直改机槽形态）。
     */
    public static ClipTransferResult transferClipToCounter(ServerLevel level, BlockPos clipPos,
            BlockPos counterPos) {
        if (!(level.getBlockEntity(counterPos) instanceof TakeoutBoxBlockEntity counter)) {
            return ClipTransferResult.COUNTER_MISSING;
        }
        if (!counter.getItems().get(0).isEmpty()) {
            return ClipTransferResult.SLOT_OCCUPIED;
        }
        if (!(level.getBlockEntity(clipPos) instanceof OrderClipBlockEntity clip) || clip.isEmpty()) {
            return ClipTransferResult.CLIP_MISSING;
        }
        ItemStack peek = clip.content();
        if (!isOtcOrderPaper(peek)) {
            return ClipTransferResult.CLIP_MISSING;
        }
        if (isOtcPaperExpired(peek, level.getGameTime())) {
            return ClipTransferResult.EXPIRED_HELD;
        }
        ItemStack paper = clip.takeOne();
        if (paper.isEmpty()) {
            return ClipTransferResult.CLIP_EMPTY;
        }
        if (!counter.getItems().get(0).isEmpty()) {
            // 竞态臂：放台失败回滚原夹（蓝本逐字——storeOne 失败 popResource 落夹位可见）
            if (!clip.storeOne(paper)) {
                Block.popResource(level, clipPos, paper);
            }
            return ClipTransferResult.SLOT_OCCUPIED;
        }
        counter.getItems().set(0, paper);
        // 工作区批 C-4：夹→台=重新做配对单（用户拍板两段转换语义）——先撤同父备货区卡
        // （withdrawForMachine 幂等：卡不在=零动作）。R1-fix T1 1b 撤卡判据与捕获同链：
        // resolveCore(paper,counterPos) 取机=与后续 captureAtCounter→captureExec 定位链
        // 恒同机（多店近邻防撤卡错机——旧 nearestPairedMachine(clipPos) 夹位近邻判据退役，
        // 纸面机字段缺失时两腿同样落 nearestPairedMachine(execPos) 兜底）；resolved==null
        // =跳过撤卡，此时捕获臂同样不重建=两腿同失败面（resolveCore 内 debug 观测既有）。
        // 钉COREPOS wingCoreOf 恰 2 计数不破=本腿不直写 wingCoreOf 行。
        CoreResolve resolved = resolveCore(level, paper, counterPos.asLong());
        if (resolved != null) {
            CompoundTag withdrawTag = DataCompat.copy(paper);
            withdrawForMachine(level, resolved.machine(),
                    withdrawTag != null ? withdrawTag.getString("OrderId") : "");
        }
        LedgerEventRouter.entryGuard("maid-counter-capture", level, counterPos.asLong(),
                () -> captureAtCounter(level, counterPos));
        counter.setChanged();
        return ClipTransferResult.SUCCESS;
    }

    /** 持纸判定单源（T1/F-9242 收编——ChefTakeOrderTask 迁入；判据=isOtcOrderPaper 判据单源 R18，「OrderItem instanceof」第三处复制消解）。 */
    public static boolean carryingOrderPaper(EntityMaid maid) {
        IItemHandler inv = maid.getAvailableInv(false);
        for (int i = 0; i < inv.getSlots(); i++) {
            if (isOtcOrderPaper(inv.getStackInSlot(i))) {
                return true;
            }
        }
        return false;
    }

    /**
     * 持纸基数单源（R2-fix T-R2-B/F-9252——greetNow 差值观测判据载体；与持纸三方法
     * 同族同形：同一 inv 源、同一 isOtcOrderPaper 委托。逐槽计数不累 stack.getCount()
     * ——订单纸恒带唯一 OrderId NBT 互不同栈（OTC OrderGenerator :54 allocateOrderId
     * 实证），每槽至多一纸）。
     */
    public static int countCarriedOrderPapers(EntityMaid maid) {
        IItemHandler inv = maid.getAvailableInv(false);
        int n = 0;
        for (int i = 0; i < inv.getSlots(); i++) {
            if (isOtcOrderPaper(inv.getStackInSlot(i))) {
                n++;
            }
        }
        return n;
    }

    /** 取自包订单纸单源（T1/F-9242 收编——ChefTakeOrderTask 迁入；首张纸整栈取出）。 */
    public static ItemStack extractCarriedPaper(EntityMaid maid) {
        IItemHandler inv = maid.getAvailableInv(false);
        for (int i = 0; i < inv.getSlots(); i++) {
            ItemStack stack = inv.getStackInSlot(i);
            if (isOtcOrderPaper(stack)) {
                return inv.extractItem(i, stack.getCount(), false);
            }
        }
        return ItemStack.EMPTY;
    }

    /** 持纸窥视单源（T1/F-9242 收编——ChefTakeOrderTask 迁入；首张纸只读不取，落台前过期复检/orderId 日志用）。 */
    public static ItemStack peekCarriedPaper(EntityMaid maid) {
        IItemHandler inv = maid.getAvailableInv(false);
        for (int i = 0; i < inv.getSlots(); i++) {
            ItemStack stack = inv.getStackInSlot(i);
            if (isOtcOrderPaper(stack)) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    /**
     * 持过期纸判据单源（R1-fix T4/[4]——ChefTakeOrderTask 与 WaiterGreetTask 两 check
     * 顶层消费点 R18 收编：{@link #carryingOrderPaper}+{@link #peekCarriedPaper}+栈面
     * {@link #isOtcPaperExpired(ItemStack, long)} 三件组合委托，防新增消费点复制表达式）。
     * 静默=Chef 同形（让路后信号链=DisposeOrder 处置链 WARN+canPlaceCarriedPaper 死码
     * 防御臂+placePaperAtCounter 到点漂移臂 WARN——失败信号调用方可得）。
     */
    public static boolean carryingExpiredOrderPaper(EntityMaid maid, long gameTime) {
        return carryingOrderPaper(maid)
                && isOtcPaperExpired(peekCarriedPaper(maid), gameTime);
    }

    // ============ 捕获执行位单源（三路合流——B 方案建卡面）============

    /**
     * 捕获执行位单源（B 方案建卡）：无纸/非 OTC 纸=零动作；已到时纸=零动作拒绝臂
     * （F-9197 死单不复活——forge 同形，R1-fix T1 捕获侧过期闸与落纸两 gate 对称 R26）；
     * 定位链=纸面 order_machine.*
     * 字段（1.3.6 双入口都补写：机线取纸 OrderMachineScreenHandler:171-174/walk-in 接待
     * OrderToCookMod:333-341 实证）→机位反查核心=OtcPairing.wingCoreOf 单源（WP9 左右
     * 紧邻重绑定）；纸面字段缺失/跨维=OtcFaces.nearestPairedMachine 兜底（施工定⑪
     * counter→machine→core 定位链）。未配对店=纯前置店零动作（全桥总开关语义）。
     * 建卡面：FoodList 逐菜=一卡（子单号派生/幂等/让位见 {@link OtcRestockCards} 类注）；
     * 立牌无该菜指南=节流 WARN 拒该菜（单/多菜部分捕获语义——重放纸自愈补卡）。
     * 工作区批 C-4 分支（R1-fix T1 1a/1c 容器化+两步解析）：fromClip=true=夹卡路③（区面=
     * 「工作区∩可备货容器点集」≤128 截断告警——resolveCore 拿机后两步解析
     * {@link OtcFaces#findBoundWaiter}→{@link OtcFaces#waiterWorkZone}=与纸面机字段同链
     * 防多店错配；宿主 collect 同判据 {@link MaidStorageRegistry#tryGetAt} 预过滤=非容器
     * 位不占卡面点集；无侍者/无区/空集=拒绝臂节流 WARN 纸留夹，reinjectionAudit 重投巡检
     * 自愈〔24 格外夹自此可重投〕）；false=台卡路①②（区面=该机账本操作台点集——现状
     * 保形，钉CAPTURE 区面行锚保持）。
     */
    private static boolean captureExec(ServerLevel level, ItemStack otcPaper, long execPosLong,
            boolean fromClip) {
        if (!isOtcOrderPaper(otcPaper)) {
            return false;
        }
        CompoundTag nbt = DataCompat.copy(otcPaper);
        if (isOtcPaperExpired(nbt, level.getGameTime())) {
            debugThrottled(level, execPosLong, "capture-expired",
                    "执行位 OTC 纸已到时，捕获拒绝（死单不复活——F-9197 EXPIRED 退款面防复活闸）：exec={}", execPosLong);
            return false;
        }
        String orderId = nbt == null ? "" : nbt.getString("OrderId");
        if (orderId.isEmpty()) {
            warnThrottled(level, execPosLong, "capture-no-id",
                    "执行位 OTC 纸无 OrderId（非正式单面），捕获跳过：exec={}", execPosLong);
            return false;
        }
        Map<String, Integer> foods = readFoodList(nbt);
        if (foods.isEmpty()) {
            warnThrottled(level, execPosLong, "capture-no-foods",
                    "执行位 OTC 纸 FoodList 为空，捕获跳过：exec={} orderId={}", execPosLong, orderId);
            return false;
        }
        // 0.5.5-W2：VERBOSE 捕获循环移 DEBUG 级+配置门控（原 WP10 转正形漏调用侧门=alpha
        // 真机 30s 周期噪音根因——quiet 档零输出；verbose 档落 debug.log；状态变化面
        // 〔建卡/执行位刷新/扩展〕照旧 INFO 非本行承载）
        verboseDebugLog(level, execPosLong, "capture-entry", "捕获入口：orderId={} foods={} exec={}",
                orderId, foods, execPosLong);
        CoreResolve resolved = resolveCore(level, otcPaper, execPosLong);
        if (resolved == null) {
            return false; // 核心缺位=纯前置店语义（resolveCore 内观测面已留：capture-cross-dim/no-machine/no-core/未配对）
        }
        RestaurantCoreBlockEntity core = resolved.core();
        if (core.getRestaurant() == null) {
            // F-8291：错误必须响——核心在位而店未开业=20t 配对刷新窗内可达态，与 withdraw 侧
            //「撤卡目标店未开业」对称
            warnThrottled(level, execPosLong, "capture-no-shop",
                    "配对核心未开业（restaurant==null），捕获跳过（无自动复捕——需重放纸或同台再触发；真因待实机定位轮）：exec={} orderId={}",
                    execPosLong, orderId);
            return false;
        }
        OrderMachineBlockEntity machine = resolved.machine();
        ShopLedger ledger = machine.getData(ModAttachments.SHOP_LEDGER);
        final List<Long> counterPosLongs;
        if (fromClip) {
            // 工作区批 C-4 夹分支（R1-fix T1 1a/1c 容器化+两步解析）：区面=「工作区∩可备货
            // 容器点集」——绑店侍者执照工作区逐位按宿主 collect :122 同判据
            // （MaidStorageRegistry.tryGetAt）预过滤，非容器位不占 128 体积预算（效果层
            // 拍板⑤「备货区=工作区」保持=工作区内全部可备货容器都被服务）
            EntityMaid boundWaiter = OtcFaces.findBoundWaiter(level, machine);
            if (boundWaiter == null) {
                // 捕获拒绝臂①：无侍者=备货区来源不在（来源=在载侍者执照——计划书 C-4 口径）
                warnThrottled(level, execPosLong, "capture-clip-no-waiter",
                        "绑店侍者不在载/无侍者（备货区来源=在载侍者执照工作区——计划书 C-4 口径），捕获拒绝纸留夹（侍者回店回载后 reinjectionAudit 重投自愈）：orderId={} exec={}",
                        orderId, execPosLong);
                return false;
            }
            AbstractZone clipWorkZone = OtcFaces.waiterWorkZone(boundWaiter);
            if (clipWorkZone == null) {
                // 捕获拒绝臂②：无画区（三分句消 WARN 误指——原因句不再混装「无侍者」臂；
                // 中央观测面=OtcFaces waiter-work-zone 节流告警）
                warnThrottled(level, execPosLong, "capture-clip-no-zone",
                        "绑店侍者执照工作区未画（观测面见 waiter-work-zone 节流告警），捕获拒绝纸留夹，画区后自愈：orderId={} exec={}",
                        orderId, execPosLong);
                return false;
            }
            List<Long> zonePosLongs = new ArrayList<>();
            for (BlockPos pos : clipWorkZone) {
                if (!level.isLoaded(pos)) {
                    continue; // F-7977 纯查询闸（同文件既有形态）
                }
                if (MaidStorageRegistry.tryGetAt(level, pos) == null) {
                    continue; // 非可备货容器位不占卡面点集（宿主 collect 同判据）
                }
                if (zonePosLongs.size() >= OtcRestockCards.MAX_ZONE_SIZE) {
                    // 知情截断非静默（检查在 add 前=恰 128 满卡不警，真存在第 129 个可备货容器才
                    // 触警——P3-[3] 边界修订，触发时 collected=128 与「截断前 128」恒一致；
                    // 复用既有节流键，宿主 process :42 zone.size()≤128 闸对截断后卡面恒过）
                    warnThrottled(level, execPosLong, "capture-clip-zone-too-large",
                            "工作区内可备货容器超补货卡上限 {}，截断前 {}（其余容器本圈不接单，精简/分区后自愈）：collected={} orderId={}",
                            OtcRestockCards.MAX_ZONE_SIZE, OtcRestockCards.MAX_ZONE_SIZE,
                            zonePosLongs.size(), orderId);
                    break;
                }
                zonePosLongs.add(pos.asLong());
            }
            if (zonePosLongs.isEmpty()) {
                // 捕获拒绝臂③：空集=备货区卡空集永不产请求——纸留夹（错误必须响防哑卡）
                warnThrottled(level, execPosLong, "capture-clip-no-storage",
                        "工作区内无可备货容器（货架/冰箱等 IMaidStorage 须画入工作区），捕获拒绝纸留夹：orderId={} exec={}",
                        orderId, execPosLong);
                return false;
            }
            counterPosLongs = zonePosLongs;
        } else {
            counterPosLongs = ledger.positionsOfKind(
                    OtcStorage.ShopBlockKind.COUNTERTOP.ledgerKey());
            if (counterPosLongs.isEmpty()) {
                // 错误必须响：零操作台=区卡空集，卡永不产请求（缺口 current 恒 0 无容器可送达）
                warnThrottled(level, execPosLong, "capture-no-counter",
                        "账本无在册操作台（区卡空集=卡永不产请求），捕获跳过：orderId={} exec={}",
                        orderId, execPosLong);
                return false;
            }
            if (counterPosLongs.size() > OtcRestockCards.MAX_ZONE_SIZE) {
                // 上限核对（zone.size()≤128——超限卡死面预警，禁静默装卡）
                warnThrottled(level, execPosLong, "capture-zone-too-large",
                        "操作台区超补货卡上限 {}（超限卡不产请求，精简操作台布局后重放纸自愈）：size={} orderId={}",
                        OtcRestockCards.MAX_ZONE_SIZE, counterPosLongs.size(), orderId);
                return false;
            }
        }
        boolean multi = foods.size() > 1;
        boolean changed = false;
        int built = 0;
        List<String> noGuide = new ArrayList<>();
        var inventory = core.getInventory();
        if (!multi) {
            // —— 单菜路径（WP10 原形保形：vanilla process 原生承载——钉CAPTURE-* 锚面）——
            for (Map.Entry<String, Integer> food : foods.entrySet()) {
                if (food.getValue() <= 0) {
                    continue;
                }
                UUID childId = OtcRestockCards.deriveChildId(orderId, multi, food.getKey());
                // 幂等臂：同子单卡已在核心槽→同执行位重捕获只刷执行位（夹→台搬运已先撤同父卡——本臂承接捕获路②双触发）
                int existing = -1;
                for (int i = 0; i < inventory.getSlots(); i++) {
                    ItemStack card = inventory.getStackInSlot(i);
                    if (OtcRestockCards.isForkCard(card)
                            && childId.equals(OtcRestockCards.childIdOf(card))) {
                        existing = i;
                        break;
                    }
                }
                if (existing >= 0) {
                    ItemStack card = inventory.getStackInSlot(existing);
                    if (OtcRestockCards.hasExec(card) && OtcRestockCards.execOf(card) == execPosLong) {
                        // 同执行位同子单=完全幂等（捕获路②双触发零动作臂——0.5.5-W2 移
                        // DEBUG+门控：幂等命中只在状态变化打 INFO，零动作本臂不占 INFO 面）
                        verboseDebugLog(level, execPosLong, "capture-idempotent",
                                "同执行位同子单完全幂等零动作：parent={} 子单={}", orderId, childId);
                        continue;
                    }
                    CompoundTag tag = ItemData.get(card);
                    tag.putLong(OtcRestockCards.TAG_EXEC, execPosLong);
                    ItemData.save(card, tag);
                    core.setChanged();
                    LOGGER.info("[mrb] 补货卡执行位刷新（同子单捕获双触发幂等不重建）：parent={} 子单={} exec={}",
                            orderId, childId, execPosLong);
                    changed = true;
                    continue;
                }
                ItemStack guide = OtcBoardBridge.findGuideForDish(level, machine, food.getKey());
                if (guide == null) {
                    noGuide.add(food.getKey());
                    continue;
                }
                ItemStack card = OtcRestockCards.buildOtcCard(childId, orderId, execPosLong, guide,
                        counterPosLongs, food.getValue());
                if (card == null) {
                    noGuide.add(food.getKey());
                    continue;
                }
                if (OtcRestockCards.insertCard(level, core, card)) {
                    built++;
                    changed = true;
                }
            }
        } else {
            // —— F-9263 复合路径（多菜=一单一卡解核心槽容量墙：例 9 菜 9 子格占 1 槽，
            // 12 槽=12 并发单；展开=RestockOrderProcessorMixin HEAD detour 逐子条目临时卡
            // 递归 INSTANCE.process 原版语义）——
            // covered 盘点：本店核心内同父单 fork 卡（复合卡子条目∪旧单菜卡过渡共存读面
            // ——旧档单菜卡自然退休前照常计数，撤卡两形态通吃 withdrawCardsForParent）
            Set<String> covered = new HashSet<>();
            ItemStack composite = null;
            for (int i = 0; i < inventory.getSlots(); i++) {
                ItemStack card = inventory.getStackInSlot(i);
                if (!OtcRestockCards.isForkCard(card)
                        || !orderId.equals(OtcRestockCards.parentOf(card))) {
                    continue;
                }
                if (OtcRestockCards.isCompositeCard(card)) {
                    composite = card;
                    covered.addAll(OtcRestockCards.compositeDishesOf(card));
                } else {
                    String dishId = OtcRestockCards.cardTargetId(card);
                    if (dishId != null) {
                        covered.add(dishId);
                    }
                }
            }
            // T2/[2] 复合卡 exec 刷新对称半边（R26——单菜幂等臂同形；夹→台搬运后 exec=夹位
            // 滞留→心跳 probeOtcOrder 按 exec 位探纸两面皆无→Probe.GONE→撤卡并取消全部子单
            // 在途。幂等判据=hasExec/execOf 既有读面零新键；刷新落 INFO 同口径非静默；
            // composite=核心槽 ItemStack 引用直写安全〔单菜臂先例同形态〕）
            if (composite != null
                    && (!OtcRestockCards.hasExec(composite)
                        || OtcRestockCards.execOf(composite) != execPosLong)) {
                CompoundTag tag = ItemData.get(composite);
                tag.putLong(OtcRestockCards.TAG_EXEC, execPosLong);
                ItemData.save(composite, tag);
                core.setChanged();
                LOGGER.info("[mrb] 复合卡执行位刷新（同子单捕获双触发幂等不重建）：parent={} exec={}",
                        orderId, execPosLong);
            }
            // missing 差集→子条目集（指南=立牌桥查表；无指南菜=既有 noGuide 拒绝臂观测）
            List<OtcRestockCards.SubEntry> missing = new ArrayList<>();
            for (Map.Entry<String, Integer> food : foods.entrySet()) {
                if (food.getValue() <= 0 || covered.contains(food.getKey())) {
                    continue;
                }
                ItemStack guide = OtcBoardBridge.findGuideForDish(level, machine, food.getKey());
                if (guide == null) {
                    noGuide.add(food.getKey());
                    continue;
                }
                missing.add(new OtcRestockCards.SubEntry(guide, food.getValue(), food.getKey())); // 判断书-R1 T5 快照——原菜 id 即枚举键
            }
            if (!missing.isEmpty()) {
                boolean ok;
                if (composite != null) {
                    ok = OtcRestockCards.extendCompositeCard(core, composite, missing);
                    if (ok) {
                        LOGGER.info("[mrb] 复合卡扩展（复捕/重投缺菜追加）：parent={} +{}菜 exec={}",
                                orderId, missing.size(), execPosLong);
                    }
                } else {
                    ItemStack card = OtcRestockCards.buildCompositeOtcCard(orderId, execPosLong,
                            counterPosLongs, missing);
                    ok = card != null && OtcRestockCards.insertCard(level, core, card);
                    if (ok) {
                        built++;
                    }
                }
                changed = ok || changed;
            }
        }
        if (!noGuide.isEmpty()) {
            // 立牌桥查表拒绝臂（真机「女仆不动」根因候选观测面——清单拒绝臂 WARN 恒开）
            warnThrottled(level, execPosLong, "capture-no-guide",
                    "立牌无该菜指南（无法装载菜谱卡，本菜未建卡；立牌放指南后重放纸/复捕自愈）：orderId={} dishes={}",
                    orderId, noGuide);
        }
        if (built > 0) {
            LOGGER.info("[mrb] OTC 单捕获建补货卡：orderId={} foods={} 建卡={} exec={}",
                    orderId, foods, built, execPosLong);
        }
        return changed;
    }

    // ============ 重投臂（F-9263——巡检圈扫「在架订单纸×核心卡」差集复捕）============

    /**
     * 补货卡重投巡检（F-9263 重投臂——LedgerReconciler.runPrecookAudit 接缝调入，600t 圈
     * 末单点四职纪律禁另开 tick 钩）：两半边扫「在架订单纸×核心卡」差集复捕——①台账操作
     * 台位扫在架 OTC 纸（OrderId 非空）→captureExec 复捕（幂等臂天然承载差集：已覆盖子
     * 单=零重建/缺菜=复合卡扩展或新构一张；核心槽满=insertCard 让位/滞留臂既有语义承接=
     * 「查空格」，滞留 WARN 下圈重投）；②挂单夹半边（D-7 2026-12-03 对拍补齐——夹滞留
     * 纸补齐场景〔捕获时 no-guide 跳菜/立牌后补指南〕在夹面永不自愈=DisposeOrder 过期回
     * 收兜底前缺卡，参照 forge RestockCardBridge.reinvestAudit :980-986 夹面形态；R1-fix
     * T1 1c 加工作区-directed 腿——绑店侍者在载且执照工作区已画时迭代工作区逐位重投，
     * 24 格外夹自此可重投=「画区后自愈」宣称对全区成立；无侍者/无区=工作区腿自然跳过
     * 落回既有盒扫〔现状域，captureAtClip 亦必拒——观测冗余保持现状不扩噪〕；预算安全=
     * 工作区腿受 waiterWorkZone 尺寸护栏降级封顶）：盒扫圈一次/圈扫 OrderClipBlockEntity
     * 非空→captureAtClip 重放（圈谓词=inWaiterZone
     * 单源，圆判据先于方块读=Collect 同性能腿；captureAtClip 幂等=captureExec 差集判
     * 单源零复制，本臂只对「夹纸现存」重放；同夹两腿连跑=幂等臂零重建）。两半边零动作面
     * （非纸/纸面字段缺失/跨维/未配对店）=captureExec 既有观测面与零动作臂承接（本面零新 WARN）。
     */
    public static void reinjectionAudit(ServerLevel level, OrderMachineBlockEntity machine,
            RestaurantCoreBlockEntity core, ShopLedger ledger) {
        List<Long> counterPosLongs = ledger.positionsOfKind(
                OtcStorage.ShopBlockKind.COUNTERTOP.ledgerKey());
        for (Long posLong : counterPosLongs) {
            BlockPos counterPos = BlockPos.of(posLong);
            if (!level.isLoaded(counterPos)) {
                continue; // F-7977 纯查询闸
            }
            if (!(level.getBlockEntity(counterPos) instanceof TakeoutBoxBlockEntity counter)) {
                continue; // 台漂移——600t 扫描校对面既有纠正链承接
            }
            captureExec(level, counter.getItems().get(0), posLong, false);
        }
        // 挂单夹半边·工作区-directed 腿（R1-fix T1 1c——绑店侍者执照工作区逐位重投：
        // 24 格外夹自此可重投；无侍者/无区=自然跳过落回下方既有盒扫〔现状域〕；
        // captureAtClip 幂等臂承接同夹两腿连跑=零重建）
        EntityMaid boundWaiter = OtcFaces.findBoundWaiter(level, machine);
        if (boundWaiter != null) {
            AbstractZone clipWorkZone = OtcFaces.waiterWorkZone(boundWaiter);
            if (clipWorkZone != null) {
                for (BlockPos zonePos : clipWorkZone) {
                    if (!level.isLoaded(zonePos)) {
                        continue; // F-7977 纯查询闸
                    }
                    if (level.getBlockEntity(zonePos) instanceof OrderClipBlockEntity clip
                            && !clip.isEmpty()) {
                        captureAtClip(level, clip.content(), zonePos);
                    }
                }
            }
        }
        // 挂单夹半边（D-7）：店界圈一次/圈（600t 圈末单点——禁另开 tick 钩；圈扫体积
        // =(2×zone 半径+1)²×(2×zone 垂直+1)，与五侍者任务 zone 环扫同族预算）
        BlockPos machinePos = machine.getBlockPos();
        BlockPos min = machinePos.offset(-OtcFaces.WAITER_ZONE_RADIUS, -OtcFaces.WAITER_ZONE_VERTICAL,
                -OtcFaces.WAITER_ZONE_RADIUS);
        BlockPos max = machinePos.offset(OtcFaces.WAITER_ZONE_RADIUS, OtcFaces.WAITER_ZONE_VERTICAL,
                OtcFaces.WAITER_ZONE_RADIUS);
        for (BlockPos pos : BlockPos.betweenClosed(min, max)) {
            if (!OtcFaces.inWaiterZone(machinePos, pos) || !level.isLoaded(pos)) {
                continue; // 圈界过滤+F-7977 纯查询闸
            }
            if (level.getBlockEntity(pos) instanceof OrderClipBlockEntity clip && !clip.isEmpty()) {
                captureAtClip(level, clip.content(), pos);
            }
        }
    }

    // ============ 撤卡锚（PACKED=withdrawForEvent；COMPLETED/EXPIRED=动作单源内联 withdrawForMachine）============

    /**
     * 生命周期撤卡（LedgerEventRouter PACKED 主锚调入）：machineId→店机（OtcFaces 单源）→
     * 核心→同父单号 fork 卡全摘+逐卡子单号 cancel。幂等（卡不在=只留空跑）。
     * machineId≤0/机不可达=节流 WARN 滞留在案（卡常驻由 EXPIRED/核销/配对解除兜底）。
     */
    public static void withdrawForEvent(ServerLevel level, int machineId, String orderId) {
        if (orderId == null || orderId.isEmpty()) {
            return;
        }
        OtcFaces.MachineResolve resolved = OtcFaces.resolveMachine(level.getServer(), level, machineId);
        if (resolved.machine() == null) {
            warnThrottled(level, 0L, "withdraw-machine-unresolved",
                    "撤卡目标机不可达（瞬态重投队列只覆盖账本动作面，撤卡留核心常驻待后续锚兜底）：orderId={} machineId={}",
                    orderId, machineId);
            return;
        }
        withdrawForMachine(level, resolved.machine(), orderId);
    }

    /**
     * 撤卡执行面（已知店机形态；配对解除清理链复用入口）。空 id 防御闸在位（R3-fix 主题 J；
     * requestSource 对空键大声抛的前置闸——Router 动作单源两臂绕过 withdrawForEvent 入口闸）。
     * F-8289：level 形参可能为事件维（withdrawForEvent 传入——resolveMachine 本可返回他维机；
     * Router 动作单源两臂传自维不受影响），方法首行重绑机器实际所在维。F-8299：
     * restaurant==null 仅闸 cancel 腿（摘卡腿照常——店关窗撤卡照行；cancel 腿跳过在
     * {@link OtcRestockCards#withdrawCardsForParent} 内与旧口径一致），本面 WARN 保留可见。
     */
    public static boolean withdrawForMachine(ServerLevel level, OrderMachineBlockEntity machine,
                                             String orderId) {
        // F-8289：调用方可能传事件维——核心查找/双 Bus/节流键一律以机器实际所在维为准
        if (machine.getLevel() instanceof ServerLevel machineLevel) {
            level = machineLevel;
        }
        if (orderId == null || orderId.isEmpty()) {
            debugThrottled(level, machine.getBlockPos().asLong(), "withdraw-no-id",
                    "撤卡 orderId 空（上游漂移防御面），本臂零动作：machineId={}", machine.getMachineId());
            return false;
        }
        RestaurantCoreBlockEntity core = OtcPairing.wingCoreOf(level, machine.getBlockPos());
        if (core == null) {
            // 错误必须响（R2-fix 主题 C 随批腿：静默 return false 违 withdrawForEvent「撤卡失败要响」口径）
            warnThrottled(level, machine.getBlockPos().asLong(), "withdraw-silent",
                    "撤卡目标核心不在位（左右紧邻配对拓扑不成立），本臂零动作：machineId={} pos={}",
                    machine.getMachineId(), machine.getBlockPos().toShortString());
            return false;
        }
        int removed = OtcRestockCards.withdrawCardsForParent(level, core, orderId);
        if (core.getRestaurant() == null) {
            warnThrottled(level, machine.getBlockPos().asLong(), "withdraw-silent",
                    "撤卡目标店未开业（restaurant==null）——摘卡已行、Bus cancel 跳过：machineId={} pos={}",
                    machine.getMachineId(), machine.getBlockPos().toShortString());
            return removed > 0;
        }
        if (removed > 0) {
            LOGGER.info("[mrb] 补货卡撤除（先毁 fork 侧再走 OTC 销毁）：orderId={} cards={}",
                    orderId, removed);
        }
        return removed > 0;
    }

    // ============ 内部面 ============

    /** 定位链结果（核心+店机双件——B 方案建卡需店机（立牌桥查表/账本区面））。 */
    private record CoreResolve(RestaurantCoreBlockEntity core, OrderMachineBlockEntity machine) {
    }

    /**
     * 定位链（施工定⑪）：纸面机字段直查（同维闸+pos_long 精确 TAG_LONG——T7 随批①/F-7993
     * 判型家规收尾，错型=字段面无效直落 nearestPairedMachine 既有兜底臂零新分支）→失败回退
     * 最近配对机（归属过渡裁决复用）→wingCoreOf 反查核心。verbose 档=定位链逐级（清单
     * 「resolveCore 定位链逐级」——paper 字段→机位→wingCoreOf 结果）。
     */
    @Nullable
    private static CoreResolve resolveCore(ServerLevel level, ItemStack otcPaper, long execPosLong) {
        boolean verbose = GlobalConfig.verboseLog();
        CompoundTag nbt = DataCompat.copy(otcPaper);
        OrderMachineBlockEntity machine = null;
        if (nbt != null && nbt.contains("order_machine.dimension")
                && nbt.contains("order_machine.pos_long", CompoundTag.TAG_LONG)) {
            String paperDim = nbt.getString("order_machine.dimension");
            if (paperDim.equals(level.dimension().location().toString())) {
                BlockPos machinePos = BlockPos.of(nbt.getLong("order_machine.pos_long"));
                if (level.isLoaded(machinePos)
                        && level.getBlockEntity(machinePos) instanceof OrderMachineBlockEntity m) {
                    machine = m;
                }
            } else {
                debugThrottled(level, execPosLong, "capture-cross-dim",
                        "执行位纸面机维与执行位维不符（跨维捕获面），回退最近配对机：exec={} paperDim={}",
                        execPosLong, paperDim);
            }
        }
        if (verbose) {
            verboseLog(level, execPosLong, "resolve-paper-field",
                    "定位链·纸面字段臂：machine={}",
                    machine == null ? "miss→兜底" : machine.getBlockPos().toShortString());
        }
        if (machine == null) {
            machine = OtcFaces.nearestPairedMachine(level, BlockPos.of(execPosLong));
            if (machine == null) {
                debugThrottled(level, execPosLong, "capture-no-machine",
                        "执行位无在册配对机（纯前置店或机未自报），捕获跳过：exec={}", execPosLong);
                return null;
            }
        }
        RestaurantCoreBlockEntity core = OtcPairing.wingCoreOf(level, machine.getBlockPos());
        if (verbose) {
            verboseLog(level, execPosLong, "resolve-wing-core",
                    "定位链·wingCoreOf 结果：machine={} core={}",
                    machine.getBlockPos().toShortString(),
                    core == null ? "null" : core.getBlockPos().toShortString());
        }
        if (core == null) {
            debugThrottled(level, execPosLong, "capture-no-core",
                    "店机无翼位餐厅核心（左右紧邻配对拓扑不成立），捕获跳过：exec={}", execPosLong);
            return null;
        }
        if (!OtcPairing.isLockedPairing(core, machine.getBlockPos())) {
            return null; // 未配对/锁机位≠本机=纯前置店零动作（全桥总开关；观测面=配对职迁移日志，此处不另响）
        }
        return new CoreResolve(core, machine);
    }

    /**
     * OTC FoodList 同构读面（OrderItem tooltip :69-99 同构键面：物品注册键→份数）。
     * WP11 主题①可见性放宽 private→public：接单挑纸打分（ChefTakeOrderTask.scorePaper
     * 饱和度分母）同构消费——判据单源 R18（TAG_INT 精确判型+count&gt;0 面）禁复制；
     * 方法体零改动（错型 DEBUG 跳过=热路径静默形态与 forge F-9152 reportMalformed=false
     * 消费口径同效）。
     */
    public static Map<String, Integer> readFoodList(@Nullable CompoundTag nbt) {
        Map<String, Integer> foods = new LinkedHashMap<>();
        if (nbt == null || !nbt.contains("FoodList", CompoundTag.TAG_COMPOUND)) {
            return foods;
        }
        CompoundTag list = nbt.getCompound("FoodList");
        for (String key : list.getAllKeys()) {
            // H2/F-8224 随批清偿：条目级精确 TAG_INT（原 TAG_ANY_NUMERIC+getInt=Double/Long
            // 静默截断装正常——F-7993 家规；错型跳过+DEBUG=ForkOrderPaper :103 自家同款）
            if (list.contains(key, CompoundTag.TAG_INT)) {
                int count = list.getInt(key);
                if (count > 0) {
                    foods.put(key, count);
                }
            } else {
                LOGGER.debug("[mrb] OTC FoodList 条目错型跳过（非 TAG_INT，禁截断装正常）：key={}", key);
            }
        }
        return foods;
    }

    private static String throttleKey(ServerLevel level, long posLong, String cause) {
        return RuntimeState.shopKey(level.dimension().location().toString(), posLong) + "|translate|" + cause;
    }

    /**
     * 静默臂观测（清单 verbose 面 WP10 转正——原 debug 级静默臂全转 verbose：GlobalConfig.verboseLog
     * 门+1200t 节流+INFO 级；withdraw-no-id 防御臂同面）。
     */
    private static void debugThrottled(ServerLevel level, long posLong, String cause, String format, Object... args) {
        if (!GlobalConfig.verboseLog()) {
            return;
        }
        if (RuntimeState.get().shouldLog(throttleKey(level, posLong, cause), level.getGameTime(), WARN_INTERVAL_TICKS)) {
            LOGGER.info("[mrb] [verbose] " + format, args);
        }
    }

    private static void warnThrottled(ServerLevel level, long posLong, String cause, String format, Object... args) {
        if (RuntimeState.get().shouldLog(throttleKey(level, posLong, cause), level.getGameTime(), WARN_INTERVAL_TICKS)) {
            LOGGER.warn("[mrb] " + format, args);
        }
    }

    /** verbose 档观测行（清单 verbose 面——GlobalConfig.verboseLog 门已在调用侧判定，节流 600t）。 */
    private static void verboseLog(ServerLevel level, long posLong, String cause, String format, Object... args) {
        if (RuntimeState.get().shouldLog(throttleKey(level, posLong, "v-" + cause), level.getGameTime(), 600L)) {
            LOGGER.info("[mrb] [verbose] " + format, args);
        }
    }

    /**
     * verbose 档 DEBUG 观测行（0.5.5-W2——VERBOSE 捕获循环〔捕获入口+同执行位同子〕专用形）：
     * GlobalConfig.verboseLog() 门内嵌（quiet 档零输出——原 WP10 转正形漏调用侧门=alpha
     * 真机 30s 周期 206 条噪音根因，本形结构上不可再漏门）+节流 600t+DEBUG 级=verbose 档
     * 落 debug.log（latest.log=INFO 阈值不含）；幂等命中只在状态变化打 INFO（状态变化面
     * =建卡/执行位刷新/扩展既有 INFO 行，非本行承载）。
     */
    private static void verboseDebugLog(ServerLevel level, long posLong, String cause, String format, Object... args) {
        if (!GlobalConfig.verboseLog()) {
            return;
        }
        if (RuntimeState.get().shouldLog(throttleKey(level, posLong, "v-" + cause), level.getGameTime(), 600L)) {
            LOGGER.debug("[mrb] [verbose] " + format, args);
        }
    }
}
