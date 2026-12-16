package com.cursedtech.client.anim;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonConfiguration;
import dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.api.layered.ModifierLayer;
import dev.kosmx.playerAnim.api.layered.modifier.MirrorModifier;
import dev.kosmx.playerAnim.core.util.Vec3f;

/** PlayerAnimator 2.0.4 integration without a player, world, or game launch. */
public final class PlayerAnimLinkCheck {
    private static int checks;
    private static final Vec3f ZERO = new Vec3f(0,0,0);

    private static void check(boolean yes, String detail) {
        if (!yes) throw new AssertionError(detail);
        checks++;
    }

    private static final class AuthoredRightArm implements IAnimation {
        boolean enabled = true;
        int ticks;
        float delta = Float.NaN;
        @Override public boolean isActive() { return enabled; }
        @Override public void tick() { ticks++; }
        @Override public void setupAnim(float fraction) { delta = fraction; }
        @Override public FirstPersonMode getFirstPersonMode(float delta) {
            return enabled ? FirstPersonMode.THIRD_PERSON_MODEL : FirstPersonMode.NONE;
        }
        @Override public FirstPersonConfiguration getFirstPersonConfiguration(float delta) {
            return new FirstPersonConfiguration(true,false,true,true);
        }
        @Override public Vec3f get3DTransform(String part, TransformType type, float delta, Vec3f base) {
            return part.equals("rightArm") && type == TransformType.ROTATION ? new Vec3f(-1,.375f,.135f) : base;
        }
    }

    private static final class Hand extends MirrorModifier {
        boolean left;
        @Override public boolean isEnabled() { return left; }
        boolean hostedBy(ModifierLayer<?> layer) { return host == layer; }
    }

    public static void main(String[] args) {
        var pose = new AuthoredRightArm();
        var hand = new Hand();
        var layer = PlayerAnims.linkActionLayer(pose, hand);
        check(layer.isActive(),"PlayerAnimator modifier chain must reach the active pose");
        check(hand.hostedBy(layer),"left-hand modifier is owned by the action layer");
        check(layer.getAnimation() == pose,"authoritative packet receiver can still locate action layer");
        layer.tick();
        layer.setupAnim(.4f);
        check(pose.ticks == 1 && pose.delta == .4f,"live transform layer ticks and samples partial frames");
        check(layer.getFirstPersonMode(.4f) == FirstPersonMode.THIRD_PERSON_MODEL,"camera receives active authored mode");
        var right = layer.getFirstPersonConfiguration(.4f);
        check(right.isShowRightArm() && !right.isShowLeftArm(),"right-handed selection forwarded");
        var r = layer.get3DTransform("rightArm",TransformType.ROTATION,.4f,ZERO);
        check(r.equals(new Vec3f(-1,.375f,.135f)),"third-person pose transform not dropped");
        hand.left = true;
        var left = layer.getFirstPersonConfiguration(.4f);
        check(!left.isShowRightArm() && left.isShowLeftArm(),"mirrored configuration reaches the other arm");
        var l = layer.get3DTransform("leftArm",TransformType.ROTATION,.4f,ZERO);
        check(l.equals(new Vec3f(-1,-.375f,-.135f)),"left side mirrors the authored angles");
        pose.enabled = false;
        check(!layer.isActive() && layer.getFirstPersonMode(0f) == FirstPersonMode.NONE,"idle falls back to vanilla");
        System.out.println("PlayerAnimLinkCheck PASS " + checks + " real PlayerAnimator chain and two-hand contexts");
    }
}
