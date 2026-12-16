package com.cursedtech.net;

import com.cursedtech.CursedTech;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;

public record CastPayload(int index) implements CustomPayload {
    public static final CustomPayload.Id<CastPayload> ID = new CustomPayload.Id<>(CursedTech.id("cast"));
    public static final PacketCodec<RegistryByteBuf, CastPayload> CODEC =
        PacketCodec.tuple(PacketCodecs.VAR_INT, CastPayload::index, CastPayload::new);

    @Override
    public CustomPayload.Id<? extends CustomPayload> getId() {
        return ID;
    }
}
