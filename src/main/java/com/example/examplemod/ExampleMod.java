package com.example.examplemod;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

@Mod(ExampleMod.MODID)
public class ExampleMod {
    public static final String MODID = "parryplus";
    public static final Logger LOGGER = LogUtils.getLogger();

    public ExampleMod(IEventBus modEventBus, ModContainer modContainer) {
        // Tạo/đọc config/parryplus-common.toml
        modContainer.registerConfig(ModConfig.Type.COMMON, Config.SPEC);
        modEventBus.addListener(ExampleMod::registerPayloads);
        ParrySounds.SOUNDS.register(modEventBus);
        NeoForge.EVENT_BUS.register(new ParryHandler());
    }

    private static void registerPayloads(RegisterPayloadHandlersEvent event) {
        // optional: client thiếu mod vẫn vào được server, chỉ không thấy tư thế giơ đỡ
        PayloadRegistrar registrar = event.registrar("1").optional();
        registrar.playToClient(GuardPayload.TYPE, GuardPayload.CODEC, ClientGuardState::handle);
    }
}