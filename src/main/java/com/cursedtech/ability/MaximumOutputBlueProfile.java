package com.cursedtech.ability;

/** Charge-scaled output profile for Gojo's Maximum Output: Blue. */
public record MaximumOutputBlueProfile(double pullRadius, float burstRadius, int durationTicks,
                                       float coreDamage, float burstDamage, double pullMultiplier) {
    public static final int ENERGY_COST = 72;
    public static final int COOLDOWN_TICKS = 360;
    public static final int RECOVERY_TICKS = 14;
    public static final int MIN_CHARGE_TICKS = 12;
    public static final int MAX_CHARGE_TICKS = 24;

    public static MaximumOutputBlueProfile fromTicks(int chargeTicks) {
        int clamped = Math.max(MIN_CHARGE_TICKS, Math.min(MAX_CHARGE_TICKS, chargeTicks));
        double t = (clamped - MIN_CHARGE_TICKS) / (double) (MAX_CHARGE_TICKS - MIN_CHARGE_TICKS);
        return new MaximumOutputBlueProfile(
            12.0 + 2.0 * t,
            (float) (5.8 + 0.7 * t),
            (int) Math.round(68 + 12 * t),
            (float) (5.0 + 1.0 * t),
            (float) (11.0 + 3.0 * t),
            1.15 + 0.15 * t
        );
    }
}
