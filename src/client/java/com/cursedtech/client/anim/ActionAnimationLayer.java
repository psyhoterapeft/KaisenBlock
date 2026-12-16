package com.cursedtech.client.anim;

import com.cursedtech.CursedTech;
import com.cursedtech.net.AnimationRules;
import com.cursedtech.net.AnimationRules.Phase;
import com.cursedtech.net.AnimationRules.View;
import dev.kosmx.playerAnim.api.IPlayable;
import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonConfiguration;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;
import dev.kosmx.playerAnim.api.layered.IActualAnimation;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationRegistry;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.world.World;

/** At most two sampled clips. New cues cannot accumulate a chain of fade modifiers. */
final class ActionAnimationLayer implements IAnimation {
    private static final FirstPersonConfiguration BOTH = new FirstPersonConfiguration(true, true, true, true);
    private static final FirstPersonConfiguration MAIN = new FirstPersonConfiguration(true, false, true, true);
    private final AbstractClientPlayerEntity player;
    private World world;
    private Clip current, outgoing;
    private int blend, blendLength, hitstop, hitstopCooldown, engagedTicks;
    private boolean heldFrame;
    private float lastDelta;
    private long lastSequence;

    ActionAnimationLayer(AbstractClientPlayerEntity player) {
        this.player = player;
        this.world = player.getWorld();
    }

    boolean engaged() { return valid() && engagedTicks > 0; }

    private boolean valid() {
        return player.getWorld() == world && player.isAlive() && !player.isRemoved() && !player.isSpectator();
    }

    private boolean ready() {
        if (valid()) return true;
        current = outgoing = null;
        blend = blendLength = hitstop = hitstopCooldown = engagedTicks = 0;
        heldFrame = false;
        if (player.getWorld() != world) {
            world = player.getWorld();
            lastSequence = 0;
        }
        return valid();
    }

    void accept(long sequence, String name, Phase phase, int age, int duration, int ramp) {
        if (!ready() || !AnimationRules.acceptSequence(lastSequence, sequence)) return;
        if (sequence > 0) lastSequence = sequence;
        Clip next = null;
        if (phase != Phase.STOP && age < duration) {
            IPlayable playable = PlayerAnimationRegistry.getAnimation(CursedTech.id(AnimationRules.renderClip(name)));
            if (playable != null) {
                next = new Clip(playable, name, phase, age, duration, ramp);
                engagedTicks = 80;
            }
        }
        boolean sameWindup = phase == Phase.RELEASE && current != null &&
            current.phase == Phase.WINDUP && current.name.equals(name);
        // Keep the dominant visible pose on an immediate second replacement, never a nested blend.
        if (current != null && (outgoing == null || blend * 2 >= blendLength)) outgoing = current;
        current = next;
        blend = 0;
        blendLength = AnimationRules.fadeTicks(name, next == null ? Phase.STOP : phase, age, sameWindup);
        if (blendLength == 0) outgoing = null;
        heldFrame = false;
        lastDelta = 0;
        if (phase == Phase.RELEASE || phase == Phase.STOP) hitstop = 0;
        if (phase == Phase.STOP) engagedTicks = 0;
    }

    void pause(int ticks) {
        if (ready() && (current == null || current.phase != Phase.WINDUP) && hitstopCooldown == 0 && ticks > 0) {
            hitstop = Math.min(2, ticks);
            hitstopCooldown = 5;
        }
    }

    @Override public boolean isActive() {
        return ready() && (current != null || outgoing != null || engagedTicks > 0 || hitstopCooldown > 0);
    }

    @Override public void tick() {
        if (!valid()) return;
        if (engagedTicks > 0) engagedTicks--;
        if (hitstopCooldown > 0) hitstopCooldown--;
        heldFrame = hitstop > 0;
        if (heldFrame) { hitstop--; return; }
        if (blend < blendLength && ++blend >= blendLength) outgoing = null;
        if (current != null && ++current.age >= current.duration) {
            // Normal assets already blend back to vanilla at their last keyframes. Windups do not.
            if (current.phase == Phase.WINDUP) {
                current.age = current.duration - 1;
                outgoing = current;
                blend = 0;
                blendLength = AnimationRules.CANCEL_FADE;
            }
            current = null;
        }
    }

