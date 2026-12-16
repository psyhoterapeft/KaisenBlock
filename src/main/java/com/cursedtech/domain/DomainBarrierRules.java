package com.cursedtech.domain;

/** Pure policy for physical barrier intersections and damage authorization. */
public final class DomainBarrierRules {
    private DomainBarrierRules() {}

    public static boolean blocksSegment(boolean hasBarrier, double crossing) {
        return hasBarrier && Double.isFinite(crossing) && crossing >= 0 && crossing <= 1;
    }

    public static boolean canDamage(boolean hasBarrier, boolean attackerAllied,
                                    float amount, boolean pierce) {
        return hasBarrier && !attackerAllied
            && (pierce || (Float.isFinite(amount) && amount > 0));
    }
}
