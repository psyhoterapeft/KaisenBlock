package com.cursedtech.combat;

import com.cursedtech.Fx;
import com.cursedtech.Tech;
import com.cursedtech.ability.TechniqueEngine;
import com.cursedtech.domain.DomainEngine;
import com.cursedtech.item.CursedClothingItem;
import com.cursedtech.net.AnimationEngine;
import com.cursedtech.state.PlayerStates;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.math.Vec3d;
import java.util.*;

public final class CombatSystem {
    public enum Kind { PHYSICAL, CURSED, PROJECTILE, DOMAIN }
    public record HitResult(boolean applied, float requested, float afterClothing, float healthLost) {}
    private static final Map<UUID, CombatSequence.Chain> CHAINS = new HashMap<>();
    private static final ThreadLocal<Boolean> MANAGED = ThreadLocal.withInitial(() -> false);
    private static final ThreadLocal<Boolean> MOD_EXPLOSION = ThreadLocal.withInitial(() -> false);
    private static float pvpAmount(LivingEntity target,float amount,int kind){
        if(!(target instanceof ServerPlayerEntity player))return amount;
        return Math.min(PvpBalance.damage(amount,player.getMaxHealth(),kind),
            PlayerStates.get(player).pvpDamage.remaining(player.getMaxHealth(),player.getWorld().getTime()));
    }
    private CombatSystem() {}

    public static HitResult hit(LivingEntity target, Entity attacker, DamageSource source, float amount,
                                Kind kind, boolean resetInvulnerability) {
        if (target == null || attacker == null || !(target.getWorld() instanceof ServerWorld)
            || target.getWorld() != attacker.getWorld() || !target.isAlive() || target.isSpectator()
            || Tech.isAlly(attacker, target) || !Float.isFinite(amount) || amount <= 0
            || (kind != Kind.DOMAIN && kind != Kind.PROJECTILE && DomainEngine.separates(attacker, target)))
            return new HitResult(false, amount, 0, 0);
        Entity cause = kind == Kind.PROJECTILE && source.getAttacker() != null ? source.getAttacker() : attacker;
        float balanced=pvpAmount(target,amount,kind.ordinal());
        if(balanced<=0||CombatActions.avoids(target, cause, source, kind) || CombatActions.guards(target,cause,source,kind,balanced)) return new HitResult(false, amount, 0, 0);
        float reduced = kind == Kind.PHYSICAL ? balanced : CursedClothingItem.reduceTechniqueDamage(target, balanced);
        float before = target.getHealth();
        int oldRegen = target.timeUntilRegen;
        boolean previous = MANAGED.get();
        boolean applied;
        MANAGED.set(true);
        try {
            if (resetInvulnerability) target.timeUntilRegen = 0;
            applied = target.damage(source, reduced);
            if (!applied && resetInvulnerability) target.timeUntilRegen = oldRegen;
        } finally { MANAGED.set(previous); }
        if(applied&&target instanceof ServerPlayerEntity player)
            PlayerStates.get(player).pvpDamage.record(player.getWorld().getTime(),Math.max(0,before-target.getHealth()));
        if (applied) TechniqueEngine.onDamage(target, cause, true, false);
        if(applied&&before>target.getHealth()&&kind!=Kind.DOMAIN){
            if(attacker instanceof DeferredComboSource deferred)deferred.confirmedComboHit(target);
            else if(cause instanceof ServerPlayerEntity player)TechniqueEngine.onConfirmedHit(player,target);
        }
        if(applied&&kind==Kind.PHYSICAL&&target.isAlive()&&target instanceof ServerPlayerEntity victim)
            AnimationEngine.combat(victim,amount>=15?"melee_recoil_heavy":"melee_recoil");
        return new HitResult(applied, amount, reduced, Math.max(0, before - target.getHealth()));
    }

    /** Preserve vanilla block destruction, explosion exposure and armor; add cursed-cloth mitigation. */
    public static void explosion(ServerWorld world, Entity source, Entity owner, Vec3d center, float power, boolean fire) {
        boolean previousExplosion=MOD_EXPLOSION.get();
        MOD_EXPLOSION.set(true);
        try { world.createExplosion(source, null, new net.minecraft.world.explosion.EntityExplosionBehavior(source) {
            private boolean permitted(Entity target) {
                // Red and Furnace resolve living targets once through CombatSystem.hit.
                // Exclude both damage AND knockback here, including on an evaded hit.
                if (target instanceof LivingEntity && source instanceof com.cursedtech.entity.TechniqueProjectileEntity) return false;
                if (Tech.isAlly(owner, target)) return false;
                return !com.cursedtech.domain.DomainManager.blockProjectile(world, center, target.getPos(), owner, 0f);
            }
            @Override
            public boolean canDestroyBlock(net.minecraft.world.explosion.Explosion explosion, net.minecraft.world.BlockView view,
                net.minecraft.util.math.BlockPos pos, net.minecraft.block.BlockState state, float power) {
                return DestructionEngine.permitted(world,pos,state,owner,center,Float.MAX_VALUE)
                    && super.canDestroyBlock(explosion,view,pos,state,power);
            }
            @Override
            public boolean shouldDamage(net.minecraft.world.explosion.Explosion explosion, Entity target) {
                return permitted(target) && super.shouldDamage(explosion, target);
            }
            @Override
            public float calculateDamage(net.minecraft.world.explosion.Explosion explosion, Entity target) {
                float amount = super.calculateDamage(explosion, target);
                return target instanceof LivingEntity living ? CursedClothingItem.reduceTechniqueDamage(living,pvpAmount(living,amount,2)) : amount;
            }
            @Override
            public float getKnockbackModifier(Entity target) {
                return permitted(target) ? super.getKnockbackModifier(target) : 0f;
            }
        }, center, power, fire, net.minecraft.world.World.ExplosionSourceType.MOB);
        } finally { MOD_EXPLOSION.set(previousExplosion); }
    }

