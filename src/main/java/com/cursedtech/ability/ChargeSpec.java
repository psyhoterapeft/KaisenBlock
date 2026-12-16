package com.cursedtech.ability;

/** Server-authored limits for an opt-in hold technique. */
public record ChargeSpec(int minTicks, int maxTicks) {
    public static final int MAX_ALLOWED_TICKS = 200;

    public ChargeSpec {
        if (minTicks < 1 || maxTicks < minTicks || maxTicks > MAX_ALLOWED_TICKS)
            throw new IllegalArgumentException("Invalid charge limits: " + minTicks + ".." + maxTicks);
    }
}
