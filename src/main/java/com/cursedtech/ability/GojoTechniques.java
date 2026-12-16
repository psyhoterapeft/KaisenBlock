package com.cursedtech.ability;

import com.cursedtech.vfx.EffectProfile;

import com.cursedtech.Fx;
import com.cursedtech.Tech;
import com.cursedtech.domain.BriefVoidRules;
import com.cursedtech.domain.DomainManager;
import com.cursedtech.entity.TechniqueProjectileEntity;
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
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

public final class GojoTechniques {
    public static final int BLUE = 0x3FA9FF;
    public static final int RED = 0xFF2A3A;
    public static final int PURPLE = 0xA040FF;

    public static final ChargedCaster PURPLE_CHARGER = purpleCharger(false);
    public static final ChargedCaster MAXIMUM_PURPLE_CHARGER = purpleCharger(true);

    private static ChargedCaster purpleCharger(boolean maximumOutput) {
        return new ChargedCaster() {
            @Override
            public void start(ServerPlayerEntity p, ServerWorld w, PlayerState st) {
                if (!Tech.alive(p) || p.getServerWorld() != w) return;
                String chant = maximumOutput ? "msg.cursedtech.maximum_output_purple" : "msg.cursedtech.purple_chant";
                p.sendMessage(Text.translatable(chant)
                    .formatted(Formatting.LIGHT_PURPLE, Formatting.ITALIC), true);
            }

            @Override
            public void tick(ServerPlayerEntity p, ServerWorld w, PlayerState st, int chargeTicks) {
                if (!Tech.alive(p) || p.getServerWorld() != w) return;
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 2, 3, false, false, false));
                if (chargeTicks < 6 || (chargeTicks - 6) % 5 != 0) return;

                int stage = Math.min(5, (chargeTicks - 6) / 5);
                Vec3d look = Tech.look(p);
                Vec3d base = p.getEyePos().add(look.multiply(1.6)).add(0, -0.2, 0);
                double off = 1.6 * (1.0 - stage / 6.0);
                Vec3d axis = right(look);
                double phase = stage * .72;
                Vec3d r = axis.multiply(Math.cos(phase)).add(look.crossProduct(axis).multiply(Math.sin(phase)));
                Fx.send(w, Fx.SPHERE, base.add(r.multiply(-off)), EffectProfile.BLUE.radial, BLUE, 0.45f, 6, 0);
                Fx.send(w, Fx.SPHERE, base.add(r.multiply(off)), EffectProfile.RED.radial, RED, 0.45f, 6, 0);
                if (stage >= 2) Fx.send(w, Fx.PURPLE_CHARGE, base, Vec3d.ZERO, PURPLE, .30f + stage * .12f, 6, 0);
                Tech.sound(w, base, SoundEvents.BLOCK_BEACON_AMBIENT, 0.2f, 1.0f + stage * 0.15f);
            }

