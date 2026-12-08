package com.icewolf.maidrestaurant.business.adapter.mixin;

import com.icewolf.maidrestaurant.business.adapter.compat.otc.BellOrderReroute;
import com.mastermarisa.maid_restaurant.blockentity.OrderBellBlockEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.UseOnContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 铃单改道拦截（机制 2 铃单定案乙方案 wiki 0.5.8——V5-WP5 Forge 线首发）：宿主=前置
 * BellMenuItem（Forge 0.5.2 jar javap 实证 public class extends Item；useOn 生产态 SRG
 * 名 m_6225_——vanilla 覆写成员，Forge 1.20.1 生产 SRG 双态）。HEAD 可取消拦截：改道
 * 成立（BellOrderReroute.tryReroute=true）即 SUCCESS 短路前置免费入队线；拒绝=false
 * 原样放行——未配对铃=纯前置免费线（全桥总开关语义，wiki 0.5.8 定案原文）。
 *
 * <p>门面（本 mixin 只做廉价前置门，业务门在 Reroute）：服务端∧主手∧铃 BE——前置原版
 * useOn 首两门（off-hand=FAIL/无 entries=PASS）在本拦截器放行不短路，时序=HEAD 拦截
 * 只对「将成立提交」的调用生效，其余形态零干涉（前置 FAIL/FAIL/PASS 原语义保持）。
 *
 * <p>refmap：useOn=vanilla 覆写（SRG m_6225_，Forge 0.5.2 jar javap 实证）→手写 refmap
 * 锚（WP4 build.gradle 通道注记「WP5 铃单 useOn 落位时沿用本通道」兑现）；宿主类=模组
 * 类。remap 标志真值订正（WP5-R1 判断书 T1 文书）：Mixin 0.8.5 运行时无条件消费 refmap，
 * remap 标志仅 AP 期语义（本项目 AP 已否决），refmap 键值对=生产别名唯一真源（WP4 手写
 * 通道）——「remap=false 不重映射 targets 串」的旧表述隐含屏蔽消费，系错读。R6 注解归位：
 * 唯一 @Inject 对唯一处理器。
 */
@Mixin(targets = "com.mastermarisa.maid_restaurant.item.BellMenuItem", remap = false)
public abstract class BellMenuItemMixin {

    @Inject(method = "useOn(Lnet/minecraft/world/item/context/UseOnContext;)Lnet/minecraft/world/InteractionResult;",
            at = @At("HEAD"), cancellable = true)
    private void mrb$rerouteBellSubmit(UseOnContext context, CallbackInfoReturnable<InteractionResult> cir) {
        if (context.getLevel().isClientSide
                || context.getHand() != InteractionHand.MAIN_HAND
                || !(context.getPlayer() instanceof ServerPlayer player)
                || !(context.getLevel() instanceof ServerLevel serverLevel)
                || !(serverLevel.getBlockEntity(context.getClickedPos()) instanceof OrderBellBlockEntity)) {
            return; // 前置原语义面（客户端/off-hand/非铃方块）零干涉
        }
        if (BellOrderReroute.tryReroute(serverLevel, player, context.getItemInHand(),
                context.getClickedPos())) {
            cir.setReturnValue(InteractionResult.SUCCESS);
        }
    }
}
