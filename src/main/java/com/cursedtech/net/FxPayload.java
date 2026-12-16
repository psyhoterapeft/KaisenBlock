package com.cursedtech.net;

import com.cursedtech.CursedTech;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;

public record FxPayload(int type, double x, double y, double z, float dx, float dy, float dz,
                        int color, float scale, int duration, int id) implements CustomPayload {
    public static final CustomPayload.Id<FxPayload> ID = new CustomPayload.Id<>(CursedTech.id("fx"));
    public static final PacketCodec<RegistryByteBuf, FxPayload> CODEC = PacketCodec.of(FxPayload::write, FxPayload::read);

    private void write(RegistryByteBuf buf) {
        buf.writeVarInt(type);
        buf.writeDouble(x);
        buf.writeDouble(y);
        buf.writeDouble(z);
        buf.writeFloat(dx);
        buf.writeFloat(dy);
        buf.writeFloat(dz);
        buf.writeInt(color);
        buf.writeFloat(scale);
        buf.writeVarInt(duration);
        buf.writeVarInt(id);
    }

    private static FxPayload read(RegistryByteBuf buf) {
        return new FxPayload(buf.readVarInt(), buf.readDouble(), buf.readDouble(), buf.readDouble(),
            buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readInt(), buf.readFloat(),
            buf.readVarInt(), buf.readVarInt());
    }

    @Override
    public CustomPayload.Id<? extends CustomPayload> getId() {
        return ID;
    }
}
