package com.icewolf.maidrestaurant.business.adapter.mixin;

import com.icewolf.maidrestaurant.business.adapter.compat.otc.OtcRestockCards;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 拆餐厅核心防掉落（WP10 主题⑤——「拆机清链时核心槽内载体禁掉落（销毁/回收保护态，
 * 防女仆捡走死锁）」用户点名 2026-12-02；载体语义随机制 2 B 方案映射到 fork 补货卡）：
 * 宿主=前置 {@code RestaurantCoreBlockEntity#dropContents(Level,BlockPos)V}（0.5.3 反编译
 * :100-109——逐槽 Block.popResource；调用点=RestaurantCoreBlock.onRemove :58-64 拆机唯一
 * 路径）。@Redirect 单锚 popResource INVOKE：fork 补货卡（{@link OtcRestockCards#isForkCard}
 * ——OTC 捕获卡+预制卡双 kind）=销毁保护态（禁掉落，INFO 留痕含父单号便于对账）；
 * 其余槽（玩家原生卡/空）=原样直调零影响。卡销毁后对应 OTC 单由既有失败收尾链自愈
 * （纸常驻→心跳对账 EXPIRED→处置腿+托管退款扫描）——无悬空映射（卡面父单号仅存于卡，
 * 卡亡=映射亡，零清理残留）。
 *
 * <p>锚点实证：dropContents 为前置模组类（生产形态名稳定）；Block.popResource(Level,
 * BlockPos,ItemStack) vanilla 1.21.1 mojmap 公开静态（fork 生产代码 4 调用点同签名在案
 * ——DisposeOrderTask :286/:305/:330/:350）。@Redirect=普通方法 INVOKE（R1 禁构造器
 * Redirect 不触及）；popResource 调用为循环体内单 invoke（:103-107 唯一调用点）。
 * required 默认 true（defaultRequire=1——保护态失配=大声失败，防保护静默失效返掉落）。
 * R7：本包=mixin 配置声明包整包禁区。T5/[4] 家规护栏：回调体 catch(Throwable) 节流 ERROR
 * （键 core-drop-guard-err，同文件节流机制同族）+fail-open 回落原生 popResource（保护态
 * 短暂失效窗登记残余——实际触发验证归 WP8 真机构造坏 NBT 栈样本）。</p>
 */
@Mixin(com.mastermarisa.maid_restaurant.blockentity.RestaurantCoreBlockEntity.class)
public abstract class RestaurantCoreDropMixin {

    @Unique
    private static final Logger MRB$LOGGER = LoggerFactory.getLogger("mrb/RestaurantCoreDropMixin");

    @Redirect(method = "dropContents(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/level/block/Block;popResource(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/item/ItemStack;)V"))
    private void mrb$noCardDrop(Level level, BlockPos pos, ItemStack stack) {
        try {
            if (OtcRestockCards.isForkCard(stack)) {
                if (level instanceof ServerLevel serverLevel) {
                    String key = "core-drop-guard|"
                            + serverLevel.dimension().location() + "|" + pos.asLong();
                    if (com.icewolf.maidrestaurant.business.domain.RuntimeState.get()
                            .shouldLog(key, serverLevel.getGameTime(), 1200L)) {
                        MRB$LOGGER.info("[mrb] 拆核心保护：fork 补货卡销毁不落地（防女仆捡走死锁）：kind={} 子单={} parent={} pos={}",
                                OtcRestockCards.kindOf(stack), OtcRestockCards.childIdOf(stack),
                                OtcRestockCards.parentOf(stack), pos.toShortString());
                    }
                }
                return; // 销毁保护态（不 popResource——卡随拆机消失，OTC 单走既有失败收尾链）
            }
            net.minecraft.world.level.block.Block.popResource(level, pos, stack);
        } catch (Throwable t) {
            // T5/[4] 家规护栏：回调体异常禁穿宿主拆机链（onRemove）——fail-open=执行原生
            // popResource（栈不销毁，保护态短暂失效窗；isForkCard 自身异常无法判型，销毁有
            // 误伤玩家原生卡风险，fail-open+大声=两害取轻，与 SlotGuard 回落语义对称 R26）
            if (level instanceof ServerLevel serverLevel) {
                String key = "core-drop-guard-err|"
                        + serverLevel.dimension().location() + "|" + pos.asLong();
                if (com.icewolf.maidrestaurant.business.domain.RuntimeState.get()
                        .shouldLog(key, serverLevel.getGameTime(), 1200L)) {
                    MRB$LOGGER.error("[mrb] 拆核心防掉落回调异常（fail-open 执行原生 popResource，保护态短暂失效）：pos={}",
                            pos.toShortString(), t);
                }
            }
            net.minecraft.world.level.block.Block.popResource(level, pos, stack);
        }
    }
}
