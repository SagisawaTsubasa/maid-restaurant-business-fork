package com.icewolf.maidrestaurant.business.adapter.compat.otc;

import cn.breezeth.ordertocook.block.entity.OrderMachineBlockEntity;
import cn.breezeth.ordertocook.block.entity.TakeoutBoxBlockEntity;
import cn.breezeth.ordertocook.core.OrderGenerator;
import cn.breezeth.ordertocook.util.DataCompat;
import com.icewolf.maidrestaurant.business.adapter.block.ScheduleBoardBlockEntity;
import com.icewolf.maidrestaurant.business.adapter.ledger.PlayerOrderPayment;
import com.icewolf.maidrestaurant.business.adapter.ledger.SettlementGateway;
import com.icewolf.maidrestaurant.business.adapter.registry.ShopCapabilities;
import com.icewolf.maidrestaurant.business.domain.RuntimeState;
import com.icewolf.maidrestaurant.business.domain.ledger.ShopLedger;
import com.mastermarisa.maid_restaurant.blockentity.RestaurantCoreBlockEntity;
import com.mastermarisa.maid_restaurant.data.menu.OrderEntry;
import com.mastermarisa.maid_restaurant.data.restaurant.RestaurantKey;
import com.mastermarisa.maid_restaurant.item.BellMenuItem;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 铃单改道本体（机制 2 铃单定案乙方案 wiki 0.5.8——V5-WP5 Forge 线首发）：女仆营业模式
 * 下，前置 BellMenuItem.useOn（订单铃提交唯一出口——Forge 0.5.2 jar vineflower 实证
 * m_6225_ 内 enqueue 循环=Neo :91-100 同构）被 {@link BellMenuItemMixin} HEAD 拦截改道
 * 入本类；本类返回 false=前置原样放行（未配对铃=纯前置免费线，与 V5 无关）。
 *
 * <p>改道链（调用≠复刻，全前置/OTC 公开 API）：①营业模式门=菜单栈 RestaurantKey 与店
 * 核心单点匹配（钱面正确性判据——菜单栈键=前置免费线的 enqueue 归属，改道资金归属必须
 * 同源；物理最近裁决〔OtcFaces.nearestPairedMachine〕会错配重叠店，本门不用；候选非恰 1
 * =拒改道走免费线+节流 WARN，宁免费不错账）；②产真 OTC 外卖单=OrderGenerator.
 * generateWalkInOrder 直调（全 public static，Forge 1.3.6 jar javap 实证；客户档案
 * createWalkInProfile(玩家名)+单号 allocateOrderId 均内部完成——主线程天然串行）；③两处
 * 订正=FoodList 按玩家所选覆写（generateFoodList 受单型档随机裁剪，反编译实证
 * :268-322）+targets 五字段覆写（Delivery/delivery_pos/delivery_dist/Order_Type/Prestige
 * ——Order_Type=delivery_dist 桶对齐 generateRandomOrder delivery 臂 :109-113 反编译
 * 实证+OrderMachineBlockEntity:926 orderType&gt;1 读 dist 桶）+recalcPrestigeFromNbt 重算
 * （Delivery=true 改价乘数）；④下单扣款腿=PlayerOrderPayment.escrowOrder（F-9090 调用
 * 侧；响面在本类——余额不足/重复单消息，拒绝不扣款不产纸）；⑤过期对齐=escrow expiryTick
 * 取订单纸 ExpiryTick 同值（WP3 判断书挂账「fork expiryTick ≥ OTC 袋 ExpiryTick 对齐」
 * ——订单纸即袋 NBT 前身，同值=恒等对齐；时钟=主世界 gameTime 传 spawnTick，F-448 各维
 * 休眠错位教训）；⑥纸进店线=订单纸插操作台（TakeoutBox）槽 0+直呼捕获（WP5-R1 T4——
 * OrderTranslator.captureAtCounter 动作点直呼=路①声明形态为主+入口 1 钩 setChanged 幂等
 * 安全网；captureExec→配对纸→核心槽→一菜一请求→成品进台→装袋→PACKED）
 * ——执行位=操作台（补货卡 mrb_exec 锚语义，WP10 机制 2 重构载体换形），账本 COUNTERTOP 在册位取距机最近
 * 空槽位者；无在册操作台=拒改道响面（配对店缺出餐台不该静默滑回免费线漏收银）；
 * 捕获失败（核心槽满/配对丢失）=ERROR 响面+纸留槽 0 自愈重试，不回滚扣款（重复扣退循环
 * 面，判断书 T4 弃案理由）。⑦托管盖章=delivery_pos 子键 mrb_escrow（WP5-R1 T3——袋 NBT
 * 白名单复证载体注记见 SettlementGateway 类注；读面=截断网关 escrowFunded 分流）。
 *
 * <p>R10 对拍：Neo 线 WP5 未 commit（首发实现）；Forge 差异=PhysicalRestaurantCompatApi
 * 1.3.6 Forge jar 零命中（1.21.1 件独有）——delivery_dist 直接按机位欧氏距离取（原版世界
 * 恒等映射）；前置 ItemData 缺席（D1）——菜单栈 order_entries 清除=原生 NBT remove（键面
 * =前置 BellMenuItem 私有常量 TAG_ORDER_ENTRIES，Forge 版 vineflower :40 实证；公开面
 * getOrderEntries/setOrderEntries 无清除通道，setOrderEntries 空表会留含键空 ListTag 触发
 * 前置 use 的「请在订单铃上使用」误告警面，故直写）；清除后读回校验=键面漂移哨兵
 * （WP5-R1 T7——前置改键则 remove 静默失效=可重复提交面，漂移即 ERROR 响不兜底）。</p>
 */
