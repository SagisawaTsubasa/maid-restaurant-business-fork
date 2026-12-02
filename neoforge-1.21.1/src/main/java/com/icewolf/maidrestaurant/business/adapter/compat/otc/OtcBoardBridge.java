package com.icewolf.maidrestaurant.business.adapter.compat.otc;

import cn.breezeth.ordertocook.api.MenuFoodCompatApi;
import cn.breezeth.ordertocook.block.entity.BoardBlockEntity;
import cn.breezeth.ordertocook.block.entity.OrderMachineBlockEntity;
import cn.breezeth.ordertocook.registry.ModBlocks;
import com.icewolf.maidrestaurant.business.MaidRestaurantBusiness;
import com.icewolf.maidrestaurant.business.domain.RuntimeState;
import com.mastermarisa.maid_restaurant.item.CookingGuideItem;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * OTC 立牌桥（WP10 设计补全·立牌桥五拍板 2026-12-02 用户裁——OTC 菜↔前置菜谱映射面单源）：
 * ①指南可入立牌模板位=MenuFoodCompatApi 菜单兼容规则（指南→其成品菜营养，tryAddTemplate
 * 营养门与 ORDER_GENERATION 菜单面同源放行——BoardBlockEntity.tryAddTemplate :166-170
 * nutritionOf(source)>0 门实证）+BoardBlockEntityMixin 指南插入分支（同成品唯一配方互斥）
 * ；②同成品唯一配方互斥=插入时查同成品已有指南即拒（mixin 分支，BoardScreenHandler
 * clickMenuButton id 0..35→tryAddTemplate 单点实证）；③渲染成品信息=BoardScreenMixin
 * （drawItemSlots renderItem 单锚换成品栈）；④定位=注册在 OTC 打单机里的立牌（OTC 原生
 * 绑定面 boundBoardPos——OrderMachineBlockEntity ensureBoundBoard 私有 :591-612，NBT 键
 * "order_machine.bound_board_pos" :166/:201 实证；零新增登记零半径扫，本类只读绑定结果）
 * ；⑤操作流按 OTC 立牌原生交互（零拦截零改面）。
 *
 * <p>绑定面读法（无公开 getter 实证——grep 全类零 getBoundBoard* BE 形）：打单机
 * {@code saveWithFullMetadata}（vanilla BlockEntity 公开序列化面，ScheduleBoardBlockEntity
 * getUpdateTag 同族 saveWithoutMetadata 先例）读 NBT 键取绑定 pos——键属 OTC 换版漂移面，
 * 值缺省（MIN_VALUE/键缺/位上非立牌）一律=null→调用方无指南拒绝臂（禁半径扫兜底，
 * 用户拍板④）。采集时点=纸入执行位（罕见路径），整 BE 序列化开销可接受。</p>
 */
public final class OtcBoardBridge {

    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/OtcBoardBridge");

    /** OTC 打单机绑定立牌 posLong NBT 键（OrderMachineBlockEntity saveAdditional :166 字面单源）。 */
    public static final String TAG_BOUND_BOARD = "order_machine.bound_board_pos";

    /** 菜单兼容规则 id（MenuFoodCompatApi.register 同 id 重复抛——每 JVM 一次装配面）。 */
    private static final ResourceLocation MENU_RULE_ID = ResourceLocation.fromNamespaceAndPath(
            MaidRestaurantBusiness.MOD_ID, "cooking_guide");

    private static final long WARN_INTERVAL_TICKS = 1200L;

    private OtcBoardBridge() {
    }

    /**
     * 菜单兼容规则注册（OtcSetup 组合根 enqueueWork 串行域调入，每 JVM 一次）：带配方
     * 烹饪指南→其成品菜营养（ALLOW）——立牌模板营养门（MENU）与 OTC 菜单面
     * （ORDER_GENERATION：getMenuFoodsForBoardPos :633-651 resolve(s, ORDER_GENERATION)
     * 过滤实证）同源放行，指南菜进 NPC 菜单=桥面全通；无配方指南/成品无营养=DENY；
     * 非指南=null（PASS→原生默认 FOOD 判定零影响）。
     */
    public static void registerMenuRule() {
        MenuFoodCompatApi.register(MENU_RULE_ID, 0, (stack, context) -> {
            if (!(stack.getItem() instanceof CookingGuideItem)) {
                return null;
            }
            String dishId = OtcRestockCards.guideOutputId(stack);
            if (dishId == null) {
                return MenuFoodCompatApi.Result.deny();
            }
            ResourceLocation dishKey = ResourceLocation.tryParse(dishId);
            if (dishKey == null || !BuiltInRegistries.ITEM.containsKey(dishKey)) {
                return MenuFoodCompatApi.Result.deny();
            }
            ItemStack dish = new ItemStack(BuiltInRegistries.ITEM.get(dishKey));
            FoodProperties food = dish.get(DataComponents.FOOD);
            int nutrition = food == null ? 0 : food.nutrition();
            return nutrition > 0 ? MenuFoodCompatApi.Result.allow(nutrition) : MenuFoodCompatApi.Result.deny();
        });
        LOGGER.info("[mrb] 立牌桥菜单兼容规则已注册（cooking_guide→成品菜营养，MENU/ORDER_GENERATION 全通）");
    }

