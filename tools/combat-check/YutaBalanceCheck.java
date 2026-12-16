import com.cursedtech.ability.YutaBalance;
public class YutaBalanceCheck {
    static int checks;
    static void check(boolean b,String name){if(!b)throw new AssertionError(name);checks++;System.out.println("PASS "+name);}
    public static void main(String[] args){
        check(YutaBalance.ENERGY==300,"energy pool");
        check(YutaBalance.RIKA_LIFE==800 && YutaBalance.RIKA_COOLDOWN>YutaBalance.RIKA_LIFE,"bounded summon uptime");
        check(YutaBalance.slash(false,false,false)==16f,"base slash");
        check(YutaBalance.slash(true,false,false)==20f,"bond slash");
        check(YutaBalance.slash(true,true,false)==24f,"domain slash");
        check(YutaBalance.slash(false,false,true)==21f,"charged slash");
        check(YutaBalance.slash(true,true,true)==30f,"amplified charged slash");
        check(YutaBalance.beam(false)==36f&&YutaBalance.beam(true)==46f,"beam damage");
        check(YutaBalance.heal(false)==12f&&YutaBalance.heal(true)==16f,"healing");
        check(YutaBalance.RIKA_HEALTH==80&&YutaBalance.swipe(false)==11f&&YutaBalance.swipe(true)==15f,"Rika stats");
        check(YutaBalance.SWORD_DAMAGE==6.5f&&YutaBalance.SWORD_INTERVAL==20,"sure hit pulse");
        check(YutaBalance.canMark(true,true,true,false)&&!YutaBalance.canMark(true,true,false,false)&&!YutaBalance.canMark(true,true,true,true)&&!YutaBalance.canMark(false,true,true,false),"mark eligibility");
        System.out.println("PASS "+checks+" checks");
    }
}