    @Override public void setupAnim(float delta) {
        // Both the outgoing clip and hitstop retain the last *rendered* fractional frame.
        // Re-seeking either to tick + 0 can visibly rewind a fast arm just before a blend.
        if (heldFrame) return;
        lastDelta = AnimationRules.partialTick(delta);
        if (current != null) current.sample(lastDelta);
    }

    private boolean movingVanilla() {
        return player.isUsingItem() || player.isSwimming() || player.isFallFlying() ||
            player.hasVehicle() || player.isSleeping() || player.isClimbing();
    }

    private View firstPersonView() {
        return AnimationRules.blendedView(current == null ? null : current.view,
            outgoing == null ? null : outgoing.view, movingVanilla());
    }

    @Override public FirstPersonMode getFirstPersonMode(float delta) {
        return firstPersonView() == View.VANILLA ? FirstPersonMode.NONE : FirstPersonMode.THIRD_PERSON_MODEL;
    }

    @Override public FirstPersonConfiguration getFirstPersonConfiguration(float delta) {
        return firstPersonView() == View.MAIN_HAND ? MAIN : BOTH;
    }

    @Override public Vec3f get3DTransform(String bone, TransformType type, float delta, Vec3f base) {
        boolean first = FirstPersonMode.isFirstPersonPass();
        Vec3f to = transform(current, first, bone, type, base);
        if (blendLength == 0 || blend >= blendLength) return to;
        Vec3f from = transform(outgoing, first, bone, type, base);
        float weight = AnimationRules.blendWeight((blend + (heldFrame ? lastDelta : AnimationRules.partialTick(delta))) / blendLength);
        if (type == TransformType.ROTATION) {
            return new Vec3f(lerpRotation(from.getX(), to.getX(), weight),
                lerpRotation(from.getY(), to.getY(), weight), lerpRotation(from.getZ(), to.getZ(), weight));
        }
        return from.scale(1 - weight).add(to.scale(weight));
    }

    private static float lerpRotation(float from, float to, float weight) {
        double difference = to - from;
        return from + (float) Math.atan2(Math.sin(difference), Math.cos(difference)) * weight;
    }

    private static Vec3f transform(Clip clip, boolean first, String bone, TransformType type, Vec3f base) {
        if (clip == null || !clip.animation.isActive()) return base;
        if (first && !AnimationRules.firstPersonBone(clip.view, bone)) return base;
        return clip.animation.get3DTransform(bone, type, clip.partial, base);
    }

    private static final class Clip {
        final IPlayable playable;
        final String name;
        final Phase phase;
        final View view;
        final int duration, ramp;
        IActualAnimation<?> animation;
        int age, frame;
        float partial;

        Clip(IPlayable playable, String name, Phase phase, int age, int duration, int ramp) {
            this.playable = playable;
            this.name = name;
            this.phase = phase;
            this.view = AnimationRules.view(name);
            this.age = age;
            this.duration = duration;
            this.ramp = ramp;
            sample(0);
        }

        void sample(float delta) {
            float desired = AnimationRules.clipFrame(name, phase, ramp, age + delta);
            // Custom packs may shorten our authored clips. Never seek past their last live frame.
            if (playable instanceof KeyframeAnimation keys)
                desired = Math.min(desired, Math.max(0, keys.stopTick - .001f));
            int target = (int) desired;
            if (animation == null || target < frame) {
                if (playable instanceof KeyframeAnimation keys) {
                    animation = new KeyframeAnimationPlayer(keys, target);
                    frame = target;
                } else {
                    animation = playable.playAnimation();
                    frame = 0;
                }
            }
            while (frame < target) {
                animation.tick();
                frame++;
            }
            partial = desired - target;
            animation.setupAnim(partial);
        }
    }
}
