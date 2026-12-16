package com.cursedtech.ability;

/** Fixed release timings for non-hold techniques; recovery is measured from acceptance. */
public enum FixedWindup {
    DISMANTLE(3,4), CLEAVE(1,9), RIKA_BEAM(13,14), YUTA_SLASH(5,6), REVERSE_HEAL(10,12), COMBO(1,22), TEN_SHADOWS(8,17);

    private final int releaseTick;
    private final int recoveryTicks;
    FixedWindup(int releaseTick,int recoveryTicks) {
        this.releaseTick=releaseTick;
        this.recoveryTicks=recoveryTicks;
    }
    public int releaseTick() { return releaseTick; }
    public int recoveryTicks() { return recoveryTicks; }

    /** Offsets from the first released Cleave strike, not from cast acceptance. */
    public static int cleaveFollowupDelay(int index) {
        if (index < 1 || index > 3) throw new IllegalArgumentException("Invalid follow-up");
        return 2 * index;
    }
}
