package com.cursedtech.vfx;

import com.cursedtech.Fx;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;
import java.util.WeakHashMap;

/** Reserve warnings before committing an attack. Ambient pressure never affects a committed hit. */
public final class VfxEngine {
    public enum Priority { LOW, NORMAL, HIGH, CRITICAL }
    public static final int MAX_WARNINGS = 32;

    public static Priority priority(int type) {
        return switch (type) {
            case Fx.DOME, Fx.REMOVE, Fx.ERUPTION_WARNING, Fx.METEOR_WARNING, Fx.WORLD_SLASH_CHARGE,
                 Fx.INFINITY_IMPACT, Fx.SIMPLE_DOMAIN, Fx.SIMPLE_DOMAIN_RIPPLE -> Priority.CRITICAL;
            case Fx.SLASH, Fx.SPHERE, Fx.PILLAR, Fx.BEAM, Fx.WIDE_BEAM, Fx.SPIRAL, Fx.DISMANTLE_CUT, Fx.CLEAVE_CUT,
                 Fx.CREATURE_HIT, Fx.PHYSICAL_IMPACT, Fx.DOMAIN_CLASH, Fx.DOMAIN_PULSE,
                 Fx.PURPLE_CHARGE, Fx.HITSTOP, Fx.CHARACTER_AWAKEN -> Priority.HIGH;
            case Fx.TECHNIQUE_PHASE -> Priority.NORMAL;
            case Fx.BOLTS -> Priority.LOW;
            default -> Priority.NORMAL;
        };
    }
    private static final int PARTICLES_PER_TICK = 1200;
    private static final WeakHashMap<ServerWorld, Budget> BUDGETS = new WeakHashMap<>();
    private static final class Budget {
        long tick = Long.MIN_VALUE;
        int packets, particles, critical, timeline;
    }
    private VfxEngine() {}
    private static Budget budget(ServerWorld w) {
        Budget b = BUDGETS.computeIfAbsent(w, ignored -> new Budget());
        long tick = w.getTime();
        if (b.tick != tick) { b.tick = tick; b.packets = b.particles = b.critical = b.timeline = 0; }
        return b;
    }
    public static boolean admit(ServerWorld w, int type, int id) {
        // Control messages change persistent state; never suppress removal or replay.
        if (type == Fx.REMOVE || type == Fx.DOME || type == Fx.DOMAIN_PULSE || type == Fx.SIMPLE_DOMAIN) return true;
        // Radial warnings require a validated lifetime + id and must go through Fx.warning.
        if (ImpactWarnings.radial(type)) return false;
        Budget b = budget(w);
        // A prepared World Slash already has a server-owned lifetime and cancellation id.
        if (type == Fx.WORLD_SLASH_CHARGE && id != 0) return true;
        // Don't spend the existing pool of attack shapes or guaranteed warnings on new accents.
        if (type == Fx.TECHNIQUE_PHASE) return b.timeline++ < 24;
        int ceiling = switch (priority(type)) {
            case CRITICAL -> -1;
            case HIGH -> 128;
            case NORMAL -> 96;
            case LOW -> 32;
        };
        if (ceiling < 0) return b.critical++ < 32;
        if (b.packets >= ceiling) return false;
        b.packets++;
        return true;
    }

    public static int particles(ServerWorld w, int requested) {
        Budget b = budget(w);
        int allowed = Math.max(0, Math.min(requested, PARTICLES_PER_TICK - b.particles));
        b.particles += allowed;
        return allowed;
    }
    public static boolean canReplace(int incoming, int existing, boolean fading) {
        var old = priority(existing);
        var next = priority(incoming);
        return old != Priority.CRITICAL && (next.compareTo(old) > 0 || (old == next && fading));
    }

    public static double extent(int type, float scale, Vec3d dir) {
        double size = Math.max(0, scale);
        return switch (type) {
            case Fx.WIDE_BEAM, Fx.BOLT, Fx.YUTA_TRACE, Fx.BLINK_TRACE -> dir.length() + size * 2;
            case Fx.PILLAR -> size * 5;
            case Fx.WORLD_SLASH_CHARGE -> Math.max(7, size * 2);
            case Fx.CHARACTER_AWAKEN -> size * 2;
            default -> size * 2;
        };
    }
}
