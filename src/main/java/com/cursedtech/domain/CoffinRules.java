package com.cursedtech.domain;

/** Shared, unit-testable timing and damage curve for Jogo's closed field. */
public final class CoffinRules {
    public static final int TYPE_ID = 4;
    public static final int COLOR = 0xFF7028;
    public static final double RADIUS = 18.0, AIM_RADIUS = 13.0;
    public static final int DURATION = 220, CAST_TICKS = 30, IGNITION_TICKS = 20;
    public static final int FIRST_PULSE = 32, PULSE_INTERVAL = 24;
    public static final int BURNOUT_TICKS = 36, RETRY_TICKS = 60, WORLD_CAP = 2;

    private CoffinRules() {}

    public static boolean aimable(int phase, double squaredDistance) {
        return phase == 3 && squaredDistance >= 0 && squaredDistance <= AIM_RADIUS * AIM_RADIUS;
    }

    /** Slight animation movement is fine, but a displaced boss cannot close the old marked site. */
    public static boolean sealable(double squaredDrift) {
        return squaredDrift >= 0 && squaredDrift <= 2.75 * 2.75;
    }

    public static boolean armed(int age) { return age >= IGNITION_TICKS && age < DURATION; }
    public static int pulseIndex(int age) {
        return age < FIRST_PULSE ? 0 : (Math.min(age, DURATION - 1) - FIRST_PULSE) / PULSE_INTERVAL + 1;
    }
    public static int pulseAge(int age) {
        return age < FIRST_PULSE ? PULSE_INTERVAL : (age - FIRST_PULSE) % PULSE_INTERVAL;
    }
    public static boolean pulses(int age) { return armed(age) && pulseAge(age) == 0; }
    public static float pulseDamage(int age) {
        return 2.5f + .3f * Math.max(0, pulseIndex(age) - 1);
    }
    public static float heat(float age) { return Math.clamp((age - IGNITION_TICKS) / 140f, 0f, 1f); }
    public static float enhancement(boolean enclosed) { return enclosed ? 1.22f : 1f; }
}
