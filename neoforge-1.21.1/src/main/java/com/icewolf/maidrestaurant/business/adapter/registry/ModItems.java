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
}
