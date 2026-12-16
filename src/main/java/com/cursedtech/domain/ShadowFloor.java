package com.cursedtech.domain;

import com.cursedtech.Fx;
import com.cursedtech.Scheduler;
import com.cursedtech.Tech;
import com.cursedtech.ability.MegumiTechniques;
import com.cursedtech.entity.DivineDogEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;

import java.util.List;

/** A floor-bound field. A shadow projection is not a barrier, teleport exemption or sure-hit. */
public final class ShadowFloor {
    public static final int ECHO_PHASE = 4;
    private static final int ECHO_WINDUP = 8;
    private static final double STEP_RANGE = 7;

    private ShadowFloor() {}

    /** Centre of the projected pool is in world space; NaN means uncovered. Shared by server and client. */
    public static double surface(World world, Vec3d center, double x, double z, Entity viewer) {
        BlockPos start = BlockPos.ofFloored(center);
        BlockPos tile = BlockPos.ofFloored(x, center.y - .04, z);
        if (!world.isRegionLoaded(Math.min(start.getX(), tile.getX()), tile.getY(), Math.min(start.getZ(), tile.getZ()),
                Math.max(start.getX(), tile.getX()), start.getY(), Math.max(start.getZ(), tile.getZ()))) return Double.NaN;
        var shape = world.getBlockState(tile).getCollisionShape(world, tile);
        if (shape.isEmpty()) return Double.NaN;
        // For Y the voxel shape cycles its two sample coordinates as Z then X.
        double height = tile.getY() + shape.getEndingCoord(Direction.Axis.Y, z - tile.getZ(), x - tile.getX());
        if (!Double.isFinite(height) || Math.abs(height - center.y) > .6) return Double.NaN;
        double plane = Math.max(center.y, height) + .25;
        var hit = world.raycast(new RaycastContext(new Vec3d(center.x, plane, center.z), new Vec3d(x, plane, z),
            RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, viewer));
        return hit.getType() == HitResult.Type.MISS ? height : Double.NaN;
    }

    static boolean covers(DomainManager.Domain d, Entity entity) {
        if (Math.abs(entity.getY() - d.center.y) > .75) return false;
        double height = surface(d.world, d.center, entity.getX(), entity.getZ(), entity);
        return Math.abs(height - entity.getY()) <= .15;
    }

    private static DomainManager.Domain field(LivingEntity owner) {
        for (var d : DomainManager.active()) {
            if (d.type == DomainManager.Type.GARDEN && d.effects && d.ownerRef == owner) return d;
        }
        return null;
    }

    public static boolean coversTarget(LivingEntity owner, LivingEntity target) {
        var d = field(owner);
        return d != null && d.contains(target);
    }

    private static Vec3d landing(DomainManager.Domain d, Entity actor, Vec3d point) {
        if (point.squaredDistanceTo(d.center) > d.radius() * d.radius()) return null;
        double y = surface(d.world, d.center, point.x, point.z, d.ownerRef);
        if (!Double.isFinite(y)) return null;
        var feet = new Vec3d(point.x, y, point.z);
        var box = actor.getBoundingBox().offset(feet.subtract(actor.getPos()));
        return d.world.getWorldBorder().contains(box) && DomainManager.canMoveTo(d.ownerRef, feet)
            && d.world.isSpaceEmpty(actor, box) && !d.world.containsFluid(box) ? feet : null;
    }

    /** Check the destination as well as the victim: two sides of a wall need not share shadow. */
    public static Vec3d lungeAt(LivingEntity owner, DivineDogEntity dog, Vec3d point) {
        var d = field(owner);
        if (d == null || d.world != dog.getWorld()) return null;
        return landing(d, dog, point);
    }

