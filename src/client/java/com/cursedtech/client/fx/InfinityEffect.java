package com.cursedtech.client.fx;

import com.cursedtech.client.ClientUtil;
import com.cursedtech.client.render.RenderQuality;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

/** A local ripple on the part of the shield that stopped the projectile. */
final class InfinityEffect {
    private InfinityEffect() {}

    static void draw(VertexConsumer vertices, Matrix4f matrices, Vec3d center, Vec3d normal,
                     float radius, int color, float progress, Vec3d camera, int lod) {
        if (radius <= 0 || progress >= 1 || normal.lengthSquared() < 1.0E-6) return;
        Vec3d axis = normal.normalize();
        float remaining = 1 - progress;
        float fade = remaining * remaining;
        if (camera.squaredDistanceTo(center) < radius * radius) fade *= 0.5f;
        double angle = 0.13 + 0.92 * (1 - remaining * remaining);
        int segments = Math.max(12, 36 / lod);
        int edge = ClientUtil.argb(color, 0);
        int core = ClientUtil.argb(ClientUtil.mix(color, 0xFFFFFF, .72f), fade * .84f);
        FxDraw.capRing(vertices, matrices, center, radius, axis, angle - .08, angle, edge, core, segments);
        FxDraw.capRing(vertices, matrices, center, radius, axis, angle, angle + .07, core, edge, segments);

        if (RenderQuality.current() == RenderQuality.LOW || lod > 1) return;
        double echo = angle * .64;
        int tint = ClientUtil.argb(color, fade * .4f);
        FxDraw.capRing(vertices, matrices, center, radius * 1.01, axis, echo - .035, echo, edge, tint, segments);
        FxDraw.capRing(vertices, matrices, center, radius * 1.01, axis, echo, echo + .035, tint, edge, segments);
    }
}
