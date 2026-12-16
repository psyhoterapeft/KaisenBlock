package com.cursedtech.ability;

/** Server-side projectile output for Purple in both charge modes. */
public record PurpleChargeProfile(float damage, float radius, double speed) {
    public static final int MIN_TICKS = 12;
    public static final int MAX_TICKS = 31;
    public static final int MAXIMUM_MIN_TICKS = 20;
    // Both modes use the same animation release keyframe.
    public static final int MAXIMUM_MAX_TICKS = MAX_TICKS;
    public static final int MAXIMUM_RECOVERY_TICKS = 52;

    public static PurpleChargeProfile fromTicks(int chargeTicks) {
        return fromTicks(chargeTicks, false);
    }

    public static PurpleChargeProfile fromTicks(int chargeTicks, boolean maximumOutput) {
        double progress = progress(chargeTicks, maximumOutput);
        if (maximumOutput) {
            return new PurpleChargeProfile(
                (float) (56.0 + 12.0 * progress),
                (float) (3.05 + 0.4 * progress),
                1.55 + 0.2 * progress
            );
        }
        return new PurpleChargeProfile(
            (float) (34.0 + 18.0 * progress),
            (float) (2.2 + 0.7 * progress),
            1.2 + 0.3 * progress
        );
    }

    static double progress(int chargeTicks, boolean maximumOutput) {
        int min = maximumOutput ? MAXIMUM_MIN_TICKS : MIN_TICKS;
        int max = maximumOutput ? MAXIMUM_MAX_TICKS : MAX_TICKS;
        int clamped = Math.max(min, Math.min(max, chargeTicks));
        return (clamped - min) / (double) (max - min);
    }
}