    /** Two pairs rise in offset quadrants; the second flanks a visible threat if space permits. */
    public static Vec3d summonAt(ServerPlayerEntity owner, DivineDogEntity dog, int slot,
                                 LivingEntity threat, List<DivineDogEntity> prior) {
        var d = field(owner);
        if (d == null || !d.contains(owner)) return null;
        boolean flank = slot >= 2 && threat != null && d.contains(threat) && !DomainEngine.separates(owner, threat);
        for (int i = 0; i < 6; i++) {
            Vec3d anchor = flank && i < 2 ? threat.getPos() : owner.getPos();
            float angle = owner.getYaw() + 45 + slot * 90 + i * 31;
            var dest = landing(d, dog, anchor.add(Vec3d.fromPolar(0, angle).multiply(i < 4 ? 2.4 : 1.25)));
            if (dest == null) continue;
            var box = dog.getBoundingBox().offset(dest.subtract(dog.getPos()));
            if (prior.stream().noneMatch(other -> other.getBoundingBox().intersects(box))) return dest;
        }
        return null;
    }

    /** Part of an already accepted Shadow Dive; no new action, cooldown or energy transaction. */
    public static void step(ServerPlayerEntity owner) {
        var d = field(owner);
        if (d == null || !d.contains(owner) || owner.hasVehicle() || DomainManager.movementLocked(owner)) return;
        Vec3d from = owner.getPos();
        Vec3d heading = Vec3d.fromPolar(0, owner.getYaw());
        Vec3d dest = null;
        // Sweep every half block so an otherwise valid end point cannot skip a gap or wall.
        for (double distance = .5; distance <= STEP_RANGE; distance += .5) {
            Vec3d next = landing(d, owner, from.add(heading.multiply(distance)));
            if (next == null) break;
            dest = next;
        }
        if (dest == null || from.squaredDistanceTo(dest) < 1) return;
        owner.requestTeleport(dest.x, dest.y, dest.z);
        if (owner.squaredDistanceTo(dest) > .01) return;
        owner.fallDistance = 0;
        echo(d, from, owner.getYaw());
    }

    /** Cosmetic body double. No cloned player entity, AI, equipment, drops or duplicate life cycle. */
    private static void echo(DomainManager.Domain d, Vec3d position, float yaw) {
        Fx.send(d.world, Fx.SHADOW_FLOW, position, new Vec3d(ECHO_PHASE, d.ownerRef.getId(), yaw),
            MegumiTechniques.SHADOW, 1.3f, 16, 0);
    }

    /** A recent melee contact creates one dodgeable follow-up, not passive damage to everyone inside. */
    private static void mirrorStrike(DomainManager.Domain d, LivingEntity owner) {
        var target = owner.getAttacking();
        if (target == null || owner.age - owner.getLastAttackTime() > 40 || !d.contains(target)
                || Tech.isAlly(owner, target) || DomainEngine.separates(owner, target)) return;
        float yaw = target.getYaw();
        Vec3d origin = landing(d, owner, target.getPos().subtract(Vec3d.fromPolar(0, yaw).multiply(1.45)));
        if (origin == null) return;
        echo(d, origin, yaw);
        Scheduler.later(ECHO_WINDUP, () -> {
            if (!d.isActive() || !d.contains(owner) || !d.contains(target)
                    || target.squaredDistanceTo(origin) > 2.25 * 2.25 || !owner.canSee(target)
                    || !Double.isFinite(surface(d.world, d.center, origin.x, origin.z, owner))
                    || DomainManager.blockProjectile(d.world, origin, target.getPos(), owner, 0)) return;
            if (Tech.hurtSustained(target, owner, 4))
                Fx.shadow(d.world, target.getPos(), MegumiTechniques.SHADOW, 1.1f, 8, 2);
        });
    }

    static void empower(DomainManager.Domain d, LivingEntity owner) {
        if (d.age % 5 != 0) return;
        if (d.contains(owner)) {
            owner.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 7, 1, false, false, false));
            owner.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 7, 0, false, false, false));
            if (d.age % 50 == 0) mirrorStrike(d, owner);
        }
        for (var dog : d.gardenDogs) {
            if (d.contains(dog)) dog.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 7, 0, false, false, false));
        }
    }
}
