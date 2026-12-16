package com.cursedtech.client.fx;

import net.minecraft.client.render.VertexConsumer;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

/** Fixed-cost two-tone danger rim and a moving fuse. SHADE disables culling, so emit each quad once. */
final class WarningRing {
    private static final int SEGMENTS = 40;
    private static final double[] X = new double[SEGMENTS + 1], Z = new double[SEGMENTS + 1];
    static {
        for (int i = 0; i < SEGMENTS; i++) {
            double angle = Math.TAU * i / SEGMENTS;
            X[i] = Math.cos(angle);
            Z[i] = Math.sin(angle);
        }
        X[SEGMENTS] = 1;
    }

    private WarningRing() {}

    static void draw(VertexConsumer out, Matrix4f m, Vec3d center, double r, double progress) {
        draw(out, m, center, r, progress, false);
    }

    static void draw(VertexConsumer out, Matrix4f m, Vec3d center, double r, double progress, boolean meteor) {
        double fuse = .12 + (r - .35) * progress;
        double height = .25 + progress * progress * .65;
        for (int i = 0; i < SEGMENTS; i++) {
            // Non-overlapping opaque bands survive translucent sorting on both dark and bright ground.
            if (meteor) {
                // Inset the projected shadow into the fill to avoid a second translucent fan fighting it.
                double shade = (r - .23) * (.22 + .53 * progress);
                band(out, m, center, i, 0, shade, 0, 0xE2130613, 0x67FF4100);
                band(out, m, center, i, shade, r - .23, 0, 0x67FF4100, 0x91E02000);
            } else {
                band(out, m, center, i, 0, r - .23, 0, 0x43FF4500, 0x91E02000);
            }
            band(out, m, center, i, r - .23, r - .08, 0, 0xFFFFB330, 0xFFFF5300);
            band(out, m, center, i, r - .08, r, 0, 0xFF380A14, 0xFF380A14);
            band(out, m, center, i, fuse - .1, fuse, 0, 0xFFFFCD57, 0xFFFFFFFF);
            band(out, m, center, i, r, r, height, 0xE6FF3200, 0x00FF6900);
        }
    }

    private static void band(VertexConsumer out, Matrix4f m, Vec3d c, int i, double inner, double outer,
                             double height, int a, int b) {
        point(out, m, c, i, inner, 0, a);
        point(out, m, c, i + 1, inner, 0, a);
        point(out, m, c, i + 1, outer, height, b);
        point(out, m, c, i, outer, height, b);
    }

    private static void point(VertexConsumer out, Matrix4f m, Vec3d c, int i, double radius, double h, int color) {
        out.vertex(m, (float) (c.x + X[i] * radius), (float) (c.y + h), (float) (c.z + Z[i] * radius)).color(color);
    }
}
