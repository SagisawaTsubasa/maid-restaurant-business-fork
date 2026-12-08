package com.icewolf.maidrestaurant.business.adapter.compat.otc;

import cn.breezeth.ordertocook.block.entity.OrderMachineBlockEntity;
import cn.breezeth.ordertocook.block.entity.TakeoutBoxBlockEntity;
import cn.breezeth.ordertocook.item.OrderItem;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.icewolf.maidrestaurant.business.adapter.block.OrderClipBlockEntity;
import com.icewolf.maidrestaurant.business.adapter.ledger.LedgerEventRouter;
import cn.breezeth.ordertocook.util.DataCompat;
import com.icewolf.maidrestaurant.business.adapter.registry.ShopCapabilities;
import com.icewolf.maidrestaurant.business.domain.RuntimeState;
import com.icewolf.maidrestaurant.business.domain.ledger.ShopLedger;
import com.mastermarisa.maid_restaurant.blockentity.RestaurantCoreBlockEntity;
import com.mastermarisa.maid_restaurant.data.restaurant.RestaurantKey;
import com.mastermarisa.maid_restaurant.data.zone.AbstractZone;
import net.minecraftforge.items.IItemHandler;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 翻译器（机制 2 重构 B 方案——WP10 用户裁 2026-12-02：「捕获 OTC 单→生成前置原生补货卡」，
 * 入队全链归前置 RestockOrderProcessor 白拿=入队段退役；配方树五步翻译随载体迁移并入
 * RestockCardBridge，本类只承载「OTC 纸入执行位→补货卡入核心槽」的捕获与撤卡面）。
 * V5-WP4 Forge 线首发实现（WP10 重构换载体）。
 *
 * <p><b>捕获三路</b>（机制 2，时点=订单纸进入执行位之时——用户裁）：①女仆放纸=WP6 接单
 * 行为任务放纸成功后直呼 {@link #captureAtCounter}（V4.1 putOrderIntoSlot0 先例——自家
 * 动作点零侦测）；②玩家放纸=GUI setItem→槽 setChanged→BE setChanged→入口 1 通用钩判
 * 在册操作台槽 0 带单纸（OTC 台无 IItemHandler capability 无漏斗旁路，ImplementedInventory
 * 纯 Container 实证）→同口 {@link #captureAtCounter}；③挂单夹={@link #captureAtClip}
 * （WP7 挂单夹 storeOne 自家动作点直呼——V4.1 OrderClipBlockEntity.storeOne 先例）。
 * 夹→台搬运/重放按 OTC 单号逐菜幂等（F-9211：面同全覆盖=零动作；面同部分覆盖=
 * 仅补缺菜 only-missing；面变=卡面刷新保卡（D-11，F-9174 全撤重建已退役）+missing
 * 差集 only-missing 补建——整单首卡短路退化消解）。</p>
 *
 * <p><b>撤纸锚</b>（机制 2 生命周期联动，用户裁「打包/装盘完成=先毁 fork 侧再走 OTC 销毁」）：
 * {@link #withdrawForEvent} 挂 PACKED/COMPLETED/EXPIRED——OTC 原生时序天然满足先毁 fork 侧
 * （PACKED emit 在清纸槽前，1.3.6 反编译 TakeoutBoxBlockEntity :182→:185/:336→:339 实证，
 * Forge jar 同版语义）；撤卡=核心槽内同 OTC 单号补货卡摘除+逐卡双 Bus cancel 在途（幂等：
 * 卡不在/请求不在=零动作；收口单源=RestockCardBridge.withdrawCards）。配对解除/拆机清理
 * 链=机制 1（WP2 迁移语义+本类为载体，触发源=配对职迁移与 BE 销毁点，深清理腿随载体扩展）。</p>
 *
 * <p>定位链（施工定⑪）：纸面 order_machine.* 字段直查（1.3.6 双入口都补写——机线取纸=
 * OrderMachineScreenHandler$OrderSlot onTake/接待=OrderToCookMod；Forge jar 常量串
 * order_machine.dimension/id/pos_long javap 字节面 grep 实证）→机位反查核心
 * （OtcPairing.wingCoreOf 单源，WP9a 左右紧邻重绑定）；纸面字段缺失/跨维=OtcFaces.nearestPairedMachine
 * 兜底。未配对店=纯前置店零动作（全桥总开关语义）。</p>
 *
 * <p>R10 对拍换形登记（Forge 1.20.1，本批）：DataCompat.copy/set=1.3.6 Forge jar javap
 * 实证 static copy(ItemStack)/set(ItemStack, CompoundTag)（1.20.1 原生 NBT 面——无
 * DataComponents）；ResourceLocation 公开构造器。</p>
 */
public final class OrderTranslator {

    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/OrderTranslator");

    private static final long WARN_INTERVAL_TICKS = 1200L;

    private OrderTranslator() {
    }

    // ============ 捕获三路（①③=公开动作点，②=入口 1 钩判调）============

    /**
     * 操作台捕获（路①女仆放纸直呼=路②玩家放纸钩判共用单源）：读操作台槽 0 OTC 纸→定位
     * 配对核心→构造/刷新配对纸入核心空槽。返回本口是否产生了核心侧变化（纸新入/字段刷新）。
     */
    public static boolean captureAtCounter(ServerLevel level, BlockPos counterPos) {
        return captureExec(level, level.getBlockEntity(counterPos) instanceof TakeoutBoxBlockEntity counter
                ? counter.getItems().get(0) : ItemStack.EMPTY, counterPos.asLong(), false);
    }

    /** 挂单夹捕获（路③；WP7 OrderClipBlockEntity.storeOne 直呼——纸=夹上 OTC 纸栈）。 */
    public static boolean captureAtClip(ServerLevel level, ItemStack otcPaper, BlockPos clipPos) {
        return captureExec(level, otcPaper, clipPos.asLong(), true);
    }

    /**
     * OTC 订单纸类型判据单源（R18——WP7-R2fix T3/F-9166）：写口判据
     * （OrderClipBlock.isOrderItem）与捕获判据（captureExec）共用本单源，禁复制表达式；
     * 新增消费者必经本方法（改一侧必核全配对面=R18）。
     */
    public static boolean isOtcOrderPaper(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() instanceof OrderItem;
    }

    // ============ OTC 纸面机址盖章单源（T-D2——真机debug修复批 [3]/[4 主臂]+同族两内联收编）============

    /**
     * 纸面机址三键盖章单源（T-D2 2026-12-03，Neo 同名件 @ 3b05d0d 同形回植——R18 键面单源
     * 收编三写点：女仆接单取纸 ChefTakeOrderTask.start、铃单产单 BellOrderReroute、迎宾产单
     * GreetBridge.bindAndNotify）。三键序照原生接单槽 onTake（OrderMachineScreenHandler 实证
     * 同键同序 id→pos_long→dimension；DataCompat.set 先落盘=盖章先于一切消费）。fork 直改机槽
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

    /**
     * OTC 订单纸过期判据单源（WP4' 勘误批——R18 键面家族，isOtcOrderPaper 配对谓词；
     * 本体自 ChefTakeOrderTask.isExpired 逐字迁入，消费方=挑纸/落纸双点复检（委托）+
     * DisposeOrderTask 处置任务（自包/打单机/操作台/挂单夹四源过期识别）+
     * HeartbeatAuditor 心跳对账（EXPIRED 终态面）+captureExec 捕获闸（F-9197 死单不复活））：
     * 纸面 {@code ExpiryTick <= now}=到时
     * （OTC OrderItem.inventoryTick 到期臂同判，TAG_LONG 精确判型）。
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
     * 捕获执行位单源（三路合流）：无纸/非 OTC 纸/已到时纸=零动作（过期闸 F-9197 死单不复活
     * ——EXPIRED 退款面防复活闸）；定位链=纸面 order_machine.* 字段
     * →机位反查核心；纸面字段缺失/跨维=OtcFaces.nearestPairedMachine 兜底（施工定⑪
     * counter→machine→core 定位链）。未配对店=纯前置店零动作。
     *
     * <p>D-11 面变保卡（2026-12-03 拍板，原 F-9174 全撤重建随拍板退役）：刷新臂（同 orderId
     * 面/执行位变更——exec/toFridge 任一变）=卡面刷新保卡（在途烹饪保留只刷执行位），
     * missing 差集仍走 only-missing 补建。
     * shortcut: 已送达旧面份额不追回, 真机出现跨面串库存投诉再议。</p>
     *
     * <p>返回契约（T3 [3] 复述——实现位自带口径防误读）：返回=本口是否产生了核心侧变化
     * （纸新入/字段刷新——faceChanged 刷新臂=聚合返回短路 true（含同轮补建）、完全幂等臂
     * false、纯补建臂 inserted&gt;0、ledger 缺席臂=刷新事实保留短路 faceChanged（补建
     * 跳过）；权威口径=captureAtCounter javadoc）。</p>
     */
    private static boolean captureExec(ServerLevel level, ItemStack otcPaper, long execPosLong,
                                       boolean toFridge) {
        if (!isOtcOrderPaper(otcPaper)) {
            return false;
        }
        CompoundTag nbt = DataCompat.copy(otcPaper);
        if (isOtcPaperExpired(nbt, level.getGameTime())) {
            debugThrottled(level, execPosLong, "capture-expired",
                    "执行位 OTC 纸已到时，捕获拒绝（死单不复活——F-9197 EXPIRED 退款面防复活闸）：exec={}", execPosLong);
            verboseThrottled(level, execPosLong, "capture-expired",
                    "执行位 OTC 纸已到时，捕获拒绝（死单不复活——F-9197 EXPIRED 退款面防复活闸）：exec={}", execPosLong);
            return false;
        }
        String orderId = nbt == null ? "" : nbt.getString("OrderId");
        if (orderId.isEmpty()) {
            debugThrottled(level, execPosLong, "capture-no-id",
                    "执行位 OTC 纸无 OrderId（非正式单面），捕获跳过：exec={}", execPosLong);
            verboseThrottled(level, execPosLong, "capture-no-id",
                    "执行位 OTC 纸无 OrderId（非正式单面），捕获跳过：exec={}", execPosLong);
            return false;
        }
        Map<String, Integer> foods = readFoodList(nbt);
        if (foods.isEmpty()) {
            debugThrottled(level, execPosLong, "capture-no-foods",
                    "执行位 OTC 纸 FoodList 为空，捕获跳过：exec={} orderId={}", execPosLong, orderId);
            verboseThrottled(level, execPosLong, "capture-no-foods",
                    "执行位 OTC 纸 FoodList 为空，捕获跳过：exec={} orderId={}", execPosLong, orderId);
            return false;
        }
        Target target = resolveTarget(level, otcPaper, execPosLong);
        if (target == null || target.core().getRestaurant() == null) {
            return false; // 未配对/核心缺位=纯前置店语义（resolveTarget 内观测面已留）
        }
        // 幂等键=OTC 单号逐菜覆盖（F-9211 修法 A——整单首卡短路退化消解〔forge 独有，与
        // Neo 逐菜子单自愈判据对齐〕）：covered=核心槽内同单卡按菜归集；面变=任一卡
        // exec/toFridge 与本口不同参（同单卡面恒同源写入 buildOtcCard——任一异即面变）
        Map<String, RestockCardBridge.CardSpec> covered = new LinkedHashMap<>();
        for (RestockCardBridge.CardSpec spec : RestockCardBridge.otcCardsOf(level, target.core(),
                orderId)) {
            covered.put(spec.dish(), spec);
        }
        boolean faceChanged = false;
        for (RestockCardBridge.CardSpec spec : covered.values()) {
            if (spec.execPosLong() != execPosLong || spec.toFridge() != toFridge) {
                faceChanged = true;
                break;
            }
        }
        Set<String> skipDishes;
        if (faceChanged) {
            // D-11 面变保卡（2026-12-03 拍板「跟着改地址」对齐 Neo 单菜幂等臂/复合对称半边
            // 刷新形）：面/执行位变更=卡面刷新保卡（夹→台搬运幂等不重建——卡与在途烹饪保留
            // 只刷执行位；F-9174 全撤重建形态随拍板退役，在途取消重投代价面由拍板裁定消除；
            // 在卡菜全保卡）。刷新后不提前返回——落穿 only-missing 补建（对齐 Neo captureExec
            // 刷新臂落穿 missing 续建同形；R2-fix 回归修正=R2 [1] 分支内提前返回截断补建臂，
            // 回插提前返回形由钉CAPTURE-CHG 截断负断言防回归）。补建差集观测承载=captureCards
            // 内 capture-no-guide（每缺菜键逐菜 WARN）/card-slot-full（insertCard 空槽查格
            // 失败）/capture-partial（本方法 partial WARN）三键+入卡 INFO。契约口径（T3 [3]
            // 回填+R2 [1] 落穿修正）：刷新=核心侧变化（captureAtCounter javadoc 契约「纸
            // 新入/字段刷新」），本口聚合返回如实报告——变化归变化、失败归失败（F-9118
            // 「变化指示器」契约保形；faceChanged 轮如实 true=BellOrderReroute 真消费面）
            RestockCardBridge.refreshCardFaces(target.core(), orderId, execPosLong, toFridge);
            skipDishes = covered.keySet();
        } else if (covered.keySet().containsAll(foods.keySet())) {
            return false; // 同执行位同键=完全幂等（捕获路②在女仆动作点后双触发时的零动作臂）
        } else {
            // F-9211 only-missing：面同部分覆盖=仅对缺失菜建卡（在卡菜在途不动——无 withdraw）
            skipDishes = covered.keySet();
        }
        ShopLedger ledger = ShopCapabilities.ledgerOf(target.machine());
        if (ledger == null) {
            // D5 换形臂两态如实（R3-fix [3]）：刷新臂已发生=核心侧变化在案，如实短路
            // faceChanged（纸留台自愈重试既有——禁触发 BellOrderReroute 消费面假 ERROR）；
            // 纯补建臂=零变化如实 false（补建与 partial WARN 两臂均跳过——纸留台自愈重试）
            warnThrottled(level, execPosLong, "capture-ledger-absent",
                    "店账 capability 载体缺席（D5 换形臂），补建跳过（刷新已完成）：orderId={} exec={}", orderId, execPosLong);
            return faceChanged;
        }
        // F-9211 修法 B：attempted=本口应建菜数（全量−在卡跳过）；partial 响而不静默
        // （WARN 不改返回值——F-9118/WP5-R2 T-A「变化指示器」契约保形）
        int attempted = foods.size() - skipDishes.size();
        int inserted = RestockCardBridge.captureCards(level, target.machine(), target.core(),
                orderId, foods, execPosLong, toFridge, ledger, skipDishes);
        if (inserted > 0) {
            LOGGER.info("[mrb] OTC 单捕获建补货卡：orderId={} foods={} exec={} toFridge={} cards={}",
                    orderId, foods, execPosLong, toFridge, inserted);
        }
        if (inserted > 0 && inserted < attempted) {
            warnThrottled(level, execPosLong, "capture-partial",
                    "捕获未完全（{}/{} 菜入卡——余=指南缺位或核心槽满，补齐后重放纸自愈）：orderId={}",
                    inserted, attempted, orderId);
        }
        return faceChanged || inserted > 0;
    }

    // ============ 夹→台直传单源（055批B B-1 夹→台搬运腿回植，Neo 仓 79630c2 直迁）============

    /**
     * 夹→台转移收口状态（055批B B-1——消费侧按状态各自 WARN/INFO 分句 R26；
     * CLIP_EMPTY=夹面纸被截胡竞态，零动作自愈面〔placePaper NOT_CARRYING 同口径〕）。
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
        /** 夹面纸已过期（留夹交 DisposeOrder 回收——禁落台禁掉地，placePaper 口径）。 */
        EXPIRED_HELD,
        /** 转移成功（槽 0 已置纸+captureAtCounter 已行+setChanged 已落——夹→台幂等不重建）。 */
        SUCCESS
    }

    /**
     * 夹→台直传单源（055批B B-1 夹→台搬运腿回植——ChefTakeOrderTask 到点臂消费）：
     * 蓝本=0.3.12.3 tag {@code v2/V2FetchOrderBehavior} SRC_CLIP 原子转移段（夹→台不落
     * 背包+放台失败回滚原夹；V4.1 冻结树 6b26e71 OrderFetchBridge javadoc 同语义互证——
     * 「厨师只寻路到空闲操作台，到达交互时直接把挂单夹上的订单传送到操作台槽 0（夹→台，
     * 不经过背包、不落地）；放台失败则回滚到原夹」）。序=台缺/槽 0 占/夹缺/过期四闸→
     * takeOne→槽 0 占复检（竞态臂=storeOne 回滚原夹，回滚失败 popResource 落夹位=蓝本
     * 逐字）→set(0,paper)→entryGuard("maid-counter-capture") captureAtCounter（F-9200
     * 键面单源——夹→台搬运幂等不重建：captureExec 差集判+D-11 面变保卡 exec 刷新既有
     * 面承接，只刷执行位坐标）→setChanged。夹单不 emit ACCEPTED 不刷顾客（0.3.12.3
     * OrderFetchBridge javadoc「挂单夹上的 walk-in 订单顾客在接待阶段已存在，不再生成」
     * +WaiterGreetTask 落台臂②同口径）；夹面纸不补 T-D2 三键章（greet 产单
     * GreetBridge.greet 盖章/玩家 GUI 取纸原生 onTake 盖章=夹面纸恒带机址键，接单 start
     * 补章面只覆盖 fork 直改机槽形态）。
     *
     * <p>forge 宿主差值申报（R10 直迁对照，Neo 79630c2 保形）：isOtcPaperExpired 本线
     * 签名=(CompoundTag,long)——peek 纸经 DataCompat.copy 落 nbt 后判（carryingOrderPaper
     * 消费点同款先例）；其余逐字同形。</p>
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
        if (isOtcPaperExpired(DataCompat.copy(peek), level.getGameTime())) {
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
        LedgerEventRouter.entryGuard("maid-counter-capture", level, counterPos.asLong(),
                () -> captureAtCounter(level, counterPos));
        counter.setChanged();
        return ClipTransferResult.SUCCESS;
    }

    // ============ 撤纸锚（PACKED/COMPLETED/EXPIRED）============

    /**
     * 生命周期撤纸（LedgerEventRouter 三锚调入）：machineId→店机（OtcFaces 单源）→核心→
     * 同 orderId 配对纸摘除+双 Bus cancel 在途。幂等（纸不在=只 cancel；请求不在=零动作）。
     * machineId≤0/机不可达=节流 WARN 滞留在案（纸常驻由 EXPIRED/核销/配对解除兜底）。
     */
    public static void withdrawForEvent(ServerLevel level, int machineId, String orderId) {
        if (orderId == null || orderId.isEmpty()) {
            return;
        }
        OtcFaces.MachineResolve resolved = OtcFaces.resolveMachine(level.getServer(), level, machineId);
        if (resolved.machine() == null) {
            warnThrottled(level, 0L, "withdraw-machine-unresolved",
                    "撤纸目标机不可达（瞬态重投队列只覆盖账本动作面，撤纸留核心常驻待后续锚兜底）：orderId={} machineId={}",
                    orderId, machineId);
            return;
        }
        withdrawForMachine(level, resolved.machine(), orderId);
    }

    /** 撤卡执行面（已知店机形态；配对解除清理链复用入口）。 */
    public static boolean withdrawForMachine(ServerLevel level, OrderMachineBlockEntity machine,
                                             String orderId) {
        RestaurantCoreBlockEntity core = OtcPairing.wingCoreOf(level, machine.getBlockPos());
        if (core == null) {
            warnThrottled(level, machine.getBlockPos().asLong(), "withdraw-silent",
                    "撤卡定位核心失败（四邻无翼几何匹配核心，配对拓扑不成立——WP9a 左右紧邻），撤卡跳过：orderId={} machinePos={}",
                    orderId, machine.getBlockPos());
            return false;
        }
        if (core.getRestaurant() == null) {
            warnThrottled(level, machine.getBlockPos().asLong(), "withdraw-silent",
                    "撤卡目标核心无在营店（restaurant 缺位），撤卡跳过：orderId={} machinePos={}",
                    orderId, machine.getBlockPos());
            return false;
        }
        // 撤卡+逐卡 cancel 双 Bus（source=各卡 order_id——R18 配对腿收口在 RestockCardBridge
        // 单源；OTC 原单号锚面不变；日志在桥内）。幂等（卡不在=零动作）。
        return RestockCardBridge.withdrawCards(level, core, orderId);
    }

    // ============ 内部面 ============

    /** 定位链（施工定⑪）：纸面机字段直查（同维闸）→失败回退最近配对机（归属过渡裁决复用）。 */
    @Nullable
    private static Target resolveTarget(ServerLevel level, ItemStack otcPaper, long execPosLong) {
        CompoundTag nbt = DataCompat.copy(otcPaper);
        OrderMachineBlockEntity machine = null;
        if (nbt != null && nbt.contains("order_machine.dimension", CompoundTag.TAG_STRING)
                && nbt.contains("order_machine.pos_long", CompoundTag.TAG_ANY_NUMERIC)) {
            String paperDim = nbt.getString("order_machine.dimension");
            if (paperDim.equals(level.dimension().location().toString())) {
                BlockPos machinePos = BlockPos.of(nbt.getLong("order_machine.pos_long"));
                // T6（F-9226）：同维失败臂拆二补观测（跨维/缺键臂有 debug，此两臂原零观测静默
                // 落穿兜底——多店相邻错店捕获面只 verbose 可见=不对称缺口；兜底语义零改=归属
                // 过渡裁决既有设计，收缩归 zone 落位批裁决项）
                if (level.isLoaded(machinePos)
                        && level.getBlockEntity(machinePos) instanceof OrderMachineBlockEntity m) {
                    machine = m;
                } else if (!level.isLoaded(machinePos)) {
                    debugThrottled(level, execPosLong, "capture-machine-unloaded",
                            "执行位纸面机同维但区块未载（暂态倾向），回退最近配对机兜底：exec={} machine={}",
                            execPosLong, machinePos.toShortString());
                } else {
                    debugThrottled(level, execPosLong, "capture-machine-be-mismatch",
                            "执行位纸面机已载但位上 BE 非打单机（机址失效信号——错店捕获风险面），回退最近配对机兜底：exec={} machine={}",
                            execPosLong, machinePos.toShortString());
                }
            } else {
                debugThrottled(level, execPosLong, "capture-cross-dim",
                        "执行位纸面机维与执行位维不符（跨维捕获面），回退最近配对机：exec={} paperDim={}",
                        execPosLong, paperDim);
            }
        } else if (nbt != null && nbt.contains("order_machine.dimension", CompoundTag.TAG_STRING)
                && !nbt.contains("order_machine.pos_long", CompoundTag.TAG_ANY_NUMERIC)) {
            // WP5-R1 F-9100：合并臂拆二（原单臂两案通吃掩盖真因）——dimension 串完整而
            // pos_long 缺/坏型=纸面不完整；非串=键类型不符（下臂）
            debugThrottled(level, execPosLong, "capture-dim-badtype",
                    "纸面机址缺 pos_long（纸面不完整），跳过纸面直查走最近配对机兜底：exec={}", execPosLong);
        } else if (nbt != null && nbt.contains("order_machine.dimension")) {
            debugThrottled(level, execPosLong, "capture-dim-badtype",
                    "纸面机维键类型不符（非串），跳过纸面直查走最近配对机兜底：exec={}", execPosLong);
        }
        verboseThrottled(level, execPosLong, "chain-paper-field",
                "定位链·纸面字段臂结果：machine={}（null=走最近配对机兜底）",
                machine == null ? "miss" : machine.getBlockPos().toShortString());
        if (machine == null) {
            machine = OtcFaces.nearestPairedMachine(level, BlockPos.of(execPosLong));
            verboseThrottled(level, execPosLong, "chain-fallback",
                    "定位链·最近配对机兜底结果：machine={}",
                    machine == null ? "miss" : machine.getBlockPos().toShortString());
            if (machine == null) {
                debugThrottled(level, execPosLong, "capture-no-machine",
                        "执行位无在册配对机（纯前置店或机未自报），捕获跳过：exec={}", execPosLong);
                return null;
            }
        }
        RestaurantCoreBlockEntity core = OtcPairing.wingCoreOf(level, machine.getBlockPos());
        if (core == null) {
            warnThrottled(level, execPosLong, "capture-no-core",
                    "店机四邻无翼几何匹配核心（配对拓扑不成立——WP9a 左右紧邻），捕获跳过：exec={}", execPosLong);
            return null;
        }
        if (!core.getPersistentData().getBoolean(OtcPairing.TAG_OTC_PAIRED)) {
            return null; // 未配对=纯前置店零动作（全桥总开关；观测面=配对职迁移日志，此处不另响）
        }
        return new Target(machine, core);
    }

    /** 捕获定位结果（订单来源机+配对核心）：机=立牌绑定宿主+账本载体，核=补货卡槽宿主。 */
    private record Target(OrderMachineBlockEntity machine, RestaurantCoreBlockEntity core) {
    }

    /**
     * OTC FoodList 同构读面（OrderItem tooltip 同构键面：物品注册键→份数）。
     * 判型三件套单源（R18）：contains TAG_ANY_NUMERIC+warnFloatTruncation+count&gt;0。
     * 双消费方=captureExec（解析，一参委托→响臂在源头一次）+ChefTakeOrderTask.scorePaper
     * （打分，两参传 false 静默=热路径观测密度 F-9152，响面归 capture 源头 R17——
     * WP6-R2-fix 放宽 public，先例=OtcPairing.shouldWarn WP3 public 化同型）。
     */
    public static Map<String, Integer> readFoodList(@Nullable CompoundTag nbt) {
        return readFoodList(nbt, true);
    }

    /**
     * 两参实现单源：一参委托（capture 源头响臂在位=R17 源收口）/打分臂传 false（静默=
     * 热路径观测密度错配修 F-9152——打分面截断只影响挑纸序不进执行正确性，响面归
     * capture 源头一次；从未被捕获的坏纸打分臂无观测=知情接受，影响面=择优噪声）。
     */
    public static Map<String, Integer> readFoodList(@Nullable CompoundTag nbt, boolean reportMalformed) {
        Map<String, Integer> foods = new LinkedHashMap<>();
        if (nbt == null || !nbt.contains("FoodList", CompoundTag.TAG_COMPOUND)) {
            return foods;
        }
        CompoundTag list = nbt.getCompound("FoodList");
        for (String key : list.getAllKeys()) {
            if (list.contains(key, CompoundTag.TAG_ANY_NUMERIC)) {
                if (reportMalformed) {
                    ShopLedger.warnFloatTruncation(list, key, "otc.foodlist");
                }
                int count = list.getInt(key);
                if (count > 0) {
                    foods.put(key, count);
                }
            }
        }
        return foods;
    }

    private static String throttleKey(ServerLevel level, long posLong, String cause) {
        return RuntimeState.shopKey(level.dimension().location().toString(), posLong) + "|translate|" + cause;
    }

    private static void debugThrottled(ServerLevel level, long posLong, String cause, String format, Object... args) {
        if (RuntimeState.get().shouldLog(throttleKey(level, posLong, cause), level.getGameTime(), WARN_INTERVAL_TICKS)) {
            LOGGER.debug("[mrb] " + format, args);
        }
    }

    /**
     * verbose 诊断臂（WP10 全链日志 verbose 档——GlobalConfig.verboseLog 开关承载，设计
     * 「捕获各臂进入与返回/resolveCore 定位链逐级」清单落点；节流闸同 debugThrottled 形态，
     * 输出 INFO 级=真机可见）。键面独立（"v-" 前缀——F-9212：debug/verbose 两通道配额
     * 互不侵占，与 Neo "v-"+cause 判据同形双线对齐）。恒开主链 INFO 不经此臂（主链=设计
     * 恒开清单既有面）。
     */
    private static void verboseThrottled(ServerLevel level, long posLong, String cause, String format, Object... args) {
        if (!com.icewolf.maidrestaurant.business.adapter.config.GlobalConfig.verboseLog()) {
            return;
        }
        if (RuntimeState.get().shouldLog(throttleKey(level, posLong, "v-" + cause), level.getGameTime(), WARN_INTERVAL_TICKS)) {
            LOGGER.info("[mrb][v] " + format, args);
        }
    }

    private static void warnThrottled(ServerLevel level, long posLong, String cause, String format, Object... args) {
        if (RuntimeState.get().shouldLog(throttleKey(level, posLong, cause), level.getGameTime(), WARN_INTERVAL_TICKS)) {
            LOGGER.warn("[mrb] " + format, args);
        }
    }

    // ============ 落台单源（D-3/D-4 真机清偿批 2026-12-03——对拍 D-01 Neo
    // placePaperAtCounter 五态同形+D-4 夹去向第三臂；行为语义=forge 现状保形）============

    /**
     * 落台结果态（对拍 D-01 Neo CounterPlaceResult 五态同形+D-4 增补 CLIP_MISS 第六态——
     * Neo 侧夹接线=⑯挂账本批清偿而判断书未出，forge 先行六态=对拍轮对齐点）。
     */
    public enum CounterPlaceResult {
        /** 执行位 BE 缺/非操作台（targetPos 失效——相位竞态或拆机）。 */
        COUNTER_MISSING,
        /** 纸专槽被占且店内无空夹（等待改道停摆语义——消费面 WARN 承载）。 */
        SLOT_OCCUPIED,
        /** 包内 OTC 纸全过期（留包让路 DisposeOrderTask 自包腿——零动作下窗）。 */
        EXPIRED_HELD,
        /** 包内无 OTC 纸（相位竞态——零动作下窗重评）。 */
        NOT_CARRYING,
        /** 夹回落臂 storeOne 拒（落夹竞态满——零动作下窗重评）。 */
        CLIP_MISS,
        /** 落纸成功（操作台 capture 路①或夹 captureAtClip 路③）。 */
        SUCCESS
    }

    /**
     * 持纸判定（非过期 OTC 订单纸在包——F-9240 二段机在制态；判据双单源 R18 零复制）。
     * 原 WaiterGreetTask.carryingNonExpiredPaper 单点收编（薄壳消费面同迁）。
     */
    public static boolean carryingOrderPaper(ServerLevel level, EntityMaid maid) {
        IItemHandler inv = maid.getAvailableInv(false);
        for (int i = 0; i < inv.getSlots(); i++) {
            ItemStack stack = inv.getStackInSlot(i);
            if (isOtcOrderPaper(stack)
                    && !isOtcPaperExpired(DataCompat.copy(stack), level.getGameTime())) {
                return true;
            }
        }
        return false;
    }

    /**
     * 落台动作点单源（迎宾二段臂薄调用入口；ChefTakeOrderTask.placePaper 同契约编排
     * 仍类内=对拍 D-01 已申报面本批不动，批外单源化不混入）：目标判型三分（R2-fix 主题
     * B——[2] 主路径修复）：{@link OrderClipBlockEntity} 夹目标臂（D-4 主路径——发现面
     * findPaperDropTarget 优先级 2 产出型；夹空→{@link #storePaperIntoClip}，到达时被占
     * 竞态→findEmptyClip 回扫）→{@link TakeoutBoxBlockEntity} 操作台臂（优先级 1 型，
     * 纸专槽空→抽取→插槽→entryGuard 捕获路①→setChanged——forge 现状逐臂保形）→槽被占
     * 夹回落臂（店内空夹→storeOne=captureAtClip 路③内聚）；null/其余 BE=COUNTER_MISSING。
     * 返回态=R26 分句消费面（壳按态 INFO/WARN，观测文案按消费点分句）。
     */
    public static CounterPlaceResult placePaperAtTarget(ServerLevel level, EntityMaid maid,
                                                        @Nullable BlockPos counterPos) {
        if (counterPos == null) {
            return CounterPlaceResult.COUNTER_MISSING;
        }
        // 夹目标臂（D-4 主路径）：到达时被占竞态→findEmptyClip 回扫（null=全满
        // SLOT_OCCUPIED=「等待改道」消费语义现成）
        if (level.getBlockEntity(counterPos) instanceof OrderClipBlockEntity targetClip) {
            if (!targetClip.isEmpty()) {
                BlockPos rescan = findEmptyClip(level, maid);
                return rescan == null ? CounterPlaceResult.SLOT_OCCUPIED
                        : storePaperIntoClip(level, maid, rescan);
            }
            return storePaperIntoClip(level, maid, counterPos);
        }
        if (!(level.getBlockEntity(counterPos) instanceof TakeoutBoxBlockEntity counter)) {
            return CounterPlaceResult.COUNTER_MISSING;
        }
        if (counter.getItems().get(0).isEmpty()) {
            ItemStack paper = extractCarriedPaper(level, maid);
            if (paper.isEmpty()) {
                return carryingOrderPaper(level, maid) ? CounterPlaceResult.EXPIRED_HELD
                        : CounterPlaceResult.NOT_CARRYING;
            }
            counter.getItems().set(0, paper);
            LedgerEventRouter.entryGuard("maid-counter-capture", level, counterPos.asLong(),
                    () -> captureAtCounter(level, counterPos));
            counter.setChanged();
            return CounterPlaceResult.SUCCESS;
        }
        // 夹回落臂（操作台满竞态）：守恒收口单源化（R2-fix [3]——原「先抽取后存入、
        // storeOne 失败无回塞=净丢失」改 storePaperIntoClip 单源两腿同构）
        BlockPos clipPos = findEmptyClip(level, maid);
        return clipPos == null ? CounterPlaceResult.SLOT_OCCUPIED
                : storePaperIntoClip(level, maid, clipPos);
    }

    /**
     * 夹存守恒收口单源（R2-fix [3]——夹目标臂主路径与操作台满回落臂两腿同构收口=R26；
     * 守恒正形与 DisposeOrderTask.takeFromClip 家族同构）：BE 复核→抽纸（空=EXPIRED_HELD/
     * NOT_CARRYING 判据与操作台臂同式）→storeOne 成功=INFO+SUCCESS；拒（前置拒返 false
     * 或 captureAtClip Throwable 捕获=false 两路径，OrderClipBlockEntity :94/:100-106 实证）
     * =Block.popResource 落女仆脚下守恒（R13：先扣背包后失败必须回塞世界——玩家可拾+
     * 观感自然，actDeliver 同落点先例）+CLIP_MISS。
     */
    private static CounterPlaceResult storePaperIntoClip(ServerLevel level, EntityMaid maid,
                                                         BlockPos clipPos) {
        if (!(level.getBlockEntity(clipPos) instanceof OrderClipBlockEntity clip)) {
            return CounterPlaceResult.COUNTER_MISSING;
        }
        ItemStack paper = extractCarriedPaper(level, maid);
        if (paper.isEmpty()) {
            return carryingOrderPaper(level, maid) ? CounterPlaceResult.EXPIRED_HELD
                    : CounterPlaceResult.NOT_CARRYING;
        }
        if (clip.storeOne(paper)) {
            LOGGER.info("[mrb] 接待落纸入夹（第三去向——captureAtClip 路③）：orderId={} clip={}",
                    paper.getTag() != null ? paper.getTag().getString("OrderId") : "?",
                    clipPos.toShortString());
            return CounterPlaceResult.SUCCESS;
        }
        Block.popResource(level, maid.blockPosition(), paper);
        return CounterPlaceResult.CLIP_MISS;
    }

    /**
     * 店内空夹发现（D-4 夹回落臂目标面）：执照工作区扫 OrderClipBlockEntity 单纸位空态
     * （isEmpty）——操作台（TakeoutBox）与夹（OrderClip）互斥判型同遍历零冲突；W1 换段
     * 2026-12-08 zone 读点=waiterWorkZone 单源，原 prepZone 语义位随自动圈废弃退役。
     * null=区内无空夹（停摆语义由调用态承载）。
     */
    @Nullable
    private static BlockPos findEmptyClip(ServerLevel level, EntityMaid maid) {
        AbstractZone zone = OtcFaces.waiterWorkZone(maid);
        if (zone == null) {
            return null;
        }
        for (BlockPos pos : zone) {
            if (!level.isLoaded(pos)) {
                continue;
            }
            if (level.getBlockEntity(pos) instanceof OrderClipBlockEntity clip && clip.isEmpty()) {
                return pos;
            }
        }
        return null;
    }

    /**
     * 持纸抽取（原 WaiterGreetTask.extractCarriedPaper 单点收编——非过期判据=isOtcOrderPaper/
     * isOtcPaperExpired 双单源；过期纸不抽取=留包让路 DisposeOrderTask 自包腿）。
     */
    private static ItemStack extractCarriedPaper(ServerLevel level, EntityMaid maid) {
        IItemHandler inv = maid.getAvailableInv(false);
        for (int i = 0; i < inv.getSlots(); i++) {
            ItemStack stack = inv.getStackInSlot(i);
            if (isOtcOrderPaper(stack)
                    && !isOtcPaperExpired(DataCompat.copy(stack), level.getGameTime())) {
                return inv.extractItem(i, stack.getCount(), false);
            }
        }
        return ItemStack.EMPTY;
    }
}
