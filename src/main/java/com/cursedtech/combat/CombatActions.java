package com.cursedtech.combat;

import com.cursedtech.Fx;
import com.cursedtech.Tech;
import com.cursedtech.domain.DomainPlayerRules;
import com.cursedtech.domain.DomainManager;
import com.cursedtech.net.AnimationEngine;
import com.cursedtech.state.PlayerState;
import com.cursedtech.state.PlayerStates;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.Vec3d;

public final class CombatActions {
    public static final int DODGE = 0, PARRY = 1, SIMPLE_DOMAIN = 2, GUARD = 3;
    private static final double SIMPLE_RADIUS = 3.2;
    public static final int SIMPLE_DOMAIN_TICKS = 80;
    private static final int SIMPLE_DOMAIN_RIPPLE_COOLDOWN = 12;
    private CombatActions() {}

    public static void activate(ServerPlayerEntity p, int action) {
        if (!p.isAlive() || p.isRemoved() || p.isSpectator() || PlayerStates.character(p) == null) return;
        PlayerState st = PlayerStates.get(p);
        if(action==GUARD && st.guardTicks>0){endGuard(p,st,"guard_off");return;}
        if (CombatRhythm.staggered(p) || st.castRecovery > 0 || st.dodgeWindow > 0 || st.parryWindow > 0 || st.guardTicks>0) {
            msg(p, "recovering"); return;
        }
        CombatStyle style=CombatStyle.of(PlayerStates.character(p).id());
        if(action==GUARD){
            if(st.lock>0||st.guardCooldown>0||p.isUsingItem()){msg(p,"action_cooldown");return;}
            if(!p.isCreative()&&!EnergyRhythm.canPay(st.energy,4)){msg(p,"no_energy");return;}
            st.guardTicks=GuardRules.MAX_TICKS;
            p.setSprinting(false);
            CombatSystem.resetChain(p);
            AnimationEngine.combat(p,"melee_guard");
            msg(p,"guard_on");return;
        }
        int cost;
        switch (action) {
            case DODGE -> { if (st.dodgeCooldown > 0) { msg(p,"action_cooldown"); return; } cost=style.dodgeCost(); }
            case PARRY -> { if (st.parryCooldown > 0) { msg(p,"action_cooldown"); return; } cost=8; }
            case SIMPLE_DOMAIN -> { if (st.simpleDomainCooldown > 0 || st.simpleDomainTicks > 0) { msg(p,"action_cooldown"); return; } cost=25; }
            default -> { return; }
        }
        if (!p.isCreative() && !EnergyRhythm.canPay(st.energy,cost)) { msg(p, "no_energy"); return; }
        ServerWorld world = p.getServerWorld();
        Vec3d at = p.getPos();
        int color = PlayerStates.character(p).color();
        switch (action) {
            case DODGE -> {
                Vec3d velocity = p.getVelocity().multiply(1,0,1);
                Vec3d dir = (velocity.lengthSquared() > .025 ? velocity : Tech.look(p).multiply(p.isSneaking()?-1:1,0,p.isSneaking()?-1:1)).normalize();
                if (dir.lengthSquared() < .1) return;
                double travel=0;
                for(double d=.25;d<=style.dodgeTravel()+1e-6;d+=.25){
                    Vec3d offset=dir.multiply(d);
                    if(!DomainManager.canMoveTo(p,at.add(offset))||!world.isSpaceEmpty(p,p.getBoundingBox().offset(offset)))break;
                    travel=d;
                }
                if (travel <= .25) { msg(p, "no_space"); return; }
                p.setVelocity(dir.multiply(Math.min(1.05, travel / 2)).add(0, Math.max(-.1, p.getVelocity().y), 0));
                p.velocityModified = true;
                st.dodgeWindow = style.dodgeWindow();
                st.dodgeCooldown = style.dodgeCooldown();
                st.castRecovery = 5;
                AnimationEngine.play(p, "combat_dodge", 6);
                Fx.send(world,Fx.DASH_WAKE,at.add(0,.65,0),dir,color,1.65f,8,0);
                Tech.sound(world, at, SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, .65f, 1.65f);
            }
            case PARRY -> {
                st.parryWindow = 5;
                st.parryCooldown = 30;
                st.castRecovery = 5;
                AnimationEngine.play(p, "combat_parry", 7);
                Fx.punchImpact(world,p.getEyePos().add(Tech.look(p).multiply(.65)),Tech.look(p),0x5AA9FF,.65f,6);
                Tech.sound(world, at, SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, .65f, 1.5f);
            }
            case SIMPLE_DOMAIN -> {
                st.simpleDomainCenter = at;
                st.simpleDomainTicks = SIMPLE_DOMAIN_TICKS;
                st.simpleDomainCooldown = 200;
                st.castRecovery = 10;
                AnimationEngine.play(p, "simple_domain", 12);
                Fx.sendAll(world, Fx.SIMPLE_DOMAIN, at, Vec3d.ZERO, 0, (float) SIMPLE_RADIUS, st.simpleDomainTicks, p.getId());
                Tech.sound(world, at, SoundEvents.BLOCK_BEACON_ACTIVATE, .8f, 1.4f);
                msg(p, "simple_domain_active");
            }
        }
        if (!p.isCreative()) st.energy = st.energyRhythm.spend(st.energy,cost);
        PlayerStates.sync(p);
    }

