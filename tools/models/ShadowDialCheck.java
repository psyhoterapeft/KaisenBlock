package com.cursedtech.client.render;

/** Standalone check with no game classes. */
public final class ShadowDialCheck {
    private static void near(float v, float expected) {
        if (Math.abs(v - expected) > .0001f || !Float.isFinite(v))
            throw new AssertionError(v + " != " + expected);
    }
    public static void main(String[] args) {
        ShadowDial a = new ShadowDial(), b = new ShadowDial();
        near(a.angle(7, 100), 315f); // tracking starts mid-encounter
        near(b.angle(1, 0), 45f);
        near(a.angle(8, 102), 315f); // never reverse 315 degrees across zero
        near(a.angle(8, 105), 337.5f);
        near(a.angle(8, 105), 337.5f); // duplicate render pass
        near(a.angle(8, 108) % 360, 0);
        near(a.angle(9, 111), 0);
        near(a.angle(9, 117), 45f);
        near(b.angle(1, 100), 45f);
        near(a.angle(2, 118), 90f); // count reset
        near(a.angle(6, 125), 270f); // missed multiple steps while culled
        near(a.angle(-1, 144), 0f);
        for (int step = 0; step < 16; step++) {
            a.angle(step, 150 + 10 * step);
            int lamps = 0;
            for (int i = 0; i < 8; i++) if (a.lit(i)) lamps++;
            if (lamps + (a.secondLap() ? 8 : 0) != step)
                throw new AssertionError("incorrect visible count for " + step);
        }
        System.out.println("SHADOW_DIAL_PASS");
    }
}
