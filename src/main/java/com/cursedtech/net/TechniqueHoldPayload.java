package com.cursedtech.net;

import com.cursedtech.CursedTech;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;

/** Client intent only; charge duration and all gameplay values are server-owned. */
public record TechniqueHoldPayload(int action, int index, long requestId, boolean maximumOutput) implements CustomPayload {
    public static final int START = 0;
    public static final int RELEASE = 1;
    public static final int CANCEL = 2;

    public static final CustomPayload.Id<TechniqueHoldPayload> ID =
        new CustomPayload.Id<>(CursedTech.id("technique_hold"));
    public static final PacketCodec<RegistryByteBuf, TechniqueHoldPayload> CODEC =
        PacketCodec.tuple(PacketCodecs.VAR_INT, TechniqueHoldPayload::action,
            PacketCodecs.VAR_INT, TechniqueHoldPayload::index,
            PacketCodecs.VAR_LONG, TechniqueHoldPayload::requestId,
            PacketCodecs.BOOL, TechniqueHoldPayload::maximumOutput,
            TechniqueHoldPayload::new);

    @Override
    public CustomPayload.Id<? extends CustomPayload> getId() {
        return ID;
    }
}
