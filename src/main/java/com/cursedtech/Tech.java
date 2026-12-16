package com.cursedtech;

import com.cursedtech.entity.RikaEntity;
import com.cursedtech.entity.ShadowSpiritEntity;
import com.cursedtech.combat.CombatSystem;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.passive.TameableEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameRules;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import org.joml.Vector3f;

import java.util.List;

/** Shared helpers for techniques. */
public final class Tech {
    private Tech() {}

    public static boolean griefing(World world) {
        return world.getGameRules().getBoolean(GameRules.DO_MOB_GRIEFING);
    }

    public static Vec3d look(Entity e) {
        return e.getRotationVec(1.0f);
    }

    public static BlockHitResult rayBlock(Entity e, double range) {
        Vec3d start = e.getEyePos();
        Vec3d end = start.add(look(e).multiply(range));
        return e.getWorld().raycast(new RaycastContext(start, end, RaycastContext.ShapeType.COLLIDER,
            RaycastContext.FluidHandling.NONE, e));
    }

    /** Point the entity is looking at (block or air), max range. */
    public static Vec3d aimPoint(Entity e, double range) {
        LivingEntity target = e instanceof PlayerEntity p ? rayEntity(p, range) : null;
        if (target != null) return target.getPos().add(0, target.getHeight() * 0.5, 0);
        BlockHitResult hit = rayBlock(e, range);
        if (hit.getType() != HitResult.Type.MISS) return hit.getPos();
        return e.getEyePos().add(look(e).multiply(range));
    }

    public static LivingEntity rayEntity(PlayerEntity p, double range) {
        Vec3d start = p.getEyePos();
        Vec3d dir = look(p);
        Vec3d end = start.add(dir.multiply(range));
        BlockHitResult bh = rayBlock(p, range);
        double max = range * range;
        if (bh.getType() != HitResult.Type.MISS) {
            end = bh.getPos();
            max = end.squaredDistanceTo(start);
        }
        Box box = p.getBoundingBox().stretch(dir.multiply(range)).expand(1.0);
        EntityHitResult eh = ProjectileUtil.raycast(p, start, end, box,
            e -> e instanceof LivingEntity && e.isAlive() && !e.isSpectator() && e != p && !isAlly(p, e), max);
        if (eh != null && eh.getEntity() instanceof LivingEntity le) return le;
        return null;
    }

    /** Ray target, or the closest enemy in a forgiving cone in front of the player. */
    public static LivingEntity meleeTarget(PlayerEntity p, double range) {
        LivingEntity t = rayEntity(p, range);
        if (t != null) return t;
        Vec3d eye = p.getEyePos();
        Vec3d dir = look(p);
        LivingEntity best = null;
        double bestScore = Double.MAX_VALUE;
        for (LivingEntity e : around(p.getWorld(), eye, range, p)) {
            Vec3d to = e.getPos().add(0, e.getHeight() * 0.5, 0).subtract(eye);
            double dist = to.length();
            if (dist < 0.01 || !p.canSee(e)) continue;
            double dot = to.multiply(1.0 / dist).dotProduct(dir);
            if (dot < 0.55) continue;
            double score = dist * (2.0 - dot);
            if (score < bestScore) {
                bestScore = score;
                best = e;
            }
        }
        return best;
    }

    public static boolean isAlly(Entity owner, Entity e) {
        if (owner == null || e == null) return false;
        if (e == owner) return true;
        if (e instanceof RikaEntity rika && rika.isBoundTo(owner)) return true;
        if (e instanceof ShadowSpiritEntity spirit && spirit.isBoundTo(owner)) return true;
        return e instanceof TameableEntity t && t.isTamed() && t.getOwner() == owner;
    }

    public static List<LivingEntity> around(World world, Vec3d c, double r, Entity exclude) {
        return world.getEntitiesByClass(LivingEntity.class, new Box(c.subtract(r, r, r), c.add(r, r, r)),
            e -> e.isAlive() && e != exclude && !e.isSpectator() && e.squaredDistanceTo(c) <= r * r && !isAlly(exclude, e)
                && (exclude == null || !com.cursedtech.domain.DomainEngine.separates(exclude, e)));
    }

