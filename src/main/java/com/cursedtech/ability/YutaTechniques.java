package com.cursedtech.ability;

import com.cursedtech.Fx;
import com.cursedtech.Tech;
import com.cursedtech.combat.TechniqueClashEngine;
import com.cursedtech.combat.TechniqueClashRules;
import com.cursedtech.domain.DomainManager;
import com.cursedtech.entity.RikaEntity;
import com.cursedtech.registry.ModEntities;
import com.cursedtech.registry.ModParticles;
import com.cursedtech.state.PlayerState;
import com.cursedtech.state.PlayerStates;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.entity.LivingEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class YutaTechniques {
    public static final int COLOR = 0x6AE8D5;
    public static final int RIKA_COLOR = 0xF485BF;
    public static final int SUMMON_SLOT = 1;
    public static final int SUMMON_LIFE = YutaBalance.RIKA_LIFE;
    public static final float REVERSE_HEALTH = YutaBalance.heal(false);
    private static final Map<UUID, RikaEntity> RIKA = new HashMap<>();

    private YutaTechniques() {}

    public static void init() {
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> dismiss(handler.getPlayer()));
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player, origin, destination) -> dismiss(player));
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity instanceof ServerPlayerEntity player) dismiss(player);
        });
        // Confirmed combat only: no indiscriminate player hunting.
        ServerLivingEntityEvents.AFTER_DAMAGE.register((target,source,base,taken,blocked)->{
            if(blocked||taken<=0)return;
            if(source.getAttacker() instanceof ServerPlayerEntity player && PlayerStates.is(player,"yuta")){
                RikaEntity rika=activeRika(player);
                if(rika!=null)rika.markTarget(target);
            }
            if(target instanceof ServerPlayerEntity player && PlayerStates.is(player,"yuta")
                && source.getAttacker() instanceof LivingEntity attacker){
                RikaEntity rika=activeRika(player);
                if(rika!=null)rika.markTarget(attacker);
            }
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> RIKA.values().removeIf(rika -> !Tech.alive(rika)));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> RIKA.clear());
    }

    public static RikaEntity activeRika(ServerPlayerEntity player) {
        RikaEntity rika = RIKA.get(player.getUuid());
        return Tech.alive(player) && !player.isSpectator() && PlayerStates.is(player, "yuta")
            && Tech.alive(rika) && rika.isBoundTo(player) && rika.getWorld() == player.getWorld() ? rika : null;
    }

    public static void dismiss(ServerPlayerEntity player) {
        RikaEntity rika = RIKA.remove(player.getUuid());
        if (rika != null) rika.dismiss();
    }

    private static boolean bonded(ServerPlayerEntity p){
        RikaEntity rika=activeRika(p);
        return rika!=null&&p.squaredDistanceTo(rika)<=12*12&&!com.cursedtech.domain.DomainEngine.separates(p,rika);
    }

    public static void passive(ServerPlayerEntity p,PlayerState st){
        if(st.guardTicks<=0&&bonded(p))st.energy=Math.min(YutaBalance.ENERGY,st.energy+.10f);
    }

    public static boolean slash(ServerPlayerEntity player, PlayerState state) {
        ServerWorld world = player.getServerWorld();
        if (!TechniqueEngine.prepare(player, FixedWindup.YUTA_SLASH, 0, () -> {
            if (canContinue(player, world)) {
                boolean bond=bonded(player),domain=DomainManager.owns(player,DomainManager.Type.SWORDS);
                traceStrike(player,13,1.35,YutaBalance.slash(bond,domain,false),COLOR,.58,false);
            }
        })) return false;
        Tech.sound(world, player.getPos(), SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, 0.7f, 1.6f);
        return true;
    }

    public static boolean summon(ServerPlayerEntity player, PlayerState state) {
        return TechniqueEngine.releaseNow(player) && spawnRika(player);
    }

    /** Summon primitive, also used by the companion lifecycle GameTest. */
    public static boolean spawnRika(ServerPlayerEntity player) {
        ServerWorld world = player.getServerWorld();
        RikaEntity rika = ModEntities.RIKA.create(world);
        if (rika == null) return false;
        Vec3d look = Vec3d.fromPolar(0, player.getYaw());
        Vec3d flank = new Vec3d(-look.z, 0, look.x).multiply(2.2);
        Vec3d center = player.getPos();
        Vec3d spawn = center.add(flank).add(0, 0.2, 0);
        if (!spawnAt(rika, player, spawn) && !spawnAt(rika, player, center.subtract(flank).add(0, 0.2, 0))
            && !spawnAt(rika, player, center.add(0, 1, 0))) {
            player.sendMessage(Text.translatable("msg.cursedtech.rika_space").formatted(Formatting.GRAY), true);
            return false;
        }
        rika.bind(player, SUMMON_LIFE);
        if (!world.spawnEntity(rika)) return false;
        RikaEntity previous = RIKA.put(player.getUuid(), rika);
        if (previous != null) previous.dismiss();
        Vec3d at = rika.getPos();
        Fx.yutaAura(world,at,RIKA_COLOR,3.2f,24,0);
        Tech.sound(world, at, SoundEvents.ENTITY_EVOKER_CAST_SPELL, 1f, 0.55f);
        return true;
    }

    private static boolean spawnAt(RikaEntity rika, ServerPlayerEntity player, Vec3d pos) {
        if (!DomainManager.canMoveTo(player, pos)) return false;
        rika.refreshPositionAndAngles(pos.x, pos.y, pos.z, player.getYaw(), 0);
        return rika.getWorld().isSpaceEmpty(rika, rika.getBoundingBox());
    }

    public static boolean beam(ServerPlayerEntity player, PlayerState state) {
        RikaEntity rika = activeRika(player);
        if (rika == null || player.squaredDistanceTo(rika) > 16 * 16 || !player.canSee(rika) || com.cursedtech.domain.DomainEngine.separates(player,rika)) {
            player.sendMessage(Text.translatable("msg.cursedtech.rika_required").formatted(Formatting.GRAY), true);
            return false;
        }
        ServerWorld world = player.getServerWorld();
        int fxId = Fx.newId();
        if (!TechniqueEngine.prepare(player, FixedWindup.RIKA_BEAM, fxId, () -> {
            boolean amplified = DomainManager.owns(player, DomainManager.Type.SWORDS);
            Vec3d from = rika.getPos().add(0, rika.getHeight() * 0.75, 0);
            Vec3d aim = player.getEyePos().subtract(from);
            Fx.send(world,Fx.YUTA_TRACE,from,aim,RIKA_COLOR,.24f,12,0);
            traceStrike(player, amplified ? 44 : 36, amplified ? 2.15 : 1.75,
                YutaBalance.beam(amplified), RIKA_COLOR, 1.05, true);
        }, rika::cancelBeam, () -> canContinue(player, world) && beamPartner(player) == rika)) return false;
        rika.prepareBeam();
        Vec3d focus = player.getEyePos().add(Tech.look(player).multiply(0.7));
        Fx.send(world, Fx.YUTA_AURA, focus, new Vec3d(2,0,0), RIKA_COLOR, 1.35f, 13, fxId);
        return true;
    }

    private static RikaEntity beamPartner(ServerPlayerEntity p) {
        RikaEntity rika=activeRika(p);
        return rika!=null && p.squaredDistanceTo(rika)<=16*16 && p.canSee(rika)
            && !com.cursedtech.domain.DomainEngine.separates(p,rika)?rika:null;
    }

    public static final ChargedCaster MAXIMUM_RIKA_CHARGER = new ChargedCaster() {
        @Override public boolean canStart(ServerPlayerEntity p,ServerWorld w,PlayerState st){
            if(beamPartner(p)!=null)return true;
            p.sendMessage(Text.translatable("msg.cursedtech.rika_required").formatted(Formatting.GRAY),true);
            return false;
        }
        @Override public boolean canMaintain(ServerPlayerEntity p,ServerWorld w,PlayerState st){
            return beamPartner(p)!=null;
        }
        @Override public void start(ServerPlayerEntity p,ServerWorld w,PlayerState st){
            p.sendMessage(Text.translatable("msg.cursedtech.maximum_output_rika").formatted(Formatting.LIGHT_PURPLE,Formatting.BOLD),true);
        }
        @Override public void tick(ServerPlayerEntity p,ServerWorld w,PlayerState st,int ticks){
            p.addStatusEffect(new net.minecraft.entity.effect.StatusEffectInstance(net.minecraft.entity.effect.StatusEffects.SLOWNESS,2,1,false,false,false));
            if(ticks%4!=0)return;
            RikaEntity rika=beamPartner(p);
            if(rika==null)return;
            Vec3d focus=p.getEyePos().add(Tech.look(p).multiply(.7));
            Fx.send(w,Fx.YUTA_AURA,focus,new Vec3d(2,0,0),RIKA_COLOR,.85f+ticks*.045f,6,0);
            Vec3d from=rika.getPos().add(0,rika.getHeight()*.75,0);
            Fx.send(w,Fx.YUTA_TRACE,from,focus.subtract(from),RIKA_COLOR,.18f+ticks*.008f,5,0);
        }
        @Override public boolean cast(ServerPlayerEntity p,ServerWorld w,PlayerState st,int ticks){
            RikaEntity rika=beamPartner(p);
            if(!canContinue(p,w)||rika==null)return false;
            var profile=MaximumCompanionProfiles.beam(ticks,DomainManager.owns(p,DomainManager.Type.SWORDS));
            rika.releaseMaximumBeam();
            Vec3d from=rika.getPos().add(0,rika.getHeight()*.75,0);
            Fx.send(w,Fx.YUTA_TRACE,from,p.getEyePos().subtract(from),RIKA_COLOR,.45f,12,0);
            traceStrike(p,profile.range(),profile.radius(),profile.damage(),RIKA_COLOR,profile.knockback(),true);
            return true;
        }
    };

    public static boolean heal(ServerPlayerEntity player, PlayerState state) {
        if (player.getHealth() >= player.getMaxHealth()) return false;
        ServerWorld world = player.getServerWorld();
        if (!TechniqueEngine.prepare(player, FixedWindup.REVERSE_HEAL, 0, () -> {
            if (!canContinue(player, world)) return;
            player.heal(YutaBalance.heal(bonded(player)));
            Fx.yutaAura(world,player.getPos(),COLOR,1.8f,20,1);
            Tech.sound(world, player.getPos(), SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 1.35f);
        })) return false;
        Fx.yutaAura(world,player.getPos(),COLOR,1.1f,12,1);
        return true;
    }

    public static boolean domain(ServerPlayerEntity player, PlayerState state) {
        if (!TechniqueEngine.releaseNow(player) || !DomainManager.open(player, DomainManager.Type.SWORDS)) return false;
        com.cursedtech.domain.SwordCopy.hint(player);
        return true;
    }

    public static void chargedKatana(ServerPlayerEntity player) {
        boolean isYuta=PlayerStates.is(player,"yuta");
        traceStrike(player,isYuta?11:8,1.65,isYuta?YutaBalance.slash(bonded(player),DomainManager.owns(player,DomainManager.Type.SWORDS),true):15f,COLOR,.95,false);
    }

    private static boolean canContinue(ServerPlayerEntity player, ServerWorld world) {
        return Tech.alive(player) && !player.isSpectator() && player.getWorld() == world && PlayerStates.is(player, "yuta");
    }

    private static void traceStrike(ServerPlayerEntity player, double range, double radius, float damage,
                                    int color, double knockback, boolean beam) {
        ServerWorld world = player.getServerWorld();
        Vec3d start = player.getEyePos();
        Vec3d dir = beam ? Tech.look(player).normalize() : Tech.look(player);
        double length = start.distanceTo(Tech.rayBlock(player, range).getPos());
        Vec3d end = start;
        Vec3d barrierEnd = null;
        for (double distance = Math.min(0.5, length); distance > 0; distance = Math.min(distance + 0.5, length)) {
            Vec3d next = start.add(dir.multiply(distance));
            if (DomainManager.blockProjectile(world, end, next, player, beam ? 0f : damage)) {
                if (beam) barrierEnd = next;
                break;
            }
            end = next;
            if (distance >= length) break;
        }
        if(beam){
            Vec3d clippedEnd=end,barrier=barrierEnd;
            TechniqueEngine.queueLineRelease(player,start,end,radius,damage,color,false,
                clash->finishTrace(player,world,start,dir,clippedEnd,barrier,radius,damage,color,knockback,true,clash));
        }else finishTrace(player,world,start,dir,end,barrierEnd,radius,damage,color,knockback,false,null);
    }

    private static void finishTrace(ServerPlayerEntity player,ServerWorld world,Vec3d start,Vec3d dir,Vec3d end,
            Vec3d barrierEnd,double radius,float damage,int color,double knockback,boolean beam,TechniqueClashEngine.LineClash clash) {
        float remainingPower = clash == null ? damage : clash.remainingPower();
        boolean stoppedAtClash = clash != null && remainingPower == 0f;
        if (stoppedAtClash) {
            end = start.add(dir.multiply(clash.distance()));
        } else if (barrierEnd != null) {
            DomainManager.blockProjectile(world, end, barrierEnd, player, remainingPower);
        }
        float visibleLength = (float) start.distanceTo(end);
        if (visibleLength < 0.05f) return;
        Fx.send(world,Fx.YUTA_TRACE,start,end.subtract(start),color,(float)radius,beam?15:10,0);
        Box path = new Box(start, end).expand(radius);
        for (LivingEntity target : world.getEntitiesByClass(LivingEntity.class, path,
            e -> e.isAlive() && !e.isSpectator() && !Tech.isAlly(player, e))) {
            Box hit = target.getBoundingBox().expand(radius);
            if (!hit.contains(start) && hit.raycast(start, end).isEmpty()) continue;
            Vec3d center = target.getBoundingBox().getCenter();
            float targetPower = clash == null ? damage : TechniqueClashRules.linePower(
                damage, remainingPower, clash.distance(), center.subtract(start).dotProduct(dir));
            if (targetPower <= 0f) continue;
            if (world.raycast(new RaycastContext(start, center, RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE, player)).getType() != HitResult.Type.MISS
                || DomainManager.blockProjectile(world, start, center, player, 0f)) continue;
            if (!Tech.hurt(target, player, targetPower)) continue;
            RikaEntity companion=activeRika(player);
            if(companion!=null)companion.markTarget(target);
            Tech.knockFrom(target, start, knockback, 0.15);
            Fx.yutaAura(world,center,color,.75f,9,3);
        }
        if (!beam) Tech.sound(world, start, SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, 1.15f, 0.85f);
        if (beam) {
            if (clash == null) com.cursedtech.audio.AudioEngine.impact(world, end, "rika_beam");
            Fx.shake(world, start, 0.6f, 13, 22);
            double terrainRadius = radius * 1.25;
            double terrainStart = Math.min(1.5, visibleLength);
            double terrainEnd = TechniqueClashRules.lineTerrainEnd(
                stoppedAtClash ? clash.distance() : visibleLength, terrainRadius, stoppedAtClash);
            if (terrainEnd >= terrainStart) {
                Vec3d cutEnd = stoppedAtClash ? start.add(dir.multiply(terrainEnd)) : end;
                com.cursedtech.combat.DestructionEngine.trail(world, player, start.add(dir.multiply(terrainStart)), cutEnd,
                    terrainRadius, com.cursedtech.combat.DestructionEngine.Profile.RIKA_BEAM);
            }
        } else {
            com.cursedtech.combat.DestructionEngine.impact(world,player,end,radius,
                com.cursedtech.combat.DestructionEngine.Profile.YUTA_SLASH);
        }
    }
}
