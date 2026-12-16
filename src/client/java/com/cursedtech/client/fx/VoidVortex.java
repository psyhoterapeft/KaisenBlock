package com.cursedtech.client.fx;

import com.cursedtech.client.ClientUtil;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

/** The dark center and streaking light of Gojo's Unlimited Void. */
final class VoidVortex {
    private static final double TAU = Math.PI * 2;
    private static final int WHITE = 0xF7FAFF;
    private static final int ICE = 0xA1E7FF;
    private static final int VIOLET = 0xAA82FF;
    private static final int ROSE = 0xEEADFF;

    private VoidVortex() {}

    static void core(DomainScenes.Frame scene, VertexConsumer vertices, Matrix4f matrix) {
        View view = view(scene);
        if (view == null) return;
        FxDraw.sphere(vertices, matrix, view.focus, view.shadow, 0xFF000000, 18, 48, -Math.PI / 2, false);
    }

    static Vec3d skyFocus(DomainScenes.Frame scene) {
        View view = view(scene);
        if (view == null) return Vec3d.ZERO;
        return view.focus.normalize().multiply(Math.min(.90, view.shadow / view.focus.length()));
    }

    static void shaderHorizon(DomainScenes.Frame scene, net.minecraft.client.render.VertexConsumerProvider.Immediate buffers, Matrix4f matrix) {
        View view = view(scene);
        if (view == null) return;
        com.cursedtech.client.render.VoidRenderEngine.horizon(buffers, matrix, view.center,
            view.right, view.up, view.radius, view.alpha);
    }

    static void glow(DomainScenes.Frame scene, VertexConsumer vertices, Matrix4f matrix, boolean enhanced) {
        View view = view(scene);
        if (view == null) return;
        if (!enhanced) {
            horizon(vertices, matrix, view, scene.time());
            lightBands(vertices, matrix, view, scene.time());
        }
        fragments(vertices, matrix, view, scene.time());
    }

    private static View view(DomainScenes.Frame scene) {
        float reveal = scene.presence();
        if (reveal < 0.025f) return null;

        Vec3d forward = Vec3d.fromPolar(0, scene.heading());
        Vec3d focus = scene.center().add(forward.multiply(scene.radius() * 0.46)).add(0, scene.radius() * 0.23, 0);
        double shadow = scene.radius() * 0.195 * (0.20 + 0.80 * reveal);
        double distance = focus.length();
        // Fade near the camera so a player stepping into the visual keeps a clear view.
        float proximity = (float) Math.max(0, Math.min(1, (distance / shadow - 0.96) / 0.65));
        if (proximity < 0.04f) return null;
        shadow *= proximity;

        Vec3d normal = focus.multiply(-1 / distance);
        Vec3d right = new Vec3d(0,1,0).crossProduct(normal);
        if (right.lengthSquared() < .001) right = FxDraw.perp(normal);
        else right = right.normalize();
        Vec3d up = normal.crossProduct(right).normalize();
        double tangentOffset = shadow * shadow / distance;
        double rimRadius = Math.sqrt(shadow * shadow - tangentOffset * tangentOffset);
        Vec3d rim = focus.add(normal.multiply(tangentOffset + 0.035));
        double extent = Math.max(rimRadius * 1.35, scene.radius() * 0.66 * (0.35 + 0.65 * reveal) * proximity);
        return new View(focus, rim, right, up, normal, shadow, rimRadius, extent, reveal * proximity);
    }

    private static void horizon(VertexConsumer vc, Matrix4f m, View view, float time) {
        int segments = 72;
        for (int i = 0; i < segments; i++) {
            double a = i * TAU / segments;
            double b = (i + 1) * TAU / segments;
            float shimmer = (float) (0.61 + 0.27 * Math.sin(a * 3 - time * 0.11)
                + 0.12 * Math.sin(a * 13 + time * 0.17));
            int hue = ClientUtil.mix(VIOLET, ICE, (float) (0.5 + 0.5 * Math.cos(a + 0.65)));
            double edge = view.radius * (1.10 + 0.022 * Math.sin(a * 9 - time * 0.09));
            band(vc, m, view, a, b, edge + 0.052, edge + view.radius * 0.38,
                ClientUtil.argb(hue, (0.29f + 0.51f * shimmer) * view.alpha), ClientUtil.argb(hue, 0));
            band(vc, m, view, a, b, view.radius * 1.004, edge + 0.052,
                ClientUtil.argb(WHITE, (0.85f + 0.15f * shimmer) * view.alpha),
                ClientUtil.argb(hue, 0.52f * view.alpha));
        }
    }

