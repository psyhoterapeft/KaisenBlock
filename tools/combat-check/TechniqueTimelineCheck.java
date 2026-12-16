import com.cursedtech.vfx.TechniqueTimeline;
import com.cursedtech.vfx.TechniqueTimeline.Phase;
import com.cursedtech.vfx.TechniqueTimeline.Plan;
import com.cursedtech.vfx.TechniqueTimeline.Route;
import java.util.*;

public final class TechniqueTimelineCheck {
    private static void must(boolean condition, String reason) {
        if (!condition) throw new AssertionError(reason);
    }
    public static void main(String[] args) {
        Set<String> ids = new HashSet<>();
        Set<String> signatures = new HashSet<>();
        int count = 0;
        for (Plan p : Plan.values()) {
            must(ids.add(p.id), "duplicate ability " + p.id);
            must(signatures.add(p.shape + "/" + p.color + "/" + p.flair), "identical effects");
            must(p.route(Phase.RELEASE) != Route.ABSENT, "no release " + p.id);
            must(p.route(Phase.DISSIPATION) != Route.ABSENT && p.route(Phase.TRACE) != Route.ABSENT, "incomplete end " + p.id);
            for (Phase phase : Phase.values()) {
                var stage = TechniqueTimeline.Stage.decode(TechniqueTimeline.tag(p, phase));
                must(stage != null && stage.plan() == p && stage.phase() == phase, "bad packed phase " + p.id);
                if (p.route(phase) == Route.OVERLAY) count++;
            }
        }
        must(ids.size() == 32, "not all roster slots, brief Void and seven Ten Shadows forms");
        for (String kind : new String[]{"toad", "rabbit_escape", "max_elephant", "great_serpent", "round_deer", "piercing_ox", "mahoraga"})
            must(TechniqueTimeline.plan("ten_shadows:" + kind).route(Phase.RELEASE) == Route.OVERLAY, "summon variant missing");
        must(Plan.TEN_SHADOWS.route(Phase.RELEASE) == Route.NATIVE, "generic release doubled the selected form");
        must(Plan.BLINK.route(Phase.TRAVEL) == Route.ABSENT && Plan.CLEAVE.route(Phase.TRAVEL) == Route.ABSENT,
            "invented projectile for teleport or contact");
        must(Plan.FUGA.route(Phase.CHARGE) == Route.OVERLAY && Plan.FUGA.route(Phase.TRAVEL) == Route.NATIVE,
             "loss of charged projectile support");
        must(Plan.WORLD_SLASH.route(Phase.PREPARATION) == Route.NATIVE && Plan.WORLD_SLASH.route(Phase.TRAVEL) == Route.ABSENT,
            "lost WCS authoritative cue / instant line");
        for (int tag : new int[]{0, 0xFF000000, 0x545600FF, 0x5456FF00, -1})
            must(TechniqueTimeline.Stage.decode(tag) == null, "foreign or malformed tag");
        for (int max = 4; max <= 96; max++) {
            int pulses = 0;
            for (int t = 0; t <= max; t++) if (TechniqueTimeline.chargePulse(t, max)) pulses++;
            must(pulses <= 2 && pulses >= 1, "bandwidth or missing charge");
        }
        var dissipate = TechniqueTimeline.sample(Plan.FUGA, Phase.CONTACT, .52);
        var trace = TechniqueTimeline.sample(Plan.FUGA, Phase.CONTACT, .91);
        must(dissipate.phase() == Phase.DISSIPATION && trace.phase() == Phase.TRACE && trace.alpha() < dissipate.alpha(),
            "impact/residue not visibly distinct");
        var instant = TechniqueTimeline.sample(Plan.BLINK, Phase.RELEASE, .85);
        must(instant.phase() == Phase.TRACE && instant.alpha() > 0, "missing instant residual");
        System.out.printf("TechniqueTimelineCheck PASS plans=%d phases=%d overlayRoutes=%d%n", ids.size(), Phase.values().length, count);
    }
}
