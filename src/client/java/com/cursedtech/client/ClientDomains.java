package com.cursedtech.client;

import com.cursedtech.client.fx.ShrineVisualRules;
import com.cursedtech.net.DomainStatePayload;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.Vec3d;

import java.util.List;

/** Client copy of active domains in the current world: a lag-free barrier wall (the server stays authoritative). */
public final class ClientDomains {
    private static List<DomainStatePayload.Entry> domains = List.of();
    private static boolean exempt,movementLocked;
    private static final ShrineVisualRules.Atmosphere SHRINE_ATMOSPHERE = new ShrineVisualRules.Atmosphere();
    private static ClientWorld snapshotWorld;
    private static int ticksSinceSnapshot;

    private ClientDomains() {}

    public static void apply(DomainStatePayload payload) {
        var world = MinecraftClient.getInstance().world;
        if (world != snapshotWorld) clear();
        if (world == null) return;
        snapshotWorld = world;
        ticksSinceSnapshot = 0;
        domains = List.copyOf(payload.domains());
        exempt = payload.exempt();
        movementLocked=payload.movementLocked();

        int remaining = 0, elapsed = 0;
        for (DomainStatePayload.Entry entry : domains) {
            if (!ShrineVisualRules.isLiveShrine(entry.type(), entry.barrier(), entry.remaining())) continue;
            remaining = Math.max(remaining, entry.remaining());
            elapsed = Math.max(elapsed, entry.duration() - entry.remaining());
        }
        SHRINE_ATMOSPHERE.snapshot(remaining, elapsed);
    }

    public static void tick(ClientWorld world) {
        if (world != snapshotWorld) return;
        if (ticksSinceSnapshot < 12000) ticksSinceSnapshot++;
        SHRINE_ATMOSPHERE.tick();
    }

    public static float shrineAtmosphere(ClientWorld world, float tickDelta) {
        return world != null && snapshotWorld == world ? SHRINE_ATMOSPHERE.strength(tickDelta) : 0f;
    }

    public static int remaining(DomainStatePayload.Entry entry) {
        return Math.max(0, entry.remaining() - ticksSinceSnapshot);
    }

    public static DomainStatePayload.Entry nearestShrine(Vec3d position) {
        DomainStatePayload.Entry best = null;
        double distance = Double.POSITIVE_INFINITY;
        for (DomainStatePayload.Entry entry : domains) {
            if (!ShrineVisualRules.isLiveShrine(entry.type(), entry.barrier(), remaining(entry))) continue;
            double edge = ShrineVisualRules.distanceToEdge(position.x - entry.x(), position.y - entry.y(),
                position.z - entry.z(), entry.radius());
            if (edge < distance) {
                best = entry;
                distance = edge;
            }
        }
        return best;
    }

    public static void clear() {
        domains = List.of();
        exempt = false;
        movementLocked=false;
        snapshotWorld = null;
        ticksSinceSnapshot = 0;
        SHRINE_ATMOSPHERE.clear();
    }

    /** Legacy server exemption flag; current servers never exempt players. */
    public static boolean exempt() {
        return exempt;
    }

    public static List<DomainStatePayload.Entry> all() {
        return domains;
    }

    public static DomainStatePayload.Entry trappedIn() {
        for (DomainStatePayload.Entry d : domains) if (d.trapped()) return d;
        return null;
    }

    /** Removes the radial part of the movement that would cross a barrier. */
    public static Vec3d constrain(ClientPlayerEntity player, Vec3d movement) {
        if(movementLocked)return Vec3d.ZERO;
        if (domains.isEmpty() || exempt) return movement;
        Vec3d pos = player.getPos();
        double half = player.getWidth() * 0.5;
        Vec3d m = movement;
        for (DomainStatePayload.Entry d : domains) {
            if (!d.barrier()) continue;
            Vec3d c = new Vec3d(d.x(), d.y(), d.z());
            Vec3d off = pos.add(m).subtract(c);
            double dist = off.length();
            if (dist < 1.0E-4) continue;
            Vec3d n = off.multiply(1.0 / dist);
            double radial = m.dotProduct(n);
            if (d.trapped()) {
                if (dist > d.radius() - 0.45 - half && radial > 0) m = m.subtract(n.multiply(radial));
            } else if (dist < d.radius() + 0.4 + half && radial < 0) {
                m = m.subtract(n.multiply(radial));
            }
        }
        return m;
    }
}
