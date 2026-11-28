package com.icewolf.maidrestaurant.business.adapter.mixin;

import cn.breezeth.ordertocook.block.entity.TakeoutBoxBlockEntity;
import cn.breezeth.ordertocook.util.DataCompat;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.BellOrderRedirect;
import com.icewolf.maidrestaurant.business.adapter.ledger.PlayerOrderPayment;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 铃单袋增补（WP5 机制 5 乙方案——V4.1 TakeoutBoxBlockEntityMixin business$augmentPlayerBag
 * 直迁裁形：OTC 打包只逐字段挑选部分 NBT 拷贝到袋〔TakeoutBoxBlockEntity.tryPackOrder
 * :115-180 实证——FoodList 不在拷贝面〕，铃单买家拆包需 FoodList 作成品交付源+fork 标记
 * 作客户端识别面）。拦截 DataCompat.set @WrapOperation：托管台账在册单（hasActiveOrder
 * 权威）→袋 NBT 补 FoodList（纸面原样拷贝）+TAG_BELL_PACKAGE 标记；原生袋零改动。
 *
 * <p>差异账（对 V4.1）：V4.1 补 PLAYER_ORDER、PLAYER_PACKAGE、BUYER 族、PLAYER_DELIVERY_POS、
 * ExpiryTick/Prestige/machine 七族字段+markPacked——V5 均不补（Order_Type/Delivery/
 * delivery_pos/delivery_dist/machine 三字段/Prestige/ExpiryTick 已在 OTC 原生拷贝面；
 * 托管 entry 查询面=PlayerOrderPayment 按 orderId 权威，袋面冗余字段禁新增；markPacked
 * 接线点=LedgerEventRouter PACKED 臂随动作链，不在打包 mixin 重复挂）。</p>
 */
@Mixin(TakeoutBoxBlockEntity.class)
public abstract class TakeoutBoxBlockEntityMixin {

    @WrapOperation(
            method = "tryPackOrder",
            at = @At(value = "INVOKE",
                    target = "Lcn/breezeth/ordertocook/util/DataCompat;set(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/nbt/CompoundTag;)V"))
    private void mrb$augmentBellBag(ItemStack bag, CompoundTag bagNbt, Operation<Void> original) {
        Level level = ((TakeoutBoxBlockEntity) (Object) this).getLevel();
        String orderId = bagNbt.getString("OrderId");
        if (level instanceof ServerLevel serverLevel && !orderId.isEmpty()
                && PlayerOrderPayment.get(serverLevel.getServer()).hasActiveOrder(orderId)) {
            // 铃单袋：补 FoodList（拆包成品交付源——纸面=台槽 0 订单纸， ImplementedInventory
            // getItems 公开面）+客户端识别标记；tryPlateOrder 分离路径（装盘）不走本 wrap
            CompoundTag paperNbt = DataCompat.copy(((TakeoutBoxBlockEntity) (Object) this).getItems().get(0));
            if (paperNbt != null && paperNbt.contains("FoodList")) {
                bagNbt.put("FoodList", paperNbt.getCompound("FoodList").copy());
            }
            bagNbt.putBoolean(BellOrderRedirect.TAG_BELL_PACKAGE, true);
        }
        original.call(bag, bagNbt);
    }
}