    private static void band(VertexConsumer vc, Matrix4f m, View view,
                             double a, double b, double inner, double outer, int light, int fade) {
        FxDraw.quad(vc, m, view.polar(inner, a), view.polar(inner, b), view.polar(outer, b), view.polar(outer, a),
            light, fade, true);
    }

    /** Horizontal irregular streams inspired by the white rupture in the anime scene. */
    private static void lightBands(VertexConsumer vc, Matrix4f m, View view, float time) {
        for (int strip = 0; strip < 12; strip++) {
            int side = strip % 2 == 0 ? 1 : -1;
            int row = strip / 2;
            double start = view.radius * (0.95 + row * 0.021);
            double reach = view.extent * (1 - row * 0.067);
            double yBase = view.radius * (row - 2.0) * 0.24;
            int hue = row < 3 ? WHITE : row == 3 ? ICE : row == 4 ? VIOLET : ROSE;
            for (int i = 0; i < 18; i++) {
                double a = i / 18.0;
                double b = (i + 1) / 18.0;
                double x0 = side * (start + (reach - start) * a);
                double x1 = side * (start + (reach - start) * b);
                double y0 = yBase + view.radius * a * (0.27 * Math.sin(a * 9 + strip - time * 0.11) + 0.11 * side);
                double y1 = yBase + view.radius * b * (0.27 * Math.sin(b * 9 + strip - time * 0.11) + 0.11 * side);
                double w0 = view.radius * (0.018 + 0.061 * Math.sin(Math.PI * a)) * (row == 1 ? 2.35 : 1.15);
                double w1 = view.radius * (0.018 + 0.061 * Math.sin(Math.PI * b)) * (row == 1 ? 2.35 : 1.15);
                int near = ClientUtil.argb(hue, streamAlpha(a, strip, time) * view.alpha);
                int far = ClientUtil.argb(hue, streamAlpha(b, strip, time) * view.alpha);
                FxDraw.quad(vc, m, view.point(x0, y0 - w0), view.point(x0, y0 + w0),
                    view.point(x1, y1 + w1), view.point(x1, y1 - w1), near, far, true);
            }
        }
    }

    private static float streamAlpha(double f, int strip, float time) {
        double beat = 0.64 + 0.36 * Math.pow(Math.sin(f * 25 + strip * 0.78 - time * 0.22), 2);
        return (float) (Math.sqrt(1 - f) * beat * (strip < 6 ? 1 : 0.63));
    }

    private static void fragments(VertexConsumer vc, Matrix4f m, View view, float time) {
        for (int i = 0; i < 72; i++) {
            double phase = (time * (0.026 + (i % 5) * 0.004) + i * 0.61803399) % 1;
            double angle = i * 2.39996323 + phase * (0.25 + (i % 4) * 0.18);
            double span = view.extent - view.radius * 1.18;
            double r = view.radius * 1.18 + span * phase;
            Vec3d drift = view.normal.multiply(view.radius * phase * Math.sin(i * 1.37) * 0.69);
            Vec3d head = view.polar(r, angle).add(drift);
            Vec3d tail = view.polar(Math.max(view.radius * 1.07, r - span * (0.09 + (i % 6) * 0.02)),
                angle - 0.035).add(drift.multiply(0.82));
            float opacity = (float) (view.alpha * Math.sin(Math.PI * phase));
            int hue = i % 9 == 0 ? VIOLET : i % 3 == 0 ? ICE : WHITE;
            double spin = time * (0.13 + i % 4 * 0.035) + i;
            Vec3d width = view.up.multiply(Math.cos(spin)).add(view.normal.multiply(Math.sin(spin)))
                .multiply(view.radius * (0.018 + (i % 5) * 0.013));
            Vec3d facet = head.lerp(tail, 0.25);
            FxDraw.quad(vc, m, head, facet.add(width), tail, facet.subtract(width.multiply(0.72)),
                ClientUtil.argb(hue, opacity), ClientUtil.argb(hue, opacity * 0.12f), true);
        }
    }

    private record View(Vec3d focus, Vec3d center, Vec3d right, Vec3d up, Vec3d normal,
                        double shadow, double radius, double extent, float alpha) {
        Vec3d point(double x, double y) {
            return center.add(right.multiply(x)).add(up.multiply(y));
        }

        Vec3d polar(double distance, double angle) {
            return point(distance * Math.cos(angle), distance * Math.sin(angle));
        }
    }
}
