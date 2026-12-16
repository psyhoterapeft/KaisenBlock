package com.cursedtech.domain;

/** Pure geometry and pressure policy for overlapping domain spheres. */
public final class DomainClashRules {
    private DomainClashRules() {}

    /** Fraction of the smaller sphere covered by the intersection of two spheres. */
    public static double overlapFraction(double a, double b, double distance) {
        if (!Double.isFinite(a) || !Double.isFinite(b) || !Double.isFinite(distance)
            || a <= 0 || b <= 0 || distance < 0) return 0;
        double sum = a + b;
        if (distance >= sum) return 0;
        double difference = Math.abs(a - b);
        if (distance <= difference) return 1;
        double cap = sum - distance;
        double numerator = cap * cap * (distance * distance + 2 * distance * sum - 3 * difference * difference);
        double denominator = 16 * distance * Math.pow(Math.min(a, b), 3);
        if (!(denominator > 0) || !Double.isFinite(numerator)) return 0;
        return Math.max(0, Math.min(1, numerator / denominator));
    }

    /** OPEN attackers can erode a CLOSED barrier; an OPEN domain has no barrier HP of its own. */
    public static float barrierPressure(boolean attackerHasBarrier, boolean defenderHasBarrier,
                                        float rawPressure, double overlapFraction) {
        if (!defenderHasBarrier || !Float.isFinite(rawPressure) || rawPressure <= 0
            || !Double.isFinite(overlapFraction) || overlapFraction <= 0) return 0;
        double overlap = Math.max(0, Math.min(1, overlapFraction));
        double mode = attackerHasBarrier ? 1.0 : DomainBalance.OPEN_CLASH_MULTIPLIER;
        return (float) (rawPressure * overlap * mode * DomainBalance.CLASH_STEP_SCALE);
    }
}
