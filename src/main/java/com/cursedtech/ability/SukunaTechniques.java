package com.cursedtech.ability;

import com.cursedtech.Fx;
import com.cursedtech.Tech;
import com.cursedtech.combat.DestructionEngine;
import com.cursedtech.combat.TechniqueClashEngine;
import com.cursedtech.combat.TechniqueClashRules;
import com.cursedtech.domain.DomainManager;
import com.cursedtech.entity.TechniqueProjectileEntity;
import com.cursedtech.state.PlayerState;
import com.cursedtech.state.PlayerStates;
import net.minecraft.entity.LivingEntity;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

public final class SukunaTechniques {
    public static final int CRIMSON = 0xE0303A;
    public static final int FIRE = 0xFF7A1A;

    private SukunaTechniques() {}

    /** Dismantle: three flying slashes. */
    public static boolean dismantle(ServerPlayerEntity p, PlayerState st) {
        ServerWorld w = p.getServerWorld();
        if (!TechniqueEngine.prepare(p, FixedWindup.DISMANTLE, 0, () -> {
            if (!Tech.alive(p) || p.getWorld() != w) return;
            Vec3d look = Tech.look(p);
            Vec3d hand = GojoTechniques.hand(p);
            for (int k = -1; k <= 1; k++) {
                Vec3d d = look.rotateY((float) Math.toRadians(8 * k));
                long lease = st.furnace.lease();
                TechniqueProjectileEntity.shoot(p, TechniqueProjectileEntity.SLASH, hand, d, 2.2, 1.65f, 12f, 28)
                    .onDismantleContact(target -> primeFurnace(p, w, st, target, FurnaceRules.Primer.DISMANTLE, lease));
            }
        })) return false;
        p.swingHand(net.minecraft.util.Hand.MAIN_HAND, true);
        Fx.send(w, Fx.DISMANTLE_CUT, GojoTechniques.hand(p), Tech.look(p), CRIMSON, 0.75f, 4, 0);
        return true;
    }

    /** Cleave: adapts to the target's toughness. */
    public static boolean cleave(ServerPlayerEntity p, PlayerState st) {
        ServerWorld w = p.getServerWorld();
        LivingEntity t = Tech.meleeTarget(p, 7.5);
        if (t == null) {
            p.sendMessage(Text.translatable("msg.cursedtech.no_target").formatted(Formatting.GRAY), true);
            return false;
        }
        float total = Math.min(78f, 10.5f + t.getMaxHealth() * 0.39f);
        long lease = st.furnace.lease();
        if (!TechniqueEngine.prepare(p, FixedWindup.CLEAVE, 0, () -> {
            cleaveStrike(p, w, t, st, lease, total, 0);
            for (int i = 1; i < 4; i++) {
                final int strike = i;
                TechniqueEngine.afterRelease(p, FixedWindup.cleaveFollowupDelay(i), () -> cleaveStrike(p, w, t, st, lease, total, strike));
            }
        })) return false;
        p.swingHand(net.minecraft.util.Hand.MAIN_HAND, true);
        Fx.send(w, Fx.CLEAVE_CUT, GojoTechniques.hand(p), Tech.look(p), CRIMSON, 0.85f, 5, 0);
        return true;
    }

    private static void cleaveStrike(ServerPlayerEntity p, ServerWorld w, LivingEntity t, PlayerState st, long lease, float total, int i) {
            if (!Tech.alive(p) || !Tech.alive(t) || p.getWorld() != w || t.getWorld() != w) return;
            Vec3d c = t.getPos().add(0, t.getHeight() * 0.5, 0);
            if (t.squaredDistanceTo(p) > 9 * 9 || !Tech.hurt(t, p, total / 4f)) return;
            primeFurnace(p, w, st, t, FurnaceRules.Primer.CLEAVE, lease);
            Vec3d cut = c.subtract(p.getEyePos()).normalize().rotateY((i % 2 == 0 ? -1 : 1) * 0.35f);
            Fx.send(w, Fx.CLEAVE_CUT, c, cut, CRIMSON, 1.4f + t.getWidth(), 8, 0);
            com.cursedtech.audio.AudioEngine.impact(w, c, "cleave");
            if (i == 3) {
                com.cursedtech.combat.DestructionEngine.sphere(w,p,c,1.85,com.cursedtech.combat.DestructionEngine.Profile.CLEAVE);
                Fx.send(w, Fx.CLEAVE_CUT, c, cut.rotateY(1.1f), CRIMSON, 2.45f, 10, 0);
                Fx.shake(w, c, 0.8f, 8, 10);
            }
    }

    private static void primeFurnace(ServerPlayerEntity p, ServerWorld w, PlayerState st, LivingEntity target,
                                     FurnaceRules.Primer primer, long lease) {
        if (!Tech.alive(p) || p.isSpectator() || p.getWorld() != w || !PlayerStates.is(p, "sukuna")
            || target.getWorld() != w || p.isTeammate(target) || Tech.isAlly(p, target)) return;
        long now = w.getTime();
        boolean wasReady = st.furnace.ready(now);
        if (st.furnace.mark(primer, now, lease) && !wasReady && st.furnace.ready(now))
            p.sendMessage(Text.translatable("msg.cursedtech.fuga_ready").formatted(Formatting.GOLD), true);
    }

