package com.cursedtech.test;

import com.cursedtech.Fx;
import com.cursedtech.Tech;
import com.cursedtech.entity.TechniqueProjectileEntity;
import com.cursedtech.registry.ModAttachments;
import com.cursedtech.registry.ModItems;
import com.cursedtech.state.PlayerStates;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

public final class InfinityTests implements FabricGameTest {
    private static Vec3d high(TestContext ctx) {
        // Empty templates can start anywhere in a chunk and force only their own
        // area to tick. Keep the entire firing lane in the structure's chunk.
        var anchor = ctx.getAbsolutePos(BlockPos.ORIGIN);
        return new Vec3d((anchor.getX() & ~15) + 4.5, anchor.getY() + 38.5, (anchor.getZ() & ~15) + 4.5);
    }

    private static ServerPlayerEntity ready(TestContext ctx, Vec3d at, String who) {
        var p = DomainBarrierTests.testSurvivalPlayer(ctx, at);
        p.setAttached(ModAttachments.CHARACTER, who);
        PlayerStates.get(p).reset(200);
        p.setInvulnerable(false);
        for (int i = 0; i < 65; i++) p.tick();
        p.timeUntilRegen = 0;
        return p;
    }

    private static void spawnArrow(TestContext ctx, Entity arrow) {
        var world = ctx.getWorld();
        ctx.assertTrue(world.shouldTickEntity(arrow.getBlockPos()), "arrow spawned outside entity-ticking fixture");
        ctx.assertTrue(world.spawnEntity(arrow), "arrow could not enter the test world");
    }

