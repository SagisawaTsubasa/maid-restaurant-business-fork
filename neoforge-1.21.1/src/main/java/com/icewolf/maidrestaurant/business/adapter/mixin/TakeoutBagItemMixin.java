package com.icewolf.maidrestaurant.business.adapter.mixin;

import cn.breezeth.ordertocook.item.TakeoutBagItem;
import cn.breezeth.ordertocook.util.CoinUtils;
import cn.breezeth.ordertocook.util.DataCompat;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.BellOrderRedirect;
import com.icewolf.maidrestaurant.business.adapter.ledger.PlayerOrderPayment;
import com.icewolf.maidrestaurant.business.adapter.ledger.SettlementGateway;
import com.icewolf.maidrestaurant.business.domain.RuntimeState;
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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * OTC 结算截断（机制 5 定项⑦三截断）+铃单买家拆包宿主（机制 5 乙方案腿 2）+原生完成
 * 路径三锚抑制（R1-fix 主题 B/F-8229）——宿主 TakeoutBagItem（OTC 1.3.6 反编译实证：
 * 三截断点=trySubmitDelivery:437/completeDelivery:501/settleDirectly:556 的
 * CoinUtils.giveCoins 调用点〔V4.1 记 :452/:526/:581=旧反编译树位，方法锚稳定行号漂移〕；
 * giveCoins 全 jar 5 调用点另含 boom 奖励×2+找零回流×1 非订单结算面——禁整类拦截，
 * 逐点 wrap）。V4.1 直迁裁形：V4 玩家单双入口（use/finishUsingItem 的 tryCompleteV4）
 * 随托管链退役不迁——V5 拆包=潜行+右键两入口（use/interactLivingEntity）走
 * {@link BellOrderRedirect#tryUnpackBellPackage}（铃单袋识别+资金面在该服务内）。
 *
 * <p>三 @WrapOperation：宿主参数前缀捕获（ServerLevel,Player,ItemStack,CompoundTag）=
 * 路由所需全量（V4.1 同机制先例）；不可路由回退 original 保币。拆包拦截（R3-fix T2/F-8242
 * 识别单源内移）：客户端臂=NBT 可读面同拦（{@code mrb_bell_package} 标记+sneak——原生袋
 * 无标记=零预测拦截）；服务端臂=sneak 即进 tryUnpackBellPackage，识别=其内 isActivePackage
 * 权威单源（客户端标记不再门控服务端——D1 失败袋无标记也进权威门由 D2 拒拆走退款闭环）。</p>
 *
 * <p>三锚抑制（B1/F-8229）：原生完成路径对铃单袋可达（验真 F-8229——inventoryTick 48 格
 * 自动 spawn 配送 NPC，spawn 失败即 settleDirectly 自动收尾；spawn 成功后玩家非潜行右击/
 * 右键实体→trySubmitDelivery/trySubmitDeliveryFromEntityUse），mrb 三 @WrapOperation 只截
 * 钱面，emit(COMPLETED)/stack.shrink 面裸奔=双付+袋被吞。三 @Inject（HEAD cancellable）
 * 锚=反编译实证的三个铃单袋可达完成入口（trySubmitDelivery:402/trySubmitDeliveryFromEntityUse:319/
 * trySpawnDeliveryWhenNearby:855），识别=isActivePackage（袋面维匹配），命中即拦
 * （cancel/PASS——锚二显式 PASS 防 null 外溢，见方法注）——
 * <b>行为声明</b>：铃单袋不再自动 spawn 配送 NPC、不再自动 settleDirectly 收尾，买家收货
 * 唯一途径=潜行+右键拆包（BellOrderRedirect javadoc「铃单唯一结算点=拆包」既定设计据实
 * 执法，非设计变更）。残留袋 NPC 卫生：spawn 被抑→无 otc_order 标记 NPC 产生；OTC 他途
 * 已 spawn 的存量 NPC 走 OTC 自身 expiry 自然消亡（isNpcForOrder 不命中铃单袋交互抑制面）。</p>
 *
 * <p>护栏（E1/F-8232；R3-fix T3/F-8243 三锚补齐）：本类八回调（三 Wrap+两拆包+三锚
 * Inject）try/catch(Throwable)——降级动作：Wrap=catch 内 original.call 保币（截断失败≠
 * 吞钱，R13 守恒）；拆包/三锚 Inject=cir 不动回落原生（原生完成路径已被三锚抑制对铃单袋
 * 封锁→自然无害；三锚抑制失效=completed-gate 托管门+拆包 isActivePackage 门双层既有
 * 兜底接住，guardLog ERROR 留观测）。R21 残余如实声明：护栏保宿主
 * 存活，不保业务原子性——WrapOperation 半途（钱已部分动作后抛）无法回滚，giveCoins 截断
 * 臂内 recordOrderIncome/标脏无抛点（域内纯附件操作，SettlementGateway :82-92 实读）=
 * 理论面；「护栏在异常时真的放行原生」的运行期证明=真机清单残余。</p>
 */
@Mixin(TakeoutBagItem.class)
public abstract class TakeoutBagItemMixin {

    @Unique
    private static final Logger MRB$LOGGER = LoggerFactory.getLogger("mrb/TakeoutBagItemMixin");

    @WrapOperation(
            method = "trySubmitDelivery",
            at = @At(value = "INVOKE", target = "Lcn/breezeth/ordertocook/util/CoinUtils;giveCoins(Lnet/minecraft/world/entity/player/Player;I)V"))
    private static void mrb$truncateDeliveryPayout(Player player, int amount, Operation<Void> original,
                                                   ServerLevel world, Player hostPlayer, ItemStack stack, CompoundTag nbt) {
        mrb$wrapPayoutGuard("truncate-delivery", player, amount, original, world, hostPlayer, stack, nbt);
    }

    @WrapOperation(
            method = "completeDelivery",
            at = @At(value = "INVOKE", target = "Lcn/breezeth/ordertocook/util/CoinUtils;giveCoins(Lnet/minecraft/world/entity/player/Player;I)V"))
    private static void mrb$truncateDineInPayout(Player player, int amount, Operation<Void> original,
                                                 ServerLevel world, Player hostPlayer, ItemStack stack, CompoundTag nbt) {
        mrb$wrapPayoutGuard("truncate-dine-in", player, amount, original, world, hostPlayer, stack, nbt);
    }

    @WrapOperation(
            method = "settleDirectly",
            at = @At(value = "INVOKE", target = "Lcn/breezeth/ordertocook/util/CoinUtils;giveCoins(Lnet/minecraft/world/entity/player/Player;I)V"))
    private static void mrb$truncateDirectPayout(Player player, int amount, Operation<Void> original,
                                                 ServerLevel world, Player hostPlayer, ItemStack stack, CompoundTag nbt) {
        mrb$wrapPayoutGuard("truncate-direct", player, amount, original, world, hostPlayer, stack, nbt);
    }

    /** 拆包入口一：use（右键空气/方块回落面——潜行+铃单袋=拆包吞袋）。 */
    @Inject(method = "use", at = @At("HEAD"), cancellable = true)
    private void mrb$bellUnpackUse(Level world, Player user, InteractionHand hand,
                                   CallbackInfoReturnable<InteractionResultHolder<ItemStack>> cir) {
        try {
            ItemStack stack = user.getItemInHand(hand);
            if (!user.isShiftKeyDown()) {
                return;
            }
            if (world instanceof ServerLevel serverLevel && user instanceof ServerPlayer serverPlayer) {
                // 服务端识别=tryUnpackBellPackage 内 isActivePackage 权威单源（T2/F-8242——
                // 客户端标记门内移，D1 失败袋无标记也进权威门由 D2 拒拆）
                if (BellOrderRedirect.tryUnpackBellPackage(serverLevel, serverPlayer, stack)) {
                    cir.setReturnValue(InteractionResultHolder.sidedSuccess(stack, false));
                }
                return; // 非铃单袋（entry 权威否）=落回原生路径
            }
            // 客户端预测臂：标记+sneak 同拦（真伪判定在服务端——原生袋无标记零拦截）
            if (!mrb$isBellPackage(stack)) {
                return;
            }
            cir.setReturnValue(InteractionResultHolder.sidedSuccess(stack, true));
        } catch (Throwable t) {
            // E1/F-8232：拆包 Inject 抛=cir 不动回落原生（原生完成路径已被三锚抑制对铃单袋封锁→无害）
            mrb$guardLog(world, user, "bell-unpack-use", t);
        }
    }

    /** 拆包入口二：interactLivingEntity（右键实体面——delivery 袋原生此路恒 PASS，拦截零冲突）。 */
    @Inject(method = "interactLivingEntity", at = @At("HEAD"), cancellable = true)
    private void mrb$bellUnpackInteract(ItemStack stack, Player user, LivingEntity entity, InteractionHand hand,
                                        CallbackInfoReturnable<InteractionResult> cir) {
        try {
            if (!user.isShiftKeyDown()) {
                return;
            }
            if (user.level() instanceof ServerLevel serverLevel && user instanceof ServerPlayer serverPlayer) {
                // 服务端识别=tryUnpackBellPackage 内 isActivePackage 权威单源（T2/F-8242 同入口一）
                if (BellOrderRedirect.tryUnpackBellPackage(serverLevel, serverPlayer, stack)) {
                    cir.setReturnValue(InteractionResult.SUCCESS);
                }
                return;
            }
            if (!mrb$isBellPackage(stack)) {
                return;
            }
            cir.setReturnValue(InteractionResult.SUCCESS);
        } catch (Throwable t) {
            mrb$guardLog(user.level(), user, "bell-unpack-interact", t);
        }
    }

    // ============ 三锚抑制（B1/F-8229——原生完成路径对铃单袋封锁）============

    /** 锚一：trySubmitDelivery（:402 private static boolean——非潜行右击提交面）。 */
    @Inject(method = "trySubmitDelivery", at = @At("HEAD"), cancellable = true)
    private static void mrb$suppressNativeSubmit(ServerLevel world, Player player, ItemStack stack,
                                                 CompoundTag nbt, CallbackInfoReturnable<Boolean> cir) {
        try {
            if (mrb$suppressNativeComplete(world, player, stack)) {
                cir.cancel();
            }
        } catch (Throwable t) {
            // T3/F-8243：三锚兜底——降级=cir 不动回落原生（completed-gate 托管门+拆包门双层兜底，guardLog 留观测）
            mrb$guardLog(world, player, "suppress-submit", t);
        }
    }

    /**
     * 锚二：trySubmitDeliveryFromEntityUse（:319 public static InteractionResult——右键实体
     * 提交面）。返回值显式 PASS 非 cir.cancel()（cancel 对引用返回类型=注入 null，宿主
     * 调用方 OrderToCookMod :164/:218 「return result」null 外溢——PASS 语义安全：调用方
     * PASS 后落 trySubmitDineInFromEntityUse，其 :361 对带 delivery_pos 袋恒 PASS〔反编译
     * 实证〕=零资金零动作闭环）。
     */
    @Inject(method = "trySubmitDeliveryFromEntityUse", at = @At("HEAD"), cancellable = true)
    private static void mrb$suppressNativeEntityUse(ServerLevel world, Player player, ItemStack stack,
                                                    net.minecraft.world.entity.Entity entity,
                                                    CallbackInfoReturnable<InteractionResult> cir) {
        try {
            if (mrb$suppressNativeComplete(world, player, stack)) {
                cir.setReturnValue(InteractionResult.PASS);
            }
        } catch (Throwable t) {
            // T3/F-8243：三锚兜底——降级=cir 不动（PASS 面取 cancel 即 null 外溢禁形，guardLog 留观测）
            mrb$guardLog(world, player, "suppress-entity-use", t);
        }
    }

    /** 锚三：trySpawnDeliveryWhenNearby（:855 public static void——inventoryTick 48 格自动 spawn 面）。 */
    @Inject(method = "trySpawnDeliveryWhenNearby", at = @At("HEAD"), cancellable = true)
    private static void mrb$suppressNativeSpawn(ServerLevel world, Player player, ItemStack stack,
                                                CallbackInfo cir) {
        try {
            if (mrb$suppressNativeComplete(world, player, stack)) {
                cir.cancel();
            }
        } catch (Throwable t) {
            // T3/F-8243：三锚兜底——降级=cir 不动回落原生（自动 spawn 放行由托管门兜底，guardLog 留观测）
            mrb$guardLog(world, player, "suppress-spawn", t);
        }
    }

    /**
     * 三锚共用识别（R18 单源）：服务端门（SavedData 全局面客户端绝不可触）→hasEscrowEntry
     * 识别（T1/F-8241 R3-fix——全态含 pending：已退袋原生完成不抑制保退款闭环，替换
     * isActivePackage 活动态判据）→命中=节流 INFO 留审计面（抑制是设计行为非错误，
     * 键=native-complete-suppressed）+true。
     */
    @Unique
    private static boolean mrb$suppressNativeComplete(Level world, Player player, ItemStack stack) {
        if (!(world instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer)) {
            return false; // 服务端门——SavedData 全局面客户端绝不可触
        }
        CompoundTag nbt = DataCompat.copy(stack);
        if (nbt == null) {
            return false;
        }
        String orderId = nbt.getString("OrderId");
        if (orderId.isEmpty()) {
            return false;
        }
        String bagDim = nbt.getString("order_machine.dimension");
        if (PlayerOrderPayment.get(serverLevel.getServer()).hasEscrowEntry(orderId, bagDim)) {
            String key = RuntimeState.shopKey(bagDim, orderId.hashCode()) + "|native-complete-suppressed";
            if (RuntimeState.get().shouldLog(key, serverLevel.getGameTime(), 1200L)) {
                MRB$LOGGER.info("[mrb] 外卖包裹的原版自动结算已按设计拦截，结算以买家拆包为准（B1/F-8229）：orderId={} dim={}",
                        orderId, bagDim);
            }
            return true;
        }
        return false;
    }

    /** 客户端可读识别面（袋面 fork 标记——augment 写入，R18 键面单源=BellOrderRedirect.TAG_BELL_PACKAGE）。 */
    private static boolean mrb$isBellPackage(ItemStack stack) {
        CompoundTag nbt = DataCompat.copy(stack);
        return nbt != null && nbt.getBoolean(BellOrderRedirect.TAG_BELL_PACKAGE);
    }

    // ============ 护栏（E1/F-8232）============

    /**
     * 三 WrapOperation 共用护栏体（同文件合并不算判据复制——R18 单源）：截断→保币回退，
     * catch 内 original.call=截断失败≠吞钱（R13 守恒）。
     */
    @Unique
    private static void mrb$wrapPayoutGuard(String cbName, Player player, int amount,
                                            Operation<Void> original, ServerLevel world, Player hostPlayer,
                                            ItemStack stack, CompoundTag nbt) {
        try {
            if (player instanceof ServerPlayer sp
                    && SettlementGateway.truncateOtcPayout(world, sp, amount, stack, nbt)) {
                return; // 已截断记账（打单机累计账——语义 4）
            }
            original.call(player, amount); // 不可路由回退原发钱（币守恒）
        } catch (Throwable t) {
            // E1/F-8232：截断面护栏——catch 内 original.call 保币（R13）
            mrb$guardLog(world, player, cbName, t);
            original.call(player, amount);
        }
    }

    /** 服务端护栏节流 ERROR（entryGuard :86-91 同文案风格；键=dim+坐标|mixin-guard|回调名）。 */
    @Unique
    private static void mrb$guardLog(Level world, Player player, String cbName, Throwable t) {
        if (!(world instanceof ServerLevel serverLevel)) {
            return; // 客户端面无 RuntimeState（护栏降级动作已在调用点先行）
        }
        String key = RuntimeState.shopKey(serverLevel.dimension().location().toString(),
                player != null ? player.blockPosition().asLong() : 0L) + "|mixin-guard|" + cbName;
        if (RuntimeState.get().shouldLog(key, serverLevel.getGameTime(), 1200L)) {
            MRB$LOGGER.error("[mrb] mixin 回调异常拦截（降级动作已随 catch 臂——宿主链保活）：callback={} player={}",
                    cbName, player != null ? player.getGameProfile().getName() : "null", t);
        }
    }
}
