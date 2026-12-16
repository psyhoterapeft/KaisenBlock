package com.cursedtech.client.render;

import java.util.Arrays;

/** Per-visible Garden preview, never used for server decisions. Cells near the cast point fill first.
 * Adjacent cells with matching floor height share one quad (37 strips on a flat 18-block field). */
final class GardenMask {
    private static final int R = 18, WIDTH = 2 * R + 1, N = WIDTH * WIDTH;
    private static final int[] ORDER = new int[N];
    static {
        int n = 0;
        for (int ring = 0; ring <= R; ring++) {
            for (int z = -ring; z <= ring; z++) for (int x = -ring; x <= ring; x++)
                if (Math.max(Math.abs(x), Math.abs(z)) == ring) ORDER[n++] = (z + R) * WIDTH + x + R;
        }
    }

    interface Probe { double height(double x, double z); }

    private final double centerX, centerZ;
    private final int startX, startZ;
    private final float[] cells = new float[N];
    final float[] left = new float[N], right = new float[N], row = new float[N], height = new float[N];
    int count;
    private int index;
    private boolean full;
    private long last = Long.MIN_VALUE;

    GardenMask(double centerX, double centerZ) {
        this.centerX = centerX;
        this.centerZ = centerZ;
        startX = (int)Math.floor(centerX) - R;
        startZ = (int)Math.floor(centerZ) - R;
        Arrays.fill(cells, Float.NaN);
    }

    void update(long tick, Probe probe) {
        if (last == tick) return;
        last = tick;
        int budget = full ? 32 : 64;
        boolean changed = false;
        while (budget-- > 0) {
            int id = ORDER[index++];
            double x = startX + id % WIDTH + .5;
            double z = startZ + id / WIDTH + .5;
            float h = (float)probe.height(x,z);
            if (Float.compare(cells[id], h) != 0) {
                cells[id] = h;
                changed = true;
            }
            if (index == N) { index = 0; full = true; break; }
        }
        if (changed) rebuild();
    }

    double at(double dx, double dz) {
        int x = (int)Math.floor(centerX + dx) - startX;
        int z = (int)Math.floor(centerZ + dz) - startZ;
        return x < 0 || z < 0 || x >= WIDTH || z >= WIDTH ? Double.NaN : cells[z * WIDTH + x];
    }

    private void rebuild() {
        count = 0;
        for (int z = 0; z < WIDTH; z++) for (int x = 0; x < WIDTH;) {
            int first = x;
            float h = cells[z * WIDTH + x++];
            if (!Float.isFinite(h)) continue;
            while (x < WIDTH && cells[z * WIDTH + x] == h) x++;
            left[count] = (float)(startX + first - centerX);
            right[count] = (float)(startX + x - centerX);
            row[count] = (float)(startZ + z - centerZ);
            height[count++] = h;
        }
    }
}
