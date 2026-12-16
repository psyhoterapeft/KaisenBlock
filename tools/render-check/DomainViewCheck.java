package com.cursedtech.client.fx;

/** An OPEN or INCOMPLETE field must preserve terrain, sky, block entities and world post. */
public final class DomainViewCheck {
    private static void expect(boolean expected, int type, boolean collapsing, double dist2, double radius) {
        boolean actual = DomainScenes.replacesTerrain(type, collapsing, dist2, radius);
        if (actual != expected) throw new AssertionError("type=" + type + " d²=" + dist2 + " collapse=" + collapsing);
    }
    public static void main(String[] args) {
        for (int type : new int[]{DomainScenes.SHRINE, DomainScenes.GARDEN, -1, 999}) {
            expect(false, type, false, 0, 28);
            expect(false, type, true, 0, 28);
        }
        for (int type : new int[]{DomainScenes.VOID, DomainScenes.SWORDS}) {
            expect(true, type, false, 0, 19);
            expect(true, type, false, 360.99, 19);
            expect(false, type, false, 361, 19);
            expect(false, type, false, 362, 19);
            expect(false, type, true, 0, 19);
            expect(false, type, false, 0, -19);
        }
        System.out.println("DomainViewCheck passed: open, incomplete, closed, collapsing, outer edge, unknown");
    }
}
