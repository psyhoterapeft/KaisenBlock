package com.cursedtech.state;

import com.cursedtech.registry.ModAttachments;
import com.cursedtech.test.DomainBarrierTests;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.Vec3d;

public class SyncTests implements FabricGameTest {
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "ct_sync")
    public void idleAndCountdown(TestContext ctx) {
        var p = DomainBarrierTests.testSurvivalPlayer(ctx, ctx.getAbsolute(new Vec3d(4,1,4)));
        var wire = new DomainBarrierTests.ShrineObserver(p);
        try {
            p.setAttached(ModAttachments.CHARACTER, "gojo");
            var state = PlayerStates.get(p);
            state.reset(220);
            for (int cd : new int[]{0, 400}) {
                state.cooldowns[0] = cd;
                wire.syncPackets = wire.syncBytes = 0;
                for (int i = 0; i < 200; i++) PlayerStates.tick(p);
                System.out.printf("CT_SYNC cd=%d ticks=200 packets=%d bytes=%d%n", cd, wire.syncPackets, wire.syncBytes);
                ctx.assertTrue(wire.syncPackets > 0 && wire.syncPackets <= 5, "redundant packets: "+wire.syncPackets);
                ctx.assertTrue(state.cooldowns[0] == Math.max(0, cd-200), "server cooldown drift");
            }
            wire.syncPackets = 0;
            state.lock = 30;
            PlayerStates.tick(p);
            ctx.assertTrue(wire.syncPackets == 1, "burnout not synchronized");
            state.cooldowns[0] = 0;
            PlayerStates.tick(p);
            ctx.assertTrue(wire.syncPackets == 2, "early cooldown reset missed");
            var from = p.getServerWorld();
            var to = from.getServer().getWorld(net.minecraft.world.World.NETHER);
            var before = state.energy;
            net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.invoker()
                .afterChangeWorld(p, from, to);
            ctx.assertTrue(PlayerStates.get(p) == state && state.energy == before && state.lock == 28, "lost state on world change");
            ctx.assertTrue(wire.syncPackets >= 3, "missing world change snapshot");
        } finally { ctx.getWorld().removePlayer(p, Entity.RemovalReason.DISCARDED); }
        ctx.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "ct_sync_unselected")
    public void unselectedHeartbeatAndRemoval(TestContext ctx) {
        var p = DomainBarrierTests.testSurvivalPlayer(ctx, ctx.getAbsolute(new Vec3d(4,1,4)));
        var wire = new DomainBarrierTests.ShrineObserver(p);
        try {
            var state = PlayerStates.get(p);
            PlayerStates.sync(p); // exactly as on join; count subsequent periodic ticks only
            wire.syncPackets = wire.syncBytes = 0;
            for (int i = 0; i < 200; i++) PlayerStates.tick(p);
            System.out.printf("CT_SYNC case=unselected ticks=200 packets=%d bytes=%d%n", wire.syncPackets, wire.syncBytes);
            ctx.assertTrue(wire.syncPackets == 5, "unselected heartbeat should match the idle 40-tick correction");
            p.setAttached(ModAttachments.CHARACTER, "gojo");
            state.reset(220);
            PlayerStates.tick(p);
            ctx.assertTrue(wire.syncPackets == 6 && state.lastSent.character().equals("gojo"), "late selection");
            p.removeAttached(ModAttachments.CHARACTER);
            PlayerStates.tick(p);
            ctx.assertTrue(wire.syncPackets == 7 && state.lastSent.character().isEmpty(), "late character removal");
        } finally { ctx.getWorld().removePlayer(p, Entity.RemovalReason.DISCARDED); }
        ctx.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "ct_sync_regeneration")
    public void regenerationAndReadiness(TestContext ctx) {
        var p = DomainBarrierTests.testSurvivalPlayer(ctx, ctx.getAbsolute(new Vec3d(4,1,4)));
        var wire = new DomainBarrierTests.ShrineObserver(p);
        try {
            p.setAttached(ModAttachments.CHARACTER, "gojo");
            var state = PlayerStates.get(p);
            var def = PlayerStates.character(p);
            state.reset(0);
            PlayerStates.sync(p);
            wire.syncPackets = wire.syncBytes = 0;
            int late = 0, maxAge = 0;
            float expected = 0;
            for (int i = 0; i < 200; i++) {
                PlayerStates.tick(p);
                expected += .22f * def.regen();
                maxAge = Math.max(maxAge, state.syncTimer);
                float displayed = state.lastSent.energy();
                for (var ability : def.abilities()) {
                    if ((displayed >= ability.cost()) != (state.energy >= ability.cost())) late++;
                    var max = ability.maximumOutputSpec();
                    if (max != null && (displayed >= max.cost()) != (state.energy >= max.cost())) late++;
                }
            }
            System.out.printf("CT_SYNC case=regen ticks=200 packets=%d bytes=%d late=%d maxAge=%d%n",
                wire.syncPackets, wire.syncBytes, late, maxAge);
            ctx.assertTrue(state.energy == expected, "packet throttling must not affect authoritative energy");
            ctx.assertTrue(wire.syncPackets >= 50 && wire.syncPackets <= 60, "excessive or missing regeneration updates");
            ctx.assertTrue(maxAge < 4 && late == 0, "delayed regular or maximum readiness");

            int packets = wire.syncPackets;
            state.reset(def.maxEnergy() - .1f);
            PlayerStates.sync(p);
            PlayerStates.tick(p);
            ctx.assertTrue(wire.syncPackets == packets + 2 && state.lastSent.energy() == def.maxEnergy(), "full energy not sent");
            state.energy = state.energyRhythm.spend(state.energy, 20);
            PlayerStates.sync(p);
            ctx.assertTrue(wire.syncPackets == packets + 3 && state.lastSent.energy() == state.energy, "explicit spend delayed");
        } finally { ctx.getWorld().removePlayer(p, Entity.RemovalReason.DISCARDED); }
        ctx.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "ct_sync_thresholds")
    public void readyTransitionsInBothDirections(TestContext ctx) {
        var p = DomainBarrierTests.testSurvivalPlayer(ctx, ctx.getAbsolute(new Vec3d(4,1,4)));
        var wire = new DomainBarrierTests.ShrineObserver(p);
        try {
            p.setAttached(ModAttachments.CHARACTER, "gojo");
            var state = PlayerStates.get(p);
            for (var a : PlayerStates.character(p).abilities()) {
                for (int cost : a.maximumOutputSpec() == null ? new int[]{a.cost()}
                        : new int[]{a.cost(), a.maximumOutputSpec().cost()}) {
                    state.reset(cost - .1f);
                    PlayerStates.sync(p);
                    int before = wire.syncPackets;
                    PlayerStates.tick(p);
                    ctx.assertTrue(wire.syncPackets == before + 1 && state.lastSent.energy() >= cost, "missed upward threshold " + cost);
                    state.guardTicks = 10;
                    PlayerStates.tick(p);
                    ctx.assertTrue(wire.syncPackets == before + 2 && state.lastSent.energy() < cost, "stale readiness under guard " + cost);
                }
            }
        } finally { ctx.getWorld().removePlayer(p, Entity.RemovalReason.DISCARDED); }
        ctx.complete();
    }
}
