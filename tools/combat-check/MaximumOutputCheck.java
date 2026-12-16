import com.cursedtech.ability.MaximumOutputBlueProfile;
import com.cursedtech.ability.MaximumOutputInputRules;

public class MaximumOutputCheck {
    private static int checks;
    private static void check(boolean ok, String name) {
        if (!ok) throw new AssertionError(name);
        checks++;
    }
    private static boolean near(double a, double b) { return Math.abs(a - b) < 0.0001; }

    public static void main(String[] args) {
        check(MaximumOutputBlueProfile.ENERGY_COST == 72, "maximum output energy cost");
        check(MaximumOutputBlueProfile.COOLDOWN_TICKS == 360, "maximum output cooldown");
        check(MaximumOutputBlueProfile.RECOVERY_TICKS == 14, "maximum output recovery");
        var min = MaximumOutputBlueProfile.fromTicks(12);
        check(near(min.pullRadius(), 12.0), "minimum pull radius");
        check(near(min.burstRadius(), 5.8), "minimum burst radius");
        check(min.durationTicks() == 68, "minimum duration");
        check(near(min.coreDamage(), 5.0), "minimum core damage");
        check(near(min.burstDamage(), 11.0), "minimum burst damage");
        check(near(min.pullMultiplier(), 1.15), "minimum pull multiplier");
        check(min.pullRadius() > 10.25, "minimum maximum-output radius exceeds ordinary Blue");
        check(min.burstRadius() > 5.2, "minimum maximum-output burst exceeds ordinary Blue");
        check(min.durationTicks() > 60, "minimum maximum-output duration exceeds ordinary Blue");
        check(min.coreDamage() > 4.0, "minimum maximum-output core damage exceeds ordinary Blue");
        check(min.burstDamage() > 8.0, "minimum maximum-output burst damage exceeds ordinary Blue");
        check(min.pullMultiplier() > 1.0, "maximum-output pull is stronger than ordinary Blue");

        var max = MaximumOutputBlueProfile.fromTicks(24);
        check(near(max.pullRadius(), 14.0), "maximum pull radius");
        check(near(max.burstRadius(), 6.5), "maximum burst radius");
        check(max.durationTicks() == 80, "maximum duration");
        check(near(max.coreDamage(), 6.0), "maximum core damage");
        check(near(max.burstDamage(), 14.0), "maximum burst damage");
        check(near(max.pullMultiplier(), 1.30), "maximum pull multiplier");

        var middle = MaximumOutputBlueProfile.fromTicks(18);
        check(near(middle.pullRadius(), 13.0), "midpoint pull radius");
        check(near(middle.burstRadius(), 6.15), "midpoint burst radius");
        check(middle.durationTicks() == 74, "midpoint duration");
        check(near(middle.coreDamage(), 5.5), "midpoint core damage");
        check(near(middle.burstDamage(), 12.5), "midpoint burst damage");
        check(near(middle.pullMultiplier(), 1.225), "midpoint pull multiplier");
        check(min.equals(MaximumOutputBlueProfile.fromTicks(-1)), "lower charge clamps");
        check(max.equals(MaximumOutputBlueProfile.fromTicks(200)), "upper charge clamps");

        var previous = min;
        for (int ticks = 13; ticks <= 24; ticks++) {
            var current = MaximumOutputBlueProfile.fromTicks(ticks);
            check(current.pullRadius() > previous.pullRadius(), "pull radius monotonic");
            check(current.burstRadius() > previous.burstRadius(), "burst radius monotonic");
            check(current.durationTicks() > previous.durationTicks(), "duration monotonic");
            check(current.coreDamage() > previous.coreDamage(), "core damage monotonic");
            check(current.burstDamage() > previous.burstDamage(), "burst damage monotonic");
            check(current.pullMultiplier() > previous.pullMultiplier(), "pull multiplier monotonic");
            previous = current;
        }

        check(MaximumOutputInputRules.resolve(false, false, false) == MaximumOutputInputRules.Mode.INSTANT,
            "ordinary instant cast remains instant");
        check(MaximumOutputInputRules.resolve(false, false, true) == MaximumOutputInputRules.Mode.CHARGED,
            "ordinary charged cast remains charged");
        check(MaximumOutputInputRules.resolve(false, true, false) == MaximumOutputInputRules.Mode.INSTANT,
            "maximum profile does not change ordinary cast");
        check(MaximumOutputInputRules.resolve(true, true, false) == MaximumOutputInputRules.Mode.MAXIMUM_OUTPUT,
            "modifier selects supported maximum output");
        check(MaximumOutputInputRules.resolve(true, true, true) == MaximumOutputInputRules.Mode.MAXIMUM_OUTPUT,
            "maximum output takes priority when both modes exist");
        check(MaximumOutputInputRules.resolve(true, false, false) == MaximumOutputInputRules.Mode.UNAVAILABLE,
            "unsupported modifier is rejected");
        check(MaximumOutputInputRules.resolve(true, false, true) == MaximumOutputInputRules.Mode.UNAVAILABLE,
            "unsupported modifier never falls through to normal charge");
        check(MaximumOutputInputRules.resolveSelection(false, true, false, true)
            == MaximumOutputInputRules.Mode.MAXIMUM_OUTPUT, "active maximum hold survives modifier release");
        check(MaximumOutputInputRules.resolveSelection(false, false, true, false)
            == MaximumOutputInputRules.Mode.CHARGED, "hovering another ability exits previous maximum mode");
        check(MaximumOutputInputRules.resolveSelection(false, false, false, true)
            == MaximumOutputInputRules.Mode.INSTANT, "stale maximum hold cannot outlive its profile");

        System.out.println("PASS " + checks + " checks");
    }
}
