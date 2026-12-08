package com.icewolf.maidrestaurant.business;

import com.icewolf.maidrestaurant.business.adapter.compat.otc.OtcCompat;
import com.icewolf.maidrestaurant.business.adapter.config.GlobalConfig;
import com.icewolf.maidrestaurant.business.adapter.network.CollectNetwork;
import com.icewolf.maidrestaurant.business.adapter.network.ScheduleBoardNetwork;
import com.icewolf.maidrestaurant.business.adapter.registry.ModBlockEntities;
import com.icewolf.maidrestaurant.business.adapter.registry.ModBlocks;
import com.icewolf.maidrestaurant.business.adapter.registry.ModCreativeTabs;
import com.icewolf.maidrestaurant.business.adapter.registry.ModItems;
import com.icewolf.maidrestaurant.business.adapter.registry.ModMenuTypes;
import com.icewolf.maidrestaurant.business.adapter.registry.ModSounds;
import com.icewolf.maidrestaurant.business.adapter.registry.ShopCapabilities;
import com.icewolf.maidrestaurant.business.domain.ledger.ShopLedger;
import com.icewolf.maidrestaurant.business.presentation.ScheduleBoardClient;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 女仆餐厅：营业中——V5.0 桥梁（注入形态）入口（组合根）。
 *
 * <p>V5.0 定位=OTC 餐厅 × 女仆餐厅的桥梁：让女仆经营带 OTC 设备的餐厅。形态=注入
 * （2026-11-26 终裁）：前置 maid_restaurant 0.5.5〔055-1201 宿主升版起；WP9b 兼容适配起 0.5.3——
 * R1-fix 2026-12-08 字面订正〕/ OTC 1.3.6 / TLM 均为运行时依赖
 * （独立 jar，不在本 jar），本模组=独立模组，通过前置公开 API + mixin 注入扩展前置能力
 * （分层=wiki 0.5.2：门面 presentation / 跑腿 adapter / 账房 domain）。本类只做开机总装
 * （零业务逻辑），组合根序=注册五件→开 OTC 总闸→挂账本入口（WP3）——WP1 落位（2026-11-27
 * 回植批，对拍 Neo da63923）：注册面五管（Blocks/Items/BlockEntities/CreativeTabs/
 * MenuTypes——Forge 线第五管=MenuTypes，Neo 对应件=ModAttachments，loader 差异见
 * ModMenuTypes 类注）+全局配置注册（COMMON global.toml）+OtcCompat.open() 总闸
 * （OTC 在 mods.toml mandatory=true，缺席=构造期大声失败崩，禁半桥静默启动）。</p>
 *
 * <p>V4.1 树与旧 V5 尝试全史不在本分支（R24 版本代际分离，2026-11-27 用户裁）：恢复/参照
 * 路径=backup/v5-effort-forge-20261127 分支（α 蓝本）与 v5-inject-forge 分支。</p>
 */
@Mod(MaidRestaurantBusiness.MOD_ID)
public final class MaidRestaurantBusiness {

    public static final String MOD_ID = "maid_restaurant_business";

    /** 全局配置文件名（相对 config/ 目录；0.3 起的本模组配置子目录惯例沿用）。 */
    public static final String GLOBAL_CONFIG_FILE = "maid_restaurant_business/global.toml";

    private static final Logger LOGGER = LoggerFactory.getLogger("mrb/Main");

    public MaidRestaurantBusiness() {
        IEventBus modEventBus = FMLJavaModLoadingContext.get().getModEventBus();
        // 组合根开机序（wiki 0.5.2）：注册五件 → 开 OTC 总闸 → 挂账本入口（WP3）
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, GlobalConfig.SPEC, GLOBAL_CONFIG_FILE);
        ModBlocks.BLOCKS.register(modEventBus);
        ModItems.ITEMS.register(modEventBus);
        ModBlockEntities.BLOCK_ENTITIES.register(modEventBus);
        ModCreativeTabs.CREATIVE_TABS.register(modEventBus);
        ModMenuTypes.MENU_TYPES.register(modEventBus);
        ModSounds.SOUND_EVENTS.register(modEventBus); // T-P3 closing_bell（铃声腿缓建挂账清偿）
        // V5 WP1：开 OTC 总闸（注册五件之后——组合根序；OTC mandatory 缺席即构造期大声失败）
        OtcCompat.open();
        // V5 WP3：capability 类注册接线（mod bus——D5 载体注册面）+账本流水粒度开关装配
        // （domain 禁依赖 adapter——供给器注入面，V4.1 主类装配形态直迁）
        modEventBus.addListener(ShopCapabilities::onRegisterCapabilities);
        ShopLedger.installFlowDetail(() -> GlobalConfig.EARNINGS_FLOW_DETAIL.get());
        // V5 WP5：收款栏网络通道装配（wire v12 SimpleChannel 三载荷——commonSetup 主线程
        // enqueueWork 段；CollectNetwork.register 幂等守卫自护，R14 豁免清单登记面）
        modEventBus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(CollectNetwork::register));
        // V5 WP10 排班恢复批：排班表网络通道装配（schedule_board_channel C2S 单载荷——独立
        // 新通道施工定，CollectNetwork 收款栏契约面不混装；幂等守卫同款，R14 豁免清单登记面）
        modEventBus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(ScheduleBoardNetwork::register));
        // V5 WP10 排班恢复批：客户端 GUI 挂点（全树首个 FMLClientSetupEvent——MenuScreens
        // 注册；lambda 体服务端不执行=ScheduleBoardClient 类加载延迟，dedicated server 不触达）
        modEventBus.addListener((FMLClientSetupEvent event) -> event.enqueueWork(ScheduleBoardClient::register));
        LOGGER.info("[mrb] V5 bridge entry loaded (injection form: maid_restaurant 0.5.5 / OTC 1.3.6 / TLM as runtime deps)");
    }
}
