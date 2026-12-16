package com.cursedtech.ability;

/** Existing post-release gameplay timings, independent of recovery or later casts. */
public final class ReleasedTimeline {
    public static final int DIVERGENT_DELAY = 8;
    public static final int DASH_TICKS = 9;
    public static final int BLUE_TICKS = 60;
    public static final int SHADOW_DURATION = 96;
    public static final int SHADOW_TRAIL_INTERVAL = 5;
    public static final int SHADOW_TRAIL_COUNT = SHADOW_DURATION / SHADOW_TRAIL_INTERVAL;
    public static final int COMBO_FINISH_DELAY = 19;
    private ReleasedTimeline() {}
    public static int comboFollowupDelay(int index) {
        if (index < 1 || index > 5) throw new IllegalArgumentException("Invalid combo follow-up");
        return 3 * index;
    }
}