public final class BellOrderReroute {

    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/BellOrderReroute");

    private static final long WARN_INTERVAL_TICKS = 1200L;

    private BellOrderReroute() {
    }

    /**
     * 改道主口（BellMenuItemMixin HEAD 拦截调入；前置已过 MAIN_HAND/铃 BE 门）。返回
     * true=已改道（mixin 取消原前置入队线，菜单栈 entries 已清）；false=本口拒绝（门未过/
     * 店不可达/操作台缺位/扣款拒）——前置原样放行或保留 entries 待重试（扣款拒=不扣款不
     * 产纸不清 entries，玩家补币后重提）。
     */
    public static boolean tryReroute(ServerLevel level, ServerPlayer player, ItemStack menuStack,
                                     BlockPos bellPos) {
        RestaurantKey menuKey = RestaurantKey.get(menuStack);
        if (menuKey == null || menuKey.isEmpty()) {
            return false; // 菜单栈未绑店（前置免费线语义——前置 useOn 同样按 RestaurantKey.get(stack).uuid() 入队，0.5.3 face）
        }
        OrderMachineBlockEntity machine = resolveShopMachine(level, menuKey);
        if (machine == null) {
            return false; // 未配对/歧义=免费线（resolveShopMachine 内观测面已留）
        }
        // 排班分线闸（0.3.x DeliveryBridge.startDeliveryTo 语义——自动配送关=拒改道走前置
        // 免费线；R18 闸判据单源，锚=配对机位；debug 面=免费线回退家族形态）
        if (!ScheduleBoardBlockEntity.isScheduleBoardEnabled(level, machine.getBlockPos(),
                ScheduleBoardBlockEntity.SCHED_AUTO_DELIVERY)) {
            debugThrottled(level, bellPos.asLong(), "bell-schedule-delivery-off",
                    "铃单改道配送开关关（排班表），放行前置免费线：shop={}",
                    RuntimeState.shopKey(level.dimension().location().toString(), machine.getBlockPos().asLong()));
            return false;
        }
        List<OrderEntry> entries = BellMenuItem.getOrderEntries(menuStack);
        Map<String, Integer> foodList = new LinkedHashMap<>();
        Set<Item> selectedItems = new LinkedHashSet<>();
        for (OrderEntry entry : entries) {
            if (entry.getEntry() == null || entry.getEntry().getRoot() == null || entry.getCount() <= 0) {
                debugThrottled(level, bellPos.asLong(), "bell-bad-entry",
                        "铃单条目缺配方根或份数非正，跳过该条：bell={}", bellPos.toShortString());
                continue;
            }
            ItemStack sample = entry.getEntry().getRoot().getIngredient().getItems().length > 0
                    ? entry.getEntry().getRoot().getIngredient().getItems()[0] : ItemStack.EMPTY;
            if (sample.isEmpty()) {
                continue;
            }
            ResourceLocation key = BuiltInRegistries.ITEM.getKey(sample.getItem());
            foodList.merge(key.toString(), entry.getCount(), Integer::sum);
            selectedItems.add(sample.getItem());
        }
        if (foodList.isEmpty()) {
            debugThrottled(level, bellPos.asLong(), "bell-no-foods",
                    "铃单无可解析菜品（条目全缺配方根），放行前置原样：bell={}", bellPos.toShortString());
            return false;
        }
        ShopLedger ledger = ShopCapabilities.ledgerOf(machine);
        if (ledger == null) {
            // D5 换形臂：载体缺席=资金面不可落——拒改道（免费线）+节流 WARN（响性面）
            warnThrottled(level, machine.getBlockPos().asLong(), "bell-ledger-absent",
                    "铃单改道店账 capability 载体缺席（D5 换形臂），放行前置原样：shop={}",
                    RuntimeState.shopKey(level.dimension().location().toString(), machine.getBlockPos().asLong()));
            return false;
        }
        TakeoutBoxBlockEntity counter = resolveCounter(level, machine, ledger);
        if (counter == null) {
            // 配对店无在册出餐台/全占用=装袋链不可达——响面拒改道（不滑免费线漏收银）
            player.displayClientMessage(net.minecraft.network.chat.Component.literal(
                    "[女仆餐厅] 本店暂无空闲出餐台（操作台），订单未提交"), false);
            warnThrottled(level, machine.getBlockPos().asLong(), "bell-no-counter",
                    "铃单改道无可插操作台（在册位空槽 0 均不可用），拒改道：shop={}",
                    RuntimeState.shopKey(level.dimension().location().toString(), machine.getBlockPos().asLong()));
            return false;
        }
        // —— 以上全部为无副作用门检；自此起扣款/产纸不可逆序列（主线程单拍原子）——
        int statsLevel = machine.snapshotStats().level();
        long spawnTick = level.getServer().overworld().getGameTime();
        ItemStack order = OrderGenerator.generateWalkInOrder(level, machine.getBlockPos(), statsLevel,
                spawnTick, player.getName().getString(), new ArrayList<>(selectedItems));
        CompoundTag nbt = DataCompat.copy(order);
        if (nbt == null || nbt.getString("OrderId").isEmpty()) {
            // 防御面（generateWalkInOrder 恒写 OrderId——反编译 :54 实证；null=OTC 行为漂移信号）
            LOGGER.error("[mrb] 铃单产单异常（订单纸 NBT 缺 OrderId，拒改道不扣款）：player={}",
                    player.getName().getString());
            return false;
        }
        // 两处订正之一：FoodList 按玩家所选覆写（份数精确，非随机裁剪面）
        CompoundTag foodTag = new CompoundTag();
        foodList.forEach(foodTag::putInt);
        nbt.put("FoodList", foodTag);
        // 两处订正之二：targets 五字段覆写（Delivery/delivery_pos/delivery_dist/Order_Type
        // +Prestige 重算；delivery_pos=买家提交时坐标 {x,z}——generateDeliveryPosition 同构面）
        nbt.putBoolean("Delivery", true);
        CompoundTag deliveryPos = new CompoundTag();
        deliveryPos.putInt("x", player.blockPosition().getX());
        deliveryPos.putInt("z", player.blockPosition().getZ());
        // 托管盖章（WP5-R1 T3——escrow 归属判定；载体=delivery_pos 子键：javap 装袋链复证
        // tryPackOrder 袋 NBT=15 键白名单逐键复制，顶层自定义键不存活，delivery_pos 整 Tag
        // put 子键存活〔bytecode 433-458〕——读面=SettlementGateway.escrowFunded 同常量）
        deliveryPos.putBoolean(SettlementGateway.NBT_ESCROW_STAMP, true);
        nbt.put("delivery_pos", deliveryPos);
        int dx = player.blockPosition().getX() - machine.getBlockPos().getX();
        int dz = player.blockPosition().getZ() - machine.getBlockPos().getZ();
        int deliveryDist = (int) Math.round(Math.sqrt((double) dx * dx + (double) dz * dz));
        nbt.putInt("delivery_dist", deliveryDist);
        nbt.putInt("Order_Type", deliveryDist);
        int amount = OrderGenerator.recalcPrestigeFromNbt(nbt, statsLevel);
        nbt.putInt("Prestige", amount);
        DataCompat.set(order, nbt);
        // 机字段盖章（T-D2 收编单源=OrderTranslator.stampOtcMachineFields——OTC 接待同构
        // 三键原语义保形：captureExec 定位链直查前提；原内联三键序随收编归单源序）
        OrderTranslator.stampOtcMachineFields(level, machine, machine.getBlockPos(), nbt);
        DataCompat.set(order, nbt);
        // 过期对齐（F-9117——三元展开显式分支：缺 ExpiryTick=OTC 行为漂移信号，响 ERROR 后
        // 仍回落 spawnTick 不拒改道〔当前版本 generateWalkInOrder 恒写该键=防御形态〕；退款
        // 守恒既有——白拿面仅服务窃取非铸币）
        long expiryTick;
        if (nbt.contains("ExpiryTick")) {
            expiryTick = nbt.getLong("ExpiryTick");
        } else {
            LOGGER.error("[mrb] OTC 订单纸缺 ExpiryTick（行为漂移信号——回落 spawnTick=立即到期，"
                    + "退款守恒但白拿面）: orderId={}", nbt.getString("OrderId"));
            expiryTick = spawnTick;
        }
        // 下单扣款腿（F-9090 调用侧；expiry=订单纸 ExpiryTick 同值=OTC 袋恒等对齐挂账判据）
        boolean escrowed;
        try {
            escrowed = PlayerOrderPayment.escrowOrder(level, player, nbt.getString("OrderId"), amount,
                    0, machine, expiryTick);
        } catch (IllegalStateException capAbsent) {
            // escrowOrder capability 缺席响性抛（扣款尚未发生）——本口转拒绝面（禁沿 mixin 链上抛炸前置 useOn）
            LOGGER.error("[mrb] 铃单托管 capability 缺席（拒改道不扣款）：orderId={}", nbt.getString("OrderId"), capAbsent);
            player.displayClientMessage(net.minecraft.network.chat.Component.literal(
                    "[女仆餐厅] 店账暂不可用，订单未提交"), false);
            return false;
        }
        if (!escrowed) {
            // 拒面=契约返回（余额不足/重复单/参数无效）——响面在本口（PlayerOrderPayment javadoc 契约）
            player.displayClientMessage(net.minecraft.network.chat.Component.literal(
                    "[女仆餐厅] 下单失败（余额不足 " + amount + " 或订单重复），订单未提交"), false);
            return false;
        }
        // 纸进店线：操作台槽 0 插纸+直呼捕获（WP5-R1 T4——路①动作点直呼形态为主，钩路径
        // 保留=幂等安全网〔captureExec 同执行位同键零动作臂天然幂等〕；失败响 ERROR 不回滚
        // ——纸留槽 0 每次 setChanged 重试捕获自愈，退款反制造重复扣退循环）
        counter.getItems().set(0, order);
        boolean captured;
        try {
            captured = OrderTranslator.captureAtCounter(level, counter.getBlockPos());
        } catch (Throwable t) {
            LOGGER.error("[mrb] 铃单捕获异常（第三方调用面隔离，禁沿 useOn 链上抛）：orderId={}",
                    nbt.getString("OrderId"), t);
            captured = false;
        }
        // setChanged 在直呼之后（WP5-R2 T-A 调序）：钩随后触发走幂等零动作臂返回值无人消费
        // ——captureExec 幂等臂契约=直呼在先钩在后；若 setChanged 在前钩先捕获，直呼必落
        // 幂等臂返 false，「变化指示器」被当「失败指示器」打假 ERROR（F-9118）
        counter.setChanged();
        if (!captured) {
            LOGGER.error("[mrb] 铃单已扣款但捕获失败（核心槽满或配对丢失）——纸留操作台待自愈重试："
                    + "orderId={}", nbt.getString("OrderId"));
        }
        // 菜单栈清 entries（D1 原生 NBT——前置无公开清除通道，键面=前置私有常量见类注）
        CompoundTag tag = menuStack.getTag();
        if (tag != null) {
            tag.remove("order_entries");
            // 读回校验（WP5-R1 T7——前置私有键硬编码清除的漂移哨兵：前置改键则删除静默失效，
            // 菜单栈残留 entries=可重复提交+锡箔假显示；响而不破坏前置语义——不采
            // setOrderEntries(空表) 兜底〔留含键空 ListTag 触发前置误告警，类注自证〕）
            if (!BellMenuItem.getOrderEntries(menuStack).isEmpty()) {
                LOGGER.error("[mrb] 前置 order_entries 键面漂移信号——清除失效，可重复提交面：orderId={}",
                        nbt.getString("OrderId"));
            }
        }
        player.displayClientMessage(net.minecraft.network.chat.Component.literal(
                "[女仆餐厅] 订单已受理（已扣款 " + amount + "，待店铺履约送达）"), true);
        LOGGER.info("[mrb] 铃单改道成单：orderId={} buyer={} amount={} machine={} counter={} foods={}",
                nbt.getString("OrderId"), player.getName().getString(), amount,
                machine.getBlockPos().toShortString(), counter.getBlockPos().toShortString(), foodList);
        return true;
    }

