package com.cursedtech.audio;

import com.cursedtech.CursedTech;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;

/** S2C edges only. The client follows tracked entities; there is no per-tick sound traffic. */
public record AudioPayload(Identifier dimension, int sourceId, AudioCue cue, Vec3d position,
                           int recoveryTicks) implements CustomPayload {
    public static final Id<AudioPayload> ID = new Id<>(CursedTech.id("audio_v1"));
    public static final PacketCodec<RegistryByteBuf, AudioPayload> CODEC = PacketCodec.of(
        AudioPayload::write, AudioPayload::read);

    public record Accent(AudioPayload edge) implements CustomPayload {
        public static final Id<Accent> ID = new Id<>(CursedTech.id("audio_accents_v1"));
        public static final PacketCodec<RegistryByteBuf, Accent> CODEC =
            AudioPayload.CODEC.xmap(Accent::new, Accent::edge);

        @Override public Id<? extends CustomPayload> getId() { return ID; }
    }

    public CustomPayload wire() { return cue.extended() ? new Accent(this) : this; }

    private void write(RegistryByteBuf buf) {
        buf.writeIdentifier(dimension);
        buf.writeVarInt(sourceId);
        buf.writeEnumConstant(cue.profile());
        buf.writeEnumConstant(cue.phase());
        buf.writeDouble(position.x);
        buf.writeDouble(position.y);
        buf.writeDouble(position.z);
        buf.writeVarInt(recoveryTicks);
    }

    private static AudioPayload read(RegistryByteBuf buf) {
        return new AudioPayload(buf.readIdentifier(), buf.readVarInt(),
            new AudioCue(buf.readEnumConstant(AudioCue.Profile.class), buf.readEnumConstant(AudioCue.Phase.class)),
            new Vec3d(buf.readDouble(), buf.readDouble(), buf.readDouble()), buf.readVarInt());
    }

    @Override public Id<? extends CustomPayload> getId() { return ID; }
}
