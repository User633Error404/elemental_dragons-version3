package com.elementaldragons.network;

import com.elementaldragons.ElementalDragons;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;

public record CinematicPayload(int entityId, int type) implements CustomPayload {
    public static final CustomPayload.Id<CinematicPayload> ID =
            new CustomPayload.Id<>(ElementalDragons.id("cinematic"));
    public static final PacketCodec<RegistryByteBuf, CinematicPayload> CODEC = PacketCodec.tuple(
            PacketCodecs.VAR_INT, CinematicPayload::entityId,
            PacketCodecs.VAR_INT, CinematicPayload::type,
            CinematicPayload::new);

    @Override
    public CustomPayload.Id<? extends CustomPayload> getId() {
        return ID;
    }
}
