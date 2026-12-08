package com.icewolf.maidrestaurant.business.adapter.mixin;

import cn.breezeth.ordertocook.block.entity.OrderMachineBlockEntity;
import com.icewolf.maidrestaurant.business.domain.RuntimeState;
import com.mastermarisa.maid_restaurant.item.CookingGuideItem;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * OTC FoodList 翻译面（WP11 行为面对拍批①，2026-12-02 用户裁；与 Neo 线同面单源）：
 * 宿主=OrderMachineBlockEntity 私有静态 getMenuFoodsForBoardPos(ServerLevel,long)——
 * 立牌模板→NPC 菜单 foods 表<b>唯一收录点</b>（getMenuFoods 实例形/getMenuFoodsForMachine
 * /getBoundBoardMenuFoods 三入口全汇此点，1.3.6 forge jar javap 调用图实证）。收录循环
 * 恒以模板栈原件 id 入表（字节码 :140-150 foods.add(stack.getItem()) 单点）——烹饪指南
 * 栈入表即 maid_restaurant:cooking_guide（真机 dd000010 foods={cooking_guide=2} 卡死捕获
 * 链根因；营养兼容规则只管营养放行不管 id 翻译）。本臂 @Redirect 该收录点唯一
 * ItemStack.getItem() 调用：指南栈→其配方成品首样品 id（CookingGuideItem.getRecipeIngredient
 * 样品集首样品——BoardScreenMixin 渲染面同构取面），其余栈原样直呼零干涉。下游自愈=
 * 订单纸显示/捕获建卡（OrderTranslator.readFoodList 菜键）/OTC 原生 PACK 判定/REWARD
 * 赏金饿度全面拿到成品 id。
 *
 * <p>回落语义（施工定·申报面）：指南无配方/样品集空=回原件 id（宁回原件保下游可见，
 * 禁静默丢菜——收录点恒 add 不缺席）+节流 WARN 可见（|menufood|miss 键面）；翻译执行体
 * 异常=钩级 Throwable 包裹回原件 id+节流 ERROR（|menufood|crash 键面——RestaurantCoreTick
 * 钩级隔离同形，第三方 API 调用面不穿链崩服）。miss 臂可达性前提（T7'/F-9227 申报补句）：
 * 默认配置（OTC custom_menu 不含 cooking_guide）下不可达（上游营养闸同条件拦截）；
 * custom_menu 配营养可绕规则使其可达→回原件 id 入 foods 表（dd000010 链）。唯一锚面：
 * 宿主方法内 getItem 恰 1 处（字节码 :144 实证——omc-forge-bytecode.txt，@Redirect 无多义）。</p>
 *
 * <p>R10 对拍换形登记（Forge 1.20.1，D2 锚全量重取禁沿用 Neo 行号）：宿主方法=OTC 自有
 * 成员生产保原名（remap=false，TakeoutBagItem/BoardScreen 同轨）；@At vanilla 锚 getItem
 * 生产 SRG=m_41720_（build/createMcpToSrg/output.tsrg :151138 实证——refmap 手写双段条目，
 * WP4 通道；dev official 名=refmap 候选不命中回退注记原串不受影响）。营养门 prerequisite=
 * OtcBoardBridge.registerMenuRule（拍板①营养面本批同批落位——无规则时 resolve 默认路径
 * DENY 指南，收录点前已过滤，本臂翻译面无活水：mfc-api-forge-bytecode.txt resolve 字节码
 * :161-199 实证）。R7：本包=mixin 声明包禁区，禁留非 mixin 类。</p>
 */
@Mixin(value = OrderMachineBlockEntity.class, remap = false)
public abstract class OrderMachineMenuFoodsMixin {

    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/OrderMachineMenuFoodsMixin");

    /** 节流间隔（RestockCardBridge WARN_INTERVAL_TICKS 同款 1200t）。 */
    private static final long WARN_INTERVAL_TICKS = 1200L;

    @Redirect(
            method = "getMenuFoodsForBoardPos",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/item/ItemStack;getItem()Lnet/minecraft/world/item/Item;"))
    private static Item mrb$translateGuideFood(ItemStack stack, ServerLevel level, long boardPosLong) {
        Item original = stack.getItem();
        try {
            if (!(original instanceof CookingGuideItem)) {
                return original; // 原生食物模板=宿主原样零干涉
            }
            Ingredient product = CookingGuideItem.getRecipeIngredient(stack);
            ItemStack[] samples = product == null ? null : product.getItems();
            if (samples != null && samples.length > 0 && !samples[0].isEmpty()) {
                return samples[0].getItem(); // 指南→配方成品首样品 id（dd000010 翻译面）
            }
            warnThrottled(level, boardPosLong, "miss",
                    "立牌指南缺配方成品，FoodList 翻译回落原件 id（保下游可见不丢菜）：board={}",
                    BlockPos.of(boardPosLong).toShortString());
        } catch (Throwable t) {
            String key = RuntimeState.shopKey(level.dimension().location().toString(), boardPosLong)
                    + "|menufood|crash";
            if (RuntimeState.get().shouldLog(key, level.getGameTime(), WARN_INTERVAL_TICKS)) {
                LOGGER.error("[mrb] FoodList 翻译臂异常，回落原件 id（board={}）",
                        BlockPos.of(boardPosLong).toShortString(), t);
            }
        }
        return original; // 宁回原件 id 保下游可见（禁静默丢菜）
    }

    private static void warnThrottled(ServerLevel level, long boardPosLong, String cause,
                                      String format, Object... args) {
        String key = RuntimeState.shopKey(level.dimension().location().toString(), boardPosLong)
                + "|menufood|" + cause;
        if (RuntimeState.get().shouldLog(key, level.getGameTime(), WARN_INTERVAL_TICKS)) {
            LOGGER.warn("[mrb] " + format, args);
        }
    }
}
