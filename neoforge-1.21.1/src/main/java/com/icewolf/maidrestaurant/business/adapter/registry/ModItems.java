package com.icewolf.maidrestaurant.business.adapter.registry;

import com.icewolf.maidrestaurant.business.MaidRestaurantBusiness;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 物品注册（V5.0 注入形态——组合根装配面之一）。
 *
 * <p>V5 物品面按 WP 批次进入：菜单物品与健康证=隐藏不注册（⑨⑮定案——菜单由前置订单铃
 * 替代⑤、健康证功能被前置执照替代）；fork_order_paper 配对纸注册面已随机制 2 B 方案
 * 退役（WP10——生成物=前置原生补货卡 restock_order，零 fork 自产物品）；WP7 已落位
 * （2026-11-30）=三 BlockItem。WP1 只建注册管。</p>
 */
public final class ModItems {

    private ModItems() {
    }

    public static final DeferredRegister.Items ITEMS =
            DeferredRegister.createItems(MaidRestaurantBusiness.MOD_ID);

    // V5-WP7 三 BlockItem（TooltipBlockItem=V4.1 business.item 同名类直迁同包；registryName
    // 与 tooltip 键=Forge 线同源；创造页签面=ModCreativeTabs）。
    public static final net.neoforged.neoforge.registries.DeferredItem<net.minecraft.world.item.Item> SCHEDULE_BOARD =
            ITEMS.registerItem("schedule_board",
                    props -> new TooltipBlockItem(ModBlocks.SCHEDULE_BOARD.get(), props, "tooltips.maid_restaurant_business.schedule_board"),
                    new net.minecraft.world.item.Item.Properties());
    public static final net.neoforged.neoforge.registries.DeferredItem<net.minecraft.world.item.Item> JIUHU_STATION =
            ITEMS.registerItem("jiuhu_station",
                    props -> new TooltipBlockItem(ModBlocks.JIUHU_STATION.get(), props, "tooltips.maid_restaurant_business.jiuhu_station"),
                    new net.minecraft.world.item.Item.Properties());
    public static final net.neoforged.neoforge.registries.DeferredItem<net.minecraft.world.item.Item> ORDER_CLIP =
            ITEMS.registerItem("order_clip",
                    props -> new TooltipBlockItem(ModBlocks.ORDER_CLIP.get(), props, "tooltips.maid_restaurant_business.order_clip"),
                    new net.minecraft.world.item.Item.Properties());

    // V5.0.1 女仆营业中！（物品面第四件，首件纯 Item 非 BlockItem；开书走 Patchouli API，
    // ModList 软闸+隔离类=PatchouliHandbookItem；创造页签面=ModCreativeTabs）。
    public static final net.neoforged.neoforge.registries.DeferredItem<net.minecraft.world.item.Item> PATCHOULI_HANDBOOK =
            ITEMS.registerItem("patchouli_handbook",
                    PatchouliHandbookItem::new,
                    new net.minecraft.world.item.Item.Properties());
}
