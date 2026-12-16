package com.cursedtech.combat;

/** Pure geometry and strength rules for technique clashes. */
public final class TechniqueClashRules {
    public enum Outcome { FIRST_WINS, SECOND_WINS, DRAW }
    public record Closest(double distanceSquared, double firstT, double secondT, double x, double y, double z) {}
    public record Result(Outcome outcome, float remainingPower) {}

    private static final double EPSILON = 1.0E-12;
    private static final float MIN_TIE_POWER = 2f;
    private static final float TIE_FRACTION = 0.12f;
    private static final float MIN_SCALE = 0.35f;

    private TechniqueClashRules() {}

    /** Minimum separation of two tick segments at the same normalized time t. */
    public static Closest closest(
        double ax0, double ay0, double az0, double ax1, double ay1, double az1,
        double bx0, double by0, double bz0, double bx1, double by1, double bz1
    ) {
        double adx = ax1 - ax0, ady = ay1 - ay0, adz = az1 - az0;
        double bdx = bx1 - bx0, bdy = by1 - by0, bdz = bz1 - bz0;
        double rx = ax0 - bx0, ry = ay0 - by0, rz = az0 - bz0;
        double dx = adx - bdx, dy = ady - bdy, dz = adz - bdz;
        double denominator = dot(dx, dy, dz, dx, dy, dz);
        double t = denominator > EPSILON ? clamp(-dot(rx, ry, rz, dx, dy, dz) / denominator) : 0;

        double pax = ax0 + adx * t, pay = ay0 + ady * t, paz = az0 + adz * t;
        double pbx = bx0 + bdx * t, pby = by0 + bdy * t, pbz = bz0 + bdz * t;
        double sx = pax - pbx, sy = pay - pby, sz = paz - pbz;
        return new Closest(sx * sx + sy * sy + sz * sz, t, t,
            (pax + pbx) * 0.5, (pay + pby) * 0.5, (paz + pbz) * 0.5);
    }

    public static boolean intersects(Closest closest, double radius) {
        return closest != null && Double.isFinite(closest.distanceSquared()) && Double.isFinite(radius)
            && radius >= 0 && closest.distanceSquared() <= radius * radius;
    }

    /** First distance along an instantaneous line that enters a projectile's contact sphere. */
    public static double firstLineContact(double length, double projection, double perpendicularSquared,
                                          double radius) {
        if (!Double.isFinite(length) || !Double.isFinite(projection) || !Double.isFinite(perpendicularSquared)
            || !Double.isFinite(radius) || length <= 0 || perpendicularSquared < 0 || radius < 0)
            return Double.POSITIVE_INFINITY;
        double halfChordSquared = radius * radius - perpendicularSquared;
        if (halfChordSquared < 0) return Double.POSITIVE_INFINITY;
        double halfChord = Math.sqrt(halfChordSquared);
        double entry = Math.max(0, projection - halfChord);
        return projection + halfChord >= 0 && entry <= length ? entry : Double.POSITIVE_INFINITY;
    }

    public static float linePower(float initialPower, float remainingPower, double contactDistance,
                                  double targetDistance) {
        return targetDistance < contactDistance ? initialPower : remainingPower;
    }

    /** Keep the final terrain sphere on the near side of a contact that stops the line. */
    public static double lineTerrainEnd(double reach, double terrainRadius, boolean stoppedAtClash) {
        return stoppedAtClash ? Math.max(0, reach - terrainRadius) : reach;
    }

    public static boolean canClashOwners(boolean hasBothOwners, boolean sameOwner, boolean allied) {
        return hasBothOwners && !sameOwner && !allied;
    }

    public static boolean pairAvailable(long tick, long firstClashTick, long secondClashTick) {
        return tick != firstClashTick && tick != secondClashTick;
    }

    /** Apply a clash speed penalty only after the tick in which the clash was resolved. */
    public static boolean speedChangeDue(long clashTick, long currentTick) {
        return clashTick != Long.MIN_VALUE && currentTick > clashTick;
    }

    public static float scaleAfterClash(float oldScale, float oldPower, float remainingPower) {
        if (!Float.isFinite(oldScale) || !Float.isFinite(oldPower) || !Float.isFinite(remainingPower)
            || oldPower <= 0 || remainingPower <= 0) return MIN_SCALE;
        float ratio = clamp(remainingPower / oldPower);
        return Math.max(MIN_SCALE, oldScale * (float) Math.sqrt(ratio));
    }

    public static float speedMultiplier(float oldPower, float remainingPower) {
        if (!Float.isFinite(oldPower) || !Float.isFinite(remainingPower) || oldPower <= 0 || remainingPower <= 0)
            return 0.85f;
        return 0.85f + 0.15f * clamp(remainingPower / oldPower);
    }

    public static Result resolve(float first, float second) {
        if (!Float.isFinite(first) || !Float.isFinite(second) || first <= 0 || second <= 0)
            return new Result(Outcome.DRAW, 0);
        float difference = Math.abs(first - second);
        float tieThreshold = Math.max(MIN_TIE_POWER, Math.max(first, second) * TIE_FRACTION);
        if (difference <= tieThreshold) return new Result(Outcome.DRAW, 0);
        return first > second
            ? new Result(Outcome.FIRST_WINS, difference)
            : new Result(Outcome.SECOND_WINS, difference);
    }

    private static double dot(double ax, double ay, double az, double bx, double by, double bz) {
        return ax * bx + ay * by + az * bz;
    }

    private static double clamp(double value) {
        return Math.max(0, Math.min(1, value));
    }

    private static float clamp(float value) {
        return Math.max(0, Math.min(1, value));
    }
}
