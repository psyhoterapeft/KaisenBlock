package com.cursedtech.ability;

import com.cursedtech.Fx;
import com.cursedtech.Tech;
import com.cursedtech.state.PlayerState;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Vec3d;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public final class YujiTechniques {
    public static final int CURSED = 0xFF4D6D;
    public static final int DIVERGENT = 0x5AA9FF;

    private YujiTechniques() {}

    private static Text noTarget() {
        return Text.translatable("msg.cursedtech.no_target").formatted(Formatting.GRAY);
    }

    public static boolean blackFlash(ServerPlayerEntity p, PlayerState st) {
        ServerWorld w = p.getServerWorld();
        LivingEntity t = Tech.meleeTarget(p, 5.6);
        if (t == null) { p.sendMessage(noTarget(), true); return false; }
        if (!TechniqueEngine.releaseNow(p)) return false;
        p.swingHand(Hand.MAIN_HAND, true);
        Vec3d c = t.getPos().add(0, t.getHeight() * 0.5, 0);
        if (p.getRandom().nextFloat() < com.cursedtech.combat.ImpactRules.chance(st.blackFocus,st.blackFocusTicks)) {
            if (!Tech.punch(t, p, 33f)) return true;
            TechniqueEngine.confirmBlackFlash(p);
            st.blackFocus=3;st.blackFocusTicks=com.cursedtech.combat.ImpactRules.FOCUS_DURATION;
            com.cursedtech.audio.AudioEngine.impact(w, c, "black_flash");
            Fx.hitstop(p,t,2);
            com.cursedtech.combat.CombatRhythm.stagger(t,8);
            Tech.knockFrom(t, p.getPos(), 1.6, 0.45);
            com.cursedtech.combat.DestructionEngine.sphere(w,p,c,2.5,com.cursedtech.combat.DestructionEngine.Profile.BLACK_FLASH);
            Fx.punchImpact(w,c,Tech.look(p),0xFF1030,3.8f,16);
            Fx.shake(w, c, 1.45f, 10, 14);
            Fx.flash(p, 0x200000, 0.22f);
            Tech.sound(w, c, SoundEvents.ENTITY_LIGHTNING_BOLT_IMPACT, 0.35f, 1.2f);
            p.sendMessage(Text.translatable("msg.cursedtech.black_flash").formatted(Formatting.DARK_RED, Formatting.BOLD), true);
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.STRENGTH, 120, 0, false, false, true));
            st.energy = Math.min(Characters.YUJI.maxEnergy(),st.energy+10);
        } else {
            if (!Tech.punch(t, p, 13.5f)) return true;
            st.blackFocus=Math.max(0,st.blackFocus-1);
            Tech.knockFrom(t, p.getPos(), 0.8, 0.25);
            Fx.punchImpact(w,c,Tech.look(p),CURSED,1.35f,8);
            Tech.particle(w, ParticleTypes.CRIT, c, 10, 0.3, 0.3);
            Tech.sound(w, c, SoundEvents.ENTITY_PLAYER_ATTACK_STRONG, 1.2f, 0.8f);
        }
        return true;
    }

    public static boolean divergentFist(ServerPlayerEntity p, PlayerState st) {
        ServerWorld w = p.getServerWorld();
        LivingEntity t = Tech.meleeTarget(p, 5);
        if (t == null) { p.sendMessage(noTarget(), true); return false; }
        if (!TechniqueEngine.releaseNow(p)) return false;
        p.swingHand(Hand.MAIN_HAND, true);
        if (!Tech.punch(t, p, 9f)) return true;
        Tech.knockFrom(t, p.getPos(), 0.3, 0.1);
        Vec3d c0 = t.getPos().add(0, t.getHeight() * 0.5, 0);
        Fx.punchImpact(w,c0,Tech.look(p),CURSED,1.1f,7);
        Tech.particle(w, ParticleTypes.CRIT, c0, 8, 0.3, 0.2);
        Tech.sound(w, c0, SoundEvents.ENTITY_PLAYER_ATTACK_KNOCKBACK, 1f, 1f);
        TechniqueEngine.afterRelease(p, ReleasedTimeline.DIVERGENT_DELAY, () -> {
            if (!Tech.alive(p) || !Tech.alive(t) || p.getWorld() != w || t.getWorld() != w
                || t.squaredDistanceTo(p) > 12 * 12 || Tech.isAlly(p, t)) return;
            if (!Tech.hurt(t, p, 12f)) return;
            Vec3d c = t.getPos().add(0, t.getHeight() * 0.5, 0);
            float radius = 3.8f;
            com.cursedtech.combat.DestructionEngine.sphere(w,p,c,1.65,com.cursedtech.combat.DestructionEngine.Profile.DIVERGENT);
            Tech.knockFrom(t, p.getPos(), 1.1, 0.35);
            Fx.punchImpact(w,c,c.subtract(p.getEyePos()).normalize(),DIVERGENT,radius,12);
            Fx.shake(w, c, 0.95f, 8, 12);
            com.cursedtech.audio.AudioEngine.impact(w, c, "divergent_fist");
            for (LivingEntity e : Tech.around(w, c, radius, p)) {
                if (e == t || !Tech.hurt(e, p, 5.2f)) continue;
                Tech.knockFrom(e, c, 0.7, 0.3);
            }
        });
        return true;
    }

    public static final ChargedCaster MAXIMUM_FIST_CHARGER = new ChargedCaster(){
        @Override public void start(ServerPlayerEntity p,ServerWorld w,PlayerState st){
            p.sendMessage(Text.translatable("msg.cursedtech.maximum_output_fist").formatted(Formatting.AQUA,Formatting.BOLD),true);
        }
        @Override public void tick(ServerPlayerEntity p,ServerWorld w,PlayerState st,int ticks){
            if(ticks%3==0)Fx.send(w,Fx.SPHERE,GojoTechniques.hand(p),DIVERGENT,.3f+ticks*.025f,5);
        }
        @Override public boolean cast(ServerPlayerEntity p,ServerWorld w,PlayerState st,int ticks){
            if(!Tech.alive(p)||p.getWorld()!=w)return false;
            LivingEntity target=Tech.meleeTarget(p,5);
            if(target==null){p.sendMessage(noTarget(),true);return false;}
            var profile=MaximumCompanionProfiles.fist(ticks);
            p.swingHand(Hand.MAIN_HAND,true);
            if(!Tech.punch(target,p,profile.first()))return true;
            Vec3d center=target.getPos().add(0,target.getHeight()*.5,0);
            Fx.punchImpact(w,center,Tech.look(p),CURSED,1.6f,8);
            Tech.knockFrom(target,p.getPos(),.3,.1);
            TechniqueEngine.afterRelease(p,profile.delay(),()->{
                if(!Tech.alive(p)||!Tech.alive(target)||p.getWorld()!=w||target.getWorld()!=w
                    ||target.squaredDistanceTo(p)>12*12||Tech.isAlly(p,target))return;
                if(!Tech.hurt(target,p,profile.echo()))return;
                Vec3d at=target.getPos().add(0,target.getHeight()*.5,0);
                Tech.knockFrom(target,p.getPos(),1.4,.4);
                Fx.punchImpact(w,at,at.subtract(p.getEyePos()).normalize(),DIVERGENT,(float)profile.radius(),15);
                Fx.shake(w,at,1.25f,10,18);
                com.cursedtech.audio.AudioEngine.impact(w, at, "divergent_fist");
                com.cursedtech.combat.DestructionEngine.sphere(w,p,at,2.1,com.cursedtech.combat.DestructionEngine.Profile.DIVERGENT);
                for(LivingEntity e:Tech.around(w,at,profile.radius(),p)){
                    if(e==target||!Tech.hurt(e,p,profile.splash()))continue;
                    Tech.knockFrom(e,at,.9,.3);
                }
            });
            return true;
        }
    };

    public static boolean dash(ServerPlayerEntity p, PlayerState st) {
        ServerWorld w = p.getServerWorld();
        Vec3d d = Tech.look(p);
        Vec3d flat = new Vec3d(d.x, Math.max(-0.2, Math.min(d.y, 0.35)), d.z).normalize();
        float radius = 2.6f;
        if (!TechniqueEngine.releaseNow(p)) return false;
        p.setVelocity(flat.multiply(2.9));
        p.velocityModified = true;
        p.fallDistance = 0;
        Tech.sound(w, p.getPos(), SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, 1f, 1.6f);
        Fx.send(w,Fx.DASH_WAKE,p.getPos().add(0,0.65,0),flat,CURSED,2.4f,9,0);
        Set<UUID> hit = new HashSet<>();
        TechniqueEngine.repeatAfterRelease(p, ReleasedTimeline.DASH_TICKS, 1, i -> {
            if (!Tech.alive(p) || p.getWorld() != w) return;
            Vec3d c = p.getPos().add(0, 1, 0);
            if (i == 1 || i == 4 || i == 7) {
                Fx.send(w,Fx.DASH_WAKE,c,flat,CURSED,2.2f,7,0);
            }
            Tech.particle(w, ParticleTypes.CLOUD, p.getPos(), 2, 0.2, 0.01);
            for (LivingEntity e : Tech.around(w, c, radius, p)) {
                if (!hit.add(e.getUuid())) continue;
                if (!Tech.punch(e, p, 10.5f)) continue;
                Tech.knockFrom(e, p.getPos(), 1.0, 0.35);
                Vec3d contact = e.getPos().add(0, e.getHeight() * 0.5, 0);
                Fx.punchImpact(w,contact,flat,CURSED,1.45f,8);
                Tech.sound(w, c, SoundEvents.ENTITY_PLAYER_ATTACK_CRIT, 1f, 1f);
            }
            if (i == 8) {
                p.fallDistance = 0;
                Fx.send(w,Fx.DASH_WAKE,p.getPos().add(0,.35,0),flat,CURSED,1.1f,5,0);
            }
        });
        return true;
    }

    public static boolean combo(ServerPlayerEntity p, PlayerState st) {
        ServerWorld w = p.getServerWorld();
        LivingEntity t = Tech.meleeTarget(p, 5.2);
        if (t == null) { p.sendMessage(noTarget(), true); return false; }
        return TechniqueEngine.prepare(p, FixedWindup.COMBO, 0, () -> {
            comboStrike(p, w, t, 0);
            for (int i = 1; i < 6; i++) {
                final int strike = i;
                TechniqueEngine.afterRelease(p, ReleasedTimeline.comboFollowupDelay(i), () -> comboStrike(p, w, t, strike));
            }
            TechniqueEngine.afterRelease(p, ReleasedTimeline.COMBO_FINISH_DELAY, () -> comboFinish(p, w, t));
        });
    }

    private static void comboStrike(ServerPlayerEntity p, ServerWorld w, LivingEntity t, int i) {
            double comboRangeSq = 8.8 * 8.8;
            if (!Tech.alive(p) || !Tech.alive(t) || p.getWorld() != w || t.getWorld() != w || t.squaredDistanceTo(p) > comboRangeSq) return;
            p.swingHand(i % 2 == 0 ? Hand.MAIN_HAND : Hand.OFF_HAND, true);
            Vec3d c = t.getPos().add(0, t.getHeight() * 0.5, 0);
            if (!Tech.punch(t, p, 4f)) return;
            t.setVelocity(t.getVelocity().multiply(0.2));
            t.velocityModified = true;
            Tech.particle(w, ParticleTypes.CRIT, c, 5, 0.3, 0.3);
            Fx.punchImpact(w,c,c.subtract(p.getEyePos()).normalize(),CURSED,1.0f+i*.12f,6);
            Tech.sound(w, c, SoundEvents.ENTITY_PLAYER_ATTACK_CRIT, 0.9f, 0.9f + i * 0.1f);
    }

    private static void comboFinish(ServerPlayerEntity p, ServerWorld w, LivingEntity t) {
            double comboRangeSq = 8.8 * 8.8;
            if (!Tech.alive(p) || !Tech.alive(t) || p.getWorld() != w || t.getWorld() != w || t.squaredDistanceTo(p) > comboRangeSq) return;
            p.swingHand(Hand.MAIN_HAND, true);
            Vec3d c = t.getPos().add(0, t.getHeight() * 0.5, 0);
            if (!Tech.punch(t, p, 10.5f)) return;
            Tech.push(t, new Vec3d(0, 1.15, 0));
            com.cursedtech.combat.DestructionEngine.sphere(w,p,c,1.5,com.cursedtech.combat.DestructionEngine.Profile.COMBO);
            Fx.punchImpact(w,c,new Vec3d(0,1,0),0xFF8C9D,3.1f,12);
            Fx.shake(w, c, 1.1f, 8, 10);
            Tech.sound(w, c, SoundEvents.ENTITY_PLAYER_ATTACK_STRONG, 1.3f, 0.6f);
    }

    /** Superhuman physique. */
    public static void passive(ServerPlayerEntity p, PlayerState st) {
        if (++st.passiveTimer < 40) return;
        st.passiveTimer = 0;
        p.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 60, 0, true, false, false));
        p.addStatusEffect(new StatusEffectInstance(StatusEffects.JUMP_BOOST, 60, 0, true, false, false));
    }
}
