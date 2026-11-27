package com.icewolf.maidrestaurant.business.adapter.registry;

import com.icewolf.maidrestaurant.business.MaidRestaurantBusiness;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 方块实体注册（V5.0 注入形态——组合根装配面之一）。
 *
 * <p>V5 BE 面按 WP 批次进入：速递站 BE（WP7 block 面）。WP1 只建注册管。</p>
 */
public final class ModBlockEntities {

    private ModBlockEntities() {
    }

    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, MaidRestaurantBusiness.MOD_ID);
}
