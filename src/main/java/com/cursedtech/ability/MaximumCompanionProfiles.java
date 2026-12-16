package com.cursedtech.ability;

/** Mod-specific alternate charged profiles. All numbers are server-side. */
public final class MaximumCompanionProfiles {
    private MaximumCompanionProfiles(){}
    public static final int RIKA_COST=90, RIKA_COOLDOWN=420, RIKA_RECOVERY=40, RIKA_MIN=16, RIKA_MAX=26;
    public static final int TOTALITY_COST=70, TOTALITY_COOLDOWN=900, TOTALITY_RECOVERY=28, TOTALITY_MIN=12, TOTALITY_MAX=22;
    public static final int FIST_COST=38, FIST_COOLDOWN=110, FIST_RECOVERY=28, FIST_MIN=8, FIST_MAX=18;
    public record Beam(double range,double radius,float damage,double knockback){}
    public record Totality(int life){}
    public record Fist(float first,float echo,float splash,double radius,int delay){}
    private static float progress(int ticks,int min,int max){return (Math.max(min,Math.min(max,ticks))-min)/(float)(max-min);}
    public static Beam beam(int ticks,boolean domain){
        float t=progress(ticks,RIKA_MIN,RIKA_MAX);
        return new Beam(42+10*t+(domain?8:0),2.1+.65*t+(domain?.25:0),48+12*t+(domain?8:0),1.25+.4*t);
    }
    public static Totality totality(int ticks){
        float t=progress(ticks,TOTALITY_MIN,TOTALITY_MAX);
        return new Totality(Math.round(600+300*t));
    }
    public static Fist fist(int ticks){
        float t=progress(ticks,FIST_MIN,FIST_MAX);
        return new Fist(11+3*t,15+5*t,6+3*t,4.2+1.6*t,5);
    }
}
