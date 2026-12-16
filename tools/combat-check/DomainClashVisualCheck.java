import com.cursedtech.vfx.DomainClashVisual;

public final class DomainClashVisualCheck {
    public static void main(String[] args) {
        var equal = DomainClashVisual.seam(10, 10, 12);
        near(equal.offset(), 6, "equal barriers meet halfway");
        near(equal.radius(), 8, "intersection radius for equal barriers");

        var unequal = DomainClashVisual.seam(19, 28, 32);
        double offset = unequal.offset();
        double radius = unequal.radius();
        near(Math.hypot(offset, radius), 19, "ring lies on first sphere");
        near(Math.hypot(32 - offset, radius), 28, "ring lies on second sphere");
        var reversed = DomainClashVisual.seam(28, 19, 32);
        near(reversed.offset(), 32 - offset, "swapping barriers preserves the same plane");
        near(reversed.radius(), radius, "swapping barriers preserves the radius");

        var nested = DomainClashVisual.seam(28, 18, 4);
        near(nested.offset(), 4, "contained sphere uses its center");
        near(nested.radius(), 3.6, "contained overlap uses a bounded pulse");
        near(DomainClashVisual.seam(18, 28, 4).offset(), 0, "first sphere can be contained");
        near(DomainClashVisual.seam(18, 28, 0).radius(), 3.6, "concentric overlap remains visible");
        near(DomainClashVisual.seam(19, 28, 47).radius(), 0, "external tangency has zero radius");
        var nearTangent = DomainClashVisual.seam(19, 28, 46.999);
        if (!(nearTangent.radius() > 0 && nearTangent.radius() < 0.2)) {
            throw new AssertionError("nearly tangent ring should remain at the boundary");
        }

        int packed = DomainClashVisual.packColors(0x12ABEF, 0xFE3021);
        if (DomainClashVisual.firstColor(packed) != 0x11AAEE
            || DomainClashVisual.secondColor(packed) != 0xFF3322) {
            throw new AssertionError("both palettes must survive in the FX color field");
        }
        System.out.println("DomainClashVisualCheck passed");
    }

    private static void near(double actual, double expected, String name) {
        if (!(Math.abs(actual - expected) < 1.0e-6)) throw new AssertionError(name + ": " + actual);
    }
}
