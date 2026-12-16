package com.cursedtech.ability;

/** Server-owned contact primers. Disconnected/replaced techniques cannot prime new casts. */
public final class FurnaceRules {
    public static final int WINDOW_TICKS = 480;
    public enum Primer { DISMANTLE, CLEAVE }

    public static final class Window {
        private long generation;
        private long dismantle = Long.MIN_VALUE, cleave = Long.MIN_VALUE;

        public long lease() { return generation; }
        public boolean mark(Primer primer, long now, long lease) {
            if (lease != generation || now < 0 || primer == null) return false;
            if (primer == Primer.DISMANTLE) dismantle = Math.max(dismantle, now);
            else cleave = Math.max(cleave, now);
            return true;
        }
        private static boolean fresh(long now, long at) {
            return at >= 0 && now >= at && now - at < WINDOW_TICKS;
        }
        public boolean ready(long now) { return fresh(now, dismantle) && fresh(now, cleave); }
        public boolean consume(long now, long lease) {
            if (generation != lease || !ready(now)) return false;
            clear();
            return true;
        }
        public void clear() {
            dismantle = cleave = Long.MIN_VALUE;
            generation++;
        }
    }

    /** Power, impact and victim must all stay in the same live Shrine as the launch. */
    public static float shrineBonus(float damage, int launch, int impact, int victim) {
        return launch != 0 && launch == impact && launch == victim && Float.isFinite(damage) && damage > 0
            ? Math.min(damage * .15f, 3f) : 0f;
    }

    private FurnaceRules() {}
}
