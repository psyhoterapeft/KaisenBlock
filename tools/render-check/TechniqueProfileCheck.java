package com.cursedtech.client.fx;

import com.cursedtech.Fx;
import com.cursedtech.vfx.EffectProfile;
import com.cursedtech.vfx.VfxEngine;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

/** Headless palette-independent dispatch and actual geometry at three different detail budgets. */
public final class TechniqueProfileCheck {
    private static void must(boolean condition, String reason) {
        if (!condition) throw new AssertionError(reason);
    }
    private static class Sink implements VertexConsumer {
        int n, blue, red;
        double radius, maxY, firstZ = Double.POSITIVE_INFINITY, maxZ = -100;

        public VertexConsumer vertex(float x, float y, float z) {
            must(Float.isFinite(x+y+z), "non-finite vertex");
            radius = Math.max(radius, Math.hypot(x, z));
            maxY = Math.max(maxY, y);
            maxZ = Math.max(maxZ, z);
            firstZ = Math.min(firstZ, z);
            return this;
        }
        public VertexConsumer color(int r,int g,int b,int a) {
            if (r > b + 60) red++;
            if (b > r + 60) blue++;
            n++;
            return this;
        }
        public VertexConsumer texture(float u,float v) { throw new AssertionError("textured"); }
        public VertexConsumer overlay(int u,int v) { throw new AssertionError("overlay"); }
        public VertexConsumer light(int u,int v) { throw new AssertionError("light"); }
        public VertexConsumer normal(float x,float y,float z) { throw new AssertionError("normal"); }
    }

    public static void main(String[] args) {
        must(VfxEngine.canReplace(Fx.SPIRAL, Fx.DASH_WAKE, false),
            "Blue pull volume was budgeted below a decorative wake");
        must(VfxEngine.extent(Fx.WORLD_SLASH_CHARGE, .62f, new Vec3d(0,0,1)) >= 7,
            "aim preview can be culled at its origin");
        must(EffectProfile.of(Fx.SPHERE, Vec3d.ZERO) == EffectProfile.GENERIC, "unmarked sphere became a spell");
        must(EffectProfile.of(Fx.RING, new Vec3d(0, 1, 0)) == EffectProfile.FUGA, "legacy Fuga marker broken");
        must(EffectProfile.of(Fx.PURPLE_CHARGE, Vec3d.ZERO) == EffectProfile.PURPLE, "Purple fusion misrouted");
        must(EffectProfile.of(Fx.WIDE_BEAM, new Vec3d(0, 2, 0)) == EffectProfile.WORLD_CUT, "real reach treated as a radial marker");
        must(EffectProfile.of(Fx.BEAM, new Vec3d(0, 1, 0)) == EffectProfile.GENERIC, "ordinary beam got a Fuga profile");
        for (var profile : new EffectProfile[]{EffectProfile.BLUE, EffectProfile.RED, EffectProfile.PURPLE}) {
            must(EffectProfile.of(Fx.RING, profile.radial) == profile, "tag roundtrip");
        }
        var dir = EffectProfile.redImpact(new Vec3d(0, 5, 2));
        must(EffectProfile.of(Fx.RING, dir) == EffectProfile.RED && dir.z == 1, "red pressure heading lost");
        var m = new Matrix4f();
        var c = Vec3d.ZERO;
        for (int lod = 1; lod <= 3; lod++) {
            var blue = new Sink(); var red = new Sink(); var purple = new Sink(); var heat = new Sink(); var aim = new Sink();
            TechniqueAccents.converge(blue, m, c, 8, 11, 1, lod);
            TechniqueAccents.burst(red, m, c, dir, EffectProfile.RED, 8, .2, lod);
            TechniqueAccents.fusion(purple, m, c, 1, .2, lod);
            TechniqueAccents.heat(heat, m, c, 3, 5, .9, lod);
            TechniqueAccents.aim(aim, m, c, new Vec3d(0, 0, 1), .6);
            must(blue.radius < 8 && blue.radius > 1 && blue.blue > 0, "blue pull volume invalid");
            must(red.firstZ > 0 && red.maxZ <= 8 && red.red > 0, "red pressure not following incoming heading");
            must(purple.red > 0 && purple.blue > 0, "fusion lacks counter-rotating strands");
            must(heat.maxY > 1 && heat.maxY < 12, "fire jets not rising or exceed culling radius");
            must(aim.firstZ > 0 && aim.maxZ > 6 && aim.maxZ < 7, "cut direction unreadable or extends beyond culling radius");
            var merged = new Sink();
            TechniqueAccents.fusion(merged, m, c, 1, .9, lod);
            must(merged.radius < purple.radius / 2, "fusion failed to converge");
            for (var sample : new Sink[]{blue, red, purple, heat, aim}) {
                must(sample.n > 0 && sample.n % 4 == 0 && sample.n <= 68, "unbounded or empty accent geometry");
            }
            System.out.printf("lod=%d vertices blue=%d red=%d purple=%d heat=%d aim=%d%n",
                lod, blue.n, red.n, purple.n, heat.n, aim.n);
        }
        PurpleWake.clear();
        PurpleWake.sample(2, 1, c, 1);
        must(PurpleWake.isEmpty(), "odd ticks sampled");
        for (int i = 0; i < 50; i++) PurpleWake.sample(i, 2, c, 1);
        for (int i = 0; i < 8; i++) PurpleWake.tick();
        must(!PurpleWake.isEmpty(), "wake vanished early");
        PurpleWake.tick();
        must(PurpleWake.isEmpty(), "expired wake remained");
        PurpleWake.sample(2, 2, c, 1);
        PurpleWake.clear();
        must(PurpleWake.isEmpty(), "wake survived dimension reset");
        System.out.println("TechniqueProfileCheck OK");
    }
}
