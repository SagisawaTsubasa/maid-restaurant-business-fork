package com.icewolf.maidrestaurant.business.adapter.compat.otc;

import cn.breezeth.ordertocook.api.OrderLifecycleApi;
import cn.breezeth.ordertocook.api.PhysicalRestaurantCompatApi;
import cn.breezeth.ordertocook.block.entity.OrderMachineBlockEntity;
import cn.breezeth.ordertocook.core.OrderGenerator;
import cn.breezeth.ordertocook.util.DataCompat;
import com.icewolf.maidrestaurant.business.adapter.ledger.PlayerOrderPayment;
import com.icewolf.maidrestaurant.business.domain.RuntimeState;
import com.mastermarisa.maid_restaurant.blockentity.OrderBellBlockEntity;
import com.mastermarisa.maid_restaurant.blockentity.RestaurantCoreBlockEntity;
import com.mastermarisa.maid_restaurant.core.request.ServingRequest;
import com.mastermarisa.maid_restaurant.data.menu.OrderEntry;
import com.mastermarisa.maid_restaurant.data.restaurant.RestaurantKey;
import com.mastermarisa.maid_restaurant.item.BellMenuItem;
import java.util.LinkedHashMap;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.wrapper.InvWrapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 铃单改道（WP5——机制 5 乙方案「铃单真 OTC 单付费线」，2026-11-26 用户裁；宿主拦截=
 * adapter.mixin.BellMenuItemMixin BellMenuItem.useOn HEAD）：女仆营业模式下订单铃提交
 * 改道——直调 OrderGenerator 生成入口（全 public static，调用≠复刻）产真 OTC 外卖单，
 * 买家扣款托管（PlayerOrderPayment.escrowOrder）+纸进打单机走机线；未配对店原样放行=
 * 纯前置铃免费（全桥总开关语义）。本类另承载买家拆包确认面（{@link #tryUnpackBellPackage}，
 * 宿主=TakeoutBagItemMixin use/interactLivingEntity HEAD）——V4.1 unpack+tryCompleteV4
 * 直迁裁形（成品交付+托管确认+emit COMPLETED 店主到账）。R1-fix 主题 A（F-8228）：
 * 拆包 emit world=<b>托管条目 machineDim 解析</b>（原=买家当前维，跨维命中错店——R16
 * 违反收口），袋面识别改 {@link PlayerOrderPayment#isActivePackage}（袋面维度匹配门——
 * orderId 全局键 vs per-level 分配撞键误认领防线）。
 *
 * <p>两处订正（机制 5 铃单定案）：①FoodList 按玩家所选覆写（generateWalkInOrder 的
 * generateFoodList 受单型档随机裁剪，与铃单选择无关）；②targets 五字段覆写 Delivery/
 * delivery_pos/delivery_dist/Order_Type+Prestige=recalcPrestigeFromNbt 重算——delivery_pos
 * 源=铃 BE targets（买家持铃物品预选点、放置时写入 BE——OrderBellItem.onItemUseFirst
 * :35-68+updateCustomBlockEntityTag 实证，「铃 targets=选点对应物已有」），空 targets
 * 回落铃块自身位（DEBUG 留痕）。机字段三件（order_machine.id/pos_long/dimension）随
 * 直插自补（镜像 OTC 接单槽 onTake 盖章成法 OrderMachineScreenHandler——fork 直插不经
 * GUI，缺章则袋面机址失传=截断/事件路由不可达）。</p>
 *
 * <p>资金面（乙方案三腿腿 1）：价格=覆写后 Prestige（recalcPrestigeFromNbt 重算值——
 * OTC 算价单源复用）；扣款托管=PlayerOrderPayment.escrowOrder（买家扣款+店账挂账+托管
 * entry 三写一体）；过期基准=主世界 gameTime+订单时长（escrowOrder 契约 F-448，维度
 * 独立休眠漂移面）。拆包确认（腿 2）=isActivePackage 识别门→canUnpack 门→店维可解析门
 * （A3 拒拆——settle 前置读取，不可解析=条目保留走超时退款闭环）→FoodList 空档拒拆
 * （D2——settle/emit/shrink 三不）→settle→成品交付→emit COMPLETED（shopLevel=店维；
 * Router 入口 3=店账收益化+撤纸 cancel——双口幂等互不重复计账）；腿 3 退款=超时扫描/
 * 失败腿自持（WP3 落位，本类零涉）。原生 OTC 袋（无托管 entry 或袋面维不符）不拦=原样
 * 放行。</p>
 */
public final class BellOrderRedirect {

    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/BellOrderRedirect");

    /**
     * 铃单订单时长（tick）——OrderGenerator.generateWalkInOrder :47 durationTicks=12000L
     * 硬编码（walk-in 档 urgent 恒真），escrow 过期基准按同时长+主世界时钟重算（F-448）。
     * shortcut: 若 OTC 未来开放时长参数面，改读订单 ExpiryTick 差值
     */
    private static final long ORDER_DURATION_TICKS = 12000L;

    private static final long THROTTLE_INTERVAL_TICKS = 1200L;

    /**
     * 铃单袋标记键（R18 键面单源——augment 写入面 TakeoutBoxBlockEntityMixin/客户端识别读面
     * TakeoutBagItemMixin 共用；V4.1 PLAYER_PACKAGE 标记的 V5 等价物：客户端无托管台账，
     * 袋面标记=唯一客户端可读识别面）。
     */
    public static final String TAG_BELL_PACKAGE = "mrb_bell_package";

    private BellOrderRedirect() {
    }

    // ============ 腿 1：铃单提交改道（BellMenuItemMixin.useOn HEAD 调入）============

    /**
     * useOn 改道口。返回 null=不拦截（回落前置原生铃线：客户端/未绑店菜单/OTC 总闸关/
     * <b>非订单铃点击</b>/本店未配对——五类原样放行面；非订单铃回落=原生 FAIL+清菜单+
     * 提示，C1/F-8230 恢复原生「点的是订单铃」前置防任意方块右击产单扣款）；非 null=
     * 已改道（宿主以本结果短路原生路径）。
     */
    @Nullable
    public static InteractionResult handleUseOn(UseOnContext context) {
        Level level = context.getLevel();
        if (level.isClientSide() || !(context.getPlayer() instanceof ServerPlayer buyer)) {
            return null; // 客户端预测回落原生（原生 useOn 动作体=ServerPlayer 门内，客户端空转）
        }
        if (!OtcCompat.LOADED) {
            return null;
        }
        // C1（F-8230）：非订单铃=回落原生（原生 :79-86 同款判据——任意方块右击不再触发
        // 产单/算价/扣款/插纸链；getBlockEntity 对玩家正点击的已载区块无同步加载面）
        if (!(level.getBlockEntity(context.getClickedPos()) instanceof OrderBellBlockEntity)) {
            return null;
        }
        ItemStack stack = context.getItemInHand();
        RestaurantKey restaurant = BellMenuItem.getRestaurantKey(stack);
        if (restaurant == null || restaurant.isEmpty()) {
            return null; // 未绑店菜单=纯前置面
        }
        OrderMachineBlockEntity machine = resolvePairedMachine((ServerLevel) level, restaurant);
        if (machine == null) {
            return null; // 本店未配对=纯前置铃免费（全桥总开关，静默放行=规格口径）
        }
        return redirect((ServerLevel) level, buyer, stack, machine, context.getClickedPos());
    }

    /**
     * 改道执行：选菜校验→纸槽空位预检（扣款前）→直调产单→两处订正+机字段盖章→价格
     * 重算→扣款托管→纸进打单机→清铃菜单→成功消息。任一步失败=响面消息+FAIL（扣款前
     * 失败零资金动作；扣款后失败不可达——托管/插纸均主线程同拍顺序面）。
     */
    private static InteractionResult redirect(ServerLevel level, ServerPlayer buyer, ItemStack stack,
                                              OrderMachineBlockEntity machine, BlockPos bellPos) {
        LinkedHashMap<String, Integer> foods = extractFoods(level, bellPos, BellMenuItem.getOrderEntries(stack));
        if (foods.isEmpty()) {
            buyer.displayClientMessage(Component.translatable(
                    "message.business.order.empty").withStyle(ChatFormatting.RED), false);
            return InteractionResult.FAIL;
        }
        int freeSlot = firstEmptyPaperSlot(machine);
        if (freeSlot < 0) {
            buyer.displayClientMessage(Component.translatable(
                    "message.business.order.machine_full").withStyle(ChatFormatting.RED), false);
            return InteractionResult.FAIL;
        }
        int machineLevel = machine.snapshotStats().level();
        ItemStack order = OrderGenerator.generateWalkInOrder(level, machine.getBlockPos(),
                machineLevel, level.getGameTime(), buyer.getGameProfile().getName());
        CompoundTag nbt = DataCompat.copy(order);
        String orderId = nbt == null ? "" : nbt.getString("OrderId");
        if (nbt == null || orderId.isEmpty()) {
            LOGGER.error("[mrb] 铃单产单失败（OrderGenerator 返回面缺 OrderId——上游漂移信号），拒单零扣款：buyer={}",
                    buyer.getGameProfile().getName());
            buyer.displayClientMessage(Component.translatable(
                    "message.business.order.price_fail").withStyle(ChatFormatting.RED), false);
            return InteractionResult.FAIL;
        }
        // 订正①：FoodList 按玩家所选覆写
        CompoundTag foodTag = new CompoundTag();
        foods.forEach(foodTag::putInt);
        nbt.put("FoodList", foodTag);
        // 订正②：targets 五字段覆写（delivery_pos=铃 BE targets 首点，空=铃块自身位）
        nbt.putBoolean("Delivery", true);
        BlockPos deliveryPos = deliveryPointOf(level, bellPos);
        CompoundTag dpTag = new CompoundTag();
        dpTag.putInt("x", deliveryPos.getX());
        dpTag.putInt("z", deliveryPos.getZ());
        nbt.put("delivery_pos", dpTag);
        BlockPos origin = PhysicalRestaurantCompatApi.toWorldPosition(level, machine.getBlockPos());
        int dx = deliveryPos.getX() - origin.getX();
        int dz = deliveryPos.getZ() - origin.getZ();
        int dist = (int) Math.round(Math.sqrt((double) dx * dx + (double) dz * dz));
        nbt.putInt("delivery_dist", dist);
        nbt.putInt("Order_Type", dist); // OTC generateRandomOrder 同式：delivery 时 Order_Type=delivery_dist
        // 机字段盖章（镜像接单槽 onTake——fork 直插不经 GUI，缺章=袋面机址失传）
        nbt.putInt("order_machine.id", machine.ensureMachineId(level));
        nbt.putLong("order_machine.pos_long", machine.getBlockPos().asLong());
        nbt.putString("order_machine.dimension", level.dimension().location().toString());
        // 价格=覆写后 Prestige 重算（OTC 算价单源复用；≤0=算价失败拒单）
        int price = OrderGenerator.recalcPrestigeFromNbt(nbt, machineLevel);
        if (price <= 0) {
            buyer.displayClientMessage(Component.translatable(
                    "message.business.order.price_fail").withStyle(ChatFormatting.RED), false);
            return InteractionResult.FAIL;
        }
        nbt.putInt("Prestige", price);
        DataCompat.set(order, nbt);
        // 扣款托管（腿 1——买家扣款+店账挂账+托管 entry；false=余额不足/重复单/挂账拒）
        long expiry = level.getServer().overworld().getGameTime() + ORDER_DURATION_TICKS;
        if (!PlayerOrderPayment.escrowOrder(level, buyer, orderId, price, 0, machine, expiry)) {
            buyer.displayClientMessage(Component.translatable(
                    "message.business.order.not_enough_money", price).withStyle(ChatFormatting.RED), false);
            return InteractionResult.FAIL;
        }
        // 纸进打单机（空位已预检——主线程同拍无竞争）；setChanged=入册（600t 校对对账兜底）
        machine.getItems().set(freeSlot, order);
        machine.setChanged();
        BellMenuItem.clearOrderEntries(stack);
        buyer.displayClientMessage(Component.translatable(
                "message.business.order.placed", price).withStyle(ChatFormatting.GREEN), false);
        LOGGER.info("[mrb] 铃单改道成交（真 OTC 单+扣款托管+纸进打单机）：orderId={} buyer={} price={} machine={} foods={}",
                orderId, buyer.getGameProfile().getName(), price,
                machine.getBlockPos().toShortString(), foods);
        return InteractionResult.SUCCESS;
    }

    // ============ 腿 2：买家拆包确认（TakeoutBagItemMixin use/interactLivingEntity HEAD 调入）============

    /**
     * 买家拆包确认（潜行+右键；V4.1 unpack :470-505 直迁裁形）。返回 false=非铃单袋
     * （isActivePackage 否=原生袋放行不拦——袋面维度匹配门）；true=铃单袋已拦（可拆=
     * 拆包吞袋；不可拆=失效消息+消费本次点击防过期袋被吃）。资金序（R1-fix A/D 重排）：
     * isActivePackage 识别（袋面维匹配）→canUnpack 门→店维可解析门（A3/F-8228：settle
     * <b>前置读取</b> machineDim 解析 ServerLevel，不可解析=拒拆保条目走超时退款闭环
     * ——settle 即删全局条目，删后再拒=条目亡逸）→FoodList 空档门（D2/F-8231：空/
     * 坏 foods=拒拆三不——不结算不收益化不吞袋）→settle→成品交付→emit COMPLETED
     * （shopLevel=条目 machineDim 解析维——R16 收口；Router 入口 3=店账收益化+撤纸
     * cancel——OTC emit 侧自带 listener 隔离+Router entryGuard+completed-gate 托管门
     * 三防，外层再 try/ERROR）。
     */
    public static boolean tryUnpackBellPackage(ServerLevel level, ServerPlayer buyer, ItemStack bag) {
        if (bag.isEmpty() || !buyer.isShiftKeyDown()) {
            return false;
        }
        CompoundTag nbt = DataCompat.copy(bag);
        if (nbt == null) {
            return false;
        }
        String orderId = nbt.getString("OrderId");
        if (orderId.isEmpty()) {
            return false;
        }
        String bagDim = nbt.getString("order_machine.dimension");
        PlayerOrderPayment escrow = PlayerOrderPayment.get(level.getServer());
        if (!escrow.isActivePackage(orderId, bagDim)) {
            return false; // 原生 OTC 袋（无托管 entry 或袋面维不符=跨维撞键误认领防线）=原样放行
        }
        long now = level.getServer().overworld().getGameTime();
        if (!escrow.canUnpack(orderId, now)) {
            buyer.displayClientMessage(Component.translatable(
                    "message.business.order.package_invalid").withStyle(ChatFormatting.RED), false);
            return true;
        }
        if (nbt.getBoolean("PlayerUnpacked")) {
            return true; // 已拆幂等闸（同拍双触发防御——袋随首个拆包 shrink 消亡）
        }
        // A3（F-8228）：emit world 收口前置——店维不可解析（machineDim 坏串/维度不在册）=
        // 拒拆（settle 前置读取：settle 即删全局条目，删后再拒=条目亡逸；不 settle 不交付
        // 不 shrink——托管条目原样保留，超时扫描退款腿自持=R2-fix D 既定闭环）
        String machineDim = escrow.machineDimOf(orderId);
        ServerLevel shopLevel = PlayerOrderPayment.levelByDim(level.getServer(), machineDim);
        if (shopLevel == null) {
            String key = RuntimeState.shopKey(machineDim, 0L) + "|unpack-dim-gone";
            if (RuntimeState.get().shouldLog(key, level.getGameTime(), THROTTLE_INTERVAL_TICKS)) {
                LOGGER.warn("[mrb] 铃单拆包店维不可解析（machineDim 坏串/维度不在册——拒拆保条目走退款闭环）：orderId={} dim={}",
                        orderId, machineDim);
            }
            buyer.displayClientMessage(Component.translatable(
                    "message.business.order.dim_mismatch").withStyle(ChatFormatting.RED), false);
            return true;
        }
        // D2（F-8231）：settle 前校验拒拆——FoodList 空/坏档（上游打包面漂移信号）时
        // 三不（不结算不收益化不吞袋）；条目保留→PACKED 态既有半退语义（超时扫描承接）
        CompoundTag foodList = nbt.contains("FoodList", CompoundTag.TAG_COMPOUND)
                ? nbt.getCompound("FoodList") : new CompoundTag();
        if (foodList.getAllKeys().isEmpty()) {
            LOGGER.error("[mrb] 铃单袋 FoodList 空/坏档（上游打包面漂移信号——拒拆走退款闭环）：orderId={} buyer={}",
                    orderId, buyer.getGameProfile().getName());
            buyer.displayClientMessage(Component.translatable(
                    "message.business.order.package_corrupt").withStyle(ChatFormatting.RED), false);
            return true;
        }
        PlayerOrderPayment.Entry entry = escrow.settle(orderId);
        if (entry == null) {
            // 并发双拆防御面（canUnpack 与 settle 间理论不可达——同 tick 主线程串行）：
            // 响 ERROR 留痕+消费点击，防「门过而条目已亡」的静默吞点击
            LOGGER.error("[mrb] 拆包确认条目缺失（canUnpack 与 settle 竞态窗口外漂移信号）：orderId={} buyer={}",
                    orderId, buyer.getGameProfile().getName());
            return true;
        }
        // 成品交付（V4.1 :487-494 直迁：FoodList→买家背包，溢出掉脚下——R13 守恒）
        for (String key : foodList.getAllKeys()) {
            ResourceLocation rl = ResourceLocation.tryParse(key);
            if (rl == null || !BuiltInRegistries.ITEM.containsKey(rl)) {
                continue;
            }
            int count = foodList.getInt(key);
            if (count <= 0) {
                continue;
            }
            ItemStack give = new ItemStack(BuiltInRegistries.ITEM.get(rl), count);
            ItemStack rem = ItemHandlerHelper.insertItemStacked(
                    new InvWrapper(buyer.getInventory()), give, false);
            if (!rem.isEmpty()) {
                Block.popResource(level, buyer.blockPosition(), rem);
            }
        }
        level.playSound(null, buyer.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.4F, 1.2F);
        nbt.putBoolean("PlayerUnpacked", true);
        DataCompat.set(bag, nbt);
        // 店主到账=emit COMPLETED（Router 入口 3：onOrderCompleted 挂账转收益+withdrawForMachine
        // 撤纸 cancel——双口幂等互不重复计账，PlayerOrderPayment.settle 只删托管条目）。
        // emit world=shopLevel（A4/F-8228：条目 machineDim 解析维——买家跨维拆包时店账/
        // 撤纸/客位全命中正确店）；emit 必须先于 shrink（emit 对空 stack 早退=跳过，
        // OrderLifecycleApi.emit :32-39 实证）
        try {
            OrderLifecycleApi.emit(OrderLifecycleApi.Type.COMPLETED, shopLevel, buyer, bag);
        } catch (Throwable t) {
            // 错误必须响：emit 三重兜底仍炸=上游漂移信号（店账挂账行滞留=超时扫描不达，
            // 手动对账面）——ERROR 留痕不停机
            LOGGER.error("[mrb] 铃单拆包 COMPLETED emit 异常（店账挂账转收益未达——需人工对账）：orderId={}",
                    orderId, t);
        }
        bag.shrink(1);
        buyer.displayClientMessage(Component.translatable(
                "message.business.order.unpacked", orderId).withStyle(ChatFormatting.GREEN), false);
        LOGGER.info("[mrb] 铃单拆包确认（托管结算+成品交付+COMPLETED 收益化）：orderId={} buyer={} amount={} shopKey={}",
                orderId, buyer.getGameProfile().getName(), entry.amount,
                RuntimeState.shopKey(entry.machineDim, entry.machinePos));
        return true;
    }

    // ============ 内部面 ============

    /**
     * 店机解析（RestaurantKey→配对机；同维在册机扫描 core.getRestaurant 精确匹配+otc_paired
     * 门——铃→店关系经 RestaurantKey 值相等，与铃块位置无关）。多匹配=归属歧义 WARN 拒
     * （R2-fix A 宁丢不误写同族——改道会写该店资金面，歧义面禁自选）；零匹配=null（调用方
     * 原样放行）。
     */
    @Nullable
    private static OrderMachineBlockEntity resolvePairedMachine(ServerLevel level, RestaurantKey restaurant) {
        String dimension = level.dimension().location().toString();
        OrderMachineBlockEntity match = null;
        int matches = 0;
        for (Long machinePosLong : RuntimeState.get().machinePositionsIn(dimension)) {
            BlockPos machinePos = BlockPos.of(machinePosLong);
            if (!level.isLoaded(machinePos)
                    || !(level.getBlockEntity(machinePos) instanceof OrderMachineBlockEntity machine)) {
                continue;
            }
            if (!(level.getBlockEntity(OtcPairing.corePosOf(machinePos)) instanceof RestaurantCoreBlockEntity core)
                    || !core.getPersistentData().getBoolean(OtcPairing.TAG_OTC_PAIRED)) {
                continue;
            }
            if (!restaurant.equals(core.getRestaurant())) {
                continue;
            }
            match = machine;
            matches++;
        }
        if (matches > 1) {
            String key = RuntimeState.shopKey(dimension, restaurant.owner().hashCode()) + "|bell-multi-machine";
            if (RuntimeState.get().shouldLog(key, level.getGameTime(), THROTTLE_INTERVAL_TICKS)) {
                LOGGER.warn("[mrb] 铃单店机解析歧义（同店键 {} 台配对机在册，拒改道防错店）：restaurant={} dim={}",
                        matches, restaurant.name(), dimension);
            }
            return null;
        }
        return match;
    }

    /**
     * 选菜提取（OrderEntry→成品 id+份数；RecipeInfo.output=前置菜单成品成法单源——坏单条
     * 跳过+WARN 留痕。D3/F-8235：两处静默 continue 补节流 WARN（javadoc 承诺兑现——
     * null/无菜/份数≤0=「条目无效跳过」；output 空=「条目无成品跳过」；键=extract-skip
     * 节流；部分坏条=玩家选菜被静默删+按删后重算价的病灶除根）。
     */
    private static LinkedHashMap<String, Integer> extractFoods(ServerLevel level, BlockPos bellPos,
                                                               List<OrderEntry> entries) {
        LinkedHashMap<String, Integer> foods = new LinkedHashMap<>();
        if (entries == null) {
            return foods;
        }
        String throttleKey = RuntimeState.shopKey(level.dimension().location().toString(), bellPos.asLong())
                + "|extract-skip";
        int index = 0;
        for (OrderEntry entry : entries) {
            if (entry == null || entry.getEntry() == null || entry.getCount() <= 0) {
                if (RuntimeState.get().shouldLog(throttleKey, level.getGameTime(), THROTTLE_INTERVAL_TICKS)) {
                    LOGGER.warn("[mrb] 铃单选菜条目无效跳过（null/无菜/份数≤0）：index={} count={}",
                            index, entry == null ? -1 : entry.getCount());
                }
                continue;
            }
            try {
                ItemStack out = entry.getEntry().getInfo().output();
                if (out.isEmpty()) {
                    if (RuntimeState.get().shouldLog(throttleKey, level.getGameTime(), THROTTLE_INTERVAL_TICKS)) {
                        LOGGER.warn("[mrb] 铃单选菜条目无成品跳过（菜单结构漂移）：index={} count={}",
                                index, entry.getCount());
                    }
                    continue;
                }
                ResourceLocation id = BuiltInRegistries.ITEM.getKey(out.getItem());
                foods.merge(id.toString(), entry.getCount(), Integer::sum);
            } catch (RuntimeException bad) {
                LOGGER.warn("[mrb] 铃单选菜条目解析失败（坏单条跳过——NBT 篡改或前置菜单结构漂移）：count={}",
                        entry.getCount(), bad);
            }
            index++;
        }
        return foods;
    }

    /** 铃 BE targets 首点（空回落铃块自身位 DEBUG 留痕——「铃 targets=选点对应物已有」兜底面）。 */
    private static BlockPos deliveryPointOf(ServerLevel level, BlockPos bellPos) {
        if (level.getBlockEntity(bellPos) instanceof OrderBellBlockEntity bell
                && !bell.getTargets().isEmpty()) {
            ServingRequest.Target first = bell.getTargets().get(0);
            if (first != null) {
                return first.pos();
            }
        }
        if (RuntimeState.get().shouldLog(RuntimeState.shopKey(
                level.dimension().location().toString(), bellPos.asLong()) + "|bell-no-target",
                level.getGameTime(), THROTTLE_INTERVAL_TICKS)) {
            LOGGER.debug("[mrb] 铃 BE 无预选点（回落铃块自身位为送达点）：bell={}", bellPos.toShortString());
        }
        return bellPos;
    }

    /** 打单机纸槽首个空位（无空位=-1——扣款前预检拒单防「扣款后无处放纸」）。 */
    private static int firstEmptyPaperSlot(OrderMachineBlockEntity machine) {
        NonNullList<ItemStack> slots = machine.getItems();
        for (int i = 0; i < slots.size(); i++) {
            if (slots.get(i).isEmpty()) {
                return i;
            }
        }
        return -1;
    }
}
