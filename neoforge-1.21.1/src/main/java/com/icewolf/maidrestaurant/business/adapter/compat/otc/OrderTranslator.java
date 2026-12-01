package com.icewolf.maidrestaurant.business.adapter.compat.otc;

import cn.breezeth.ordertocook.block.entity.OrderMachineBlockEntity;
import cn.breezeth.ordertocook.block.entity.TakeoutBoxBlockEntity;
import cn.breezeth.ordertocook.item.OrderItem;
import cn.breezeth.ordertocook.util.DataCompat;
import com.icewolf.maidrestaurant.business.domain.RuntimeState;
import com.mastermarisa.maid_restaurant.blockentity.RestaurantCoreBlockEntity;
import com.mastermarisa.maid_restaurant.core.request.CookingRequestBus;
import com.mastermarisa.maid_restaurant.core.request.ServingRequestBus;
import com.mastermarisa.maid_restaurant.data.restaurant.RestaurantKey;
import com.icewolf.maidrestaurant.business.domain.OrderPaperPort;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import com.mastermarisa.maid_restaurant.utils.ItemData;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 翻译器（结构树 v3 OrderTranslator ★新写——机制 2 重推形态：「翻译=构造前置自家类型的
 * 配对纸」，实证=V5.0机制2重推-特殊订单纸.md 问五；配方树五步翻译随重推并入
 * ForkOrderProcessor，本类只承载「OTC 纸入执行位→配对纸入核心槽」的捕获与撤纸面）。
 *
 * <p><b>捕获三路</b>（机制 2，时点=订单纸进入执行位之时——用户裁）：①女仆放纸=WP6 接单
 * 行为任务放纸成功后直呼 {@link #captureAtCounter}（V4.1 putOrderIntoSlot0 先例——自家
 * 动作点零侦测）；②玩家放纸=GUI setItem→BE setChanged→入口 1 通用钩判在册操作台槽 0
 * 带单纸（OTC 台无 IItemHandler capability 无漏斗旁路，ImplementedInventory 纯 Container
 * 实证）→同口 {@link #captureAtCounter}；③挂单夹={@link #captureAtClip}（WP7 挂单夹
 * storeOne 自家动作点直呼——V4.1 OrderClipBlockEntity.storeOne 先例）。夹→台搬运按
 * orderId 幂等不重建（在纸=仅刷新执行位字段）。</p>
 *
 * <p><b>撤纸锚</b>（机制 2 生命周期联动，用户裁「打包/装盘完成=先毁 fork 侧再走 OTC 销毁」）：
 * {@link #withdrawForEvent} 挂 PACKED（Router 主锚直调）；COMPLETED/EXPIRED 撤纸随动作单源=
 * applyOrderAction→Router 两臂内联 {@link #withdrawForMachine}（R3-fix 主题 J 文书腿）——
 * OTC 原生时序天然满足先毁 fork 侧
 * （PACKED emit 在清纸槽前，TakeoutBoxBlockEntity.java:182→:185/:336→:339 实证）；撤纸=
 * 核心槽内同 orderId 配对纸摘除+双 Bus cancel 在途（幂等：纸不在/请求不在=零动作）。
 * 配对解除/拆机清理链=机制 1（WP2 迁移语义+本类为载体，触发源=配对职迁移与 BE 销毁点，
 * 深清理腿随 WP5/WP6 载体扩展）。</p>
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
     * OTC 订单纸类型判据单源（R18 配对判据单源——判断书-WP7-R1 T3/F-9166：写口判据与
     * 捕获判据双源漂移消解；消费者=本类 captureExec+OrderClipBlock.isOrderItem
     * （写口类型闸）+viewHandler.isItemValid 经委托收紧）。@Nullable 契约=F-8295
     * null 安全（原 stack.isEmpty() 对 null 形参 NPE——审查报告指认属实）。
     */
    public static boolean isOtcOrderPaper(@Nullable ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.getItem() instanceof OrderItem;
    }

    /**
     * OTC 订单纸过期判据单源（WP4' 勘误批——R18 键面家族，isOtcOrderPaper 配对谓词；
     * 本体自 Forge 线 ChefTakeOrderTask.isExpired 逐字迁入〔Neo 线无接单任务=零委托残留，
     * 设计源 b8d45ee 同名方法〕，生产消费方=本类栈面版 isOtcPaperExpired(ItemStack,long)
     * （F-8295：类型闸已并入栈面谓词——本 NBT primitive 生产直呼归零，仅栈面版组合调用；
     * 栈面版消费方=DisposeOrderTask 处置任务 8 点+HeartbeatAuditor 心跳对账 2 点
     * +matchesOrderId 类型闸）：纸面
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
     * 不再可冒充订单纸过闸（10 消费点=Dispose 8+Heartbeat 2 全收口；matchesOrderId
     * 对偶面同闸覆盖）。非纸物品/null=null-safe false。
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

    /**
     * 捕获执行位单源（三路合流）：无纸/非 OTC 纸=零动作；定位链=纸面 order_machine.* 字段
     * （1.3.6 双入口都补写：机线取纸 OrderMachineScreenHandler:171-174/walk-in 接待
     * OrderToCookMod:333-341 实证）→机位反查核心=OtcPairing.wingCoreOf 单源（WP9 左右紧邻重绑定，
     * R3-fix 主题 I 后继）；
     * 纸面字段缺失/跨维=OtcFaces.nearestPairedMachine 兜底（施工定⑪ counter→machine→core
     * 定位链）。未配对店=纯前置店零动作（全桥总开关语义）。
     */
    private static boolean captureExec(ServerLevel level, ItemStack otcPaper, long execPosLong,
                                       boolean toFridge) {
        if (!isOtcOrderPaper(otcPaper)) {
            return false;
        }
        CompoundTag nbt = DataCompat.copy(otcPaper);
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
        RestaurantCoreBlockEntity core = resolveCore(level, otcPaper, execPosLong);
        if (core == null) {
            return false; // 核心缺位=纯前置店语义（resolveCore 内 debug 观测面已留：capture-cross-dim/no-machine/no-core/未配对）
        }
        if (core.getRestaurant() == null) {
            // F-8291：错误必须响——核心在位而店未开业=20t 配对刷新窗内可达态，与 withdraw 侧
            //「撤纸目标店未开业」对称（resolveCore 对此态无观测点，原合并臂注释失真已订正）
            warnThrottled(level, execPosLong, "capture-no-shop",
                    "配对核心未开业（restaurant==null，待 20t 配对刷新），捕获跳过：exec={} orderId={}",
                    execPosLong, orderId);
            return false;
        }
        // 幂等键=orderId：核心槽内已有同键配对纸→仅刷新执行位字段（夹→台搬运不重建）
        var inventory = core.getInventory();
        for (int i = 0; i < inventory.getSlots(); i++) {
            ItemStack paper = inventory.getStackInSlot(i);
            if (!(paper.getItem() instanceof ForkOrderPaper)) {
                continue;
            }
            String existing = ForkOrderPaper.orderIdOf(paper);
            if (!orderId.equals(existing)) {
                continue;
            }
            ForkOrderPaper.PaperSpec spec = ForkOrderPaper.readSpec(paper, level.getGameTime());
            if (spec == null) {
                // T7/F-8249 坏纸臂：同键纸规格解析失败（缺幂等键/坏档）=拒刷防假成功
                //（readSpec javadoc「调用方节流 WARN 禁静默装空单」承诺在本消费点兑现——
                // 原直落刷新写 TAG_EXEC+return true=捕获报真而纸已死，下游 process 每轮
                // 解析失败 WARN=纸永久不入池的病灶除根）。占槽无自动清理：EXPIRED 臂/圈末
                // 巡检核销（ForkOrderProcessor spec==null→continue）/让位臂（held==null）
                // 三兜底全部跳过 spec==null（WP4p-fix T1 文书订正，F-8298 同族）——观测面=
                // HeartbeatAuditor audit-bad-paper WARN，待玩家/拆机清理
                warnThrottled(level, execPosLong, "capture-bad-paper",
                        "同键配对纸规格解析失败（缺幂等键/坏档——拒刷防假成功，等 EXPIRED/核销兜底）：orderId={} exec={}",
                        orderId, execPosLong);
                return false;
            }
            if (spec.hasExec() && spec.execPosLong() == execPosLong && spec.toFridge() == toFridge) {
                return false; // 同执行位同键=完全幂等（捕获路②在女仆动作点后双触发时的零动作臂）
            }
            CompoundTag tag = ItemData.get(paper);
            tag.putLong(ForkOrderPaper.TAG_EXEC, execPosLong);
            if (toFridge) {
                tag.putBoolean(ForkOrderPaper.TAG_TO_FRIDGE, true);
            } else {
                tag.remove(ForkOrderPaper.TAG_TO_FRIDGE);
            }
            ItemData.save(paper, tag);
            core.setChanged();
            LOGGER.info("[mrb] 配对纸执行位刷新（夹→台搬运幂等不重建）：orderId={} exec={} toFridge={}",
                    orderId, execPosLong, toFridge);
            return true;
        }
        ItemStack paper = ForkOrderPaper.createForOtc(orderId, foods, execPosLong,
                core.getBlockPos().asLong(), toFridge);
        boolean inserted = ForkOrderProcessor.insertPaper(level, core, paper, "otc-capture");
        if (inserted) {
            LOGGER.info("[mrb] OTC 单捕获建配对纸：orderId={} foods={} exec={} toFridge={}",
                    orderId, foods, execPosLong, toFridge);
        }
        return inserted;
    }

    // ============ 撤纸锚（PACKED=withdrawForEvent；COMPLETED/EXPIRED=动作单源内联 withdrawForMachine）============

    /**
     * 生命周期撤纸（LedgerEventRouter PACKED 主锚调入）：machineId→店机（OtcFaces 单源）→核心→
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

    /**
     * 撤纸执行面（已知店机形态；配对解除清理链复用入口）。空 id 防御闸在位（R3-fix 主题 J；
     * requestSource 对空键大声抛的前置闸——Router 动作单源两臂绕过 withdrawForEvent 入口闸）。
     * F-8289：level 形参可能为事件维（withdrawForEvent 传入——resolveMachine 本可返回他维机；
     * Router 动作单源两臂传自维不受影响），方法首行重绑机器实际所在维。F-8299（WP4p-fix）：
     * restaurant==null 仅闸 cancel 腿（摘纸腿照常——店关窗撤纸照行），旧「本臂零动作」收缩为
     * 「cancel 腿零动作、摘纸腿照常」（既有保证收缩声明，R21）。
     */
    public static boolean withdrawForMachine(ServerLevel level, OrderMachineBlockEntity machine,
                                             String orderId) {
        // F-8289：调用方可能传事件维（withdrawForEvent——resolveMachine 本可返回他维机；
        // Router 动作单源两臂传自维不受影响）——核心查找/双 Bus/节流键一律以机器实际所在维为准
        if (machine.getLevel() instanceof ServerLevel machineLevel) {
            level = machineLevel;
        }
        if (orderId == null || orderId.isEmpty()) {
            debugThrottled(level, machine.getBlockPos().asLong(), "withdraw-no-id",
                    "撤纸 orderId 空（上游漂移防御面），本臂零动作：machineId={}", machine.getMachineId());
            return false;
        }
        RestaurantCoreBlockEntity core = OtcPairing.wingCoreOf(level, machine.getBlockPos());
        if (core == null) {
            // 错误必须响（R2-fix 主题 C 随批腿：静默 return false 违 withdrawForEvent「撤纸失败要响」口径）
            warnThrottled(level, machine.getBlockPos().asLong(), "withdraw-silent",
                    "撤纸目标核心不在位（左右紧邻配对拓扑不成立），本臂零动作：machineId={} pos={}",
                    machine.getMachineId(), machine.getBlockPos().toShortString());
            return false;
        }
        boolean removed = false;
        var inventory = core.getInventory();
        for (int i = 0; i < inventory.getSlots(); i++) {
            ItemStack paper = inventory.getStackInSlot(i);
            if (!(paper.getItem() instanceof ForkOrderPaper)) {
                continue;
            }
            if (orderId.equals(ForkOrderPaper.orderIdOf(paper))) {
                inventory.setStackInSlot(i, ItemStack.EMPTY);
                removed = true;
            }
        }
        if (removed) {
            core.setChanged();
        }
        // F-8299：restaurant==null 闸移摘纸后（cancel 需 restaurant 键不可省、摘纸不需要）——
        // 店关 20t 配对刷新窗内撤纸照行（纸摘除+setChanged），仅 cancel 腿跳过可见（原零动作臂
        // 会留配对纸滞核心：TAG_OTC_PAIRED 翻 false≤20t 后心跳门停→重开续做+托管扫描已退款
        // =「退款+餐」残余链，与 F-8297 修法意图冲突）。旧「本臂零动作」语义收缩=cancel 腿零
        // 动作、摘纸腿照常（既有保证点名收缩，R21 申报非静默）
        RestaurantKey restaurant = core.getRestaurant();
        if (restaurant == null) {
            warnThrottled(level, machine.getBlockPos().asLong(), "withdraw-silent",
                    "撤纸目标店未开业（restaurant==null）——摘纸已行、Bus cancel 跳过：machineId={} pos={}",
                    machine.getMachineId(), machine.getBlockPos().toShortString());
            return removed;
        }
        boolean cancelled = false;
        var source = OrderPaperPort.requestSource(orderId);
        cancelled |= CookingRequestBus.getInstance(level).cancel(restaurant.uuid(), source);
        cancelled |= ServingRequestBus.getInstance(level).cancel(restaurant.uuid(), source);
        if (removed || cancelled) {
            LOGGER.info("[mrb] 配对纸撤除（先毁 fork 侧再走 OTC 销毁）：orderId={} paperRemoved={} cancelled={}",
                    orderId, removed, cancelled);
        }
        return removed || cancelled;
    }

    // ============ 内部面 ============

    /** 定位链（施工定⑪）：纸面机字段直查（同维闸+pos_long 精确 TAG_LONG——T7 随批①/F-7993 判型家规收尾，错型=字段面无效直落 nearestPairedMachine 既有兜底臂零新分支）→失败回退最近配对机（归属过渡裁决复用）。 */
    @Nullable
    private static RestaurantCoreBlockEntity resolveCore(ServerLevel level, ItemStack otcPaper, long execPosLong) {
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
        if (machine == null) {
            machine = OtcFaces.nearestPairedMachine(level, BlockPos.of(execPosLong));
            if (machine == null) {
                debugThrottled(level, execPosLong, "capture-no-machine",
                        "执行位无在册配对机（纯前置店或机未自报），捕获跳过：exec={}", execPosLong);
                return null;
            }
        }
        RestaurantCoreBlockEntity core = OtcPairing.wingCoreOf(level, machine.getBlockPos());
        if (core == null) {
            debugThrottled(level, execPosLong, "capture-no-core",
                    "店机无翼位餐厅核心（左右紧邻配对拓扑不成立），捕获跳过：exec={}", execPosLong);
            return null;
        }
        if (!OtcPairing.isLockedPairing(core, machine.getBlockPos())) {
            return null; // 未配对/锁机位≠本机=纯前置店零动作（全桥总开关；观测面=配对职迁移日志，此处不另响）
        }
        return core;
    }

    /** OTC FoodList 同构读面（OrderItem tooltip :69-99 同构键面：物品注册键→份数）。 */
    private static Map<String, Integer> readFoodList(@Nullable CompoundTag nbt) {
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

    private static void debugThrottled(ServerLevel level, long posLong, String cause, String format, Object... args) {
        if (RuntimeState.get().shouldLog(throttleKey(level, posLong, cause), level.getGameTime(), WARN_INTERVAL_TICKS)) {
            LOGGER.debug("[mrb] " + format, args);
        }
    }

    private static void warnThrottled(ServerLevel level, long posLong, String cause, String format, Object... args) {
        if (RuntimeState.get().shouldLog(throttleKey(level, posLong, cause), level.getGameTime(), WARN_INTERVAL_TICKS)) {
            LOGGER.warn("[mrb] " + format, args);
        }
    }
}
