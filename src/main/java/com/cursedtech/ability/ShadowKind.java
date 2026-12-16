package com.cursedtech.ability;

/** Small, ordered registry. IDs are resource names and append-only persisted ordinals. */
public enum ShadowKind {
    TOAD("toad",              22, 200, 19, 110, 30,  .95f, .85f, 0x9CCF6E),
    RABBIT_ESCAPE("rabbit_escape", 18, 180, 17, 74, 16, .48f, .60f, 0xE7DFF9),
    MAX_ELEPHANT("max_elephant", 43, 400, 27, 70, 56, 2.0f, 2.25f, 0x68BBE9),
    GREAT_SERPENT("great_serpent", 36, 380, 24, 152, 46, 1.5f, 1.55f, 0xD5C9ED),
    ROUND_DEER("round_deer",   42, 460, 23, 140, 50, 1.15f, 2.05f, 0xA6E5B8),
    PIERCING_OX("piercing_ox", 48, 480, 28, 72, 58, 1.45f, 1.55f, 0xC598DE),
    MAHORAGA("mahoraga",      112, 1900, 40, 440, 115, 1.4f, 3.35f, 0xF5C962);

    private static final ShadowKind[] ALL = values();
    public static final int COUNT = ALL.length;
    public static final int MAX_COOLDOWN = 1900;
    public static final int MASK = (1 << COUNT) - 1;
    public final String id;
    public final int cost, cooldown, recovery, life, health, color;
    public final float width, height;

    ShadowKind(String id, int cost, int cooldown, int recovery, int life, int health, float width, float height, int color) {
        this.id = id;
        this.cost = cost;
        this.cooldown = cooldown;
        this.recovery = recovery;
        this.life = life;
        this.health = health;
        this.width = width;
        this.height = height;
        this.color = color;
    }

    public int masteryBit() { return 1 << ordinal(); }
    public static boolean valid(int ordinal) { return ordinal >= 0 && ordinal < COUNT; }
    public static ShadowKind at(int ordinal) { return valid(ordinal) ? ALL[ordinal] : TOAD; }
}