    public static boolean hurt(LivingEntity target, Entity attacker, float amount) {
        return CombatSystem.hit(target, attacker, attacker.getDamageSources().indirectMagic(attacker, attacker),
            amount, CombatSystem.Kind.CURSED, true).applied();
    }
    public static boolean hurtSustained(LivingEntity target, Entity attacker, float amount) {
        return CombatSystem.hit(target, attacker, attacker.getDamageSources().indirectMagic(attacker, attacker),
            amount, CombatSystem.Kind.CURSED, false).applied();
    }
    public static boolean hurtDomain(LivingEntity target, Entity attacker, float amount, boolean sustained) {
        return CombatSystem.hit(target, attacker, attacker.getDamageSources().indirectMagic(attacker, attacker),
            amount, CombatSystem.Kind.DOMAIN, !sustained).applied();
    }
    public static boolean punch(LivingEntity target, PlayerEntity attacker, float amount) {
        return CombatSystem.hit(target, attacker, attacker.getDamageSources().playerAttack(attacker),
            amount, CombatSystem.Kind.PHYSICAL, true).applied();
    }

    public static void push(Entity e, Vec3d v) {
        e.addVelocity(v);
        e.velocityModified = true;
    }

    public static void knockFrom(Entity e, Vec3d from, double strength, double up) {
        Vec3d d = e.getPos().subtract(from);
        d = new Vec3d(d.x, 0, d.z);
        if (d.lengthSquared() < 1.0E-4) d = new Vec3d(0.01, 0, 0);
        push(e, d.normalize().multiply(strength).add(0, up, 0));
    }

    public static Vector3f rgb(int color) {
        return new Vector3f(((color >> 16) & 255) / 255f, ((color >> 8) & 255) / 255f, (color & 255) / 255f);
    }

    public static void dust(ServerWorld w, int color, float size, Vec3d p, int count, double spread) {
        int allowed = com.cursedtech.vfx.VfxEngine.particles(w, count);
        if (allowed > 0) w.spawnParticles(new DustParticleEffect(rgb(color), size), p.x, p.y, p.z, allowed, spread, spread, spread, 0.0);
    }

    public static void particle(ServerWorld w, ParticleEffect type, Vec3d p, int count, double spread, double speed) {
        int allowed = com.cursedtech.vfx.VfxEngine.particles(w, count);
        if (allowed > 0) w.spawnParticles(type, p.x, p.y, p.z, allowed, spread, spread, spread, speed);
    }

    /** Circle of particles in the horizontal plane. */
    public static void circle(ServerWorld w, ParticleEffect type, Vec3d c, double r, int points) {
        points = com.cursedtech.vfx.VfxEngine.particles(w, points);
        for (int i = 0; i < points; i++) {
            double a = Math.PI * 2 * i / points;
            w.spawnParticles(type, c.x + Math.cos(a) * r, c.y, c.z + Math.sin(a) * r, 1, 0, 0, 0, 0);
        }
    }

    public static void sound(World w, Vec3d p, SoundEvent s, float volume, float pitch) {
        w.playSound(null, p.x, p.y, p.z, s, SoundCategory.PLAYERS, volume, pitch);
    }

    public static void sound(World w, Vec3d p, RegistryEntry<SoundEvent> s, float volume, float pitch) {
        w.playSound(null, p.x, p.y, p.z, s.value(), SoundCategory.PLAYERS, volume, pitch);
    }

    /** Cuts blocks softer than maxHardness inside a sphere (respects mobGriefing). */
    public static int cutBlocks(World w, Vec3d c, double r, float maxHardness, boolean drop) {
        return w instanceof ServerWorld sw
            ? com.cursedtech.combat.DestructionEngine.sphere(sw,null,c,r,maxHardness,drop) : 0;
    }

    public static double distToSegment(Vec3d p, Vec3d a, Vec3d b) {
        Vec3d ab = b.subtract(a);
        double len2 = ab.lengthSquared();
        if (len2 < 1.0E-6) return p.distanceTo(a);
        double t = MathHelper.clamp(p.subtract(a).dotProduct(ab) / len2, 0.0, 1.0);
        return p.distanceTo(a.add(ab.multiply(t)));
    }

    public static boolean alive(Entity e) {
        return e != null && !e.isRemoved() && e.isAlive();
    }
}
