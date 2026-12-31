package com.wuyiba.sound;

import com.wuyiba.WuYiBaMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModSounds {
    public static final DeferredRegister<SoundEvent> SOUND_EVENTS =
            DeferredRegister.create(Registries.SOUND_EVENT, WuYiBaMod.MOD_ID);

    public static final DeferredHolder<SoundEvent, SoundEvent> LAOWU_START = register("laowu_start");
    public static final DeferredHolder<SoundEvent, SoundEvent> HISS = register("hiss");
    public static final DeferredHolder<SoundEvent, SoundEvent> LAOWU_LONG = register("laowu_long");
    public static final DeferredHolder<SoundEvent, SoundEvent> SLAM = register("slam");
    public static final DeferredHolder<SoundEvent, SoundEvent> WIN = register("win");
    public static final DeferredHolder<SoundEvent, SoundEvent> LOSE = register("lose");

    private ModSounds() {}

    private static DeferredHolder<SoundEvent, SoundEvent> register(String name) {
        return SOUND_EVENTS.register(name, () -> SoundEvent.createVariableRangeEvent(
                ResourceLocation.fromNamespaceAndPath(WuYiBaMod.MOD_ID, name)));
    }
}
