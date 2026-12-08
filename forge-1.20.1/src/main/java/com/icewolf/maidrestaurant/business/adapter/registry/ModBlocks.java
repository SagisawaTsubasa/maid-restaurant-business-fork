package com.icewolf.maidrestaurant.business.adapter.registry;

import com.icewolf.maidrestaurant.business.MaidRestaurantBusiness;
import com.icewolf.maidrestaurant.business.adapter.block.JiuhuStationBlock;
import com.icewolf.maidrestaurant.business.adapter.block.OrderClipBlock;
import com.icewolf.maidrestaurant.business.adapter.block.ScheduleBoardBlock;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * 方块注册（V5.0 注入形态——组合根装配面之一；主类构造器统一 {@code register(modEventBus)}）。
 *
 * <p>V5 方块面按 WP 批次进入：WP7 已落位（2026-11-30，V4.1-F 6b26e71 forge-1.20.1 模块
 * 直迁）=速递站/排班表/挂单夹三条目；公示栏缓建不建（⑯定案 2026-11-26，仅展示功能整体
 * 缓建）。WP1 只建注册管：条目随归属 WP 落。</p>
 *
 * <p>形态源流（R10 对拍登记 2026-11-27）：本件=Neo 线 WP1（da63923）空管形态对拍移植
 * +Forge loader 换形（Neo 用 {@code DeferredRegister.createBlocks} 便捷工厂，Forge=
 * {@code create(ForgeRegistries.BLOCKS, ...)}）；管空=零条目（刻意形态，非缺漏）。</p>
 */
public final class ModBlocks {

    private ModBlocks() {
    }

    public static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, MaidRestaurantBusiness.MOD_ID);

    // V5-WP7 三 block（注册名与序=V4.1-F/0.3 同源；属性面契约=R19 对拍钉，钉面见
    // SelfCheckV5Wp7；公示栏=缓建不建〔⑯定案〕）。
    public static final RegistryObject<Block> SCHEDULE_BOARD = BLOCKS.register("schedule_board", ScheduleBoardBlock::new);
    public static final RegistryObject<Block> JIUHU_STATION = BLOCKS.register("jiuhu_station", JiuhuStationBlock::new);
    public static final RegistryObject<Block> ORDER_CLIP = BLOCKS.register("order_clip", OrderClipBlock::new);
}
