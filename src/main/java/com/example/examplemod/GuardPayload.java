package com.example.examplemod;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Server báo cho client: entity này đang giơ đỡ hay đã thôi (để vẽ tư thế). */
public record GuardPayload(int entityId, boolean guarding) implements CustomPacketPayload {
    public static final Type<GuardPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(ExampleMod.MODID, "guard"));

    public static final StreamCodec<ByteBuf, GuardPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, GuardPayload::entityId,
            ByteBufCodecs.BOOL, GuardPayload::guarding,
            GuardPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}