package com.cursedtech.combat;

import net.minecraft.entity.LivingEntity;

/** A server-only source carrying the first-hit callback of its original cast. */
public interface DeferredComboSource {
    void confirmedComboHit(LivingEntity target);
}
