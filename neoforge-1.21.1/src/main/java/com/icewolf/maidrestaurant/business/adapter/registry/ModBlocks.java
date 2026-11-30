package com.icewolf.maidrestaurant.business.adapter.registry;

import com.icewolf.maidrestaurant.business.MaidRestaurantBusiness;
import com.icewolf.maidrestaurant.business.adapter.block.JiuhuStationBlock;
import com.icewolf.maidrestaurant.business.adapter.block.OrderClipBlock;
import com.icewolf.maidrestaurant.business.adapter.block.ScheduleBoardBlock;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 方块注册（V5.0 注入形态——组合根装配面之一；主类构造器统一 {@code register(modEventBus)}）。
 *
 * <p>V5 方块面按 WP 批次进入：WP7 已落位（2026-11-30，Forge 线 WP7 81f4d14 同源移植）=
 * 速递站/排班表/挂单夹三 block 条目；公示栏缓建不建（⑯定案 2026-11-26，仅展示功能整体
 * 缓建）。WP1 只建注册管：条目随归属 WP 落。</p>
 *
 * <p>注册名与序=Forge 线同源（schedule_board/jiuhu_station/order_clip）；属性面契约=
 * R19 对拍钉（钉面见 SelfCheckV5Wp7——blockstate variant 交叉对拍，server-only 门盲区）。</p>
 */
public final class ModBlocks {

    private ModBlocks() {
    }

    public static final DeferredRegister.Blocks BLOCKS =
            DeferredRegister.createBlocks(MaidRestaurantBusiness.MOD_ID);

    // V5-WP7 三 block（注册名与序=Forge 线/0.3 同源；属性面契约=R19 对拍钉；公示栏=缓建不建〔⑯定案〕）。
    public static final DeferredBlock<ScheduleBoardBlock> SCHEDULE_BOARD = BLOCKS.register("schedule_board", ScheduleBoardBlock::new);
    public static final DeferredBlock<JiuhuStationBlock> JIUHU_STATION = BLOCKS.register("jiuhu_station", JiuhuStationBlock::new);
    public static final DeferredBlock<OrderClipBlock> ORDER_CLIP = BLOCKS.register("order_clip", OrderClipBlock::new);
}
