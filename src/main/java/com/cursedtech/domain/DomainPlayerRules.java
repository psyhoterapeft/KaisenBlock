package com.cursedtech.domain;

/** Permission-free barrier and movement policy; kept independent of network/game classes. */
public final class DomainPlayerRules {
    private DomainPlayerRules(){}
    public static boolean exempt(boolean player,boolean spectator){return !player&&spectator;}
    public static boolean permitsDestination(boolean trapped,double distance,double radius){
        if(!Double.isFinite(distance)||!Double.isFinite(radius)||distance<0||radius<1)return false;
        return trapped?distance<=radius-1:distance>=radius+1;
    }
    public static boolean simpleDomainProtects(boolean active,boolean hasCenter,double distanceSquared,double radius){
        return active&&hasCenter&&Double.isFinite(distanceSquared)&&Double.isFinite(radius)
            &&distanceSquared>=0&&radius>0&&distanceSquared<=radius*radius;
    }
    public static boolean immobilizes(boolean effects,boolean hasBarrier,boolean restrictive,
                                      boolean player,boolean sureHit,boolean simpleDomain){
        return effects&&hasBarrier&&restrictive&&player&&sureHit&&!simpleDomain;
    }
    /** Compatibility overload for existing closed-domain rule checks. */
    public static boolean immobilizes(boolean effects,boolean restrictive,boolean player,
                                      boolean sureHit,boolean simpleDomain){
        return immobilizes(effects,true,restrictive,player,sureHit,simpleDomain);
    }
    public static boolean permitsTeleport(boolean sameWorld,boolean trapped,boolean movementLocked){
        return sameWorld?!movementLocked:!trapped;
    }
}
