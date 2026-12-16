package com.cursedtech.test;

import com.cursedtech.ability.Characters;
import com.cursedtech.ability.ShadowKind;
import com.cursedtech.ability.TenShadows;
import com.cursedtech.entity.ShadowSpiritEntity;
import com.cursedtech.registry.ModAttachments;
import com.cursedtech.state.PlayerStates;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

import java.util.List;

public final class ShadowSpiritTests implements FabricGameTest {
    private static ServerPlayerEntity megumi(TestContext ctx) {
        for (int x = 1; x <= 7; x++) for (int z = 1; z <= 7; z++)
            ctx.setBlockState(new BlockPos(x, 0, z), Blocks.STONE);
        var p = DomainBarrierTests.testSurvivalPlayer(ctx, ctx.getAbsolute(new Vec3d(4.5, 1, 4.5)));
        p.setAttached(ModAttachments.CHARACTER, Characters.MEGUMI.id());
        PlayerStates.get(p).reset(Characters.MEGUMI.maxEnergy());
        return p;
    }

    private static List<ShadowSpiritEntity> summons(TestContext ctx, ServerPlayerEntity p) {
        return ctx.getWorld().getEntitiesByClass(ShadowSpiritEntity.class, p.getBoundingBox().expand(8), s -> s.isBoundTo(p));
    }

    private static ShadowSpiritEntity one(TestContext ctx, ServerPlayerEntity p, ShadowKind form) {
        var list = summons(ctx,p);
        ctx.assertTrue(list.size() == 1, "expected exactly one manifestation, found " + list.size());
        var spirit = list.getFirst();
        ctx.assertTrue(form.id.equals(spirit.variantName()) && !spirit.shouldSave(), "wrong or persisted manifestation");
        return spirit;
    }

    private static void remove(TestContext ctx, ServerPlayerEntity p) {
        TenShadows.dismiss(p);
        ctx.getWorld().removePlayer(p, Entity.RemovalReason.DISCARDED);
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "ct_shadow_manifest")
    public void cyclesThenManifestsRabbitAndCannotSkipSharedCooldown(TestContext ctx) {
        var p = megumi(ctx);
        var st = PlayerStates.get(p);
        float start = st.energy;
        try {
            p.setSneaking(true);
            PlayerStates.cast(p, TenShadows.SLOT);
            ctx.assertTrue(p.getAttachedOrElse(ModAttachments.SHADOW_SELECTION, -1) == ShadowKind.RABBIT_ESCAPE.ordinal()
                && st.energy == start && st.cooldowns[TenShadows.SLOT] == 0, "cycling a starter spent resources or selected a locked form");
            p.setSneaking(false);
            PlayerStates.cast(p, TenShadows.SLOT);
            ctx.assertTrue(st.energy == start - ShadowKind.RABBIT_ESCAPE.cost
                && st.cooldowns[TenShadows.SLOT] == ShadowKind.RABBIT_ESCAPE.cooldown
                && p.getAttachedOrElse(ModAttachments.SHADOW_READY_AT, 0L) > ctx.getWorld().getTime(),
                "native payment or persisted shared cooldown was not accepted");
            ctx.assertTrue(summons(ctx, p).isEmpty()
                && p.getAttachedOrElse(ModAttachments.SHADOW_MASTERY, 0) == 0, "mastery before manifestation");
        } catch (RuntimeException | AssertionError e) { remove(ctx, p); throw e; }

        ctx.waitAndRun(26, () -> {
            try {
                var rabbit = one(ctx, p, ShadowKind.RABBIT_ESCAPE);
                ctx.assertTrue(p.getAttachedOrElse(ModAttachments.SHADOW_MASTERY, 0) == ShadowKind.RABBIT_ESCAPE.masteryBit(),
                    "confirmed Rabbit did not unlock its mastery bit");
                ctx.assertTrue(p.hasStatusEffect(StatusEffects.INVISIBILITY) && p.hasStatusEffect(StatusEffects.SPEED),
                    "Rabbit Escape did not provide its escape window");
                st.castRecovery = st.cooldowns[TenShadows.SLOT] = 0;
                float before = st.energy;
                p.setAttached(ModAttachments.SHADOW_SELECTION, ShadowKind.MAHORAGA.ordinal());
                PlayerStates.cast(p, TenShadows.SLOT);
                ctx.assertTrue(st.energy == before && st.cooldowns[TenShadows.SLOT] > 0
                    && one(ctx, p, ShadowKind.RABBIT_ESCAPE) == rabbit, "a different form bypassed persisted cooldown");
                PlayerStates.select(p, "yuji");
                ctx.assertTrue(rabbit.isRemoved() && p.getAttachedOrElse(ModAttachments.SHADOW_MASTERY, 0)
                    == ShadowKind.RABBIT_ESCAPE.masteryBit(), "character switch leaked summon or flushed progress");
            } finally { remove(ctx, p); }
            ctx.complete();
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "ct_shadow_wheel")
    public void mahoragaAdaptsToConfirmedDamageButNotDifferentPhenomena(TestContext ctx) {
        var p = megumi(ctx);
        p.setAttached(ModAttachments.SHADOW_MASTERY, ShadowKind.MASK ^ ShadowKind.MAHORAGA.masteryBit());
        p.setAttached(ModAttachments.SHADOW_SELECTION, ShadowKind.MAHORAGA.ordinal());
        var st = PlayerStates.get(p);
        float start = st.energy;
        try {
            PlayerStates.cast(p, TenShadows.SLOT);
            ctx.assertTrue(st.energy == start - ShadowKind.MAHORAGA.cost, "Mahoraga did not use own CE price");
        } catch (RuntimeException | AssertionError e) { remove(ctx, p); throw e; }

        var pig = ctx.spawnEntity(EntityType.PIG, new BlockPos(2, 1, 2));
        pig.setAiDisabled(true);
        pig.setNoGravity(true);
        var melee = pig.getDamageSources().mobAttack(pig);
        for (int i = 0; i < 4; i++) {
            final int contact = i;
            ctx.waitAndRun(15 + i * 12, () -> {
                try {
                    var spirit = one(ctx, p, ShadowKind.MAHORAGA);
                    if (contact == 0) ctx.assertTrue(spirit.wheelStep() == 0, "born adapted");
                    float before = spirit.getHealth();
                    ctx.assertTrue(spirit.damage(melee, 5), "melee contact refused in test");
                    float change = before - spirit.getHealth();
                    ctx.assertTrue(Math.abs(change - (contact == 3 ? 4.4f : 5f)) < .02,
                        "unexpected Mahoraga damage after confirmed contact " + contact + ": " + change);
                    ctx.assertTrue(spirit.wheelStep() == (contact >= 2 ? 1 : 0), "wheel turned wrong number of steps");
                } catch (RuntimeException | AssertionError e) { remove(ctx, p); throw e; }
            });
        }
        ctx.waitAndRun(64, () -> {
            try {
                var spirit = one(ctx, p, ShadowKind.MAHORAGA);
                float before = spirit.getHealth();
                ctx.assertTrue(spirit.damage(pig.getDamageSources().indirectMagic(pig, pig), 5)
                    && Math.abs(before - spirit.getHealth() - 5f) < .02,
                    "melee adaptation improperly reduced technique damage");
                ctx.assertTrue(spirit.wheelStep() == 1, "first technique contact turned the wheel");
            } finally { remove(ctx, p); }
            ctx.complete();
        });
    }
}

