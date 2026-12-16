package com.cursedtech.client.render;

/** Standalone Java 21 regression for the incremental shadow surface used by both render paths. */
public final class GardenMaskCheck {
    private static void require(boolean ok, String why) { if (!ok) throw new AssertionError(why); }
    public static void main(String[] args) {
        GardenMask mask = new GardenMask(-11.25, 30.5);
        int[] probes = {0};
        GardenMask.Probe room = (x, z) -> {
            probes[0]++;
            return x > -9 ? Double.NaN : z < 29 ? -.5 : 0;
        };
        require(Double.isNaN(mask.at(0,0)), "unknown tiles visible");
        mask.update(4, room);
        require(mask.at(0,0) == 0, "starts at projected centre");
        require(probes[0] <= 64, "per-tick budget exceeded");
        int first = probes[0];
        mask.update(4, room);
        require(probes[0] == first, "repeated probes each frame");
        for (int i = 5; i < 32; i++) {
            int before = probes[0];
            mask.update(i, room);
            require(probes[0] - before <= 64, "probe spike");
        }
        require(mask.at(2,0) == 0 && Double.isNaN(mask.at(2.5,0)), "incorrect wall at negative coordinate");
        require(mask.at(-6,-4) == -.5 && Double.isNaN(mask.at(-19,0)), "slab or outside");
        int tiles = 0;
        for (int i = 0; i < mask.count; i++) {
            require(mask.left[i] < mask.right[i], "empty run");
            for (double x = mask.left[i] + .5; x < mask.right[i]; x++) {
                require(mask.at(x, mask.row[i] + .5) == mask.height[i], "run crosses a wall / height");
                tiles++;
            }
        }
        require(mask.count < 50 && tiles > 400, "flat rooms are not batched");
        for (int i = 32; i < 82; i++) mask.update(i, (x,z) -> 0);
        require(mask.at(3,0) == 0, "door not refreshed");
        System.out.println("GardenMaskCheck OK: " + tiles + " supported tiles; walls, slabs, negative origins, budget + refresh");
    }
}
