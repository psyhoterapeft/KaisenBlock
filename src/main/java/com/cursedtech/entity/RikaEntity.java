package com.cursedtech.entity;

import com.cursedtech.Fx;
import com.cursedtech.Scheduler;
import com.cursedtech.Tech;
import com.cursedtech.ability.YutaTechniques;
import com.cursedtech.ability.YutaBalance;
import com.cursedtech.domain.DomainManager;
import com.cursedtech.registry.ModParticles;
import com.cursedtech.state.PlayerStates;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

public final class RikaEntity extends MobEntity implements GeoEntity {
    private static final RawAnimation HOVER = RawAnimation.begin().thenLoop("animation.rika.hover");
    private static final RawAnimation FLIGHT = RawAnimation.begin().thenLoop("animation.rika.flight");
    private static final RawAnimation APPEAR = RawAnimation.begin().thenPlay("animation.rika.appear");
    private static final RawAnimation SWIPE = RawAnimation.begin().thenPlay("animation.rika.swipe");
    private static final RawAnimation BEAM = RawAnimation.begin().thenPlay("animation.rika.beam");
    private static final RawAnimation AWAKEN = RawAnimation.begin().thenPlay("animation.rika.awaken");
    private static final RawAnimation ROAR = RawAnimation.begin().thenPlay("animation.rika.roar");
    private static final RawAnimation PROTECT = RawAnimation.begin().thenPlay("animation.rika.protect");
    private static final RawAnimation GRAB = RawAnimation.begin().thenPlay("animation.rika.grab");
    private static final RawAnimation SLAM = RawAnimation.begin().thenPlay("animation.rika.slam");
    private static final RawAnimation HURT = RawAnimation.begin().thenPlay("animation.rika.hurt");
    private static final RawAnimation DEATH = RawAnimation.begin().thenPlayAndHold("animation.rika.death");

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private ServerPlayerEntity owner;
    private int remainingLife;
    private int nextSwipe;
    private int beamTicks;
    private int meleeVariant;
    private int reactionReadyAt;
    private boolean hadTarget;
    private LivingEntity markedTarget;
    private long markedUntil;

