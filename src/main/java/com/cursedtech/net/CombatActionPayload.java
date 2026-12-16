package com.cursedtech.net;

import com.cursedtech.CursedTech;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;

public record CombatActionPayload(int action) implements CustomPayload {
    public static final Id<CombatActionPayload> ID = new Id<>(CursedTech.id("combat_action"));
    public static final PacketCodec<RegistryByteBuf, CombatActionPayload> CODEC = PacketCodec.of(
        (payload, buf) -> buf.writeVarInt(payload.action()), buf -> new CombatActionPayload(buf.readVarInt()));
    @Override public Id<? extends CustomPayload> getId() { return ID; }
}
