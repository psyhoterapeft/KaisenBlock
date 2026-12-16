import com.cursedtech.combat.TechniqueComboRules;
import com.cursedtech.combat.DeferredComboRules;
import java.util.UUID;

public final class DeferredComboCheck {
    static int checks;
    static void check(boolean b,String label){if(!b)throw new AssertionError(label);checks++;}
    public static void main(String[] args){
        var a=new UUID(1,2);var b=new UUID(3,4);
        String[][] pairs={{"blue","red"},{"red","blue"},{"blue","purple"},{"red","purple"},{"divine_dogs","nue"},{"nue","divine_dogs"}};
        int[] rewards={5,5,8,8,6,6};
        for(int i=0;i<pairs.length;i++){
            String first=pairs[i][0],second=pairs[i][1];
            int duration=i<4?100:120;
            var open=TechniqueComboRules.hit(null,first,a,100,3);
            check(open.bonus()==null&&open.next()!=null,"opener "+first);
            check(open.next().expires()==100+duration,"window");
            var good=TechniqueComboRules.hit(open.next(),second,a,100+duration-1,3);
            check(good.bonus()!=null&&good.bonus().energy()==rewards[i]&&good.next()==null,"reward "+second);
            check(TechniqueComboRules.hit(good.next(),second,a,150,3).bonus()==null,"consumed");
            check(TechniqueComboRules.hit(open.next(),second,a,100+duration,3).bonus()==null,"expired");
            check(TechniqueComboRules.hit(open.next(),second,b,150,3).bonus()==null,"wrong target");
            check(TechniqueComboRules.hit(open.next(),second,a,150,4).bonus()==null,"epoch");
            check(TechniqueComboRules.hit(open.next(),second,a,99,3).bonus()==null,"clock rollback");
            check(TechniqueComboRules.hit(open.next(),first,a,150,3).bonus()==null,"same technique");
        }
        check(TechniqueComboRules.pair("purple","red")==null,"purple not opener");
        check(TechniqueComboRules.pair("divine_dogs","divine_dogs")==null,"two dogs cannot combo");
        check(TechniqueComboRules.pair("blue","nue")==null,"cross-character unsupported");
        for(int lifetime:new int[]{DeferredComboRules.PROJECTILE_TICKS,DeferredComboRules.SUMMON_TICKS}){
            check(DeferredComboRules.valid(10,10,lifetime,7,7),"creation");
            check(DeferredComboRules.valid(10,10+lifetime-1,lifetime,7,7),"last tick");
            check(!DeferredComboRules.valid(10,10+lifetime,lifetime,7,7),"expired");
            check(!DeferredComboRules.valid(10,9,lifetime,7,7),"rollback");
            check(!DeferredComboRules.valid(10,11,lifetime,7,8),"epoch");
        }
        check(!DeferredComboRules.valid(0,0,0,1,1),"invalid lifetime");
        System.out.println("PASS "+checks+" checks");
    }
}
