package com.cursedtech.ability;

/** Server-owned alternate maximum-output charge and resource profile for one ability. */
public record MaximumOutputSpec(int cost, int cooldown, int recovery,
                                ChargeSpec chargeSpec, ChargedCaster caster) {
    public MaximumOutputSpec {
        if (cost < 0 || cooldown < 0 || recovery < 1 || chargeSpec == null || caster == null)
            throw new IllegalArgumentException("Invalid maximum output profile");
        cooldown=com.cursedtech.combat.PvpBalance.maximumCooldown(cooldown);
    }
}
