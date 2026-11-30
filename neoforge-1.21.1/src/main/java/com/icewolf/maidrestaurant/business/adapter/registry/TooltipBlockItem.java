package com.icewolf.maidrestaurant.business.adapter.registry;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Block;

import javax.annotation.Nullable;

/**
 * 带灰色 Shift 说明的方块物品（V4.1 business.item.TooltipBlockItem 直迁，包位换
 * adapter.registry=注册面伴生类；Forge 线 WP7 81f4d14 同源移植）。
 * 按住 Shift 时显示一条或多条说明文案（使用传入的 translation key），
 * 未按住时提示玩家按下 Shift 查看详情。
 *
 * <p>1.21.1 换形：appendHoverText 签名改 {@code (ItemStack, Item.TooltipContext,
 * List&lt;Component&gt;, TooltipFlag)}（1.20.1 的 @Nullable Level 参数面退役，vanilla
 * Item.java:277 实证）；@OnlyIn(Dist.CLIENT) 注解随 Forge 移除——方法体仅在客户端
 * tooltip 构建路径执行（Screen 引用=惰性解析，dedicated server 不触发类加载，
 * NeoForge 1.21.1 常规做法）。</p>
 */
public class TooltipBlockItem extends BlockItem {
    private final String[] tooltipKeys;

    public TooltipBlockItem(Block block, Item.Properties properties, String... tooltipKeys) {
        super(block, properties);
        this.tooltipKeys = tooltipKeys;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        if (Screen.hasShiftDown()) {
            for (String key : tooltipKeys) {
                tooltip.add(Component.translatable(key).withStyle(ChatFormatting.GRAY));
            }
        } else {
            tooltip.add(Component.translatable("tooltips.maid_restaurant_business.shift_hint")
                    .setStyle(Style.EMPTY.withColor(ChatFormatting.DARK_GRAY).withItalic(true)));
        }
    }
}
