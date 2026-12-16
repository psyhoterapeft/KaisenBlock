package com.cursedtech.client.render;

/** Visual interpolation only. Server steps count adaptations across all five phenomena. */
final class ShadowDial {
    private int step = -1;
    private float turnAt = Float.NEGATIVE_INFINITY;

    // There are eight sectors; a separate seal lights for the second lap (8..15).
    float angle(int trackedStep, float now) {
        int next = Math.clamp(trackedStep, 0, 15);
        if (next != step) {
            // Initial tracking, a new encounter or a skipped sequence: no invented history.
            turnAt = step >= 0 && next == step + 1 ? now : Float.NEGATIVE_INFINITY;
            step = next;
        }
        float t = Math.clamp((now - turnAt) / 6f, 0f, 1f);
        float start = (step - 1) & 7;
        return 45f * (t < 1f ? start + t * t * (3f - 2f * t) : (step & 7));
    }

    boolean lit(int sector) {
        return sector >= 0 && sector < (step & 7);
    }

    boolean secondLap() {
        return step >= 8;
    }
}
