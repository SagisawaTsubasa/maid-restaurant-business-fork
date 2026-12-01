package com.icewolf.maidrestaurant.business;

import com.icewolf.maidrestaurant.business.adapter.compat.otc.OtcCompat;
import com.icewolf.maidrestaurant.business.adapter.config.GlobalConfig;
import com.icewolf.maidrestaurant.business.adapter.registry.ModAttachments;
import com.icewolf.maidrestaurant.business.adapter.registry.ModBlocks;
import com.icewolf.maidrestaurant.business.adapter.registry.ModBlockEntities;
import com.icewolf.maidrestaurant.business.adapter.registry.ModCreativeTabs;
import com.icewolf.maidrestaurant.business.adapter.registry.ModItems;
import com.icewolf.maidrestaurant.business.domain.ledger.ShopLedger;
import com.mojang.logging.LogUtils;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import org.slf4j.Logger;

/**
 * 女仆餐厅：营业中——V5.0 桥梁（注入形态）入口（组合根）。
 *
 * <p>V5.0 定位=OTC 餐厅 × 女仆餐厅的桥梁：让女仆经营带 OTC 设备的餐厅。
 * 形态=注入（2026-11-26 终裁；WP9 0.5.3 适配）：前置 maid_restaurant 0.5.3 / OTC 1.3.6 / TLM 均为
 * 运行时依赖（独立 jar，不在本 jar），本模组=独立模组，通过前置公开 API + mixin
 * 注入扩展前置能力（分层=结构树 v3：门面 presentation / 跑腿 adapter / 账房 domain）。
 * 本类只做开机总装（零业务逻辑），组合根序=注册五件→开 OTC 总闸→挂账本入口（WP3）
 * ——WP1 落位：注册面五管（Blocks/Items/BlockEntities/CreativeTabs/Attachments，
 * 条目随归属 WP 落——方块/BE 随 WP7 block 面、附件随 WP3 账本面）+全局配置注册
 * （COMMON global.toml）+OtcCompat.open() 总闸（OTC mandatory 缺席=构造期大声失败）。</p>
 *
 * <p>V4.1 树与旧 V5 尝试全史不在本分支（R24 版本代际分离，2026-11-27 用户裁）：恢复/参照路径=v5-bridge-neo 分支（6ce0563=V4.1 冻结 revert 点）与 backup/v5-beta-wip-20261127（前次 WP0+α 施工全史=参照蓝本）。</p>
 */
@Mod(MaidRestaurantBusiness.MOD_ID)
public final class MaidRestaurantBusiness {

    public static final String MOD_ID = "maid_restaurant_business";

    /** 全局配置文件名（相对 config/ 目录；0.3 起的本模组配置子目录惯例沿用）。 */
    public static final String GLOBAL_CONFIG_FILE = "maid_restaurant_business/global.toml";

    private static final Logger LOGGER = LogUtils.getLogger();

    public MaidRestaurantBusiness(IEventBus modEventBus, ModContainer modContainer) {
        // 组合根开机序（结构树 v3，wiki 0.5.2）：注册五件 → 开 OTC 总闸 → 挂账本入口（WP3）
        modContainer.registerConfig(ModConfig.Type.COMMON, GlobalConfig.SPEC, GLOBAL_CONFIG_FILE);
        ModBlocks.BLOCKS.register(modEventBus);
        ModItems.ITEMS.register(modEventBus);
        ModBlockEntities.BLOCK_ENTITIES.register(modEventBus);
        ModCreativeTabs.CREATIVE_TABS.register(modEventBus);
        ModAttachments.ATTACHMENT_TYPES.register(modEventBus);
        // V5 WP10 主题④：排班表恢复面注册两管（菜单类型+声音事件——0.3.x 下班铃/GUI 抽回）
        com.icewolf.maidrestaurant.business.adapter.registry.ModMenuTypes.MENU_TYPES.register(modEventBus);
        com.icewolf.maidrestaurant.business.adapter.registry.ModSounds.SOUND_EVENTS.register(modEventBus);
        // V5 WP7：挂单夹只读 view capability 注册（NeoForge 1.21 capabilities rework——
        // RegisterCapabilitiesEvent.registerBlockEntity；供给器=OrderClipBlockEntity.getViewHandler，
        // 探测模组展示面；漏斗等自动化无闸可走=只读拒绝语义在 handler 内）
        modEventBus.addListener(this::registerCapabilities);
        // V5 WP5：收款栏网络面注册（RegisterPayloadHandlersEvent——三载荷握手 wire v13，常量=WireVersion.IMPLEMENTATION）
        modEventBus.addListener(com.icewolf.maidrestaurant.business.adapter.network.CollectNetwork::register);
        // V5 WP10 主题④：排班表更新包注册（playToServer——wire 同握手串叠加面）
        modEventBus.addListener(com.icewolf.maidrestaurant.business.adapter.network.ScheduleBoardNetwork::register);
        // V5 WP1：开 OTC 总闸（注册五件之后——组合根序；OTC 为 neoforge.mods.toml
        // type=required 依赖，缺席即构造期 IllegalStateException 大声失败崩=响，
        // 禁半桥静默启动）
        OtcCompat.open();
        // V5 WP3：账本流水粒度开关装配（domain 禁依赖 adapter——供给器注入面，V4.1 主类
        // 装配形态直迁；判据⑦粒度开关自检依赖此接线）
        ShopLedger.installFlowDetail(() -> GlobalConfig.EARNINGS_FLOW_DETAIL.get());
        LOGGER.info("[mrb] V5 bridge entry loaded (injection form: maid_restaurant 0.5.3 / OTC 1.3.6 / TLM as runtime deps)");
    }

    /** V5 WP7：挂单夹只读 view handler capability 供给（ICapabilityProvider 双参函数形）。 */
    private void registerCapabilities(net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(
                net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK,
                ModBlockEntities.ORDER_CLIP.get(),
                (be, side) -> be.getViewHandler());
    }
}