    public static void tick(ServerPlayerEntity p, PlayerState st) {
        if(st.guardCooldown>0)st.guardCooldown--;
        if(st.guardTicks>0){
            if(!p.isAlive()||p.isSpectator()||PlayerStates.character(p)==null||st.lock>0||CombatRhythm.staggered(p)
                ||p.isUsingItem()||(!p.isCreative()&&!EnergyRhythm.canPay(st.energy,GuardRules.DRAIN))){
                endGuard(p,st,"guard_off");
            }else{
                p.setSprinting(false);
                if(!p.isCreative())st.energy=st.energyRhythm.spend(st.energy,GuardRules.DRAIN);
                if(--st.guardTicks<=0)endGuard(p,st,"guard_off");
                else if(st.guardTicks%12==0)AnimationEngine.combat(p,"melee_guard");
            }
        }
        if (st.dodgeWindow > 0) st.dodgeWindow--;
        if (st.dodgeCooldown > 0) st.dodgeCooldown--;
        if (st.parryWindow > 0) st.parryWindow--;
        if (st.parryCooldown > 0) st.parryCooldown--;
        if (st.simpleDomainCooldown > 0) st.simpleDomainCooldown--;
        if (!p.isAlive() || p.isSpectator()) {
            stopSimpleDomain(p.getServerWorld(), p, st);
            st.clearDefense();
            return;
        }
        if (st.simpleDomainTicks <= 0) return;
        if (--st.simpleDomainTicks <= 0 || !withinSimpleDomain(p, st)) {
            stopSimpleDomain(p.getServerWorld(), p, st);
            return;
        }
        if (st.simpleDomainRippleCooldown > 0) st.simpleDomainRippleCooldown--;
    }

    public static void stopSimpleDomain(ServerWorld world, ServerPlayerEntity owner, PlayerState state) {
        Vec3d center = state.simpleDomainCenter;
        if (center == null) return;
        state.clearSimpleDomain();
        Fx.sendAll(world, Fx.SIMPLE_DOMAIN, center, Vec3d.ZERO, 0, 0, 0, owner.getId());
    }

    public static void replaySimpleDomain(ServerPlayerEntity owner, ServerPlayerEntity viewer) {
        if (owner.getWorld() != viewer.getWorld() || !simpleDomainProtects(owner)) return;
        PlayerState state = PlayerStates.get(owner);
        Fx.sendTo(viewer, Fx.SIMPLE_DOMAIN, state.simpleDomainCenter, Vec3d.ZERO, 0,
            (float) SIMPLE_RADIUS, state.simpleDomainTicks, owner.getId());
    }

    /** Called during sure-hit application only, after other grounds for cancellation are excluded. */
    public static void simpleDomainRipple(ServerPlayerEntity owner) {
        PlayerState state = PlayerStates.get(owner);
        if (state.simpleDomainRippleCooldown > 0) return;
        state.simpleDomainRippleCooldown = SIMPLE_DOMAIN_RIPPLE_COOLDOWN;
        Fx.send(owner.getServerWorld(), Fx.SIMPLE_DOMAIN_RIPPLE, state.simpleDomainCenter, Vec3d.ZERO,
            owner.getId(), (float) SIMPLE_RADIUS, 0, 0);
    }

    public static boolean simpleDomainProtects(LivingEntity target) {
        if (!(target instanceof ServerPlayerEntity p)) return false;
        PlayerState st = PlayerStates.get(p);
        return DomainPlayerRules.simpleDomainProtects(st.simpleDomainTicks > 0, st.simpleDomainCenter != null,
            st.simpleDomainCenter == null ? Double.POSITIVE_INFINITY : p.squaredDistanceTo(st.simpleDomainCenter),
            SIMPLE_RADIUS);
    }

    private static boolean withinSimpleDomain(ServerPlayerEntity p, PlayerState st) {
        return st.simpleDomainCenter != null
            && p.squaredDistanceTo(st.simpleDomainCenter) <= SIMPLE_RADIUS * SIMPLE_RADIUS;
    }

