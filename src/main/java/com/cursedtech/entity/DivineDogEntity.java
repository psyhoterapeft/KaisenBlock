package com.cursedtech.entity;

import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;
import com.cursedtech.Fx;
import com.cursedtech.Scheduler;
import com.cursedtech.Tech;
import com.cursedtech.domain.DomainManager;
import com.cursedtech.domain.DomainEngine;
import com.cursedtech.domain.ShadowFloor;
import com.cursedtech.registry.ModParticles;
import com.cursedtech.registry.ModSounds;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.passive.WolfEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.UUID;

/**
 * Ten Shadows: Divine Dogs, a white and a black dog bound as a pair.
 * White: Scent (reveals and marks enemies, strips invisibility) and Howl (slows and weakens).
 * Black: Shadow Lunge (dives through the shadows behind its target), bleeding bites.
 * Twin Fang: both dogs biting the same target within 1.5 s deals bonus damage.
 * Totality: when one of the pair falls, the survivor absorbs it and becomes Divine Dog: Totality.
 * Shikigami are never saved to disk and vanish when their summoner is gone.
 */
public class DivineDogEntity extends WolfEntity implements GeoEntity,com.cursedtech.combat.DeferredComboSource {
    private java.util.function.Consumer<LivingEntity> comboContact;
    public void setComboContact(java.util.function.Consumer<LivingEntity> contact){comboContact=contact;}
    @Override public void confirmedComboHit(LivingEntity target){
        var contact=comboContact;
        comboContact=null;
        if(contact!=null&&!isFromDomain())contact.accept(target);
    }
    // ---- GeckoLib animation
    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
    private boolean introPlayed;
    private static final RawAnimation ANIM_IDLE = RawAnimation.begin().thenLoop("animation.divine_dog.idle");
    private static final RawAnimation ANIM_WALK = RawAnimation.begin().thenLoop("animation.divine_dog.walk");
    private static final RawAnimation ANIM_DEATH = RawAnimation.begin().thenPlayAndHold("animation.divine_dog.death");
    private static final RawAnimation ANIM_BITE = RawAnimation.begin().thenPlay("animation.divine_dog.bite");
    private static final RawAnimation ANIM_HOWL = RawAnimation.begin().thenPlay("animation.divine_dog.howl");
    private static final RawAnimation ANIM_LUNGE = RawAnimation.begin().thenPlay("animation.divine_dog.lunge");
    private static final RawAnimation ANIM_POUNCE = RawAnimation.begin().thenPlay("animation.divine_dog.pounce");
    private static final RawAnimation ANIM_SPAWN = RawAnimation.begin().thenPlay("animation.divine_dog.spawn");
    private static final RawAnimation ANIM_TOTALITY = RawAnimation.begin().thenPlay("animation.divine_dog.totality");

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "main", 5, state -> {
            if (isDead()) return state.setAndContinue(ANIM_DEATH);
            return state.setAndContinue(state.isMoving() ? ANIM_WALK : ANIM_IDLE);
        }));
        controllers.add(new AnimationController<>(this, "action", 2, state -> PlayState.STOP)
            .triggerableAnim("bite", ANIM_BITE)
            .triggerableAnim("howl", ANIM_HOWL)
            .triggerableAnim("lunge", ANIM_LUNGE)
            .triggerableAnim("pounce", ANIM_POUNCE)
            .triggerableAnim("spawn", ANIM_SPAWN)
            .triggerableAnim("totality", ANIM_TOTALITY));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return geoCache;
    }

    public static final int WHITE = 0;
    public static final int BLACK = 1;
    public static final int TOTALITY = 2;
    public static final int SHADOW_COLOR = 0x2A1850;
    private static final int WHITE_COLOR = 0xE8E8FF;
    private static final int MEGUMI_COLOR = 0x6B5BD6;

    private static final TrackedData<Integer> KIND = DataTracker.registerData(DivineDogEntity.class, TrackedDataHandlerRegistry.INTEGER);

    private int life = 900;
    private UUID partner;
    private LivingEntity summoner;
    private boolean fromDomain;
    private int skillCd = 30;
    private int scentCd = 10;
    private int pounceCd = 40;
    private int pouncing;
    private UUID lastBiteTarget;
    private long lastBiteTime = -1000;
    private long twinFangTime = -1000;

    public DivineDogEntity(EntityType<? extends WolfEntity> type, World world) {
        super(type, world);
        this.experiencePoints = 0;
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return WolfEntity.createWolfAttributes()
            .add(EntityAttributes.GENERIC_MAX_HEALTH, 40.0)
            .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 7.0)
            .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.42)
            .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 32.0)
            .add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 0.5)
            .add(EntityAttributes.GENERIC_STEP_HEIGHT, 1.1);
    }

    @Override
    protected void initDataTracker(DataTracker.Builder builder) {
        super.initDataTracker(builder);
        builder.add(KIND, WHITE);
    }

    // ------------------------------------------------------------------ setup

    public int getKind() {
        return this.dataTracker.get(KIND);
    }

    public void setKind(int kind) {
        this.dataTracker.set(KIND, kind);
    }

    public boolean isFromDomain() {
        return fromDomain;
    }

    public void setFromDomain(boolean value) {
        this.fromDomain = value;
    }

    public void setLife(int ticks) {
        this.life = ticks;
    }

    public void setPartner(UUID id) {
        this.partner = id;
    }

    /** Binds the dog to its summoner without the taming advancement (also works for fake players). */
    public void bind(ServerPlayerEntity owner) {
        setTamed(true, true);
        setOwnerUuid(owner.getUuid());
        this.summoner = owner;
    }

    /** The summoner if it is present in this world. */
    public LivingEntity master() {
        LivingEntity o = getOwner();
        if (o != null && o.getWorld() == getWorld() && !o.isRemoved()) return o;
        if (summoner != null && !summoner.isRemoved() && summoner.getWorld() == getWorld()) return summoner;
        return null;
    }

    private void setBase(RegistryEntry<EntityAttribute> attribute, double value) {
        EntityAttributeInstance inst = getAttributeInstance(attribute);
        if (inst != null) inst.setBaseValue(value);
    }

    /** Applies the stats of the current kind and heals to full. */
    public void applyStats() {
        int kind = getKind();
        boolean totality = kind == TOTALITY;
        setBase(EntityAttributes.GENERIC_MAX_HEALTH, totality ? 80 : 40);
        setBase(EntityAttributes.GENERIC_ATTACK_DAMAGE, totality ? 12 : kind == BLACK ? 8 : 6);
        setBase(EntityAttributes.GENERIC_MOVEMENT_SPEED, totality ? 0.45 : kind == BLACK ? 0.44 : 0.42);
        setBase(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, totality ? 0.9 : 0.5);
        setBase(EntityAttributes.GENERIC_SCALE, totality ? 1.4 : 1.0);
        setHealth(getMaxHealth());
    }

    // ------------------------------------------------------------------ shikigami rules

    @Override
    public boolean shouldSave() {
        return false;
    }

    @Override
    public boolean isBreedingItem(ItemStack stack) {
        return false;
    }

    @Override
    public ActionResult interactMob(PlayerEntity player, Hand hand) {
        return ActionResult.PASS;
    }

    @Override
    protected int getXpToDrop() {
        return 0;
    }

    @Override
    protected void dropLoot(DamageSource source, boolean causedByPlayer) {
    }

    /** No teleporting through a barrier: inside a domain the dogs run on foot. */
    @Override
    public boolean shouldTryTeleportToOwner() {
        LivingEntity o = getOwner();
        if (o == null || DomainManager.isTrapped(this) || DomainManager.isTrapped(o)) return false;
        return super.shouldTryTeleportToOwner();
    }

    /** Returns the dog to the shadows. */
    public void dismiss() {
        if (getWorld() instanceof ServerWorld w) {
            Vec3d c = getPos();
            Tech.particle(w, ModParticles.SHADOW, c.add(0, 0.6, 0), 30, 0.45, 0.03);
            Tech.particle(w, ParticleTypes.SQUID_INK, c.add(0, 0.4, 0), 10, 0.4, 0.02);
            Fx.shadow(w,c,SHADOW_COLOR,2f,14,1);
            Tech.sound(w, c, ModSounds.SHADOW, 0.7f, 1.3f);
        }
        discard();
    }

    // ------------------------------------------------------------------ brain

    @Override
    public void tick() {
        super.tick();
        World world = getWorld();
        if (!introPlayed && world instanceof ServerWorld introWorld) {
            introPlayed = true;
            triggerAnim("action", "spawn");
            Tech.sound(introWorld, getPos(), ModSounds.SHADOW, 0.8f, 1.2f);
        }
        if (world.isClient) {
            int k = getKind();
            if (random.nextInt(k == WHITE ? 5 : 2) == 0) {
                world.addParticle(ModParticles.SHADOW, getParticleX(0.7), getY() + random.nextDouble() * (k == TOTALITY ? 1.2 : 0.5),
                    getParticleZ(0.7), 0, 0.01, 0);
            }
            return;
        }
        if (!(world instanceof ServerWorld w) || isRemoved()) return;
        LivingEntity owner = master();
        if (--life <= 0 || owner == null || !owner.isAlive()) {
            dismiss();
            return;
        }
        if (skillCd > 0) skillCd--;
        if (scentCd > 0) scentCd--;
        if (pounceCd > 0) pounceCd--;
        if (pouncing > 0) tickPounce(w, owner);

        LivingEntity target = getTarget();
        if (target != null && (!target.isAlive() || target == owner || Tech.isAlly(owner, target)
                || target.getWorld() != w || (age % 5 == 0 && !reachable(owner, target)))) {
            getNavigation().stop();
            setTarget(null);
            target = null;
        }
        if (target == null && age % 10 == 0) {
            acquire(w, owner);
            target = getTarget();
        }

        int kind = getKind();
        if (kind != BLACK && scentCd <= 0) {
            scent(w, owner);
            scentCd = kind == TOTALITY ? 70 : 90;
        }
        if (target == null || skillCd > 0 || pouncing > 0) return;
        double d = distanceTo(target);
        if (kind == WHITE) {
            if (d < 6) {
                howl(w, owner, false);
                skillCd = 160;
            }
        } else if (kind == BLACK) {
            if (d > 3.5 && d < 18 && shadowLunge(w, target)) skillCd = 100;
        } else {
            if (pounceCd <= 0 && d > 3 && d < 16) {
                pounce(w, target);
                pounceCd = 110;
                skillCd = 20;
            } else if (d < 6) {
                howl(w, owner, true);
                skillCd = 120;
            } else if (d < 18 && shadowLunge(w, target)) {
                skillCd = 90;
            }
        }
    }

    private boolean reachable(LivingEntity owner, LivingEntity e) {
        return !DomainEngine.separates(owner, e) && !DomainEngine.separates(this, e)
            && (!fromDomain || ShadowFloor.coversTarget(owner, e));
    }

    private boolean valid(LivingEntity owner, LivingEntity e) {
        if (e == this || e == owner || !e.isAlive() || Tech.isAlly(owner, e)) return false;
        if (e instanceof PlayerEntity p && (p.isCreative() || p.isSpectator())) return false;
        return canAttackWithOwner(e, owner) && reachable(owner, e);
    }

    private void acquire(ServerWorld w, LivingEntity owner) {
        LivingEntity marked = owner.getAttacking();
        if (marked != null && owner.age - owner.getLastAttackTime() <= 60 && valid(owner, marked)
                && marked.squaredDistanceTo(this) < 24 * 24 && owner.canSee(marked)) {
            setTarget(marked);
            return;
        }
        LivingEntity attacker = owner.getAttacker();
        if (attacker != null && valid(owner, attacker) && attacker.squaredDistanceTo(this) < 32 * 32) {
            setTarget(attacker);
            return;
        }
        LivingEntity best = null;
        double bestD = Double.MAX_VALUE;
        for (LivingEntity e : Tech.around(w, owner.getPos(), 16, owner)) {
            if (!valid(owner, e)) continue;
            boolean threat = e instanceof HostileEntity
                || (e instanceof MobEntity m && m.getTarget() == owner)
                || (fromDomain && e instanceof PlayerEntity && e == owner.getAttacker());
            if (!threat) continue;
            double d = e.squaredDistanceTo(this);
            if (d < bestD) {
                bestD = d;
                best = e;
            }
        }
        if (best != null) setTarget(best);
    }

    /** White: sniffs out enemies within 16 blocks, outlines them and strips invisibility. */
    private void scent(ServerWorld w, LivingEntity owner) {
        int found = 0;
        for (LivingEntity e : Tech.around(w, getPos(), 16, owner)) {
            if (!valid(owner, e)) continue;
            boolean hidden = e.hasStatusEffect(StatusEffects.INVISIBILITY);
            boolean threat = hidden || e == getTarget() || e instanceof HostileEntity
                || (e instanceof MobEntity m && m.getTarget() == owner)
                || (e instanceof PlayerEntity && (DomainManager.isTrapped(e) || e == owner.getAttacker()));
            if (!threat) continue;
            if (hidden) e.removeStatusEffect(StatusEffects.INVISIBILITY);
            e.addStatusEffect(new StatusEffectInstance(StatusEffects.GLOWING, 70, 0, false, false, false));
            found++;
        }
        if (found > 0) {
            Fx.send(w, Fx.RING, getPos().add(0, 0.1, 0), WHITE_COLOR, 3f, 10);
            Tech.sound(w, getPos(), SoundEvents.ENTITY_WOLF_PANT, 0.6f, 1.4f);
        }
    }

    /** White and Totality: a howl that slows, weakens and pushes back nearby enemies. */
    private void howl(ServerWorld w, LivingEntity owner, boolean totality) {
        triggerAnim("action", "howl");
        Vec3d c = getPos();
        double r = totality ? 7 : 6;
        Fx.send(w, Fx.RING, c.add(0, 0.2, 0), totality ? MEGUMI_COLOR : WHITE_COLOR, (float) r, 14);
        Fx.send(w, Fx.SPHERE, c.add(0, 1, 0), WHITE_COLOR, 1.2f, 8);
        Tech.sound(w, c, SoundEvents.ENTITY_WOLF_HOWL, 1.6f, totality ? 0.55f : 1.25f);
        Tech.particle(w, ModParticles.SPARK, c.add(0, 1, 0), 16, 0.6, 0.15);
        for (LivingEntity e : Tech.around(w, c, r, owner)) {
            if (!valid(owner, e)) continue;
            if (totality && !Tech.hurt(e, this, 4f)) continue;
            e.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 60, 1));
            e.addStatusEffect(new StatusEffectInstance(StatusEffects.WEAKNESS, 60, 0));
            Tech.knockFrom(e, c, totality ? 0.8 : 0.5, 0.25);
        }
        if (owner.squaredDistanceTo(this) < 12 * 12) {
            owner.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 60, 0, false, false, true));
        }
    }

    /** Black and Totality: sinks into its shadow and bursts out behind the target. */
    private boolean shadowLunge(ServerWorld w, LivingEntity t) {
        boolean ok = shadowLungeImpl(w, t);
        if (ok) triggerAnim("action", "lunge");
        return ok;
    }

    private boolean shadowLungeImpl(ServerWorld w, LivingEntity t) {
        Vec3d facing = t.getRotationVector();
        Vec3d flat = new Vec3d(facing.x, 0, facing.z);
        if (flat.lengthSquared() < 1.0E-4) flat = t.getPos().subtract(getPos()).multiply(1, 0, 1);
        if (flat.lengthSquared() < 1.0E-4) return false;
        flat = flat.normalize();
        Vec3d[] options = {
            t.getPos().subtract(flat.multiply(1.4)),
            t.getPos().add(flat.rotateY(1.57f).multiply(1.4)),
            t.getPos().add(flat.rotateY(-1.57f).multiply(1.4))
        };
        var owner = master();
        if (owner == null || !reachable(owner, t)) return false;
        Vec3d dest = null;
        for (Vec3d o : options) {
            if (!DomainManager.canMoveTo(this, o) || !w.getWorldBorder().contains(o)) continue;
            if (fromDomain) {
                o = ShadowFloor.lungeAt(owner, this, o);
                if (o == null || !DomainManager.canMoveTo(this, o)) continue;
            } else if (!w.isSpaceEmpty(this, getBoundingBox().offset(o.subtract(getPos())))) continue;
            dest = o;
            break;
        }
        if (dest == null) return false;
        Vec3d from = getPos();
        Tech.particle(w, ModParticles.SHADOW, from.add(0, 0.5, 0), 30, 0.5, 0.03);
        Fx.shadow(w,from,SHADOW_COLOR,2f,12,1);
        Tech.sound(w, from, ModSounds.SHADOW, 1f, 1.1f);
        requestTeleport(dest.x, dest.y, dest.z);
        if (squaredDistanceTo(dest) > .01 || !canSee(t)) return false;
        lookAtEntity(t, 360f, 360f);
        Tech.particle(w, ModParticles.SHADOW, dest.add(0, 0.5, 0), 30, 0.5, 0.05);
        Fx.shadow(w,dest,SHADOW_COLOR,2f,14,0);
        Vec3d hit = t.getPos().add(0, t.getHeight() * 0.55, 0);
        Fx.send(w, Fx.SLASH, hit, flat.rotateY(1.57f), MEGUMI_COLOR, 1.3f + t.getWidth(), 8, 0);
        Tech.sound(w, dest, SoundEvents.ENTITY_WOLF_GROWL, 1.2f, 0.7f);
        float dmg = (float) getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE) * 1.25f;
        if (!Tech.hurt(t, this, dmg)) return true;
        bleed(w, t, getKind() == TOTALITY ? 4 : 3);
        t.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 40, 0));
        markBite(w, t);
        return true;
    }

    private void bleed(ServerWorld w, LivingEntity t, int pulses) {
        Scheduler.repeat(pulses, 20, i -> {
            var owner = master();
            if (!Tech.alive(this) || !Tech.alive(owner) || !Tech.alive(t) || t.getWorld() != w
                    || !reachable(owner, t) || !Tech.hurt(t, this, 1.5f)) return;
            Tech.dust(w, 0x8A0010, 1.1f, t.getPos().add(0, t.getHeight() * 0.5, 0), 6, 0.25);
        });
    }

    /** Totality: leaps at the target and crushes everything around the landing spot. */
    private void pounce(ServerWorld w, LivingEntity t) {
        triggerAnim("action", "pounce");
        Vec3d d = t.getPos().subtract(getPos());
        Vec3d flat = new Vec3d(d.x, 0, d.z);
        double len = flat.length();
        if (len < 1.0E-3) return;
        Vec3d v = flat.multiply(Math.min(1.6, 0.25 + len * 0.11) / len).add(0, 0.55, 0);
        setVelocity(v);
        velocityModified = true;
        pouncing = 24;
        Tech.particle(w, ModParticles.SHADOW, getPos().add(0, 0.4, 0), 25, 0.5, 0.04);
        Tech.sound(w, getPos(), SoundEvents.ENTITY_WOLF_GROWL, 1.5f, 0.5f);
    }

    private void tickPounce(ServerWorld w, LivingEntity owner) {
        pouncing--;
        LivingEntity t = getTarget();
        boolean landed = pouncing < 20 && isOnGround();
        boolean reached = t != null && squaredDistanceTo(t) < 2.6 * 2.6;
        if (!landed && !reached && pouncing > 0) {
            if (age % 2 == 0) Tech.particle(w, ModParticles.SHADOW, getPos().add(0, 0.6, 0), 4, 0.3, 0.01);
            return;
        }
        pouncing = 0;
        Vec3d c = getPos();
        Fx.send(w, Fx.RING, c.add(0, 0.1, 0), MEGUMI_COLOR, 4.5f, 14);
        Fx.send(w, Fx.RING, c.add(0, 0.12, 0), WHITE_COLOR, 3f, 10);
        Fx.shake(w, c, 1.2f, 10, 14);
        Tech.particle(w, ModParticles.SHADOW, c.add(0, 0.3, 0), 50, 1.4, 0.06);
        Tech.sound(w, c, SoundEvents.ENTITY_GENERIC_EXPLODE, 0.7f, 1.4f);
        for (LivingEntity e : Tech.around(w, c, 4, owner)) {
            if (!valid(owner, e)) continue;
            if (!Tech.hurt(e, this, 9f)) continue;
            Tech.knockFrom(e, c, 0.9, 0.45);
        }
    }

    // ------------------------------------------------------------------ combat hooks

    @Override
    public boolean tryAttack(Entity target) {
        var owner = master();
        if (owner == null || !(target instanceof LivingEntity victim) || !reachable(owner, victim)) return false;
        triggerAnim("action", "bite");
        float before=target instanceof LivingEntity living?living.getHealth():0;
        boolean hit = super.tryAttack(target);
        if (hit && target instanceof LivingEntity t && getWorld() instanceof ServerWorld w) {
            if(before>t.getHealth())confirmedComboHit(t);
            int kind = getKind();
            if (kind != BLACK) {
                t.addStatusEffect(new StatusEffectInstance(StatusEffects.GLOWING, 80, 0, false, false, false));
                if (t.hasStatusEffect(StatusEffects.INVISIBILITY)) t.removeStatusEffect(StatusEffects.INVISIBILITY);
                t.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 30, 0));
            }
            if (kind != WHITE) bleed(w, t, kind == TOTALITY ? 4 : 3);
            Fx.creatureHit(w, this, t, kind == WHITE ? WHITE_COLOR : MEGUMI_COLOR, kind == TOTALITY ? 1.1f : 0.65f);
            markBite(w, t);
        }
        return hit;
    }

    private DivineDogEntity partner(ServerWorld w) {
        if (partner == null) return null;
        return w.getEntity(partner) instanceof DivineDogEntity d && d.isAlive() && !d.isRemoved() ? d : null;
    }

    private void markBite(ServerWorld w, LivingEntity t) {
        long now = w.getTime();
        DivineDogEntity mate = partner(w);
        if (mate != null && t.getUuid().equals(mate.lastBiteTarget) && now - mate.lastBiteTime <= 30
            && now - twinFangTime > 60 && now - mate.twinFangTime > 60) {
            twinFangTime = now;
            mate.lastBiteTarget = null;
            twinFang(w, t);
        }
        lastBiteTarget = t.getUuid();
        lastBiteTime = now;
    }

    private void twinFang(ServerWorld w, LivingEntity t) {
        Vec3d c = t.getPos().add(0, t.getHeight() * 0.5, 0);
        if (!Tech.hurt(t, this, 6f)) return;
        Tech.knockFrom(t, getPos(), 0.3, 0.55);
        Fx.send(w, Fx.SLASH, c, new Vec3d(1, 0.5, 0.2), WHITE_COLOR, 1.6f + t.getWidth(), 10, 0);
        Fx.send(w, Fx.SLASH, c, new Vec3d(-1, 0.5, -0.2), MEGUMI_COLOR, 1.6f + t.getWidth(), 10, 0);
        Tech.particle(w, ModParticles.SPARK, c, 20, 0.4, 0.25);
        Tech.sound(w, c, SoundEvents.ENTITY_PLAYER_ATTACK_CRIT, 1.2f, 0.8f);
        if (master() instanceof ServerPlayerEntity sp) {
            sp.sendMessage(Text.translatable("msg.cursedtech.twin_fang").formatted(Formatting.LIGHT_PURPLE), true);
        }
    }

    @Override
    public void onDeath(DamageSource source) {
        super.onDeath(source);
        if (!(getWorld() instanceof ServerWorld w)) return;
        Tech.particle(w, ModParticles.SHADOW, getPos().add(0, 0.6, 0), 40, 0.5, 0.04);
        if (getKind() == TOTALITY) return;
        DivineDogEntity mate = partner(w);
        if (mate != null && mate.getKind() != TOTALITY) mate.becomeTotality(w);
    }

    /** The surviving dog absorbs its fallen partner. */
    public void becomeTotality(ServerWorld w) {
        triggerAnim("action", "totality");
        setKind(TOTALITY);
        partner = null;
        applyStats();
        life += 300;
        skillCd = 10;
        pounceCd = 0;
        setCustomName(Text.translatable("entity.cursedtech.dog_totality").formatted(Formatting.DARK_PURPLE, Formatting.BOLD));
        Vec3d c = getPos();
        Fx.shadow(w,c,MEGUMI_COLOR,7f,26,2);
        Fx.shake(w, c, 1.6f, 18, 24);
        Tech.particle(w, ModParticles.SHADOW, c.add(0, 1, 0), 90, 1.0, 0.08);
        Tech.particle(w, ModParticles.SPARK, c.add(0, 1, 0), 30, 0.8, 0.2);
        Tech.sound(w, c, SoundEvents.ENTITY_WOLF_HOWL, 2.2f, 0.5f);
        Tech.sound(w, c, SoundEvents.ENTITY_WARDEN_SONIC_CHARGE, 1.2f, 0.7f);
        Tech.sound(w, c, ModSounds.SHADOW, 1.5f, 0.6f);
        if (master() instanceof ServerPlayerEntity sp) {
            sp.sendMessage(Text.translatable("msg.cursedtech.totality").formatted(Formatting.DARK_PURPLE, Formatting.BOLD), true);
        }
    }
}
