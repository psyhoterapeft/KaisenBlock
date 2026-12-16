package com.cursedtech.ability;

/** Server-side balance, in health points and game ticks. */
public final class YutaBalance {
    public static final int ENERGY=300, RIKA_LIFE=800, RIKA_COOLDOWN=880, RIKA_HEALTH=80;
    public static final int SWORD_INTERVAL=20;
    public static final float SWORD_DAMAGE=6.5f;
    private YutaBalance() {}
    public static float slash(boolean bond,boolean domain,boolean charged){
        return charged?21f+(bond?5f:0f)+(domain?4f:0f):16f+(bond?4f:0f)+(domain?4f:0f);
    }
    public static float beam(boolean domain){return domain?46f:36f;}
    public static float heal(boolean bond){return bond?16f:12f;}
    public static float swipe(boolean domain){return domain?15f:11f;}
    public static boolean canMark(boolean alive,boolean sameWorld,boolean inRange,boolean ally){
        return alive&&sameWorld&&inRange&&!ally;
    }
}
