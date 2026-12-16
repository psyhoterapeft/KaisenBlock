package com.cursedtech.domain;

/** Domain-only balance; pressure is a fraction of the defender's maximum barrier HP. */
public final class DomainBalance {
    public static final int VOID_DURATION=280;
    public static final float VOID_PULSE_DAMAGE=6f;
    public static final float MAX_CLASH_LOSS=.30f;
    public static final int CLASH_INTERVAL_TICKS=10;
    /** Half-sized steps preserve the former per-second pressure at twice the temporal resolution. */
    public static final float CLASH_STEP_SCALE=.5f;
    /** Per-step cap is scaled with cadence so the per-second worst case is unchanged. */
    public static final float CLASH_STEP_MAX_LOSS=MAX_CLASH_LOSS*CLASH_STEP_SCALE;
    /** An OPEN domain can attack the outside of a CLOSED barrier. */
    public static final float OPEN_CLASH_MULTIPLIER=1.15f;
    private DomainBalance(){}
    public static float refinement(String type){
        return switch(type){case "void" -> 1.25f;case "shrine" -> 1f;case "swords" -> .90f;case "garden" -> .65f;case "coffin" -> .82f;default -> 1f;};
    }
    public static float barrierMultiplier(String type){return "void".equals(type)?1.25f:1f;}
    public static float clashPressure(String defender,String attacker,float attackerHealth){
        float hp=Float.isFinite(attackerHealth)?Math.max(0,Math.min(1,attackerHealth)):0;
        return (.065f+.055f*hp)*refinement(attacker)/refinement(defender);
    }
}