            @Override
            public boolean cast(ServerPlayerEntity p, ServerWorld w, PlayerState st, int chargeTicks) {
                if (!Tech.alive(p) || p.getServerWorld() != w) return false;
                PurpleChargeProfile profile = PurpleChargeProfile.fromTicks(chargeTicks, maximumOutput);
                double progress = PurpleChargeProfile.progress(chargeTicks, maximumOutput);
                int recovery = maximumOutput ? PurpleChargeProfile.MAXIMUM_RECOVERY_TICKS : 32;
                p.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS,
                    Math.max(1, recovery - chargeTicks), 3, false, false, false));
                Vec3d look = Tech.look(p);
                Vec3d start = p.getEyePos().add(look.multiply(2.0)).add(0, -0.2, 0);
                TechniqueProjectileEntity.shoot(p, TechniqueProjectileEntity.PURPLE, start, look,
                    profile.speed(), profile.radius(), profile.damage(), 75);
                Fx.send(w, Fx.RING, start, EffectProfile.PURPLE.radial, PURPLE, (float) (4.0 + 2.0 * progress), 14, 0);
                Fx.flashArea(w, start, 14, PURPLE, (float) (0.14 + 0.09 * progress));
                Fx.shake(w, start, (float) (0.8 + 0.7 * progress), 14, 26);
                return true;
            }
        };
    }

    /** Opt-in Maximum Output variant; ordinary Blue remains the instant caster below. */
    public static final ChargedCaster MAXIMUM_BLUE_CHARGER = new ChargedCaster() {
        @Override
        public void start(ServerPlayerEntity p, ServerWorld w, PlayerState st) {
            if (!Tech.alive(p) || p.getServerWorld() != w) return;
            p.sendMessage(Text.translatable("msg.cursedtech.maximum_output_blue")
                .formatted(Formatting.AQUA, Formatting.BOLD), true);
            Fx.send(w, Fx.SPHERE, hand(p), EffectProfile.BLUE.radial, BLUE, 0.45f, 6, 0);
        }

        @Override
        public void tick(ServerPlayerEntity p, ServerWorld w, PlayerState st, int chargeTicks) {
            if (!Tech.alive(p) || p.getServerWorld() != w) return;
            p.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 2, 2, false, false, false));
            if ((chargeTicks & 1) != 0) return;
            double progress = Math.max(0, Math.min(1,
                (chargeTicks - MaximumOutputBlueProfile.MIN_CHARGE_TICKS)
                    / (double) (MaximumOutputBlueProfile.MAX_CHARGE_TICKS - MaximumOutputBlueProfile.MIN_CHARGE_TICKS)));
            Vec3d base = hand(p);
            Fx.send(w, Fx.SPHERE, base, EffectProfile.BLUE.radial, BLUE, (float) (0.38 + 0.28 * progress), 5, 0);
            Tech.particle(w, ParticleTypes.END_ROD, base, 2 + (int) (progress * 3), 0.4 + progress * 0.25, 0.04);
            if (chargeTicks % 4 == 0)
                Tech.sound(w, base, SoundEvents.BLOCK_BEACON_AMBIENT, 0.2f, (float) (1.15 + progress * 0.3));
        }

        @Override
        public boolean cast(ServerPlayerEntity p, ServerWorld w, PlayerState st, int chargeTicks) {
            if (!Tech.alive(p) || p.getServerWorld() != w) return false;
            MaximumOutputBlueProfile profile = MaximumOutputBlueProfile.fromTicks(chargeTicks);
            double progress = (Math.max(MaximumOutputBlueProfile.MIN_CHARGE_TICKS,
                Math.min(MaximumOutputBlueProfile.MAX_CHARGE_TICKS, chargeTicks))
                - MaximumOutputBlueProfile.MIN_CHARGE_TICKS)
                / (double) (MaximumOutputBlueProfile.MAX_CHARGE_TICKS - MaximumOutputBlueProfile.MIN_CHARGE_TICKS);
            Vec3d look = Tech.look(p);
            Vec3d start = p.getEyePos().add(look.multiply(2.0)).add(0, -0.2, 0);
            Vec3d center = Tech.aimPoint(p, 36).add(0, 0.6, 0);
            double pullRadius = profile.pullRadius();
            float burstRadius = profile.burstRadius();
            int duration = profile.durationTicks();
            int effectId = Fx.newId();

            p.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS,
                Math.max(1, MaximumOutputBlueProfile.RECOVERY_TICKS - chargeTicks + 1), 3, false, false, false));
            Fx.send(w, Fx.SPHERE, start, EffectProfile.BLUE.radial, BLUE, 0.55f, 8, 0);
            Fx.send(w, Fx.SPHERE, center, EffectProfile.BLUE.radial, BLUE, (float) (1.9 + 0.4 * progress), duration + 2, effectId);
            Fx.send(w, Fx.SPIRAL, center, EffectProfile.BLUE.radial, BLUE, (float) pullRadius, duration, 0);
            Fx.send(w, Fx.RING, center, EffectProfile.BLUE.radial, BLUE, (float) pullRadius, 18, 0);
            Fx.flashArea(w, center, 18, BLUE, (float) (0.18 + 0.08 * progress));
            Fx.shake(w, center, (float) (1.0 + 0.45 * progress), 12, 28);
            Tech.sound(w, center, SoundEvents.BLOCK_BEACON_ACTIVATE, 0.35f, 1.25f);

            TechniqueEngine.repeatAfterRelease(p, profile.durationTicks(), 1, i -> {
                if (!Tech.alive(p) || p.getWorld() != w) return;
                double buildup = 0.60 + 0.40 * Math.min(1, i / 8.0);
                for (LivingEntity e : Tech.around(w, center, pullRadius, p)) {
                    Vec3d to = center.subtract(e.getPos().add(0, e.getHeight() * 0.5, 0));
                    double d = to.length();
                    Vec3d pull = d > 0.4
                        ? to.multiply(buildup * profile.pullMultiplier() * Math.min(0.63, 0.15 + 0.88 / d) / d)
                        : Vec3d.ZERO;
                    e.setVelocity(e.getVelocity().multiply(0.55).add(pull));
                    e.velocityModified = true;
                    e.fallDistance = 0;
                    if (d < 2.9 && i % 5 == 0) Tech.hurt(e, p, profile.coreDamage());
                }
                if (i % 2 == 0) {
                    Tech.dust(w, BLUE, 2.0f, center, 4, 0.55);
                    Tech.particle(w, ParticleTypes.REVERSE_PORTAL, center, 7, 3.2, 0.05);
                    Tech.particle(w, ParticleTypes.ELECTRIC_SPARK, center, 3, 0.8, 0.2);
                }
                if (i % 8 == 0)
                    com.cursedtech.combat.DestructionEngine.sphere(w, p, center,
                        1.8 + 2.0 * i / (double) Math.max(1, duration - 1),
                        com.cursedtech.combat.DestructionEngine.Profile.BLUE);
                if (i == duration - 1) {
                    com.cursedtech.audio.AudioEngine.impact(w, center, "blue");
                    Fx.send(w, Fx.RING, center, EffectProfile.BLUE.radial, BLUE, burstRadius, 18, 0);
                    Fx.send(w, Fx.SPHERE, center, EffectProfile.BLUE.radial, BLUE, 1.9f, 9, 0);
                    Fx.shake(w, center, 1.35f, 9, 22);
                    for (LivingEntity e : Tech.around(w, center, burstRadius, p)) {
                        Tech.hurt(e, p, profile.burstDamage());
                        Tech.knockFrom(e, center, 1.05, 0.45);
                    }
                    com.cursedtech.combat.DestructionEngine.sphere(w, p, center, 4.4,
                        com.cursedtech.combat.DestructionEngine.Profile.BLUE);
                }
            });
            return true;
        }
    };

    private GojoTechniques() {}

    static Vec3d hand(ServerPlayerEntity p) {
        return p.getEyePos().add(Tech.look(p).multiply(0.9)).add(0, -0.25, 0);
    }

    static Vec3d right(Vec3d look) {
        Vec3d r = look.crossProduct(new Vec3d(0, 1, 0));
        return r.lengthSquared() < 1.0E-4 ? new Vec3d(1, 0, 0) : r.normalize();
    }

    /** Lapse: Blue - a singularity that drags everything in. */
    public static boolean blue(ServerPlayerEntity p, PlayerState st) {
        ServerWorld w = p.getServerWorld();
        Vec3d center = Tech.aimPoint(p, 30).add(0, 0.6, 0);
        double pullRadius = 10.25;
        float burstRadius = 5.2f;
        if (!TechniqueEngine.releaseNow(p)) return false;
        int id = Fx.newId();
        Fx.send(w, Fx.SPHERE, hand(p), EffectProfile.BLUE.radial, BLUE, 0.35f, 7, 0);
        Fx.send(w, Fx.SPHERE, center, EffectProfile.BLUE.radial, BLUE, 1.45f, 62, id);
        Fx.send(w, Fx.SPIRAL, center, EffectProfile.BLUE.radial, BLUE, (float) pullRadius, 60, 0);
        Fx.send(w, Fx.RING, center, EffectProfile.BLUE.radial, BLUE, (float) pullRadius, 14, 0);
        Fx.shake(w, center, 0.75f, 9, 22);
        Tech.sound(w, center, SoundEvents.BLOCK_BEACON_ACTIVATE, 0.35f, 1.7f);
        TechniqueEngine.repeatAfterRelease(p, ReleasedTimeline.BLUE_TICKS, 1, i -> {
            if (!Tech.alive(p) || p.getWorld() != w) return;
            double buildup = 0.55 + 0.45 * Math.min(1, i / 8.0);
            for (LivingEntity e : Tech.around(w, center, pullRadius, p)) {
                Vec3d to = center.subtract(e.getPos().add(0, e.getHeight() * 0.5, 0));
                double d = to.length();
                Vec3d pull = d > 0.4 ? to.multiply(buildup * Math.min(0.63, 0.15 + 0.88 / d) / d) : Vec3d.ZERO;
                e.setVelocity(e.getVelocity().multiply(0.55).add(pull));
                e.velocityModified = true;
                e.fallDistance = 0;
                if (d < 2.9 && i % 5 == 0) Tech.hurt(e, p, 4f);
            }
            if (i % 2 == 0) {
                Tech.dust(w, BLUE, 1.8f, center, 3, 0.5);
                Tech.particle(w, ParticleTypes.REVERSE_PORTAL, center, 6, 3.0, 0.05);
                Tech.particle(w, ParticleTypes.ELECTRIC_SPARK, center, 2, 0.6, 0.2);
            }
            if (i % 8 == 0) com.cursedtech.combat.DestructionEngine.sphere(w,p,center,1.8+2.0*i/59.0,com.cursedtech.combat.DestructionEngine.Profile.BLUE);
            if (i == 59) {
                com.cursedtech.audio.AudioEngine.impact(w, center, "blue");
                Fx.send(w, Fx.RING, center, EffectProfile.BLUE.radial, BLUE, burstRadius, 16, 0);
                Fx.send(w, Fx.SPHERE, center, EffectProfile.BLUE.radial, BLUE, 1.6f, 8, 0);
                Fx.shake(w, center, 1.2f, 8, 20);
                for (LivingEntity e : Tech.around(w, center, burstRadius, p)) {
                    Tech.hurt(e, p, 8f);
                    Tech.knockFrom(e, center, 0.9, 0.4);
                }
                com.cursedtech.combat.DestructionEngine.sphere(w,p,center,4.4,com.cursedtech.combat.DestructionEngine.Profile.BLUE);
            }
        });
        return true;
    }

    /** Reversal: Red - a repulsive blast with server-owned charge. */
    public static final ChargedCaster RED_CHARGER = redCharger(ProjectileChargeProfile.RED);
    public static final ChargedCaster MAXIMUM_RED_CHARGER = redCharger(ProjectileChargeProfile.MAXIMUM_RED);

    private static ChargedCaster redCharger(ProjectileChargeProfile profile) {
        return new ChargedCaster() {
            @Override
            public void start(ServerPlayerEntity p, ServerWorld w, PlayerState st) {
                if (profile == ProjectileChargeProfile.MAXIMUM_RED) {
                    p.sendMessage(Text.translatable("msg.cursedtech.maximum_output_red"), true);
                }
                Fx.send(w, Fx.SPHERE, hand(p), EffectProfile.RED.radial, RED, 0.3f, 6, 0);
            }

            @Override
            public void tick(ServerPlayerEntity p, ServerWorld w, PlayerState st, int chargeTicks) {
                int i = chargeTicks - 1;
                if (i < 0 || i >= profile.maxTicks() - 1) return;
                if (i % 3 == 0) Fx.send(w, Fx.SPHERE, hand(p), EffectProfile.RED.radial, RED, 0.3f + i * 0.04f, 6, 0);
                Tech.dust(w, RED, 1.2f, hand(p), 2, 0.15);
                Tech.particle(w, ParticleTypes.ELECTRIC_SPARK, hand(p), 1, 0.2, 0.1);
            }

            @Override
            public boolean cast(ServerPlayerEntity p, ServerWorld w, PlayerState st, int chargeTicks) {
                if (!Tech.alive(p) || p.getWorld() != w) return false;
                var output = profile.at(chargeTicks);
                Vec3d start = hand(p);
                Vec3d look = Tech.look(p);
                TechniqueProjectileEntity.shoot(p, TechniqueProjectileEntity.RED, start, look,
                    output.speed(), output.scale(), output.damage(), 50);
                Fx.send(w, Fx.BEAM, start, look, RED, 2.4f, 5, 0);
                Fx.shake(w, p.getPos(), 0.75f, 7, 8);
                Tech.knockFrom(p, p.getPos().add(look.multiply(2)), 0.25, 0.05);
                return true;
            }
        };
    }

    /** Short-range teleport. */
    public static boolean blink(ServerPlayerEntity p, PlayerState st) {
        ServerWorld w = p.getServerWorld();
        Vec3d dir = Tech.look(p);
        Vec3d start = p.getPos();
        double range = 26;
        BlockHitResult hit = Tech.rayBlock(p, range);
        double dist = hit.getType() == HitResult.Type.MISS ? range : hit.getPos().distanceTo(p.getEyePos()) - 0.7;
        Vec3d target = null;
        for (double d = dist; d > 0.8; d -= 0.5) {
            Vec3d cand = start.add(dir.multiply(d));
            if (!DomainManager.canMoveTo(p, cand)) continue;
            Box box = p.getBoundingBox().offset(cand.subtract(start));
            if (w.isSpaceEmpty(p, box)) { target = cand; break; }
            Vec3d raised = cand.add(0, 1.1, 0);
            if (DomainManager.canMoveTo(p, raised) && w.isSpaceEmpty(p, box.offset(0, 1.1, 0))) {
                target = raised;
                break;
            }
        }
        if (target == null) {
            p.sendMessage(Text.translatable("msg.cursedtech.no_space").formatted(Formatting.GRAY), true);
            return false;
        }
        if (!TechniqueEngine.releaseNow(p)) return false;
        p.requestTeleport(target.x, target.y, target.z);
        p.fallDistance = 0;
        Fx.send(w, Fx.BLINK_TRACE, start.add(0, 1, 0), target.subtract(start), BLUE, 0.85f, 10, 0);
        Tech.sound(w, target, SoundEvents.ENTITY_ENDERMAN_TELEPORT, 1f, 1.5f);
        return true;
    }

    static final Ability BRIEF_VOID = new Ability("void_fast", BriefVoidRules.COST, BriefVoidRules.COOLDOWN,
        BriefVoidRules.RECOVERY_TICKS, GojoTechniques::briefVoid);

    private static boolean briefVoid(ServerPlayerEntity p, PlayerState st) {
        if (DomainManager.hasDomain(p.getUuid())) {
            p.sendMessage(Text.translatable("msg.cursedtech.domain_active").formatted(Formatting.GRAY), true);
            return false;
        }
        return TechniqueEngine.prepare(p, BriefVoidRules.STARTUP_TICKS, 0, () -> DomainManager.openBriefVoid(p),
            null, () -> st.lock <= 0 && !DomainManager.hasDomain(p.getUuid()));
    }

    public static boolean domain(ServerPlayerEntity p, PlayerState st) {
        return TechniqueEngine.releaseNow(p) && DomainManager.open(p, DomainManager.Type.VOID);
    }
}
