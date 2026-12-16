package com.cursedtech.combat;

/** Small, deliberately distinct character profiles. Vanilla damage stays unchanged. */
public record CombatStyle(int dodgeCost,int dodgeWindow,int dodgeCooldown,double dodgeTravel,
                          float guardLimit,double finishKnockback,double finishLift,int finishStagger,String finisher){
    public static final CombatStyle DEFAULT=new CombatStyle(6,4,20,1.8,16,.38,.32,6,"melee_3");
    private static final CombatStyle GOJO=new CombatStyle(6,5,18,2.4,16,.30,.30,5,"melee_gojo_finish");
    private static final CombatStyle SUKUNA=new CombatStyle(7,4,22,1.8,19,.58,.23,7,"melee_sukuna_finish");
    private static final CombatStyle MEGUMI=new CombatStyle(4,5,17,2.1,14,.30,.25,5,"melee_megumi_finish");
    private static final CombatStyle YUJI=new CombatStyle(6,4,18,2.0,18,.46,.38,9,"melee_yuji_finish");
    private static final CombatStyle YUTA=new CombatStyle(6,4,20,2.0,24,.40,.30,6,"melee_yuta_finish");
    public static CombatStyle of(String id){
        if(id==null)return DEFAULT;
        return switch(id){case "gojo"->GOJO;case "sukuna"->SUKUNA;case "megumi"->MEGUMI;case "yuji"->YUJI;case "yuta"->YUTA;default->DEFAULT;};
    }
}
