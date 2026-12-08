package com.icewolf.maidrestaurant.business.adapter.compat.otc;

import com.icewolf.maidrestaurant.business.MaidRestaurantBusiness;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * OTC 桥件组合根接线（V5-WP4 Forge 线首发实现；前置 CommonRegistry common setup 形态直迁
 * ——FMLCommonSetup enqueueWork 串行域注册）。挂载=OtcStorage.registerAll（前置
 * MaidStorageRegistry——取料/送达腿经前置源注册表触达 OTC 冰箱/操作台〔055-1201 宿主升版
 * 2026-12-08：StorageRegistry→MaidStorageRegistry 同形改名〕）。〔WP10 机制 2 重构：
 * SpecialOrderRegistry 注册面随 ForkOrderProcessor 入队段退役删除——补货卡路由=宿主原生
 * RestockOrderProcessor 直调（核心 serverTick 按 getOrderType→宿主注册表自路由，fork 零
 * 注册步骤；用户裁 2026-12-02，Neo WP9 C6 同型先例）。〕装配序依赖前置先行：
 * maid_restaurant 为本模组 required 前置（mods.toml ordering=AFTER），其 common setup 按
 * 依赖序先跑（MaidStorageRegistry/CookCapabilityRegistry 已就绪——055-1201 后名）。注册面隔离=OtcCompat 消费批
 * 承诺兑现（Enabled/Failed 三句式日志；OTC mandatory 无 Skipping 分支）；enqueueWork 串行
 * 域=注册表并发前提（主线程天然串行）。重复注册防御：同 JVM 二次 FMLCommonSetup 不发生
 * （每 JVM 一次）；同 id 重复注册前置侧 LinkedHashMap.put 覆盖——本类一次性调用面无此路径。
 *
 * <p>R10 对拍换形登记（Forge 1.20.1，本批）：事件订阅=@Mod.EventBusSubscriber(bus=MOD)
 * 注解形态（Neo @EventBusSubscriber 换形——FMLCommonSetupEvent 属 mod bus 生命周期事件），
 * FMLCommonSetupEvent=net.minecraftforge.fml.event.lifecycle 包。</p>
 */
@Mod.EventBusSubscriber(modid = MaidRestaurantBusiness.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class OtcSetup {

    private static final Logger LOGGER = LoggerFactory.getLogger("MaidRestaurantBusiness/OtcSetup");

    private OtcSetup() {
    }

    @SubscribeEvent
    public static void onCommonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(OtcSetup::registerFaces);
    }

    private static void registerFaces() {
        try {
            OtcStorage.registerAll();
            LOGGER.info("Enabled integration faces with OTC (MaidStorageRegistry: otc_fridge + otc_counter)");
        } catch (Throwable t) {
            LOGGER.error("Failed to initialise the OTC storage faces; continuing without them", t);
        }
        // WP11 立牌桥：指南→成品菜营养菜单兼容规则（拍板①营养面——Neo OtcSetup 同位回植，
        // 与 OrderMachineMenuFoodsMixin 翻译面成套：营养门放行+收录点 id 翻译=同面两半）；
        // 同 id 重复注册抛=每 JVM 一次装配面，try/catch 大声失败（Neo 同形）
        try {
            OtcBoardBridge.registerMenuRule();
        } catch (Throwable t) {
            LOGGER.error("Failed to register the cooking-guide menu rule; guide dishes will be excluded from OTC menus", t);
        }
    }

}
