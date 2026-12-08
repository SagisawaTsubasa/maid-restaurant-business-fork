package com.icewolf.maidrestaurant.business.adapter.mixin;

import cn.breezeth.ordertocook.api.MenuFoodCompatApi;
import cn.breezeth.ordertocook.screen.BoardScreen;
import com.mastermarisa.maid_restaurant.item.CookingGuideItem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * OTC 立牌桥·客户端渲染/营养面（宿主=BoardScreen）：
 * <ul>
 * <li><b>渲染面</b>（WP10 立牌桥五拍板③「渲染显示成品信息——指南菜谱成品图非指南本书」，
 *     用户裁 2026-12-02）：宿主=BoardScreen.drawItemSlots 模板格渲染循环
 *     graphics.renderItem(stack, x+1, y+1)（1.3.6 forge jar javap 实证）——@Redirect 该
 *     INVOKE：指南栈→渲染菜谱成品首样品（RestockOrderItem.getTarget 同构取面），其余栈
 *     原样直呼（宿主原渲染语义零干涉）。</li>
 * <li><b>营养路由面</b>（T-F9261 真机清偿批 2026-12-03——Neo 主册 §1.1 同形回植）：立牌
 *     营养渲染/合计不走兼容规则链=指南成品营养屏显 0 根因（OTC nutritionOf 原语义=
 *     custom config→原版 FOOD 判定——1.3.6 forge jar javap nutritionOf :1067-1089=
 *     ConfigManager.getCustomMenuNutrition→Item.m_41473_→FoodProperties.m_38744_；
 *     1.20.1 无 DataComponents.FOOD 通道=R10 差值）——两消费点
 *     renderNutritionCounts（invoke javap :907 ×1）/calculateTotalNutrition（invoke
 *     javap :1059 ×1）各挂 @Redirect 路由到 MenuFoodCompatApi.resolve(stack,
 *     Purpose.MENU).nutrition()（resolve 自带 custom config 先查+规则链+原版判定
 *     fallback=原语义超集；fork cooking_guide 规则=OtcBoardBridge.registerMenuRule
 *     注册面，MENU purpose 放行指南成品营养）。R21 宣称面=两 invoke 锚点（每 method
 *     ×1，javap 行号即锚），超出面无。</li>
 * </ul>
 *
 * <p>refmap（WP4 手写通道——Mixin 0.8.5 运行时无条件消费 refmap=AP 否决后生产别名唯一
 * 真源，BellMenuItemMixin 同轨）：@At INVOKE target=GuiGraphics.renderItem(ItemStack,
 * int,int) vanilla 锚 SRG 别名 m_280480_（build/createMcpToSrg/output.tsrg GuiGraphics
 * 节实证 2026-12-02，锚行随 refmap 键值对拍钉 Wp4 钉REFMAP 族同守）；营养路由两锚+宿主
 * 方法名（drawItemSlots/renderNutritionCounts/calculateTotalNutrition/nutritionOf）=
 * OTC 自有成员生产保原名（D3）零 refmap 面。装饰面分级=R5（渲染/营养面降级不崩服：
 * apply 失败仅回退指南本图渲染/营养 0 显）——required 默认 1 维持本仓统一口径，降级
 * 声明=审查知情面。R7：本包=mixin 声明包禁区。R3：本文件含 mixin 注入→生产形态 apply
 * 验证硬门（dev 形态不可用=build.gradle WP0 在案，真机归用户窗——计划书 §6 承载）。</p>
 */
@Mixin(value = BoardScreen.class, remap = false)
public abstract class BoardScreenMixin {

    @Redirect(method = "drawItemSlots", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphics;renderItem(Lnet/minecraft/world/item/ItemStack;II)V"))
    private void mrb$renderGuideProduct(GuiGraphics graphics, ItemStack stack, int x, int y) {
        ItemStack shown = stack;
        if (stack.getItem() instanceof CookingGuideItem) {
            Ingredient product = CookingGuideItem.getRecipeIngredient(stack);
            ItemStack[] samples = product == null ? null : product.getItems();
            if (samples != null && samples.length > 0 && !samples[0].isEmpty()) {
                shown = samples[0];
            }
        }
        graphics.renderItem(shown, x, y);
    }

    /**
     * 营养路由·逐格渲染臂（T-F9261）：renderNutritionCounts 内 nutritionOf invoke
     * （javap :907 ×1）→兼容规则链。转发语义=Neo 主册 §1.1 修法原样；@Redirect 虚调用
     * handler 首参=接收者实例（静态指入实例形）。
     */
    @Redirect(method = "renderNutritionCounts", at = @At(value = "INVOKE",
            target = "Lcn/breezeth/ordertocook/screen/BoardScreen;nutritionOf(Lnet/minecraft/world/item/ItemStack;)I"))
    private int mrb$nutritionRouteRender(BoardScreen screen, ItemStack stack) {
        return MenuFoodCompatApi.resolve(stack, MenuFoodCompatApi.Purpose.MENU).nutrition();
    }

    /**
     * 营养路由·合计臂（T-F9261）：calculateTotalNutrition 内 nutritionOf invoke
     * （javap :1059 ×1）→兼容规则链（顶栏合计与逐格显值同源=R21 面一致）。
     */
    @Redirect(method = "calculateTotalNutrition", at = @At(value = "INVOKE",
            target = "Lcn/breezeth/ordertocook/screen/BoardScreen;nutritionOf(Lnet/minecraft/world/item/ItemStack;)I"))
    private int mrb$nutritionRouteTotal(BoardScreen screen, ItemStack stack) {
        return MenuFoodCompatApi.resolve(stack, MenuFoodCompatApi.Purpose.MENU).nutrition();
    }
}
