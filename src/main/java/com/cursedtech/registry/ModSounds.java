package com.cursedtech.registry;

import com.cursedtech.CursedTech;
import com.cursedtech.audio.AudioCue;
import com.cursedtech.audio.AudioEngine;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;

/** Custom sounds, layered on top of vanilla ones. */
public final class ModSounds {
    public static final SoundEvent DOMAIN_OPEN = register("domain_open");
    public static final SoundEvent BARRIER_HIT = register("barrier_hit");
    public static final SoundEvent BARRIER_BREAK = register("barrier_break");
    public static final SoundEvent SHADOW = register("shadow");

    private ModSounds() {}

    private static SoundEvent register(String name) {
        Identifier id = CursedTech.id(name);
        return Registry.register(Registries.SOUND_EVENT, id, SoundEvent.of(id));
    }

    private static final Map<AudioCue, SoundEvent> CUES = new HashMap<>();

    public static SoundEvent event(AudioCue cue) {
        return CUES.get(cue);
    }

    public static void init() {
        for (AudioCue.Profile profile : AudioCue.Profile.values()) {
            for (AudioCue.Phase phase : AudioCue.Phase.values()) {
                if (!profile.supports(phase)) continue;
                AudioCue cue = new AudioCue(profile, phase);
                CUES.put(cue, register(cue.key()));
            }
        }
        AudioEngine.init();
    }
}
