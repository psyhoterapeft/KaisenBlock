package com.cursedtech.net;

import com.cursedtech.CursedTech;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;

/** forced = player has no character yet and cannot close the screen. */
public record OpenSelectPayload(boolean forced) implements CustomPayload {
    public static final CustomPayload.Id<OpenSelectPayload> ID = new CustomPayload.Id<>(CursedTech.id("open_select"));
    public static final PacketCodec<RegistryByteBuf, OpenSelectPayload> CODEC =
        PacketCodec.tuple(PacketCodecs.BOOL, OpenSelectPayload::forced, OpenSelectPayload::new);

    @Override
    public CustomPayload.Id<? extends CustomPayload> getId() {
        return ID;
    }
}
