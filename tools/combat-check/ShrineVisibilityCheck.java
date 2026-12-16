import com.cursedtech.client.fx.ShrineVisualRules;

public final class ShrineVisibilityCheck {
    private static int checks;
    private static void check(boolean value, String label) {
        if (!value) throw new AssertionError(label);
        checks++;
    }

    private static void near(double actual, double expected, double tolerance, String label) {
        check(Double.isFinite(actual) && Math.abs(actual - expected) <= tolerance, label + ": " + actual);
    }

    public static void main(String[] args) {
        check(ShrineVisualRules.isLiveShrine(1, false, 240), "an open Shrine contributes world ambience");
        check(!ShrineVisualRules.isLiveShrine(1, true, 240), "a legacy closed Shrine is not a world field");
        check(!ShrineVisualRules.isLiveShrine(2, false, 240), "no other domain tints the whole dimension");
        check(!ShrineVisualRules.isLiveShrine(1, false, 0), "an expired field cannot contribute ambience");
        check(ShrineVisualRules.inside(28, 0, 0, 28), "inclusive equator boundary");
        check(ShrineVisualRules.inside(0, -28, 0, 28), "inclusive lower pole");
        check(!ShrineVisualRules.inside(0, 28.0001, 0, 28), "height counts outside the upper pole");
        check(!ShrineVisualRules.inside(20, 20, 0, 28), "not a column/cylinder");
        near(ShrineVisualRules.distanceToEdge(0, 32, 0, 28), 4, 1e-8, "nearest edge directly below");
        near(ShrineVisualRules.distanceToEdge(24, 0, 0, 28), -4, 1e-8, "inside distance sign");

        ShrineVisualRules.Atmosphere atmosphere = new ShrineVisualRules.Atmosphere();
        near(atmosphere.strength(1), 0, 0, "inactive world remains vanilla");
        atmosphere.snapshot(240, 0);
        atmosphere.tick();
        check(atmosphere.strength(1) > 0 && atmosphere.strength(1) < 1, "opening is eased in");
        for (int tick = 0; tick < 40; tick++) atmosphere.tick();
        near(atmosphere.strength(1), 1, 0, "full ambience");
        atmosphere.snapshot(225, 58); // The earlier field closes while another remains.
        near(atmosphere.strength(1), 1, 0, "overlap cannot double or drop the tint");
        atmosphere.snapshot(0, 0);
        atmosphere.tick();
        check(atmosphere.strength(1) > 0 && atmosphere.strength(1) < 1, "last field eases out");
        for (int tick = 0; tick < 40; tick++) atmosphere.tick();
        near(atmosphere.strength(1), 0, 0, "no stale tint after removal");
        atmosphere.snapshot(120, 120);
        near(atmosphere.strength(0), 1, 0, "late arrival sees an already-open field instantly");
        atmosphere.clear();
        near(atmosphere.strength(0), 0, 0, "dimension change clears even previous-frame tint");
        atmosphere.snapshot(2, 220);
        for (int tick = 0; tick < 50; tick++) atmosphere.tick();
        near(atmosphere.strength(1), 0, 0, "bounded lifetime if a final snapshot does not arrive");

        int vertices = 0;
        for (boolean detailed : new boolean[]{false, true}) {
            float[] positions = ShrineVisualRules.buildBoundary(detailed);
            check(positions.length > 0 && positions.length % 12 == 0, "closed quads in the dashed mesh");
            check(positions.length / 3 <= 800, "fixed visual vertex budget");
            boolean north = false, south = false, equator = false;
            for (int i = 0; i < positions.length; i += 3) {
                double x = positions[i], y = positions[i + 1], z = positions[i + 2];
                near(x * x + y * y + z * z, 1, 2e-7, "boundary vertex stays on the unit sphere");
                north |= y > .98;
                south |= y < -.98;
                equator |= Math.abs(y) < .02;
                vertices++;
            }
            check(north && south && equator, "not merely a ground ring");
        }
        System.out.println("PASS " + checks + " Shrine cave/sky lifetime and 3D boundary checks (" + vertices + " vertices)");
    }
}
