package com.cursedtech.net;

import com.cursedtech.CursedTech;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;

public record SyncPayload(String character, float energy, int maxEnergy, int lock, int[] cooldowns) implements CustomPayload {
    public static final CustomPayload.Id<SyncPayload> ID = new CustomPayload.Id<>(CursedTech.id("sync"));
    public static final PacketCodec<RegistryByteBuf, SyncPayload> CODEC = PacketCodec.of(SyncPayload::write, SyncPayload::read);

    private void write(RegistryByteBuf buf) {
        buf.writeString(character);
        buf.writeFloat(energy);
        buf.writeVarInt(maxEnergy);
        buf.writeVarInt(lock);
        buf.writeVarInt(cooldowns.length);
        for (int c : cooldowns) buf.writeVarInt(c);
    }

    private static SyncPayload read(RegistryByteBuf buf) {
        String ch = buf.readString();
        float en = buf.readFloat();
        int max = buf.readVarInt();
        int lock = buf.readVarInt();
        int n = buf.readVarInt();
        int[] cds = new int[n];
        for (int i = 0; i < n; i++) cds[i] = buf.readVarInt();
        return new SyncPayload(ch, en, max, lock, cds);
    }

    @Override
    public CustomPayload.Id<? extends CustomPayload> getId() {
        return ID;
    }
}
