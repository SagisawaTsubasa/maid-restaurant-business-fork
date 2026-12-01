package com.icewolf.maidrestaurant.business.adapter.mixin;

import com.icewolf.maidrestaurant.business.adapter.compat.otc.OtcRestockCards;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * SlotItemHandler 双拦（机制 2 锁定最小面「配对纸所在槽玩家放/拿/换全拦——1 只 mixin 双
 * 拦截」，wiki 0.5.4 2026-11-26 用户裁）：①mayPlace HEAD 守卫=入栈为 ForkOrderPaper→拒
 * （玩家任何 SlotItemHandler 槽位不可放入 fork 纸——含核心 12 槽；fork 纸由 fork 直插，
 * 玩家手不应持有）；②mayPickup HEAD 守卫=槽位现栈为 ForkOrderPaper→拒（玩家不可从核心
 * 槽取走配对纸）。换/置换路径=vanilla AbstractContainerMenu 交换需 slot.mayPickup∧
 * slot.mayPlace 双过（PICKUP doClick 交换分支）——两守卫天然覆盖放/拿/换三动作。
 *
 * <p>锚点实证（NeoForge 21.1.251 sources jar 字面）：SlotItemHandler.mayPlace(ItemStack)
 * :26-30/mayPickup(Player) :65-67（单参形态——vanilla 1.21.1 Slot.mayPickup(Player)，
 * 非 (Player,int) 旧签名）；itemHandler=private final :16、index=protected final :17——
 * @Shadow 精确锚定，apply 期失配=大声失败。守卫面收窄=物品身份判定（fork 补货卡仅
 * fork 构造+仅核心槽合法栖身——拆机掉落=ItemEntity 非槽位面，RestaurantCoreDropMixin
 * 保护态兜底；玩家原生 RestockOrderItem（无 fork_card_kind 键）恒放行零误伤）；
 * 漏斗/管道摸不到核心槽（核心方块与 BE 无 capability 注册——机制 2 重推问六②实证）。
 * creative 模式：菜单内点击路径同走 mayPickup/mayPlace（AbstractContainerMenu 无 creative
 * 旁路——数字键换位走 mayPlace、中键克隆不落槽面）=双拦同样生效；真机复核项归 WP8 清单
 * （施工定⑫）。R7：本包=mixin 配置声明包整包禁区，禁留非 mixin 类。</p>
 */
@Mixin(SlotItemHandler.class)
public abstract class SlotItemHandlerGuardMixin {

    @Shadow
    @Final
    private IItemHandler itemHandler;

    @Shadow
    @Final
    protected int index;

    @Inject(method = "mayPlace", at = @At("HEAD"), cancellable = true)
    private void mrb$blockPaperPlace(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (OtcRestockCards.isForkCard(stack)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "mayPickup", at = @At("HEAD"), cancellable = true)
    private void mrb$blockPaperPickup(Player player, CallbackInfoReturnable<Boolean> cir) {
        if (OtcRestockCards.isForkCard(this.itemHandler.getStackInSlot(this.index))) {
            cir.setReturnValue(false);
        }
    }
}
