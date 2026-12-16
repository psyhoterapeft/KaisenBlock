package com.cursedtech.client.anim;

import com.cursedtech.ability.FixedWindup;
import com.cursedtech.ability.ReleasedTimeline;
import com.cursedtech.net.AnimationRules;
import com.cursedtech.net.AnimationRules.Phase;
import com.cursedtech.net.AnimationRules.View;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer;
import dev.kosmx.playerAnim.api.layered.modifier.MirrorModifier;
import dev.kosmx.playerAnim.core.data.KeyframeAnimation;
import dev.kosmx.playerAnim.core.data.gson.AnimationJson;
import dev.kosmx.playerAnim.core.util.Vec3f;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/** Authored pose/timing contract, sampled through the same PlayerAnimator parser and interpolator as the client. */
public final class AuthoredAnimationCheck {
    private static final Set<String> AUTHORED = Set.of(
        "blue","red","purple","blink","void_domain","dismantle","cleave","fuga","world_slash","shrine",
        "divine_dogs","nue","shadow_dive","garden","black_flash","divergent_fist","dash","combo",
        "yuta_slash","rika_summon","rika_beam","reverse_heal","sword_domain",
        "melee_1","melee_2","melee_3","melee_launch","melee_air","melee_slam","melee_counter",
        "melee_gojo_finish","melee_sukuna_finish","melee_megumi_finish","melee_yuji_finish","melee_yuta_finish",
        "melee_recoil","melee_recoil_heavy","void_fast","ten_shadows","divergent_fist_max"
    );
    private static final Vec3f ZERO = new Vec3f(0, 0, 0);
    private static final String[] BONES = {"body", "head", "rightArm", "leftArm", "rightLeg", "leftLeg"};
    private static int checks;
    private static void check(boolean yes, String message) {
        if (!yes) throw new AssertionError(message);
        checks++;
    }

    private static Vec3f sample(KeyframeAnimation clip, String part, TransformType type, int tick, float fraction) {
        var player = new KeyframeAnimationPlayer(clip, tick);
        player.setupAnim(fraction);
        return player.get3DTransform(part, type, fraction, ZERO);
    }

    private static float magnitude(Vec3f v) {
        return Math.abs(v.getX()) + Math.abs(v.getY()) + Math.abs(v.getZ());
    }

    private static float delta(Vec3f a, Vec3f b) {
        return magnitude(new Vec3f(a.getX()-b.getX(), a.getY()-b.getY(), a.getZ()-b.getZ()));
    }

    private static KeyframeAnimation load(String json) {
        List<KeyframeAnimation> animations = AnimationJson.GSON.fromJson(json, AnimationJson.getListedTypeToken());
        check(animations.size() == 1, "one clip per asset");
        return animations.getFirst();
    }

