package com.icewolf.maidrestaurant.business.adapter.registry;

import com.icewolf.maidrestaurant.business.MaidRestaurantBusiness;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * 音效注册（T-P3 closing_bell——真机清偿批 2026-12-03；0.3.20 git 61ce341 同名件直迁
 * +包位换形 registry→adapter.registry=V5 分层注记；铃声腿缓建挂账〔ScheduleBoardBlockEntity
 * 类注 :59-61「V5 无 ModSounds 类与声音资产」〕随批清偿——播放接线=时段切换沿
 * playBellSound（0.3.12.3 :314 形态，bellEnabled 闸））。资产=sounds.json+
 * sounds/closing_bell.ogg（0.3.20 git checkout 直迁——R19 资产对拍=同 blob 7fedb32e）。
 */
public class ModSounds {
    public static final DeferredRegister<SoundEvent> SOUND_EVENTS =
            DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, MaidRestaurantBusiness.MOD_ID);

    public static final RegistryObject<SoundEvent> CLOSING_BELL = SOUND_EVENTS.register("closing_bell",
            () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(MaidRestaurantBusiness.MOD_ID, "closing_bell")));

    public static void register(IEventBus eventBus) {
        SOUND_EVENTS.register(eventBus);
    }
}
