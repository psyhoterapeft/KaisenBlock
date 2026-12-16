package com.cursedtech.domain;

/** Short alternate of Unlimited Void, sharing its original slot and cooldown. */
public final class BriefVoidRules {
    public static final int ACTIVE_TICKS = 4;
    public static final int PULSE_TICK = 1;
    public static final double RADIUS = 11;
    public static final float PULSE_DAMAGE = 2f;
    public static final int STAGGER_TICKS = 8;
    public static final int STARTUP_TICKS = 6;
    public static final int RECOVERY_TICKS = 17;
    public static final int COST = 110;
    /** Before the shared Void PvP minimum, as for the normal slot. */
    public static final int COOLDOWN = 1800;

    private BriefVoidRules() {}
}
