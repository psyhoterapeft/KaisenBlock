import com.cursedtech.domain.DomainBalance;
import com.cursedtech.combat.PvpBalance;

public final class DomainBalanceCheck {
    private static int n;
    static void check(boolean b,String label){if(!b)throw new AssertionError(label);n++;}
    static void near(float a,float b,String label){check(Math.abs(a-b)<.00001f,label+" "+a+" != "+b);}
    record Fight(int seconds,float voidHp,float shrineHp){}
    static Fight simulate(float a,float b,boolean reversed){
        int i=0;
        while(a>0&&b>0&&i<14){
            float da=Math.min(DomainBalance.MAX_CLASH_LOSS,DomainBalance.clashPressure("void","shrine",b));
            float db=Math.min(DomainBalance.MAX_CLASH_LOSS,DomainBalance.clashPressure("shrine","void",a));
            if(reversed){b-=db;a-=da;}else{a-=da;b-=db;}
            i++;
        }
        return new Fight(i,a,b);
    }
    public static void main(String[] args){
        near(DomainBalance.refinement("void"),1.25f,"void refinement");
        near(DomainBalance.refinement("shrine"),1f,"shrine unchanged");
        near(DomainBalance.refinement("swords"),.90f,"swords unchanged");
        near(DomainBalance.refinement("garden"),.65f,"garden unchanged");
        near(DomainBalance.barrierMultiplier("void"),1.25f,"void durability");
        for(String type:new String[]{"shrine","swords","garden"})near(DomainBalance.barrierMultiplier(type),1f,"durability unchanged "+type);
        check(DomainBalance.VOID_DURATION==280,"14 seconds");
        near(DomainBalance.VOID_PULSE_DAMAGE,6,"void raw pulse");
        near(PvpBalance.damage(DomainBalance.VOID_PULSE_DAMAGE,120,3),3,"balanced PvP pulse");
        near(DomainBalance.clashPressure("void","shrine",1),.096f,"incoming");
        near(DomainBalance.clashPressure("shrine","void",1),.15f,"outgoing");
        near(DomainBalance.clashPressure("shrine","shrine",1),.12f,"equal opponents unchanged");
        near(DomainBalance.clashPressure("shrine","void",2),.15f,"fraction cap");
        near(DomainBalance.clashPressure("shrine","void",-1),.08125f,"fraction floor");
        Fight equal=simulate(1,1,false);
        check(equal.seconds==8&&equal.voidHp>0&&equal.shrineHp<=0,"equal start favors void");
        check(equal.equals(simulate(1,1,true)),"order independent");
        check(equal.seconds<DomainBalance.VOID_DURATION/20,"clash resolves before expiry");
        Fight damaged=simulate(.5f,1,false);
        check(damaged.voidHp<=0&&damaged.shrineHp>0,"Sukuna can still win");
        check(simulate(.75f,1,false).voidHp>0,"moderately damaged Void can win narrowly");
        check(14*PvpBalance.damage(DomainBalance.VOID_PULSE_DAMAGE,120,3)<120,"void alone cannot kill healthy player");
        System.out.printf(java.util.Locale.ROOT,"PASS %d checks; equal clash %ds, Void HP %.2f%%, Shrine %.2f%%%n",n,equal.seconds,equal.voidHp*100,Math.max(0,equal.shrineHp)*100);
    }
}
