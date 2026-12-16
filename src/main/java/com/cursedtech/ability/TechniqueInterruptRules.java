package com.cursedtech.ability;

/** Pure gate for interrupting a preparing cast after a confirmed hostile hit. */
public final class TechniqueInterruptRules {
    private TechniqueInterruptRules() {}

    public static boolean shouldInterrupt(boolean applied, boolean blocked, boolean hostile) {
        return applied && !blocked && hostile;
    }
}
