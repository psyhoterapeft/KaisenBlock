package com.cursedtech.client.fx;

import com.cursedtech.vfx.EffectProfile;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

/** Short procedural strokes; SHADE has disabled culling, so each strip uses one winding.
 * No segment objects, randomized simulation or dedicated particle packets. */
final class TechniqueAccents {
    private static final double GOLDEN_ANGLE = 2.399963229728653;
    private TechniqueAccents() {}

    private static int tint(int rgb, double opacity) {
        return rgb | ((int)(Math.clamp(opacity, 0, 1) * 255) << 24);
    }

    private static void point(VertexConsumer v, Matrix4f m, Vec3d center, double x, double y, double z, int color) {
        v.vertex(m, (float)(center.x + x), (float)(center.y + y), (float)(center.z + z)).color(color);
    }

    private static void stroke(VertexConsumer v, Matrix4f m, Vec3d center,
                               double x, double y, double z, double tx, double ty, double tz,
                               double wx, double wy, double wz, int tail, int tip) {
        point(v, m, center, x - wx, y - wy, z - wz, tail);
        point(v, m, center, x + wx, y + wy, z + wz, tail);
        point(v, m, center, tx + wx * .24, ty + wy * .24, tz + wz * .24, tip);
        point(v, m, center, tx - wx * .24, ty - wy * .24, tz - wz * .24, tip);
    }

    /** Dust accelerates into Blue's axis. The width is deliberately independent of its pull radius. */
    static void converge(VertexConsumer v, Matrix4f m, Vec3d center, double radius, double age, double alpha, int lod) {
        int count = Math.max(4, 17 / lod);
        for (int i = 0; i < count; i++) {
            double phase = (age * .053 + i * .381966) % 1;
            double outer = radius * (.94 - .78 * phase * phase);
            double inner = outer * (.88 - .38 * phase);
            double theta = i * GOLDEN_ANGLE - age * .06 - phase * 1.5;
            double x = Math.cos(theta), z = Math.sin(theta);
            double slope = ((i % 5) - 2) * .17;
            double w = .033 + .025 * (1 - phase);
            double a = alpha * Math.sin(Math.PI * phase);
            stroke(v, m, center, x * outer, slope * outer, z * outer,
                (x + .16*z) * inner, slope * inner, (z - .16*x) * inner,
                -z*w, w*.5, x*w, tint(0x2984EE, .18*a), tint(0xCBFCFF, .92*a));
        }
    }

    /** A burst follows the incoming heading on Red; a broken violet corona stays on the contact site. */
    static void burst(VertexConsumer v, Matrix4f m, Vec3d center, Vec3d dir, EffectProfile profile,
                      double radius, double progress, int lod) {
        boolean red = profile == EffectProfile.RED;
        boolean directed = red && dir.x*dir.x + dir.z*dir.z > .1;
        double heading = directed ? Math.atan2(dir.z, dir.x) : 0;
        int n = Math.max(5, (red ? 16 : 12) / lod);
        double fade = (1 - progress) * (1 - progress);
        for (int i = 0; i < n; i++) {
            double a = directed ? heading + 2.9 * (i / (double)(n-1) - .5)
                                : Math.TAU * i / n + (red ? 0 : progress * 1.7);
            double x = Math.cos(a), z = Math.sin(a);
            double r = radius * (.83 + (i % 4) * .05);
            double tail = r * (red ? .44 : .77);
            double skew = red ? 0 : .27;
            double y = r * (red ? .09 * (i % 4) : .22 * ((i % 5)-2));
            double w = (red ? .026 : .038) * r;
            stroke(v, m, center, (x + z*skew)*tail, y*.4, (z - x*skew)*tail, x*r, y, z*r,
                -z*w, w, x*w, tint(red ? 0xFF1845 : 0x8B30FF, .38*fade), tint(red ? 0xFFE6D9 : 0xF5DBFF, .94*fade));
        }
    }

    /** Counter-rotating blue and red wisps collapse into the fusion point. */
    static void fusion(VertexConsumer v, Matrix4f m, Vec3d center, double size, double progress, int lod) {
        int n = lod > 1 ? 4 : 8;
        double r = size * (1.78 - 1.45 * progress);
        for (int i = 0; i < n; i++) {
            double t = i / (double) n;
            for (int side = -1; side <= 1; side += 2) {
                double a = side * (progress * 3.8 - t * 1.55);
                double x = Math.cos(a), z = Math.sin(a);
                double len = r * (1 + t*.38);
                double w = size * .058 * (1-t*.7);
                double y = side * len * .4;
                stroke(v, m, center, side*x*len, y, z*len, side*(x - z*side*.2)*len*.88, y*.83,
                    (z + x*side*.2)*len*.88, -z*w, w, x*w,
                    tint(side < 0 ? 0x1EAEFF : 0xFF2C46, (.95 - t*.66)*(1 - progress)),
                    tint(0xFFF4FF, (.80 - t*.70)*(1 - progress)));
            }
        }
    }

    static void heat(VertexConsumer v, Matrix4f m, Vec3d center, double radius, double age, double fade, int lod) {
        int n = Math.max(3, 10 / lod);
        for (int i = 0; i < n; i++) {
            double phase = (i * .618034 + age * .083) % 1;
            double a = i * GOLDEN_ANGLE + phase * .9;
            double x = Math.cos(a), z = Math.sin(a);
            double r = radius * (.46 + .74*phase), w = radius * .059 * (1 - .7*phase);
            double y = radius * (phase*phase*2.7 + .05);
            double f = fade * Math.sin(Math.PI*phase);
            stroke(v, m, center, r*x, y, r*z, r*(x-z*.21), y+radius*.55, r*(z+x*.21),
                -z*w, 0, x*w, tint(0xFFD05A, f*.97), tint(0xFF3615, f*.08));
        }
    }

    /** Short dashed aim *cue*, not a promise of the eventual cut endpoint. It never uses adaptive LOD. */
    static void aim(VertexConsumer v, Matrix4f m, Vec3d origin, Vec3d dir, double progress) {
        if (dir.lengthSquared() < 1e-6) return;
        Vec3d axis = dir.normalize();
        Vec3d side = FxDraw.perp(axis);
        Vec3d up = axis.crossProduct(side);
        for (int i = 0; i < 7; i++) {
            double a = .35 + i * .9;
            double b = a + .52 + .20 * progress;
            int color = i <= progress * 7 ? 0xFFFFF1FC : 0xE2FF527A;
            for (int j = 0; j < 2; j++) {
                Vec3d n = j == 0 ? side : up;
                stroke(v, m, origin, axis.x*a, axis.y*a, axis.z*a, axis.x*b, axis.y*b, axis.z*b,
                    n.x*.046, n.y*.046, n.z*.046, color, 0xBEF3396A);
            }
        }
    }
}
