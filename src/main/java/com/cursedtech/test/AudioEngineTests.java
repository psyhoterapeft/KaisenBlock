package com.cursedtech.test;

import com.cursedtech.CursedTech;
import com.cursedtech.audio.AudioCue;
import com.cursedtech.audio.AudioPayload;
import com.cursedtech.registry.ModSounds;
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.registry.Registries;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.Vec3d;

/** Dedicated-server registration and actual Minecraft codec, without an audio device. */
public final class AudioEngineTests implements FabricGameTest {
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "cursedtech_audio")
    public void audioRegistryAndPacketRoundTrip(TestContext context) {
        var world = context.getWorld();
        RegistryByteBuf buffer = new RegistryByteBuf(Unpooled.buffer(), world.getRegistryManager());
        int events = 0;
        try {
            for (AudioCue.Profile profile : AudioCue.Profile.values()) {
                for (AudioCue.Phase phase : AudioCue.Phase.values()) {
                    if (!profile.supports(phase)) continue;
                    AudioCue cue = new AudioCue(profile, phase);
                    var sound = ModSounds.event(cue);
                    context.assertTrue(sound != null && CursedTech.id(cue.key()).equals(Registries.SOUND_EVENT.getId(sound)),
                        "Missing registered sound " + cue.key());
                    events++;
                    if (!phase.fromServer()) continue;
                    int source = phase == AudioCue.Phase.IMPACT ? -1 : 235;
                    AudioPayload edge = new AudioPayload(world.getRegistryKey().getValue(), source, cue,
                        new Vec3d(-14.25, 62.75, 103.5), 17);
                    var wire = edge.wire();
                    context.assertTrue(wire.getId().equals(cue.extended() ? AudioPayload.Accent.ID : AudioPayload.ID),
                        "Wrong channel for " + cue.key());
                    AudioPayload received;
                    if (cue.extended()) {
                        var accent = (AudioPayload.Accent) wire;
                        AudioPayload.Accent.CODEC.encode(buffer, accent);
                        received = AudioPayload.Accent.CODEC.decode(buffer).edge();
                    } else {
                        AudioPayload.CODEC.encode(buffer, edge);
                        received = AudioPayload.CODEC.decode(buffer);
                    }
                    context.assertTrue(edge.equals(received) && !buffer.isReadable(),
                        "Packet misalignment: " + cue.key());
                    buffer.clear();
                }
            }
        } finally {
            buffer.release();
        }
        context.assertTrue(events == 68, "Unexpected audio bank size: " + events);
        context.complete();
    }
}
