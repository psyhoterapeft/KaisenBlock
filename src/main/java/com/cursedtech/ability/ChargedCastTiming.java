package com.cursedtech.ability;

/** Remaining cooldown/recovery after accounting for time already spent charging. */
public record ChargedCastTiming(int cooldownTicks, int recoveryTicks) {
    public static ChargedCastTiming afterCharge(int cooldown, int recovery, int chargeTicks) {
        if (cooldown < 0 || recovery < 1 || chargeTicks < 0)
            throw new IllegalArgumentException("Invalid charged cast timing");
        int cooldownRemaining = cooldown == 0 ? 0 : Math.max(0, cooldown - chargeTicks + 1);
        int recoveryRemaining = Math.max(0, recovery - chargeTicks + 1);
        return new ChargedCastTiming(cooldownRemaining, recoveryRemaining);
    }
}
