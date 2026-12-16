package com.cursedtech.entity;

import com.cursedtech.vfx.EffectProfile;
import com.cursedtech.vfx.TechniqueVisuals;

import com.cursedtech.Fx;
import com.cursedtech.Tech;
import com.cursedtech.combat.CombatSystem;
import com.cursedtech.combat.DestructionEngine;
import com.cursedtech.combat.TechniqueClashEngine;
import com.cursedtech.combat.TechniqueClashRules;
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
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** One entity for every flying technique; the renderer draws it by kind. */
public class TechniqueProjectileEntity extends ProjectileEntity implements com.cursedtech.combat.DeferredComboSource {
    private java.util.function.Consumer<LivingEntity> comboContact;
    @Override public void confirmedComboHit(LivingEntity target){
        var contact=comboContact;
        comboContact=null;
        if(contact!=null)contact.accept(target);
    }
    public static final int RED = 0;
    public static final int PURPLE = 1;
    public static final int SLASH = 2;
    public static final int FIRE_ARROW = 3;
    public static final int FIRE = 4;
    public static final int KATANA = 5;

    private static final TrackedData<Integer> KIND = DataTracker.registerData(TechniqueProjectileEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Float> SCALE = DataTracker.registerData(TechniqueProjectileEntity.class, TrackedDataHandlerRegistry.FLOAT);

    private java.util.function.Consumer<LivingEntity> dismantlePrimer;
    private int furnaceShrine;
    public void onDismantleContact(java.util.function.Consumer<LivingEntity> primer) {
        if (getKind() == SLASH) dismantlePrimer = primer;
    }
    public void tagFurnaceShrine(int shrineId) {
        if (getKind() == FIRE_ARROW) furnaceShrine = shrineId;
    }

    private float power = 5f;
    private int life = 40;
    private final Set<UUID> hit = new HashSet<>();
    private Vec3d clashSegmentStart = Vec3d.ZERO;
    private Vec3d clashSegmentEnd = Vec3d.ZERO;
    private long clashSegmentTick = Long.MIN_VALUE;
    private long lastClashTick = Long.MIN_VALUE;
    // Applied on the next world tick so entity iteration order cannot change post-clash travel.
    private float pendingClashSpeedMultiplier = 1f;
    private long pendingClashSpeedTick = Long.MIN_VALUE;

    public TechniqueProjectileEntity(EntityType<? extends TechniqueProjectileEntity> type, World world) {
        super(type, world);
        setNoGravity(true);
    }

    public static TechniqueProjectileEntity shoot(LivingEntity owner, int kind, Vec3d pos, Vec3d dir, double speed,
                                                  float scale, float power, int life) {
        World w = owner.getWorld();
        TechniqueProjectileEntity e = new TechniqueProjectileEntity(ModEntities.TECHNIQUE, w);
        e.setOwner(owner);
        e.comboContact=com.cursedtech.ability.TechniqueEngine.captureCombo(owner,null,com.cursedtech.combat.DeferredComboRules.PROJECTILE_TICKS);
        e.dataTracker.set(KIND, kind);
        e.dataTracker.set(SCALE, scale);
        e.power = power;
        e.life = life;
        e.setPosition(pos.x, pos.y, pos.z);
        e.setVelocity(dir.normalize().multiply(speed));
        w.spawnEntity(e);
        return e;
    }

    public int getKind() {
        return dataTracker.get(KIND);
    }

    public float getFxScale() {
        return dataTracker.get(SCALE);
    }

    public float getClashPower() { return power; }
    public double getClashRadius() { return hitRadius(); }
    public boolean expiresNextTick() { return age >= life; }
    public int getHitCount() { return hit.size(); }
    public boolean hasHitTarget(UUID target) { return hit.contains(target); }
    public long getClashSegmentTick() { return clashSegmentTick; }
    public Vec3d getClashSegmentStart() { return clashSegmentStart; }
    public Vec3d getClashSegmentEnd() { return clashSegmentEnd; }
    public long getLastClashTick() { return lastClashTick; }

    public void recordClashSegment(Vec3d from, Vec3d to, long tick) {
        clashSegmentStart = from;
        clashSegmentEnd = to;
        clashSegmentTick = tick;
    }

    public void markClash(long tick) { lastClashTick = tick; }

    /** Preserve power/size immediately and defer only the velocity penalty to the next server tick. */
    public void weakenAfterClash(float remainingPower, long tick) {
        float oldPower = power;
        float scale = TechniqueClashRules.scaleAfterClash(getFxScale(), oldPower, remainingPower);
        pendingClashSpeedMultiplier = TechniqueClashRules.speedMultiplier(oldPower, remainingPower);
        pendingClashSpeedTick = tick;
        power = remainingPower;
        dataTracker.set(SCALE, scale);
    }

    private void applyPendingClashSpeed(long tick) {
        if (!TechniqueClashRules.speedChangeDue(pendingClashSpeedTick, tick)) return;
        setVelocity(getVelocity().multiply(pendingClashSpeedMultiplier));
        pendingClashSpeedMultiplier = 1f;
        pendingClashSpeedTick = Long.MIN_VALUE;
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        builder.add(KIND, 0);
        builder.add(SCALE, 1f);
    }

    @Override
    public boolean shouldRender(double distance) {
        return distance < 256 * 256;
    }

    private boolean isTarget(LivingEntity e) {
        Entity owner = getOwner();
        return e.isAlive() && !e.isSpectator() && e != owner && !Tech.isAlly(owner, e)
            && !(owner instanceof JogoEntity && e instanceof CursedSpiritEntity);
    }

    private DamageSource source() {
        Entity owner = getOwner();
        if (getKind() == FIRE) {
            return getDamageSources().mobProjectile(this, owner instanceof LivingEntity l ? l : null);
        }
        return getDamageSources().indirectMagic(this, owner == null ? this : owner);
    }

    private String residueAbility() {
        return switch (getKind()) {
            case RED -> "red";
            case PURPLE -> "purple";
            case SLASH -> "dismantle";
            case FIRE_ARROW -> "fuga";
            default -> null;
        };
    }

    boolean damageTarget(LivingEntity e, float amount) {
        var hit = CombatSystem.hit(e, this, source(), amount, CombatSystem.Kind.PROJECTILE, true);
        if (hit.applied() && hit.healthLost() > 0) {
            if (dismantlePrimer != null) {
                var primer = dismantlePrimer;
                dismantlePrimer = null;
                primer.accept(e);
            }
            if ((getKind() == PURPLE || getKind() == SLASH) && getWorld() instanceof ServerWorld w)
                TechniqueVisuals.contact(w, residueAbility(), e.getBoundingBox().getCenter(),
                    getVelocity().normalize(), getFxScale());
        }
        return hit.applied();
    }

    @Override
    public void tick() {
        super.tick();
        World w = getWorld();
        if (w instanceof ServerWorld sw) applyPendingClashSpeed(sw.getTime());
        Vec3d pos = getPos();
        Vec3d vel = getVelocity();
        Vec3d next = pos.add(vel);
        if (w instanceof ServerWorld sw) {
            if (age > life) {
                if (getKind() == PURPLE || getKind() == SLASH)
                    TechniqueVisuals.dissipate(sw, residueAbility(), pos, vel.normalize(), getFxScale());
                switch (getKind()) {
                    case RED, FIRE_ARROW -> impact(sw, pos, null);
                    case PURPLE -> {
                        com.cursedtech.audio.AudioEngine.impact(sw, pos, "purple");
                        Fx.send(sw, Fx.RING, pos, EffectProfile.PURPLE.radial, 0xA040FF, (float) hitRadius(), 9, 0);
                    }
                    case SLASH -> Fx.send(sw, Fx.DISMANTLE_CUT, pos, vel, 0xE0303A, getFxScale() * 0.75f, 6, 0);
                }
                discard();
                return;
            }
            if (DomainManager.blockProjectile(sw, pos, next, getOwner(), power)) {
                discard();
                return;
            }
            if (TechniqueClashEngine.resolve(this, sw, pos, next)) return;
            int kind = getKind();
            double radius = hitRadius();
            Box box = getBoundingBox().stretch(vel).expand(radius);
            for (LivingEntity e : sw.getEntitiesByClass(LivingEntity.class, box, this::isTarget)) {
                Vec3d c = e.getPos().add(0, e.getHeight() * 0.5, 0);
                if (Tech.distToSegment(c, pos, next) > radius + e.getWidth() * 0.5 + e.getHeight() * 0.3) continue;
                if (DomainManager.blockProjectile(sw, pos, c, getOwner(), 0f)) continue;
                if (kind != PURPLE && w.raycast(new RaycastContext(pos, c, RaycastContext.ShapeType.COLLIDER,
                    RaycastContext.FluidHandling.NONE, this)).getType() == HitResult.Type.BLOCK) continue;
                if (kind == PURPLE) {
                    if (hit.add(e.getUuid())) {
                        if (!damageTarget(e, power)) continue;
                        com.cursedtech.audio.AudioEngine.impact(sw, c, "purple");
                        Tech.push(e, vel.normalize().multiply(1.2).add(0, 0.3, 0));
                        Fx.send(sw, Fx.RING, c, EffectProfile.PURPLE.radial, 0xA040FF, (float) radius, 8, 0);
                        Tech.particle(sw, ParticleTypes.ELECTRIC_SPARK, c, 5, 0.3, 0.13);
                    }
                } else if (kind == SLASH || kind == KATANA) {
                    if (hit.add(e.getUuid())) {
                        if (!damageTarget(e, power)) continue;
                        Fx.send(sw, kind == SLASH ? Fx.DISMANTLE_CUT : Fx.SLASH, c, vel.crossProduct(new Vec3d(0, 1, 0)).add(0, 0.4, 0), kind == SLASH ? 0xE0303A : 0xFFFFFF, 1.2f + e.getWidth(), 7, 0);
                        if(kind!=SLASH)Tech.dust(sw, 0x8A0010, 1.3f, c, 10, 0.3);
                        if (kind == SLASH) com.cursedtech.audio.AudioEngine.impact(sw, c, "dismantle");
                        else Tech.sound(sw, c, SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, 1f, 1.3f);
                        if (hit.size() >= 3) { discard(); return; }
                    }
                } else {
                    impact(sw, c, e);
                    discard();
                    return;
                }
            }
            BlockHitResult bh = w.raycast(new RaycastContext(pos, next, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, this));
            if (kind == PURPLE) {
                DestructionEngine.trail(sw,getOwner(),pos,next,1.35*getFxScale(),DestructionEngine.Profile.PURPLE);
            } else if (bh.getType() == HitResult.Type.BLOCK) {
                if (kind == SLASH || kind == KATANA) {
                    var profile=kind==SLASH?DestructionEngine.Profile.DISMANTLE:DestructionEngine.Profile.KATANA;
                    if (DestructionEngine.block(sw,getOwner(),pos,bh.getBlockPos(),profile)) {
                        DestructionEngine.trail(sw,getOwner(),pos,next,kind==SLASH?1.15:.7,profile);
                    } else {
                        Tech.particle(sw, ParticleTypes.CRIT, bh.getPos(), 8, 0.2, 0.2);
                        discard();
                        return;
                    }
                } else {
                    impact(sw, bh.getPos(), null);
                    discard();
                    return;
                }
            }
            trail(sw, pos);
        }
        setPosition(next.x, next.y, next.z);
    }

    private double hitRadius() {
        return 0.45 * getFxScale() + 0.3;
    }

    private void trail(ServerWorld sw, Vec3d pos) {
        float s = getFxScale();
        switch (getKind()) {
            case RED -> {
                Tech.dust(sw, 0xFF2A3A, 1.6f, pos, 2, 0.15 * s);
                Tech.particle(sw, ParticleTypes.ELECTRIC_SPARK, pos, 1, 0.2, 0.05);
            }
            case PURPLE -> {
                Tech.dust(sw, 0xA040FF, 2.5f, pos, 5, 0.4 * s);
                Tech.particle(sw, ParticleTypes.REVERSE_PORTAL, pos, 5, s * 0.6, 0.1);
                if (age % 3 == 0) Tech.particle(sw, ParticleTypes.END_ROD, pos, 2, s * 0.4, 0.05);
                if (age % 8 == 0) Fx.shake(sw, pos, 0.42f, 5, 10);
            }
            case SLASH -> {} // Shader-driven projectile trail, no old dust stream.
            case FIRE_ARROW -> {
                Tech.particle(sw, ParticleTypes.FLAME, pos, 5, 0.25, 0.03);
                if (age % 2 == 0) Tech.particle(sw, ParticleTypes.LAVA, pos, 1, 0.1, 0);
                Tech.particle(sw, ParticleTypes.LARGE_SMOKE, pos, 1, 0.1, 0.01);
            }
            case FIRE -> Tech.particle(sw, ParticleTypes.FLAME, pos, 4, 0.15, 0.02);
            case KATANA -> Tech.dust(sw, 0xFFFFFF, 0.8f, pos, 2, 0.15);
            default -> {}
        }
    }

    void impact(ServerWorld sw, Vec3d at, LivingEntity direct) {
        Entity owner = getOwner();
        if (getKind() == RED || getKind() == FIRE_ARROW)
            TechniqueVisuals.contact(sw, residueAbility(), at, getVelocity().normalize(), getFxScale());
        switch (getKind()) {
            case RED -> {
                com.cursedtech.audio.AudioEngine.impact(sw, at, "red");
                float radius = 8f;
                Fx.send(sw, Fx.RING, at, EffectProfile.redImpact(getVelocity()), 0xFF2A3A, radius, 14, 0);
                Fx.send(sw, Fx.SPHERE, at, EffectProfile.RED.radial, 0xFF2A3A, 2.2f, 8, 0);
                Fx.shake(sw, at, 1.3f, 11, 22);
                CombatSystem.explosion(sw, this, owner, at, 2.5f, false);
                for (LivingEntity e : Tech.around(sw, at, radius, owner)) {
                    if (DomainManager.blockProjectile(sw, at, e.getBoundingBox().getCenter(), owner, 0f)
                        || !damageTarget(e, power)) continue;
                    Tech.knockFrom(e, at, 2.25, 0.6);
                }
                DestructionEngine.impact(sw,owner,at,4.6,DestructionEngine.Profile.RED);
            }
            case FIRE_ARROW -> {
                com.cursedtech.audio.AudioEngine.impact(sw, at, "fuga");
                float radius = 9.25f;
                Fx.fuga(sw, Fx.PILLAR, at.subtract(0, 1, 0), 0xFF7A1A, 3f, 40);
                Fx.fuga(sw, Fx.SPHERE, at, 0xFF7A1A, 3.5f, 14);
                Fx.fuga(sw, Fx.RING, at, 0xFF5A00, radius, 20);
                Fx.flashArea(sw, at, 18, 0xFF8800, 0.25f);
                Fx.shake(sw, at, 1.65f, 14, 29);
                CombatSystem.explosion(sw, this, owner, at, 4f, Tech.griefing(sw));
                var caster = furnaceShrine != 0 && owner instanceof net.minecraft.server.network.ServerPlayerEntity player
                    ? player : null;
                int impactShrine = caster == null ? 0 : DomainManager.ownShrineAt(caster, at);
                for (LivingEntity e : Tech.around(sw, at, radius, owner)) {
                    float bonus = impactShrine != furnaceShrine || caster == null ? 0
                        : com.cursedtech.ability.FurnaceRules.shrineBonus(power, furnaceShrine, impactShrine,
                            DomainManager.ownShrineAt(caster, e.getPos()));
                    if (DomainManager.blockProjectile(sw, at, e.getBoundingBox().getCenter(), owner, 0f)
                        || !damageTarget(e, power + bonus)) continue;
                    e.setOnFireFor(8f);
                    Tech.knockFrom(e,at,.75,1.05);
                }
                DestructionEngine.fuga(sw,owner,at);
            }
            case FIRE -> {
                if (direct != null) {
                    if (damageTarget(direct, power)) direct.setOnFireFor(4f);
                }
                DestructionEngine.impact(sw,owner,at,.85,DestructionEngine.Profile.FIRE);
                Tech.particle(sw, ParticleTypes.FLAME, at, 20, 0.4, 0.05);
                Tech.sound(sw, at, SoundEvents.ENTITY_BLAZE_HURT, 0.8f, 0.6f);
            }
            default -> {
                if (direct != null) damageTarget(direct, power);
            }
        }
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
        super.readCustomDataFromNbt(nbt);
        dataTracker.set(KIND, nbt.getInt("Kind"));
        dataTracker.set(SCALE, nbt.getFloat("FxScale"));
        power = nbt.getFloat("Power");
        life = nbt.getInt("Life");
        float pendingSpeed = nbt.contains("PendingClashSpeedMultiplier")
            ? nbt.getFloat("PendingClashSpeedMultiplier") : 1f;
        pendingClashSpeedMultiplier = Float.isFinite(pendingSpeed)
            ? Math.max(0.85f, Math.min(1f, pendingSpeed)) : 1f;
        pendingClashSpeedTick = nbt.contains("PendingClashSpeedTick")
            ? nbt.getLong("PendingClashSpeedTick") : Long.MIN_VALUE;
        if (pendingClashSpeedMultiplier >= 1f) pendingClashSpeedTick = Long.MIN_VALUE;
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
        super.writeCustomDataToNbt(nbt);
        nbt.putInt("Kind", getKind());
        nbt.putFloat("FxScale", getFxScale());
        nbt.putFloat("Power", power);
        nbt.putInt("Life", life);
        nbt.putFloat("PendingClashSpeedMultiplier", pendingClashSpeedMultiplier);
        nbt.putLong("PendingClashSpeedTick", pendingClashSpeedTick);
    }
}
