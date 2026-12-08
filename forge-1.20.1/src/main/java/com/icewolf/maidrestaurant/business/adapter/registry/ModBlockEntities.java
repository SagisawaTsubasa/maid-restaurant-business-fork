package com.icewolf.maidrestaurant.business.adapter.registry;

import com.icewolf.maidrestaurant.business.MaidRestaurantBusiness;
import com.icewolf.maidrestaurant.business.adapter.block.JiuhuStationBlockEntity;
import com.icewolf.maidrestaurant.business.adapter.block.OrderClipBlockEntity;
import com.icewolf.maidrestaurant.business.adapter.block.ScheduleBoardBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * 方块实体注册（V5.0 注入形态——组合根装配面之一）。
 *
 * <p>V5 BE 面按 WP 批次进入：WP7 已落位（2026-11-30）=速递站/排班表/挂单夹三 BE 条目。
 * WP1 只建注册管：条目随归属 WP 落。</p>
 *
 * <p>形态源流（R10 对拍登记 2026-11-27）：Neo 线空管形态对拍移植+Forge loader 换形
 * （{@code create(Registries.BLOCK_ENTITY_TYPE, ...)}→
 * {@code create(ForgeRegistries.BLOCK_ENTITY_TYPES, ...)}）。</p>
 */
public final class ModBlockEntities {

    private ModBlockEntities() {
    }

    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, MaidRestaurantBusiness.MOD_ID);

    // V5-WP7 三 BE（Builder.of varargs blocks 集=各 self 方块；注册名=V4.1-F/0.3 同源）。
    public static final RegistryObject<BlockEntityType<ScheduleBoardBlockEntity>> SCHEDULE_BOARD =
            BLOCK_ENTITIES.register("schedule_board",
                    () -> BlockEntityType.Builder.of(ScheduleBoardBlockEntity::new, ModBlocks.SCHEDULE_BOARD.get()).build(null));
    public static final RegistryObject<BlockEntityType<JiuhuStationBlockEntity>> JIUHU_STATION =
            BLOCK_ENTITIES.register("jiuhu_station",
                    () -> BlockEntityType.Builder.of(JiuhuStationBlockEntity::new, ModBlocks.JIUHU_STATION.get()).build(null));
    public static final RegistryObject<BlockEntityType<OrderClipBlockEntity>> ORDER_CLIP =
            BLOCK_ENTITIES.register("order_clip",
                    () -> BlockEntityType.Builder.of(OrderClipBlockEntity::new, ModBlocks.ORDER_CLIP.get()).build(null));
}