    public static void main(String[] args) throws Exception {
        Path assets = Path.of(args.length == 0 ? "src/main/resources/assets/cursedtech/player_animations" : args[0]);
        Map<String, KeyframeAnimation> clips = new LinkedHashMap<>();
        Map<String, TreeSet<Integer>> contactKeys = new LinkedHashMap<>();
        for (String id : new TreeSet<>(AUTHORED)) {
            String json = Files.readString(assets.resolve(id + ".json"));
            KeyframeAnimation clip = load(json);
            clips.put(id, clip);
            check(clip.stopTick + 1 == AnimationRules.length(id) && !clip.isInfinite,
                id + " retains network duration and is not looping");

            JsonObject emote = JsonParser.parseString(json).getAsJsonObject().getAsJsonObject("emote");
            var marked = new TreeSet<Integer>();
            var poses = new TreeSet<Integer>();
            var curves = new TreeSet<String>();
            for (var node : emote.getAsJsonArray("moves")) {
                var move = node.getAsJsonObject();
                int at = move.get("tick").getAsInt();
                poses.add(at);
                curves.add(move.get("easing").getAsString());
                if (move.has("comment") && move.get("comment").getAsString().startsWith("contact")) {
                    check(move.has("rightArm") || move.has("leftArm"), id + " a marked action poses an arm");
                    marked.add(at);
                }
            }
            contactKeys.put(id, marked);
            check(poses.size() >= 6 && curves.size() >= 3, id + " needs distinct beats and easing, not a held pose to neutral");
            check(!marked.isEmpty(), id + " action markers missing");
            check(poses.first() == 0 && poses.last() == clip.endTick, id + " starts on the authored beat and settles at the previous end");
            float legRange = 0, armAsymmetry = 0;
            for (int tick = 0; tick <= clip.endTick; tick++) {
                for (String bone : BONES) {
                    var r = sample(clip, bone, TransformType.ROTATION, tick, .5f);
                    var b = sample(clip, bone, TransformType.BEND, tick, .5f);
                    var p = sample(clip, bone, TransformType.POSITION, tick, .5f);
                    check(Float.isFinite(magnitude(r) + magnitude(b) + magnitude(p)), id + " finite pose " + bone);
                    check(magnitude(p) < .001f, id + " does not drag camera/model by moving bones");
                }
                float right = sample(clip, "rightArm", TransformType.ROTATION, tick, 0).getX();
                float left = sample(clip, "leftArm", TransformType.ROTATION, tick, 0).getX();
                armAsymmetry = Math.max(armAsymmetry, Math.abs(right - left));
                legRange = Math.max(legRange, magnitude(sample(clip, "rightLeg", TransformType.ROTATION, tick, 0)) +
                    magnitude(sample(clip, "leftLeg", TransformType.ROTATION, tick, 0)));
            }
            check(legRange > .20f && armAsymmetry > .17f, id + " uses weight transfer and an asymmetrical arm beat");
            for (String bone : BONES) {
                check(magnitude(sample(clip, bone, TransformType.ROTATION, clip.endTick, 0)) < .001f &&
                    magnitude(sample(clip, bone, TransformType.BEND, clip.endTick, 0)) < .001f, id + " settles " + bone);
            }
        }

        for (String id : Set.of("blue", "red", "purple", "fuga", "rika_beam", "divine_dogs", "divergent_fist",
            "ten_shadows", "void_fast", "divergent_fist_max")) {
            int frame = AnimationRules.releaseFrame(id);
            check(contactKeys.get(id).contains(frame), id + " charge releases on its authored contact");
            check(pulse(clips.get(id), frame) > .27f, id + " visibly changes on release, not after it");
        }
        check(contactKeys.get("dismantle").contains(FixedWindup.DISMANTLE.releaseTick()), "Dismantle gameplay timing");
        check(contactKeys.get("world_slash").contains(7), "World Slash gameplay timing");
        check(contactKeys.get("yuta_slash").contains(FixedWindup.YUTA_SLASH.releaseTick()), "Yuta slash gameplay timing");
        check(contactKeys.get("reverse_heal").contains(FixedWindup.REVERSE_HEAL.releaseTick()), "Reverse Healing gameplay timing");
        for (int i = 0; i < 4; i++) {
            int frame = FixedWindup.CLEAVE.releaseTick() + (i == 0 ? 0 : FixedWindup.cleaveFollowupDelay(i));
            check(contactKeys.get("cleave").contains(frame) && pulse(clips.get("cleave"), frame) > .33f, "Cleave strike " + i);
        }
        for (int i = 0; i < 7; i++) {
            int offset = i == 0 ? 0 : i == 6 ? ReleasedTimeline.COMBO_FINISH_DELAY : ReleasedTimeline.comboFollowupDelay(i);
            int frame = FixedWindup.COMBO.releaseTick() + offset;
            check(contactKeys.get("combo").contains(frame) && pulse(clips.get("combo"), frame) > .33f, "Yuji combo strike " + i);
        }
        int echo = AnimationRules.releaseFrame("divergent_fist") + ReleasedTimeline.DIVERGENT_DELAY;
        check(contactKeys.get("divergent_fist").contains(echo), "Divergent echo eight ticks after visual release");
        int maximumEcho = AnimationRules.releaseFrame("divergent_fist_max")
            + com.cursedtech.ability.MaximumCompanionProfiles.fist(18).delay();
        check(contactKeys.get("divergent_fist_max").contains(maximumEcho)
            && pulse(clips.get("divergent_fist_max"), maximumEcho) > .27f, "Maximum echo is distinct at +5");
        for (String id : Set.of("blue", "divine_dogs", "divergent_fist", "divergent_fist_max")) {
            check(AnimationRules.opensOnReleaseKeyframe(id), id + " instant form skips earlier charge-only pictures");
            check(AnimationRules.fadeTicks(id, Phase.RELEASE, 0, false) == 0, id + " instant contact is visible immediately");
        }
        check(!AnimationRules.opensOnReleaseKeyframe("rika_beam"), "fixed Rika Beam still shows all preparation");
        check(AnimationRules.fadeTicks("black_flash", Phase.PLAY, 0, false) == 0, "confirmed contact not hidden by fade");

        var hit = clips.get("black_flash");
        float contact = sample(hit, "rightArm", TransformType.ROTATION, 0, 0).getX();
        float finish = sample(hit, "rightArm", TransformType.ROTATION, 3, 0).getX();
        check(contact < -1.35f && Math.abs(contact - finish) > .23f, "Black Flash hits immediately, then follows through");
        var red = clips.get("red");
        var preload = sample(red, "rightArm", TransformType.BEND, 10, 0);
        var release = sample(red, "rightArm", TransformType.BEND, 11, 0);
        check(delta(preload, release) > .55f, "Red visibly uncoils its loaded elbow at release");

        for (var view : View.values()) {
            for (String excluded : List.of("head", "body", "leftLeg", "rightLeg"))
                check(!AnimationRules.firstPersonBone(view, excluded), "first-person leaves " + excluded + " vanilla");
        }
        check(AnimationRules.firstPersonBone(View.MAIN_HAND, "rightArm") &&
            !AnimationRules.firstPersonBone(View.MAIN_HAND, "leftArm"), "main-hand attack uses authored side only");
        check(AnimationRules.firstPersonBone(View.BOTH_HANDS, "leftArm"), "two-hand sign keeps both arms");
        check(AnimationRules.view("melee_recoil_heavy") == View.VANILLA, "impact never forces first person model");
        var mirror = new MirrorModifier();
        mirror.setAnim(new KeyframeAnimationPlayer(hit, 0));
        var right = sample(hit, "rightArm", TransformType.ROTATION, 0, 0);
        var left = mirror.get3DTransform("leftArm", TransformType.ROTATION, 0, ZERO);
        check(delta(new Vec3f(right.getX(), -right.getY(), -right.getZ()), left) < .001f,
            "PlayerAnimator mirrors the authored right contact to the left without flipping pitch");
        System.out.printf("Authored animation: %d checks passed, %d tracks; Black Flash contact %.1fº, Red elbow snap %.1fº%n",
            checks, clips.size(), Math.toDegrees(contact), Math.toDegrees(delta(preload, release)));
    }

    private static float pulse(KeyframeAnimation clip, int frame) {
        float motion = 0;
        for (String bone : new String[]{"body", "rightArm", "leftArm"})
            for (var type : new TransformType[]{TransformType.ROTATION, TransformType.BEND})
                motion += delta(sample(clip, bone, type, frame, 0), sample(clip, bone, type, frame - 1, 0));
        return motion;
    }
}
