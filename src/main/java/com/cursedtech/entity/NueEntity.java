package com.cursedtech.entity;

import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;
import com.cursedtech.Fx;
import com.cursedtech.Tech;
import com.cursedtech.ability.MegumiTechniques;
import com.cursedtech.registry.ModParticles;
import com.cursedtech.registry.ModSounds;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.UUID;

/**
 * Nue - Megumi's winged thunder shikigami. The summoner rides it: it flies where the rider looks (W/S forward/back,
 * A/D strafe), hovers when there is no input and periodically strikes the aimed target (or the nearest hostile) with
 * lightning. Sneaking off, running out of time or the summoner dying dismisses it. The client of the rider drives the
 * movement (like a horse), so flight is smooth even on a server.
 */
public class NueEntity extends MobEntity implements GeoEntity,com.cursedtech.combat.DeferredComboSource {
    private java.util.function.Consumer<LivingEntity> comboContact;
    public void setComboContact(java.util.function.Consumer<LivingEntity> contact){comboContact=contact;}
    @Override public void confirmedComboHit(LivingEntity target){
        var contact=comboContact;
        comboContact=null;
        if(contact!=null)contact.accept(target);
    }
    // ---- GeckoLib animation
    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
    private boolean introPlayed;
    private static final RawAnimation ANIM_FLY = RawAnimation.begin().thenLoop("animation.nue.fly");
    private static final RawAnimation ANIM_HOVER = RawAnimation.begin().thenLoop("animation.nue.hover");
    private static final RawAnimation ANIM_DEATH = RawAnimation.begin().thenPlayAndHold("animation.nue.death");
    private static final RawAnimation ANIM_STRIKE = RawAnimation.begin().thenPlay("animation.nue.strike");
    private static final RawAnimation ANIM_SPAWN = RawAnimation.begin().thenPlay("animation.nue.spawn");

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "main", 5, state -> {
            if (isDead()) return state.setAndContinue(ANIM_DEATH);
            return state.setAndContinue(state.isMoving() ? ANIM_FLY : ANIM_HOVER);
        }));
        controllers.add(new AnimationController<>(this, "action", 2, state -> PlayState.STOP)
            .triggerableAnim("strike", ANIM_STRIKE)
            .triggerableAnim("spawn", ANIM_SPAWN));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return geoCache;
    }

    public static final int COLOR = 0xFFE45A;
    private static final double SPEED = 0.78;
    private static final int STRIKE_COOLDOWN = 26;

    private UUID ownerUuid;
    private ServerPlayerEntity summoner;
    private int life = 300;
    private int strikeCooldown = 16;

    public NueEntity(EntityType<? extends MobEntity> type, World world) {
        super(type, world);
        setNoGravity(true);
        this.experiencePoints = 0;
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return MobEntity.createMobAttributes()
            .add(EntityAttributes.GENERIC_MAX_HEALTH, 40.0)
            .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.6)
            .add(EntityAttributes.GENERIC_FLYING_SPEED, 0.8)
            .add(EntityAttributes.GENERIC_ARMOR, 6.0);
    }

    public void bind(ServerPlayerEntity p, int lifetime) {
        this.ownerUuid = p.getUuid();
        this.summoner = p;
        this.life = lifetime;
    }

    public int life() {
        return life;
    }

    public ServerPlayerEntity master() {
        if (ownerUuid == null || !(getWorld() instanceof ServerWorld sw)) return null;
        ServerPlayerEntity p = sw.getServer().getPlayerManager().getPlayer(ownerUuid);
        if (p == null && summoner != null && !summoner.isRemoved()) p = summoner; // fake players (gametests) are not listed
        return p != null && p.getWorld() == sw && !p.isRemoved() ? p : null;
    }

    // ------------------------------------------------------------------ riding

    @Override
    public LivingEntity getControllingPassenger() {
        return getFirstPassenger() instanceof PlayerEntity p ? p : null;
    }

    @Override
    protected void tickControlled(PlayerEntity rider, Vec3d input) {
        super.tickControlled(rider, input);
        setRotation(rider.getYaw(), rider.getPitch() * 0.5f);
        prevYaw = bodyYaw = headYaw = getYaw();
    }

    @Override
    protected Vec3d getControlledMovementInput(PlayerEntity rider, Vec3d input) {
        return new Vec3d(rider.sidewaysSpeed, 0, rider.forwardSpeed);
    }

    @Override
    protected float getSaddledSpeed(PlayerEntity rider) {
        return (float) SPEED;
    }

    @Override
    public void travel(Vec3d input) {
        if (!isLogicalSideForUpdatingMovement()) return;
        Vec3d target = Vec3d.ZERO;
        if (getControllingPassenger() instanceof PlayerEntity rider) {
            double fwd = input.z, side = input.x;
            if (Math.abs(fwd) > 1.0E-3 || Math.abs(side) > 1.0E-3) {
                float yaw = rider.getYaw() * MathHelper.RADIANS_PER_DEGREE;
                Vec3d look = rider.getRotationVector();
                Vec3d left = new Vec3d(MathHelper.cos(yaw), 0, MathHelper.sin(yaw));
                target = look.multiply(fwd * (fwd > 0 ? SPEED : SPEED * 0.5)).add(left.multiply(side * SPEED * 0.6));
            } else {
                target = new Vec3d(0, MathHelper.sin(age * 0.15f) * 0.02, 0);
            }
        }
        Vec3d v = getVelocity().lerp(target, 0.2);
        setVelocity(v);
        move(MovementType.SELF, v);
        updateLimbs(false);
    }

    @Override
    protected boolean canAddPassenger(Entity e) {
        return getPassengerList().isEmpty() && e instanceof PlayerEntity;
    }

    // ------------------------------------------------------------------ behaviour

    @Override
    public void tick() {
        super.tick();
        World w = getWorld();
        if (!introPlayed && w instanceof ServerWorld introWorld) {
            introPlayed = true;
            triggerAnim("action", "spawn");
            Tech.particle(introWorld, ParticleTypes.ELECTRIC_SPARK, getPos().add(0, 1, 0), 40, 1.4, 0.3);
            Tech.sound(introWorld, getPos(), SoundEvents.ENTITY_PHANTOM_FLAP, 1.5f, 0.6f);
        }
        if (w.isClient) {
            if (random.nextFloat() < 0.6f) {
                double a = random.nextDouble() * Math.PI * 2, r = 1.0 + random.nextDouble() * 2.2;
                w.addParticle(ParticleTypes.ELECTRIC_SPARK, getX() + Math.cos(a) * r, getY() + 0.9 + random.nextGaussian() * 0.2,
                    getZ() + Math.sin(a) * r, 0, 0, 0);
            }
            return;
        }
        ServerWorld sw = (ServerWorld) w;
        ServerPlayerEntity m = master();
        if (m == null || !m.isAlive() || --life <= 0 || (age > 10 && !hasPassenger(m))) {
            dismiss();
            return;
        }
        if (age % 10 == 0) Tech.sound(sw, getPos(), SoundEvents.ENTITY_PHANTOM_FLAP, 0.9f, 0.55f + random.nextFloat() * 0.1f);
        if (age % 4 == 0) Tech.particle(sw, ModParticles.SHADOW, getPos().add(0, 0.8, 0), 1, 0.9, 0.01);
        if (life == 60) m.sendMessage(Text.translatable("msg.cursedtech.nue_fading").formatted(Formatting.GRAY), true);
        if (--strikeCooldown <= 0) {
            LivingEntity t = pickTarget(sw, m);
            if (t != null) {
                strike(sw, m, t);
                strikeCooldown = STRIKE_COOLDOWN;
            } else {
                strikeCooldown = 5;
            }
        }
    }

    private LivingEntity pickTarget(ServerWorld sw, ServerPlayerEntity m) {
        LivingEntity aimed = Tech.rayEntity(m, 32);
        if (valid(m, aimed)) return aimed;
        LivingEntity best = null;
        double bestD = 14 * 14;
        for (HostileEntity h : sw.getEntitiesByClass(HostileEntity.class, getBoundingBox().expand(14), LivingEntity::isAlive)) {
            double d = h.squaredDistanceTo(this);
            if (d < bestD && valid(m, h) && canSee(h)) {
                bestD = d;
                best = h;
            }
        }
        return best;
    }

    private boolean valid(ServerPlayerEntity m, LivingEntity t) {
        return t != null && t.isAlive() && t != this && t != m && !(t instanceof NueEntity) && !Tech.isAlly(m, t)
            && t.squaredDistanceTo(this) < 34 * 34 && !com.cursedtech.domain.DomainEngine.separates(m, t);
    }

    private void strike(ServerWorld sw, ServerPlayerEntity m, LivingEntity t) {
        triggerAnim("action", "strike");
        Vec3d from = getPos().add(0, 0.9, 0);
        Vec3d to = t.getPos().add(0, t.getHeight() * 0.55, 0);
        Fx.send(sw, Fx.BOLT, from, to.subtract(from), COLOR, 0.16f, 9, 0);
        Fx.shadow(sw,t.getPos(),COLOR,2.2f,10,2);
        float before=t.getHealth();
        if (!Tech.hurt(t, m, 7f)) return;
        if (before > t.getHealth()) confirmedComboHit(t);
        com.cursedtech.combat.DestructionEngine.sphere(sw,m,t.getPos(),1.15,com.cursedtech.combat.DestructionEngine.Profile.NUE);
        t.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 30, 2, false, false, true));
        Tech.particle(sw, ParticleTypes.ELECTRIC_SPARK, to, 24, 0.5, 0.35);
        Tech.particle(sw, ModParticles.SPARK, to, 8, 0.4, 0.08);
        Tech.sound(sw, to, SoundEvents.ENTITY_LIGHTNING_BOLT_IMPACT, 1.1f, 1.5f);
        Tech.sound(sw, from, SoundEvents.ENTITY_LIGHTNING_BOLT_THUNDER, 0.35f, 1.9f);
    }

    public void dismiss() {
        if (isRemoved()) return;
        if (getWorld() instanceof ServerWorld sw) {
            ServerPlayerEntity m = master();
            removeAllPassengers();
            if (m != null && m.isAlive()) {
                if (!m.isCreative() && !m.isSpectator()) {
                    m.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOW_FALLING, 120, 0, false, false, true));
                }
                m.sendMessage(Text.translatable("msg.cursedtech.nue_end").formatted(Formatting.GRAY), true);
            }
            Tech.particle(sw, ModParticles.SHADOW, getPos().add(0, 0.8, 0), 40, 1.4, 0.02);
            Fx.shadow(sw,getPos(),MegumiTechniques.SHADOW,3f,15,1);
            Tech.sound(sw, getPos(), ModSounds.SHADOW, 1f, 1.2f);
        }
        discard();
    }

    // ------------------------------------------------------------------ misc

    @Override
    public boolean damage(DamageSource source, float amount) {
        if (source.isIn(DamageTypeTags.IS_FALL)) return false;
        Entity a = source.getAttacker();
        if (a != null && (hasPassenger(a) || (ownerUuid != null && ownerUuid.equals(a.getUuid())))) return false;
        return super.damage(source, amount);
    }

    @Override
    public boolean handleFallDamage(float distance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    public boolean canHit() {
        return !hasPassengers() && super.canHit();
    }

    @Override
    public boolean shouldSave() {
        return false;
    }

    @Override
    public boolean canImmediatelyDespawn(double distanceSquared) {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }
}