    /** Returns true only for active dodge/parry windows. Domain sure-hit is handled separately. */
    public static boolean avoids(LivingEntity target, Entity attacker, DamageSource source, CombatSystem.Kind kind) {
        if (!(target instanceof ServerPlayerEntity p) || kind == CombatSystem.Kind.DOMAIN
            || attacker == null || attacker == target || p.isSpectator()) return false;
        PlayerState st = PlayerStates.get(p);
        boolean physical = kind == CombatSystem.Kind.PHYSICAL || source.isOf(DamageTypes.PLAYER_ATTACK)
            || source.isOf(DamageTypes.MOB_ATTACK);
        boolean projectile = kind == CombatSystem.Kind.PROJECTILE || source.isIn(DamageTypeTags.IS_PROJECTILE);
        boolean cursed = kind == CombatSystem.Kind.CURSED;
        if (st.dodgeWindow > 0 && (physical || projectile || cursed)) {
            st.dodgeWindow = 0;
            Fx.send(p.getServerWorld(), Fx.SLASH, p.getPos().add(0,1,0), Tech.look(p), 0xB9F2FF, 1f, 5, 0);
            return true;
        }
        if (st.parryWindow <= 0 || projectile || !(physical || cursed) || !(attacker instanceof LivingEntity living)
            || attacker.squaredDistanceTo(p) > 4.5 * 4.5) return false;
        Vec3d delta = attacker.getPos().subtract(p.getPos()).multiply(1,0,1);
        Vec3d facing = Tech.look(p).multiply(1,0,1);
        if (delta.lengthSquared() < .001 || facing.normalize().dotProduct(delta.normalize()) < .25) return false;
        st.parryWindow = 0;
        if (PlayerStates.is(p, "yuji")) {
            st.blackFocus = ImpactRules.nextFocus(st.blackFocusTicks > 0 ? st.blackFocus : 0);
            st.blackFocusTicks = ImpactRules.FOCUS_DURATION;
        }
        Vec3d at = p.getPos().add(0,1,0);
        Fx.punchImpact(p.getServerWorld(),at,delta,0x5AA9FF,1.6f,9);
        CombatRhythm.stagger(living,12);
        CombatRhythm.armCounter(p,living);
        CombatSystem.resetChain(p);
        if(living instanceof ServerPlayerEntity opponent)CombatSystem.resetChain(opponent);
        Fx.shake(p.getServerWorld(), at, .32f, 5, 7);
        Tech.sound(p.getWorld(), at, SoundEvents.ITEM_SHIELD_BLOCK, 1f, 1.6f);
        if (living.isAlive()) Tech.knockFrom(living, p.getPos(), .38, .13);
        msg(p, "parry_success");
        return true;
    }

    private static void endGuard(ServerPlayerEntity p,PlayerState st,String key){
        st.guardTicks=0;st.guardCooldown=GuardRules.COOLDOWN;
        msg(p,key);
    }

    /** Called once per eligible damage path, before applying damage; never invokes damage recursively. */
    public static boolean guards(LivingEntity target,Entity attacker,DamageSource source,CombatSystem.Kind kind,float amount){
        if(!(target instanceof ServerPlayerEntity p)||attacker==null||attacker==p||kind==CombatSystem.Kind.DOMAIN
            ||source.isIn(DamageTypeTags.IS_EXPLOSION)||p.isBlocking()||p.isSpectator()||!p.isAlive()
            ||PlayerStates.character(p)==null)return false;
        PlayerState st=PlayerStates.get(p);
        if(st.guardTicks<=0||st.lock>0||CombatRhythm.staggered(p)||p.isUsingItem())return false;
        // Projectiles are checked against their incoming direction where available.
        Vec3d delta=attacker.getPos().subtract(p.getPos()).multiply(1,0,1);
        if(kind==CombatSystem.Kind.PROJECTILE && source.getSource()!=null){
            Vec3d incoming=source.getSource().getVelocity().multiply(-1,0,-1);
            if(incoming.lengthSquared()>.001)delta=incoming;
        }
        Vec3d facing=Tech.look(p).multiply(1,0,1);
        if(delta.lengthSquared()<.001||facing.lengthSquared()<.001||!GuardRules.front(facing.normalize().dotProduct(delta.normalize())))return false;
        var result=GuardRules.resolve(amount,st.energy,CombatStyle.of(PlayerStates.character(p).id()),p.isCreative());
        if(result==GuardRules.Result.PASS)return false;
        Vec3d at=p.getPos().add(0,p.getHeight()*.6,0);
        if(result==GuardRules.Result.BREAK){
            if(!p.isCreative()&&EnergyRhythm.canPay(st.energy,0))st.energy=st.energyRhythm.spend(st.energy,Math.min(6,st.energy));
            endGuard(p,st,"guard_break");CombatRhythm.stagger(p,10);
            PlayerStates.sync(p);return false;
        }
        if(!p.isCreative())st.energy=st.energyRhythm.spend(st.energy,GuardRules.cost(amount));
        if(attacker instanceof ServerPlayerEntity other)CombatSystem.resetChain(other);
        Fx.punchImpact(p.getServerWorld(),at,delta,0x5AA9FF,.95f,7);
        Tech.sound(p.getWorld(),at,SoundEvents.ITEM_SHIELD_BLOCK,.7f,1.3f);
        PlayerStates.sync(p);
        return true;
    }

    private static void msg(ServerPlayerEntity p, String key) {
        p.sendMessage(Text.translatable("msg.cursedtech." + key).formatted(Formatting.GRAY), true);
    }
}
