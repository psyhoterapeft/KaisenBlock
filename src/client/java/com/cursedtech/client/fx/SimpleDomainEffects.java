package com.cursedtech.client.fx;

import com.cursedtech.client.render.SimpleDomainRenderEngine;
import com.cursedtech.combat.CombatActions;
import com.cursedtech.net.FxPayload;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Separate from terrain-hiding domain effects and from expendable combat particles. */
final class SimpleDomainEffects {
    private static final int RIPPLE_TICKS = 9;
    private static final int MAX_VISIBLE = 12;
    private static final Map<Integer, Shell> SHELLS = new HashMap<>();
    private static final List<Shell> VISIBLE = new ArrayList<>();

    private SimpleDomainEffects() {}

    private static final class Shell {
        final Vec3d center;
        final float radius;
        int age;
        int rippleAge = RIPPLE_TICKS;

        Shell(Vec3d center, float radius, int age) {
            this.center = center;
            this.radius = radius;
            this.age = age;
        }
    }

    static void update(FxPayload packet) {
        if (packet.id() == 0) return;
        if (packet.duration() == 0) {
            SHELLS.remove(packet.id());
            return;
        }
        if (packet.duration() < 0 || packet.duration() > CombatActions.SIMPLE_DOMAIN_TICKS
            || !Float.isFinite(packet.scale()) || packet.scale() <= 0 || packet.scale() > 4f
            || !Double.isFinite(packet.x()) || !Double.isFinite(packet.y()) || !Double.isFinite(packet.z())) return;
        Vec3d center = new Vec3d(packet.x(), packet.y(), packet.z());
        int age = CombatActions.SIMPLE_DOMAIN_TICKS - packet.duration();
        Shell old = SHELLS.get(packet.id());
        if (old != null && old.center.equals(center) && old.radius == packet.scale()) {
            old.age = age;
        } else {
            SHELLS.put(packet.id(), new Shell(center, packet.scale(), age));
        }
    }

    static void ripple(int ownerId) {
        Shell shell = SHELLS.get(ownerId);
        if (shell != null) shell.rippleAge = 0;
    }

    static boolean isEmpty() { return SHELLS.isEmpty(); }

    static void clear() {
        SHELLS.clear();
        VISIBLE.clear();
    }

    static void tick() {
        var shells = SHELLS.values().iterator();
        while (shells.hasNext()) {
            Shell shell = shells.next();
            if (++shell.age >= CombatActions.SIMPLE_DOMAIN_TICKS) shells.remove();
            else if (shell.rippleAge < RIPPLE_TICKS) shell.rippleAge++;
        }
    }

    static void render(VertexConsumerProvider buffers, Matrix4f matrices, float delta, Vec3d camera, Frustum frustum) {
        for (Shell shell : SHELLS.values()) {
            double distance = shell.center.squaredDistanceTo(camera);
            if (distance > 80 * 80) continue;
            double width = shell.radius * 2 + .15;
            if (distance > 8 * 8 && frustum != null && !frustum.isVisible(Box.of(shell.center, width, width, width))) continue;
            VISIBLE.add(shell);
        }
        if (VISIBLE.size() > MAX_VISIBLE) VISIBLE.sort(Comparator.comparingDouble(shell -> shell.center.squaredDistanceTo(camera)));
        for (int i = 0; i < Math.min(MAX_VISIBLE, VISIBLE.size()); i++) {
            Shell shell = VISIBLE.get(i);
            float age = shell.age + delta;
            float opening = smooth(age / 5f);
            float closing = smooth((CombatActions.SIMPLE_DOMAIN_TICKS - age) / 6f);
            float ripple = Math.min(1f, (shell.rippleAge + delta) / RIPPLE_TICKS);
            Vec3d center = shell.center.subtract(camera);
            double radius = shell.radius * (.28 + .72 * opening);
            SimpleDomainRenderEngine.draw(buffers, matrices, center, radius, age / CombatActions.SIMPLE_DOMAIN_TICKS,
                ripple, opening * closing, center.lengthSquared());
        }
        VISIBLE.clear();
    }

    private static float smooth(float value) {
        float t = MathHelper.clamp(value, 0f, 1f);
        return t * t * (3f - 2f * t);
    }
}
