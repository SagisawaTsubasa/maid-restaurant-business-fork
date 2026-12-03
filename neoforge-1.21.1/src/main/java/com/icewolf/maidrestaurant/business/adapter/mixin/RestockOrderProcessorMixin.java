package com.icewolf.maidrestaurant.business.adapter.mixin;

import com.icewolf.maidrestaurant.business.adapter.compat.otc.OtcRestockCards;
import com.mastermarisa.maid_restaurant.core.request.CookingRequest;
import com.mastermarisa.maid_restaurant.core.request.CookingRequestBus;
import com.mastermarisa.maid_restaurant.data.restaurant.RestaurantKey;
import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 前置补货卡处理器观测面（WP10 日志清单 2026-12-02 用户裁——机制 2 B 方案后入队段=
 * 前置白拿 {@code RestockOrderProcessor.process}，fork 面日志经本 mixin 承载）：
 * <ul>
 * <li><b>主链恒开 INFO</b>：process 入队成功（orderId/dish/batch——@Redirect enqueue 单锚
 *     INVOKE，入队参数形直读=请求 source/根菜/批量，日志清单「process 入队成功」落位；
 *     原文案=退役 ForkOrderProcessor debug 转正）。≤64 批量=RestockOrderProcessor :74
 *     min(deficit, maxBatch>0?maxBatch:64)——0.5.5 max_batch 0=回落 64。</li>
 * <li><b>verbose 档（GlobalConfig.verboseLog）</b>：process 每 240t 轮槽调用探针行（TAIL
 *     @Inject——卡参数形+返回值直读：子单/parent/需求份数/成品菜/返回臂），R21 宣称面=
 *     「探针行+入队行」两点，卡内 gap/current/inflight 中间量为上游局部量不落日志
 *     （不可静态钉面登记残余）。</li>
 * </ul>
 * 宿主=1.3.6/0.5.5 联动面（process(ServerLevel,RestaurantKey,ItemStack)Z :39-92 实证；
 * enqueue(UUID,CookingRequest,long)V :80 调用点单 invoke——0.5.5 enqueue 加 gameTime 参
 * （CookingRequestBus :42，createdAt<=0 落戳），handler 补 long 直传）。R21 残余登记：process 返回 false
 * 的各拒绝臂（zone 超 128/无指南/无目标/存量足）=上游静默面，观测归捕获臂 WARN 与
 * 本探针行返回值。apply 证据=v5-inject-055 R1-fix 起 LedgerEventRouter.onServerStarted
 * 「补货卡接线」自检强制类加载本目标类+runServer MIXIN-APPLIED 14/14 双锚（runServer
 * 实证合并方法对 getDeclaredMethods 反射不可见——合并方法扫描腿撤除，见 router 方法
 * 注）；process 被真补货卡触达的行为面=真机清单残余照旧。R7：本包=mixin 配置声明包
 * 整包禁区。
 */
@Mixin(com.mastermarisa.maid_restaurant.core.order.RestockOrderProcessor.class)
public abstract class RestockOrderProcessorMixin {

    @Unique
    private static final Logger MRB$LOGGER = LoggerFactory.getLogger("mrb/RestockOrderProcessorMixin");

    @Redirect(method = "process(Lnet/minecraft/server/level/ServerLevel;Lcom/mastermarisa/maid_restaurant/data/restaurant/RestaurantKey;Lnet/minecraft/world/item/ItemStack;)Z",
            at = @At(value = "INVOKE",
                    target = "Lcom/mastermarisa/maid_restaurant/core/request/CookingRequestBus;enqueue(Ljava/util/UUID;Lcom/mastermarisa/maid_restaurant/core/request/CookingRequest;J)V"))
    private void mrb$logEnqueue(CookingRequestBus bus, UUID restaurant, CookingRequest request, long gameTime) {
        bus.enqueue(restaurant, request, gameTime);
        try {
            String dishId = "?";
            var samples = request.root.getIngredient().getItems();
            if (samples.length > 0) {
                dishId = BuiltInRegistries.ITEM.getKey(samples[0].getItem()).toString();
            }
            MRB$LOGGER.info("[mrb] 补货卡产请求（process 入队成功）：source={} dish={} batch={} pool={}",
                    request.source, dishId, request.root.getCount(), restaurant);
        } catch (Throwable t) {
            MRB$LOGGER.error("[mrb] 补货卡入队观测异常拦截（入队已发生，仅日志面降级）", t);
        }
    }

    /**
     * F-9263 复合卡逐菜展开（真机清偿批步骤 5b）：HEAD @Inject cancellable——fork 复合卡
     * （{@link OtcRestockCards#isCompositeCard}）→ {@link OtcRestockCards#processCompositeCard}
     * 逐子条目临时卡递归 INSTANCE.process（原版 deficit/inflight/batch≤64/containers 缓存
     * 语义零复制——临时卡非复合=本注入零触碰走 vanilla；requestSource(parent#dish) 子单
     * 派生不变）。返回值=任一子条目产请求（vanilla 返回值语义，core tick setChanged 面照常）。
     * 护栏 catch(Throwable)+返回 false（观测面=捕获臂 WARN+TAIL 探针行——错误必须响）。
     * R1：普通方法 HEAD（非构造器）；R7：本包=mixin 配置声明包整包禁区。
     */
    @Inject(method = "process(Lnet/minecraft/server/level/ServerLevel;Lcom/mastermarisa/maid_restaurant/data/restaurant/RestaurantKey;Lnet/minecraft/world/item/ItemStack;)Z",
            at = @At("HEAD"), cancellable = true)
    private void mrb$compositeExpand(ServerLevel level, RestaurantKey restaurant, ItemStack order,
            CallbackInfoReturnable<Boolean> cir) {
        try {
            if (OtcRestockCards.isCompositeCard(order)) {
                cir.setReturnValue(OtcRestockCards.processCompositeCard(level, restaurant, order));
            }
        } catch (Throwable t) {
            MRB$LOGGER.error("[mrb] 复合卡展开异常拦截（返回 false=本拍无产请求，下轮槽重试）", t);
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "process(Lnet/minecraft/server/level/ServerLevel;Lcom/mastermarisa/maid_restaurant/data/restaurant/RestaurantKey;Lnet/minecraft/world/item/ItemStack;)Z",
            at = @At("TAIL"))
    private void mrb$probeLog(ServerLevel level, RestaurantKey restaurant, ItemStack order,
                              CallbackInfoReturnable<Boolean> cir) {
        try {
            if (!com.icewolf.maidrestaurant.business.adapter.config.GlobalConfig.verboseLog()) {
                return;
            }
            String key = "restock-probe|" + level.dimension().location() + "|"
                    + (restaurant == null ? "?" : restaurant.uuid());
            if (!com.icewolf.maidrestaurant.business.domain.RuntimeState.get()
                    .shouldLog(key, level.getGameTime(), 600L)) {
                return;
            }
            String dish = OtcRestockCards.cardTargetId(order);
            MRB$LOGGER.info("[mrb] 补货卡轮槽探针（verbose）：kind={} 子单={} parent={} 需求份数={} dish={} 返回={}",
                    OtcRestockCards.kindOf(order), OtcRestockCards.childIdOf(order),
                    OtcRestockCards.parentOf(order),
                    com.mastermarisa.maid_restaurant.item.RestockOrderItem.getCount(order),
                    dish == null ? "?" : dish, cir.getReturnValue());
        } catch (Throwable t) {
            MRB$LOGGER.error("[mrb] 补货卡探针观测异常拦截（仅日志面降级）", t);
        }
    }
}
