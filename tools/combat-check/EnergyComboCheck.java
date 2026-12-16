import com.cursedtech.combat.EnergyRhythm;
import com.cursedtech.combat.TechniqueComboRules;
import java.util.UUID;

public final class EnergyComboCheck {
    static int checks;
    static void check(boolean b,String label){if(!b)throw new AssertionError(label);checks++;}
    static void eq(float a,float b,String label){check(Math.abs(a-b)<.0001f,label+" "+a);}
    public static void main(String[] args){
        var r=new EnergyRhythm();
        r.reset(100);
        eq(r.multiplier(false,false,false),1,"idle");
        eq(r.multiplier(true,false,false),0,"guard");
        eq(r.multiplier(false,false,true),.2f,"burnout");
        eq(r.multiplier(false,true,false),.35f,"recovery");
        r.observe(80);eq(r.multiplier(false,false,false),.35f,"spend");
        for(int i=0;i<20;i++)r.tick();
        eq(r.multiplier(false,false,false),.6f,"combat");
        for(int i=0;i<60;i++)r.tick();
        eq(r.multiplier(false,false,false),1,"idle restored");
        r.activity();eq(r.multiplier(false,false,false),.6f,"damage activity");
        r.reset(100);eq(r.multiplier(false,false,false),1,"reset");
        r.observe(99.9f);eq(r.multiplier(false,false,false),1,"small fluctuation");
        r.snapshot(99.9f);r.observe(99.9f);eq(r.multiplier(false,false,false),1,"snapshot");
        eq(EnergyRhythm.regenerate(99.9f,100,.4f,1),100,"cap");
        eq(EnergyRhythm.regenerate(30,100,.4f,.35f),30.14f,"low recovery");
        eq(EnergyRhythm.regenerate(0,100,.4f,0),0,"guard no regen");
        eq(EnergyRhythm.regenerate(Float.NaN,100,.4f,0),0,"invalid energy");
        var target=new UUID(1,2);var other=new UUID(3,4);
        String[][] pairs={{"dismantle","cleave"},{"divergent_fist","black_flash"},{"black_flash","combo"},{"yuta_slash","rika_beam"}};
        int[] rewards={5,4,5,6};
        for(int i=0;i<pairs.length;i++){
            String a=pairs[i][0],b=pairs[i][1];
            var opener=TechniqueComboRules.hit(null,a,target,100,2);
            check(opener.next()!=null&&opener.bonus()==null,"opener "+a);
            var success=TechniqueComboRules.hit(opener.next(),b,target,120,2);
            check(success.bonus()!=null&&success.bonus().energy()==rewards[i]&&success.next()==null,"success "+b);
            check(TechniqueComboRules.hit(success.next(),b,target,121,2).bonus()==null,"one use");
            check(TechniqueComboRules.hit(opener.next(),b,other,120,2).bonus()==null,"wrong target");
            check(TechniqueComboRules.hit(opener.next(),b,target,120,3).bonus()==null,"epoch");
            check(TechniqueComboRules.hit(opener.next(),b,target,opener.next().expires(),2).bonus()==null,"expiry");
            check(TechniqueComboRules.hit(opener.next(),b,target,99,2).bonus()==null,"time reversal");
            check(TechniqueComboRules.hit(opener.next(),a,target,120,2).bonus()==null,"same ability");
        }
        check(TechniqueComboRules.hit(null,"purple",target,0,0).next()==null,"unsupported");
        check(TechniqueComboRules.hit(null,"cleave",target,0,0).bonus()==null,"no opener no bonus");
        System.out.println("PASS "+checks+" checks");
    }
}
