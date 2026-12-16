package com.cursedtech.client.fx;

import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Util;
import net.minecraft.util.math.RotationAxis;

public final class ScreenShake {
    private static float intensity;
    private static int ticks;
    private static int total = 1;

    private ScreenShake() {}

    public static void clear() {
        intensity = 0;
        ticks = 0;
    }

    public static void add(float strength, int duration) {
        strength *= com.cursedtech.client.render.RenderQuality.shake();
        float current = ticks > 0 ? intensity * ticks / (float) total : 0f;
        if (strength >= current) {
            intensity = Math.min(strength, 2.6f);
            ticks = Math.max(1, duration);
            total = ticks;
        }
    }

    public static void tick() {
        if (ticks > 0) ticks--;
    }

    public static void apply(MatrixStack matrices, float tickDelta) {
        if (ticks <= 0) return;
        float f = intensity * Math.max(0f, (ticks - tickDelta) / total);
        if (f <= 0.001f) return;
        double t = Util.getMeasuringTimeMs() / 1000.0;
        float rz = (float) (Math.sin(t * 61.0) * 0.6 + Math.sin(t * 37.0) * 0.4) * f;
        float rx = (float) (Math.sin(t * 53.0 + 1.3) * 0.5 + Math.sin(t * 29.0) * 0.5) * f * 0.6f;
        float ry = (float) (Math.sin(t * 47.0 + 2.1)) * f * 0.6f;
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(rz));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(rx));
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(ry));
    }
}
