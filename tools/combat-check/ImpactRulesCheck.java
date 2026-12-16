import com.cursedtech.combat.ImpactRules;
public class ImpactRulesCheck {
 static int n;
 static void check(boolean b,String s){if(!b)throw new AssertionError(s);n++;System.out.println("PASS "+s);}
 public static void main(String[] args){
  check(ImpactRules.chance(0,0)==.4f,"base probability");
  check(ImpactRules.chance(3,0)==.4f,"expired focus");
  check(ImpactRules.chance(1,100)==.5f,"one confirmed hit");
  check(ImpactRules.chance(2,100)==.6f,"two confirmed hits");
  check(ImpactRules.chance(9,100)==.7f,"bounded focus");
  check(ImpactRules.nextFocus(3)==3 && ImpactRules.nextFocus(0)==1,"stack cap");
  check(ImpactRules.hitstop(0)==0&&ImpactRules.hitstop(7)==1&&ImpactRules.hitstop(30)==2,"bounded visual pause");
  check(ImpactRules.terrainRadius("yuji",true,true)>0,"Yuji heavy barehand impact");
  check(ImpactRules.terrainRadius("sukuna",true,true)>0,"Sukuna heavy barehand impact");
  check(ImpactRules.terrainRadius("yuji",false,true)==0,"no ordinary terrain damage");
  check(ImpactRules.terrainRadius("yuji",true,false)==0,"no weapon terrain damage");
  check(ImpactRules.terrainRadius("gojo",true,true)==0,"no universal griefing");
  System.out.println("PASS "+n+" checks");
 }
}
