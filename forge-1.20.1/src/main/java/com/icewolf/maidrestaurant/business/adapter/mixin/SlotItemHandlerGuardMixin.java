package com.icewolf.maidrestaurant.business.adapter.mixin;

import com.icewolf.maidrestaurant.business.adapter.compat.otc.RestockCardBridge;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.SlotItemHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * SlotItemHandler 双拦（机制 2 锁定最小面「fork 记账卡所在槽玩家放/拿/换全拦」——WP10
 * 机制 2 重构载体映射：配对纸→补货卡〔mrb 锚键面判定=RestockCardBridge.isForkCard，
 * 玩家手作宿主原生补货卡无锚键=零干扰；用户裁 2026-12-02〕；net.minecraftforge.items
 * 宿主——Forge 1.20.1 换形，V5-WP4 首发）：①mayPlace HEAD 守卫=入栈为 fork 卡→拒（玩家
 * 任何 SlotItemHandler 槽位不可放入 fork 卡——含核心 12 槽；fork 卡由 fork 直插核心
 * handler，玩家手不应持有）；②mayPickup HEAD 守卫=槽位现栈为 fork 卡→拒（玩家不可从
 * 核心槽取走 fork 卡）。换/置换路径=
 * vanilla AbstractContainerMenu 交换需 slot.mayPickup∧slot.mayPlace 双过（PICKUP doClick
 * 交换分支）——两守卫天然覆盖放/拿/换三动作。
 *
 * <p>shift-click 快速移动面已核（1.20.1 mapped official 47.4.10 javap -c doClick 实证）：
 * QUICK_MOVE 分支在调 quickMoveStack 前先查 Slot.mayPickup（偏移 687），守卫②前置拦下
 * ——前置 RestaurantCoreContainer.quickMoveStack 自身无 mayPickup 检查（0.5.2 反编译
 * ：55-77 实证）不构成旁路。SWAP（数字键）/THROW（Q）同查 mayPickup；放置路径
 * safeInsert 查 mayPlace（防御深度 javap 实证）。creative 模式：菜单内点击路径同走
 * mayPickup/mayPlace（AbstractContainerMenu 无 creative 旁路——数字键换位走 mayPlace、
 * 中键克隆不落槽面）=双拦同样生效；真机复核项归 WP8 清单（施工定⑫）。</p>
 *
 * <p>锚点实证（mapped official 47.4.10 javap -p 字面）：SlotItemHandler.mayPlace(ItemStack)
 * /mayPickup(Player) 单参形态（1.20.1 Slot 单参签名——非 1.19 (Player,int) 旧签名），
 * 二者=vanilla Slot 覆写（生产 SRG 重命名——refmap 已接，别名=手写 refmap 资源实证面
 * m_5857_/m_8010_〔createMcpToSrg tsrg+universal jar javap 双证〕，dev official 面按注记
 * 原名命中）。守卫面收窄=物品身份判定（fork 卡仅 fork 构造+
 * 仅核心槽合法栖身——拆机掉落=ItemEntity 非槽位面，机制 1 清理链兜底+WP10 ③防掉落腿）；
 * 漏斗/管道摸不到
 * 核心槽（核心方块与 BE 无 capability 注册——机制 2 重推问六②实证）。零 @Shadow（守卫
 * 读面=方法参数与 Slot.getItem() 公开 getter——(Slot)(Object)this 虚分发到
 * SlotItemHandler.getItem()=handler 现栈，无字段绑定面）。R7：本包=mixin 配置声明包整包
 * 禁区，禁留非 mixin 类。</p>
 */
@Mixin(SlotItemHandler.class)
public abstract class SlotItemHandlerGuardMixin {

    @Inject(method = "mayPlace(Lnet/minecraft/world/item/ItemStack;)Z", at = @At("HEAD"), cancellable = true)
    private void mrb$blockCardPlace(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (RestockCardBridge.isForkCard(stack)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "mayPickup(Lnet/minecraft/world/entity/player/Player;)Z", at = @At("HEAD"), cancellable = true)
    private void mrb$blockCardPickup(Player player, CallbackInfoReturnable<Boolean> cir) {
        if (RestockCardBridge.isForkCard(((Slot) (Object) this).getItem())) {
            cir.setReturnValue(false);
        }
    }
}
