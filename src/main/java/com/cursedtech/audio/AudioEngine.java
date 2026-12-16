package com.cursedtech.audio;

import com.cursedtech.CursedTech;
import com.cursedtech.audio.AudioCue.Phase;
import com.cursedtech.audio.AudioCue.Profile;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;

/** Server-authoritative sound edges. Never echo cues locally or replay windups on late tracking. */
public final class AudioEngine {
    private AudioEngine() {}

    public static void init() {
        PayloadTypeRegistry.playS2C().register(AudioPayload.ID, AudioPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(AudioPayload.Accent.ID, AudioPayload.Accent.CODEC);
    }

    public static void windup(ServerPlayerEntity player, String id) {
        cast(player, id, Phase.WINDUP, 0);
    }

    public static void release(ServerPlayerEntity player, String id, int recoveryTicks) {
        cast(player, id, Phase.RELEASE, recoveryTicks);
    }

    public static void release(ServerPlayerEntity player, String id) {
        release(player, id, 6);
    }

    public static void cancel(ServerPlayerEntity player, String id) {
        cast(player, id, Phase.CANCEL, 0);
    }

    private static void cast(ServerPlayerEntity player, String id, Phase phase, int recoveryTicks) {
        Profile profile = Profile.forTechnique(id);
        if (profile == null || !profile.supports(phase) || player.isRemoved()) return;
        AudioPayload packet = new AudioPayload(player.getServerWorld().getRegistryKey().getValue(),
            player.getId(), new AudioCue(profile, phase), player.getEyePos(), recoveryTicks);
        send(player, packet);
        // Keep cancellations and releases in scope even when a listener has moved out of earshot.
        for (ServerPlayerEntity viewer : PlayerLookup.tracking(player)) {
            if (viewer != player) send(viewer, packet);
        }
    }

    public static void impact(ServerWorld world, Vec3d at, String id) {
        Profile profile = Profile.forTechnique(id);
        if (profile == null || !profile.supports(Phase.IMPACT)) return;
        AudioPayload packet = new AudioPayload(world.getRegistryKey().getValue(), -1,
            new AudioCue(profile, Phase.IMPACT), at, 0);
        for (ServerPlayerEntity viewer : PlayerLookup.around(world, at, 48)) send(viewer, packet);
    }

    private static void send(ServerPlayerEntity viewer, AudioPayload packet) {
        try {
            var wire = packet.wire();
            if (ServerPlayNetworking.canSend(viewer, wire.getId())) {
                ServerPlayNetworking.send(viewer, wire);
            }
        } catch (RuntimeException exception) {
            // A listener disconnecting during delivery must never change combat outcomes.
            CursedTech.LOGGER.warn("Could not deliver audio cue {}", packet.cue(), exception);
        }
    }
}
