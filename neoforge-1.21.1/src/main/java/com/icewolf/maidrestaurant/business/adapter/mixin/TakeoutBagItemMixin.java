package com.icewolf.maidrestaurant.business.adapter.mixin;

import cn.breezeth.ordertocook.item.TakeoutBagItem;
import cn.breezeth.ordertocook.util.CoinUtils;
import cn.breezeth.ordertocook.util.DataCompat;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.BellOrderRedirect;
import com.icewolf.maidrestaurant.business.adapter.ledger.SettlementGateway;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * OTC 结算截断（机制 5 定项⑦三截断）+铃单买家拆包宿主（机制 5 乙方案腿 2）——宿主
 * TakeoutBagItem（OTC 1.3.6 反编译实证：三截断点=trySubmitDelivery:437/completeDelivery:501/
 * settleDirectly:556 的 CoinUtils.giveCoins 调用点〔V4.1 记 :452/:526/:581=旧反编译树位，
 * 方法锚稳定行号漂移〕；giveCoins 全 jar 5 调用点另含 boom 奖励×2+找零回流×1 非订单结算
 * 面——禁整类拦截，逐点 wrap）。V4.1 直迁裁形：V4 玩家单双入口（use/finishUsingItem 的
 * tryCompleteV4）随托管链退役不迁——V5 拆包=潜行+右键两入口（use/interactLivingEntity）
 * 走 {@link BellOrderRedirect#tryUnpackBellPackage}（铃单袋识别+资金面在该服务内）。
 *
 * <p>三 @WrapOperation：宿主参数前缀捕获（ServerLevel,Player,ItemStack,CompoundTag）=
 * 路由所需全量（V4.1 同机制先例）；不可路由回退 original 保币。拆包拦截：客户端臂=NBT
 * 可读面同拦（{@code mrb_bell_package} 标记+sneak——服务端权威判定，客户端误预测仅外观
 * 级；原生袋无标记=零拦截）；服务端臂=铃单袋（托管 entry 权威）→拆包吞袋/失效消息。</p>
 */
@Mixin(TakeoutBagItem.class)
public abstract class TakeoutBagItemMixin {

    @WrapOperation(
            method = "trySubmitDelivery",
            at = @At(value = "INVOKE", target = "Lcn/breezeth/ordertocook/util/CoinUtils;giveCoins(Lnet/minecraft/world/entity/player/Player;I)V"))
    private static void mrb$truncateDeliveryPayout(Player player, int amount, Operation<Void> original,
                                                   ServerLevel world, Player hostPlayer, ItemStack stack, CompoundTag nbt) {
        if (player instanceof ServerPlayer sp
                && SettlementGateway.truncateOtcPayout(world, sp, amount, stack, nbt)) {
            return; // 已截断记账（打单机累计账——语义 4）
        }
        original.call(player, amount); // 不可路由回退原发钱（币守恒）
    }

    @WrapOperation(
            method = "completeDelivery",
            at = @At(value = "INVOKE", target = "Lcn/breezeth/ordertocook/util/CoinUtils;giveCoins(Lnet/minecraft/world/entity/player/Player;I)V"))
    private static void mrb$truncateDineInPayout(Player player, int amount, Operation<Void> original,
                                                 ServerLevel world, Player hostPlayer, ItemStack stack, CompoundTag nbt) {
        if (player instanceof ServerPlayer sp
                && SettlementGateway.truncateOtcPayout(world, sp, amount, stack, nbt)) {
            return;
        }
        original.call(player, amount);
    }

    @WrapOperation(
            method = "settleDirectly",
            at = @At(value = "INVOKE", target = "Lcn/breezeth/ordertocook/util/CoinUtils;giveCoins(Lnet/minecraft/world/entity/player/Player;I)V"))
    private static void mrb$truncateDirectPayout(Player player, int amount, Operation<Void> original,
                                                 ServerLevel world, Player hostPlayer, ItemStack stack, CompoundTag nbt) {
        if (player instanceof ServerPlayer sp
                && SettlementGateway.truncateOtcPayout(world, sp, amount, stack, nbt)) {
            return;
        }
        original.call(player, amount);
    }

    /** 拆包入口一：use（右键空气/方块回落面——潜行+铃单袋=拆包吞袋）。 */
    @Inject(method = "use", at = @At("HEAD"), cancellable = true)
    private void mrb$bellUnpackUse(Level world, Player user, InteractionHand hand,
                                   CallbackInfoReturnable<InteractionResultHolder<ItemStack>> cir) {
        ItemStack stack = user.getItemInHand(hand);
        if (!user.isShiftKeyDown() || !mrb$isBellPackage(stack)) {
            return;
        }
        if (world instanceof ServerLevel serverLevel && user instanceof ServerPlayer serverPlayer) {
            if (BellOrderRedirect.tryUnpackBellPackage(serverLevel, serverPlayer, stack)) {
                cir.setReturnValue(InteractionResultHolder.sidedSuccess(stack, false));
            }
            return; // 服务端非铃单袋（entry 权威否）=落回原生路径
        }
        // 客户端预测臂：标记+sneak 同拦（真伪判定在服务端——原生袋无标记零拦截）
        cir.setReturnValue(InteractionResultHolder.sidedSuccess(stack, true));
    }

    /** 拆包入口二：interactLivingEntity（右键实体面——delivery 袋原生此路恒 PASS，拦截零冲突）。 */
    @Inject(method = "interactLivingEntity", at = @At("HEAD"), cancellable = true)
    private void mrb$bellUnpackInteract(ItemStack stack, Player user, LivingEntity entity, InteractionHand hand,
                                        CallbackInfoReturnable<InteractionResult> cir) {
        if (!user.isShiftKeyDown() || !mrb$isBellPackage(stack)) {
            return;
        }
        if (user.level() instanceof ServerLevel serverLevel && user instanceof ServerPlayer serverPlayer) {
            if (BellOrderRedirect.tryUnpackBellPackage(serverLevel, serverPlayer, stack)) {
                cir.setReturnValue(InteractionResult.SUCCESS);
            }
            return;
        }
        cir.setReturnValue(InteractionResult.SUCCESS);
    }

    /** 客户端可读识别面（袋面 fork 标记——augment 写入，R18 键面单源=BellOrderRedirect.TAG_BELL_PACKAGE）。 */
    private static boolean mrb$isBellPackage(ItemStack stack) {
        CompoundTag nbt = DataCompat.copy(stack);
        return nbt != null && nbt.getBoolean(BellOrderRedirect.TAG_BELL_PACKAGE);
    }
}