    public static void init() {
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((target, source, amount) -> {
            if (MANAGED.get()) return true;
            Entity attacker = source.getAttacker();
            // An unowned arrow (e.g. dispenser) still has a direct source and a direction.
            if (attacker == null && source.isIn(net.minecraft.registry.tag.DamageTypeTags.IS_PROJECTILE))
                attacker = source.getSource();
            if (source.isOf(DamageTypes.PLAYER_ATTACK) && attacker != null && DomainEngine.separates(attacker, target)) return false;
            if (attacker == null) return true;
            if (source.isOf(DamageTypes.PLAYER_ATTACK) || source.isOf(DamageTypes.MOB_ATTACK)) {
                if(attacker instanceof LivingEntity living && CombatRhythm.staggered(living))return false;
                if(attacker instanceof ServerPlayerEntity p && PlayerStates.get(p).guardTicks>0)return false;
                return !CombatActions.avoids(target, attacker, source, Kind.PHYSICAL)
                    && !CombatActions.guards(target,attacker,source,Kind.PHYSICAL,amount);
            }
            if (source.isIn(net.minecraft.registry.tag.DamageTypeTags.IS_PROJECTILE))
                return !CombatActions.avoids(target, attacker, source, Kind.PROJECTILE)
                    && !CombatActions.guards(target,attacker,source,Kind.PROJECTILE,amount);
            return true;
        });
        ServerLivingEntityEvents.AFTER_DAMAGE.register((target, source, base, taken, blocked) -> {
            if (MANAGED.get()) return;
            if(MOD_EXPLOSION.get()&&!blocked&&taken>0&&target instanceof ServerPlayerEntity player)
                PlayerStates.get(player).pvpDamage.record(player.getWorld().getTime(),taken);
            TechniqueEngine.onDamage(target, source.getAttacker(), taken > 0, blocked);
            if (!(source.getAttacker() instanceof ServerPlayerEntity player)
                || !source.isOf(DamageTypes.PLAYER_ATTACK)) return;
            if (blocked) {
                CHAINS.remove(player.getUuid());
                Fx.punchImpact(player.getServerWorld(),target.getPos().add(0,target.getHeight()*.6,0),Tech.look(player),0x5AA9FF,.85f,6);
            } else if (taken > 0) contact(player, target);
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((target, source) -> {
            CHAINS.remove(target.getUuid());
            CombatRhythm.clear(target);
            if (!MANAGED.get() && source.getAttacker() instanceof ServerPlayerEntity p
                && source.isOf(DamageTypes.PLAYER_ATTACK)) contact(p, target);
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            CHAINS.remove(handler.player.getUuid());CombatRhythm.clear(handler.player);
        });
        net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((p,a,b)->{
            CHAINS.remove(p.getUuid());CombatRhythm.clear(p);
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {CHAINS.clear();CombatRhythm.clearAll();});
    }

    static void resetChain(ServerPlayerEntity p){CHAINS.remove(p.getUuid());}

    private static void contact(ServerPlayerEntity player, LivingEntity target) {
        if (PlayerStates.character(player) == null || player.isSpectator() || Tech.isAlly(player,target)) return;
        ServerWorld world = player.getServerWorld();
        long now=world.getTime();
        var last = CHAINS.get(player.getUuid());
        var chain=CombatSequence.advance(last,now,target.getUuid(),
            PlayerStates.get(player).castEpoch,player.isSneaking(),player.isOnGround(),target.isOnGround());
        if(chain==null)return;
        CHAINS.put(player.getUuid(),chain);
        var state=PlayerStates.get(player);
        if(PlayerStates.is(player,"yuji")){
            // First contact (including a parry counter) seeds focus. A precise continuation
            // builds it; rushed, late or switched-target contacts restart the progression.
            int focus = state.blackFocusTicks > 0 ? state.blackFocus : 0;
            state.blackFocus = last == null ? Math.max(1, focus)
                : ImpactRules.contactFocus(focus, now - last.tick(), chain.step() != CombatSequence.Step.GROUND_1);
            state.blackFocusTicks=ImpactRules.FOCUS_DURATION;
        }
        Vec3d at=target.getPos().add(0,target.getHeight()*.55,0);
        Vec3d dir=Tech.look(player);
        if(CombatRhythm.consumeCounter(player,target)){
            // Keep this contact's tick for sweeping/duplicate suppression; do not extend the chain.
            CHAINS.put(player.getUuid(),new CombatSequence.Chain(now,CombatSequence.Step.GROUND_FINISH,target.getUuid(),PlayerStates.get(player).castEpoch));
            AnimationEngine.combat(player,"melee_counter");
            Fx.punchImpact(world,at,dir,0x5AA9FF,1.9f,10);
            if(target.isAlive()){
                CombatRhythm.stagger(target,8);
                react(target,true);
                Tech.knockFrom(target,player.getPos(),.55,.18);
            }
            Fx.hitstop(player,target,1);
            Fx.shake(world,at,.45f,5,9);
            Tech.sound(world,at,SoundEvents.ENTITY_PLAYER_ATTACK_STRONG,.9f,1.25f);
            return;
        }
        CombatStyle style=CombatStyle.of(PlayerStates.character(player).id());
        int color=0xFF4D6D;
        float size=.85f;
        int stagger=3;
        switch(chain.step()){
            case GROUND_1 -> AnimationEngine.melee(player,1);
            case GROUND_2 -> AnimationEngine.melee(player,2);
            case GROUND_FINISH -> {
                AnimationEngine.combat(player,style.finisher());size=1.65f;stagger=style.finishStagger();
                if(target.isAlive())Tech.knockFrom(target,player.getPos(),style.finishKnockback(),style.finishLift());
            }
            case LAUNCH -> {
                AnimationEngine.combat(player,"melee_launch");size=1.8f;stagger=7;color=0xFF8C9D;dir=new Vec3d(0,1,0);
                if(target.isAlive()){
                    lift(target,.80,.35);
                    lift(player,.73,.75);
                }
            }
            case AIR_1 -> {
                AnimationEngine.combat(player,"melee_air");size=1.2f;stagger=5;
                if(target.isAlive()){
                    lift(target,.43,.48);
                    if(!player.isOnGround())lift(player,.34,.86);
                }
            }
            case AIR_FINISH -> {
                AnimationEngine.combat(player,"melee_slam");size=2.1f;stagger=8;
                if(target.isAlive()){
                    Vec3d v=target.getVelocity();
                    target.setVelocity(v.x*.55,Math.min(v.y,-.75),v.z*.55);target.velocityModified=true;
                }
                dir=new Vec3d(0,-1,0);
            }
        }
        if(target.isAlive()){
            CombatRhythm.stagger(target,stagger);
            react(target,stagger>=6);
        }
        boolean heavy=chain.step()==CombatSequence.Step.GROUND_FINISH||chain.step()==CombatSequence.Step.AIR_FINISH;
        double radius=ImpactRules.terrainRadius(PlayerStates.character(player).id(),heavy,player.getMainHandStack().isEmpty());
        if(radius>0){
            if(chain.step()==CombatSequence.Step.AIR_FINISH&&target.isAlive()&&!target.isOnGround()){
                // One bounded landing check sequence, cancelled on caster/target lifecycle changes.
                long epoch=state.castEpoch;
                boolean[] done={false};
                com.cursedtech.Scheduler.repeat(12,1,i->{
                    if(done[0])return;
                    if(!player.isAlive()||player.getWorld()!=world||PlayerStates.get(player).castEpoch!=epoch
                        ||!target.isAlive()||target.getWorld()!=world||DomainEngine.separates(player,target)){done[0]=true;return;}
                    if(target.isOnGround()){done[0]=true;terrainImpact(world,player,target,radius);}
                });
            }else if(target.isOnGround())terrainImpact(world,player,target,radius);
        }
        Fx.punchImpact(world,at,dir,color,size,stagger>=6?10:7);
        if(stagger>=6){
            Fx.hitstop(player,target,ImpactRules.hitstop(chain.step()==CombatSequence.Step.AIR_FINISH?15:7));
            Fx.shake(world,at,.38f,5,9);
            Tech.sound(world,at,SoundEvents.ENTITY_PLAYER_ATTACK_STRONG,.8f,.8f);
        }
    }

    private static void react(LivingEntity target,boolean heavy){
        if(target instanceof ServerPlayerEntity victim)AnimationEngine.combat(victim,heavy?"melee_recoil_heavy":"melee_recoil");
    }

    private static void terrainImpact(ServerWorld w,ServerPlayerEntity owner,LivingEntity target,double radius){
        DestructionEngine.sphere(w,owner,target.getPos().subtract(0,.35,0),radius,DestructionEngine.Profile.MELEE_IMPACT);
    }

    private static void lift(LivingEntity entity,double y,double horizontal){
        Vec3d v=entity.getVelocity();
        entity.setVelocity(v.x*horizontal,Math.max(v.y,y),v.z*horizontal);
        entity.velocityModified=true;
    }
}
