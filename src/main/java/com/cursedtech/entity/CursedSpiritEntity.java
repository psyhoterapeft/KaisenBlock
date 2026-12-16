package com.cursedtech.entity;

import com.cursedtech.Fx;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;
import net.minecraft.entity.Entity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.ai.goal.ActiveTargetGoal;
import net.minecraft.entity.ai.goal.LookAroundGoal;
import net.minecraft.entity.ai.goal.LookAtEntityGoal;
import net.minecraft.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.entity.ai.goal.RevengeGoal;
import net.minecraft.entity.ai.goal.SwimGoal;
import net.minecraft.entity.ai.goal.WanderAroundFarGoal;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.passive.IronGolemEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.world.World;

/** A grade-2 cursed spirit used for testing techniques. */
public class CursedSpiritEntity extends HostileEntity implements GeoEntity {
    // ---- GeckoLib animation
    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
    private boolean introPlayed;
    private java.util.UUID summoner;
    private int slot;

    void bind(JogoEntity owner, int slot) {
        summoner = owner.getUuid();
        this.slot = slot;
    }

    java.util.UUID summoner() { return summoner; }
    private static final RawAnimation ANIM_IDLE = RawAnimation.begin().thenLoop("animation.cursed_spirit.idle");
    private static final RawAnimation ANIM_WALK = RawAnimation.begin().thenLoop("animation.cursed_spirit.walk");
    private static final RawAnimation ANIM_DEATH = RawAnimation.begin().thenPlayAndHold("animation.cursed_spirit.death");
    private static final RawAnimation ANIM_ATTACK = RawAnimation.begin().thenPlay("animation.cursed_spirit.attack");
    private static final RawAnimation ANIM_SPAWN = RawAnimation.begin().thenPlay("animation.cursed_spirit.spawn");

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "main", 5, state -> {
            if (isDead()) return state.setAndContinue(ANIM_DEATH);
            return state.setAndContinue(state.isMoving() ? ANIM_WALK : ANIM_IDLE);
        }));
        controllers.add(new AnimationController<>(this, "action", 2, state -> PlayState.STOP)
            .triggerableAnim("attack", ANIM_ATTACK)
            .triggerableAnim("spawn", ANIM_SPAWN));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return geoCache;
    }

    public CursedSpiritEntity(EntityType<? extends HostileEntity> type, World world) {
        super(type, world);
        this.experiencePoints = 12;
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return HostileEntity.createHostileAttributes()
            .add(EntityAttributes.GENERIC_MAX_HEALTH, 40.0)
            .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 6.0)
            .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.28)
            .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 32.0)
            .add(EntityAttributes.GENERIC_ARMOR, 4.0);
    }

    @Override
    protected void initGoals() {
        this.goalSelector.add(0, new SwimGoal(this));
        this.goalSelector.add(2, new MeleeAttackGoal(this, 1.1, false));
        this.goalSelector.add(6, new WanderAroundFarGoal(this, 0.9));
        this.goalSelector.add(7, new LookAtEntityGoal(this, PlayerEntity.class, 10.0f));
        this.goalSelector.add(8, new LookAroundGoal(this));
        this.targetSelector.add(1, new RevengeGoal(this));
        this.targetSelector.add(2, new ActiveTargetGoal<>(this, PlayerEntity.class, true));
        this.targetSelector.add(3, new ActiveTargetGoal<>(this, IronGolemEntity.class, true));
    }

    @Override
    public void tick() {
        // A previously unloaded spirit may no longer own its slot. Never load a chunk to look it up.
        if (summoner != null && getWorld() instanceof ServerWorld sw) {
            Entity owner = sw.getEntity(summoner);
            if (!(owner instanceof JogoEntity jogo) || !jogo.isAlive() || !jogo.owns(slot, getUuid())) {
                discard();
                return;
            }
        }
        super.tick();
        World w = getWorld();
        if (!introPlayed && w instanceof ServerWorld introWorld) {
            introPlayed = true;
            triggerAnim("action", "spawn");
            com.cursedtech.Fx.send(introWorld, com.cursedtech.Fx.RING, getPos().add(0, 0.05, 0), 0x2A1240, 2.2f, 18);
            com.cursedtech.Tech.particle(introWorld, ParticleTypes.SQUID_INK, getPos().add(0, 0.3, 0), 30, 0.6, 0.05);
            com.cursedtech.Tech.sound(introWorld, getPos(), SoundEvents.ENTITY_WARDEN_DIG, 0.7f, 1.5f);
        }
        if (w.isClient && random.nextFloat() < 0.35f) {
            w.addParticle(ParticleTypes.SQUID_INK, getParticleX(0.6), getRandomBodyY(), getParticleZ(0.6), 0, 0.02, 0);
        }
    }

    @Override
    public boolean tryAttack(Entity target) {
        triggerAnim("action", "attack");
        boolean hit = super.tryAttack(target);
        if (hit && target instanceof LivingEntity living && getWorld() instanceof ServerWorld world) {
            Fx.creatureHit(world, this, living, 0x9C63CF, 0.75f);
        }
        return hit;
    }

    @Override
    public void writeCustomDataToNbt(NbtCompound nbt) {
        super.writeCustomDataToNbt(nbt);
        nbt.putBoolean("CtIntro", true);
        if (summoner != null) {
            nbt.putUuid("CtSummoner", summoner);
            nbt.putInt("CtSlot", slot);
        }
    }

    @Override
    public void readCustomDataFromNbt(NbtCompound nbt) {
        super.readCustomDataFromNbt(nbt);
        introPlayed = nbt.getBoolean("CtIntro");
        summoner = nbt.containsUuid("CtSummoner") ? nbt.getUuid("CtSummoner") : null;
        slot = nbt.getInt("CtSlot");
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.ENTITY_ZOMBIE_VILLAGER_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.ENTITY_ZOMBIE_VILLAGER_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.ENTITY_ZOMBIE_VILLAGER_DEATH;
    }

    @Override
    public float getSoundPitch() {
        return 0.6f;
    }
}
