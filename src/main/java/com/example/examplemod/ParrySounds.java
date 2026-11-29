package com.example.examplemod;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Đăng ký âm thanh riêng của mod. */
public class ParrySounds {
    public static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(Registries.SOUND_EVENT, ExampleMod.MODID);

    public static final DeferredHolder<SoundEvent, SoundEvent> PARRY_CLASH =
            SOUNDS.register("parry_clash", () -> SoundEvent.createVariableRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(ExampleMod.MODID, "parry_clash")));

    public static final DeferredHolder<SoundEvent, SoundEvent> PARRY_SWORD =
            SOUNDS.register("parry_sword", () -> SoundEvent.createVariableRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(ExampleMod.MODID, "parry_sword")));
}