    /** Open: Flame Arrow (Fuga), with a server-owned charge. */
    public static final ChargedCaster FUGA_CHARGER = fugaCharger(ProjectileChargeProfile.FUGA);
    public static final ChargedCaster MAXIMUM_FUGA_CHARGER = fugaCharger(ProjectileChargeProfile.MAXIMUM_FUGA);

    private static ChargedCaster fugaCharger(ProjectileChargeProfile profile) {
        return new ChargedCaster() {
            @Override
            public boolean canStart(ServerPlayerEntity p, ServerWorld w, PlayerState st) {
                if (st.furnace.ready(w.getTime())) return true;
                p.sendMessage(Text.translatable("msg.cursedtech.fuga_primers").formatted(Formatting.GOLD), true);
                return false;
            }

            @Override
            public boolean canMaintain(ServerPlayerEntity p, ServerWorld w, PlayerState st) {
                return st.furnace.ready(w.getTime());
            }

            @Override
            public void start(ServerPlayerEntity p, ServerWorld w, PlayerState st) {
                String chant = profile == ProjectileChargeProfile.MAXIMUM_FUGA
                    ? "msg.cursedtech.maximum_output_fuga" : "msg.cursedtech.fuga_chant";
                p.sendMessage(Text.translatable(chant).formatted(Formatting.GOLD, Formatting.ITALIC), true);
                Fx.fuga(w, Fx.SPHERE, GojoTechniques.hand(p), FIRE, 0.35f, 7);
            }

            @Override
            public void tick(ServerPlayerEntity p, ServerWorld w, PlayerState st, int chargeTicks) {
                int i = chargeTicks - 1;
                if (i < 0 || i >= profile.maxTicks() - 1) return;
                double a = i * 0.6;
                Vec3d c = p.getPos().add(Math.cos(a) * 1.2, 0.3 + Math.min(i, 19) * 0.08, Math.sin(a) * 1.2);
                Tech.particle(w, ParticleTypes.FLAME, c, 3, 0.05, 0.02);
                Tech.particle(w, ParticleTypes.FLAME, GojoTechniques.hand(p), 2, 0.1, 0.01);
                if (i % 5 == 0) {
                    Fx.fuga(w, Fx.SPHERE, GojoTechniques.hand(p), FIRE, 0.35f + Math.min(i, 19) * 0.03f, 7);
                    Tech.sound(w, p.getPos(), SoundEvents.BLOCK_FIRE_AMBIENT, 0.25f, 0.8f);
                }
            }

            @Override
            public boolean cast(ServerPlayerEntity p, ServerWorld w, PlayerState st, int chargeTicks) {
                long now = w.getTime(), lease = st.furnace.lease();
                if (!Tech.alive(p) || p.getWorld() != w || !st.furnace.ready(now)) return false;
                var output = profile.at(chargeTicks);
                Vec3d hand = GojoTechniques.hand(p);
                Vec3d look = Tech.look(p);
                var arrow = TechniqueProjectileEntity.shoot(p, TechniqueProjectileEntity.FIRE_ARROW, hand, look,
                    output.speed(), output.scale(), output.damage(), 50);
                if (w.getEntity(arrow.getUuid()) != arrow || !st.furnace.consume(now, lease)) {
                    arrow.discard();
                    return false;
                }
                arrow.tagFurnaceShrine(DomainManager.ownShrineAt(p, p.getPos()));
                Fx.send(w, Fx.BEAM, hand, look, FIRE, 3.5f, 6, 0);
                Fx.shake(w, p.getPos(), 0.9f, 8, 10);
                return true;
            }
        };
    }

    /** World-cutting slash: a focused cut along the line of sight. */
    public static boolean worldSlash(ServerPlayerEntity p, PlayerState st) {
        ServerWorld w = p.getServerWorld();
        // Commit the line in world space. Turning or strafing during the seven
        // ticks must not silently aim a different cut at someone who dodged it.
        Vec3d origin = p.getEyePos(), dir = Tech.look(p).normalize();
        int fxId = Fx.newId();
        if (!TechniqueEngine.prepare(p, 7, fxId, () -> releaseWorldSlash(p, w, origin, dir))) return false;
        Fx.send(w, Fx.WORLD_SLASH_CHARGE, origin.add(dir.multiply(.85)), dir, CRIMSON, .62f, 7, fxId);
        return true;
    }

