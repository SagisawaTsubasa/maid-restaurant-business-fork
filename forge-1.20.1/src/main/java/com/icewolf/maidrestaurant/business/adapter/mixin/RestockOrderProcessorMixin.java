package com.icewolf.maidrestaurant.business.adapter.mixin;

import com.icewolf.maidrestaurant.business.adapter.compat.otc.RestockCardBridge;
import com.mastermarisa.maid_restaurant.core.request.CookingRequest;
import com.mastermarisa.maid_restaurant.core.request.CookingRequestBus;
import com.mastermarisa.maid_restaurant.data.restaurant.RestaurantKey;
import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.nbt.CompoundTag;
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
 * 前置补货卡处理器注入面（WP10 日志清单观测+T-F9263 复合卡逐菜 detour）：
 * <ul>
 * <li><b>复合卡逐菜 detour</b>（T-F9263 真机清偿批 2026-12-03——Neo 主册 §1.10 同形
 *     回植）：process HEAD cancellable @Inject——{@link RestockCardBridge#isCompositeOtcCard}
 *     判复合卡（一单一卡多菜子条目，核心槽 12 格<并发单容量墙=F-9263 根因修法）→
 *     逐子条目 {@link RestockCardBridge#buildSubcard} 虚拟单菜卡→<b>直调宿主 process</b>
 *     （this 强转宿主=mixin 环境内合法；containers/current/inflight/findTargets/2400t
 *     缓存全原版语义零复刻=「扫描仍原版，原版 deficit/inflight/batch≤64 语义+
 *     requestSource(parent#dish) 子单派生不变」承载）；zone 缺=整卡早退
 *     （{@link RestockCardBridge#compositeZoneAbsent}——T1/[1] 对齐 Neo 整卡早退形，WARN
 *     restock-probe 有界键）；聚合=任一子菜入队即 true
 *     （宿主调用面返回值消费=core.setChanged〔serverTick :132-144 javap 实证〕，聚合
 *     语义安全）。单菜卡/玩家原生卡/预制卡不取消=原版路径（对单菜 fork 卡原生语义
 *     完整：格 0 区卡+格 1 指南+卡面 order_id）。坏子卡观测=解析边界四类 WARN
 *     （composite-zone-missing/composite-sub-no-dish/composite-sub-no-count/
 *     withdraw-sub-no-dish——T1/[1] 判据单源化随批，原「观测归重投臂」句随订正）+重投臂
 *     自愈。异常臂=ERROR+不取消（降级=原版读格 1 首菜语义=R5 装饰面降级申报——复合卡
 *     降级只产首菜 1 份，不崩服）。</li>
 * <li><b>主链恒开 INFO</b>（WP10 日志清单——process 入队成功）：@Redirect enqueue 单锚
 *     INVOKE（复合卡逐子菜与单菜卡两路径共用宿主 enqueue 点=本锚全覆盖——R21 宣称面=
 *     enqueue 锚点），入队参数形直读=请求 source/根菜/批量。≤64 批量=RestockOrderProcessor
 *     process min(deficit,64)（javap :189-193 实证）。</li>
 * <li><b>verbose 档</b>：process 每 240t 轮槽调用探针行（TAIL @Inject——卡参数形+返回值
 *     直读），R21 宣称面=「探针行+入队行」两点。复合卡在探针面按原样显示（kind=otc+
 *     卡面值——子菜细节归入队行逐条）。</li>
 * </ul>
 * 宿主=0.5.3 forge jar（process(ServerLevel,RestaurantKey,ItemStack)Z public——
 * javap-f-RestockOrderProcessor.txt :23 实证；enqueue(UUID,CookingRequest)V 调用点单
 * invoke :254-264 实证）。R21 残余登记：process 返回 false 的各拒绝臂=上游静默面，观测
 * 归捕获臂 WARN 与本探针行返回值。R7：本包=mixin 配置声明包整包禁区。R3：本文件含
 * mixin 注入→生产形态 apply 验证硬门（dev 形态不可用=build.gradle WP0 在案，真机归
 * 用户窗——计划书 §6 承载）。
 */
@Mixin(com.mastermarisa.maid_restaurant.core.order.RestockOrderProcessor.class)
public abstract class RestockOrderProcessorMixin {

    @Unique
    private static final Logger MRB$LOGGER = LoggerFactory.getLogger("mrb/RestockOrderProcessorMixin");

    @Inject(method = "process(Lnet/minecraft/server/level/ServerLevel;Lcom/mastermarisa/maid_restaurant/data/restaurant/RestaurantKey;Lnet/minecraft/world/item/ItemStack;)Z",
            at = @At("HEAD"), cancellable = true)
    private void mrb$compositeDetour(ServerLevel level, RestaurantKey restaurant, ItemStack order,
                                     CallbackInfoReturnable<Boolean> cir) {
        try {
            if (!RestockCardBridge.isCompositeOtcCard(order)) {
                return; // 单菜卡/玩家原生卡/预制卡=原版路径
            }
            // T1/[1]：zone 缺=整卡早退（对齐 Neo processCompositeCard :301-309 整卡早退形
            // ——省掉已知必空的逐槽空转；观测=解析边界 WARN 单点 compositeZoneAbsent，坏子
            // 卡自愈归重建臂）
            String warnKey = "restock-probe|" + level.dimension().location() + "|"
                    + (restaurant == null ? "?" : restaurant.uuid());
            if (RestockCardBridge.compositeZoneAbsent(level, warnKey, order)) {
                cir.setReturnValue(false);
                return;
            }
            boolean any = false;
            int slots = com.mastermarisa.maid_restaurant.item.RestockOrderItem.getInventory(order).getSlots();
            for (int s = com.mastermarisa.maid_restaurant.item.RestockOrderItem.SLOT_RECIPE;
                    s < slots; s++) {
                ItemStack sub = RestockCardBridge.buildSubcard(level, warnKey, order, s);
                if (sub == null) {
                    continue; // 坏子卡（键残缺/childId 坏/份数 ≤0）——观测=解析边界分句 WARN+重投臂自愈
                }
                if (((com.mastermarisa.maid_restaurant.core.order.RestockOrderProcessor) (Object) this)
                        .process(level, restaurant, sub)) {
                    any = true;
                }
            }
            cir.setReturnValue(any);
        } catch (Throwable t) {
            MRB$LOGGER.error("[mrb] 复合卡逐菜 detour 异常（回退宿主原版路径——R5 降级申报：只产格 1 首菜语义）", t);
            // 不取消=宿主原版路径（读格 1 首菜+卡面 count）
        }
    }

    @Redirect(method = "process(Lnet/minecraft/server/level/ServerLevel;Lcom/mastermarisa/maid_restaurant/data/restaurant/RestaurantKey;Lnet/minecraft/world/item/ItemStack;)Z",
            at = @At(value = "INVOKE",
                    target = "Lcom/mastermarisa/maid_restaurant/core/request/CookingRequestBus;enqueue(Ljava/util/UUID;Lcom/mastermarisa/maid_restaurant/core/request/CookingRequest;J)V"))
    private void mrb$logEnqueue(CookingRequestBus bus, UUID restaurant, CookingRequest request,
            long gameTime) {
        // 055-1201 宿主升版（2026-12-08）：0.5.5 enqueue 加 gameTime 参〔官方 jar javap
        // enqueue(UUID,CookingRequest,long) 实证；createdAt<=0 落戳——Neo 同面同改〕，
        // handler 补 long 直传（Neo 51c766d RestockOrderProcessorMixin 同形）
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
            RestockCardBridge.CardSpec spec = RestockCardBridge.readCard(order);
            String dish = spec != null ? spec.dish() : "?";
            CompoundTag probeTag = order.getTag();
            MRB$LOGGER.info("[mrb] 补货卡轮槽探针（verbose）：composite={} parent={} 需求份数={} dish={} 返回={}",
                    RestockCardBridge.isCompositeOtcCard(order),
                    probeTag != null && probeTag.contains(RestockCardBridge.TAG_OTC_ORDER_ID)
                            ? probeTag.getString(RestockCardBridge.TAG_OTC_ORDER_ID) : "?",
                    com.mastermarisa.maid_restaurant.item.RestockOrderItem.getCount(order),
                    dish, cir.getReturnValue());
        } catch (Throwable t) {
            MRB$LOGGER.error("[mrb] 补货卡探针观测异常拦截（仅日志面降级）", t);
        }
    }
}
