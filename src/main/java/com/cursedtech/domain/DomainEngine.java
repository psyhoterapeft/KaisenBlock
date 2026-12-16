package com.cursedtech.domain;

import com.cursedtech.Fx;
import com.cursedtech.Tech;
import com.cursedtech.entity.CursedSpiritEntity;
import com.cursedtech.vfx.DomainClashVisual;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;
import java.util.*;

/** Collision and sure-hit arbitration; DomainManager retains barrier ownership and cleanup. */
public final class DomainEngine {
    private DomainEngine() {}

    public static boolean overlap(Vec3d a, double ar, Vec3d b, double br) {
        double sum = ar + br;
        return a.squaredDistanceTo(b) < sum * sum;
    }

    static boolean clash(DomainManager.Domain a, DomainManager.Domain b) {
        return a != b && a.effects && b.effects && a.world == b.world && a.isActive() && b.isActive()
            && a.ownerValid() && b.ownerValid()
            && overlap(a.center, a.radius(), b.center, b.radius());
    }

    /** Simple Domain is a local sure-hit countermeasure, never a barrier bypass. */
    public static boolean counteredBySimpleDomain(LivingEntity e) {
        return e instanceof net.minecraft.server.network.ServerPlayerEntity player
            && com.cursedtech.combat.CombatActions.simpleDomainProtects(player);
    }

    enum SureHit { EXCLUDED, CONTESTED, COUNTERED, APPLIES }

    public static boolean sureHitApplies(DomainManager.Domain d, LivingEntity e) {
        return sureHit(d, e) == SureHit.APPLIES;
    }

    public static boolean sureHitCandidate(DomainManager.Domain d, LivingEntity e) {
        SureHit hit = sureHit(d, e);
        return hit == SureHit.APPLIES || hit == SureHit.COUNTERED;
    }

    /** Clash takes precedence over Simple Domain: an already cancelled hit produces no countermeasure feedback. */
    static SureHit sureHit(DomainManager.Domain d, LivingEntity e) {
        if (!d.type.form.sureHit || !d.ownerValid()) return SureHit.EXCLUDED;
        if (d.type == DomainManager.Type.COFFIN && (!CoffinRules.armed(d.age) || e instanceof CursedSpiritEntity))
            return SureHit.EXCLUDED;
        if (!d.contains(e) || !d.isActive() || e == d.ownerRef || DomainManager.exempt(e)
            || Tech.isAlly(d.ownerRef, e)) return SureHit.EXCLUDED;
        for (DomainManager.Domain other : DomainManager.active()) {
            if (other != d && clash(d, other) && other.contains(e)) return SureHit.CONTESTED;
        }
        return counteredBySimpleDomain(e) ? SureHit.COUNTERED : SureHit.APPLIES;
    }

    /** Simultaneous pressure prevents list order from deciding the winner. */
    static void resolveClashes(List<DomainManager.Domain> domains) {
        Map<DomainManager.Domain, Float> pressure = new LinkedHashMap<>();
        for (int i = 0; i < domains.size(); i++) {
            DomainManager.Domain a = domains.get(i);
            for (int j = i + 1; j < domains.size(); j++) {
                DomainManager.Domain b = domains.get(j);
                if (!clash(a, b)) continue;
                Vec3d axis = b.center.subtract(a.center);
                double distance = axis.length();
                double overlap = DomainClashRules.overlapFraction(a.radius(), b.radius(), distance);
                float af = a.type.hasBarrier ? a.hpFraction() : 1f;
                float bf = b.type.hasBarrier ? b.hpFraction() : 1f;
                // An unfinished field can contest a hit on its floor, not erode a shell like Shrine.
                // Brief Void contests sure-hit, but cannot take a full ten-tick pressure step in four ticks.
                float damageA = !b.type.form.sureHit || b.brief ? 0 : DomainClashRules.barrierPressure(
                    b.type.hasBarrier, a.type.hasBarrier,
                    DomainBalance.clashPressure(a.type.key,b.type.key,bf), overlap);
                float damageB = !a.type.form.sureHit || a.brief ? 0 : DomainClashRules.barrierPressure(
                    a.type.hasBarrier, b.type.hasBarrier,
                    DomainBalance.clashPressure(b.type.key,a.type.key,af), overlap);
                if (damageA > 0) pressure.merge(a, a.maxHp * damageA, Float::sum);
                if (damageB > 0) pressure.merge(b, b.maxHp * damageB, Float::sum);
                Vec3d normal = distance > 1.0E-6 ? axis.multiply(1 / distance) : new Vec3d(0, 1, 0);
                var seam = DomainClashVisual.seam(a.radius(), b.radius(), distance);
                Vec3d center = a.center.add(normal.multiply(seam.offset()));
                Fx.send(a.world, Fx.DOMAIN_CLASH, center, normal,
                    DomainClashVisual.packColors(a.type.color, b.type.color), (float) seam.radius(), 16, 0);
                Fx.shake(a.world, a.center.add(axis.multiply(.5)), .45f, 7, 24);
            }
        }
        Set<ServerWorld> worlds = new HashSet<>();
        for (var entry : pressure.entrySet()) {
            DomainManager.Domain d = entry.getKey();
            d.hp -= Math.min(d.maxHp * DomainBalance.CLASH_STEP_MAX_LOSS, entry.getValue());
            worlds.add(d.world);
        }
        for (DomainManager.Domain d : pressure.keySet()) if (d.hp <= 0) DomainManager.close(d, true);
        worlds.forEach(DomainManager::syncWorld);
    }

    /** First crossing, including projectiles tunnelling through both sides in one tick. */
    public static double crossing(Vec3d from, Vec3d to, Vec3d center, double radius) {
        Vec3d delta = to.subtract(from), offset = from.subtract(center);
        double a = delta.lengthSquared();
        if (a < 1e-12) return Double.POSITIVE_INFINITY;
        double b = offset.dotProduct(delta), c = offset.lengthSquared() - radius * radius;
        double disc = b * b - a * c;
        if (disc <= 1e-12) return Double.POSITIVE_INFINITY;
        double root = Math.sqrt(disc);
        double first = (-b - root) / a, second = (-b + root) / a;
        if (first >= 0 && first <= 1) return first;
        if (second >= 0 && second <= 1) return second;
        return Double.POSITIVE_INFINITY;
    }

    public static boolean separates(Entity a, Entity b) {
        if (a == null || b == null || a.getWorld() != b.getWorld() || DomainManager.exempt(a)) return false;
        for (DomainManager.Domain d : DomainManager.active()) {
            if (d.type.hasBarrier && d.world == a.getWorld()
                && DomainBarrierRules.blocksSegment(true, crossing(a.getPos(), b.getPos(), d.center, d.radius()))) return true;
        }
        return false;
    }
}
