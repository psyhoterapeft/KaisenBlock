package com.cursedtech.client.fx;

/** Visual-only rules; no world queries and no authority over domain damage or collision. */
public final class ShrineVisualRules {
    public static final int TYPE = 1; // Existing DomainManager.Type.SHRINE network slot.
    private static final int FADE_IN_TICKS = 24;
    private static final int FADE_OUT_TICKS = 18;

    private ShrineVisualRules() {}

    public static boolean isLiveShrine(int type, boolean barrier, int remaining) {
        return type == TYPE && !barrier && remaining > 0;
    }

    public static boolean inside(double x, double y, double z, double radius) {
        return radius > 0 && x * x + y * y + z * z <= radius * radius;
    }

    public static double distanceToEdge(double x, double y, double z, double radius) {
        return Math.sqrt(x * x + y * y + z * z) - radius;
    }

    /** One envelope per dimension, not one full-world effect per overlapping Shrine. */
    public static final class Atmosphere {
        private int remaining;
        private float before;
        private float strength;

        public void snapshot(int remaining, int openedForTicks) {
            this.remaining = Math.max(0, remaining);
            // A late viewer starts on the ongoing timeline; a live cast enters at zero.
            if (this.remaining > 0 && strength == 0f && before == 0f) {
                before = strength = clamp01(openedForTicks / (float) FADE_IN_TICKS);
            }
        }

        public void tick() {
            before = strength;
            if (remaining > 0) {
                remaining--;
                strength = Math.min(1f, strength + 1f / FADE_IN_TICKS);
            } else {
                strength = Math.max(0f, strength - 1f / FADE_OUT_TICKS);
            }
        }

        public float strength(float delta) {
            float t = clamp01(delta);
            float fraction = before + (strength - before) * t;
            return fraction * fraction * (3 - 2 * fraction);
        }

        public void clear() {
            remaining = 0;
            before = strength = 0f;
        }
    }

    private static float clamp01(float value) {
        return Math.max(0f, Math.min(1f, value));
    }

    /** Dashed great-circle guides; every vertex lies on the real spherical radius after scaling. */
    public static float[] buildBoundary(boolean detailed) {
        int rings = detailed ? 4 : 3;
        int segments = detailed ? 72 : 48;
        float[] vertices = new float[rings * (segments * 2 / 3) * 12];
        int i = 0;
        for (int ring = 0; ring < rings; ring++) {
            double yaw = ring == 0 ? 0 : (ring - 1) * Math.PI / (rings - 1);
            double cosYaw = Math.cos(yaw), sinYaw = Math.sin(yaw);
            for (int segment = 0; segment < segments; segment++) {
                if (segment % 3 == 2) continue;
                double from = segment * (2 * Math.PI / segments);
                double to = (segment + 1) * (2 * Math.PI / segments);
                double halfWidth = ring == 0 ? .013 : .008;
                i = point(vertices, i, ring == 0, cosYaw, sinYaw, from, -halfWidth);
                i = point(vertices, i, ring == 0, cosYaw, sinYaw, to, -halfWidth);
                i = point(vertices, i, ring == 0, cosYaw, sinYaw, to, halfWidth);
                i = point(vertices, i, ring == 0, cosYaw, sinYaw, from, halfWidth);
            }
        }
        return vertices;
    }

    private static int point(float[] out, int i, boolean equator, double c, double s, double angle, double width) {
        double along = Math.cos(angle) * Math.cos(width), vertical = Math.sin(angle) * Math.cos(width);
        double across = Math.sin(width);
        out[i++] = (float) (equator ? along : along * c - across * s);
        out[i++] = (float) (equator ? across : vertical);
        out[i++] = (float) (equator ? vertical : along * s + across * c);
        return i;
    }
}
