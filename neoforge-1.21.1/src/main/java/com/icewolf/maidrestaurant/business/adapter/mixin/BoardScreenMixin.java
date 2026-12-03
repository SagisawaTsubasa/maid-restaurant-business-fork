package com.icewolf.maidrestaurant.business.adapter.mixin;

import cn.breezeth.ordertocook.api.MenuFoodCompatApi;
import com.mastermarisa.maid_restaurant.item.CookingGuideItem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.OtcRestockCards;

/**
 * OTC 立牌 GUI 成品渲染（WP10 立牌桥拍板③，2026-12-02 用户裁「渲染显示成品信息——指南
 * 菜谱成品图非指南本书」）：宿主=OTC {@code BoardScreen#drawItemSlots(GuiGraphics;II)V}
 * （1.3.6 反编译 :129-161——模板逐格 {@code graphics.renderItem(stack, gx+1, gy+1)} 单锚
 * :151 实证）。@Redirect 单锚 INVOKE：指南带配方=渲染其成品菜栈（recipe_root ingredient
 * 首样品——{@link OtcRestockCards#guideOutputId} 判据）替代指南本书图标；其余栈=原样
 * 直调零影响。tooltip 面（renderItemTooltips :319-335）不动（拍板③范围=成品图；书名
 * tooltip 含指南自身说明属 OTC 原生语义）。
 *
 * <p>锚点实证：BoardScreen 为 OTC 模组类（生产形态类名/方法名稳定——mod 类不经
 * SRG 重映射）；GuiGraphics.renderItem(ItemStack,II) vanilla 1.21.1 mojmap 公开形态
 * （NeoForge 21.x 生产运行时=mojmap 名）。@Redirect=普通方法 INVOKE（R1 禁构造器
 * Redirect 不触及）。客户端 mixin（配置 client 节）；护栏 try/catch 降级=原样渲染
 * （错误必须响：节流 ERROR）。R7：本包=mixin 配置声明包整包禁区。</p>
 */
@Mixin(cn.breezeth.ordertocook.screen.BoardScreen.class)
public abstract class BoardScreenMixin {

    @Unique
    private static final Logger MRB$LOGGER = LoggerFactory.getLogger("mrb/BoardScreenMixin");

    @Redirect(method = "drawItemSlots(Lnet/minecraft/client/gui/GuiGraphics;II)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/GuiGraphics;renderItem(Lnet/minecraft/world/item/ItemStack;II)V"))
    private void mrb$renderDishForGuide(GuiGraphics graphics, ItemStack stack, int x, int y) {
        try {
            if (stack.getItem() instanceof CookingGuideItem) {
                String dishId = OtcRestockCards.guideOutputId(stack);
                if (dishId != null) {
                    ResourceLocation dishKey = ResourceLocation.tryParse(dishId);
                    if (dishKey != null && BuiltInRegistries.ITEM.containsKey(dishKey)) {
                        graphics.renderItem(new ItemStack(BuiltInRegistries.ITEM.get(dishKey)), x, y);
                        return;
                    }
                }
            }
        } catch (Throwable t) {
            MRB$LOGGER.error("[mrb] 立牌成品渲染替换异常拦截（降级=原样渲染）", t);
        }
        graphics.renderItem(stack, x, y);
    }

    /**
     * F-9261 立牌营养屏修（2026-12-03 真机清偿批步骤 2——客户端渲染面补兼容 API 通道）：
     * 宿主=OTC {@code BoardScreen#nutritionOf(ItemStack)I}（1.3.6 反编译 :296-302 private
     * ——只查 ConfigManager 自定义营养+原版 FOOD 组件，指南栈/兼容食物恒 0=真机屏显 0
     * 根因）。HEAD @Inject cancellable 整体路由 {@link MenuFoodCompatApi#resolve}
     * {@code (stack, Purpose.MENU).nutrition()}（1.3.6 反编译语义=custom config→规则链
     * →FOOD 组件→deny 0，Result.nutrition 恒 clamp ≥0——覆盖原生判定全序+规则链增量；
     * OtcBoardBridge cooking_guide 规则=指南→成品菜营养 ALLOW 面），单锚覆盖两直接消费
     * 点（renderNutritionCounts :260/calculateTotalNutrition :289——OTC 1.3.6 反编译实读
     * nutritionOf 调用点恰 2；renderLabels 总计行 :277 经 calculateTotalNutrition 间接
     * 到达，非独立消费点——2026-12-03 对拍文书订正）。服务端判定面
     * （BoardBlockEntity.nutritionOf=resolve(MENU) :169/:228-229）本就通=两端同源。
     * 护栏 try/catch 降级=不取消放行宿主原生逻辑（错误必须响：节流靠 Mixin 少量调用
     * 面+仅 GUI 渲染路径）；R1：普通私有方法 HEAD（非构造器）；R7：本包=mixin 配置
     * 声明包整包禁区。
     */
    @Inject(method = "nutritionOf(Lnet/minecraft/world/item/ItemStack;)I",
            at = @At("HEAD"), cancellable = true)
    private void mrb$nutritionViaCompat(ItemStack stack, CallbackInfoReturnable<Integer> cir) {
        try {
            cir.setReturnValue(MenuFoodCompatApi.resolve(stack,
                    MenuFoodCompatApi.Purpose.MENU).nutrition());
        } catch (Throwable t) {
            MRB$LOGGER.error("[mrb] 立牌营养渲染兼容路由异常拦截（降级=原生 nutritionOf 逻辑）", t);
        }
    }
}
