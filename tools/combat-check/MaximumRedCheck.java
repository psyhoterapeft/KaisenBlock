import com.cursedtech.ability.ProjectileChargeProfile;

public final class MaximumRedCheck {
    public static void main(String[] args) {
        var regular = ProjectileChargeProfile.RED;
        require(regular.minTicks() == 6 && regular.maxTicks() == 11, "regular charge");
        require(regular.at(6).equals(new ProjectileChargeProfile.Output(12f, .9f, 2.0)), "regular minimum");
        require(regular.at(11).equals(new ProjectileChargeProfile.Output(16f, 1.16f, 2.4)), "regular maximum");

        var maximum = ProjectileChargeProfile.MAXIMUM_RED;
        require(maximum.spec().minTicks() == 10 && maximum.spec().maxTicks() == 22, "maximum charge");
        require(maximum.at(Integer.MIN_VALUE).equals(new ProjectileChargeProfile.Output(19f, 1.25f, 2.4)),
            "minimum clamp");
        require(maximum.at(Integer.MAX_VALUE).equals(new ProjectileChargeProfile.Output(26f, 1.65f, 2.8)),
            "maximum clamp");
        for (int tick = 11; tick <= 22; tick++) {
            var previous = maximum.at(tick - 1);
            var current = maximum.at(tick);
            require(current.damage() > previous.damage(), "damage rises with charge");
            require(current.scale() > previous.scale(), "scale rises with charge");
            require(current.speed() > previous.speed(), "speed rises with charge");
        }
        System.out.println("MaximumRedCheck passed");
    }

    private static void require(boolean condition, String name) {
        if (!condition) throw new AssertionError(name);
    }
}
