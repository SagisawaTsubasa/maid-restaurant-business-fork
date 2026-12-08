package com.icewolf.maidrestaurant.business.adapter.mixin;

import cn.breezeth.ordertocook.api.MenuFoodCompatApi;
import cn.breezeth.ordertocook.block.entity.BoardBlockEntity;
import cn.breezeth.ordertocook.util.DataCompat;
import com.mastermarisa.maid_restaurant.item.CookingGuideItem;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * OTC 立牌桥·插入面（WP10 立牌桥五拍板①②⑤，用户裁 2026-12-02；权威=Neo 计划书 §3c WP10
 * 设计补全）：拍板①「立牌允许插入烹饪指南（走 templates 原始模板通道，不另开附加格）」+
 * 拍板②「互斥=同成品唯一配方（插入时查同成品已有指南即拒——转译确定性保证）」+拍板⑤「操作
 * 流按 OTC 立牌原生交互（放模板怎么放指南就怎么放）」。宿主=BoardBlockEntity.tryAddTemplate
 * （唯一插入路径——BoardScreenHandler.clickMenuButton id 0..35→tryAddTemplate，1.3.6 反编译
 * 实证；模板槽位 -1000 不可见、GUI 插入全经 clickMenuButton）：指南 HEAD 注入全接管（原生体
 * 对指南必拒=nutritionOf(guide)≤0+同物品 id 重复判双闸——本臂接过后原生体不再执行，②唯一性
 * 按成品比对承载、非宿主 id 闸）。无配方指南=拒（宿主营养闸同判形态）；营养门在截胡臂内
 * 复跑（T2 批C/F-9359 同面直迁——HEAD 截胡后宿主营养门不再执行，臂内以
 * MenuFoodCompatApi.resolve(source, MENU).nutrition()<=0 拒，表达式=宿主 nutritionOf 同式、
 * 同规则链 OtcBoardBridge.registerMenuRule=R18 判据单源）；同成品唯一=成品样品集
 * 与既有指南成品样品集任一物品相交即拒；插入=首空槽尾插（宿主 compactAndSort 恒压缩不变量
 * 非空段 [0,k)——尾插保形免私有排序反射）；模板满=拒（宿主同判）。拒绝=静默 false（宿主
 * tryAddTemplate 对重复/营养不足原生即静默 false——交互契约同形，非吞错）。
 *
 * <p>R10 对拍换形登记（Forge 1.20.1）：OTC 未换版；DataCompat.copy/set 1.3.6 forge jar javap
 * 实证 static 形态（OrderTranslator 同用法）；"OtcLastSetTime" 键=宿主私有常量外部锚
 * （1.3.6 反编译 BoardBlockEntity tryAddTemplate 内 ldc 实证——卡面时间戳宿主排序语义继承，
 * shortcut: 宿主改键名时本插入时间戳退化 0=排序权重退化, <何时升级>=宿主改键批次）。
 * remap=false（OTC 模组类+方法=自有成员生产保原名 D3）。R7：本包=mixin 声明包禁区，禁留
 * 非 mixin 类。
 */
@Mixin(value = BoardBlockEntity.class, remap = false)
public abstract class BoardBlockEntityMixin {

    @Inject(method = "tryAddTemplate", at = @At("HEAD"), cancellable = true)
    private void mrb$guideTemplate(ItemStack source, CallbackInfoReturnable<Boolean> cir) {
        if (!(source.getItem() instanceof CookingGuideItem)) {
            return; // 原生食物模板=宿主原样零干涉
        }
        if (!CookingGuideItem.hasRecipe(source)) {
            cir.setReturnValue(false); // 无配方指南=宿主营养闸同判拒
            return;
        }
        // T2 批C/F-9359 同面直迁（Neo 9f7e635 单源）：宿主营养门随 HEAD 截胡不再执行——
        // 截胡臂内复跑（=宿主 nutritionOf 同一表达式、同规则链 OtcBoardBridge.registerMenuRule，
        // 判据单源=R18）；成品非食物的指南拒=占模板位却永不进菜单面消解；拒绝臂与无配方
        // 指南臂同形=静默拒、原生 GUI 无反馈语义维持（菜单营养复跑 1.3.6 javap 实证
        // resolve(ItemStack,Purpose).nutrition() 在役）
        if (MenuFoodCompatApi.resolve(source, MenuFoodCompatApi.Purpose.MENU).nutrition() <= 0) {
            cir.setReturnValue(false);
            return;
        }
        BoardBlockEntity self = (BoardBlockEntity) (Object) this;
        Ingredient product = CookingGuideItem.getRecipeIngredient(source);
        for (ItemStack template : self.getItems()) {
            if (!(template.getItem() instanceof CookingGuideItem)) {
                continue;
            }
            Ingredient other = CookingGuideItem.getRecipeIngredient(template);
            if (other == null || product == null) {
                continue;
            }
            for (ItemStack a : product.getItems()) {
                for (ItemStack b : other.getItems()) {
                    if (!a.isEmpty() && a.getItem() == b.getItem()) {
                        cir.setReturnValue(false); // 拍板②：同成品已有指南=拒（转译确定性）
                        return;
                    }
                }
            }
        }
        for (int i = 0; i < self.getItems().size(); i++) {
            if (self.getItems().get(i).isEmpty()) {
                ItemStack copy = source.copy();
                copy.setCount(1);
                CompoundTag tag = DataCompat.copy(copy);
                if (tag == null) {
                    tag = new CompoundTag();
                }
                tag.putLong("OtcLastSetTime", System.currentTimeMillis());
                DataCompat.set(copy, tag);
                self.getItems().set(i, copy);
                self.setChanged();
                cir.setReturnValue(true);
                return;
            }
        }
        cir.setReturnValue(false); // 模板满=宿主同判拒
    }
}
