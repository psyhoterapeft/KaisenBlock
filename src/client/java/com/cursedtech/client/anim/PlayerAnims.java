package com.cursedtech.client.anim;

import com.cursedtech.CursedTech;
import com.cursedtech.net.AnimPayload;
import com.cursedtech.net.AnimationRules;
import com.cursedtech.net.AnimationRules.Phase;
import com.cursedtech.net.PoseAnimPayload;
import com.cursedtech.net.TimedAnimPayload;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.api.layered.modifier.AbstractModifier;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import dev.kosmx.playerAnim.minecraftApi.layers.LeftHandedHelperModifier;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.Identifier;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Receives authoritative visual cues and defers them briefly if tracking beats the entity spawn. */
public final class PlayerAnims {
    public static final Identifier LAYER = CursedTech.id("techniques");
    private static final Identifier MOTION = CursedTech.id("combat_motion");
    private static final int MAX_PENDING = 128, RETRY_TICKS = 10;
    private static final Map<Integer, Cue> PENDING = new HashMap<>();
    private static ClientWorld world;
    private static int clock;

    private record Cue(int entityId, UUID playerId, long sequence, String name, Phase phase,
                       int age, int duration, int ramp, int receivedAt) {
        int now() { return age + (clock - receivedAt); }
    }

    private PlayerAnims() {}

    static <T extends IAnimation> ModifierLayer<T> linkActionLayer(T animation, AbstractModifier modifier) {
        // PlayerAnimator 2.0.4's constructor does not link varargs modifiers.
        // addModifierLast attaches the host and forwards ticks, pose sampling, and camera rules.
        var layer = new ModifierLayer<>(animation);
        layer.addModifierLast(modifier);
        return layer;
    }

    public static void init() {
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(MOTION, 990, CombatMotionLayer::new);
        PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER, 1000, player ->
            linkActionLayer(new ActionAnimationLayer(player), new LeftHandedHelperModifier(player)));
        ClientPlayNetworking.registerGlobalReceiver(PoseAnimPayload.ID, (p, context) -> receivePose(p));
        ClientPlayNetworking.registerGlobalReceiver(PoseAnimPayload.Choreography.ID, (p, context) -> receivePose(p.pose()));
        ClientPlayNetworking.registerGlobalReceiver(AnimPayload.ID, (p, context) -> legacy(p.entityId(), p.anim(), -1));
        ClientPlayNetworking.registerGlobalReceiver(TimedAnimPayload.ID,
            (p, context) -> legacy(p.entityId(), p.name(), p.startTick()));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            checkWorld();
            clock++;
            PENDING.values().removeIf(cue -> clock - cue.receivedAt() >= RETRY_TICKS || tryPlay(cue));
        });
    }

    private static void receivePose(PoseAnimPayload p) {
        checkWorld();
        if (p.sequence() <= 0 ||
            !AnimationRules.validCue(p.name(), p.phase(), p.age(), p.duration(), p.ramp())) return;
        receive(new Cue(p.entityId(), p.playerId(), p.sequence(), p.name(), p.phase(),
            p.age(), p.duration(), p.ramp(), clock));
    }

    private static void legacy(int entityId, String name, long start) {
        checkWorld();
        Phase phase = AnimationRules.STOP.equals(name) ? Phase.STOP : Phase.PLAY;
        int length = phase == Phase.STOP ? 1 : AnimationRules.length(name);
        if (length <= 0) return;
        int age = start < 0 || world == null ? 0 :
            (int) Math.min(AnimationRules.MAX_TICKS, Math.max(0, world.getTime() - start));
        receive(new Cue(entityId, null, 0, name, phase, age, length, 0, clock));
    }

    private static void receive(Cue cue) {
        if (world == null) return;
        Cue pending = PENDING.get(cue.entityId());
        if (pending != null && pending.sequence() > cue.sequence()) return;
        if (tryPlay(cue)) PENDING.remove(cue.entityId());
        else if (pending != null || PENDING.size() < MAX_PENDING) PENDING.put(cue.entityId(), cue);
    }

    private static boolean tryPlay(Cue cue) {
        if (world == null || !(world.getEntityById(cue.entityId()) instanceof AbstractClientPlayerEntity player))
            return false;
        if (cue.playerId() != null && !cue.playerId().equals(player.getUuid())) return false;
        ActionAnimationLayer layer = layer(player);
        if (layer == null) return false;
        // An expired play never restarts an old clip. STOP remains actionable while in the retry queue.
        layer.accept(cue.sequence(), cue.name(), cue.phase(), cue.now(), cue.duration(), cue.ramp());
        return true;
    }

    private static void checkWorld() {
        var current = MinecraftClient.getInstance().world;
        if (world != current) { PENDING.clear(); world = current; clock = 0; }
    }

    static ActionAnimationLayer layer(AbstractClientPlayerEntity player) {
        IAnimation data = PlayerAnimationAccess.getPlayerAssociatedData(player).get(LAYER);
        return data instanceof ModifierLayer<?> wrapper && wrapper.getAnimation() instanceof ActionAnimationLayer layer
            ? layer : null;
    }

    public static void hitstop(int entityId, int ticks) {
        checkWorld();
        if (world != null && world.getEntityById(entityId) instanceof AbstractClientPlayerEntity player) {
            var layer = layer(player);
            if (layer != null) layer.pause(ticks);
        }
    }
}
