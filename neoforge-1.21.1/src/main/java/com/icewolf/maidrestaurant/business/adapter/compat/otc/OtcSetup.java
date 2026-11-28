package com.icewolf.maidrestaurant.business.adapter.compat.otc;

import com.icewolf.maidrestaurant.business.MaidRestaurantBusiness;
import com.mastermarisa.maid_restaurant.core.order.SpecialOrderRegistry;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * OTC 桥件组合根接线（WP4 落位；前置 CommonRegistry.java:56-64 形态直迁——FMLCommonSetup
 * enqueueWork 串行域注册）。两挂载：①OtcStorage.registerAll（前置 StorageRegistry——取料/
 * 送达腿经前置源注册表触达 OTC 冰箱/操作台）；②SpecialOrderRegistry.register（核心槽轮询
 * →fork 处理器路由，前置 CommonRegistry.registerOrders :72-74 同构）。装配序依赖前置先行：
 * maid_restaurant 为本模组 required 前置，其 common setup 按依赖序先跑（StorageRegistry/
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
        event.enqueueWork(OtcSetup::registerProcessor);
    }

    private static void registerFaces() {
        try {
            OtcStorage.registerAll();
            LOGGER.info("Enabled integration faces with OTC (StorageRegistry: otc_fridge + otc_counter)");
        } catch (Throwable t) {
            LOGGER.error("Failed to initialise the OTC storage faces; continuing without them", t);
        }
    }

    private static void registerProcessor() {
        try {
            SpecialOrderRegistry.register(new ForkOrderProcessor());
            LOGGER.info("Enabled integration order processor with OTC (SpecialOrderRegistry: {})",
                    ForkOrderPaper.ORDER_TYPE);
        } catch (Throwable t) {
            LOGGER.error("Failed to initialise the fork order processor; continuing without it", t);
        }
    }
}
