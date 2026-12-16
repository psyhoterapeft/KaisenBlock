import com.cursedtech.domain.DomainBalance;
import com.cursedtech.domain.DomainBarrierRules;
import com.cursedtech.domain.DomainClashRules;
import com.cursedtech.domain.DomainPlayerRules;

public final class DomainEngine2RulesCheck {
    private static int checks;
    private static void check(boolean value,String label){if(!value)throw new AssertionError(label);checks++;}
    private static void near(double actual,double expected,double eps,String label){
        check(Double.isFinite(actual)&&Math.abs(actual-expected)<=eps,label+" "+actual+" != "+expected);
    }
    public static void main(String[] args){
        // Actual sphere intersection, measured as the fraction of the smaller field.
        near(DomainClashRules.overlapFraction(10,10,0),1,1e-9,"coincident spheres");
        near(DomainClashRules.overlapFraction(10,20,5),1,1e-9,"contained sphere");
        near(DomainClashRules.overlapFraction(10,10,10),.3125,1e-9,"equal sphere lens");
        near(DomainClashRules.overlapFraction(10,10,20),0,1e-9,"external tangent");
        near(DomainClashRules.overlapFraction(19,28,47),0,1e-9,"unequal tangent");
        near(DomainClashRules.overlapFraction(10,10,5),DomainClashRules.overlapFraction(10,10,5),0,"deterministic overlap");
        near(DomainClashRules.overlapFraction(10,20,12),DomainClashRules.overlapFraction(20,10,12),1e-9,"symmetric overlap");
        check(DomainClashRules.overlapFraction(10,10,5)>DomainClashRules.overlapFraction(10,10,10),"overlap shrinks with separation");
        check(DomainClashRules.overlapFraction(10,10,10)>DomainClashRules.overlapFraction(10,10,15),"overlap remains monotonic");
        check(DomainClashRules.overlapFraction(0,10,0)==0,"zero radius rejected");
        check(DomainClashRules.overlapFraction(10,10,Double.NaN)==0,"invalid distance rejected");

        // OPEN -> CLOSED pressure is directional; CLOSED -> OPEN has no barrier HP to damage.
        float raw=.096f;
        near(DomainClashRules.barrierPressure(true,true,raw,1),raw*.5,1e-7,"closed/closed time step");
        near(DomainClashRules.barrierPressure(false,true,raw,1),
            raw*DomainBalance.OPEN_CLASH_MULTIPLIER*.5,1e-7,"open attacker advantage");
        near(DomainClashRules.barrierPressure(true,false,raw,1),0,1e-9,"closed cannot damage open field");
        near(DomainClashRules.barrierPressure(false,false,raw,1),0,1e-9,"open/open has no barrier HP");
        near(DomainClashRules.barrierPressure(false,true,raw,.25),
            raw*DomainBalance.OPEN_CLASH_MULTIPLIER*.5*.25,1e-7,"partial overlap scales pressure");
        check(DomainBalance.CLASH_INTERVAL_TICKS==10,"clash temporal resolution");
        near(DomainBalance.CLASH_STEP_SCALE*20.0/DomainBalance.CLASH_INTERVAL_TICKS,1,1e-9,
            "per-second closed clash pressure preserved");
        near(DomainBalance.CLASH_STEP_MAX_LOSS*20.0/DomainBalance.CLASH_INTERVAL_TICKS,
            DomainBalance.MAX_CLASH_LOSS,1e-9,"per-second clash loss cap preserved");
        check(DomainBalance.OPEN_CLASH_MULTIPLIER>1&&DomainBalance.OPEN_CLASH_MULTIPLIER<=1.25f,
            "bounded open-domain advantage");

        // Barrier intersections and damage must not be bypassed by OPEN domains or allies.
        check(DomainBarrierRules.blocksSegment(true,.5),"closed barrier blocks crossing");
        check(DomainBarrierRules.blocksSegment(true,1),"endpoint contact");
        check(!DomainBarrierRules.blocksSegment(false,.5),"open field never blocks");
        check(!DomainBarrierRules.blocksSegment(true,Double.POSITIVE_INFINITY),"missed segment");
        check(!DomainBarrierRules.blocksSegment(true,1.01),"out-of-segment crossing");
        check(DomainBarrierRules.canDamage(true,false,5,false),"hostile hit");
        check(DomainBarrierRules.canDamage(true,false,0,true),"Inverted Spear pierces");
        check(!DomainBarrierRules.canDamage(false,false,5,false),"open domain has no barrier");
        check(!DomainBarrierRules.canDamage(true,true,5,false),"ally cannot damage own barrier");
        check(!DomainBarrierRules.canDamage(true,false,0,false),"zero damage rejected");
        check(!DomainBarrierRules.canDamage(true,false,Float.NaN,false),"NaN damage rejected");

        // Simple Domain cancels sure-hit locally, but does not open a CLOSED barrier.
        check(DomainPlayerRules.simpleDomainProtects(true,true,4,3.2),"inside active Simple Domain");
        check(!DomainPlayerRules.simpleDomainProtects(false,true,4,3.2),"expired Simple Domain");
        check(!DomainPlayerRules.simpleDomainProtects(true,false,4,3.2),"missing center");
        check(!DomainPlayerRules.simpleDomainProtects(true,true,3.2*3.2+1,3.2),"outside Simple Domain");
        check(!DomainPlayerRules.simpleDomainProtects(true,true,1,Double.NaN),"invalid radius");
        check(!DomainPlayerRules.immobilizes(true,true,true,true,true,true),"Simple Domain prevents sure-hit immobilization");
        check(!DomainPlayerRules.immobilizes(true,false,true,true,true,false),"OPEN domain never immobilizes through a barrier rule");
        check(DomainPlayerRules.immobilizes(true,true,true,true,true,false),"closed sure-hit immobilizes without countermeasure");
        check(!DomainPlayerRules.permitsDestination(true,20,19),"Simple Domain does not grant barrier escape");
        check(!DomainPlayerRules.permitsDestination(false,1,19),"outsider cannot enter closed barrier");

        System.out.println("PASS "+checks+" Domain Engine 2.0 rules checks");
    }
}