    public RikaEntity(EntityType<? extends MobEntity> type, World world) {
        super(type, world);
        setNoGravity(true);
        this.experiencePoints = 0;
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return MobEntity.createMobAttributes()
            .add(EntityAttributes.GENERIC_MAX_HEALTH, YutaBalance.RIKA_HEALTH)
            .add(EntityAttributes.GENERIC_ARMOR, 8.0)
            .add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 0.7);
    }

    public void bind(ServerPlayerEntity player, int lifetime) {
        owner = player;
        remainingLife = lifetime;
        nextSwipe = 12;
        setHealth(getMaxHealth());
    }

    public boolean isBoundTo(Entity player) {
        return owner == player;
    }

    public void markTarget(LivingEntity target){
        if(owner==null||target==null||!YutaBalance.canMark(Tech.alive(target)&&!target.isSpectator(),target.getWorld()==getWorld(),
            target.squaredDistanceTo(owner)<=16*16,Tech.isAlly(owner,target))
            ||com.cursedtech.domain.DomainEngine.separates(owner,target))return;
        if(target instanceof ServerPlayerEntity other&&(!owner.getServer().isPvpEnabled()||!owner.shouldDamagePlayer(other)))return;
        markedTarget=target;markedUntil=getWorld().getTime()+120;
    }

    public void prepareBeam() {
        beamTicks = 19;
        playAction("beam", 23);
    }

    public void releaseMaximumBeam() {
        beamTicks = 19;
        playAction("awaken", 22);
    }

    // Only ambient reactions wait for an action to finish. Never delay combat.
    private void playAction(String name, int ticks) {
        reactionReadyAt = age + ticks;
        triggerAnim("action", name);
    }

    /** Abort only the unreleased beam's movement/animation lock. */
    public void cancelBeam() {
        beamTicks = 0;
        reactionReadyAt = age;
        if (!isRemoved() && isAlive()) stopTriggeredAnim("action", "beam");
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
    public void travel(Vec3d movementInput) {
        if (isLogicalSideForUpdatingMovement()) {
            move(MovementType.SELF, getVelocity());
            updateLimbs(false);
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (!(getWorld() instanceof ServerWorld world) || isDead()) return;
        if (!Tech.alive(owner) || owner.isSpectator() || owner.getWorld() != world
            || !PlayerStates.is(owner, "yuta") || --remainingLife <= 0) {
            dismiss();
            return;
        }
        if (age == 1 && beamTicks == 0) playAction("appear", 18);
        if (age % 5 == 0) {
            Tech.particle(world, ModParticles.SHADOW, getPos().add(0, 1, 0), 2, 0.65, 0.015);
        }

        Vec3d look = Vec3d.fromPolar(0, owner.getYaw());
        Vec3d flank = new Vec3d(-look.z, 0, look.x);
        Vec3d follow = owner.getPos().add(flank.multiply(2.1)).subtract(look.multiply(0.8)).add(0, 0.35, 0);
        // Mirror the flank when terrain or a barrier blocks the usual shoulder.
        // Re-evaluate only on the pursuit cadence rather than every render frame.
        if (age % 8 == 1 || squaredDistanceTo(owner) > 14 * 14) {
            if (!canHover(world, follow)) {
                Vec3d opposite = follow.subtract(flank.multiply(4.2));
                mirrorFlank = canHover(world, opposite);
            } else mirrorFlank = false;
        }
        if (mirrorFlank) follow = follow.subtract(flank.multiply(4.2));
        if (squaredDistanceTo(owner) > 14 * 14 && canHover(world, follow)) {
            requestTeleport(follow.x, follow.y, follow.z);
        }
        // Short, bounded partner pulses; the opening, beam wind-up and parting use the same bond.
        if (age == 1 || (beamTicks > 0 ? beamTicks % 4 == 0 : age % 40 == 0)) {
            bond(world, beamTicks > 0 ? .28f : .12f);
        }

        if (beamTicks > 0) {
            --beamTicks;
            face(Tech.look(owner));
            hoverTo(follow);
            return;
        }
        if (nextSwipe > 0) --nextSwipe;
        LivingEntity target = nearbyHostile(world);
        boolean acquired = target != null && !hadTarget;
        hadTarget = target != null;
        if (target == null) {
            react(false);
            hoverTo(follow);
            face(look);
            return;
        }
        Vec3d toward = target.getPos().subtract(getPos());
        face(toward);
        boolean amplified = DomainManager.owns(owner, DomainManager.Type.SWORDS);
        double reach = amplified ? 4.6 : 3.8;
        if (toward.lengthSquared() > reach * reach) {
            react(acquired);
            hoverTo(target.getPos().add(0, 0.2, 0));
        } else {
            setVelocity(getVelocity().multiply(0.65));
            if (nextSwipe == 0) swipe(world, target, reach, YutaBalance.swipe(amplified));
            else react(acquired);
        }
    }

    private void react(boolean acquired) {
        if (age < reactionReadyAt) return;
        if (hurtTime > 0) playAction("hurt", Math.max(8, hurtTime));
        else if (owner.hurtTime > 0) playAction("protect", 20);
        else if (acquired) playAction("roar", 24);
    }

    private boolean mirrorFlank;

    private boolean canHover(ServerWorld world, Vec3d dest) {
        return DomainManager.canMoveTo(this, dest)
            && world.isSpaceEmpty(this, getBoundingBox().offset(dest.subtract(getPos())));
    }

    private void bond(ServerWorld world, float width) {
        if (!Tech.alive(owner) || owner.getWorld() != world || owner.isSpectator()
            || !PlayerStates.is(owner, "yuta") || squaredDistanceTo(owner) > 12 * 12
            || com.cursedtech.domain.DomainEngine.separates(owner, this) || !canSee(owner)) return;
        Vec3d from = getPos().add(0, getHeight() * .70, 0);
        Vec3d to = owner.getEyePos().add(Tech.look(owner).multiply(beamTicks > 0 ? .7 : .2));
        Fx.send(world, Fx.YUTA_TRACE, from, to.subtract(from), YutaTechniques.RIKA_COLOR, width, 7, 0);
    }

    private LivingEntity nearbyHostile(ServerWorld world) {
        if (squaredDistanceTo(owner) > 16 * 16) return null;
        if(markedTarget!=null){
            LivingEntity marked=markedTarget;
            if(world.getTime()<markedUntil&&YutaBalance.canMark(Tech.alive(marked)&&!marked.isSpectator(),marked.getWorld()==world,
                marked.squaredDistanceTo(owner)<=16*16,Tech.isAlly(owner,marked))
                && !com.cursedtech.domain.DomainEngine.separates(owner,marked)
                && (!(marked instanceof ServerPlayerEntity other)||(owner.getServer().isPvpEnabled()&&owner.shouldDamagePlayer(other)))) {
                if(canSee(marked))return marked;
                return null;
            }
            markedTarget=null;
        }
        if (age % 8 == 1) {
            LivingEntity closest = null;
            double distance = 9 * 9;
            for (HostileEntity candidate : world.getEntitiesByClass(HostileEntity.class, getBoundingBox().expand(9),
                target -> target.isAlive() && !Tech.isAlly(owner, target) && target.squaredDistanceTo(owner) <= 9 * 9)) {
                double current = squaredDistanceTo(candidate);
                if (current < distance && !candidate.isSpectator()
                    && !com.cursedtech.domain.DomainEngine.separates(owner, candidate) && canSee(candidate)) {
                    distance = current;
                    closest = candidate;
                }
            }
            setTarget(closest);
        }
        LivingEntity target = getTarget();
        return Tech.alive(target) && target.getWorld() == world && !target.isSpectator()
            && target.squaredDistanceTo(owner) <= 9 * 9 && !Tech.isAlly(owner,target)
            && !com.cursedtech.domain.DomainEngine.separates(owner,target) && canSee(target) ? target : null;
    }

    private void hoverTo(Vec3d dest) {
        Vec3d delta = dest.subtract(getPos());
        Vec3d motion = getVelocity().lerp(delta.normalize().multiply(Math.min(0.65, delta.length() * 0.30)), 0.30);
        setVelocity(DomainManager.canMoveTo(this, getPos().add(motion)) ? motion : Vec3d.ZERO);
    }

    private void face(Vec3d dir) {
        float yaw = (float) (MathHelper.atan2(-dir.x, dir.z) * MathHelper.DEGREES_PER_RADIAN);
        setYaw(yaw);
        bodyYaw = yaw;
        setHeadYaw(yaw);
    }

    private void swipe(ServerWorld world, LivingEntity target, double reach, float damage) {
        nextSwipe = 20;
        switch (meleeVariant) {
            case 1 -> playAction("grab", 17);
            case 2 -> playAction("slam", 19);
            default -> playAction("swipe", 11);
        }
        meleeVariant = (meleeVariant + 1) % 3;
        Scheduler.later(5, () -> {
            if (!isAlive() || YutaTechniques.activeRika(owner) != this || !Tech.alive(target) || target.getWorld() != world
                || target.isSpectator() || Tech.isAlly(owner, target) || target.squaredDistanceTo(owner) > 16 * 16
                || com.cursedtech.domain.DomainEngine.separates(owner, target)
                || (target instanceof ServerPlayerEntity other && (!world.getServer().isPvpEnabled() || !owner.shouldDamagePlayer(other)))
                || squaredDistanceTo(target) > reach * reach || !canSee(target)
                || DomainManager.blockProjectile(world, getEyePos(), target.getEyePos(), this, 0f)) return;
            Vec3d from = getPos().add(0, 1.15, 0);
            if(Tech.hurt(target,owner,damage)){
                Fx.creatureHit(world, this, target, YutaTechniques.RIKA_COLOR, 1.3f);
                Tech.knockFrom(target,from,.55,.12);
                Fx.yutaAura(world,target.getBoundingBox().getCenter(),YutaTechniques.RIKA_COLOR,.85f,9,3);
            }
            Tech.sound(world, from, SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, 0.9f, 0.62f);
        });
    }

    public void dismiss() {
        if (isRemoved()) return;
        if (getWorld() instanceof ServerWorld world) {
            bond(world, .22f);
            Tech.particle(world, ModParticles.SHADOW, getPos().add(0, 1, 0), 28, 0.85, 0.04);
            Fx.yutaAura(world,getPos(),YutaTechniques.RIKA_COLOR,2.7f,17,4);
        }
        discard();
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "motion", 5, state -> {
            if (isDead()) return state.setAndContinue(DEATH);
            return state.setAndContinue(state.isMoving() ? FLIGHT : HOVER);
        }));
        controllers.add(new AnimationController<>(this, "action", 2, state -> {
            var controller = state.getController();
            var clip = controller.getTriggeredAnimation();
            controller.transitionLength(clip == ROAR || clip == PROTECT ? 2 : 0);
            return clip == null || isDead() ? PlayState.STOP : PlayState.CONTINUE;
        }).receiveTriggeredAnimations()
            .triggerableAnim("appear", APPEAR)
            .triggerableAnim("swipe", SWIPE)
            .triggerableAnim("awaken", AWAKEN)
            .triggerableAnim("roar", ROAR)
            .triggerableAnim("protect", PROTECT)
            .triggerableAnim("grab", GRAB)
            .triggerableAnim("slam", SLAM)
            .triggerableAnim("hurt", HURT)
            .triggerableAnim("beam", BEAM));
    }
}
