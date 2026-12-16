package com.cursedtech.test;

import com.cursedtech.ability.Characters;
import com.cursedtech.state.PlayerStates;
import com.cursedtech.domain.DomainManager;
import com.cursedtech.domain.SwordCopy;
import com.cursedtech.domain.SwordLayout;
import com.cursedtech.combat.CombatActions;
import com.cursedtech.combat.CombatSystem;
import com.cursedtech.combat.ImpactRules;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.entity.Entity;
import com.cursedtech.ability.YutaTechniques;
import com.cursedtech.entity.RikaEntity;
import com.cursedtech.registry.ModAttachments;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.passive.PigEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

public final class YutaTests implements FabricGameTest {
    private static ServerPlayerEntity fighter(TestContext ctx, String id) {
        var p = DomainBarrierTests.testSurvivalPlayer(ctx, ctx.getAbsolute(new Vec3d(3.5, 1, 1.5)));
        p.setAttached(ModAttachments.CHARACTER, id);
        PlayerStates.get(p).reset(Characters.get(id).maxEnergy());
        return p;
    }

    private static PigEntity stillPig(TestContext ctx, Vec3d pos) {
        var t = EntityType.PIG.create(ctx.getWorld());
        t.setPosition(pos);
        t.setAiDisabled(true);
        t.setNoGravity(true);
        ctx.assertTrue(ctx.getWorld().spawnEntity(t), "missing test target");
        return t;
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "ct_denied_echo")
    public void deniedEchoDoesNotLaunchOrSplash(TestContext ctx) {
        var p = fighter(ctx, "yuji");
        var target = stillPig(ctx, p.getPos().add(0,0,3));
        var neighbor = stillPig(ctx, target.getPos().add(2,0,0));
        PlayerStates.cast(p, 1);
        ctx.assertTrue(target.getHealth() > 0 && target.getHealth() < 10, "primary did not connect");
        target.setInvulnerable(true);
        target.setVelocity(Vec3d.ZERO);
        ctx.waitAndRun(11, () -> {
            try {
                ctx.assertTrue(neighbor.getHealth() == 10, "refused echo still hit secondary target");
                ctx.assertTrue(target.getVelocity().lengthSquared() < .00001, "refused echo still launched target");
            } finally { ctx.getWorld().removePlayer(p, Entity.RemovalReason.DISCARDED); }
            ctx.complete();
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "ct_parry_focus")
    public void onlySuccessfulParryAddsBoundedFocus(TestContext ctx) {
        var p = fighter(ctx, "yuji");
        try {
            var st = PlayerStates.get(p);
            var opponent = stillPig(ctx, p.getPos().add(0, 0, -2));
            var source = p.getDamageSources().mobAttack(opponent);
            st.parryWindow = 3;
            ctx.assertTrue(!CombatActions.avoids(p, opponent, source, CombatSystem.Kind.PHYSICAL)
                && st.blackFocus == 0, "blind parry raised concentration");
            opponent.setPosition(p.getPos().add(0, 0, 2));
            ctx.assertTrue(CombatActions.avoids(p, opponent, source, CombatSystem.Kind.PHYSICAL)
                && st.blackFocus == 1 && st.blackFocusTicks == ImpactRules.FOCUS_DURATION,
                "confirmed parry did not grant one focus charge");
            ctx.assertTrue(!CombatActions.avoids(p, opponent, source, CombatSystem.Kind.PHYSICAL)
                && st.blackFocus == 1, "one parry window was spent twice");
            ctx.assertTrue(ImpactRules.chance(Integer.MAX_VALUE, 100) < 1f, "Black Flash became guaranteed");
            ctx.assertTrue(ImpactRules.contactFocus(1, 7, true) == 2 && ImpactRules.contactFocus(2, 20, true) == 3,
                "precise continuation did not build focus");
            ctx.assertTrue(ImpactRules.contactFocus(2, 5, true) == 1 && ImpactRules.contactFocus(2, 21, true) == 1
                && ImpactRules.contactFocus(2, 10, false) == 1, "rush, delay or target change banked focus");
        } finally { ctx.getWorld().removePlayer(p, Entity.RemovalReason.DISCARDED); }
        ctx.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "ct_sword_pick")
    public void domainSwordDrawIsNotARegularSlash(TestContext ctx) {
        var p = fighter(ctx, "yuta");
        var stranger = fighter(ctx, "yuta");
        // Keep all three hilts inside the vanilla test enclosure, not in its barrier wall.
        p.setPosition(ctx.getAbsolute(new Vec3d(4.5, 1, 4.25)));
        var target = stillPig(ctx, p.getPos().add(0, 0, 2.5));
        var domain = DomainManager.open(p, DomainManager.Type.SWORDS, true);
        try {
            var st = PlayerStates.get(p);
            float original = st.energy;
            var hand = SwordCopy.active(p);
            ctx.assertTrue(hand != null && SwordCopy.active(stranger) == null, "wrong sword owner");
            p.setSneaking(true);
            PlayerStates.cast(p, 0);
            ctx.assertTrue(st.energy == original && st.castRecovery == 0 && st.cooldowns[0] == 0,
                "distant draw became a paid slash");
            p.setPosition(domain.center().add(SwordLayout.OFFSETS.getFirst()));
            ctx.assertTrue(hand.drawOrReady(stranger) == null, "other player drew from this field");
            PlayerStates.cast(p, 0);
            ctx.assertTrue(st.energy == original && st.cooldowns[0] == 0 && st.castRecovery > 0,
                "drawing a sword spent normal slash energy or started its cooldown");
            ctx.assertTrue(SwordLayout.drawn(hand.spentMask(), 0) && !SwordLayout.drawn(hand.spentMask(), 1)
                && !SwordLayout.drawn(hand.spentMask(), 2), "drawing one sword hid the wrong hilts");
            var picked = hand.drawOrReady(p);
            ctx.assertTrue(picked != null && java.util.Set.of("cleave", "dismantle", "divergent_fist").contains(picked.id())
                && picked.chargeSpec() == null, "illegal copied technique");
            PlayerStates.cast(p, 0);
            ctx.assertTrue(st.energy == original, "duplicate input bypassed draw recovery");
            st.castRecovery = 0;
            st.energy = 0;
            PlayerStates.cast(p, 0);
            ctx.assertTrue(hand.drawOrReady(p) == picked && st.energy == 0 && st.cooldowns[0] == 0,
                "failed payment stole sword or disturbed native slot");
            st.energy = original;
            p.setPosition(domain.center());
            ctx.assertTrue(com.cursedtech.Tech.meleeTarget(p, 5) == target, "fixture lost line of sight to the pig");
            PlayerStates.cast(p, 0);
            ctx.assertTrue(st.energy == original - picked.cost() && st.cooldowns[0] == 0
                && st.castRecovery == picked.recovery(), "normal cast transaction failed for " + picked.id());
            p.setPosition(domain.center().add(SwordLayout.OFFSETS.getFirst()));
            st.castRecovery = 0;
            PlayerStates.cast(p, 0);
            ctx.assertTrue(st.energy == original - picked.cost() && st.castRecovery == 0
                && hand.drawOrReady(p) == null, "consumed sword was replayed");
            p.setPosition(domain.center().add(SwordLayout.OFFSETS.get(1)));
            PlayerStates.cast(p, 0);
            ctx.assertTrue(hand.spentMask() == 3 && !SwordLayout.drawn(hand.spentMask(), 2),
                "remaining sword mask lost previous draw");
            var next = hand.drawOrReady(p);
            ctx.assertTrue(next != null && next != picked, "second sword bypassed first cooldown");
            p.setPosition(domain.center().add(0, 0, 24));
            ctx.assertTrue(SwordCopy.active(p) == null && hand.drawOrReady(p) == null, "copy escaped domain");
            p.setPosition(domain.center());
            DomainManager.close(domain, false);
            ctx.assertTrue(SwordCopy.active(p) == null && hand.drawOrReady(p) == null, "copy survived field teardown");
        } finally {
            DomainManager.close(domain, false);
            ctx.getWorld().removePlayer(stranger, Entity.RemovalReason.DISCARDED);
            ctx.getWorld().removePlayer(p, Entity.RemovalReason.DISCARDED);
        }
        ctx.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "ct_rika_cleanup")
    public void rikaOwnerEventsInvalidateSummon(TestContext ctx) {
        var p = fighter(ctx, "yuta");
        var world = ctx.getWorld();
        try {
            ctx.assertTrue(YutaTechniques.spawnRika(p), "failed to spawn Rika");
            var first = YutaTechniques.activeRika(p);
            p.setAttached(ModAttachments.CHARACTER, "yuji");
            ctx.assertTrue(YutaTechniques.activeRika(p) == null, "switched owner retained beam partner until next tick");
            p.setAttached(ModAttachments.CHARACTER, "yuta");
            ServerLivingEntityEvents.AFTER_DEATH.invoker().afterDeath(p, p.getDamageSources().generic());
            ctx.assertTrue(first.isRemoved() && YutaTechniques.activeRika(p) == null, "death left stale Rika");
            ctx.assertTrue(YutaTechniques.spawnRika(p), "failed to respawn Rika");
            var second = YutaTechniques.activeRika(p);
            ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.invoker().afterChangeWorld(
                p, world, world.getServer().getWorld(net.minecraft.world.World.NETHER));
            ctx.assertTrue(second.isRemoved() && YutaTechniques.activeRika(p) == null, "dimension change left stale Rika");
            ctx.assertTrue(YutaTechniques.spawnRika(p), "failed to respawn before disconnect");
            var third = YutaTechniques.activeRika(p);
            ServerPlayConnectionEvents.DISCONNECT.invoker().onPlayDisconnect(p.networkHandler, world.getServer());
            ctx.assertTrue(third.isRemoved() && YutaTechniques.activeRika(p) == null, "disconnect left stale Rika");
        } finally {
            YutaTechniques.dismiss(p);
            world.removePlayer(p, Entity.RemovalReason.DISCARDED);
        }
        ctx.complete();
    }

    private static ServerPlayerEntity yuta(TestContext context) {
        ServerPlayerEntity player = FakePlayer.get(context.getWorld());
        YutaTechniques.dismiss(player);
        player.setAttached(ModAttachments.CHARACTER, Characters.YUTA.id());
        Vec3d pos = context.getAbsolute(new Vec3d(4.5, 1, 1.5));
        player.refreshPositionAndAngles(pos.x, pos.y, pos.z, 0, 0);
        return player;
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "cursedtech_rika_replacement")
    public void replacesRikaAndRemovesItAfterCharacterChange(TestContext context) {
        ServerPlayerEntity player = yuta(context);
        context.assertTrue(YutaTechniques.spawnRika(player), "Rika failed to spawn");
        RikaEntity first = YutaTechniques.activeRika(player);
        context.assertTrue(first != null && !first.shouldSave(), "Rika should be an active transient summon");
        context.assertTrue(first.getMaxHealth() == 80f && first.getHealth() == 80f, "Rika should spawn at full upgraded health");
        context.assertTrue(YutaTechniques.spawnRika(player), "Rika failed to respawn");
        RikaEntity second = YutaTechniques.activeRika(player);
        context.assertTrue(first.isRemoved() && second != null && second != first, "Replacing Rika left the old summon alive");
        player.setAttached(ModAttachments.CHARACTER, Characters.YUJI.id());
        context.waitAndRun(4, () -> {
            context.assertTrue(second.isRemoved() && YutaTechniques.activeRika(player) == null,
                "Rika is still active after its owner changed character");
            context.complete();
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "cursedtech_yuta_katana")
    public void chargedKatanaHitsAlongTheAimButMissesOutsideItsWidth(TestContext context) {
        ServerPlayerEntity player = yuta(context);
        PigEntity target = context.spawnEntity(EntityType.PIG, new BlockPos(4, 1, 5));
        PigEntity outside = context.spawnEntity(EntityType.PIG, new BlockPos(7, 1, 5));
        YutaTechniques.chargedKatana(player);
        context.assertTrue(target.getHealth() < target.getMaxHealth(), "Target on the aim took no damage");
        context.assertTrue(outside.getHealth() == outside.getMaxHealth(), "Target outside the slash was hit");
        context.complete();
    }
}
