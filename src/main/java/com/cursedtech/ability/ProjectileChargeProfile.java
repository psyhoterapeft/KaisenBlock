package com.cursedtech.ability;

/** Server-owned partial/full projectile output; impact profiles remain unchanged. */
public record ProjectileChargeProfile(int minTicks, int maxTicks, Output minimum, Output maximum) {
    public record Output(float damage, float scale, double speed) {}

    public static final ProjectileChargeProfile RED = new ProjectileChargeProfile(6, 11,
        new Output(12f, .9f, 2.0), new Output(16f, 1.16f, 2.4));
    public static final ProjectileChargeProfile FUGA = new ProjectileChargeProfile(10, 21,
        new Output(16f, 1.45f, 2.1), new Output(24f, 1.95f, 2.6));

    public static final ProjectileChargeProfile MAXIMUM_RED = new ProjectileChargeProfile(10, 22,
        new Output(19f, 1.25f, 2.4), new Output(26f, 1.65f, 2.8));
    public static final ProjectileChargeProfile MAXIMUM_FUGA = new ProjectileChargeProfile(16, 34,
        new Output(27f, 2.05f, 2.25), new Output(38f, 2.65f, 2.85));

    public Output at(int ticks) {
        if (ticks <= minTicks) return minimum;
        if (ticks >= maxTicks) return maximum;
        double t = (ticks - minTicks) / (double)(maxTicks - minTicks);
        return new Output((float)(minimum.damage + (maximum.damage - minimum.damage) * t),
            (float)(minimum.scale + (maximum.scale - minimum.scale) * t),
            minimum.speed + (maximum.speed - minimum.speed) * t);
    }

    public ChargeSpec spec() { return new ChargeSpec(minTicks, maxTicks); }
}
