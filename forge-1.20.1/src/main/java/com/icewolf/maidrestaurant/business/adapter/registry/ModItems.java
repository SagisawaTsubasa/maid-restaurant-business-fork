package com.icewolf.maidrestaurant.business.adapter.registry;

import com.icewolf.maidrestaurant.business.MaidRestaurantBusiness;
import net.minecraft.world.item.Item;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * 物品注册（V5.0 注入形态——组合根装配面之一）。
 *
 * <p>V5 物品面按 WP 批次进入：菜单物品与健康证=隐藏不注册（⑨⑮定案——菜单由前置订单铃
 * 替代⑤、健康证功能被前置执照替代）；WP7 已落位（2026-11-30）=三 BlockItem。
 * 〔WP10 机制 2 重构：ForkOrderPaper 注册随入队段退役删除——补货卡=前置原生 restock_order
 * 物品（宿主注册表，fork 零自产物品；用户裁 2026-12-02）。〕WP1 只建注册管：条目随归属
 * WP 落。</p>
 *
 * <p>形态源流（R10 对拍登记 2026-11-27）：Neo 线空管形态对拍移植+Forge loader 换形
 * （{@code createItems}→{@code create(ForgeRegistries.ITEMS, ...)}）。</p>
 */
public final class ModItems {

    private ModItems() {
    }

    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, MaidRestaurantBusiness.MOD_ID);


    // V5-WP7 三 BlockItem（TooltipBlockItem=V4.1 business.item 同名类直迁同包；registryName
    // 与 tooltip 键=V4.1 同源；创造页签面=ModCreativeTabs）。
    public static final RegistryObject<Item> SCHEDULE_BOARD =
            ITEMS.register("schedule_board", () -> new TooltipBlockItem(ModBlocks.SCHEDULE_BOARD.get(), new Item.Properties(), "tooltips.maid_restaurant_business.schedule_board"));
    public static final RegistryObject<Item> JIUHU_STATION =
            ITEMS.register("jiuhu_station", () -> new TooltipBlockItem(ModBlocks.JIUHU_STATION.get(), new Item.Properties(), "tooltips.maid_restaurant_business.jiuhu_station"));
    public static final RegistryObject<Item> ORDER_CLIP =
            ITEMS.register("order_clip", () -> new TooltipBlockItem(ModBlocks.ORDER_CLIP.get(), new Item.Properties(), "tooltips.maid_restaurant_business.order_clip"));
}
