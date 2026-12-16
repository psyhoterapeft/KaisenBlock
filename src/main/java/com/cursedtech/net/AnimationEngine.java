package com.cursedtech.net;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static com.cursedtech.net.AnimationRules.Phase;

/** Server chooses only the visual pose; the combat and technique engines own gameplay timing. */
public final class AnimationEngine {
    private record Pose(ServerPlayerEntity owner, ServerWorld world, String name, Phase phase, long start,
                        long sequence, int duration, int lockTicks, int ramp, int priority) {
        int age() { return (int) Math.max(0, Math.min(AnimationRules.MAX_TICKS, world.getTime() - start)); }
        boolean sameContext(ServerPlayerEntity player) { return owner == player && world == player.getServerWorld(); }
    }

    private static final Map<UUID, Pose> POSES = new HashMap<>();
    private static long nextSequence;
    private AnimationEngine() {}

    public static void init() {
        PayloadTypeRegistry.playS2C().register(PoseAnimPayload.ID, PoseAnimPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(PoseAnimPayload.Choreography.ID, PoseAnimPayload.Choreography.CODEC);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> { POSES.clear(); nextSequence = 0; });
        ServerTickEvents.END_SERVER_TICK.register(server -> POSES.values().removeIf(pose ->
            !eligible(pose.owner) || !pose.sameContext(pose.owner) || pose.age() >= Math.max(pose.duration, pose.lockTicks)));
        EntityTrackingEvents.START_TRACKING.register((entity, viewer) -> {
            if (!(entity instanceof ServerPlayerEntity player) || !eligible(player)) return;
            Pose pose = current(player);
            if (pose != null && pose.age() < pose.duration &&
                (ServerPlayNetworking.canSend(viewer, PoseAnimPayload.Choreography.ID) ||
                 ServerPlayNetworking.canSend(viewer, PoseAnimPayload.ID) ||
                 ServerPlayNetworking.canSend(viewer, TimedAnimPayload.ID))) send(viewer, pose);
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> remove(handler.player));
        net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD
            .register((player, from, to) -> remove(player));
        net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity instanceof ServerPlayerEntity player) remove(player);
        });
    }

    public static void play(ServerPlayerEntity p, String name, int priorityTicks) {
        if (AnimationRules.opensOnReleaseKeyframe(name)) playRelease(p, name, priorityTicks);
        else dispatch(p, name, Phase.PLAY, AnimationRules.length(name), priorityTicks, 0, true);
    }

    public static void playWindup(ServerPlayerEntity p, String name, int firstReleaseTick, int lastReleaseTick) {
        int limit = Math.max(1, Math.min(AnimationRules.MAX_TICKS - AnimationRules.TRACKING_GRACE, lastReleaseTick));
        int ramp = Math.max(1, Math.min(firstReleaseTick, limit));
        dispatch(p, name, Phase.WINDUP, limit + AnimationRules.TRACKING_GRACE, limit, ramp, true);
    }

    /** Wait at the last anticipation pose; only the real release callback can show contact. */
    public static void playPrepared(ServerPlayerEntity p, String name, int releaseTick, int recoveryTicks) {
        if (AnimationRules.releaseFrame(name) <= 0) {
            play(p, name, recoveryTicks);
            return;
        }
        int limit = Math.max(1, Math.min(AnimationRules.MAX_TICKS - AnimationRules.TRACKING_GRACE, releaseTick));
        dispatch(p, name, Phase.WINDUP, limit + AnimationRules.TRACKING_GRACE, recoveryTicks,
            AnimationRules.fixedRamp(limit), true);
    }

    public static void playChargedRelease(ServerPlayerEntity p, String id, int priorityTicks, boolean maximum) {
        playRelease(p, AnimationRules.chargedReleaseClip(id, maximum), priorityTicks);
    }

    public static void playRelease(ServerPlayerEntity p, String name, int priorityTicks) {
        dispatch(p, name, Phase.RELEASE, AnimationRules.length(name) - AnimationRules.releaseFrame(name),
            priorityTicks, 0, true);
    }

    /** Cancel only the matching technique pose, not an unrelated combat pose. */
    public static void stopTechnique(ServerPlayerEntity p, String expectedName) {
        Pose pose = current(p);
        if (pose != null && pose.priority == AnimationRules.priority(expectedName, true) &&
            pose.name.equals(expectedName)) clearPlayer(p);
    }

    public static void clearPlayer(ServerPlayerEntity p) {
        Pose removed = remove(p);
        if (removed != null && removed.sameContext(p) && eligible(p))
            broadcast(new Pose(p, p.getServerWorld(), AnimationRules.STOP, Phase.STOP,
                p.getServerWorld().getTime(), ++nextSequence, 1, 0, 0, 0));
    }

    public static void melee(ServerPlayerEntity p, int step) {
        combat(p, "melee_" + Math.max(1, Math.min(3, step)));
    }

    public static void combat(ServerPlayerEntity p, String name) {
        dispatch(p, name, Phase.PLAY, AnimationRules.length(name), 6, 0, false);
    }

    public static void interruptTechnique(ServerPlayerEntity p, String expectedName, String reaction) {
        Pose pose = current(p);
        if (pose == null || pose.priority != AnimationRules.priority(expectedName, true) ||
            !pose.name.equals(expectedName)) return;
        remove(p);
        combat(p, reaction);
    }

    private static boolean eligible(ServerPlayerEntity p) {
        return p.isAlive() && !p.isRemoved() && !p.isSpectator() &&
            p.networkHandler != null && p.networkHandler.isConnectionOpen();
    }

    private static Pose current(ServerPlayerEntity p) {
        Pose value = POSES.get(p.getUuid());
        return value != null && value.sameContext(p) ? value : null;
    }

    private static Pose remove(ServerPlayerEntity p) {
        Pose value = POSES.get(p.getUuid());
        return value != null && value.owner == p && POSES.remove(p.getUuid(), value) ? value : null;
    }

    private static void dispatch(ServerPlayerEntity p, String name, Phase phase, int duration, int ticks,
                                 int ramp, boolean technique) {
        if (!eligible(p) || !AnimationRules.validCue(name, phase, 0, duration, ramp)) return;
        Pose existing = current(p);
        int priority = AnimationRules.priority(name, technique);
        if (existing != null) {
            int age = existing.age();
            if (age == 0 && existing.phase == phase && existing.name.equals(name)) return;
            if (!AnimationRules.canPreempt(existing.priority, existing.lockTicks, age, priority)) return;
        }
        Pose pose = new Pose(p, p.getServerWorld(), name, phase, p.getServerWorld().getTime(),
            ++nextSequence, duration, AnimationRules.limit(ticks), ramp, priority);
        POSES.put(p.getUuid(), pose);
        broadcast(pose);
    }

    private static void broadcast(Pose pose) {
        send(pose.owner, pose);
        for (ServerPlayerEntity other : PlayerLookup.tracking(pose.owner))
            if (other != pose.owner) send(other, pose);
    }

    private static void send(ServerPlayerEntity viewer, Pose pose) {
        int age = pose.age();
        boolean optional = AnimationRules.usesChoreography(pose.name, pose.phase);
        if (optional && ServerPlayNetworking.canSend(viewer, PoseAnimPayload.Choreography.ID)) {
            ServerPlayNetworking.send(viewer, new PoseAnimPayload.Choreography(new PoseAnimPayload(
                pose.owner.getId(), pose.owner.getUuid(), pose.sequence, pose.name, pose.phase, age,
                pose.duration, pose.ramp)));
            return;
        }
        String name = optional ? AnimationRules.legacyClip(pose.name) : pose.name;
        if (ServerPlayNetworking.canSend(viewer, PoseAnimPayload.ID)) {
            // Earlier clients still render a normal clip, but cannot hold a new fixed windup at contact.
            Phase phase = optional ? Phase.PLAY : pose.phase;
            int length = optional ? AnimationRules.length(name) : pose.duration;
            int legacyAge = optional ? (int) AnimationRules.clipFrame(pose.name, pose.phase, pose.ramp, age) : age;
            ServerPlayNetworking.send(viewer, new PoseAnimPayload(pose.owner.getId(), pose.owner.getUuid(),
                pose.sequence, name, phase, legacyAge, length, optional ? 0 : pose.ramp));
        } else if (ServerPlayNetworking.canSend(viewer, TimedAnimPayload.ID)) {
            int offset = pose.phase == Phase.RELEASE ? AnimationRules.releaseFrame(pose.name) : 0;
            int length = pose.phase == Phase.STOP ? 20 : AnimationRules.length(name);
            ServerPlayNetworking.send(viewer, new TimedAnimPayload(pose.owner.getId(), name,
                pose.start - offset, length));
        } else if (ServerPlayNetworking.canSend(viewer, AnimPayload.ID)) {
            ServerPlayNetworking.send(viewer, new AnimPayload(pose.owner.getId(), name));
        }
    }
}
