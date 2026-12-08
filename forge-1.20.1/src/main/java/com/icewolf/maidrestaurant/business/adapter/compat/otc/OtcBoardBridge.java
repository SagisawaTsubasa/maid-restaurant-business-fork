package com.icewolf.maidrestaurant.business.adapter.compat.otc;

import cn.breezeth.ordertocook.api.MenuFoodCompatApi;
import com.icewolf.maidrestaurant.business.MaidRestaurantBusiness;
import com.mastermarisa.maid_restaurant.item.CookingGuideItem;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * OTC 立牌桥·菜单营养面（WP11 行为面对拍批①回植——Neo OtcBoardBridge.registerMenuRule
 * 同面件，权威=Neo 计划书 §3c WP10 设计补全拍板①营养面；forge 换形=立牌桥面拆分登记）：
 * 带配方烹饪指南→其成品菜营养（ALLOW）——立牌模板营养门（MENU）与 OTC 菜单面
 * （ORDER_GENERATION：getMenuFoodsForBoardPos 收录前 resolve 过滤实证）同源放行，指南菜
 * 进 NPC 菜单=桥面全通；无配方指南/成品无营养=DENY；非指南=null（PASS→原生默认 FOOD
 * 判定零影响）。
 *
 * <p>本线立牌桥面拆分登记（与 Neo 单类五拍板承载不同形——禁在本类重复既有面）：插入面=
 * BoardBlockEntityMixin（aef892d 拍板①插入半+②同成品互斥）、渲染面=BoardScreenMixin
 * （拍板③）、定位/查表面=RestockCardBridge.boundBoardPos/findGuideRecipe（拍板④
 * ensureBoundBoard 反射形态）——本类只承接菜单营养规则面（拍板①的 MenuFoodCompatApi 半，
 * 本批前本线缺席=Neo 同面缺口）。消费线=OtcSetup.registerFaces 组合根 enqueueWork 串行域
 * （Neo OtcSetup 同位）。缺本面后果链：resolve 默认路径对指南 DENY（vanilla FOOD 成分
 * 缺席——mfc-api-forge-bytecode.txt :161-199 resolve 字节码实证）→getMenuFoodsForBoardPos
 * 营养门拒收→收录点零活水→翻译 mixin（OrderMachineMenuFoodsMixin）空转。</p>
 *
 * <p>R10 对拍换形登记（Forge 1.20.1，D2 锚全量重取）：①成品营养判定=Item.getFoodProperties()
 * →FoodProperties.getNutrition()（1.20.1 无 DataComponents.FOOD=Neo 通道缺席；判定面与
 * OTC resolve 默认路径同形 m_41473_/m_38744_——tsrg :150851/:146612 实证）；②成品样品=
 * CookingGuideItem.getRecipeIngredient 样品集首样品（0.5.3 forge jar javap 实证 getRecipe
 * Ingredient/hasRecipe 在位——本线无 Neo guideOutputId String 通道）；③ResourceLocation
 * 公开构造器（本线 R10 登记①）。同 id 重复注册抛 IllegalArgumentException（register 字节
 * 码 :36 实证）=每 JVM 一次装配面，OtcSetup try/catch 大声失败承载（Neo 同形）。
 * shortcut: 宿主 MenuFoodCompatApi 换版改签名时本面编译红=大声失败, <何时升级>=OTC 改 API 批次。</p>
 */
public final class OtcBoardBridge {

    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/OtcBoardBridge");

    /** 菜单兼容规则 id（MenuFoodCompatApi.register 同 id 重复抛——每 JVM 一次装配面）。 */
    private static final ResourceLocation MENU_RULE_ID =
            new ResourceLocation(MaidRestaurantBusiness.MOD_ID, "cooking_guide");

    private OtcBoardBridge() {
    }

    /**
     * 菜单兼容规则注册（OtcSetup 组合根 enqueueWork 串行域调入，每 JVM 一次）：
     * 作用域=MENU+ORDER_GENERATION 白名单（T8 案 A——REWARD 及未来 purpose 返 null 走原生
     * 默认判定，最小权限面）；带配方烹饪指南→其成品菜营养（ALLOW）；无配方指南/成品无
     * 营养=DENY；非指南=null（PASS→原生默认判定零影响）。
     */
    public static void registerMenuRule() {
        MenuFoodCompatApi.register(MENU_RULE_ID, 0, (stack, context) -> {
            // T8（F-9229 案 A——用户裁默认案进批）：作用域白名单=MENU+ORDER_GENERATION 放行，
            // REWARD 及未来新增 purpose 返 null 走原生默认（最小权限——兼容规则只管它为之
            // 设计的两脸；类注/日志宣称自此归真零改文案；REWARD 病态路径口径=行为差申报，
            // 该路径本身是待修上游病态非本批引入）
            if (context == null || context.purpose() != MenuFoodCompatApi.Purpose.MENU
                    && context.purpose() != MenuFoodCompatApi.Purpose.ORDER_GENERATION) {
                return null;
            }
            if (!(stack.getItem() instanceof CookingGuideItem)) {
                return null;
            }
            Ingredient product = CookingGuideItem.getRecipeIngredient(stack);
            ItemStack[] samples = product == null ? null : product.getItems();
            if (samples == null || samples.length == 0 || samples[0].isEmpty()) {
                return MenuFoodCompatApi.Result.deny(); // 无配方指南=宿主营养闸同判拒
            }
            FoodProperties food = samples[0].getItem().getFoodProperties();
            int nutrition = food == null ? 0 : food.getNutrition();
            return nutrition > 0 ? MenuFoodCompatApi.Result.allow(nutrition) : MenuFoodCompatApi.Result.deny();
        });
        LOGGER.info("[mrb] 立牌桥菜单兼容规则已注册（cooking_guide→成品菜营养，MENU/ORDER_GENERATION 全通）");
    }
}
