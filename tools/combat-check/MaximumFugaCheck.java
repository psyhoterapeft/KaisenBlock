import com.cursedtech.ability.ProjectileChargeProfile;

public final class MaximumFugaCheck {
    public static void main(String[] args) {
        var profile = ProjectileChargeProfile.MAXIMUM_FUGA;
        require(profile.minTicks() == 16 && profile.maxTicks() == 34);
        require(profile.at(Integer.MIN_VALUE).equals(new ProjectileChargeProfile.Output(27f, 2.05f, 2.25)));
        require(profile.at(Integer.MAX_VALUE).equals(new ProjectileChargeProfile.Output(38f, 2.65f, 2.85)));
        for (int i = 17; i <= 34; i++) {
            var previous = profile.at(i - 1);
            var current = profile.at(i);
            require(current.damage() > previous.damage());
            require(current.scale() > previous.scale());
            require(current.speed() > previous.speed());
        }
        var regular = ProjectileChargeProfile.FUGA;
        require(regular.minTicks() == 10 && regular.maxTicks() == 21);
        require(regular.at(10).equals(new ProjectileChargeProfile.Output(16f, 1.45f, 2.1)));
        require(regular.at(21).equals(new ProjectileChargeProfile.Output(24f, 1.95f, 2.6)));
        System.out.println("MaximumFugaCheck passed");
    }

    private static void require(boolean condition) {
        if (!condition) throw new AssertionError("Unexpected Fuga profile");
    }
}
