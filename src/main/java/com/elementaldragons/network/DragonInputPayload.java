package com.elementaldragons.network;

import com.elementaldragons.ElementalDragons;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;

/** Cliente -> servidor: teclas del jinete (subir, bajar, aliento). */
public record DragonInputPayload(boolean up, boolean down, boolean breath) implements CustomPayload {
    public static final CustomPayload.Id<DragonInputPayload> ID =
            new CustomPayload.Id<>(ElementalDragons.id("dragon_input"));
    public static final PacketCodec<RegistryByteBuf, DragonInputPayload> CODEC = PacketCodec.tuple(
            PacketCodecs.BOOL, DragonInputPayload::up,
            PacketCodecs.BOOL, DragonInputPayload::down,
            PacketCodecs.BOOL, DragonInputPayload::breath,
            DragonInputPayload::new);

    @Override
    public CustomPayload.Id<? extends CustomPayload> getId() {
        return ID;
    }
}
