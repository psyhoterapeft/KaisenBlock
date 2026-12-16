package com.cursedtech.net;

import com.cursedtech.CursedTech;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;

import java.util.UUID;

/** Render-only server cue. A separate channel preserves the two legacy packet layouts. */
public record PoseAnimPayload(int entityId, UUID playerId, long sequence, String name,
                              AnimationRules.Phase phase, int age, int duration, int ramp) implements CustomPayload {
    public static final Id<PoseAnimPayload> ID = new Id<>(CursedTech.id("anim_pose_v2"));
    public static final PacketCodec<RegistryByteBuf, PoseAnimPayload> CODEC = PacketCodec.of(
        (p, b) -> {
            b.writeVarInt(p.entityId());
            b.writeUuid(p.playerId());
            b.writeVarLong(p.sequence());
            b.writeString(p.name(), 40);
            b.writeByte(p.phase().ordinal());
            b.writeVarInt(p.age());
            b.writeVarInt(p.duration());
            b.writeVarInt(p.ramp());
        },
        b -> new PoseAnimPayload(b.readVarInt(), b.readUuid(), b.readVarLong(), b.readString(40),
            AnimationRules.Phase.decode(b.readUnsignedByte()), b.readVarInt(), b.readVarInt(), b.readVarInt())
    );

    /** Older 1.0.0 clients reject the new fixed release phases; only send them when negotiated. */
    public record Choreography(PoseAnimPayload pose) implements CustomPayload {
        public static final Id<Choreography> ID = new Id<>(CursedTech.id("anim_choreography_v1"));
        public static final PacketCodec<RegistryByteBuf, Choreography> CODEC =
            PoseAnimPayload.CODEC.xmap(Choreography::new, Choreography::pose);

        @Override public Id<? extends CustomPayload> getId() { return ID; }
    }

    @Override public Id<? extends CustomPayload> getId() { return ID; }
}
