import com.cursedtech.combat.CombatStyle;
import com.cursedtech.combat.GuardRules;
public class CombatStyleCheck {
 static int n;
 static void check(boolean b,String name){if(!b)throw new AssertionError(name);n++;System.out.println("PASS "+name);}
 public static void main(String[] args){
  var g=CombatStyle.of("gojo");var s=CombatStyle.of("sukuna");var m=CombatStyle.of("megumi");var u=CombatStyle.of("yuji");var y=CombatStyle.of("yuta");
  check(g.dodgeTravel()>s.dodgeTravel(),"Gojo mobility");
  check(m.dodgeCost()<s.dodgeCost(),"Megumi efficient evasion");
  check(u.finishStagger()>g.finishStagger(),"Yuji stagger");
  check(y.guardLimit()>m.guardLimit(),"Yuta guard");
  check(s.finishKnockback()>m.finishKnockback(),"Sukuna heavy finish");
  check(CombatStyle.of(null)==CombatStyle.DEFAULT,"unknown safe profile");
  check(GuardRules.front(.5)&&!GuardRules.front(-.5),"front cone");
  check(!GuardRules.front(Double.NaN),"invalid facing");
  check(GuardRules.resolve(10,30,y,false)==GuardRules.Result.BLOCK,"affordable block");
  check(GuardRules.resolve(10,1,y,false)==GuardRules.Result.BREAK,"energy break");
  check(GuardRules.resolve(100,300,y,false)==GuardRules.Result.BREAK,"heavy break");
  check(GuardRules.resolve(100,300,y,true)==GuardRules.Result.BREAK,"creative cannot ignore heavy limit");
  check(GuardRules.resolve(10,0,y,true)==GuardRules.Result.BLOCK,"creative energy exemption");
  check(GuardRules.resolve(Float.NaN,300,y,false)==GuardRules.Result.PASS,"invalid damage");
  check(GuardRules.cost(10)>0&&GuardRules.cost(20)>GuardRules.cost(10),"scaling energy cost");
  System.out.println("PASS "+n+" checks");
 }
}
