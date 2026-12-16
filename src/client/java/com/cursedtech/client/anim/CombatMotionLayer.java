package com.cursedtech.client.anim;

import com.cursedtech.client.ClientState;
import com.cursedtech.net.AnimationRules;
import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;

/** Small third-person combat-motion overlay, beneath the action layer and additive to vanilla. */
final class CombatMotionLayer implements IAnimation {
    private final AbstractClientPlayerEntity player;
    private final MotionRules rules = new MotionRules();
    private float priorPitch, pitch, priorArm, arm;
    private double lastY;
    private boolean sampled;

    CombatMotionLayer(AbstractClientPlayerEntity player) { this.player = player; }

    private boolean eligible() {
        if (!player.isAlive() || player.isRemoved() || player.isSpectator() || player.hasVehicle() ||
            player.isSwimming() || player.isTouchingWater() || player.isClimbing() || player.isFallFlying() ||
            player.getAbilities().flying || player.isSleeping() || player.isUsingItem() || player.isSneaking())
            return false;
        if (player == MinecraftClient.getInstance().player && !ClientState.character.isEmpty()) return true;
        ActionAnimationLayer action = PlayerAnims.layer(player);
        return action != null && action.engaged();
    }

    @Override public boolean isActive() {
        return eligible() || Math.abs(priorPitch) + Math.abs(priorArm) + Math.abs(pitch) + Math.abs(arm) > .001f;
    }

    @Override public void tick() {
        boolean enabled = eligible();
        double y = player.getY();
        double vertical = sampled ? y - lastY : 0;
        sampled = enabled;
        lastY = y;
        var state = rules.step(enabled, player.isOnGround(), player.isSprinting(),
            player.limbAnimator.getSpeed() > .12f, vertical);
        priorPitch = pitch;
        priorArm = arm;
        pitch = approach(pitch, state.pitch);
        arm = approach(arm, state.arm);
    }

    private static float approach(float from, float to) {
        return Math.abs(to - from) < .001f ? to : from + (to - from) * .35f;
    }

    @Override public void setupAnim(float delta) {}

    @Override public Vec3f get3DTransform(String bone, TransformType type, float delta, Vec3f value) {
        if (type != TransformType.ROTATION || !player.isAlive() || player.isRemoved() || player.isSpectator()) return value;
        float blend = AnimationRules.blendWeight(delta);
        if (bone.equals("body"))
            return new Vec3f(value.getX() + priorPitch + (pitch - priorPitch) * blend, value.getY(), value.getZ());
        if (bone.equals("rightArm") || bone.equals("leftArm")) {
            int side = bone.equals("rightArm") ? 1 : -1;
            return new Vec3f(value.getX(), value.getY(), value.getZ() + side * (priorArm + (arm - priorArm) * blend));
        }
        return value;
    }
}
