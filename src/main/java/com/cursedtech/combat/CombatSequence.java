package com.cursedtech.combat;

import java.util.UUID;

/** Pure, server-tick based transition rules for confirmed melee contacts. */
public final class CombatSequence {
    public enum Step { GROUND_1, GROUND_2, GROUND_FINISH, LAUNCH, AIR_1, AIR_FINISH }
    public record Chain(long tick, Step step, UUID target, long castEpoch) {}
    public record Window(UUID target,long start,long until,long epoch) {
        public boolean matches(UUID id,long now,long currentEpoch){
            return target.equals(id)&&epoch==currentEpoch&&now>=start&&now<until;
        }
    }
    private CombatSequence() {}

    /** null means duplicate/sweeping contact: no combo progression, not damage cancellation. */
    public static Chain advance(Chain old,long now,UUID target,long epoch,boolean sneak,
                                boolean attackerGround,boolean targetGround){
        Step step=Step.GROUND_1;
        if(old!=null&&old.castEpoch==epoch&&now>=old.tick){
            long gap=now-old.tick;
            if(gap<5)return null;
            if(old.target.equals(target)&&gap<30){
                step=switch(old.step){
                    case GROUND_1 -> Step.GROUND_2;
                    case GROUND_2 -> sneak&&attackerGround&&targetGround?Step.LAUNCH:Step.GROUND_FINISH;
                    case LAUNCH -> !targetGround&&gap<=24?Step.AIR_1:Step.GROUND_1;
                    case AIR_1 -> !targetGround&&gap<=24?Step.AIR_FINISH:Step.GROUND_1;
                    default -> Step.GROUND_1;
                };
            }
        }
        return new Chain(now,step,target,epoch);
    }
}