    private static void remove(ServerPlayerEntity p) {
        p.getServerWorld().removePlayer(p, Entity.RemovalReason.DISCARDED);
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "ct_infinity_order")
    public void dodgeBeforeInfinityAndSpearAfter(TestContext ctx) {
        var w = ctx.getWorld();
        boolean oldPvp = w.getServer().isPvpEnabled();
        var c = high(ctx);
        var p = ready(ctx, c, "gojo");
        var enemy = ready(ctx, c.add(0, 0, 3), "sukuna");
        var st = PlayerStates.get(p);
        var observer = new DomainBarrierTests.ShrineObserver(p);
        try {
            w.getServer().setPvpEnabled(true);
            var arrow = EntityType.ARROW.create(w);
            arrow.setPosition(c.add(0, 1, 1));
            arrow.setOwner(enemy);
            var shot = w.getDamageSources().arrow(arrow, enemy);
            st.dodgeWindow = 3;
            ctx.assertTrue(!p.damage(shot, 5) && st.dodgeWindow == 0 && st.energy == 200,
                "passive intercepted vanilla arrow before active dodge: CE=" + st.energy);
            st.dodgeWindow = 3;
            ctx.assertTrue(!p.damage(w.getDamageSources().arrow(arrow, null), 5)
                && st.dodgeWindow == 0 && st.energy == 200, "dispenser arrow escaped active dodge");
            ctx.assertTrue(!p.damage(shot, 5) && st.energy == 195, "unopposed interception not charged once");
            ctx.assertTrue(observer.visuals.stream().filter(f -> f.type() == Fx.INFINITY_IMPACT && f.dz() > .99).count() == 1,
                "duplicate, missing or misoriented Infinity contact");
            ctx.assertTrue(Tech.hurt(p, enemy, 1) && st.energy == 195, "nonprojectile contact consumed Infinity");
            var spear = new ItemStack(ModItems.INVERTED_SPEAR);
            spear.getItem().postHit(spear, p, enemy);
            p.timeUntilRegen = 0;
            ctx.assertTrue(st.lock == 60 && p.damage(shot, 1) && st.energy == 195, "spear did not seal Infinity");
        } finally { w.getServer().setPvpEnabled(oldPvp); remove(enemy); remove(p); }
        ctx.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "ct_infinity_guard")
    public void guardBeforePassiveAndBurnoutBeforeImpact(TestContext ctx) {
        var w = ctx.getWorld();
        var c = high(ctx);
        var p = ready(ctx, c, "gojo");
        var st = PlayerStates.get(p);
        var observer = new DomainBarrierTests.ShrineObserver(p);
        var arrow = EntityType.ARROW.create(w);
        var from = c.add(0, 1, 4.2);
        arrow.setPosition(from);
        arrow.setNoGravity(true);
        arrow.setVelocity(0, 0, -2);
        float hp = p.getHealth();
        st.guardTicks = 4;
        boolean guarded = !p.damage(w.getDamageSources().arrow(arrow, null), 5);
        st.guardTicks = 0;
        spawnArrow(ctx, arrow);
        double[] distance = new double[2];
        ctx.waitAndRun(1, () -> {
            distance[0] = from.z - arrow.getZ();
            st.lock = 8; // lose Infinity during the approach, before the actual collision
        });
        ctx.waitAndRun(2, () -> distance[1] = from.z - arrow.getZ() - distance[0]);
        ctx.waitAndRun(5, () -> {
            try {
                ctx.assertTrue(guarded && st.energy == 200 - com.cursedtech.combat.GuardRules.cost(5)
                    && observer.visuals.stream().noneMatch(f -> f.type() == Fx.INFINITY_IMPACT),
                    "guard should pay only its own cost: CE=" + st.energy);
                ctx.assertTrue(distance[0] > .1 && distance[0] < 1.7 && Math.abs(distance[1] - 1.98) < .001,
                    "arrow did not regain travel speed after a single approach tick: " + distance[0] + "/" + distance[1]);
                ctx.assertTrue(p.getHealth() < hp, "energy decision was cached: burnout must allow the later hit");
                System.out.printf("CT_INFINITY guardCost=%.0f approach=%.3f restored=%.3f%n", 200-st.energy, distance[0], distance[1]);
            } finally { arrow.discard(); remove(p); }
            ctx.complete();
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "ct_infinity_lines")
    public void worldCutKeepsTelegraphedLine(TestContext ctx) {
        var w = ctx.getWorld();
        boolean oldPvp = w.getServer().isPvpEnabled();
        var c = high(ctx);
        var source = ready(ctx, c, "sukuna");
        var target = ready(ctx, c.add(0, 0, 8), "gojo");
        var outside = ready(ctx, c.add(8, 0, 0), "gojo");
        var observer = new DomainBarrierTests.ShrineObserver(target);
        float hp = target.getHealth(), outsideHp = outside.getHealth();
        source.setYaw(0);
        source.setPitch(0);
        PlayerStates.cast(source, 3);
        w.getServer().setPvpEnabled(true);
        boolean[] early = {false};
        ctx.waitAndRun(6, () -> {
            early[0] = target.getHealth() != hp || outside.getHealth() != outsideHp;
            source.refreshPositionAndAngles(c.x, c.y, c.z, -90, 0); // last-tick retarget attempt
        });
        ctx.waitAndRun(8, () -> {
            try {
                ctx.assertTrue(!early[0], "spatial cut landed before its 7 tick tell");
                ctx.assertTrue(observer.visuals.stream().anyMatch(f -> f.type() == Fx.WORLD_SLASH_CHARGE
                    && f.id() != 0 && f.duration() == 7 && f.dz() > .99), "missing initial WCS direction");
                ctx.assertTrue(target.getHealth() < hp && PlayerStates.get(target).energy == 200
                    && outside.getHealth() == outsideHp, "WCS missed its warning line or triggered Infinity");
            } finally { w.getServer().setPvpEnabled(oldPvp); remove(source); remove(target); remove(outside); }
            ctx.complete();
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "ct_infinity_slow")
    public void approachTimeDoesNotPayBeforeContact(TestContext ctx) {
        var w = ctx.getWorld();
        boolean oldPvp = w.getServer().isPvpEnabled();
        var c = high(ctx);
        var p = ready(ctx, c, "gojo");
        var enemy = ready(ctx, c.add(0, 0, 9), "sukuna");
        var arrow = EntityType.ARROW.create(w);
        var from = c.add(0, 1, 3.75);
        arrow.setOwner(enemy);
        arrow.setPosition(from);
        arrow.setNoGravity(true);
        arrow.setVelocity(0, 0, -2);
        spawnArrow(ctx, arrow);
        var fire = TechniqueProjectileEntity.shoot(enemy, TechniqueProjectileEntity.FIRE,
            from.add(.35, 0, 0), new Vec3d(0, 0, -1), 2, 1, 4, 12);
        var away = TechniqueProjectileEntity.shoot(enemy, TechniqueProjectileEntity.FIRE,
            from.add(-.35, 0, 0), new Vec3d(0, 0, 1), 2, 1, 4, 12);
        float hp = p.getHealth();
        double[] first = new double[4];
        w.getServer().setPvpEnabled(true);
        ctx.waitAndRun(1, () -> {
            first[0] = from.z - arrow.getZ(); first[1] = from.z - fire.getZ();
            first[2] = away.getZ() - from.z; first[3] = PlayerStates.get(p).energy;
        });
        ctx.waitAndRun(6, () -> {
            try {
                ctx.assertTrue(first[0] > .05 && first[0] < 1.8 && first[1] > .05 && first[1] < 1.8,
                    "approach must brake arrow and technique: " + first[0] + "/" + first[1]);
                ctx.assertTrue(first[2] > 1.9 && first[3] == 200, "departing technique slowed or pre-charged Infinity");
                ctx.assertTrue(p.getHealth() == hp && PlayerStates.get(p).energy == 190 && !p.isOnFire(),
                    "two impacts must resolve once each; CE=" + PlayerStates.get(p).energy);
            } finally { w.getServer().setPvpEnabled(oldPvp); arrow.discard(); fire.discard(); away.discard(); remove(p); remove(enemy); }
            ctx.complete();
        });
    }
}
