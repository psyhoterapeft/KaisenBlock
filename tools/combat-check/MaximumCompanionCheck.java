import com.cursedtech.ability.MaximumCompanionProfiles;
import com.cursedtech.ability.ChargedCastTiming;
import com.cursedtech.ability.YutaBalance;
import com.cursedtech.ability.MaximumOutputInputRules;
import com.cursedtech.combat.LineClashRules;
import static com.cursedtech.ability.MaximumCompanionProfiles.*;

public final class MaximumCompanionCheck {
    private static int n;
    static void check(boolean value,String label){if(!value)throw new AssertionError(label);n++;}
    static void near(double a,double b,String label){check(Math.abs(a-b)<.0001,label+" "+a);}
    public static void main(String[] args){
        check(RIKA_COST==90&&RIKA_COOLDOWN==420&&RIKA_RECOVERY==40,"Rika costs");
        check(TOTALITY_COST==70&&TOTALITY_COOLDOWN==900&&TOTALITY_RECOVERY==28,"Totality costs");
        check(FIST_COST==38&&FIST_COOLDOWN==110&&FIST_RECOVERY==28,"Fist costs");
        check(RIKA_COST<=YutaBalance.ENERGY&&TOTALITY_COST<=175&&FIST_COST<=145,"affordable");
        var low=beam(RIKA_MIN,false);var high=beam(RIKA_MAX,false);var domain=beam(RIKA_MAX,true);
        near(low.damage(),48,"minimum Rika damage");near(high.damage(),60,"maximum Rika damage");
        near(low.range(),42,"minimum range");near(high.range(),52,"maximum range");
        near(low.radius(),2.1,"minimum radius");near(high.radius(),2.75,"maximum radius");
        near(domain.damage(),68,"domain damage");near(domain.range(),60,"domain range");near(domain.radius(),3,"domain radius");
        near(beam(21,false).damage(),54,"midpoint");
        check(beam(-1,false).equals(low)&&beam(1000,false).equals(high),"beam clamps");
        near(YutaBalance.beam(false),36,"ordinary beam unchanged");near(YutaBalance.beam(true),46,"ordinary domain unchanged");
        near(LineClashRules.resolvePair(low.damage(),46).first(),0,"minimum charged beam draws WCS");
        near(LineClashRules.resolvePair(high.damage(),46).first(),14,"full charged beam wins WCS");
        near(LineClashRules.resolvePair(domain.damage(),46).first(),22,"domain charged beam residual");
        check(totality(TOTALITY_MIN).life()==600&&totality(TOTALITY_MAX).life()==900,"Totality life endpoints");
        check(totality(17).life()==750,"Totality midpoint");
        check(totality(0).equals(totality(TOTALITY_MIN))&&totality(100).equals(totality(TOTALITY_MAX)),"Totality clamps");
        var first=fist(FIST_MIN);var last=fist(FIST_MAX);
        near(first.first(),11,"first hit min");near(last.first(),14,"first hit max");
        near(first.echo(),15,"echo min");near(last.echo(),20,"echo max");
        near(first.splash(),6,"splash min");near(last.splash(),9,"splash max");
        near(first.radius(),4.2,"radius min");near(last.radius(),5.8,"radius max");
        near(fist(13).echo(),17.5,"midpoint");check(first.delay()==5&&last.delay()==5,"fixed echo delay");
        check(fist(-1).equals(first)&&fist(100).equals(last),"fist clamps");
        for(int i=RIKA_MIN+1;i<=RIKA_MAX;i++){check(beam(i,false).damage()>beam(i-1,false).damage(),"beam monotonically increases");}
        for(int i=TOTALITY_MIN+1;i<=TOTALITY_MAX;i++){check(totality(i).life()>totality(i-1).life(),"summon duration monotonic");}
        for(int i=FIST_MIN+1;i<=FIST_MAX;i++){check(fist(i).echo()>fist(i-1).echo()&&fist(i).radius()>fist(i-1).radius(),"echo/radius monotonic");}
        check(ChargedCastTiming.afterCharge(RIKA_COOLDOWN,RIKA_RECOVERY,RIKA_MAX).recoveryTicks()==15,"full beam recovery");
        check(ChargedCastTiming.afterCharge(TOTALITY_COOLDOWN,TOTALITY_RECOVERY,TOTALITY_MAX).recoveryTicks()==7,"full summon recovery");
        check(ChargedCastTiming.afterCharge(FIST_COOLDOWN,FIST_RECOVERY,FIST_MAX).recoveryTicks()>last.delay(),"echo completes before recovery");
        check(MaximumOutputInputRules.resolve(false,true,false)==MaximumOutputInputRules.Mode.INSTANT,"ordinary input unchanged");
        check(MaximumOutputInputRules.resolve(true,true,false)==MaximumOutputInputRules.Mode.MAXIMUM_OUTPUT,"modifier selects new profiles");
        System.out.println("PASS "+n+" checks");
    }
}
