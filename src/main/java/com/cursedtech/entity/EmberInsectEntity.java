package com.cursedtech.entity;

import com.cursedtech.Fx;
import com.cursedtech.Tech;
import com.cursedtech.combat.CombatSystem;
import com.cursedtech.domain.DomainEngine;
import com.cursedtech.domain.DomainManager;
import com.cursedtech.registry.ModEntities;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/** Three short-lived, interceptable embers. Hover first, then commit to one straight line. */
public final class EmberInsectEntity extends ProjectileEntity {
    private static final TrackedData<Byte> LANE =
        DataTracker.registerData(EmberInsectEntity.class, TrackedDataHandlerRegistry.BYTE);
    private static final int LIFETIME = 48;
    private LivingEntity target;
    private Vec3d origin, wing;

    public EmberInsectEntity(EntityType<? extends EmberInsectEntity> type, World world) {
        super(type, world);
        setNoGravity(true);
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        builder.add(LANE, (byte)0);
    }

    static boolean spawn(ServerWorld world, JogoEntity owner, LivingEntity target, int lane) {
        Vec3d forward = target.getPos().subtract(owner.getPos()).multiply(1,0,1).normalize();
        if (forward.lengthSquared() < .01) forward = Vec3d.fromPolar(0,owner.getYaw());
        var insect = new EmberInsectEntity(ModEntities.EMBER_INSECT, world);
        insect.setOwner(owner);
        insect.target = target;
        insect.dataTracker.set(LANE, (byte)lane);
        insect.origin = owner.getEyePos().add(forward.multiply(.58));
        insect.wing = new Vec3d(-forward.z*lane*1.35, lane == 0 ? .8 : .17, forward.x*lane*1.35);
        insect.setPosition(insect.origin.add(insect.wing.multiply(.24)));
        if (DomainManager.blockProjectile(world, owner.getEyePos(), insect.getPos(), owner, 0)
            || !world.isSpaceEmpty(insect, insect.getBoundingBox())) return false;
        return world.spawnEntity(insect);
    }

    public int lane() { return dataTracker.get(LANE); }
    private int release() { return 12 + (lane()+1)*3; }

    @Override public boolean shouldSave() { return false; }
    @Override public boolean canUsePortals(boolean allowVehicles) { return false; }
    @Override public boolean canHit() { return isAlive(); }
    @Override public float getTargetingMargin() { return .13f; }

    @Override
    public boolean damage(DamageSource source, float amount) {
        Entity attacker = source.getAttacker();
        if (!(getWorld() instanceof ServerWorld world) || !isAlive() || !(amount > 0) || attacker == null
            || attacker == getOwner() || attacker.getWorld() != world || DomainEngine.separates(attacker, this)) return false;
        Tech.particle(world, ParticleTypes.SMOKE, getPos(), 5, .15, .02);
        Tech.sound(world, getPos(), SoundEvents.ENTITY_BEE_HURT, .65f, 1.6f);
        discard(); // Swatted embers never burst.
        return true;
    }

    @Override
    public void tick() {
        super.tick();
        if (!(getWorld() instanceof ServerWorld world)) {
            if (getVelocity().lengthSquared() > .1) setPosition(getPos().add(getVelocity()));
            return;
        }
        if (age >= LIFETIME || !(getOwner() instanceof JogoEntity owner) || !Tech.alive(owner)
            || owner.getWorld() != world) {
            discard();
            return;
        }
        if (age <= release()) {
            if (!Tech.alive(target) || target.getWorld() != world || target.isSpectator()
                || DomainEngine.separates(owner, target)) {
                discard();
                return;
            }
            if (age < release()) {
                double formation = Math.min(1, .24 + age*.17);
                Vec3d next = origin.add(wing.multiply(formation)).add(0, .11*Math.sin(age*.7 + lane()), 0);
                if (DomainManager.blockProjectile(world, getPos(), next, owner, 0)
                    || !world.isSpaceEmpty(this, getBoundingBox().offset(next.subtract(getPos())))) {
                    discard();
                    return;
                }
                setPosition(next);
                return;
            }
            Vec3d line = target.getBoundingBox().getCenter().subtract(getPos());
            if (line.lengthSquared() < 1.e-6) line = Vec3d.fromPolar(0,owner.getYaw());
            setVelocity(line.normalize().multiply(1.33));
            velocityDirty = true;
            target = null;
            Tech.sound(world, getPos(), SoundEvents.ENTITY_BEE_STING, .62f, 1.6f);
        }
        HitResult hit = ProjectileUtil.getCollision(this, e -> e instanceof LivingEntity
            && e != owner && !(e instanceof CursedSpiritEntity) && !e.isSpectator() && e.isAlive() && !Tech.isAlly(owner,e));
        Vec3d end = hit.getType() == HitResult.Type.MISS ? getPos().add(getVelocity()) : hit.getPos();
        if (DomainManager.blockProjectile(world, getPos(), end, owner, 0)) {
            discard();
            return;
        }
        setPosition(end);
        if (hit.getType() == HitResult.Type.MISS) return;
        // A visible pop is not a vanilla explosion: one defended projectile hit, never a second damage pass.
        if (hit instanceof EntityHitResult contact && contact.getEntity() instanceof LivingEntity victim
            && !DomainManager.blockProjectile(world, end, victim.getBoundingBox().getCenter(), owner, 0)) {
            var result = CombatSystem.hit(victim, this, getDamageSources().mobProjectile(this, owner),
                4f * owner.fireMultiplier(victim.getPos()), CombatSystem.Kind.PROJECTILE, true);
            if (result.applied() && victim.isAlive()) victim.setOnFireFor(2f);
        }
        Tech.particle(world, ParticleTypes.EXPLOSION, end, 1, .02, 0);
        Fx.send(world, Fx.RING, end, 0xFF9428, 1.25f, 6);
        Tech.sound(world, end, SoundEvents.ENTITY_GENERIC_EXPLODE, .55f, 1.65f);
        discard();
    }
}