    /**
     * 营业模式门（钱面正确性判据）：菜单栈 RestaurantKey 与店核心在营店单点匹配——恰 1
     * 台配对机核心 restaurant 等于菜单键才改道；0 台=未配对免费线（全桥总开关语义）；
     * &gt;1 台=键歧义（同键双核异态）拒改道+节流 WARN（宁免费不错账——托管金误入他店账
     * =钱面硬伤）。machinesWithId 按 id 路由的心跳面在此不适用（菜单栈无 machineId 键面）。
     * T-F9259 回植 public 化（打包线店机解析同面复用=R18 零复制；入参语义=绑店
     * RestaurantKey——WaiterScheduler.getRestaurantKey 同型，键歧义 WARN 文案按本面
     * 铃单改道语境书写，打包消费面 null 即 false 宁丢不误写）。
     */
    @Nullable
    public static OrderMachineBlockEntity resolveShopMachine(ServerLevel level, RestaurantKey menuKey) {
        String dimension = level.dimension().location().toString();
        OrderMachineBlockEntity hit = null;
        int matches = 0;
        for (Long posLong : RuntimeState.get().machinePositionsIn(dimension)) {
            BlockPos machinePos = BlockPos.of(posLong);
            if (!level.isLoaded(machinePos)
                    || !(level.getBlockEntity(machinePos) instanceof OrderMachineBlockEntity machine)) {
                continue; // 未载/BE 缺位=心跳自愈面（OtcFaces 同口径——不在本门删陈旧自报）
            }
            RestaurantCoreBlockEntity core = OtcPairing.wingCoreOf(level, machinePos);
            if (!OtcPairing.isLockedPairing(core, machinePos)) {
                continue; // 锁定判据=T-A/F-8314 谓词单源（未配对/非本机锁定=纯前置店，全桥总开关；WP9a）
            }
            RestaurantKey shopKey = core.getRestaurant();
            if (shopKey == null || !shopKey.equals(menuKey)) {
                continue;
            }
            hit = machine;
            matches++;
        }
        if (matches > 1) {
            warnThrottled(level, 0L, "bell-key-ambiguous",
                    "铃单改道同键 {} 台配对机歧义（宁免费不错账），拒改道走前置原样：menu={}",
                    matches, menuKey);
            return null;
        }
        return matches == 1 ? hit : null;
    }

