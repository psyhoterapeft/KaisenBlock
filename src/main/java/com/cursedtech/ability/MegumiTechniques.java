package com.cursedtech.ability;

import com.cursedtech.Fx;
import com.cursedtech.Tech;
import com.cursedtech.domain.DomainManager;
import com.cursedtech.domain.ShadowFloor;
import com.cursedtech.entity.DivineDogEntity;
import com.cursedtech.entity.NueEntity;
import com.cursedtech.registry.ModEntities;
import com.cursedtech.registry.ModParticles;
import com.cursedtech.registry.ModSounds;
import com.cursedtech.state.PlayerState;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;

public final class MegumiTechniques {
    public static final int SHADOW = 0x6B5BD6;

    private MegumiTechniques() {}

    /** Summons Divine Dogs in white/black pairs. fromDomain dogs belong to Chimera Shadow Garden. */
    public static List<DivineDogEntity> spawnDogs(ServerPlayerEntity p, int count, int lifetime, boolean fromDomain) {
        ServerWorld w = p.getServerWorld();
        Vec3d look = Tech.look(p);
        Vec3d flat = new Vec3d(look.x, 0, look.z);
        flat = flat.lengthSquared() < 1.0E-4 ? new Vec3d(0, 0, 1) : flat.normalize();
        HostileEntity nearest = null;
        double best = Double.MAX_VALUE;
        for (HostileEntity h : w.getEntitiesByClass(HostileEntity.class, p.getBoundingBox().expand(21), LivingEntity::isAlive)) {
            if (fromDomain && !ShadowFloor.coversTarget(p, h)) continue;
            if (!p.canSee(h) || com.cursedtech.domain.DomainEngine.separates(p, h)) continue;
            double d = h.squaredDistanceTo(p);
            if (d < best) {
                best = d;
                nearest = h;
            }
        }
        List<DivineDogEntity> dogs = new ArrayList<>();
        var comboContact=fromDomain?null:TechniqueEngine.captureCombo(p,"divine_dogs",com.cursedtech.combat.DeferredComboRules.SUMMON_TICKS);
        DivineDogEntity pending = null;
        for (int k = 0; k < count; k++) {
            DivineDogEntity dog = ModEntities.DIVINE_DOG.create(w);
            if (dog == null) continue;
            boolean white = k % 2 == 0;
            float ang = (white ? 1f : -1f) * (1.0f + 0.3f * (k / 2));
            Vec3d pos = fromDomain ? ShadowFloor.summonAt(p, dog, k, nearest, dogs) : null;
            if (pos == null) {
                // Keep the ordinary summon available outside a floor projection, including in mid-air.
                if (fromDomain && ShadowFloor.coversTarget(p, p)) continue;
                pos = p.getPos().add(flat.rotateY(ang).multiply(1.8));
                if (!DomainManager.canMoveTo(p, pos)
                        || !w.isSpaceEmpty(dog, dog.getBoundingBox().offset(pos.subtract(dog.getPos())))) continue;
            }
            dog.refreshPositionAndAngles(pos.x, pos.y, pos.z, p.getYaw(), 0);
            dog.bind(p);
            dog.setComboContact(comboContact);
            dog.setKind(white ? DivineDogEntity.WHITE : DivineDogEntity.BLACK);
            dog.applyStats();
            dog.setLife(lifetime);
            dog.setFromDomain(fromDomain);
            dog.setCustomName(Text.translatable(white ? "entity.cursedtech.dog_white" : "entity.cursedtech.dog_black")
                .formatted(white ? Formatting.WHITE : Formatting.DARK_GRAY));
            dog.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, lifetime, 0, false, false, false));
            if (nearest != null) dog.setTarget(nearest);
            if (!w.spawnEntity(dog)) continue;
            if (white) {
                pending = dog;
            } else if (pending != null) {
                pending.setPartner(dog.getUuid());
                dog.setPartner(pending.getUuid());
                pending = null;
            }
            dogs.add(dog);
            Vec3d c = dog.getPos();
            Fx.shadow(w,c,white?0xC8C8E8:DivineDogEntity.SHADOW_COLOR,2.2f,20,0);
        }
        Tech.sound(w, p.getPos(), SoundEvents.ENTITY_WOLF_HOWL, 1.2f, 0.8f);
        Tech.sound(w, p.getPos(), ModSounds.SHADOW, 1f, 0.9f);
        return dogs;
    }

    public static boolean divineDogs(ServerPlayerEntity p, PlayerState st) {
        if (!TechniqueEngine.releaseNow(p)) return false;
        ServerWorld w = p.getServerWorld();
        for (DivineDogEntity old : w.getEntitiesByClass(DivineDogEntity.class, p.getBoundingBox().expand(128),
            d -> !d.isFromDomain() && p.getUuid().equals(d.getOwnerUuid()))) {
            old.dismiss();
        }
        p.sendMessage(Text.translatable("msg.cursedtech.dogs_chant").formatted(Formatting.DARK_PURPLE, Formatting.ITALIC), true);
        Fx.shadow(w,p.getPos(),SHADOW,2.6f,12,0);
        return !spawnDogs(p, 2, 1140, false).isEmpty();
    }

    public static final ChargedCaster MAXIMUM_TOTALITY_CHARGER = new ChargedCaster(){
        @Override public void start(ServerPlayerEntity p,ServerWorld w,PlayerState st){
            p.sendMessage(Text.translatable("msg.cursedtech.maximum_output_totality").formatted(Formatting.DARK_PURPLE,Formatting.BOLD),true);
            Tech.sound(w,p.getPos(),ModSounds.SHADOW,1.2f,.65f);
        }
        @Override public void tick(ServerPlayerEntity p,ServerWorld w,PlayerState st,int ticks){
            if(ticks%4==0)Fx.shadow(w,p.getPos(),SHADOW,1.5f+ticks*.07f,7,0);
        }
        @Override public boolean cast(ServerPlayerEntity p,ServerWorld w,PlayerState st,int ticks){
            if(!Tech.alive(p)||p.getWorld()!=w)return false;
            DivineDogEntity dog=ModEntities.DIVINE_DOG.create(w);
            if(dog==null)return false;
            dog.bind(p);dog.setKind(DivineDogEntity.TOTALITY);dog.applyStats();
            dog.setComboContact(TechniqueEngine.captureCombo(p,"divine_dogs",com.cursedtech.combat.DeferredComboRules.SUMMON_TICKS));
            dog.setLife(MaximumCompanionProfiles.totality(ticks).life());
            dog.setFromDomain(false);
            dog.setCustomName(Text.translatable("entity.cursedtech.dog_totality").formatted(Formatting.DARK_PURPLE,Formatting.BOLD));
            Vec3d flat=Vec3d.fromPolar(0,p.getYaw());
            boolean placed=false;
            for(float angle:new float[]{1.1f,-1.1f,3.14f,0f}){
                Vec3d pos=p.getPos().add(flat.rotateY(angle).multiply(2.4));
                if(!DomainManager.canMoveTo(p,pos))continue;
                dog.refreshPositionAndAngles(pos.x,pos.y,pos.z,p.getYaw(),0);
                if(w.isSpaceEmpty(dog,dog.getBoundingBox())){placed=true;break;}
            }
            if(!placed||!w.spawnEntity(dog)){
                p.sendMessage(Text.translatable("msg.cursedtech.totality_space"),true);
                return false;
            }
            // Only replace the previous ordinary summon after the new one exists.
            for(DivineDogEntity old:w.getEntitiesByClass(DivineDogEntity.class,p.getBoundingBox().expand(128),
                e->e!=dog&&!e.isFromDomain()&&p.getUuid().equals(e.getOwnerUuid())))old.dismiss();
            Vec3d at=dog.getPos();
            Fx.shadow(w,at,SHADOW,6f,26,2);
            Fx.shake(w,at,1.1f,12,20);
            Tech.sound(w,at,SoundEvents.ENTITY_WOLF_HOWL,2f,.55f);
            Tech.sound(w,at,ModSounds.SHADOW,1.5f,.6f);
            return true;
        }
    };

    /** Nue: summon the thunder owl and ride it - fly where you look (W/S/A/D), sneak to dismiss. */
    public static boolean nue(ServerPlayerEntity p, PlayerState st) {
        return TechniqueEngine.releaseNow(p) && summonNue(p, 390) != null;
    }

    public static NueEntity summonNue(ServerPlayerEntity p, int life) {
        ServerWorld w = p.getServerWorld();
        if (p.getVehicle() instanceof NueEntity old) old.dismiss();
        p.stopRiding();
        NueEntity nue = ModEntities.NUE.create(w);
        if (nue == null) return null;
        nue.refreshPositionAndAngles(p.getX(), p.getY() + 0.3, p.getZ(), p.getYaw(), 0f);
        nue.bind(p, life);
        nue.setComboContact(TechniqueEngine.captureCombo(p,"nue",com.cursedtech.combat.DeferredComboRules.SUMMON_TICKS));
        if (!w.spawnEntity(nue)) return null;
        p.startRiding(nue, true);
        Fx.shadow(w,p.getPos(),SHADOW,3.5f,22,0);
        Fx.send(w, Fx.BOLT, nue.getPos().add(0, 6, 0), new Vec3d(0, -5.2, 0), NueEntity.COLOR, 0.2f, 8, 0);
        Tech.particle(w, ModParticles.SHADOW, p.getPos().add(0, 0.6, 0), 20, 1.2, 0.03);
        Tech.particle(w, ParticleTypes.ELECTRIC_SPARK, p.getPos().add(0, 1.2, 0), 16, 1.5, 0.2);
        Tech.sound(w, p.getPos(), SoundEvents.ENTITY_PHANTOM_FLAP, 2f, 0.6f);
        Tech.sound(w, p.getPos(), SoundEvents.ENTITY_LIGHTNING_BOLT_THUNDER, 0.4f, 1.8f);
        Tech.sound(w, p.getPos(), ModSounds.SHADOW, 1f, 1f);
        return nue;
    }

    /** Sink into the shadows and burst out. */
    public static boolean shadowDive(ServerPlayerEntity p, PlayerState st) {
        ServerWorld w = p.getServerWorld();
        int duration = ReleasedTimeline.SHADOW_DURATION;
        float radius = 6.5f;
        if (!TechniqueEngine.releaseNow(p)) return false;
        ShadowFloor.step(p);
        p.addStatusEffect(new StatusEffectInstance(StatusEffects.INVISIBILITY, duration, 0, false, false, true));
        p.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, duration, 2, false, false, true));
        p.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, duration, 1, false, false, true));
        Fx.shadow(w,p.getPos(),SHADOW,3f,18,1);
        Tech.sound(w, p.getPos(), SoundEvents.ENTITY_ENDERMAN_TELEPORT, 1f, 0.5f);
        Tech.sound(w, p.getPos(), ModSounds.SHADOW, 1f, 0.8f);
        TechniqueEngine.repeatAfterRelease(p, ReleasedTimeline.SHADOW_TRAIL_COUNT, ReleasedTimeline.SHADOW_TRAIL_INTERVAL, i -> {
            if (!Tech.alive(p) || p.getWorld() != w) return;
            Fx.shadow(w,p.getPos(),SHADOW,1.05f,9,3);
        });
        TechniqueEngine.afterRelease(p, duration, () -> {
            if (!Tech.alive(p) || p.getWorld() != w) return;
            Vec3d c = p.getPos();
            Fx.shadow(w,c,SHADOW,radius,19,2);
            Tech.sound(w, c, SoundEvents.ENTITY_EVOKER_CAST_SPELL, 1f, 0.6f);
            Tech.sound(w, c, ModSounds.SHADOW, 1.2f, 0.6f);
            for (LivingEntity e : Tech.around(w, c, radius, p)) {
                if (!Tech.hurt(e, p, 6.7f)) continue;
                e.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 75, 2));
                Tech.knockFrom(e, c, 0.6, 0.3);
            }
        });
        return true;
    }

    public static boolean domain(ServerPlayerEntity p, PlayerState st) {
        return TechniqueEngine.releaseNow(p) && DomainManager.open(p, DomainManager.Type.GARDEN);
    }
}
