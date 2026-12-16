package com.cursedtech.audio;

import com.cursedtech.audio.AudioCue.Phase;
import com.cursedtech.audio.AudioCue.Profile;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/** Tick-driven client voice policy, independent of Minecraft and the sound device. */
public final class AudioMixer {
    public static final int MAX_VOICES = 24;
    public static final int MAX_LOOPS = 8;
    private static final int CHARGE_DELAY = 3;
    private static final int MAX_CHARGE = 100; // longer than every supported hold; lost-edge failsafe

    private static final int SHORT_SIGN_TIMEOUT = 30;
    private static final int BURST_WINDOW = 2;
    private static final double BURST_RADIUS_SQUARED = 36;
    public record Voice(AudioCue cue, int source, double x, double y, double z, long born, float gain) {
        private Voice(AudioCue cue, int source, double x, double y, double z, long born) {
            this(cue, source, x, y, z, born, cue.playbackGain());
        }

        private boolean near(Voice other) {
            double dx = x - other.x, dy = y - other.y, dz = z - other.z;
            return dx * dx + dy * dy + dz * dz <= BURST_RADIUS_SQUARED;
        }
    }
    private record Tail(Profile profile, Phase phase, long due) {}

    /** One envelope per listener; overlapping domains never multiply attenuation. */
    public static final class Ambience {
        private int depth;
        private volatile float gain = 1f;

        public static boolean inside(double distanceSquared, float radius, int remaining) {
            return remaining > 0 && radius > 0 && distanceSquared <= radius * radius;
        }

        public boolean step(boolean inside) {
            return set(inside ? Math.min(12, depth + 2) : Math.max(0, depth - 1));
        }

        public boolean reset() { return set(0); }
        public float gain() { return gain; }

        private boolean set(int next) {
            if (next == depth) return false;
            depth = next;
            float t = depth / 12f;
            gain = 1f - .42f * t * t * (3 - 2 * t);
            return true;
        }
    }

    public interface Output {
        boolean alive(int source);
        void play(Voice voice);
        boolean playing(Voice voice);
        void stop(Voice voice);
    }

    private final Output output;
    private final List<Voice> voices = new ArrayList<>(MAX_VOICES);
    private final Map<Integer, Tail> pending = new HashMap<>();
    private long tick;

    public AudioMixer(Output output) { this.output = output; }

    /** Source -1 is a position, not an entity. Cancel operates on a matching cast only. */
    public void edge(AudioCue cue, int source, double x, double y, double z, int recoveryTicks) {
        Phase phase = cue.phase();
        Profile profile = cue.profile();
        if (!phase.fromServer() || !profile.supports(phase)
            || !Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) return;
        if (phase == Phase.IMPACT) {
            emit(new Voice(cue, -1, x, y, z, tick));
            return;
        }
        if (source < 0 || !output.alive(source)) return;
        Tail tail = pending.get(source);
        boolean sameWindup = tail != null && tail.profile == profile &&
            (tail.phase == Phase.CHARGE || tail.phase == Phase.WINDUP);
        if (phase == Phase.CANCEL && !sameWindup || phase == Phase.WINDUP && sameWindup) return;
        stopMatching(v -> v.source == source && switch (v.cue.phase()) {
            case WINDUP, CHARGE, RECOVERY -> true;
            default -> false;
        });
        pending.remove(source);
        if (phase == Phase.WINDUP) {
            boolean loop = profile.supports(Phase.CHARGE);
            pending.put(source, new Tail(profile, loop ? Phase.CHARGE : Phase.WINDUP,
                tick + (loop ? CHARGE_DELAY : SHORT_SIGN_TIMEOUT)));
        } else if (phase == Phase.RELEASE && profile.supports(Phase.RECOVERY)) {
            pending.put(source, new Tail(profile, Phase.RECOVERY, tick + Math.clamp(recoveryTicks, 1, 100)));
        }
        emit(new Voice(cue, source, x, y, z, tick));
    }

    /** Called once on tracking a projectile, never per server tick or from the caster packet. */
    public void travel(Profile profile, int projectile) {
        if (projectile >= 0 && profile.supports(Phase.TRAVEL) && output.alive(projectile)) {
            emit(new Voice(new AudioCue(profile, Phase.TRAVEL), projectile, 0, 0, 0, tick));
        }
    }

    public void tick() {
        tick++;
        stopMatching(v -> {
            long age = tick - v.born;
            if (v.source >= 0 && !output.alive(v.source)) return true;
            int timeout = switch (v.cue.phase()) {
                case CHARGE -> MAX_CHARGE;
                case TRAVEL -> 240;
                default -> 60;
            };
            return age >= timeout || age > 3 && !output.playing(v);
        });
        var it = pending.entrySet().iterator();
        while (it.hasNext()) {
            var entry = it.next();
            int source = entry.getKey();
            Tail tail = entry.getValue();
            if (!output.alive(source) || tick - tail.due >= MAX_CHARGE) {
                it.remove();
            } else if (tick == tail.due) {
                if (tail.phase != Phase.WINDUP) {
                    emit(new Voice(new AudioCue(tail.profile, tail.phase), source, 0, 0, 0, tick));
                }
                if (tail.phase != Phase.CHARGE) it.remove();
            }
        }
    }

    public void unload(int source) {
        pending.remove(source);
        stopMatching(v -> v.source == source);
    }

    public void clear() {
        pending.clear();
        stopMatching(v -> true);
    }

    private void stopMatching(Predicate<Voice> condition) {
        voices.removeIf(v -> {
            if (!condition.test(v)) return false;
            output.stop(v);
            return true;
        });
    }

    private void emit(Voice next) {
        int loops = 0;
        float burstLoad = 0;
        boolean transientCue = next.cue.burstTransient();
        Voice weakest = null;
        for (Voice voice : voices) {
            if (voice.cue.equals(next.cue) && voice.source == next.source
                && (next.cue.phase().loop() || voice.born == tick
                    && (next.source >= 0 || voice.x == next.x && voice.y == next.y && voice.z == next.z))) return;
            if (voice.cue.phase().loop()) loops++;
            if (transientCue && voice.cue.burstTransient() && tick - voice.born <= BURST_WINDOW && voice.near(next)) {
                burstLoad += voice.cue.phase().priority >= next.cue.phase().priority ? 1f : .65f;
            }
            if (weakest == null || voice.cue.phase().priority < weakest.cue.phase().priority) weakest = voice;
        }
        if (next.cue.phase().loop() && loops >= MAX_LOOPS) return;
        if (voices.size() == MAX_VOICES) {
            if (weakest.cue.phase().priority > next.cue.phase().priority) return;
            output.stop(weakest);
            voices.remove(weakest);
        }
        // Later transients near the same origin keep a little space around the leading one.
        // Set once per one-shot: no gain pumping, no dropped hit, no change to global volumes.
        if (burstLoad > 0) {
            next = new Voice(next.cue, next.source, next.x, next.y, next.z, next.born,
                next.gain / (1 + 1.8f * burstLoad));
        }
        voices.add(next);
        output.play(next);
    }
}