    /**
     * 操作台发现（执行位语义——补货卡 mrb_exec 锚=捕获执行位，WP10 换形）：账本 COUNTERTOP
     * 在册位取「已载∧TakeoutBox 在位∧槽 0 空（OTC 纸专槽）」距机最近者。全不满足=null。
     */
    @Nullable
    private static TakeoutBoxBlockEntity resolveCounter(ServerLevel level, OrderMachineBlockEntity machine,
                                                        ShopLedger ledger) {
        BlockPos machinePos = machine.getBlockPos();
        TakeoutBoxBlockEntity best = null;
        double bestDist = Double.MAX_VALUE;
        for (Long posLong : ledger.positionsOfKind(OtcStorage.ShopBlockKind.COUNTERTOP.ledgerKey())) {
            BlockPos pos = BlockPos.of(posLong);
            if (!level.isLoaded(pos)
                    || !(level.getBlockEntity(pos) instanceof TakeoutBoxBlockEntity counter)) {
                continue; // 陈旧在册位=事件重记面自愈（LedgerReconciler 校对），本口跳过
            }
            if (counter.getItems().isEmpty() || !counter.getItems().get(0).isEmpty()) {
                continue; // 槽 0=OTC 纸专槽（宿主 RestockOrderProcessor satisfiedOf 同口径），被占=不可插
            }
            double dist = pos.distSqr(machinePos);
            if (dist < bestDist) {
                best = counter;
                bestDist = dist;
            }
        }
        return best;
    }

    private static String throttleKey(ServerLevel level, long posLong, String cause) {
        return RuntimeState.shopKey(level.dimension().location().toString(), posLong) + "|bell|" + cause;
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
