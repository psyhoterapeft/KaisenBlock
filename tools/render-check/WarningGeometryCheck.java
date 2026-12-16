package com.cursedtech.client.fx;

import net.minecraft.client.render.VertexConsumer;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

/** Headless counting probe for actual warning vertices, not a GPU time or game FPS estimate. */
public final class WarningGeometryCheck {
    private static final class Sink implements VertexConsumer {
        int n, dark, lit, shadow;
        double radius, edge, fuse;
        public VertexConsumer vertex(float x, float y, float z) {
            radius = Math.hypot(x, z);
            if (!Double.isFinite(radius) || !Float.isFinite(y)) throw new AssertionError("invalid marker vertex");
            edge = Math.max(edge, radius);
            return this;
        }
        public VertexConsumer color(int r, int g, int b, int a) {
            n++;
            if (r == 255 && g == 255 && b == 255) fuse = Math.max(fuse, radius);
            if (r < 90 && a == 255) dark++;
            if (r > 240 && a == 255) lit++;
            if (r<50 && radius<.001 && a>=160) shadow++;
            return this;
        }
        public VertexConsumer texture(float u, float v) { throw new AssertionError("textured marker"); }
        public VertexConsumer overlay(int u, int v) { throw new AssertionError("overlay"); }
        public VertexConsumer light(int u, int v) { throw new AssertionError("lightmap"); }
        public VertexConsumer normal(float x, float y, float z) { throw new AssertionError("normals"); }
    }

    private static void previous(VertexConsumer v, Matrix4f m, Vec3d center, double r, double progress) {
        double fuse = .15 + (r-.25)*progress;
        FxDraw.ring(v,m,center,0,r-.23,0x24FF4500,0x61E02000,40);
        FxDraw.ring(v,m,center,r-.23,r,0xFF380A14,0xFF380A14,40);
        FxDraw.ring(v,m,center,r-.18,r-.06,0xFFFFB330,0xFFFF5300,40);
        FxDraw.ring(v,m,center,fuse-.1,fuse,0xFFFFCD57,0xFFFFFFFF,40);
        FxDraw.cylinder(v,m,center,r,r,.25+progress*progress*.65,0xD6FF3200,0x00FF6900,40);
    }

    public static void main(String[] args) {
        var matrix = new Matrix4f();
        int before = 0, after = 0, marked = 0;
        for (double r : new double[]{.5, 3.5, 6, 64}) {
            double previousFuse = 0;
            for (float progress : new float[]{0, .25f, .5f, .8f, 1}) {
                Sink old = new Sink(), now = new Sink();
                previous(old, matrix, Vec3d.ZERO, r, progress);
                WarningRing.draw(now, matrix, Vec3d.ZERO, r, progress);
                if (Math.abs(now.edge - r) > 1e-5 || now.lit < 40 || now.dark < 40)
                    throw new AssertionError("hazard edge/contrast lost: r=" + r);
                if (now.fuse <= previousFuse || now.fuse > r)
                    throw new AssertionError("countdown regressed or exceeded damage radius");
                Sink meteor = new Sink();
                WarningRing.draw(meteor, matrix, Vec3d.ZERO, r, progress, true);
                if (Math.abs(meteor.edge - r) > 1e-5 || meteor.lit<40 || meteor.dark<40 || meteor.shadow==0
                        || Math.abs(meteor.fuse - now.fuse)>1e-5 || meteor.n > now.n+160)
                    throw new AssertionError("meteor modified damage edge/fuse, lost shadow, or exceeded budget");
                marked = meteor.n;
                previousFuse = now.fuse;
                if (now.n * 2 > old.n) throw new AssertionError("redundant reverse winding: " + now.n + " vertices");
                before = old.n;
                after = now.n;
            }
        }
        System.out.printf("WarningGeometryCheck OK: 40 meshes, vertices per marker %d -> %d; 32 markers %d -> %d; 30 + 2 meteor rings = %d%n",
            before, after, before * 32, after * 32, after * 30 + marked * 2);
    }
}
