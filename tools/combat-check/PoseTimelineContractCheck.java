import com.cursedtech.ability.FixedWindup;
import com.cursedtech.ability.MaximumCompanionProfiles;
import com.cursedtech.ability.TechniqueCastLifecycle;
import com.cursedtech.domain.BriefVoidRules;
import com.cursedtech.net.AnimationRules;
import com.cursedtech.net.AnimationRules.Phase;
import com.cursedtech.net.PoseAnimPayload;
import io.netty.buffer.Unpooled;
import net.minecraft.network.RegistryByteBuf;

import java.util.Map;
import java.util.UUID;

/** Real pure rules and codec: does not bootstrap Minecraft or launch GameTest. */
public final class PoseTimelineContractCheck {
    private static int checks;
    private static void check(boolean yes, String message) {
        if (!yes) throw new AssertionError(message);
        checks++;
    }

    private static void codec(PoseAnimPayload wire, boolean optional) {
        var buffer = new RegistryByteBuf(Unpooled.buffer(), null); // this codec does not use a registry
        try {
            if (optional) {
                PoseAnimPayload.Choreography.CODEC.encode(buffer, new PoseAnimPayload.Choreography(wire));
                check(wire.equals(PoseAnimPayload.Choreography.CODEC.decode(buffer).pose()), "opt-in choreography round trip");
            } else {
                PoseAnimPayload.CODEC.encode(buffer, wire);
                check(wire.equals(PoseAnimPayload.CODEC.decode(buffer)), "legacy v2 round trip");
            }
            check(!buffer.isReadable(), "invalid trailing bytes");
        } finally {
            buffer.release();
        }
    }

    public static void main(String[] args) {
        Map<String, Integer> fixed = Map.of(
            "dismantle", FixedWindup.DISMANTLE.releaseTick(), "cleave", FixedWindup.CLEAVE.releaseTick(),
            "rika_beam", FixedWindup.RIKA_BEAM.releaseTick(), "yuta_slash", FixedWindup.YUTA_SLASH.releaseTick(),
            "reverse_heal", FixedWindup.REVERSE_HEAL.releaseTick(), "combo", FixedWindup.COMBO.releaseTick(),
            "world_slash", 7, "void_fast", BriefVoidRules.STARTUP_TICKS, "ten_shadows", FixedWindup.TEN_SHADOWS.releaseTick());
        var player = new UUID(3L, 7L);
        long seq = 0;
        for (var entry : fixed.entrySet()) {
            String id = entry.getKey();
            int release = entry.getValue(), end = AnimationRules.length(id);
            check(AnimationRules.releaseFrame(id) == release, id + " fixed authored contact not synchronized");
            int ramp = AnimationRules.fixedRamp(release);
            int suspense = release + AnimationRules.TRACKING_GRACE;
            check(AnimationRules.usesChoreography(id, Phase.WINDUP), id + " opt in");
            check(AnimationRules.validCue(id, Phase.WINDUP, 0, suspense, ramp), id + " valid windup cue");
            var server = new TechniqueCastLifecycle(4, release, release + 5);
            check(AnimationRules.clipFrame(id, Phase.WINDUP, ramp, 0) == 0, id + " begins anticipation");
            for (int t = 0; t < 60; t++) {
                float frame = AnimationRules.clipFrame(id, Phase.WINDUP, ramp, t * .25f);
                check(frame >= 0f && frame < release, id + " viewer exposes an unconfirmed release");
            }
            check(AnimationRules.clipFrame(id, Phase.WINDUP, ramp, release) == release - 1f, id + " waits on last anticipation pose");
            for (int t = 1; t < release; t++) {
                check(server.tick(4) == TechniqueCastLifecycle.Event.NONE, id + " actual server release not yet granted");
            }
            check(server.tick(4) == TechniqueCastLifecycle.Event.RELEASE, id + " exact server release");
            check(AnimationRules.clipFrame(id, Phase.RELEASE, 0, 0) == release, id + " first granted contact frame");
            check(AnimationRules.clipFrame(id, Phase.RELEASE, 0, 2.25f) == release + 2.25f, id + " late join seeks into follow-through");
            check(AnimationRules.validCue(id, Phase.RELEASE, 0, end - release, 0), id + " valid release cue");
            check(AnimationRules.fadeTicks(id, Phase.RELEASE, 0, true) == 0, id + " on-time release not faded after contact");
            check(AnimationRules.fadeTicks(id, Phase.RELEASE, 6, true) == 1, id + " delayed seek shouldn't snap");
            var cancel = new TechniqueCastLifecycle(4, release, release + 5);
            check(cancel.interrupt(), id + " interrupt before release");
            for (int t = 0; t <= release; t++)
                check(cancel.tick(4) == TechniqueCastLifecycle.Event.NONE, id + " cancelled sign never yields contact");
            codec(new PoseAnimPayload(42, player, ++seq, id, Phase.WINDUP, 1, suspense, ramp), true);
            codec(new PoseAnimPayload(42, player, ++seq, id, Phase.RELEASE, 2, end - release, 0), true);
            String legacy = AnimationRules.legacyClip(id);
            check(!legacy.isEmpty() && AnimationRules.length(legacy) > 0, id + " older follower fallback");
        }
        for (var id : new String[]{"toad", "rabbit_escape", "max_elephant", "great_serpent", "round_deer", "piercing_ox", "mahoraga"}) {
            check(AnimationRules.renderClip(id).equals("ten_shadows") && AnimationRules.releaseFrame(id) == FixedWindup.TEN_SHADOWS.releaseTick(),
                id + " uses its legal shared hand sign and actual summoning beat");
            check(AnimationRules.view(id) == AnimationRules.View.BOTH_HANDS, id + " shows both hands");
            check(AnimationRules.legacyClip(id).equals("divine_dogs"), id + " stable legacy fallback");
        }
        check(AnimationRules.chargedReleaseClip("divergent_fist", true).equals("divergent_fist_max"), "Maximum echo specialized");
        check(AnimationRules.chargedReleaseClip("divergent_fist", false).equals("divergent_fist"), "normal echo unchanged");
        check(AnimationRules.chargedReleaseClip("red", true).equals("red"), "unrelated maximum stays on base");
        check(AnimationRules.releaseFrame("divergent_fist_max") == 1 &&
            MaximumCompanionProfiles.fist(18).delay() == 5, "distinct first/echo beats");
        check(AnimationRules.legacyClip("divergent_fist_max").equals("divergent_fist"), "legacy impact still decodes");
        check(AnimationRules.partialTick(Float.NaN) == 0 && AnimationRules.partialTick(Float.POSITIVE_INFINITY) == 0,
            "non-finite partial ticks do not reach interpolator");
        check(AnimationRules.partialTick(-.5f) == 0 && AnimationRules.partialTick(1.2f) == 1 &&
            AnimationRules.partialTick(.75f) == .75f, "partial normalized with valid fractions preserved");
        check(AnimationRules.clipFrame("red", Phase.RELEASE, 0, Float.NaN) == AnimationRules.releaseFrame("red"),
            "invalid age defaults to valid contact");
        codec(new PoseAnimPayload(42, player, 7, "red", Phase.RELEASE, 0, 17, 0), false);
        check(!PoseAnimPayload.ID.equals(PoseAnimPayload.Choreography.ID), "same wire layout on distinct negotiated channel");
        System.out.printf("PoseTimelineContractCheck PASS %d standalone animation timing/codec checks%n", checks);
    }
}
