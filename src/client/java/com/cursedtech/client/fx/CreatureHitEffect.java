package com.cursedtech.client.fx;

import com.cursedtech.client.ClientUtil;
import com.cursedtech.client.render.RenderQuality;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

/** Short, directional crescents at a creature's confirmed melee contact. */
final class CreatureHitEffect {
    private CreatureHitEffect() {}

    static void draw(VertexConsumer vertices, Matrix4f matrices, Vec3d point, Vec3d direction,
                     float size, int color, float progress, Vec3d camera, int lod) {
        if (size <= 0 || progress >= 1 || direction.lengthSquared() < 1.0E-6) return;
        Vec3d axis = direction.normalize();
        Vec3d side = FxDraw.perp(axis);
        float fade = (1 - progress) * (1 - progress);
        double radius = size * (.48 + .52 * (1 - fade));
        if (camera.squaredDistanceTo(point) < 0.64) fade *= .45f;
        Vec3d center = point.subtract(axis.multiply(progress * size * .18));
        Vec3d normal = axis.add(side.multiply(.65));
        int edge = ClientUtil.argb(color, 0);
        int core = ClientUtil.argb(ClientUtil.mix(color, 0xFFFFFF, .65f), fade * .84f);
        FxDraw.slash(vertices, matrices, center, normal, radius, radius * .23, .35 + progress, 1, edge, core);
        if (lod < 3 && RenderQuality.current() != RenderQuality.LOW) {
            FxDraw.slash(vertices, matrices, center.add(side.multiply(radius * .22)), normal, radius * .77,
                radius * .11, .6 + progress, 1, edge, ClientUtil.argb(color, fade * .63f));
        }
    }
}