    private static void releaseWorldSlash(ServerPlayerEntity p, ServerWorld w, Vec3d a, Vec3d dir) {
        if (!Tech.alive(p) || p.getWorld() != w || DomainManager.blockProjectile(w,p.getEyePos(),a,p,0f)) return;
        float damage = 46f;
        double radius = 2.05;
        double reach = 51;
        Vec3d previous = a;
        Vec3d barrierEnd = null;
        for (double step = Math.min(1, reach); step <= reach; step = Math.min(step + 1, reach)) {
            Vec3d next = a.add(dir.multiply(step));
            if (DomainManager.blockProjectile(w, previous, next, p, 0f)) {
                barrierEnd = next;
                reach = a.distanceTo(previous);
                break;
            }
            previous = next;
            if (step >= reach) break;
        }
        double clippedReach=reach;
        Vec3d last=previous,barrier=barrierEnd;
        TechniqueEngine.queueLineRelease(p,a,a.add(dir.multiply(reach)),radius,damage,CRIMSON,true,
            clash->finishWorldSlash(p,w,a,dir,damage,radius,clippedReach,last,barrier,clash));
    }

    private static void finishWorldSlash(ServerPlayerEntity p,ServerWorld w,Vec3d a,Vec3d dir,float damage,
            double radius,double reach,Vec3d previous,Vec3d barrierEnd,TechniqueClashEngine.LineClash clash) {
        float remainingPower = clash == null ? damage : clash.remainingPower();
        boolean stoppedAtClash = clash != null && remainingPower == 0f;
        if (stoppedAtClash) {
            reach = clash.distance();
        } else if (barrierEnd != null) {
            DomainManager.blockProjectile(w, previous, barrierEnd, p, remainingPower);
        }
        if (reach < .05) return;
        Vec3d b = a.add(dir.multiply(reach));
        if (clash == null) com.cursedtech.audio.AudioEngine.impact(w, b, "world_slash");
        Fx.wideBeam(w, a, b, CRIMSON, (float) radius, 24);
        Fx.send(w, Fx.SLASH, a.add(dir.multiply(stoppedAtClash ? Math.min(3, reach) : 3)), dir, CRIMSON, 3f, 10, 0);
        Fx.flashArea(w, a, 18, 0xFFFFFF, 0.23f);
        Fx.shake(w, a, 1.4f, 12, 30);
        Tech.sound(w, a, SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, 0.35f, 0.5f);
        Box box = new Box(a, b).expand(radius);
        for (LivingEntity e : w.getEntitiesByClass(LivingEntity.class, box,
                e -> e != p && e.isAlive() && !Tech.isAlly(p, e))) {
            Vec3d c = e.getPos().add(0, e.getHeight() * 0.5, 0);
            if (Tech.distToSegment(c, a, b) < radius + e.getWidth() * 0.5) {
                float targetPower = clash == null ? damage : TechniqueClashRules.linePower(
                    damage, remainingPower, clash.distance(), c.subtract(a).dotProduct(dir));
                if (targetPower <= 0f || DomainManager.blockProjectile(w,a,c,p,0f) || !Tech.hurt(e, p, targetPower)) continue;
                Fx.send(w, Fx.SLASH, c, dir.crossProduct(new Vec3d(0, 1, 0)).add(0, 0.3, 0), CRIMSON, 2f + e.getWidth(), 10, 0);
                Tech.dust(w, 0x8A0010, 2f, c, 9, 0.5);
            }
        }
        // Divide the long spatial cut into short slices so the per-tick budget can recover.
        double terrainRadius = 1.9;
        double cutReach = TechniqueClashRules.lineTerrainEnd(reach, terrainRadius, stoppedAtClash);
        for (int part = 0; part < (int) Math.ceil(cutReach / 8); part++) {
            int i = part;
            TechniqueEngine.afterRelease(p, 1 + i, () -> {
                if (!Tech.alive(p) || p.getWorld() != w) return;
                Vec3d from = a.add(dir.multiply(Math.max(1.5, i * 8.0)));
                Vec3d to = a.add(dir.multiply(Math.min(cutReach, (i + 1) * 8.0)));
                if (from.distanceTo(a) <= to.distanceTo(a)) {
                    DestructionEngine.trail(w, p, from, to, terrainRadius, DestructionEngine.Profile.WORLD_SLASH);
                }
            });
        }
        for (double t = 1; t <= reach; t += 2.5) Tech.particle(w, ParticleTypes.SWEEP_ATTACK, a.add(dir.multiply(t)), 1, 0, 0);
        Fx.send(w, Fx.SLASH, b, dir, CRIMSON, (float) radius, 8, 0);
    }

    public static boolean domain(ServerPlayerEntity p, PlayerState st) {
        return TechniqueEngine.releaseNow(p) && DomainManager.open(p, DomainManager.Type.SHRINE);
    }

    /** Regeneration with reverse cursed technique. */
    public static void passive(ServerPlayerEntity p, PlayerState st) {
        if (++st.passiveTimer < 40) return;
        st.passiveTimer = 0;
        if (Float.isFinite(st.energy) && st.energy > 20 && p.getHealth() < p.getMaxHealth()) {
            p.heal(1f);
            if (!p.isCreative()) st.energy = st.energyRhythm.spend(st.energy,1);
        }
    }
}
