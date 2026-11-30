package com.icewolf.maidrestaurant.business.adapter.registry;

import com.icewolf.maidrestaurant.business.MaidRestaurantBusiness;
import com.icewolf.maidrestaurant.business.adapter.block.JiuhuStationBlockEntity;
import com.icewolf.maidrestaurant.business.adapter.block.OrderClipBlockEntity;
import com.icewolf.maidrestaurant.business.adapter.block.ScheduleBoardBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 方块实体注册（V5.0 注入形态——组合根装配面之一）。
 *
 * <p>V5 BE 面按 WP 批次进入：WP7 已落位（2026-11-30）=速递站/排班表/挂单夹三 BE 条目。
 * WP1 只建注册管。</p>
 */
public final class ModBlockEntities {

    private ModBlockEntities() {
    }

    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, MaidRestaurantBusiness.MOD_ID);

    // V5-WP7 三 BE（Builder.of blocks 集=各 self 方块；注册名=Forge 线/0.3 同源；泛型=DeferredHolder 双参 OTC 同形）。
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ScheduleBoardBlockEntity>> SCHEDULE_BOARD =
            BLOCK_ENTITIES.register("schedule_board",
                    () -> BlockEntityType.Builder.of(ScheduleBoardBlockEntity::new, new Block[]{ModBlocks.SCHEDULE_BOARD.get()}).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<JiuhuStationBlockEntity>> JIUHU_STATION =
            BLOCK_ENTITIES.register("jiuhu_station",
                    () -> BlockEntityType.Builder.of(JiuhuStationBlockEntity::new, new Block[]{ModBlocks.JIUHU_STATION.get()}).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<OrderClipBlockEntity>> ORDER_CLIP =
            BLOCK_ENTITIES.register("order_clip",
                    () -> BlockEntityType.Builder.of(OrderClipBlockEntity::new, new Block[]{ModBlocks.ORDER_CLIP.get()}).build(null));
}
