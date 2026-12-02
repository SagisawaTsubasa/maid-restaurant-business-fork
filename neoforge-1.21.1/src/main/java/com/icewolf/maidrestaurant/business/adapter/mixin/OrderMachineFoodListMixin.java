package com.icewolf.maidrestaurant.business.adapter.mixin;

import cn.breezeth.ordertocook.block.entity.OrderMachineBlockEntity;
import com.icewolf.maidrestaurant.business.adapter.compat.otc.OtcBoardBridge;
import com.mastermarisa.maid_restaurant.item.CookingGuideItem;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * OTC 菜单收录点 FoodList 翻译（WP11 主题④——2026-12-02 真机定谳 dd000010
 * foods={{maid_restaurant:cooking_guide=2}} 卡死捕获链的根因修复面，Neo 线先行）。
 * 宿主=OTC {@code OrderMachineBlockEntity#getMenuFoodsForBoardPos(ServerLevel, long)}
 * （1.3.6 反编译 :644-666，private static——菜单收录唯一合流点：getBoundBoardMenuFoods
 * :573 与 getMenuFoods :586 两入口全部落到本方法；收录动作=:658 {@code var9.add(s.getItem())}）。
 *
 * <p>根因链（WP10 立牌桥拍板①②落地后显形）：带配方烹饪指南占据立牌模板位、
 * MenuFoodCompatApi 规则（{@link OtcBoardBridge#registerMenuRule}）放行其
 * ORDER_GENERATION 营养门——但收录动作取 {@code s.getItem()} 原样塞表：菜单进的是
 * cooking_guide 指南本 id 而非成品菜 id，下游四消费面全伤=①订单纸 FoodList 显示指南键
 * （OrderGenerator generateFoodList :268-321 直吃本表）②捕获建卡查表 miss（
 * OrderTranslator→findGuideForDish("maid_restaurant:cooking_guide") 恒 null=真机
 * dd000010 女仆不动卡死捕获链）③OTC 原生 PACK 判定（tryPackOrder 匹配 FoodList 物品）
 * 失配④REWARD 赏金饿度（ChefTakeOrderTask scorePaper 饱和度分母）恒 0。本 mixin=收录
 * 点单点翻译：模板栈→成品 Item（{@link OtcBoardBridge#dishItemOfGuide} 查表——recipe_root
 * 首样品注册键单源）；非指南栈原样直返=零接触。</p>
 *
 * <p>形态=@Redirect 单锚（宿主方法内 {@code ItemStack.getItem()} 调用恰 1 处=:658 收录
 * 动作——grep 全方法体实读；@ModifyExpressionValue 拿不到局部变量栈上下文〔handler 只收
 * 目标方法形参+原值，模板栈 s 为局部量〕故取 @Redirect receiver 形=RestaurantCoreDropMixin
 * 同款先例，vanilla 目标零 refmap=NeoForge 21.1 运行时 mojmap 既有 apply 实证）。
 * 护栏=T5 家规（WP10 R1-fix 同批 11 回调 catch(Throwable) 纪律）：回调体 try/catch
 * fail-open=原 Item 直返（翻译缺席=修复前现状形态，不炸菜单生成链）+静态毫秒墙钟 1s
 * 节流 ERROR（SlotItemHandlerGuardMixin T5 先例——本回调无 world 上下文不可 RuntimeState
 * 服务端面）。required=defaultRequire=1（翻译点失配=大声失败——真机 dd000010 根因面禁
 * 静默降级）。目标类=OTC BE 注册期类加载（净世界 runServer 可证 apply——RestockOrder-
 * ProcessorMixin 净世界未加载残余的反例对照：ModBlocks 注册 BE Type 引用本类=注册期即载）。
 * R7：本包=mixin 配置声明包整包禁区。</p>
 */
@Mixin(OrderMachineBlockEntity.class)
public abstract class OrderMachineFoodListMixin {

    @Unique
    private static final Logger MRB$LOGGER = LoggerFactory.getLogger("mrb/OrderMachineFoodListMixin");

    /** 护栏节流闩（毫秒墙钟 1s——SlotItemHandlerGuardMixin T5 同款：无 world 上下文面）。 */
    @Unique
    private static long MRB$LAST_GUARD_MS = 0L;

    /**
     * 收录动作翻译（:658 收录点单锚）：指南栈→成品菜 Item（查表 null/异常=原 Item 直返
     * fail-open）；非指南栈=原 Item 直返（原生菜单语义零接触）。
     */
    @Redirect(
            method = "getMenuFoodsForBoardPos(Lnet/minecraft/server/level/ServerLevel;J)Ljava/util/List;",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/item/ItemStack;getItem()Lnet/minecraft/world/item/Item;"))
    private static Item mrb$translateTemplateItem(ItemStack templateStack) {
        try {
            Item dish = OtcBoardBridge.dishItemOfGuide(templateStack);
            if (dish != null) {
                return dish;
            }
            // L2/R17（R1-fix T1）：指南在而查表缺席=换版漂移面可见（forge |menufood|miss
            // 同点对拍密度对齐；毫秒闩与异常臂同窗互抑 ≤1s——复用既有 MRB$LAST_GUARD_MS
            // 零新字段；非指南栈=原生菜单语义保持零接触零日志）
            if (templateStack.getItem() instanceof CookingGuideItem) {
                long missNow = System.currentTimeMillis();
                if (missNow - MRB$LAST_GUARD_MS >= 1000L) {
                    MRB$LAST_GUARD_MS = missNow;
                    MRB$LOGGER.warn("[mrb] FoodList 翻译 miss（指南在而查表缺席，原 Item 收录）：item={}",
                            BuiltInRegistries.ITEM.getKey(templateStack.getItem()));
                }
            }
        } catch (Throwable t) {
            long now = System.currentTimeMillis();
            if (now - MRB$LAST_GUARD_MS >= 1000L) {
                MRB$LAST_GUARD_MS = now;
                MRB$LOGGER.error("[mrb] FoodList 翻译异常拦截（降级=模板栈原 Item 收录）", t);
            }
        }
        return templateStack.getItem();
    }
}
