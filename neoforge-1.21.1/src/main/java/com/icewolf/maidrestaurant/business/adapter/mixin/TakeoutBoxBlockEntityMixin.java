package com.icewolf.maidrestaurant.business.adapter.mixin;

import cn.breezeth.ordertocook.block.entity.TakeoutBoxBlockEntity;
import cn.breezeth.ordertocook.util.DataCompat;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.BellOrderRedirect;
import com.icewolf.maidrestaurant.business.adapter.ledger.PlayerOrderPayment;
import com.icewolf.maidrestaurant.business.domain.RuntimeState;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 铃单袋增补（WP5 机制 5 乙方案——V4.1 TakeoutBoxBlockEntityMixin business$augmentPlayerBag
 * 直迁裁形：OTC 打包只逐字段挑选部分 NBT 拷贝到袋〔TakeoutBoxBlockEntity.tryPackOrder
 * :115-180 实证——FoodList 不在拷贝面〕，铃单买家拆包需 FoodList 作成品交付源+fork 标记
 * 作客户端识别面）。拦截 DataCompat.set @WrapOperation：托管台账在册单（isActivePackage
 * 权威——A5/F-8228 袋面维度匹配门，orderId 全局键 vs per-level 分配撞键误认领防线）→
 * 袋 NBT 补 FoodList（纸面原样拷贝）+TAG_BELL_PACKAGE 标记；原生袋零改动。
 *
 * <p>差异账（对 V4.1）：V4.1 补 PLAYER_ORDER、PLAYER_PACKAGE、BUYER 族、PLAYER_DELIVERY_POS、
 * ExpiryTick/Prestige/machine 七族字段+markPacked——V5 均不补（Order_Type/Delivery/
 * delivery_pos/delivery_dist/machine 三字段/Prestige/ExpiryTick 已在 OTC 原生拷贝面；
 * 托管 entry 查询面=PlayerOrderPayment 按 orderId 权威，袋面冗余字段禁新增；markPacked
 * 接线点=LedgerEventRouter PACKED 臂随动作链，不在打包 mixin 重复挂）。</p>
 *
 * <p>D1/F-8231 标记随拷贝成败：FoodList 缺失/非节/空键=不补不标记+节流 WARN
 * （bell-pack-no-foods——袋不被客户端预测拦，WARN 在打包时点响=观测腿；R3-fix T2/F-8242
 * 识别单源内移后服务端臂不再依赖标记：tryUnpackBellPackage 内 isActivePackage 权威
 * 单源识别此袋，由 D2 交付表校验拒拆走退款闭环）。
 * E1/F-8232 护栏：augment 抛=catch 内 original.call 放行（袋未增补→D1/D2 门兜底退款链）。
 * R21 残余：护栏保宿主存活不保业务原子性（half-done 理论面，如实登记）。</p>
 */
@Mixin(TakeoutBoxBlockEntity.class)
public abstract class TakeoutBoxBlockEntityMixin {

    @Unique
    private static final Logger MRB$LOGGER = LoggerFactory.getLogger("mrb/TakeoutBoxBlockEntityMixin");

    @WrapOperation(
            method = "tryPackOrder",
            at = @At(value = "INVOKE",
                    target = "Lcn/breezeth/ordertocook/util/DataCompat;set(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/nbt/CompoundTag;)V"))
    private void mrb$augmentBellBag(ItemStack bag, CompoundTag bagNbt, Operation<Void> original) {
        Level level = ((TakeoutBoxBlockEntity) (Object) this).getLevel();
        try {
            String orderId = bagNbt.getString("OrderId");
            if (level instanceof ServerLevel serverLevel && !orderId.isEmpty()
                    && PlayerOrderPayment.get(serverLevel.getServer()).isActivePackage(orderId,
                            bagNbt.getString("order_machine.dimension"))) {
                // 铃单袋：补 FoodList（拆包成品交付源——纸面=台槽 0 订单纸， ImplementedInventory
                // getItems 公开面）+客户端识别标记；tryPlateOrder 分离路径（装盘）不走本 wrap
                CompoundTag paperNbt = DataCompat.copy(((TakeoutBoxBlockEntity) (Object) this).getItems().get(0));
                // D1/F-8231：标记随拷贝成败（foodsOk 门——TAG_COMPOUND 精确判型+非空键，
                // F-7993 精确判型家规同款〔原 ForkOrderPaper 先例面已随 WP10 退役〕；失败不标记+WARN）
                boolean foodsOk = paperNbt != null
                        && paperNbt.contains("FoodList", CompoundTag.TAG_COMPOUND)
                        && !paperNbt.getCompound("FoodList").getAllKeys().isEmpty();
                if (foodsOk) {
                    bagNbt.put("FoodList", paperNbt.getCompound("FoodList").copy());
                    bagNbt.putBoolean(BellOrderRedirect.TAG_BELL_PACKAGE, true);
                } else {
                    String key = RuntimeState.shopKey(serverLevel.dimension().location().toString(),
                            ((TakeoutBoxBlockEntity) (Object) this).getBlockPos().asLong()) + "|bell-pack-no-foods";
                    if (RuntimeState.get().shouldLog(key, serverLevel.getGameTime(), 1200L)) {
                        MRB$LOGGER.warn("[mrb] 铃单袋打包 FoodList 缺失/非节/空键（不标记——袋不被客户端预测拦，服务端由 D2 拒拆走退款闭环）：orderId={}",
                                orderId);
                    }
                }
            }
            original.call(bag, bagNbt);
        } catch (Throwable t) {
            // E1/F-8232：augment 抛=original.call 放行（袋未增补→拆包侧 D2 门兜底退款链）
            mrb$guardLog(level instanceof ServerLevel serverLevel ? serverLevel : null, t);
            original.call(bag, bagNbt);
        }
    }

    /** 服务端护栏节流 ERROR（键=dim+坐标|mixin-guard|回调名，entryGuard :86-91 同风格）。 */
    @Unique
    private void mrb$guardLog(ServerLevel world, Throwable t) {
        String dim = world != null ? world.dimension().location().toString() : "unknown";
        long posLong = ((TakeoutBoxBlockEntity) (Object) this).getBlockPos() != null
                ? ((TakeoutBoxBlockEntity) (Object) this).getBlockPos().asLong() : 0L;
        String key = RuntimeState.shopKey(dim, posLong) + "|mixin-guard|augment-bell-bag";
        long now = world != null ? world.getGameTime() : 0L;
        if (RuntimeState.get().shouldLog(key, now, 1200L)) {
            MRB$LOGGER.error("[mrb] mixin 回调异常拦截（降级动作=original.call 放行——宿主链保活）：callback=augment-bell-bag", t);
        }
    }
}
