package com.cursedtech.combat;

import com.cursedtech.state.PlayerStates;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import java.util.Map;
import java.util.WeakHashMap;

/** Short attack-lock stagger and target-bound one-use counter, no permanent effects. Server only. */
public final class CombatRhythm {
    private record Stagger(ServerWorld world,long start,long until) {}
    private record Counter(ServerWorld world,CombatSequence.Window window) {}
    private static final Map<LivingEntity,Stagger> STAGGERS=new WeakHashMap<>();
    private static final Map<ServerPlayerEntity,Counter> COUNTERS=new WeakHashMap<>();
    private CombatRhythm() {}
    public static boolean staggered(LivingEntity e){
        Stagger s=STAGGERS.get(e);
        if(s==null)return false;
        long now=e.getWorld().getTime();
        if(e.getWorld()!=s.world||now<s.start||now>=s.until||!e.isAlive()){
            STAGGERS.remove(e);return false;
        }
        return true;
    }
    public static void stagger(LivingEntity e,int ticks){
        if(!e.isAlive()||e.isSpectator()||!(e.getWorld() instanceof ServerWorld w)||ticks<=0)return;
        long now=w.getTime();
        long until=now+Math.min(12,ticks);
        if(staggered(e))until=Math.max(until,STAGGERS.get(e).until);
        STAGGERS.put(e,new Stagger(w,now,until));
        if(e instanceof MobEntity mob)mob.getNavigation().stop();
    }
    public static void armCounter(ServerPlayerEntity p,LivingEntity attacker){
        long now=p.getServerWorld().getTime();
        COUNTERS.put(p,new Counter(p.getServerWorld(),new CombatSequence.Window(attacker.getUuid(),now,now+16,PlayerStates.get(p).castEpoch)));
    }
    public static boolean consumeCounter(ServerPlayerEntity p,LivingEntity target){
        Counter c=COUNTERS.get(p);
        if(c==null)return false;
        long now=p.getServerWorld().getTime(),epoch=PlayerStates.get(p).castEpoch;
        if(c.world!=p.getServerWorld()||!c.window.matches(c.window.target(),now,epoch)){
            COUNTERS.remove(p);return false;
        }
        if(!c.window.matches(target.getUuid(),now,epoch))return false;
        COUNTERS.remove(p);return true;
    }
    public static void clear(LivingEntity e){STAGGERS.remove(e);COUNTERS.remove(e);}
    public static void clearAll(){STAGGERS.clear();COUNTERS.clear();}
}
