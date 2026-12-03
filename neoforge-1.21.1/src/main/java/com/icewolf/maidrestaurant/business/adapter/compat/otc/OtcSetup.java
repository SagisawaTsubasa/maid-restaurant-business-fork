package com.icewolf.maidrestaurant.business.adapter.compat.otc;

import com.icewolf.maidrestaurant.business.MaidRestaurantBusiness;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * OTC 桥件组合根接线（WP4 落位；前置 CommonRegistry.java:56-64 形态直迁——FMLCommonSetup
 * enqueueWork 串行域注册）。挂载=OtcStorage.registerAll（前置 MaidStorageRegistry——取料/
 * 送达腿经前置源注册表触达 OTC 冰箱/操作台）；0.5.3 起处理器注册步骤消失（SpecialOrderRegistry
 * 整类删，宿主 core 直调 specialOrder.getProcessor()——WP9 C6 机械改）。装配序依赖前置先行：
 * maid_restaurant 为本模组 required 前置，其 common setup 按依赖序先跑（MaidStorageRegistry/
 * CapabilityRegistry 已就绪）。注册面隔离=OtcCompat 消费批承诺兑现（Enabled/Failed 三句式
 * 日志；OTC mandatory 无 Skipping 分支）；enqueueWork 串行域=注册表并发前提（主线程天然
 * 串行）。重复注册防御：同 JVM 二次 FMLCommonSetup 不发生（每 JVM 一次）；同 id 重复注册
 * 前置侧 LinkedHashMap.put 覆盖——本类一次性调用面无此路径。总线归属：NeoForge 21.1 按
 * IModBusEvent 自动推断（FMLCommonSetupEvent 归 mod bus，@EventBusSubscriber modid-only
 * 形态正确）——F-8206 销案注记，SelfCheckV5Wp4 钉SETUP-注解行同口径（R2-fix 主题 H⑤）。
 */
@EventBusSubscriber(modid = MaidRestaurantBusiness.MOD_ID)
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
        // WP10 立牌桥：指南→成品菜营养菜单兼容规则（拍板①④——立牌模板营养门与 OTC 菜单
        // 面同源放行；同 id 重复注册抛=每 JVM 一次装配面，与 registerAll 同域串行）
        try {
            OtcBoardBridge.registerMenuRule();
        } catch (Throwable t) {
            LOGGER.error("Failed to register the cooking-guide menu rule; guide dishes will be excluded from OTC menus", t);
        }
    }

}
