package com.icewolf.maidrestaurant.business.adapter.mixin;

import com.icewolf.maidrestaurant.business.adapter.compat.otc.OtcRestockCards;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * SlotItemHandler 双拦（机制 2 锁定最小面「配对纸所在槽玩家放/拿/换全拦——1 只 mixin 双
 * 拦截」，wiki 0.5.4 2026-11-26 用户裁）：①mayPlace HEAD 守卫=入栈为 ForkOrderPaper→拒
 * （玩家任何 SlotItemHandler 槽位不可放入 fork 纸——含核心 12 槽；fork 纸由 fork 直插，
 * 玩家手不应持有）；②mayPickup HEAD 守卫=槽位现栈为 ForkOrderPaper→拒（玩家不可从核心
 * 槽取走配对纸）。换/置换路径=vanilla AbstractContainerMenu 交换需 slot.mayPickup∧
 * slot.mayPlace 双过（PICKUP doClick 交换分支）——两守卫天然覆盖放/拿/换三动作。
 *
 * <p>锚点实证（NeoForge 21.1.251 sources jar 字面）：SlotItemHandler.mayPlace(ItemStack)
 * :26-30/mayPickup(Player) :65-67（单参形态——vanilla 1.21.1 Slot.mayPickup(Player)，
 * 非 (Player,int) 旧签名）；itemHandler=private final :16、index=protected final :17——
 * @Shadow 精确锚定，apply 期失配=大声失败。守卫面收窄=物品身份判定（fork 补货卡仅
 * fork 构造+仅核心槽合法栖身——拆机掉落=ItemEntity 非槽位面，RestaurantCoreDropMixin
 * 保护态兜底；玩家原生 RestockOrderItem（无 fork_card_kind 键）恒放行零误伤）；
 * 漏斗/管道摸不到核心槽（核心方块与 BE 无 capability 注册——机制 2 重推问六②实证）。
 * creative 模式：菜单内点击路径同走 mayPickup/mayPlace（AbstractContainerMenu 无 creative
 * 旁路——数字键换位走 mayPlace、中键克隆不落槽面）=双拦同样生效；真机复核项归 WP8 清单
 * （施工定⑫）。R7：本包=mixin 配置声明包整包禁区，禁留非 mixin 类。T5/[4] 家规护栏：
 * 两回调 catch(Throwable) 节流 ERROR（静态闩毫秒墙钟 1s——槽位面无 world 上下文+双端
 * 调用，RuntimeState 服务端面禁触）+fail-open=cir 不动放行原生判定接管（同批 8 回调
 * 家规对齐；实际触发验证归 WP8 真机）。</p>
 */
@Mixin(SlotItemHandler.class)
public abstract class SlotItemHandlerGuardMixin {

    @Unique
    private static final Logger MRB$LOGGER = LoggerFactory.getLogger("mrb/SlotItemHandlerGuardMixin");

    /** 护栏日志静态闩（双端调用面——RuntimeState 服务端面禁触，毫秒墙钟 1s 节流，OrderMachineScreenMixin client 先例同族）。 */
    @Unique
    private static long mrb$lastGuardLogAt = 0L;

    @Shadow
    @Final
    private IItemHandler itemHandler;

    @Shadow
    @Final
    protected int index;

    @Inject(method = "mayPlace", at = @At("HEAD"), cancellable = true)
    private void mrb$blockPaperPlace(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        try {
            if (OtcRestockCards.isForkCard(stack)) {
                cir.setReturnValue(false);
            }
        } catch (Throwable t) {
            // T5/[4] 家规护栏：判据抛=cir 不动放行原生 mayPlace 判定接管（fail-open 同语义）
            mrb$guardLog("guard-mixin-place", t);
        }
    }

    @Inject(method = "mayPickup", at = @At("HEAD"), cancellable = true)
    private void mrb$blockPaperPickup(Player player, CallbackInfoReturnable<Boolean> cir) {
        try {
            if (OtcRestockCards.isForkCard(this.itemHandler.getStackInSlot(this.index))) {
                cir.setReturnValue(false);
            }
        } catch (Throwable t) {
            // T5/[4] 家规护栏：判据抛=cir 不动放行原生 mayPickup 判定接管（fail-open 同语义）
            mrb$guardLog("guard-mixin-pickup", t);
        }
    }

    /** 护栏节流 ERROR（槽位面无 world 上下文+双端调用——1s 静态闩节流，cause 串字面单点入消息体 R18/R26）。 */
    @Unique
    private static void mrb$guardLog(String cause, Throwable t) {
        long now = System.currentTimeMillis();
        if (now - mrb$lastGuardLogAt >= 1000L) {
            mrb$lastGuardLogAt = now;
            MRB$LOGGER.error("[mrb] mixin 回调异常拦截（降级动作=不 setReturnValue 放行原生判定——宿主链保活）：callback={}", cause, t);
        }
    }
}
