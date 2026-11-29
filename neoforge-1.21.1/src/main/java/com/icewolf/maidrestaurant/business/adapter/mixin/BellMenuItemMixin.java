package com.icewolf.maidrestaurant.business.adapter.mixin;

import com.icewolf.maidrestaurant.business.adapter.compat.otc.BellOrderRedirect;
import com.icewolf.maidrestaurant.business.domain.RuntimeState;
import com.mastermarisa.maid_restaurant.item.BellMenuItem;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.UseOnContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 铃单改道宿主（WP5 机制 5 乙方案；规格=wiki 0.5.4 铃单改道「useOn HEAD 拦截」——唯一
 * 出口实证=前置 BellMenuItem.useOn :71-110，改道判定/执行全在 {@link BellOrderRedirect}，
 * 本类=注入壳零业务）。null=五类放行面（客户端/未绑店/总闸关/非订单铃点击/本店未配对
 * ——R1-fix C1/F-8230 恢复原生「点的是订单铃」前置）——cir 不动=原生前置铃线原样（免费
 * 铃与 V5 无关）；非 null=已改道（SUCCESS/FAIL 短路原生）。required 默认=true：前置
 * mandatory（mods.toml），宿主类恒在。
 *
 * <p>护栏（E1/F-8232）：reroute 抛=cir 不动放行原生（零资金动作——redirect 内扣款前失败
 * 臂自带响面）；节流 ERROR 键=dim+点击坐标|mixin-guard|bell-reroute（entryGuard :86-91
 * 同风格）。R21 残余：护栏保宿主存活不保业务原子性，运行期证明=真机清单。</p>
 */
@Mixin(BellMenuItem.class)
public abstract class BellMenuItemMixin {

    @Unique
    private static final Logger MRB$LOGGER = LoggerFactory.getLogger("mrb/BellMenuItemMixin");

    @Inject(method = "useOn", at = @At("HEAD"), cancellable = true)
    private void mrb$bellReroute(UseOnContext context, CallbackInfoReturnable<InteractionResult> cir) {
        try {
            InteractionResult result = BellOrderRedirect.handleUseOn(context);
            if (result != null) {
                cir.setReturnValue(result);
            }
        } catch (Throwable t) {
            // E1/F-8232：reroute 抛=cir 不动放行原生（零资金动作）
            if (context.getLevel() instanceof ServerLevel serverLevel) {
                String key = RuntimeState.shopKey(serverLevel.dimension().location().toString(),
                        context.getClickedPos().asLong()) + "|mixin-guard|bell-reroute";
                if (RuntimeState.get().shouldLog(key, serverLevel.getGameTime(), 1200L)) {
                    MRB$LOGGER.error("[mrb] mixin 回调异常拦截（降级动作=cir 不动放行原生——宿主链保活）：callback=bell-reroute", t);
                }
            }
        }
    }
}
