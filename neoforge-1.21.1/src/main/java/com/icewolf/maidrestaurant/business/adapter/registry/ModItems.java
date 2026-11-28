package com.icewolf.maidrestaurant.business.adapter.registry;

import com.icewolf.maidrestaurant.business.MaidRestaurantBusiness;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 物品注册（V5.0 注入形态——组合根装配面之一）。
 *
 * <p>V5 物品面按 WP 批次进入：菜单物品与健康证=隐藏不注册（⑨⑮定案——菜单由前置订单铃
 * 替代⑤、健康证功能被前置执照替代）；ForkOrderPaper 配对纸（SpecialOrderItem 子类）随
 * WP4 OTC 桥件落。WP1 只建注册管。</p>
 */
public final class ModItems {

    private ModItems() {
    }

    public static final DeferredRegister.Items ITEMS =
            DeferredRegister.createItems(MaidRestaurantBusiness.MOD_ID);

    /**
     * ForkOrderPaper 配对纸（WP4 落位——机制 2 重推形态：SpecialOrderItem 子类·注册物品，
     * fork 直插核心槽不入玩家手=不加创造栏+无合成配方；stacksTo(1) 对齐前置 restock_order
     * 注册形态 ModItems.java:35）。前置 DeferredRegister.Items.registerItem 同 API 面。
     * lang 两键=R2-fix 随批（F-8214 部分成立档位：机械件）；model/texture 腿挂 WP7 资产批
     * ——客户端渲染面暂缺期=启动 WARN+missing model（粉黑棋盘）兜底，非 ERROR。
     */
    public static final net.neoforged.neoforge.registries.DeferredItem<net.minecraft.world.item.Item> FORK_ORDER_PAPER =
            ITEMS.registerItem("fork_order_paper", com.icewolf.maidrestaurant.business.adapter.compat.otc.ForkOrderPaper::new,
                    new net.minecraft.world.item.Item.Properties().stacksTo(1));
}
