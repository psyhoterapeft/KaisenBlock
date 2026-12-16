package com.cursedtech.test;

import com.cursedtech.Fx;
import com.cursedtech.net.FxPayload;
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.Vec3d;

import static com.cursedtech.test.DomainBarrierTests.ShrineObserver;
import static com.cursedtech.test.DomainBarrierTests.testSurvivalPlayer;

/** Real S2C packet admission, lifecycle and cancellation without a client socket. */
public class WarningTests implements FabricGameTest {
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "ct_warning_wire")
    public void publishAndCancelAfterFlood(TestContext ctx) {
        var world = ctx.getWorld();
        var site = ctx.getAbsolute(new Vec3d(4, 1, 4));
        var near = new ShrineObserver(testSurvivalPlayer(ctx, site));
        var far = new ShrineObserver(testSurvivalPlayer(ctx, site.add(0, 205, 0)));
        for (int i = 0; i < 160; i++) Fx.send(world, Fx.SLASH, site, 0xFF0000, 1, 5);
        int id = Fx.warning(world, Fx.ERUPTION_WARNING, site, 3.5f, 30);
        try {
            ctx.assertTrue(id != 0 && near.visuals.size() == 129, "expected 128 slashes and one independent warning");
            var packet = near.visuals.getLast();
            ctx.assertTrue(packet.id() == id && packet.type() == Fx.ERUPTION_WARNING && packet.dx() == 0
                && packet.duration() == 30 && packet.scale() == 3.5f, "initial warning geometry or fuse changed");
            var buf = new RegistryByteBuf(Unpooled.buffer(), world.getRegistryManager());
            try {
                FxPayload.CODEC.encode(buf, packet);
                System.out.printf("CT_WARNING geometric_packets=%d marker_bytes=%d%n", near.visuals.size(), buf.readableBytes());
                ctx.assertTrue(FxPayload.CODEC.decode(buf).equals(packet) && !buf.isReadable(), "invalid PLAY marker packet");
            } finally { buf.release(); }
            ctx.assertTrue(far.visuals.isEmpty(), "local warning was broadcast across the world");
            var nether = world.getServer().getWorld(net.minecraft.world.World.NETHER);
            ctx.assertTrue(!Fx.isWarningActive(nether, id), "warning leaked into another dimension");
            Fx.replayWarning(near.player, id);
            ctx.assertTrue(near.visuals.size() == 129, "redundant tracking replay");
        } finally {
            near.player.setPosition(site.add(0, 185, 0));
            Fx.cancelWarning(world, id);
            Fx.cancelWarning(world, id);
            Fx.replayWarning(near.player, id);
            world.removePlayer(near.player, Entity.RemovalReason.DISCARDED);
            world.removePlayer(far.player, Entity.RemovalReason.DISCARDED);
        }
        ctx.assertTrue(!Fx.isWarningActive(world, id), "cancelled marker retained");
        ctx.assertTrue(near.visuals.size() == 130 && near.visuals.getLast().type() == Fx.REMOVE
            && near.visuals.getLast().id() == id, "missing or repeated cancellation on leaving range");
        ctx.assertTrue(far.visuals.isEmpty(), "non-viewer received a stray cancellation");
        ctx.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "ct_warning_replay")
    public void lateArrivalCatchesUpAndOrphanCloses(TestContext ctx) {
        var world = ctx.getWorld();
        var site = ctx.getAbsolute(new Vec3d(4, 1, 4));
        var late = new ShrineObserver(testSurvivalPlayer(ctx, site.add(0, 205, 0)));
        int id = Fx.warning(world, Fx.METEOR_WARNING, site, 6, 12);
        ctx.waitAndRun(4, () -> {
            late.player.setPosition(site);
            ServerPlayConnectionEvents.JOIN.invoker().onPlayReady(late, ServerPlayNetworking.getSender(late), world.getServer());
            var replay = late.visuals.stream().filter(p -> p.id() == id).findFirst().orElseThrow();
            ctx.assertTrue(replay.type() == Fx.METEOR_WARNING && replay.dx() > 0 && replay.dx() < 12,
                "late entry missed warning or restarted the fuse");
        });
        ctx.waitAndRun(35, () -> {
            try {
                var sent = late.visuals.stream().filter(p -> p.id() == id).toList();
                ctx.assertTrue(sent.size() == 2 && sent.getLast().type() == Fx.REMOVE,
                    "abandoned cast retained marker or sent per-tick packets");
                ctx.assertTrue(!Fx.isWarningActive(world, id), "orphan did not release its slot");
            } finally {
                Fx.cancelWarning(world, id);
                world.removePlayer(late.player, Entity.RemovalReason.DISCARDED);
            }
            ctx.complete();
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "ct_warning_reconnect")
    public void farReconnectCanSeeExistingMarkerOnReturn(TestContext ctx) {
        var world = ctx.getWorld();
        var site = ctx.getAbsolute(new Vec3d(4, 1, 4));
        var viewer = new ShrineObserver(testSurvivalPlayer(ctx, site));
        int id = Fx.warning(world, Fx.ERUPTION_WARNING, site, 4, 20);
        try {
            ctx.assertTrue(viewer.visuals.stream().filter(f -> f.id() == id && f.type() == Fx.ERUPTION_WARNING).count() == 1,
                "original warning was not delivered");
            viewer.player.setPosition(site.add(0, 205, 0));
            ServerPlayConnectionEvents.JOIN.invoker().onPlayReady(viewer, ServerPlayNetworking.getSender(viewer), world.getServer());
            var far = viewer.visuals.stream().filter(f -> f.id() == id).toList();
            ctx.assertTrue(far.size() == 2 && far.getLast().type() == Fx.REMOVE,
                "stale marker can survive a same-world client reset");
            viewer.player.setPosition(site);
            Fx.replayWarning(viewer.player, id);
            Fx.replayWarning(viewer.player, id);
            var returned = viewer.visuals.stream().filter(f -> f.id() == id).toList();
            ctx.assertTrue(returned.size() == 3 && returned.getLast().type() == Fx.ERUPTION_WARNING,
                "remembered UUID prevented catch-up or allowed duplicate packets");
        } finally {
            Fx.cancelWarning(world, id);
            world.removePlayer(viewer.player, Entity.RemovalReason.DISCARDED);
        }
        ctx.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "ct_warning_cap")
    public void capsCarryAcrossTicksAndReleaseOnCancellation(TestContext ctx) {
        var world = ctx.getWorld();
        var site = ctx.getAbsolute(new Vec3d(4, 1, 4));
        ctx.assertTrue(Fx.warning(world, Fx.SLASH, site, 5, 25) == 0
            && Fx.warning(world, Fx.METEOR_WARNING, site, Float.NaN, 25) == 0
            && Fx.warning(world, Fx.METEOR_WARNING, site, 5, 0) == 0,
            "server reserved an unrenderable marker");
        int[] ids = new int[32];
        ids[0] = Fx.warning(world, Fx.METEOR_WARNING, site, 5, 50);
        ids[1] = Fx.warning(world, Fx.METEOR_WARNING, site, 5, 50);
        ctx.assertTrue(ids[0] != 0 && ids[1] != 0 && Fx.warning(world, Fx.METEOR_WARNING, site, 5, 50) == 0,
            "simultaneous meteor limit is not independent");
        for (int i = 2; i < ids.length; i++) ids[i] = Fx.warning(world, Fx.ERUPTION_WARNING, site, 3.5f, 30);
        ctx.waitAndRun(2, () -> {
            try {
                ctx.assertTrue(Fx.warning(world, Fx.ERUPTION_WARNING, site, 3.5f, 30) == 0, "active cap reset on tick");
                Fx.cancelWarning(world, ids[0]);
                ids[0] = Fx.warning(world, Fx.METEOR_WARNING, site, 5, 50);
                ctx.assertTrue(ids[0] != 0 && Fx.isWarningActive(world, ids[1]), "cancel did not release only its own slot");
            } finally {
                for (int id : ids) Fx.cancelWarning(world, id);
            }
            ctx.complete();
        });
    }
}