    /**
     * 立牌桥查表：打单机绑定立牌（OTC 原生绑定结果直读）上查成品=dishId 的带配方指南，
     * 返回指南栈副本（补货卡格 1 装载体）。无绑定立牌/立牌缺位/无该菜指南=null
     * （调用方捕获拒绝臂节流 WARN——真机「女仆不动」根因候选的观测面）。
     */
    @Nullable
    public static ItemStack findGuideForDish(ServerLevel level, OrderMachineBlockEntity machine,
                                             String dishId) {
        BoardBlockEntity board = boundBoardOf(level, machine);
        if (board == null) {
            debugThrottled(level, machine.getBlockPos().asLong(), "board-absent",
                    "打单机无绑定立牌（OTC 原生绑定面未命中/位上非立牌），查表跳过：machine={}",
                    machine.getBlockPos().toShortString());
            return null;
        }
        for (ItemStack template : board.getItems()) {
            if (!(template.getItem() instanceof CookingGuideItem)) {
                continue;
            }
            String outputId = OtcRestockCards.guideOutputId(template);
            if (dishId.equals(outputId)) {
                return template.copy();
            }
        }
        return null;
    }

    /**
     * 指南栈→成品菜 Item 查表（WP11 主题④ FoodList 翻译面：getMenuFoodsForBoardPos 收录点
     * 模板栈→成品 id 单点，OrderMachineFoodListMixin 消费）。查表判据委托 {@link
     * OtcRestockCards#guideOutputId}（recipe_root ingredient 首样品注册键单源）+本类
     * registerMenuRule 同款成品解析三步（tryParse/containsKey/get——解析字面与菜单规则同源
     * 防两处漂移）。非指南/无配方/成品键未注册=null（调用方回落原 Item=原生语义零影响，
     * 禁自造 AIR——收录点营养门已滤无配方指南，本 null 臂=纯防御防换版漂移）。
     */
    @Nullable
    public static Item dishItemOfGuide(ItemStack stack) {
        if (!(stack.getItem() instanceof CookingGuideItem)) {
            return null;
        }
        String dishId = OtcRestockCards.guideOutputId(stack);
        if (dishId == null) {
            return null;
        }
        ResourceLocation dishKey = ResourceLocation.tryParse(dishId);
        if (dishKey == null || !BuiltInRegistries.ITEM.containsKey(dishKey)) {
            return null;
        }
        return BuiltInRegistries.ITEM.get(dishKey);
    }

    /**
     * 打单机绑定立牌直读（类注绑定面读法）：NBT 键缺省/键值 MIN_VALUE/位上非立牌 BE=null。
     * 纯读面（saveWithFullMetadata 无副作用——vanilla 序列化）。
     */
    @Nullable
    public static BoardBlockEntity boundBoardOf(ServerLevel level, OrderMachineBlockEntity machine) {
        CompoundTag saved = machine.saveWithFullMetadata(level.registryAccess());
        if (!saved.contains(TAG_BOUND_BOARD, CompoundTag.TAG_LONG)) {
            return null;
        }
        long posLong = saved.getLong(TAG_BOUND_BOARD);
        if (posLong == Long.MIN_VALUE) {
            return null;
        }
        BlockPos pos = BlockPos.of(posLong);
        if (!level.isLoaded(pos)) {
            return null; // F-7977 纯查询闸
        }
        if (level.getBlockState(pos).getBlock() != ModBlocks.BOARD.get()) {
            return null; // 绑定漂移（立牌已拆）——OTC ensureBoundBoard 200t 重扫自愈面，fork 不代扫
        }
        return level.getBlockEntity(pos) instanceof BoardBlockEntity board ? board : null;
    }

    private static void debugThrottled(ServerLevel level, long posLong, String cause, String format, Object... args) {
        String key = RuntimeState.shopKey(level.dimension().location().toString(), posLong) + "|board|" + cause;
        if (RuntimeState.get().shouldLog(key, level.getGameTime(), WARN_INTERVAL_TICKS)) {
            LOGGER.debug("[mrb] " + format, args);
        }
    }
}
