package com.cursedtech.vfx;

/** Geometry and palette for a visual pulse at the overlap of two spherical barriers. */
public final class DomainClashVisual {
    public record Seam(double offset, double radius) {}

    private DomainClashVisual() {}

    /** Offset along the center-to-center axis from the first domain. Assumes overlapping spheres. */
    public static Seam seam(double firstRadius, double secondRadius, double distance) {
        if (distance <= Math.abs(firstRadius - secondRadius)) {
            // Nested barriers have no intersection circle. Mark the smaller domain instead.
            return new Seam(firstRadius >= secondRadius ? distance : 0, Math.min(firstRadius, secondRadius) * 0.2);
        }
        double offset = (distance * distance + firstRadius * firstRadius - secondRadius * secondRadius) / (2 * distance);
        return new Seam(offset, Math.sqrt(Math.max(0, firstRadius * firstRadius - offset * offset)));
    }

    public static int packColors(int first, int second) {
        return rgb444(first) << 12 | rgb444(second);
    }

    public static int firstColor(int packed) {
        return fromRgb444(packed >>> 12);
    }

    public static int secondColor(int packed) {
        return fromRgb444(packed);
    }

    private static int rgb444(int rgb) {
        return (rgb >>> 12 & 0xF00) | (rgb >>> 8 & 0x0F0) | (rgb >>> 4 & 0x00F);
    }

    private static int fromRgb444(int rgb) {
        return ((rgb >>> 8 & 15) * 17 << 16) | ((rgb >>> 4 & 15) * 17 << 8) | (rgb & 15) * 17;
    }
}
