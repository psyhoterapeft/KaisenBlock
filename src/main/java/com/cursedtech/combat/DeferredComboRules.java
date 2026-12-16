package com.cursedtech.combat;

/** Bounded lifetime for attribution; no persisted tickets or client-supplied data. */
public final class DeferredComboRules {
    private DeferredComboRules(){}
    public static final int PROJECTILE_TICKS=120, SUMMON_TICKS=200;
    public static boolean valid(long start,long now,int lifetime,long epoch,long currentEpoch){
        return lifetime>0&&epoch==currentEpoch&&now>=start&&now-start<lifetime;
    }
}
