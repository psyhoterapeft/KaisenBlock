package com.cursedtech.client.fx;

import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

/** Local-only residue from visible Purple projectiles. Never retains entities, worlds or capabilities. */
final class PurpleWake {
    private static final int LIMIT = 24, TICKS = 9;
    private static final PurpleWake[] MARKS = new PurpleWake[LIMIT];
    private static int size;
    private int id, tick, age;
    private Vec3d center;
    private float scale;

    private PurpleWake() {}

    static void sample(int entityId, int entityTick, Vec3d pos, float scale) {
        if ((entityTick & 1) != 0 || size == LIMIT) return;
        for (int i = size - 1; i >= 0; i--) {
            var sample = MARKS[i];
            if (sample.id == entityId && sample.tick == entityTick) return;
        }
        var mark = MARKS[size];
        if (mark == null) MARKS[size] = mark = new PurpleWake();
        mark.id = entityId;
        mark.tick = entityTick;
        mark.center = pos;
        mark.scale = scale;
        mark.age = 0;
        size++;
    }

    static void clear() { size = 0; }
    static boolean isEmpty() { return size == 0; }

    static void tick() {
        for (int i = size - 1; i >= 0; i--) {
            var mark = MARKS[i];
            if (++mark.age < TICKS) continue;
            MARKS[i] = MARKS[--size];
            MARKS[size] = mark;
        }
    }

    static void draw(VertexConsumerProvider.Immediate buffers, Matrix4f m, Vec3d camera, float delta) {
        for (int i = 0; i < size; i++) {
            var mark = MARKS[i];
            if (mark.center.squaredDistanceTo(camera) > 40 * 40) continue;
            double t = (mark.age + delta) / TICKS;
            TechniqueAccents.burst(buffers.getBuffer(FxLayers.SHADE), m, mark.center.subtract(camera),
                Vec3d.ZERO, com.cursedtech.vfx.EffectProfile.PURPLE, mark.scale * (.6 + .5*t), .45 + .55*t, 3);
        }
        buffers.draw(FxLayers.SHADE);
    }
}
