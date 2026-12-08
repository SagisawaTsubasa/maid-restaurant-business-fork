package com.icewolf.maidrestaurant.business.adapter.mixin;

import com.icewolf.maidrestaurant.business.adapter.compat.otc.RestockCardBridge;
import com.mastermarisa.maid_restaurant.blockentity.RestaurantCoreBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 拆核心防掉落③（WP10 用户点名「拆餐厅核心防掉落——拆机清链时核心槽内配对纸禁掉落（销毁/
 * 回收保护态，防女仆捡走死锁）」；载体语义映射补货卡=用户裁 2026-12-02）：宿主
 * RestaurantCoreBlock.onRemove→BE.dropContents(Level,BlockPos) 全槽掉落链（0.5.3 forge jar
 * javap 字节码 onRemove 内 invokevirtual dropContents 实证）——本注入 dropContents HEAD
 * 先行摘除 fork 补货卡（{@link RestockCardBridge#isForkCard} 锚键面判定）再放行宿主掉落：
 * 卡=fork 自产记账品销毁（OTC 原单仍在=核心重放后 capture 重建复产；玩家手作宿主原生
 * 补货卡无锚键=宿主原样掉落零干扰）。捕获时序死锁修复①②④已撤（用户裁 02:35），③=本批
 * 独立保留面。
 *
 * <p>形态=mod 自有方法锚（dropContents 生产保原名=D3，同 RestaurantCoreTickMixin serverTick
 * 形态——零 refmap 面）；required=true（保护面缺失=死锁面回归，R5 核心面分级）。错误要响：
 * 摘卡动作 INFO 恒开（销毁=经济相关事件——卡对应托管在途由 OTC 纸存活自愈，本臂不 cancel——
 * 半途边缘=前置原生重试语义，机制 7）。R7：本包=mixin 配置声明包整包禁区，禁留非 mixin 类。
 */
@Mixin(RestaurantCoreBlockEntity.class)
public abstract class CoreDropGuardMixin {

    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/CoreDropGuard");

    @Inject(method = "dropContents", at = @At("HEAD"))
    private void mrb$stripForkCardsBeforeDrop(Level level, BlockPos pos, CallbackInfo ci) {
        if (!(level instanceof ServerLevel)) {
            return;
        }
        RestaurantCoreBlockEntity self = (RestaurantCoreBlockEntity) (Object) this;
        var inventory = self.getInventory();
        int removed = 0;
        for (int i = 0; i < inventory.getSlots(); i++) {
            ItemStack stack = inventory.getStackInSlot(i);
            if (RestockCardBridge.isForkCard(stack)) {
                inventory.setStackInSlot(i, ItemStack.EMPTY);
                removed++;
            }
        }
        if (removed > 0) {
            LOGGER.info("[mrb] 拆核心防掉落③：fork 补货卡销毁 {} 张（禁掉落防女仆捡走死锁；OTC 原单存活=重放捕获自愈）core={}",
                    removed, pos.toShortString());
        }
    }
}
