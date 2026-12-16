package com.cursedtech.domain;

import net.minecraft.util.math.Vec3d;
import java.util.List;

/** World-axis offsets shared by collision checks and every render LOD. No sword entities. */
public final class SwordLayout {
    private SwordLayout() {}
    public static boolean drawn(int mask, int index) { return (mask & (1 << index)) != 0; }
    public static final List<Vec3d> OFFSETS = List.of(
        new Vec3d(0, 0, 3.5), new Vec3d(-3.031, 0, -1.75), new Vec3d(3.031, 0, -1.75)
    );
}

