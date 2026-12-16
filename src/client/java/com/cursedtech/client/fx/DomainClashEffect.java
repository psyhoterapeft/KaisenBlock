package com.cursedtech.client.fx;

import com.cursedtech.client.ClientUtil;
import com.cursedtech.client.render.RenderQuality;
import com.cursedtech.vfx.DomainClashVisual;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

/** Two colors meet at a bright seam on the intersection of the barriers. */
final class DomainClashEffect {
    private DomainClashEffect() {}

    static void draw(VertexConsumer vertices, Matrix4f matrices, Vec3d center, Vec3d direction,
                     float radius, int palette, float progress, int lod) {
        if (progress >= 1 || direction.lengthSquared() < 1.0E-6) return;
        Vec3d axis = direction.normalize();
        Vec3d u = FxDraw.perp(axis), v = axis.crossProduct(u);
        int first = DomainClashVisual.firstColor(palette);
        int second = DomainClashVisual.secondColor(palette);
        int core = ClientUtil.mix(ClientUtil.mix(first, second, .5f), 0xFFFFFF, .65f);
        boolean detailed = RenderQuality.current() != RenderQuality.LOW && lod < 3;
        int segments = Math.max(16, (detailed ? 72 : 36) / lod);
        double ringRadius = Math.max(.30, radius);
        double width = Math.min(ringRadius * .55, .18 + ringRadius * .035) * (1 + progress * .65);
        float fade = (1 - progress) * (1 - progress);
        Vec3d previous = u;
        for (int i = 1; i <= segments; i++) {
            double angle = 2 * Math.PI * i / segments;
            Vec3d current = u.multiply(Math.cos(angle)).add(v.multiply(Math.sin(angle)));
            float wave = detailed ? .68f + .32f * (float) Math.cos(3 * angle - progress * 13) : 1f;
            int seam = ClientUtil.argb(core, fade * wave);
            Vec3d seam0 = center.add(previous.multiply(ringRadius));
            Vec3d seam1 = center.add(current.multiply(ringRadius));
            Vec3d inner0 = center.add(previous.multiply(ringRadius - width));
            Vec3d inner1 = center.add(current.multiply(ringRadius - width));
            Vec3d outer0 = center.add(previous.multiply(ringRadius + width));
            Vec3d outer1 = center.add(current.multiply(ringRadius + width));
            FxDraw.quad(vertices, matrices, inner0, inner1, seam1, seam0, ClientUtil.argb(first, fade * .36f), seam, true);
            FxDraw.quad(vertices, matrices, seam0, seam1, outer1, outer0, seam, ClientUtil.argb(second, fade * .36f), true);
            previous = current;
        }
    }
}
