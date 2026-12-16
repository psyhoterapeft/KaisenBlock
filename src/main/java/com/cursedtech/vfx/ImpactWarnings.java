package com.cursedtech.vfx;

import com.cursedtech.Fx;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * Fixed impact sites are independent of their caster and of the cosmetic packet budget.
 * A reservation owns its warning until completion/cancellation. No world or entity references
 * in the values: discarded worlds must not be retained by their weak keys.
 */
public final class ImpactWarnings {
    private static final int MAX_METEORS = 2;
    private static final int ORPHAN_GRACE = 20;
    private static final int RANGE_SQUARED = 160 * 160;
    private static final Map<ServerWorld, ImpactWarnings> WORLDS = new WeakHashMap<>();

    private final Map<Integer, Marker> markers = new HashMap<>();
    private long tick = Long.MIN_VALUE;
    private int starts;

    private ImpactWarnings() {}

    public static void init() {
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> WORLDS.clear());
        ServerTickEvents.END_WORLD_TICK.register(ImpactWarnings::tick);
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> replayAll(handler.getPlayer()));
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player, from, to) -> replayAll(player));
        ServerPlayerEvents.AFTER_RESPAWN.register((before, after, alive) -> replayAll(after));
    }

    public static boolean radial(int type) {
        return type == Fx.ERUPTION_WARNING || type == Fx.METEOR_WARNING;
    }

    /** Same wire bounds on both sides: never reserve a hit that the client will reject. */
    public static boolean valid(int type, double x, double y, double z, float radius, int duration) {
        return radial(type) && Double.isFinite(x) && Double.isFinite(y) && Double.isFinite(z)
            && radius >= .5f && radius <= 64 && duration > 0 && duration <= 200;
    }

    public static int start(ServerWorld world, int type, Vec3d site, float radius, int duration) {
        if (!valid(type, site.x, site.y, site.z, radius, duration)) return 0;
        var state = WORLDS.computeIfAbsent(world, ignored -> new ImpactWarnings());
        long now = world.getTime();
        if (state.tick != now) {
            state.tick = now;
            state.starts = 0;
        }
        if (state.starts >= VfxEngine.MAX_WARNINGS || state.markers.size() >= VfxEngine.MAX_WARNINGS) return 0;
        if (type == Fx.METEOR_WARNING) {
            int meteors = 0;
            for (var marker : state.markers.values())
                if (marker.type == type && ++meteors >= MAX_METEORS) return 0;
        }
        int id = Fx.newId();
        var marker = new Marker(id, type, site.add(0, .08, 0), radius, duration, now, new HashSet<>());
        state.markers.put(id, marker);
        state.starts++;
        marker.publish(world);
        return id;
    }

    public static void cancel(ServerWorld world, int id) {
        var state = WORLDS.get(world);
        if (state == null) return;
        var marker = state.markers.remove(id);
        if (marker != null) marker.stop(world);
    }

    public static boolean active(ServerWorld world, int id) {
        var state = WORLDS.get(world);
        return state != null && state.markers.containsKey(id);
    }

    public static void replay(ServerPlayerEntity player, int id) {
        var state = WORLDS.get(player.getServerWorld());
        if (state == null) return;
        var marker = state.markers.get(id);
        if (marker != null) marker.send(player, false);
    }

    private static void replayAll(ServerPlayerEntity player) {
        var state = WORLDS.get(player.getServerWorld());
        if (state != null) for (var marker : state.markers.values()) marker.send(player, true);
    }

    private static void tick(ServerWorld world) {
        var state = WORLDS.get(world);
        if (state == null || state.markers.isEmpty()) return;
        var it = state.markers.values().iterator();
        while (it.hasNext()) {
            var marker = it.next();
            // The orphan watchdog follows the server clock. A stalled server must not
            // make a client hide a warning while a delayed impact is still pending.
            if (world.getTime() - marker.start > marker.duration + ORPHAN_GRACE) {
                it.remove();
                marker.stop(world);
            } else {
                // A teleport can bring a player to the landing site without tracking the boss.
                marker.publish(world);
            }
        }
    }

    private record Marker(int id, int type, Vec3d site, float radius, int duration, long start, Set<UUID> viewers) {
        void publish(ServerWorld world) {
            for (var player : world.getPlayers()) send(player, false);
        }

        void send(ServerPlayerEntity player, boolean force) {
            var viewer = player.getUuid();
            // The UUID can outlive a client world change, rejoin or respawn.
            boolean reset = force && viewers.remove(viewer);
            if (player.squaredDistanceTo(site) > RANGE_SQUARED) {
                // In-place respawn may have kept the previous marker on the client.
                if (reset) Fx.removeFor(player, id);
                return;
            }
            if (!viewers.add(viewer)) return;
            long elapsed = Math.clamp(player.getServerWorld().getTime() - start, 0L, (long) duration);
            int color = type == Fx.METEOR_WARNING ? 0xFF6300 : 0xFF5A00;
            Fx.sendTo(player, type, site, new Vec3d(elapsed, 0, 0), color, radius, duration, id);
        }

        void stop(ServerWorld world) {
            for (var player : world.getPlayers()) {
                // A viewer may have moved out of range since receiving this marker.
                if (viewers.contains(player.getUuid())) Fx.removeFor(player, id);
            }
        }
    }
}
