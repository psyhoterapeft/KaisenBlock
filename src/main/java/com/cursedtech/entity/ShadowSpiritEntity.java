package com.cursedtech.entity;

import com.cursedtech.Fx;
import com.cursedtech.Tech;
import com.cursedtech.ability.ShadowKind;
import com.cursedtech.ability.TenShadows;
import com.cursedtech.audio.AudioEngine;
import com.cursedtech.combat.CombatSystem;
import com.cursedtech.combat.DeferredComboSource;
import com.cursedtech.combat.ShadowRules;
import com.cursedtech.domain.DomainEngine;
import com.cursedtech.domain.DomainManager;
import com.cursedtech.domain.ShadowFloor;
import com.cursedtech.state.PlayerStates;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.function.Consumer;

/** Seven bounded manifestations share ownership, attribution and lifetime; no AI runs on the client. */
public final class ShadowSpiritEntity extends PathAwareEntity implements GeoEntity, DeferredComboSource {
    private static final TrackedData<Integer> VARIANT =
        DataTracker.registerData(ShadowSpiritEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final TrackedData<Integer> WHEEL =
        DataTracker.registerData(ShadowSpiritEntity.class, TrackedDataHandlerRegistry.INTEGER);
    private static final ShadowKind[] FORMS = ShadowKind.values();
    private static final RawAnimation[] IDLE = new RawAnimation[ShadowKind.COUNT];
    private static final RawAnimation[] WALK = new RawAnimation[ShadowKind.COUNT];
    static {
        for (ShadowKind form : FORMS) {
            IDLE[form.ordinal()] = RawAnimation.begin().thenLoop(clip(form, "idle"));
            WALK[form.ordinal()] = RawAnimation.begin().thenLoop(clip(form, "walk"));
        }
    }

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private ServerPlayerEntity owner;
    private long epoch, fadeAt, expireAt;
    private LivingEntity marked, lockedTarget, sought;
    private int markUntil, hitAt, nextAttack;
    private Vec3d facing = new Vec3d(0, 0, 1);
    private double oxDistance;
    private boolean oxStopped, fading;
    private ShadowRules.Adaptation adaptation;
    private Consumer<LivingEntity> comboContact;

    public ShadowSpiritEntity(EntityType<? extends PathAwareEntity> type, World world) { super(type, world); }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return PathAwareEntity.createMobAttributes().add(EntityAttributes.GENERIC_MAX_HEALTH, 30)
            .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, .26)
            .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 18)
            .add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, .38);
    }

    @Override protected void initDataTracker(DataTracker.Builder builder) {
        super.initDataTracker(builder);
        builder.add(VARIANT, 0);
        builder.add(WHEEL, 0);
    }

    @Override public void onTrackedDataSet(TrackedData<?> key) {
        super.onTrackedDataSet(key);
        if (VARIANT.equals(key)) calculateDimensions();
    }

    @Override protected EntityDimensions getBaseDimensions(EntityPose pose) {
        ShadowKind form = dataTracker == null ? ShadowKind.TOAD : kind();
        return EntityDimensions.changing(form.width, form.height).withEyeHeight(form.height * .76f);
    }

    private ShadowKind kind() { return ShadowKind.at(dataTracker.get(VARIANT)); }
    public String variantName() { return kind().id; }
    public int wheelStep() { return dataTracker.get(WHEEL); }
    public ServerPlayerEntity summoner() { return owner; }
    public boolean isBoundTo(Entity candidate) { return owner != null && owner == candidate; }
    public void setComboContact(Consumer<LivingEntity> contact) { comboContact = contact; }
    @Override public void confirmedComboHit(LivingEntity target) {
        var contact = comboContact;
        comboContact = null;
        if (contact != null) contact.accept(target);
    }

    @Override public boolean shouldSave() { return false; }
    @Override public boolean canImmediatelyDespawn(double distanceSquared) { return false; }
    @Override protected void dropLoot(DamageSource source, boolean causedByPlayer) {}
    @Override protected int getXpToDrop() { return 0; }

    public void bind(ServerPlayerEntity summoner, ShadowKind form, Vec3d direction, LivingEntity aimed) {
        owner = summoner;
        epoch = PlayerStates.get(summoner).castEpoch;
        fadeAt = getWorld().getTime() + form.life;
        expireAt = fadeAt + 8;
        facing = direction.normalize();
        dataTracker.set(VARIANT, form.ordinal());
        var health = getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH);
        if (health != null) health.setBaseValue(form.health);
        setHealth(getMaxHealth());
        if (form == ShadowKind.MAHORAGA) adaptation = new ShadowRules.Adaptation();
        mark(summoner, aimed);
    }

    public boolean stale() {
        return isRemoved() || !isAlive() || !validOwner() || getWorld().getTime() >= expireAt
            || squaredDistanceTo(owner) > 24 * 24;
    }

    private boolean validOwner() {
        return Tech.alive(owner) && !owner.isSpectator() && owner.getWorld() == getWorld()
            && PlayerStates.is(owner, "megumi") && PlayerStates.get(owner).castEpoch == epoch;
    }

    @Override public void move(MovementType movementType, Vec3d delta) {
        if (getWorld() instanceof ServerWorld world && owner != null && delta.lengthSquared() > .000001) {
            Vec3d destination = getPos().add(delta);
            if (!DomainManager.canMoveTo(this, destination)
                || !TenShadows.loaded(world, getBoundingBox().offset(delta))) {
                getNavigation().stop();
                setVelocity(Vec3d.ZERO);
                return;
            }
        }
        super.move(movementType, delta);
    }

    @Override public void tick() {
        super.tick();
        if (!(getWorld() instanceof ServerWorld world) || isRemoved() || !isAlive()) return;
        if (stale()) { discard(); return; }
        if (getWorld().getTime() >= fadeAt) {
            if (!fading) {
                fading = true;
                getNavigation().stop();
                action("vanish");
                Fx.shadow(world, getPos(), kind().color, kind().width + .9f, 11, 1);
            }
            return;
        }
        if (age == 1) action("appear");
        if (DomainEngine.separates(owner, this)) { discard(); return; }
        if (kind() == ShadowKind.MAX_ELEPHANT || kind() == ShadowKind.PIERCING_OX) faceHorizontal(facing);
        switch (kind()) {
            case TOAD, GREAT_SERPENT, MAHORAGA -> guard(world);
            case RABBIT_ESCAPE -> {
                if (age == 6) action("attack");
                if (age == 11) scatter(world);
            }
            case MAX_ELEPHANT -> {
                if (age == 8) action("attack");
                if (age == 20) torrent(world);
            }
            case ROUND_DEER -> {
                if (age % 8 == 1 && squaredDistanceTo(owner) > 4 * 4) followOwner();
                if (age == 10 || age == 54 || age == 98) action("attack");
                if (age == 22 || age == 66 || age == 110) mend(world);
            }
            case PIERCING_OX -> charge(world);
        }
    }

    /** Only explicit owner contact/aim can mark a player, and only on a PvP-enabled server. */
    public void mark(ServerPlayerEntity player, LivingEntity target) {
        if (player != owner || !validOwner() || !attackable(target, false)) return;
        marked = target;
        markUntil = age + 88;
    }

    private boolean attackable(LivingEntity target, boolean visible) {
        if (!Tech.alive(target) || target == this || target.getWorld() != getWorld() || target.isSpectator()
            || Tech.isAlly(owner, target) || Tech.isAlly(target, owner) || owner.isTeammate(target)
            || target.squaredDistanceTo(owner) > 16 * 16 || DomainEngine.separates(owner, target)
            || DomainEngine.separates(this, target)) return false;
        if (target instanceof PlayerEntity player
            && (!owner.getServerWorld().getServer().isPvpEnabled() || !owner.shouldDamagePlayer(player))) return false;
        return !visible || canSee(target);
    }

    private void followOwner() {
        Vec3d flank = Vec3d.fromPolar(0, owner.getYaw()).rotateY(1.7f).multiply(1.65 + kind().width * .5);
        Vec3d point = owner.getPos().add(flank);
        if (DomainManager.canMoveTo(this, point)) getNavigation().startMovingTo(point.x, point.y, point.z, 1.15);
    }

    private LivingEntity acquire(ServerWorld world) {
        if (age < markUntil && attackable(marked, true)) return marked;
        LivingEntity best = null;
        double distance = 10 * 10;
        for (HostileEntity target : world.getEntitiesByClass(HostileEntity.class, getBoundingBox().expand(10),
            mob -> mob.getTarget() == owner || mob.squaredDistanceTo(owner) < 7 * 7)) {
            double d = squaredDistanceTo(target);
            if (d < distance && attackable(target, true)) {
                best = target;
                distance = d;
            }
        }
        return best;
    }

    private void guard(ServerWorld world) {
        ShadowKind form = kind();
        double range = form == ShadowKind.TOAD ? 7.5 : form == ShadowKind.MAHORAGA ? 4.0 : 3.2;
        if (hitAt != 0) {
            if (age < hitAt) return;
            LivingEntity target = lockedTarget;
            lockedTarget = null;
            hitAt = 0;
            if (attackable(target, true) && squaredDistanceTo(target) <= range * range) strike(world, target);
            return;
        }
        if (age % 8 == 1) {
            sought = acquire(world);
            if (attackable(sought, true) && squaredDistanceTo(sought) > range * range * .82)
                getNavigation().startMovingTo(sought, 1.18);
            else if (sought == null && squaredDistanceTo(owner) > 4.5 * 4.5) followOwner();
            else getNavigation().stop();
        }
        if (age < Math.max(12, nextAttack) || !attackable(sought, true) || squaredDistanceTo(sought) > range * range) return;
        lockedTarget = sought;
        getNavigation().stop();
        // Lock the presentation to the same target as the strike before its pose starts.
        faceHorizontal(sought.getPos().subtract(getPos()));
        getLookControl().lookAt(sought, 45, 28);
        action("attack");
        hitAt = age + (form == ShadowKind.MAHORAGA ? 9 : 5);
        nextAttack = age + (form == ShadowKind.MAHORAGA ? 34 : 43);
    }

    private void strike(ServerWorld world, LivingEntity target) {
        ShadowKind form = kind();
        float raw = switch (form) {
            case TOAD -> 5f;
            case GREAT_SERPENT -> 10f;
            case MAHORAGA -> target instanceof CursedSpiritEntity || target instanceof JogoEntity ? 20f : 15f;
            default -> 0;
        };
        Vec3d center = target.getBoundingBox().getCenter(), from = getEyePos();
        if (form == ShadowKind.TOAD)
            Fx.send(world, Fx.YUTA_TRACE, from, center.subtract(from), form.color, .22f, 7, 0);
        if (!hit(target, raw)) return;
        switch (form) {
            case TOAD -> {
                Vec3d pull = getPos().subtract(target.getPos()).multiply(1, 0, 1).normalize();
                Tech.push(target, pull.multiply(target instanceof PlayerEntity ? .32 : .63).add(0, .12, 0));
                target.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 14, 0));
            }
            case GREAT_SERPENT -> {
                target.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 22, 1));
                Fx.shadow(world, center, form.color, 1.5f, 9, 2);
            }
            case MAHORAGA -> Tech.knockFrom(target, getPos(), .65, .21);
            default -> {}
        }
        Fx.creatureHit(world, this, target, form.color, form == ShadowKind.MAHORAGA ? 1.8f : .95f);
        AudioEngine.impact(world, center, form.id);
    }

    private boolean hit(LivingEntity target, float raw) {
        if (!attackable(target, true)) return false;
        if (ShadowFloor.coversTarget(owner, this) && ShadowFloor.coversTarget(owner, target)) raw *= 1.12f;
        var source = getDamageSources().indirectMagic(this, owner);
        var hit = CombatSystem.hit(target, owner, source, raw, CombatSystem.Kind.CURSED, true);
        if (hit.healthLost() <= 0) return false;
        confirmedComboHit(target);
        return true;
    }

    private void scatter(ServerWorld world) {
        Vec3d center = getPos();
        if (squaredDistanceTo(owner) > 9 * 9 || !canSee(owner)) return;
        owner.addStatusEffect(new StatusEffectInstance(StatusEffects.INVISIBILITY, 45, 0, false, false, true));
        owner.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 46, 0, false, false, true));
        int attracted = 0;
        for (HostileEntity mob : world.getEntitiesByClass(HostileEntity.class, getBoundingBox().expand(7),
            e -> e.getTarget() == owner && !(e instanceof JogoEntity))) {
            if (!attackable(mob, true) || !mob.canSee(this)) continue;
            mob.setTarget(this);
            if (++attracted == 5) break;
        }
        Tech.particle(world, ParticleTypes.CLOUD, center.add(0, .35, 0), 24, 1.8, .04);
        Fx.shadow(world, center, kind().color, 4f, 18, 2);
        AudioEngine.impact(world, center, kind().id);
    }

    private Vec3d trace(ServerWorld world, Vec3d start, double distance) {
        Vec3d end = start.add(facing.multiply(distance));
        if (!TenShadows.loaded(world, new Box(start, end).expand(.2))) return start;
        Vec3d impact = world.raycast(new RaycastContext(start, end, RaycastContext.ShapeType.COLLIDER,
            RaycastContext.FluidHandling.NONE, this)).getPos();
        // One exact block ray, a bounded barrier sweep; no block or fluid modification.
        double length = start.distanceTo(impact);
        Vec3d previous = start;
        for (double d = .5; d <= length + .5; d += .5) {
            Vec3d next = start.add(facing.multiply(Math.min(d, length)));
            if (DomainManager.blockProjectile(world, previous, next, this, 0f)) return previous;
            previous = next;
        }
        return impact;
    }

    private void torrent(ServerWorld world) {
        Vec3d start = getPos().add(0, 1.07, 0), end = trace(world, start, 13);
        if (start.squaredDistanceTo(end) < .20) return;
        beam(world, start, end.subtract(start), 15);
        Tech.particle(world, ParticleTypes.SPLASH, start.lerp(end, .65), 29, 1.4, .08);
        AudioEngine.impact(world, start, kind().id);
        int applied = 0;
        for (LivingEntity target : world.getEntitiesByClass(LivingEntity.class, new Box(start, end).expand(1.1),
            living -> attackable(living, true))) {
            Box box = target.getBoundingBox().expand(.92, .37, .92);
            if (!box.contains(start) && box.raycast(start, end).isEmpty()) continue;
            if (!hit(target, 13f)) continue;
            Tech.push(target, facing.multiply(target instanceof PlayerEntity ? .60 : .90).add(0, .14, 0));
            if (++applied == 5) break;
        }
    }

    /** BEAM's scale is length, unlike the authored thickness of YUTA_TRACE. */
    private void beam(ServerWorld world, Vec3d start, Vec3d displacement, int ticks) {
        double length = displacement.length();
        if (length > .02) Fx.send(world, Fx.BEAM, start, displacement.multiply(1 / length),
            kind().color, (float) length, ticks, 0);
    }

    private void mend(ServerWorld world) {
        if (squaredDistanceTo(owner) > 6 * 6 || !canSee(owner)) return;
        Vec3d at = getPos().add(0, .24, 0);
        Vec3d end = owner.getPos().add(0, .8, 0);
        Fx.send(world, Fx.YUTA_TRACE, at, end.subtract(at), kind().color, .23f, 12, 0);
        Fx.send(world, Fx.RING, at, kind().color, 3.9f, 15);
        owner.heal(4f);
        if (age == 22) {
            if (!owner.removeStatusEffect(StatusEffects.POISON)) owner.removeStatusEffect(StatusEffects.WITHER);
        }
        AudioEngine.impact(world, at, kind().id);
    }

    private void charge(ServerWorld world) {
        if (oxStopped) return;
        if (age == 8) {
            action("attack");
            Vec3d start = getPos().add(0, .12, 0);
            Vec3d lane = trace(world, start, 15).subtract(start);
            beam(world, start, lane, 16);
            Tech.sound(world, start, SoundEvents.ENTITY_RAVAGER_ROAR, .85f, .92f);
        }
        if (age < 22 || age > 45) return;
        setVelocity(Vec3d.ZERO);
        Vec3d start = getPos();
        Vec3d step = facing.multiply(.28 + Math.min(.60, oxDistance * .045));
        Box next = getBoundingBox().offset(step);
        Vec3d feet = start.add(step);
        if (!TenShadows.loaded(world, next) || !DomainManager.canMoveTo(this, feet)
            || !world.getWorldBorder().contains(next)
            || world.raycast(new RaycastContext(feet.add(0, .10, 0), feet.add(0, -.45, 0),
                RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, this)).getType() != HitResult.Type.BLOCK) {
            stopOx();
            return;
        }
        Box contact = getBoundingBox().stretch(step).expand(.12, .02, .12);
        move(MovementType.SELF, step);
        double moved = getPos().subtract(start).dotProduct(facing);
        if (moved < .025) { stopOx(); return; }
        oxDistance += moved;
        LivingEntity front = null;
        double closest = Double.POSITIVE_INFINITY;
        for (LivingEntity target : world.getEntitiesByClass(LivingEntity.class, contact, e -> attackable(e, true))) {
            double projection = target.getPos().subtract(start).dotProduct(facing);
            if (projection < -.3 || projection >= closest) continue;
            front = target;
            closest = projection;
        }
        if (front != null) {
            if (hit(front, ShadowRules.oxPower(oxDistance))) {
                Tech.push(front, facing.multiply(front instanceof PlayerEntity ? .73 : 1.10).add(0, .26, 0));
                Fx.creatureHit(world, this, front, kind().color, 1.65f);
                AudioEngine.impact(world, getPos(), kind().id);
            }
            stopOx(); // no piercing through a blocked/parried target
        }
        if (horizontalCollision || oxDistance >= 15) stopOx();
        else if (age % 3 == 0) Fx.shadow(world, getPos(), kind().color, .9f, 6, 3);
    }

    private void faceHorizontal(Vec3d direction) {
        if (direction.x * direction.x + direction.z * direction.z < 1e-8) return;
        float yaw = (float) MathHelper.atan2(-direction.x, direction.z) * MathHelper.DEGREES_PER_RADIAN;
        setYaw(yaw);
        setBodyYaw(yaw);
        setHeadYaw(yaw);
    }

    private void stopOx() { oxStopped = true; setVelocity(Vec3d.ZERO); }

    @Override public boolean damage(DamageSource source, float amount) {
        if (getWorld() instanceof ServerWorld && validOwner() && source.getAttacker() instanceof LivingEntity attacker) {
            if (attacker == owner || Tech.isAlly(owner, attacker) || owner.isTeammate(attacker)
                || (attacker instanceof PlayerEntity player &&
                    (!owner.getServerWorld().getServer().isPvpEnabled() || !owner.shouldDamagePlayer(player)))) return false;
        }
        ShadowRules.Phenomenon category = phenomenon(source);
        float before = getHealth();
        boolean applied = super.damage(source, adaptation == null ? amount : amount * adaptation.multiplier(category));
        if (applied && before > getHealth() && adaptation != null && isAlive() && validOwner()
            && adaptation.observe(category, getWorld().getTime())) {
            dataTracker.set(WHEEL, adaptation.wheelStep());
            action("turn");
            if (getWorld() instanceof ServerWorld world) {
                Vec3d wheel = getPos().add(0, getHeight() + .22, 0);
                Fx.send(world, Fx.RING, wheel, kind().color, 1.4f, 10);
                Tech.sound(world, wheel, SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, .9f, 1.18f);
                owner.sendMessage(Text.translatable("msg.cursedtech.shadow_adapt",
                    Text.translatable("msg.cursedtech.shadow_adapt." + category.name().toLowerCase(java.util.Locale.ROOT)),
                    adaptation.percent(category)).formatted(Formatting.GOLD), true);
            }
        }
        return applied;
    }

    private static ShadowRules.Phenomenon phenomenon(DamageSource source) {
        if (source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY)) return null;
        if (source.isIn(DamageTypeTags.IS_EXPLOSION)) return ShadowRules.Phenomenon.EXPLOSION;
        if (source.isIn(DamageTypeTags.IS_FIRE)) return ShadowRules.Phenomenon.HEAT;
        if (source.isIn(DamageTypeTags.IS_PROJECTILE) || source.getSource() instanceof TechniqueProjectileEntity)
            return ShadowRules.Phenomenon.PROJECTILE;
        if (source.isOf(DamageTypes.MAGIC) || source.isOf(DamageTypes.INDIRECT_MAGIC)) return ShadowRules.Phenomenon.TECHNIQUE;
        return source.getAttacker() instanceof LivingEntity ? ShadowRules.Phenomenon.MELEE : null;
    }

    private static String clip(ShadowKind form, String name) { return "animation." + form.id + "." + name; }

    private void action(String name) { triggerAnim("action", variantName() + "_" + name); }

    @Override public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "movement", 2, state ->
            state.setAndContinue((state.isMoving() ? WALK : IDLE)[kind().ordinal()])));
        var action = new AnimationController<>(this, "action", 0, state -> PlayState.STOP);
        for (var form : FORMS) for (String name : new String[]{"appear", "attack", "turn", "vanish"})
            action.triggerableAnim(form.id + "_" + name, RawAnimation.begin().thenPlay(clip(form, name)));
        controllers.add(action);
    }

    @Override public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }
}

