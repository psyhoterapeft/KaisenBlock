package com.cursedtech.client.render;

import net.minecraft.util.math.Vec3d;

/** Uses vanilla fog/sky colour, without a post-process or a dimension-sized world mesh. */
public final class ShrineAtmosphereTint {
    private ShrineAtmosphereTint() {}

    public static Vec3d apply(Vec3d original, float presence) {
        if (presence <= 0f) return original;
        double luma = (original.x + original.y + original.z) / 3;
        return new Vec3d(
            original.x + (.32 + .28 * luma - original.x) * (.72 * presence),
            original.y + (.017 + .075 * luma - original.y) * (.85 * presence),
            original.z + (.039 + .095 * luma - original.z) * (.78 * presence)
        );
    }
}
