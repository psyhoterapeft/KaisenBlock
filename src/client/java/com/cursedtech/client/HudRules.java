package com.cursedtech.client;

import com.cursedtech.client.screen.UiLayout.Rect;

/** Client presentation only. The server still validates all casts, collisions and sure-hits. */
public final class HudRules {
    private HudRules() {}

    public enum Reason { NONE, MAXIMUM, LOCK, COOLDOWN, ENERGY }

    public static Reason reason(boolean invalidMaximum, int lock, int cooldown, float balance, int price, boolean creative) {
        if (invalidMaximum) return Reason.MAXIMUM;
        if (lock > 0) return Reason.LOCK;
        if (cooldown > 0) return Reason.COOLDOWN;
        if (!creative && !(balance >= price)) return Reason.ENERGY;
        return Reason.NONE;
    }

    /** Keep two independent columns even at 640x480 with vanilla GUI scale 2. */
    public static float scale(int width, int height, float requested) {
        return Math.max(.5f, Math.min(requested, Math.min(width/320f, height/208f)));
    }

    /** Hold for 14 ticks, then ease to the compact strip. Snapshot age prevents replay on resync. */
    public static float intro(float age, boolean permitted) {
        if (!permitted || age < 0 || age >= 36) return 0;
        float t = Math.clamp((age - 14f) / 22f, 0f, 1f);
        return 1f - t * t * (3f - 2f * t);
    }

    public static Rect banner(int sw, int sh, boolean panel, boolean clash, boolean effects, float intro) {
        int left = panel ? 162 : 4;
        int w = Math.max(0, Math.min(sw - left - 4, 208 + Math.round(100 * intro)));
        int h = 35 + (clash ? 11 : 0) + Math.round(12 * intro);
        // Keep the first vanilla boss row clear, including at the smallest mod HUD scale.
        int top = effects ? 71 : 30;
        int y = Math.max(3, Math.min(top, sh / 2 - h - 12));
        return new Rect(Math.max(left, (sw - w) / 2), y, w, h);
    }

    /** Whole blocks to travel radially. The precise Shrine boundary itself is still dangerous. */
    public static int edgeBlocks(double signedEdge) {
        return signedEdge <= 0 ? (int)Math.floor(-signedEdge) + 1 : (int)Math.ceil(signedEdge);
    }

    /** The same strict sphere intersection as DomainEngine.overlap, not a local damage prediction. */
    public static boolean overlap(double dx, double dy, double dz, double a, double b) {
        double r = a + b;
        return a > 0 && b > 0 && dx*dx + dy*dy + dz*dz < r*r;
    }
}
