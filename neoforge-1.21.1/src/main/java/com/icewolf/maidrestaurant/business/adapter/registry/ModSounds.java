package com.icewolf.maidrestaurant.business.adapter.registry;

import com.icewolf.maidrestaurant.business.MaidRestaurantBusiness;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 声音事件注册（V5-WP10 主题④排班表恢复——0.3.x 下班铃抽回；0.3.0 同名类直迁换形
 * DeferredHolder 形）。closing_bell=仙女铃铛音效（sounds.json + sounds/closing_bell.ogg
 * 资产随批直迁），消费=ScheduleBoardBlockEntity.playBellSound（时段切换到休息时间播报）。
 */
public final class ModSounds {

    public static final DeferredRegister<SoundEvent> SOUND_EVENTS =
            DeferredRegister.create(net.minecraft.core.registries.Registries.SOUND_EVENT,
                    MaidRestaurantBusiness.MOD_ID);

    public static final DeferredHolder<SoundEvent, SoundEvent> CLOSING_BELL = SOUND_EVENTS.register(
            "closing_bell",
            () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(
                    MaidRestaurantBusiness.MOD_ID, "closing_bell")));

    private ModSounds() {
    }
}
