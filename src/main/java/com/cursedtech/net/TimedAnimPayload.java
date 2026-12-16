package com.cursedtech.net;

import com.cursedtech.CursedTech;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;

public record TimedAnimPayload(int entityId, String name, long startTick, int duration) implements CustomPayload {
    public static final Id<TimedAnimPayload> ID = new Id<>(CursedTech.id("anim_timed"));
    public static final PacketCodec<RegistryByteBuf, TimedAnimPayload> CODEC = PacketCodec.of(
        (p, b) -> { b.writeVarInt(p.entityId()); b.writeString(p.name()); b.writeLong(p.startTick()); b.writeVarInt(p.duration()); },
        b -> new TimedAnimPayload(b.readVarInt(), b.readString(), b.readLong(), b.readVarInt()));
    @Override public Id<? extends CustomPayload> getId() { return ID; }
}
