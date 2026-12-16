package com.cursedtech.vfx;

import com.cursedtech.Fx;
import net.minecraft.util.math.Vec3d;

/** Semantic routing independent of the selected palette. The existing radial FX stream
 * has no travel vector, so its Y component can carry a stable tag (1 is legacy Fuga).
 * Real beams, cuts, bolts and displacement vectors retain all three components. */
public enum EffectProfile {
    GENERIC(0), FUGA(1), BLUE(2), RED(3), PURPLE(4), WORLD_CUT(0), NUE(0);

    public final Vec3d radial;
    EffectProfile(int tag) { radial = new Vec3d(0, tag, 0); }

    /** Red's pressure fan uses the incoming horizontal heading; the damage radius stays radial. */
    public static Vec3d redImpact(Vec3d velocity) {
        double heading = Math.hypot(velocity.x, velocity.z);
        return heading < 1e-5 ? RED.radial : new Vec3d(velocity.x / heading, RED.radial.y, velocity.z / heading);
    }

    public boolean gojo() { return this == BLUE || this == RED || this == PURPLE; }

    public static EffectProfile of(int type, Vec3d dir) {
        return switch (type) {
            case Fx.WIDE_BEAM, Fx.WORLD_SLASH_CHARGE -> WORLD_CUT;
            case Fx.BOLT -> NUE;
            case Fx.PURPLE_CHARGE -> PURPLE;
            case Fx.SPHERE, Fx.RING, Fx.PILLAR, Fx.SPIRAL ->
                dir.y == BLUE.radial.y ? BLUE : dir.y == RED.radial.y ? RED :
                dir.y == PURPLE.radial.y ? PURPLE : dir.y == FUGA.radial.y ? FUGA : GENERIC;
            default -> GENERIC;
        };
    }
}
