package com.icewolf.maidrestaurant.business.adapter.mixin;

import cn.breezeth.ordertocook.util.CoinUtils;
import com.icewolf.maidrestaurant.business.adapter.ledger.SettlementGateway;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * OTC 结算截断（机制 5 定项⑦——V5-WP5 Forge 线首发）：宿主=OTC TakeoutBagItem（ Forge
 * 1.3.6 jar javap 实证三 private static 结算方法）。三 @WrapOperation 逐点截断
 * CoinUtils.giveCoins（giveCoins 全 jar 外部调用点 5=截断 3+boom 2 禁拦+找零 1 内部——
 * 禁整类拦截；D2 锚=Forge jar 字节码+LineNumberTable 实证 giveCoins 调用源行
 * trySubmitDelivery=383/completeDelivery=438/settleDirectly=484，wiki 近似 ~501 实取 484）。
 *
 * <p>宿主参数前缀捕获（ServerLevel,Player,ItemStack,CompoundTag）=路由所需全量（WP4
 * AddIngredientGuard 同机制形态）。不可路由=original.call 回退原发钱保币守恒（截断失败
 * ≠吞钱，SettlementGateway false 返回）。铃单（乙）买家拆包：截断吞付（escrow 在途幂等
 * 表拒=DUPLICATE_REJECTED）+COMPLETED emit 走 Router 结算挂账——双管道不双记。</p>
 *
 * <p>V4 托管双入口（use/finishUsingItem→tryCompleteV4 完单）<b>不迁</b>：V5 决策⑤托管
 * 链退役+铃单乙=真 OTC 单走 OTC 原生 unpack 链（本批三截断承接），托管条目生命周期由
 * PlayerOrderPayment（WP3）承载、拆包确认 settle 接线归 WP6 送包裹腿。</p>
 *
 * <p>remap=false=模组自有锚（D3 双态：OTC 类与方法名生产保原名）；@At target=CoinUtils
 * giveCoins 同为模组类零 refmap 面。方法名多义风险=无（三方法各恰 1 处 giveCoins 调用，
 * javap 字节码逐一实证）。</p>
 */
@Mixin(targets = "cn.breezeth.ordertocook.item.TakeoutBagItem", remap = false)
public abstract class TakeoutBagItemMixin {

    /**
     * 截断腿 1：trySubmitDelivery（外卖提交，源 383）——宿主方法=boolean，giveCoins 调用点
     * 处原发钱吞换记账。
     */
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

    /** 截断腿 2：completeDelivery（堂食送达/买家拆包，源 438）。 */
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

    /** 截断腿 3：settleDirectly（直接结算，源 484）。 */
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
}
