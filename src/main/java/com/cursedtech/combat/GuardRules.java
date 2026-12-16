package com.cursedtech.combat;

public final class GuardRules {
    public enum Result { PASS, BLOCK, BREAK }
    public static final int MAX_TICKS=80, COOLDOWN=20;
    public static final float DRAIN=.45f;
    private GuardRules(){}
    public static boolean front(double dot){return Double.isFinite(dot)&&dot>=.35;}
    public static int cost(float damage){return 2+(int)Math.ceil(damage*.8f);}
    public static Result resolve(float damage,float energy,CombatStyle style,boolean creative){
        if(!Float.isFinite(damage)||damage<=0)return Result.PASS;
        if(damage>style.guardLimit()||(!creative&&(!Float.isFinite(energy)||energy<cost(damage))))return Result.BREAK;
        return Result.BLOCK;
    }
}
