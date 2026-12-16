package com.cursedtech.ability;

/** A technique's gameplay metadata and server action. Times are server ticks. */
public record Ability(String id, int cost, int cooldown, int recovery, Caster caster,
                      ChargeSpec chargeSpec, ChargedCaster chargedCaster, MaximumOutputSpec maximumOutputSpec) {
    public Ability(String id, int cost, int cooldown, int recovery, Caster caster) {
        this(id, cost, cooldown, recovery, caster, null, null, null);
    }

    public Ability(String id, int cost, int cooldown, int recovery, Caster caster,
                   MaximumOutputSpec maximumOutputSpec) {
        this(id, cost, cooldown, recovery, caster, null, null, maximumOutputSpec);
    }

    public Ability(String id, int cost, int cooldown, Caster caster) {
        this(id, cost, cooldown, 4, caster, null, null, null);
    }

    public Ability(String id, int cost, int cooldown, int recovery,
                   ChargeSpec chargeSpec, ChargedCaster chargedCaster) {
        this(id, cost, cooldown, recovery, null, chargeSpec, chargedCaster, null);
    }

    public Ability {
        boolean invalidCaster = chargeSpec == null
            ? caster == null || chargedCaster != null
            : chargedCaster == null;
        if (id == null || id.isBlank() || cost < 0 || cooldown < 0 || recovery < 1 || invalidCaster)
            throw new IllegalArgumentException("Invalid ability: " + id);
        cooldown=com.cursedtech.combat.PvpBalance.cooldown(id,cooldown);
        recovery=com.cursedtech.combat.PvpBalance.recovery(id,recovery);
    }
}
