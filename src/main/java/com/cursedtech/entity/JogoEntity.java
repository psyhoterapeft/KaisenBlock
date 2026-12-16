package com.cursedtech.entity;

import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;
import net.minecraft.entity.Entity;
import com.cursedtech.Fx;
import com.cursedtech.Scheduler;
import com.cursedtech.combat.CombatSystem;
import com.cursedtech.combat.CombatRhythm;
import com.cursedtech.domain.DomainManager;
import com.cursedtech.domain.CoffinRules;
import com.cursedtech.audio.AudioEngine;
import com.cursedtech.combat.DestructionEngine;
import com.cursedtech.domain.DomainEngine;
import java.util.UUID;
import com.cursedtech.Tech;
import com.cursedtech.registry.ModEntities;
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
import net.minecraft.entity.boss.BossBar;
import net.minecraft.entity.boss.ServerBossBar;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/** Jogo - volcano cursed spirit boss. */
public class JogoEntity extends HostileEntity implements GeoEntity {
    // ---- GeckoLib animation
    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
    private boolean introPlayed;
    private static final RawAnimation ANIM_IDLE = RawAnimation.begin().thenLoop("animation.jogo.idle");
    private static final RawAnimation ANIM_WALK = RawAnimation.begin().thenLoop("animation.jogo.walk");
    private static final RawAnimation ANIM_DEATH = RawAnimation.begin().thenPlayAndHold("animation.jogo.death");
    private static final RawAnimation ANIM_ATTACK = RawAnimation.begin().thenPlay("animation.jogo.attack");
    private static final RawAnimation ANIM_VOLLEY = RawAnimation.begin().thenPlay("animation.jogo.volley");
    private static final RawAnimation ANIM_ERUPTION = RawAnimation.begin().thenPlay("animation.jogo.eruption");
    private static final RawAnimation ANIM_SUMMON = RawAnimation.begin().thenPlay("animation.jogo.summon");
    private static final RawAnimation ANIM_SPAWN = RawAnimation.begin().thenPlay("animation.jogo.spawn");

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "main", 5, state -> {
            // Let the collapse finish before the ordinary entity death lifetime ends.
            if (isDead()) {
                state.getController().transitionLength(0);
                return state.setAndContinue(ANIM_DEATH);
            }
            return state.setAndContinue(state.isMoving() ? ANIM_WALK : ANIM_IDLE);
        }));
        // Melee, volley and summons release on the trigger tick. No extra visual startup.
        controllers.add(new AnimationController<>(this, "action", 0, state ->
            !isDead() && state.getController().isPlayingTriggeredAnimation() ? PlayState.CONTINUE : PlayState.STOP)
            .receiveTriggeredAnimations()
            .triggerableAnim("attack", ANIM_ATTACK)
            .triggerableAnim("volley", ANIM_VOLLEY)
            .triggerableAnim("eruption", ANIM_ERUPTION)
            .triggerableAnim("summon", ANIM_SUMMON)
            .triggerableAnim("spawn", ANIM_SPAWN));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return geoCache;
    }

    private int introRoar;

    private final ServerBossBar bossBar = new ServerBossBar(Text.translatable("entity.cursedtech.jogo"), BossBar.Color.RED, BossBar.Style.NOTCHED_10);
    private int attackTimer = 60;
    private static final int WINDUP = 30;
    private static final float RADIUS = 3.5f;
    private static final int METEOR_WINDUP = 50;
    private static final float METEOR_RADIUS = 7.5f;
    private final JogoBattle battle = new JogoBattle();
    private int warningId;
    private int stepTicks;
    private float stepSide = 1;
    private final UUID[] summons = new UUID[4];

    public JogoEntity(EntityType<? extends HostileEntity> type, World world) {
        super(type, world);
        this.experiencePoints = 120;
    }

    public static DefaultAttributeContainer.Builder createAttributes() {
        return HostileEntity.createHostileAttributes()
            .add(EntityAttributes.GENERIC_MAX_HEALTH, 300.0)
            .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 10.0)
            .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.3)
            .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 48.0)
            .add(EntityAttributes.GENERIC_ARMOR, 10.0)
            .add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 0.8);
    }

    @Override
    protected void initGoals() {
        this.goalSelector.add(0, new SwimGoal(this));
        this.goalSelector.add(2, new MeleeAttackGoal(this, 1.15, true));
        this.goalSelector.add(6, new WanderAroundFarGoal(this, 0.8));
        this.goalSelector.add(7, new LookAtEntityGoal(this, PlayerEntity.class, 16.0f));
        this.goalSelector.add(8, new LookAroundGoal(this));
        this.targetSelector.add(1, new RevengeGoal(this));
        this.targetSelector.add(2, new ActiveTargetGoal<>(this, PlayerEntity.class, true));
    }

    @Override
    protected void mobTick() {
        super.mobTick();
        bossBar.setPercent(getHealth() / getMaxHealth());
        if (!(getWorld() instanceof ServerWorld sw)) return;
        if (!introPlayed) {
            introPlayed = true;
            intro(sw);
        }
        if (introRoar > 0 && --introRoar == 0) introRoar(sw);
        int phase = phase();
        if (battle.advance(phase)) {
            bossBar.setColor(phase == 2 ? BossBar.Color.YELLOW : BossBar.Color.RED);
            Fx.send(sw, Fx.RING, getPos().add(0, .1, 0), 0xFF941D, 4f, 16);
            Tech.sound(sw, getPos(), SoundEvents.ENTITY_BLAZE_AMBIENT, 1.6f, .65f);
            attackTimer = Math.min(attackTimer, 12);
        }
        LivingEntity target = getTarget();
        if (!Tech.alive(target) || target.getWorld() != sw || target.isSpectator()) return;
        if (attackTimer > 0) attackTimer--;
        if (warningId != 0 || CombatRhythm.staggered(this)) {
            getNavigation().stop();
            return;
        }
        // Strafe during recovery rather than path-finding a fresh destination every tick.
        if (stepTicks > 0) {
            stepTicks--;
            if (squaredDistanceTo(target) < 14 * 14) {
                getNavigation().stop();
                getLookControl().lookAt(target, 35, 35);
                getMoveControl().strafeTo(squaredDistanceTo(target) < 16 ? -.8f : .15f, stepSide);
            }
        }
        if (attackTimer > 0 || battle.busy(sw.getTime()) || !reachableTarget(target)) return;
        boolean openSky = phase == 3 && battle.meteorCooldown(sw.getTime()) == 0 && clearSky(sw, target.getPos());
        boolean coffinTarget = CoffinRules.aimable(phase, squaredDistanceTo(target))
            && battle.canCoffin(sw.getTime()) && DomainManager.canOpenCoffin(this);
        var move = battle.next(phase, sw.getTime(), random.nextInt(10), hasSummonRoom(sw), openSky, coffinTarget);
        attackTimer = switch (phase) {
            case 1 -> 66 + random.nextInt(25);
            case 2 -> 43 + random.nextInt(15);
            default -> 34 + random.nextInt(12);
        };
        stepTicks = phase * 5 + 2;
        stepSide = -stepSide;
        switch (move) {
            case VOLLEY -> volley(sw, target, phase == 1 ? 3 : 5);
            case ERUPTION -> eruption(sw, target);
            case SUMMON -> summon(sw);
            case SWARM -> swarm(sw, target);
            case METEOR -> meteor(sw, target);
            case COFFIN -> coffin(sw, target);
        }
    }

    /** Health is already tracked by Minecraft. No extra per-tick boss packet. */
    public int phase() {
        float hp = getHealth() / getMaxHealth();
        return hp <= 1f/3f ? 3 : hp <= 2f/3f ? 2 : 1;
    }

    private boolean occupied(ServerWorld world, int slot) {
        UUID id = summons[slot];
        return id != null && world.getEntity(id) instanceof CursedSpiritEntity current
            && current.isAlive() && getUuid().equals(current.summoner());
    }

    private boolean hasSummonRoom(ServerWorld world) {
        for (int i = 0; i < summons.length; i++) if (!occupied(world, i)) return true;
        return false;
    }

    /** Re-check on dispatch: the target can be removed or a barrier raised after AI selection. */
    private boolean mayBegin(ServerWorld world) {
        return getWorld() == world && Tech.alive(this) && warningId == 0 && !battle.burnedOut(world.getTime());
    }

    private boolean reachableTarget(Entity target) {
        return Tech.alive(target) && target.getWorld() == getWorld() && !target.isSpectator()
            && !Tech.isAlly(this, target) && !DomainEngine.separates(this, target);
    }

    private void volley(ServerWorld sw, LivingEntity target, int count) {
        if (!mayBegin(sw) || !reachableTarget(target)) return;
        battle.commit(sw.getTime(), JogoBattle.Move.VOLLEY, 13);
        triggerAnim("action", "volley");
        // Launch from the visible face, not a full block beyond it (which could tunnel through cover).
        Vec3d eye = getEyePos();
        Vec3d to = target.getEyePos().subtract(eye).normalize();
        Vec3d muzzle = eye.add(to.multiply(.44));
        if (DomainManager.blockProjectile(sw, eye, muzzle, this, 0)
            || sw.raycast(new net.minecraft.world.RaycastContext(eye, muzzle,
                net.minecraft.world.RaycastContext.ShapeType.COLLIDER,
                net.minecraft.world.RaycastContext.FluidHandling.NONE, this)).getType()
                != net.minecraft.util.hit.HitResult.Type.MISS) muzzle = eye;
        float heat = fireMultiplier(muzzle);
        for (int i = 0; i < count; i++) {
            float spread = (i - (count - 1) / 2f) * 0.12f;
            TechniqueProjectileEntity.shoot(this, TechniqueProjectileEntity.FIRE, muzzle, to.rotateY(spread), 1.3, 0.7f * heat, 7f * heat, 50);
        }
        Tech.sound(sw, eye, SoundEvents.ENTITY_BLAZE_SHOOT, 1.5f, 0.6f);
    }

    void eruption(ServerWorld sw, LivingEntity target) {
        eruption(sw, target, phase() >= 2);
    }

    private void eruption(ServerWorld sw, LivingEntity target, boolean pair) {
        if (!mayBegin(sw) || !reachableTarget(target)) return;
        Vec3d at = target.getPos();
        int id = Fx.warning(sw, Fx.ERUPTION_WARNING, at, RADIUS, WINDUP);
        if (id == 0) {
            attackTimer = 5; // No blind hit when all reservations were used this tick.
            return;
        }
        battle.commit(sw.getTime(), JogoBattle.Move.ERUPTION, pair ? 43 : 40);
        triggerAnim("action", "eruption");
        warningId = id;
        Tech.particle(sw, ParticleTypes.LAVA, at, 15, 1.2, 0);
        AudioEngine.impact(sw, at, "jogo_rumble");
        Scheduler.later(WINDUP, () -> {
            if (!finishWarning(sw, id, at)) return;
            float heat = fireMultiplier(at);
            Fx.send(sw, Fx.PILLAR, at, Vec3d.ZERO, heat > 1 ? 0xFF9B2A : 0xFF5A00, 1.8f * heat, 30, 0);
            Fx.shake(sw, at, 2f, 15, 20);
            AudioEngine.impact(sw, at, "jogo");
            // Terrain only. A vanilla explosion also applies velocity, even on a rejected hit.
            DestructionEngine.impact(sw, this, at, 2, DestructionEngine.Profile.FIRE);
            for (LivingEntity e : Tech.around(sw, at, RADIUS, this)) {
                if (!DomainManager.blockProjectile(sw, at, e.getPos(), this, 0)) strike(e);
            }
            // Let the authored 40-tick cast finish. The next fixed site needs a *new* full warning.
            if (pair) Scheduler.later(12, () -> {
                if (!mayBegin(sw) || !reachableTarget(target) || CombatRhythm.staggered(this)
                    || squaredDistanceTo(target) > 48 * 48) return;
                eruption(sw, target, false);
            });
        });
    }

    void swarm(ServerWorld sw, LivingEntity target) {
        if (phase() < 2 || !mayBegin(sw) || !reachableTarget(target)) return;
        boolean spawned = false;
        for (int lane = -1; lane <= 1; lane++) spawned |= EmberInsectEntity.spawn(sw, this, target, lane);
        if (!spawned) {
            attackTimer = 8;
            return;
        }
        battle.commit(sw.getTime(), JogoBattle.Move.SWARM, 24);
        triggerAnim("action", "summon");
        Tech.sound(sw, getEyePos(), SoundEvents.ENTITY_BEE_LOOP_AGGRESSIVE, 1.15f, 1.25f);
    }

    private boolean clearSky(ServerWorld sw, Vec3d at) {
        return sw.isSkyVisible(BlockPos.ofFloored(at).up())
            && !DomainManager.blockProjectile(sw, at.add(0, 28, 0), at, this, 0);
    }

    void meteor(ServerWorld sw, LivingEntity target) {
        if (phase() < 3 || !mayBegin(sw) || !reachableTarget(target)
            || battle.meteorCooldown(sw.getTime()) > 0) return;
        Vec3d at = target.getPos();
        if (!clearSky(sw, at)) return;
        int id = Fx.warning(sw, Fx.METEOR_WARNING, at, METEOR_RADIUS, METEOR_WINDUP);
        if (id == 0) {
            battle.retryLater(sw.getTime());
            attackTimer = 5;
            return;
        }
        warningId = id;
        battle.commit(sw.getTime(), JogoBattle.Move.METEOR, METEOR_WINDUP + 10);
        AudioEngine.impact(sw, at, "jogo_rumble");
        // Keep the author's release pose aligned to impact without resampling any animation.
        Scheduler.later(METEOR_WINDUP - WINDUP, () -> {
            if (warningId != id || !Fx.isWarningActive(sw, id) || !Tech.alive(this) || getWorld() != sw) return;
            triggerAnim("action", "eruption");
            Tech.sound(sw, at.add(0, 12, 0), SoundEvents.ENTITY_BLAZE_SHOOT, 1.8f, .52f);
        });
        Scheduler.later(METEOR_WINDUP, () -> {
            if (!finishWarning(sw, id, at) || !clearSky(sw, at)) return;
            AudioEngine.impact(sw, at, "jogo");
            Fx.send(sw, Fx.RING, at.add(0,.12,0), 0xFFAB54, METEOR_RADIUS, 14);
            Fx.send(sw, Fx.PILLAR, at, Vec3d.ZERO, 0xFF5100, 3f, 22, 0);
            Fx.shake(sw, at, 1.6f, 14, 30);
            Tech.particle(sw, ParticleTypes.LARGE_SMOKE, at.add(0,1.3,0), 25, 2.8, .18);
            Tech.particle(sw, ParticleTypes.FLAME, at.add(0,.5,0), 26, 2.2, .15);
            DestructionEngine.impact(sw, this, at, 3, DestructionEngine.Profile.FIRE);
            for (LivingEntity e : Tech.around(sw, at, METEOR_RADIUS, this)) {
                if (e instanceof CursedSpiritEntity || DomainManager.blockProjectile(sw, at, e.getPos(), this, 0)) continue;
                var hit = CombatSystem.hit(e, this, getDamageSources().indirectMagic(this, this),
                    24f, CombatSystem.Kind.CURSED, true);
                if (hit.applied() && e.isAlive()) {
                    e.setOnFireFor(5f);
                    Tech.knockFrom(e, at, .95, .7);
                }
            }
        });
    }

    /** Fifty-tick meteors and thirty-tick domain preparations share the same single warning slot. */
    void coffin(ServerWorld world, LivingEntity target) {
        long now = world.getTime();
        if (!mayBegin(world) || !battle.canCoffin(now) || battle.busy(now) || !DomainManager.canOpenCoffin(this)
            || !reachableTarget(target) || !CoffinRules.aimable(phase(), squaredDistanceTo(target))) return;
        Vec3d at = getPos();
        int id = Fx.warning(world, Fx.ERUPTION_WARNING, at, (float)CoffinRules.RADIUS, CoffinRules.CAST_TICKS);
        if (id == 0) {
            battle.abortCoffin(now);
            attackTimer = 8;
            return;
        }
        warningId = id;
        battle.commit(now, JogoBattle.Move.COFFIN, CoffinRules.CAST_TICKS + 10);
        triggerAnim("action", "eruption");
        AudioEngine.impact(world, at, "jogo_rumble");
        Scheduler.later(CoffinRules.CAST_TICKS, () -> {
            if (!finishWarning(world, id, at)) return;
            double inner = CoffinRules.RADIUS - .65;
            if (CombatRhythm.staggered(this) || !reachableTarget(target) || target.squaredDistanceTo(at) > inner * inner
                || DomainManager.openCoffin(this, at) == null) {
                battle.abortCoffin(world.getTime());
                return;
            }
            battle.completeCoffin();
            // The first thirty-two ticks visibly kindle the field before unavoidable heat contact.
            attackTimer = Math.max(attackTimer, CoffinRules.IGNITION_TICKS);
        });
    }

    /** Invoked by the shared manager on expiry, clash defeat or the Inverted Spear. */
    public void onCoffinCollapsed(ServerWorld world) {
        if (getWorld() != world || !Tech.alive(this)) return;
        cancelWarning(world);
        battle.burnout(world.getTime());
        attackTimer = Math.max(attackTimer, CoffinRules.BURNOUT_TICKS);
    }

    float fireMultiplier(Vec3d at) { return CoffinRules.enhancement(DomainManager.coffinEmpowers(this, at)); }

    void strike(LivingEntity e) {
        if (e instanceof CursedSpiritEntity) return;
        var hit = CombatSystem.hit(e, this, getDamageSources().mobAttack(this), 14f * fireMultiplier(e.getPos()), CombatSystem.Kind.CURSED, true);
        if (!hit.applied() || !e.isAlive()) return;
        e.setOnFireFor(6f);
        Tech.push(e, new Vec3d(0, 1, 0));
    }

    /** Missing, cancelled or orphaned warnings can never turn into an invisible hit. */
    private boolean finishWarning(ServerWorld world, int id, Vec3d at) {
        if (warningId != id) return false;
        boolean active = Fx.isWarningActive(world, id);
        cancelWarning(world);
        return active && Tech.alive(this) && getWorld() == world
            && !DomainManager.blockProjectile(world, getPos(), at, this, 0f);
    }

    private void cancelWarning(ServerWorld world) {
        if (warningId == 0) return;
        Fx.cancelWarning(world, warningId);
        warningId = 0;
    }

    /** Boss entrance: Jogo bursts out of the ground in a column of fire. */
    private void intro(ServerWorld sw) {
        battle.recover(sw.getTime(), 48);
        triggerAnim("action", "spawn");
        attackTimer = Math.max(attackTimer, 60);
        introRoar = 38;
        Vec3d c = getPos();
        Fx.send(sw, Fx.RING, c.add(0, 0.1, 0), 0xFF5A00, 5f, 36);
        Fx.send(sw, Fx.PILLAR, c, Vec3d.ZERO, 0xFF5A00, 2.2f, 34, 0);
        Fx.shake(sw, c, 1.6f, 30, 28);
        Tech.particle(sw, ParticleTypes.LAVA, c.add(0, 0.5, 0), 40, 1.2, 0.2);
        Tech.particle(sw, ParticleTypes.LARGE_SMOKE, c.add(0, 1, 0), 50, 1.4, 0.05);
        AudioEngine.impact(sw, c, "jogo_rumble");
    }

    private void introRoar(ServerWorld sw) {
        Vec3d c = getPos();
        Fx.send(sw, Fx.RING, c.add(0, 0.2, 0), 0xFFAA33, 7f, 24);
        Fx.shake(sw, c, 2f, 12, 28);
        Tech.particle(sw, ParticleTypes.FLAME, c.add(0, 2.5, 0), 60, 1.0, 0.15);
        AudioEngine.impact(sw, c, "jogo");
    }

    void summon(ServerWorld sw) {
        if (!mayBegin(sw)) return;
        int spawned = 0;
        for (int i = 0; i < summons.length && spawned < 2; i++) {
            if (occupied(sw, i)) continue;
            CursedSpiritEntity s = ModEntities.CURSED_SPIRIT.create(sw);
            if (s == null) continue;
            double a = random.nextDouble() * Math.PI * 2;
            s.refreshPositionAndAngles(getX() + Math.cos(a) * 3, getY(), getZ() + Math.sin(a) * 3, getYaw(), 0);
            s.setTarget(getTarget());
            s.bind(this, i);
            if (!sw.spawnEntity(s)) continue;
            summons[i] = s.getUuid();
            spawned++;
            Tech.particle(sw, ParticleTypes.SQUID_INK, s.getPos().add(0, 1, 0), 30, 0.5, 0.05);
        }
        if (spawned == 0) {
            if (getTarget() != null && getTarget().isAlive()) volley(sw, getTarget(), 3);
            return;
        }
        battle.commit(sw.getTime(), JogoBattle.Move.SUMMON, 24);
        triggerAnim("action", "summon");
        Tech.sound(sw, getPos(), SoundEvents.ENTITY_EVOKER_PREPARE_SUMMON, 1.5f, 0.7f);
    }

    boolean owns(int slot, UUID spirit) {
        return slot >= 0 && slot < summons.length && spirit.equals(summons[slot]);
    }

    /** A loaded spirit in an adjacent non-ticking chunk cannot be left waiting for its own tick.
     * Only touch these four UUIDs, never load chunks or clear a roster being saved for chunk unload. */
    private void dismissSummons(ServerWorld world) {
        for (int i = 0; i < summons.length; i++) {
            UUID id = summons[i];
            summons[i] = null;
            if (id != null && world.getEntity(id) instanceof CursedSpiritEntity spirit
                && getUuid().equals(spirit.summoner())) spirit.discard();
        }
    }

    @Override
    public void remove(RemovalReason reason) {
        if (getWorld() instanceof ServerWorld world) {
            cancelWarning(world);
            DomainManager.closeOwned(this, false);
            if (reason.shouldDestroy() || reason == RemovalReason.CHANGED_DIMENSION) dismissSummons(world);
        }
        super.remove(reason);
    }

    @Override
    public void onStartedTrackingBy(ServerPlayerEntity player) {
        super.onStartedTrackingBy(player);
        bossBar.addPlayer(player);
        if (warningId != 0) Fx.replayWarning(player, warningId);
    }

    @Override
    public void onStoppedTrackingBy(ServerPlayerEntity player) {
        super.onStoppedTrackingBy(player);
        bossBar.removePlayer(player);
    }

    @Override
    public void onDeath(DamageSource source) {
        if (getWorld() instanceof ServerWorld world) {
            cancelWarning(world);
            DomainManager.closeOwned(this, false);
            dismissSummons(world);
        }
        super.onDeath(source);
        if (!getWorld().isClient) {
            dropStack(new ItemStack(Items.DIAMOND, 3));
            dropStack(new ItemStack(Items.BLAZE_ROD, 4));
        }
    }

    @Override
    public boolean canImmediatelyDespawn(double distanceSquared) {
        return false;
    }

    @Override
    public boolean handleFallDamage(float fallDistance, float damageMultiplier, DamageSource damageSource) {
        return false;
    }

    @Override
    public void readCustomDataFromNbt(NbtCompound nbt) {
        super.readCustomDataFromNbt(nbt);
        if (hasCustomName()) bossBar.setName(getDisplayName());
        introPlayed = nbt.getBoolean("CtIntro");
        battle.restoreCooldown(getWorld().getTime(), nbt.getInt("CtMeteorCooldown"));
        battle.restoreCoffin(nbt.getBoolean("CtCoffinUsed"));
        for (int i = 0; i < summons.length; i++)
            summons[i] = nbt.containsUuid("CtSpirit" + i) ? nbt.getUuid("CtSpirit" + i) : null;
    }

    @Override
    public void writeCustomDataToNbt(NbtCompound nbt) {
        super.writeCustomDataToNbt(nbt);
        nbt.putBoolean("CtIntro", true);
        nbt.putInt("CtMeteorCooldown", battle.meteorCooldown(getWorld().getTime()));
        nbt.putBoolean("CtCoffinUsed", battle.coffinUsed());
        for (int i = 0; i < summons.length; i++)
            if (summons[i] != null) nbt.putUuid("CtSpirit" + i, summons[i]);
    }

    @Override
    public boolean tryAttack(Entity target) {
        if (!(getWorld() instanceof ServerWorld sw) || !mayBegin(sw) || !reachableTarget(target)) return false;
        if (battle.busy(sw.getTime()) || CombatRhythm.staggered(this)) return false;
        battle.recover(sw.getTime(), 9);
        triggerAnim("action", "attack");
        boolean hit = super.tryAttack(target);
        if (hit && target instanceof LivingEntity living) {
            Fx.creatureHit(sw, this, living, 0xFF7931, 1.0f);
        }
        return hit;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.ENTITY_BLAZE_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.ENTITY_BLAZE_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.ENTITY_BLAZE_DEATH;
    }
}
