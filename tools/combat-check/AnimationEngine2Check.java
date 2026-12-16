package com.cursedtech.client.anim;

import com.cursedtech.net.AnimationRules;
import com.cursedtech.net.AnimationRules.Phase;
import com.cursedtech.net.AnimationRules.View;
import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.data.gson.AnimationJson;
import dev.kosmx.playerAnim.core.util.Vec3f;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/** Standalone check: no game launch. Core PlayerAnimator parses the same clips used by the client. */
public final class AnimationEngine2Check {
    private static int checks;
    private static void check(boolean condition, String reason) {
        if (!condition) throw new AssertionError(reason);
        checks++;
    }
    private static void near(float actual, float expected, String reason) {
        check(Math.abs(actual - expected) < .001f, reason + ": " + actual + " vs " + expected);
    }
    private static boolean finite(Vec3f v) {
        return Float.isFinite(v.getX()) && Float.isFinite(v.getY()) && Float.isFinite(v.getZ());
    }

    public static void main(String[] args) throws Exception {
        Path assets = Path.of(args.length == 0 ? "src/main/resources/assets/cursedtech/player_animations" : args[0]);
        var holds = Map.of("blue", 4, "red", 11, "purple", 31, "fuga", 21,
            "rika_beam", 13, "divine_dogs", 5, "divergent_fist", 1, "divergent_fist_max", 1,
            "void_fast", 6, "ten_shadows", 8);
        int clips = 0, releaseClips = 0;
        try (var files = Files.list(assets)) {
            for (Path asset : files.filter(p -> p.toString().endsWith(".json")).toList()) {
                String name = asset.getFileName().toString().replace(".json", "");
                List<KeyframeAnimation> animations = AnimationJson.GSON.fromJson(
                    Files.readString(asset), AnimationJson.getListedTypeToken());
                check(animations.size() == 1, name + " one clip");
                KeyframeAnimation clip = animations.get(0);
                int duration = AnimationRules.length(name);
                check(duration == clip.stopTick + 1, name + " network length matches asset");
                check(AnimationRules.validCue(name, Phase.PLAY, 0, duration, 0), name + " immediate cue");
                clips++;
                if (!holds.containsKey(name)) continue;
                int release = holds.get(name);
                releaseClips++;
                check(AnimationRules.releaseFrame(name) == release && release <= clip.endTick, name + " authored contact");
                for (int ramp : new int[]{5, 23}) {
                    check(AnimationRules.validCue(name, Phase.WINDUP, 0, 40, ramp), name + " windup cue");
                    for (int t = 0; t < 80; t++) {
                        float f = AnimationRules.clipFrame(name, Phase.WINDUP, ramp, t * .5f);
                        check(f >= 0 && f < release, name + " never displays release while holding");
                        if (t >= ramp * 2) near(f, release - 1, name + " steady hold");
                    }
                    check(AnimationRules.validCue(name, Phase.RELEASE, 0, duration - release, 0), name + " release cue");
                    near(AnimationRules.clipFrame(name, Phase.RELEASE, 0, 0), release, name + " immediate contact");
                    near(AnimationRules.clipFrame(name, Phase.RELEASE, 0, 3.25f), release + 3.25f, name + " late join seek");
                }
                var seek = new KeyframeAnimationPlayer(clip, release);
                var fromStart = new KeyframeAnimationPlayer(clip);
                for (int t = 0; t < release; t++) fromStart.tick();
                boolean changed = false;
                for (String part : new String[]{"body", "head", "rightArm", "leftArm"}) {
                    for (TransformType transform : new TransformType[]{TransformType.ROTATION, TransformType.BEND}) {
                        var base = new Vec3f(0, 0, 0);
                        var expected = fromStart.get3DTransform(part, transform, 0, base);
                        var got = seek.get3DTransform(part, transform, 0, base);
                        var prior = new KeyframeAnimationPlayer(clip, release - 1)
                            .get3DTransform(part, transform, 0, base);
                        check(finite(got), name + " finite keyframe");
                        near(got.getX(), expected.getX(), name + " exact seek X");
                        near(got.getY(), expected.getY(), name + " exact seek Y");
                        near(got.getZ(), expected.getZ(), name + " exact seek Z");
                        changed |= Math.abs(got.getX() - prior.getX()) + Math.abs(got.getY() - prior.getY()) +
                            Math.abs(got.getZ() - prior.getZ()) > .001f;
                    }
                }
                check(changed, name + " contact has a visual change from hold");
            }
        }
        check(clips == 46 && releaseClips == holds.size(), "all packaged clips and charged paths checked");
        check(Phase.decode(0) == Phase.PLAY && Phase.decode(3) == Phase.STOP && Phase.decode(4) == null, "phase decoding");
        check(AnimationRules.validCue(AnimationRules.STOP, Phase.STOP, 0, 1, 0), "STOP accepted");
        check(!AnimationRules.validCue("red", Phase.STOP, 0, 1, 0), "wrong stop name");
        check(!AnimationRules.validCue("unknown", Phase.PLAY, 0, 14, 0), "unknown clip");
        check(!AnimationRules.validCue("red", Phase.WINDUP, 0, 14, 14), "invalid ramp");
        check(!AnimationRules.validCue("red", Phase.WINDUP, 0, 400, 6), "unbounded duration");
        check(!AnimationRules.validCue("red", Phase.RELEASE, -1, 17, 0), "negative age");
        check(AnimationRules.canPreempt(5, 10, 4, 5), "new technique wins a technique");
        check(!AnimationRules.canPreempt(5, 10, 4, 4), "reaction cannot interrupt locked technique");
        check(AnimationRules.canPreempt(5, 10, 10, 4), "reaction can replace unlocked technique tail");
        check(!AnimationRules.canPreempt(3, 6, 3, 1), "guard does not hide reaction");
        check(AnimationRules.priority("melee_recoil_heavy", false) > AnimationRules.priority("melee_1", false), "reaction priority");
        check(AnimationRules.fadeTicks("purple", Phase.RELEASE, 0, true) == 0, "contact not faded through hold");
        check(AnimationRules.fadeTicks("purple", Phase.RELEASE, 5, false) == 1, "late release fast blend");
        check(AnimationRules.fadeTicks("red", Phase.STOP, 0, false) == 3, "cancel fade");
        check(AnimationRules.acceptSequence(0, 0), "old server legacy fallback");
        check(AnimationRules.acceptSequence(0, 42), "first sequenced cue");
        check(!AnimationRules.acceptSequence(42, 0), "late legacy cue cannot overwrite v2");
        check(!AnimationRules.acceptSequence(42, 41), "out of order cue ignored");
        check(!AnimationRules.acceptSequence(42, 42), "duplicate tracking replay ignored");
        check(AnimationRules.acceptSequence(42, 43), "new cue accepted");
        check(AnimationRules.view("melee_recoil") == View.VANILLA, "no forced camera for reaction");
        check(AnimationRules.view("katana_slash") == View.MAIN_HAND, "main hand katana");
        check(AnimationRules.view("purple") == View.BOTH_HANDS, "two-handed pose");
        check(AnimationRules.blendedView(View.MAIN_HAND, View.BOTH_HANDS, false) == View.BOTH_HANDS,
            "two-handed sign must not lose the offhand before fading to a one-hand cut");
        check(AnimationRules.blendedView(View.MAIN_HAND, null, false) == View.MAIN_HAND, "offhand released once faded");
        check(AnimationRules.blendedView(null, View.BOTH_HANDS, false) == View.BOTH_HANDS, "cancel keeps fading sign");
        check(AnimationRules.blendedView(null, null, false) == View.VANILLA, "no stale view");
        check(AnimationRules.blendedView(View.VANILLA, View.BOTH_HANDS, false) == View.VANILLA, "recoil keeps vanilla camera");
        check(AnimationRules.blendedView(View.BOTH_HANDS, View.MAIN_HAND, true) == View.VANILLA, "do not override item use");
        near(AnimationRules.blendWeight(-5), 0, "fade starts at old pose");
        near(AnimationRules.blendWeight(.5f), .5f, "fade midpoint");
        near(AnimationRules.blendWeight(1.5f), 1, "fade ends at new pose");
        MotionRules m = new MotionRules();
        check(m.step(true, true, false, false, 0) == MotionRules.State.READY, "stationary stance");
        check(m.step(true, true, false, true, 0) == MotionRules.State.VANILLA, "vanilla walking intact");
        check(m.step(true, true, true, true, 0) == MotionRules.State.RUN, "sprint lean");
        check(m.step(true, false, false, false, .24) == MotionRules.State.VANILLA, "air transition debounce");
        check(m.step(true, false, false, false, .20) == MotionRules.State.RISE, "upward pose");
        check(m.step(true, false, false, false, -.22) == MotionRules.State.FALL, "descending pose");
        for (int i = 0; i < 4; i++)
            check(m.step(true, true, false, false, 0) == MotionRules.State.LAND, "bounded landing");
        check(m.step(true, true, false, false, 0) == MotionRules.State.READY, "settle back to stance");
        check(m.step(false, false, false, false, -.3) == MotionRules.State.VANILLA, "excluded vanilla pose");
        check(m.step(true, false, false, false, 3) == MotionRules.State.VANILLA, "teleport not a jump");
        System.out.printf("Animation Engine 2: %d checks passed (%d parsed clips, %d release profiles)%n",
            checks, clips, releaseClips);
    }
}
