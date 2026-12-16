package com.cursedtech.vfx;

import com.cursedtech.Fx;
import com.cursedtech.Tech;
import com.cursedtech.vfx.TechniqueTimeline.Phase;
import com.cursedtech.vfx.TechniqueTimeline.Plan;
import com.cursedtech.vfx.TechniqueTimeline.Route;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;

/** Bounded semantic accents for accepted casts. Gameplay radius and timing never come from the overlay. */
public final class TechniqueVisuals {
    public static int prepare(ServerPlayerEntity player, String ability, int duration) {
        var plan = TechniqueTimeline.plan(ability);
        if (plan == null || plan.route(Phase.PREPARATION) != Route.OVERLAY) return 0;
        int id = Fx.newId();
        stage(player.getServerWorld(), plan, Phase.PREPARATION, hand(player), Tech.look(player), .85f, duration, id);
        return id;
    }

    public static void charge(ServerPlayerEntity p, String ability, int id, int elapsed, int max, boolean maximum) {
        if (!TechniqueTimeline.chargePulse(elapsed, max)) return;
        var plan = TechniqueTimeline.plan(ability);
        if (plan == null || plan.route(Phase.CHARGE) != Route.OVERLAY) return;
        float scale = (.79f + .53f * elapsed / max) * (maximum ? 1.24f : 1);
        stage(p.getServerWorld(), plan, Phase.CHARGE, hand(p), Tech.look(p), scale, 7, id);
    }

    public static void release(ServerPlayerEntity p, String ability, boolean maximum) {
        var plan = TechniqueTimeline.plan(ability);
        if (plan == null || plan.route(Phase.RELEASE) != Route.OVERLAY) return;
        int duration = plan.route(Phase.TRACE) == Route.OVERLAY ? 11 : 6;
        stage(p.getServerWorld(), plan, Phase.RELEASE, hand(p), Tech.look(p), maximum ? 1.37f : 1, duration, 0);
    }

    /** Call only after the actual selected shikigami materializes, not when browsing the wheel. */
    public static void releaseShadow(ServerPlayerEntity p, String kind) {
        release(p, "ten_shadows:" + kind, false);
    }

    public static void contact(ServerWorld world, String ability, Vec3d spot, Vec3d dir, float scale) {
        var plan = TechniqueTimeline.plan(ability);
        if (plan != null && plan.route(Phase.CONTACT) == Route.OVERLAY)
            stage(world, plan, Phase.CONTACT, spot, dir, scale, 18, 0);
    }

    public static void dissipate(ServerWorld world, String ability, Vec3d spot, Vec3d dir, float scale) {
        var plan = TechniqueTimeline.plan(ability);
        if (plan != null && plan.route(Phase.DISSIPATION) == Route.OVERLAY)
            stage(world, plan, Phase.DISSIPATION, spot, dir, scale, 12, 0);
    }

    private static Vec3d hand(ServerPlayerEntity p) {
        return p.getEyePos().add(0, -.33, 0).add(Tech.look(p).multiply(.68));
    }

    private static void stage(ServerWorld world, Plan plan, Phase phase, Vec3d spot, Vec3d dir, float size, int ticks, int id) {
        Fx.send(world, Fx.TECHNIQUE_PHASE, spot, dir, TechniqueTimeline.tag(plan, phase),
            Math.clamp(size, .35f, 2.45f), Math.clamp(ticks, 1, 48), id);
    }
    private TechniqueVisuals() {}
}
