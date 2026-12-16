package com.cursedtech.entity;

import com.cursedtech.domain.CoffinRules;
import com.cursedtech.domain.BriefVoidRules;
import com.cursedtech.domain.DomainBalance;
import com.cursedtech.domain.DomainClashRules;
import com.cursedtech.entity.JogoBattle.Move;

/** Exercise the production timing and coordinator without opening Minecraft. */
public final class CoffinMechanicsCheck {
    private static void must(boolean condition, String reason) {
        if(!condition) throw new AssertionError(reason);
    }
    public static void main(String[] args) {
        int briefPulses=0;
        for(int tick=0;tick<BriefVoidRules.ACTIVE_TICKS;tick++) if(tick==BriefVoidRules.PULSE_TICK) briefPulses++;
        must(BriefVoidRules.ACTIVE_TICKS==4 && BriefVoidRules.PULSE_TICK==1 && briefPulses==1,
            "brief Void cannot apply a pulse before expiry");
        int pulses=0, previous=-1, timeline=0;
        float total=0, heat=0;
        for(int tick=-10;tick<=CoffinRules.DURATION+10;tick++) {
            boolean pulse=CoffinRules.pulses(tick);
            float next=CoffinRules.heat(tick);
            must(Float.isFinite(next) && next>=0 && next<=1 && next>=heat, "unbounded heat");
            heat=next;
            if(pulse) {
                must(tick>=CoffinRules.IGNITION_TICKS && tick<CoffinRules.DURATION, "pulse outside active lifetime");
                must(previous<0 ? tick==CoffinRules.FIRST_PULSE : tick-previous==CoffinRules.PULSE_INTERVAL, "uneven pulse cadence");
                must(CoffinRules.pulseIndex(tick)==pulses+1 && CoffinRules.pulseAge(tick)==0, "replay timeline desynchronized");
                previous=tick;
                total+=CoffinRules.pulseDamage(tick);
                pulses++;
            }
            if(tick<CoffinRules.FIRST_PULSE) must(CoffinRules.pulseIndex(tick)==0, "late join prematurely showed damage");
            if(tick<20 || tick>=CoffinRules.DURATION) must(!CoffinRules.armed(tick), "heat arbitrates outside active period");
            timeline++;
        }
        must(pulses==8 && total>27 && total<30, "unexpected unmitigated total heat");
        must(CoffinRules.enhancement(true)>1 && CoffinRules.enhancement(true)<=1.25f
            && CoffinRules.enhancement(false)==1f, "fire buff escapes domain or is unbounded");
        must(!CoffinRules.aimable(2,0) && CoffinRules.aimable(3,120) && !CoffinRules.aimable(3,169.1)
            && !CoffinRules.aimable(3,Double.NaN), "wrong initial reach");
        must(!CoffinRules.sealable(7.7) && CoffinRules.sealable(0)
            && !CoffinRules.sealable(Double.POSITIVE_INFINITY), "cast drift not tracked");
        var battle=new JogoBattle();
        must(battle.next(3,0,2,true,true,true)==Move.METEOR, "Coffin displaced first eligible meteor");
        must(battle.next(2,0,2,true,false,true)!=Move.COFFIN, "Coffin appeared pre-phase-three");
        must(battle.next(3,0,2,true,false,true)==Move.COFFIN, "covered arena stranded boss");
        must(battle.next(3,0,2,true,false,false)!=Move.COFFIN, "attempt selected against unreachable target");
        battle.commit(0,Move.METEOR,60);
        must(battle.busy(59) && !battle.busy(60) && battle.next(3,60,2,true,false,true)==Move.COFFIN, "windup/recovery lost priority");
        battle.commit(60,Move.COFFIN,40);
        battle.abortCoffin(90);
        must(battle.next(3,125,1,true,false,true)!=Move.COFFIN, "aborted attempt spammed");
        battle.commit(142,Move.VOLLEY,8);
        must(battle.next(3,150,1,true,false,true)==Move.COFFIN, "aborted attempt could never recover");
        battle.completeCoffin();
        for (long tick=150;tick<=650;tick++)
            must(battle.next(3,tick,1,true,false,true)!=Move.COFFIN,"successful one-shot domain repeated");
        battle.burnout(150);
        must(battle.burnedOut(185) && !battle.burnedOut(186), "wrong recovery duration");
        var loaded=new JogoBattle();
        loaded.restoreCoffin(battle.coffinUsed());
        must(loaded.coffinUsed() && loaded.next(3,0,0,true,false,true)!=Move.COFFIN, "NBT marker reset");
        var lostPressure=DomainClashRules.barrierPressure(false,true,DomainBalance.clashPressure("coffin","shrine",1),.85);
        var returnedPressure=DomainClashRules.barrierPressure(true,true,DomainBalance.clashPressure("void","coffin",1),.85);
        must(lostPressure > returnedPressure && returnedPressure > 0, "closed/open refinement asymmetry lost");
        System.out.printf("COFFIN_MECHANICS_PASS %d timeline ticks / %d heat pulses / %.1f unmitigated damage, AI/clash/burnout/brief Void gates%n", timeline, pulses, total);
    }
}
