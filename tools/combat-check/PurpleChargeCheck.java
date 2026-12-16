import com.cursedtech.ability.PurpleChargeProfile;

public class PurpleChargeCheck {
    private static int checks;
    private static void check(boolean ok, String name) {
        if (!ok) throw new AssertionError(name);
        checks++;
        System.out.println("PASS " + name);
    }
    private static boolean near(double a, double b) { return Math.abs(a - b) < 0.0001; }
    public static void main(String[] args) {
        var min = PurpleChargeProfile.fromTicks(12);
        check(near(min.damage(), 34.0), "minimum charge damage");
        check(near(min.radius(), 2.2), "minimum charge radius");
        check(near(min.speed(), 1.2), "minimum charge speed");
        var full = PurpleChargeProfile.fromTicks(31);
        check(near(full.damage(), 52.0), "full charge preserves old damage");
        check(near(full.radius(), 2.9), "full charge preserves old radius");
        check(near(full.speed(), 1.5), "full charge preserves old speed");
        var middle = PurpleChargeProfile.fromTicks(21);
        check(middle.damage() > min.damage() && middle.damage() < full.damage(), "partial charge scales damage");
        check(middle.radius() > min.radius() && middle.radius() < full.radius(), "partial charge scales radius");
        check(middle.speed() > min.speed() && middle.speed() < full.speed(), "partial charge scales speed");
        var under = PurpleChargeProfile.fromTicks(0);
        var over = PurpleChargeProfile.fromTicks(999);
        check(near(under.damage(), min.damage()), "charge below minimum clamps");
        check(near(over.damage(), full.damage()), "charge above maximum clamps");

        var maximumMin = PurpleChargeProfile.fromTicks(Integer.MIN_VALUE, true);
        var maximumFull = PurpleChargeProfile.fromTicks(Integer.MAX_VALUE, true);
        check(PurpleChargeProfile.MAXIMUM_MIN_TICKS == 20 && PurpleChargeProfile.MAXIMUM_MAX_TICKS == 31,
            "maximum charge bounds");
        check(PurpleChargeProfile.MAXIMUM_MAX_TICKS <= PurpleChargeProfile.MAX_TICKS,
            "maximum charge ends by the shared release keyframe");
        check(maximumMin.equals(new PurpleChargeProfile(56f, 3.05f, 1.55)), "maximum lower clamp");
        check(maximumFull.equals(new PurpleChargeProfile(68f, 3.45f, 1.75)), "maximum upper clamp");
        for (int tick = 21; tick <= 31; tick++) {
            var previous = PurpleChargeProfile.fromTicks(tick - 1, true);
            var current = PurpleChargeProfile.fromTicks(tick, true);
            check(current.damage() > previous.damage() && current.radius() > previous.radius()
                && current.speed() > previous.speed(), "maximum output increases at tick " + tick);
        }
        check(PurpleChargeProfile.fromTicks(31, false).equals(full), "regular mode retains full charge output");
        System.out.println("PASS " + checks + " checks");
    }
}
