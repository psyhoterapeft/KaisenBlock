package com.cursedtech.client.fx;

import com.cursedtech.client.ClientUtil;
import com.cursedtech.client.render.RenderQuality;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

/** A closing fold at departure and an opening fold at the teleport destination. */
final class BlinkEffect {
    private BlinkEffect() {}

    static void draw(VertexConsumer vertices, Matrix4f matrices, Vec3d start, Vec3d displacement,
                     float size, int color, float progress, Vec3d camera, int lod) {
        double length = displacement.length();
        if (length < 0.01 || size <= 0 || progress >= 1) return;

        Vec3d axis = displacement.multiply(1.0 / length);
        Vec3d side = FxDraw.perp(axis);
        Vec3d end = start.add(displacement);
        int detail = Math.max(0, RenderQuality.current().ordinal() - lod + 1);
        int core = ClientUtil.mix(color, 0xFFFFFF, 0.75f);
        float fade = (1f - progress) * (1f - progress);
        double contraction = Math.max(0, 1 - progress * 2.2);
        double expansion = 1 - fade;

        fold(vertices, matrices, start, axis.add(side.multiply(0.35)), camera,
            size * (0.22 + 0.78 * contraction), -0.8 + progress, color, core, fade * 0.84f, detail);
        fold(vertices, matrices, end, axis.subtract(side.multiply(0.35)), camera,
            size * (0.30 + expansion), 0.8 - progress, color, core, fade, detail);

        float wake = Math.max(0f, 1f - progress * 2.5f);
        if (detail == 0 || wake <= 0) return;
        double cameraAlong = MathHelper.clamp(camera.subtract(start).dotProduct(axis), 0, length);
        if (camera.squaredDistanceTo(start.add(axis.multiply(cameraAlong))) < 1.0) return;

        int count = detail * 2;
        double spacing = length / (count + 1);
        double streakLength = Math.min(1.6, spacing * 0.55);
        for (int i = 0; i < count; i++) {
            double lateral = (i % 2 == 0 ? -1 : 1) * size * (0.16 + progress);
            Vec3d from = start.add(axis.multiply(spacing * (i + 1) - streakLength * 0.5))
                .add(side.multiply(lateral));
            FxDraw.beam(vertices, matrices, from, axis, streakLength, 0.025, 0.006,
                ClientUtil.argb(core, wake * 0.36f), ClientUtil.argb(color, 0f));
        }
    }

    private static void fold(VertexConsumer vertices, Matrix4f matrices, Vec3d center, Vec3d normal,
                             Vec3d camera, double radius, double roll, int color, int core, float fade, int detail) {
        float opacity = fade * (float) MathHelper.clamp((camera.distanceTo(center) - 0.45) / 0.75, 0, 1);
        if (opacity <= 0) return;
        int edge = ClientUtil.argb(color, 0f);
        FxDraw.slash(vertices, matrices, center, normal, radius, radius * 0.22, roll, 1,
            edge, ClientUtil.argb(core, opacity));
        if (detail > 0) {
            FxDraw.slash(vertices, matrices, center, normal, radius * 0.78, radius * 0.11, roll + Math.PI, 1,
                edge, ClientUtil.argb(color, opacity * 0.65f));
        }
    }
}
