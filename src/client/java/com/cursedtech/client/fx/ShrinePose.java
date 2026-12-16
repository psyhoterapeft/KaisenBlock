package com.cursedtech.client.fx;

import org.joml.Matrix4f;

/** The local +Z side is the entrance. Anchor and facing use the server's cast-time yaw. */
final class ShrinePose {
    static Matrix4f pavilion(Matrix4f center, float yaw, float reveal) {
        return new Matrix4f(center).rotateY((float)Math.toRadians(-yaw))
            .translate(0, -4.4f * (1 - reveal), -13f)
            .scale(1.28f, 1.28f * (.86f + .14f * reveal), 1.28f);
    }

    static Matrix4f mandible(Matrix4f pavilion, float wave) {
        return new Matrix4f(pavilion).translate(0, 1.62f, 1.6f)
            .rotateX(.115f * wave).translate(0, -1.62f, -1.6f);
    }
}
