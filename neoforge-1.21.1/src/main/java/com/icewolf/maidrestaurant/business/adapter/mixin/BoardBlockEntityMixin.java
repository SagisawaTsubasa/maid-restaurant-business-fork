package com.icewolf.maidrestaurant.business.adapter.mixin;

import cn.breezeth.ordertocook.api.MenuFoodCompatApi;
import cn.breezeth.ordertocook.block.entity.BoardBlockEntity;
import cn.breezeth.ordertocook.util.DataCompat;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.OtcRestockCards;
import com.mastermarisa.maid_restaurant.item.CookingGuideItem;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * OTC 立牌指南插入分支（WP10 立牌桥拍板①②，2026-12-02 用户裁）：宿主=前置
 * {@code BoardBlockEntity#tryAddTemplate(ItemStack)Z}（1.3.6 反编译 :166-201——GUI 插入
 * 单点，BoardScreenHandler.clickMenuButton id 0..35 直呼 :93-98 实证）。HEAD @Inject
 * cancellable：<b>仅指南分支接管</b>（非指南=原生通道零接触）：
 * <ul>
 * <li>拍板①：带配方指南走 templates 原始模板通道插入（形状=原生 tryAddTemplate 逐行
 *     保形：copy/count1/OtcLastSetTime 戳/DataCompat.set/setChanged——OtcLastSetTime 键
 *     为 OTC 私有排序键 :190/:241 同字面，fork 端唯一出现处=本类）。</li>
 * <li>拍板②：同成品唯一配方互斥——插入时扫同板已有指南成品 id（{@link
 *     OtcRestockCards#guideOutputId}），同成品已有指南即拒（转译确定性保证）。</li>
 * </ul>
 * 营养门在截胡臂内复跑（T8/F-9359——HEAD 截胡后宿主 :169 门不再执行：本臂以
 * MenuFoodCompatApi.resolve(source, MENU).nutrition()<=0 复跑〔=宿主 nutritionOf :228-230
 * 同一表达式、同规则链 OtcBoardBridge.registerMenuRule〕，成品非食物的指南拒=占模板位
 * 却永不进菜单面消解；非指南分支营养门仍走原生）。shortcut: 插入走首空槽直插不触发 compactAndSort
 * （compactness=空位恒在尾不变式保持；GUI 排序位次延至下一次原生排序动作归位），何时
 * 升级=真机 GUI 顺序抱怨批；applyFromCompactItemNbt 紧凑存档形态不带指南 NBT（OTC
 * 原生格式 :111-135 只存 item id——立牌搬移丢配方，OTC 原生格式面遗留登记）。
 * required=true（defaultRequire=1——拍板②互斥为转译确定性前提，失配=大声失败）。
 * R7：本包=mixin 配置声明包整包禁区。
 */
@Mixin(BoardBlockEntity.class)
public abstract class BoardBlockEntityMixin {

    @Unique
    private static final Logger MRB$LOGGER = LoggerFactory.getLogger("mrb/BoardBlockEntityMixin");

    /** OTC 模板排序时间戳键（BoardBlockEntity 原生 :190 同字面——fork 端唯一出现处）。 */
    @Unique
    private static final String MRB$OTC_LAST_SET_TIME = "OtcLastSetTime";

    @Inject(method = "tryAddTemplate(Lnet/minecraft/world/item/ItemStack;)Z",
            at = @At("HEAD"), cancellable = true)
    private void mrb$guideTemplate(ItemStack source, CallbackInfoReturnable<Boolean> cir) {
        try {
            if (!(source.getItem() instanceof CookingGuideItem)) {
                return; // 非指南=原生通道零接触
            }
            BoardBlockEntity self = (BoardBlockEntity) (Object) this;
            if (!CookingGuideItem.hasRecipe(source)) {
                cir.setReturnValue(false); // 无配方指南=非菜单面拒（响面=原生 GUI 无反馈语义维持）
                return;
            }
            // T8/F-9359：宿主营养门在截胡臂复跑（宿主 :169 门随 HEAD 截胡不再执行——成品非食物
            // 的指南拒；表达式=宿主 nutritionOf :228-230 同式，判据单源=规则链 R18；拒绝臂与
            // 无配方指南臂同形=静默拒、原生 GUI 无反馈语义维持）
            if (MenuFoodCompatApi.resolve(source, MenuFoodCompatApi.Purpose.MENU).nutrition() <= 0) {
                cir.setReturnValue(false);
                return;
            }
            String outputId = OtcRestockCards.guideOutputId(source);
            // 拍板②：同成品唯一配方互斥（同板已有同成品指南即拒）
            for (ItemStack template : self.getItems()) {
                if (template.getItem() instanceof CookingGuideItem
                        && outputId.equals(OtcRestockCards.guideOutputId(template))) {
                    MRB$LOGGER.info("[mrb] 立牌指南互斥拒插（同成品已有指南——转译确定性保证）：dish={}", outputId);
                    cir.setReturnValue(false);
                    return;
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
                    tag.putLong(MRB$OTC_LAST_SET_TIME, System.currentTimeMillis());
                    DataCompat.set(copy, tag);
                    self.getItems().set(i, copy);
                    self.setChanged();
                    MRB$LOGGER.info("[mrb] 立牌指南已入模板位 {}：dish={}", i, outputId);
                    cir.setReturnValue(true);
                    return;
                }
            }
            cir.setReturnValue(false); // 板满（150 模板位全占）
        } catch (Throwable t) {
            // 错误必须响：降级=原生通道接管（cir 未置值时 HEAD 不 cancel=原生逻辑照跑），
            // 节流 ERROR 留观测
            MRB$LOGGER.error("[mrb] 立牌指南插入分支异常拦截（降级=原生通道）", t);
        }
    }
}
