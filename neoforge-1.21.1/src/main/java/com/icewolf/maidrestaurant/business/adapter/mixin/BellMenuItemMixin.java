package com.icewolf.maidrestaurant.business.adapter.mixin;

import com.icewolf.maidrestaurant.business.adapter.compat.otc.BellOrderRedirect;
import com.mastermarisa.maid_restaurant.item.BellMenuItem;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.UseOnContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 铃单改道宿主（WP5 机制 5 乙方案；规格=wiki 0.5.4 铃单改道「useOn HEAD 拦截」——唯一
 * 出口实证=前置 BellMenuItem.useOn :71-110，改道判定/执行全在 {@link BellOrderRedirect}，
 * 本类=注入壳零业务）。null=四类放行面（客户端/未绑店/总闸关/本店未配对）——cir 不动=
 * 原生前置铃线原样（免费铃与 V5 无关）；非 null=已改道（SUCCESS/FAIL 短路原生）。
 * required 默认=true：前置 mandatory（mods.toml），宿主类恒在。
 */
@Mixin(BellMenuItem.class)
public abstract class BellMenuItemMixin {

    @Inject(method = "useOn", at = @At("HEAD"), cancellable = true)
    private void mrb$bellReroute(UseOnContext context, CallbackInfoReturnable<InteractionResult> cir) {
        InteractionResult result = BellOrderRedirect.handleUseOn(context);
        if (result != null) {
            cir.setReturnValue(result);
        }
    }
}
