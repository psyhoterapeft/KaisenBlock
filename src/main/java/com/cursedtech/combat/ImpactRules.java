package com.cursedtech.combat;

/** Bounded combat presentation and Yuji focus rules. No world tick changes. */
public final class ImpactRules {
    public static final int FOCUS_DURATION=100;
    private static final float[] CHANCES={.4f,.5f,.6f,.7f};
    private ImpactRules(){}
    public static float chance(int stacks,int remaining){return CHANCES[remaining<=0?0:Math.max(0,Math.min(3,stacks))];}
    public static int nextFocus(int stacks){return Math.min(3,Math.max(0,stacks)+1);}
    /** Duplicate contacts (<5 ticks) have already been suppressed by CombatSequence. */
    public static int contactFocus(int stacks, long gap, boolean continuation) {
        return continuation && gap >= 7 && gap <= 20 ? nextFocus(stacks) : 1;
    }
    public static int hitstop(float strength){return !Float.isFinite(strength)||strength<5?0:strength>=15?2:1;}
    public static double terrainRadius(String character,boolean heavy,boolean barehand){
        if(!heavy||!barehand)return 0;
        return "yuji".equals(character)?1.35:"sukuna".equals(character)?1.05:0;
    }
}
