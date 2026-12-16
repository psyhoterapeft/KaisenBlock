package com.cursedtech.client.fx;

import com.cursedtech.Fx;
import com.cursedtech.net.FxPayload;
import com.cursedtech.vfx.ImpactWarnings;
import com.cursedtech.vfx.VfxEngine;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

/** Server-reserved markers. A fixed rim shows reach, the inner fuse meets it on impact. */
final class DangerZones {
    private static final DangerZones[] ACTIVE = new DangerZones[VfxEngine.MAX_WARNINGS];
    private static int size;
    private final Vec3d center;
    private final float radius;
    private final int id, duration, type;
    private int age;

    private DangerZones(FxPayload p) {
        center = new Vec3d(p.x(), p.y(), p.z());
        radius = p.scale();
        duration = p.duration();
        id = p.id();
        type = p.type();
        age = Math.clamp((int)p.dx(), 0, duration);
    }

    static boolean isEmpty() { return size == 0; }
    static void clear() { while (size > 0) ACTIVE[--size] = null; }

    static void remove(int id) {
        for (int i=0; i<size; i++) {
            if (ACTIVE[i].id != id) continue;
            ACTIVE[i] = ACTIVE[--size];
            ACTIVE[size] = null;
            return;
        }
    }

    static void receive(FxPayload p) {
        if (p.id() == 0 || !Float.isFinite(p.dx()) || p.dx() < 0 || p.dx() > p.duration()
            || !ImpactWarnings.valid(p.type(), p.x(), p.y(), p.z(), p.scale(), p.duration())) return;
        remove(p.id());
        if (size < ACTIVE.length) ACTIVE[size++] = new DangerZones(p);
    }

    static void tick() {
        // The server cancels orphaned casts. Advancing local time can only finish the fuse.
        // World change and disconnect both clear the entire array in FxManager.
        for (int i = 0; i < size; i++) {
            var zone = ACTIVE[i];
            if (zone.age < zone.duration) zone.age++;
        }
    }

    static void collectLights(com.cursedtech.client.render.WorldLightRenderer.Collector collector, float td) {
        for (int i = 0; i < size; i++) {
            var z = ACTIVE[i];
            if (z.type == Fx.METEOR_WARNING) {
                collector.effect(z.type, z.center, Vec3d.ZERO, 0xFF6300, z.radius, Math.min(1f, (z.age + td) / z.duration));
            }
        }
    }

    static void render(VertexConsumerProvider.Immediate buffers, Matrix4f m, float delta, Vec3d camera) {
        if (size==0) return;
        for (int i=0; i<size; i++) {
            var zone = ACTIVE[i];
            if (zone.center.squaredDistanceTo(camera)>96*96) continue;
            var v = buffers.getBuffer(FxLayers.SHADE);
            var center = zone.center.subtract(camera);
            double r = zone.radius;
            double progress = Math.min(1, (zone.age + delta) / zone.duration);
            WarningRing.draw(v, m, center, r, progress, zone.type == Fx.METEOR_WARNING);
            if (zone.type == Fx.METEOR_WARNING) JogoSky.render(buffers, m, center, r, progress);
        }
        buffers.draw(FxLayers.SHADE);
    }
}
