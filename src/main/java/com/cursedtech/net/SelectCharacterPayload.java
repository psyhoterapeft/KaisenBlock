package com.cursedtech.net;

import com.cursedtech.CursedTech;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;

public record SelectCharacterPayload(String character) implements CustomPayload {
    public static final CustomPayload.Id<SelectCharacterPayload> ID = new CustomPayload.Id<>(CursedTech.id("select"));
    public static final PacketCodec<RegistryByteBuf, SelectCharacterPayload> CODEC =
        PacketCodec.tuple(PacketCodecs.STRING, SelectCharacterPayload::character, SelectCharacterPayload::new);

    @Override
    public CustomPayload.Id<? extends CustomPayload> getId() {
        return ID;
    }
}
