import com.cursedtech.combat.CombatSequence;
import com.cursedtech.combat.CombatSequence.Step;
import java.util.UUID;

public class CombatSequenceCheck {
    private static int checks;
    private static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);checks++;System.out.println("PASS "+name);}
    private static final UUID A=UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID B=UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static CombatSequence.Chain next(CombatSequence.Chain old,long now,UUID target,long epoch,boolean sneak,boolean ground,boolean victimGround){
        return CombatSequence.advance(old,now,target,epoch,sneak,ground,victimGround);
    }
    public static void main(String[] args){
        var a=next(null,10,A,1,false,true,true);
        check(a.step()==Step.GROUND_1,"first confirmed hit");
        check(next(a,12,A,1,false,true,true)==null,"duplicate hit ignored");
        check(next(a,12,B,1,false,true,true)==null,"sweep contact ignored");
        var b=next(a,20,A,1,false,true,true);
        check(b.step()==Step.GROUND_2,"second hit");
        check(next(b,30,A,1,false,true,true).step()==Step.GROUND_FINISH,"normal third finisher");
        var launch=next(b,30,A,1,true,true,true);
        check(launch.step()==Step.LAUNCH,"sneak third hit launches grounded target");
        check(next(b,30,A,1,true,false,true).step()==Step.GROUND_FINISH,"airborne attacker cannot launch");
        check(next(b,30,A,1,true,true,false).step()==Step.GROUND_FINISH,"airborne victim cannot relaunch");
        var air=next(launch,40,A,1,false,false,false);
        check(air.step()==Step.AIR_1,"follow-up in air");
        check(next(air,50,A,1,false,false,false).step()==Step.AIR_FINISH,"bounded air finisher");
        var end=next(air,50,A,1,false,false,false);
        check(next(end,60,A,1,true,false,false).step()==Step.GROUND_1,"no infinite juggle");
        check(next(launch,40,A,1,false,true,true).step()==Step.GROUND_1,"landing closes air route");
        check(next(launch,60,A,1,false,false,false).step()==Step.GROUND_1,"air timeout");
        check(next(b,60,A,1,false,true,true).step()==Step.GROUND_1,"ground timeout");
        check(next(b,30,B,1,false,true,true).step()==Step.GROUND_1,"target switch resets");
        check(next(b,30,A,2,false,true,true).step()==Step.GROUND_1,"character epoch reset");
        check(next(b,5,A,1,false,true,true).step()==Step.GROUND_1,"clock rewind resets");
        var window=new CombatSequence.Window(A,50,66,2);
        check(window.matches(A,50,2)&&window.matches(A,65,2),"counter valid window");
        check(!window.matches(A,66,2)&&!window.matches(A,49,2),"counter expiry and rewind");
        check(!window.matches(B,55,2)&&!window.matches(A,55,3),"counter target and epoch binding");
        System.out.println("PASS "+checks+" checks");
    }
}
