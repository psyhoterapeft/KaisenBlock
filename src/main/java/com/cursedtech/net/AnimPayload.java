package com.cursedtech.net;

import com.cursedtech.CursedTech;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;

/** S2C: play a PlayerAnimator animation on a player. */
public record AnimPayload(int entityId, String anim) implements CustomPayload {
    public static final CustomPayload.Id<AnimPayload> ID = new CustomPayload.Id<>(CursedTech.id("anim"));
    public static final PacketCodec<RegistryByteBuf, AnimPayload> CODEC = PacketCodec.of(AnimPayload::write, AnimPayload::read);

    private void write(RegistryByteBuf buf) {
        buf.writeVarInt(entityId);
        buf.writeString(anim);
    }

    private static AnimPayload read(RegistryByteBuf buf) {
        return new AnimPayload(buf.readVarInt(), buf.readString());
    }

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
