package com.cursedtech.combat;

import com.cursedtech.domain.DomainManager;
import com.cursedtech.entity.TechniqueProjectileEntity;
import com.cursedtech.state.PlayerStates;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.minecraft.entity.Entity;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.TypeFilter;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

/**
 * A short server-side approach delay, never a second damage or payment path.
 * Only vanilla arrows and flying techniques are braked. No change to a foreign
 * projectile's physics just because its damage type carries IS_PROJECTILE.
 */
public final class InfinityField {
    private static final int CAP = 32;
    private static final TypeFilter<Entity, ProjectileEntity> SHOTS = TypeFilter.instanceOf(ProjectileEntity.class);
    private static final Map<ServerWorld, InfinityField> FIELDS = new HashMap<>();

    private record Brake(ProjectileEntity shot, Vec3d initial, Vec3d velocity, double ratio) {
        void restore() {
            if (shot.isRemoved()) return;
            Vec3d now = shot.getVelocity();
            // Never undo a reflection, a block hit or another mod's redirection.
            if (shot instanceof ArrowEntity) {
                Vec3d expected = velocity.multiply(ratio);
                if (shot.getPos().squaredDistanceTo(initial.add(expected)) > 1e-6
                    || shot.isTouchingWater()) return;
                // Restore only the withheld impulse after vanilla drag. Keep gravity.
                Vec3d residual = now.subtract(expected.multiply(.99));
                if (residual.horizontalLengthSquared() > 1e-6 || Math.abs(residual.y) > .051) return;
                shot.setVelocity(now.add(velocity.multiply(.99 * (1 - ratio))));
            } else {
                if (now.dotProduct(velocity) <= 0 || now.crossProduct(velocity).lengthSquared() > 1e-8) return;
                // A clash's own multiplicative slowdown remains intact.
                shot.setVelocity(now.multiply(1 / ratio));
            }
            shot.velocityDirty = true;
        }
    }

    private final ArrayList<ProjectileEntity> nearby = new ArrayList<>(16);
    private final ArrayList<Brake> held = new ArrayList<>(CAP);
    // Expiring entity IDs, at most CAP per tick. No players or worlds in history.
    private final Map<Integer, Long> next = new HashMap<>();

    private InfinityField() {}

    public static void init() {
        ServerTickEvents.START_WORLD_TICK.register(w ->
            FIELDS.computeIfAbsent(w, ignored -> new InfinityField()).begin(w));
        ServerTickEvents.END_WORLD_TICK.register(w -> {
            var field = FIELDS.get(w);
            if (field != null) field.finish();
        });
        ServerWorldEvents.UNLOAD.register((server, w) -> FIELDS.remove(w));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> FIELDS.clear());
    }

    private void begin(ServerWorld w) {
        long tick = w.getTime();
        if (!next.isEmpty()) next.values().removeIf(until -> until <= tick);
        for (var player : w.getPlayers()) {
            if (held.size() >= CAP) break;
            if (player.isSpectator() || !player.isAlive() || !PlayerStates.is(player, "gojo")) continue;
            var state = PlayerStates.get(player);
            if (state.lock > 0 || !player.isCreative() && !EnergyRhythm.canPay(state.energy, 5)) continue;
            w.collectEntitiesByType(SHOTS, player.getBoundingBox().expand(7), s ->
                (s instanceof TechniqueProjectileEntity || s instanceof ArrowEntity)
                    && s.isAlive() && !s.isTouchingWater() && s.getVelocity().lengthSquared() > .01
                    && !next.containsKey(s.getId()), nearby, 16);
            for (var shot : nearby) {
                if (held.size() >= CAP) break;
                approach(w, player, shot, tick);
            }
            nearby.clear();
        }
    }

    private void approach(ServerWorld w, ServerPlayerEntity player, ProjectileEntity shot, long tick) {
        Entity owner = shot.getOwner();
        if (owner == player || (owner instanceof ServerPlayerEntity other &&
            (!w.getServer().isPvpEnabled() || !other.shouldDamagePlayer(player)))) return;
        Vec3d c = player.getBoundingBox().getCenter(), from = shot.getPos(), v = shot.getVelocity();
        Vec3d toward = c.subtract(from);
        double speed = v.length(), along = v.dotProduct(toward) / speed;
        double skin = shot instanceof TechniqueProjectileEntity tech ? tech.getClashRadius() + .86 : .68;
        double gap = along - skin;
        // Already at contact, moving away, too distant or missing this player.
        if (gap <= .12 || gap > 1.8 * speed || toward.lengthSquared() - along * along > skin * skin) return;
        if (DomainManager.blockProjectile(w, from, c, owner, 0)
            || w.raycast(new RaycastContext(from, c, RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE, shot)).getType() != HitResult.Type.MISS) return;
        double ratio = Math.min(.60, .46 * gap / speed);
        held.add(new Brake(shot, from, v, ratio));
        next.put(shot.getId(), tick + 10);
        shot.setVelocity(v.multiply(ratio));
        shot.velocityDirty = true;
    }

    private void finish() {
        for (var brake : held) brake.restore();
        held.clear();
    }
}
