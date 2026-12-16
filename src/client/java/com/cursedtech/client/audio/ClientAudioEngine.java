package com.cursedtech.client.audio;

import com.cursedtech.audio.AudioCue;
import com.cursedtech.audio.AudioCue.Phase;
import com.cursedtech.audio.AudioCue.Profile;
import com.cursedtech.audio.AudioMixer;
import com.cursedtech.audio.AudioMixer.Voice;
import com.cursedtech.audio.AudioPayload;
import com.cursedtech.entity.TechniqueProjectileEntity;
import com.cursedtech.client.ClientDomains;
import com.cursedtech.registry.ModSounds;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.MovingSoundInstance;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.math.Vec3d;

/** All audio state belongs to this client connection, never to the integrated server. */
public final class ClientAudioEngine implements AudioMixer.Output {
    private static final AudioMixer.Ambience AMBIENCE = new AudioMixer.Ambience();
    private final MinecraftClient client;
    private final AudioMixer mixer = new AudioMixer(this);
    private final Map<Voice, CueSound> sounds = new HashMap<>();
    private final Map<Integer, TechniqueProjectileEntity> arrivals = new HashMap<>();
    private ClientWorld world;

    private ClientAudioEngine(MinecraftClient client) { this.client = client; }

    public static void init() {
        ClientAudioEngine engine = new ClientAudioEngine(MinecraftClient.getInstance());
        ClientPlayNetworking.registerGlobalReceiver(AudioPayload.ID, (packet, context) -> engine.receive(packet));
        ClientPlayNetworking.registerGlobalReceiver(AudioPayload.Accent.ID, (packet, context) -> engine.receive(packet.edge()));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> engine.changeWorld(null));
        ClientTickEvents.END_CLIENT_TICK.register(client -> engine.tick());
        ClientEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            if (entity instanceof TechniqueProjectileEntity projectile) {
                // Spawn precedes its tracked KIND metadata. Read it on the next client tick.
                engine.changeWorld(world);
                engine.arrivals.put(entity.getId(), projectile);
            }
        });
        ClientEntityEvents.ENTITY_UNLOAD.register((entity, world) -> {
            if (world == engine.world) {
                engine.arrivals.remove(entity.getId());
                engine.mixer.unload(entity.getId());
            }
        });
    }

    private void changeWorld(ClientWorld next) {
        if (world == next) return;
        mixer.clear();
        arrivals.clear();
        world = next;
        if (AMBIENCE.reset()) refreshAmbience();
    }

    private void receive(AudioPayload packet) {
        changeWorld(client.world);
        if (world == null || !world.getRegistryKey().getValue().equals(packet.dimension())) return;
        Vec3d pos = packet.position();
        mixer.edge(packet.cue(), packet.sourceId(), pos.x, pos.y, pos.z, packet.recoveryTicks());
    }

    private void tick() {
        changeWorld(client.world);
        if (world == null || client.isPaused()) return;
        mixer.tick();
        if (AMBIENCE.step(insideDomain())) refreshAmbience();
        for (TechniqueProjectileEntity projectile : arrivals.values()) {
            Profile profile = switch (projectile.getKind()) {
                case TechniqueProjectileEntity.RED -> Profile.RED;
                case TechniqueProjectileEntity.PURPLE -> Profile.PURPLE;
                case TechniqueProjectileEntity.FIRE_ARROW -> Profile.FUGA;
                default -> null;
            };
            if (profile != null) mixer.travel(profile, projectile.getId());
        }
        arrivals.clear();
    }

    private boolean insideDomain() {
        var listener = client.getCameraEntity();
        if (listener == null || listener.getWorld() != world || !listener.isAlive()) return false;
        for (var entry : ClientDomains.all()) {
            double d2 = listener.squaredDistanceTo(entry.x(), entry.y(), entry.z());
            if (AudioMixer.Ambience.inside(d2, entry.radius(), ClientDomains.remaining(entry))) return true;
        }
        return false;
    }

    private void refreshAmbience() {
        // Minecraft 1.21.1 re-evaluates active sources for any non-master category.
        // Never set or persist the user's sliders. Only refresh on envelope changes.
        client.getSoundManager().updateSoundVolume(SoundCategory.AMBIENT,
            client.options.getSoundVolume(SoundCategory.AMBIENT));
    }

    public static float ambientVolume(float adjusted, SoundInstance sound) {
        float gain = AMBIENCE.gain();
        if (gain == 1f || sound instanceof CueSound) return adjusted;
        var category = sound.getCategory();
        return category == SoundCategory.AMBIENT || category == SoundCategory.WEATHER ? adjusted * gain : adjusted;
    }

    @Override public boolean alive(int source) {
        Entity entity = world == null ? null : world.getEntityById(source);
        if (entity == null || !entity.isAlive() || entity.isRemoved() || entity.isSpectator()) return false;
        if (entity instanceof TechniqueProjectileEntity projectile) {
            Entity owner = projectile.getOwner();
            if (owner != null && (!owner.isAlive() || owner.isRemoved() || owner.getWorld() != world)) return false;
        }
        return true;
    }

    @Override public void play(Voice voice) {
        Entity source = voice.source() < 0 ? null : world.getEntityById(voice.source());
        CueSound sound = new CueSound(voice, source);
        sounds.put(voice, sound);
        client.getSoundManager().play(sound);
    }

    @Override public boolean playing(Voice voice) {
        CueSound sound = sounds.get(voice);
        return sound != null && !sound.isDone() && client.getSoundManager().isPlaying(sound);
    }

    @Override public void stop(Voice voice) {
        CueSound sound = sounds.remove(voice);
        if (sound != null) {
            sound.finish();
            client.getSoundManager().stop(sound);
        }
    }

    private static SoundCategory category(AudioCue cue) {
        if (cue.phase().loop()) return SoundCategory.AMBIENT;
        return switch (cue.profile()) {
            case SHIKIGAMI, RIKA, JOGO, JOGO_RUMBLE, TEN_SHADOWS -> SoundCategory.HOSTILE;
            case DOMAIN, CLASH -> SoundCategory.BLOCKS;
            default -> SoundCategory.PLAYERS;
        };
    }

    private static final class CueSound extends MovingSoundInstance {
        private final Entity follow;

        CueSound(Voice voice, Entity source) {
            super(ModSounds.event(voice.cue()), category(voice.cue()), SoundInstance.createRandom());
            Phase phase = voice.cue().phase();
            repeat = phase.loop();
            repeatDelay = 0;
            attenuationType = SoundInstance.AttenuationType.LINEAR;
            volume = voice.gain();
            pitch = repeat ? 1f : .97f + random.nextFloat() * .06f;
            follow = repeat || phase == Phase.RECOVERY ? source : null;
            x = voice.x();
            y = voice.y();
            z = voice.z();
            tick();
        }

        @Override public void tick() {
            if (follow == null) return;
            if (follow.isRemoved() || !follow.isAlive()) {
                setDone();
                return;
            }
            x = follow.getX();
            y = follow.getY() + follow.getHeight() * .65;
            z = follow.getZ();
        }

        void finish() { setDone(); }
    }
}
