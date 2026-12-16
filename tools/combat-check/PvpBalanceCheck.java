import com.cursedtech.combat.PvpBalance;
import com.cursedtech.domain.DomainPlayerRules;
import java.util.Random;

public final class PvpBalanceCheck {
    private static int n;
    static void check(boolean b,String label){if(!b)throw new AssertionError(label);n++;}
    static void near(float a,float b,String label){check(Math.abs(a-b)<.0001f,label+" "+a+" != "+b);}
    public static void main(String[] args){
        for(String c:new String[]{"gojo","sukuna","megumi","yuta",""})near(PvpBalance.health(c),120,"HP "+c);
        near(PvpBalance.health("yuji"),140,"melee HP");
        String[] ids={"blue","red","purple","blink","void_domain","dismantle","cleave","fuga","world_slash","shrine","divine_dogs","nue","shadow_dive","garden","black_flash","divergent_fist","dash","combo","yuta_slash","rika_summon","rika_beam","reverse_heal","sword_domain"};
        int[] old={150,135,640,38,1800,28,95,420,900,1800,560,480,110,1800,65,38,27,100,36,880,240,180,1800};
        int[] expected={200,200,900,80,2400,65,160,640,1200,2400,800,680,180,2400,115,80,60,160,70,1120,360,280,2400};
        for(int i=0;i<ids.length;i++){
            int next=PvpBalance.cooldown(ids[i],old[i]);
            check(next==expected[i]&&next>old[i],"cooldown "+ids[i]);
            check(PvpBalance.recovery(ids[i],4)>=8,"anti rotation "+ids[i]);
        }
        for(int ticks:new int[]{360,230,880,620,420,900,110})check(PvpBalance.maximumCooldown(ticks)>ticks,"maximum cooldown");
        for(int i=0;i<4;i++)for(float hp:new float[]{120,140}){
            near(PvpBalance.damage(100000,hp,i),hp*(i==3?.04f:.18f),"single hit cap");
            check(PvpBalance.damage(100000,hp,i)<hp,"no technique one shot");
        }
        near(PvpBalance.damage(10,120,0),8,"physical");
        near(PvpBalance.damage(10,120,1),7,"cursed");
        near(PvpBalance.damage(10,120,2),6.5f,"projectile");
        near(PvpBalance.damage(5.25f,120,3),2.625f,"shrine pulse");
        near(PvpBalance.damage(Float.NaN,120,1),0,"invalid");
        var w=new PvpBalance.DamageWindow();
        near(w.remaining(120,0),30,"full budget");
        w.record(0,21.6f);near(w.remaining(120,0),8.4f,"remaining after hit");
        w.record(0,8.4f);near(w.remaining(120,0),0,"same tick cap");
        near(w.remaining(120,19),0,"rolling not fixed window");
        near(w.remaining(120,20),30,"expires");
        w.record(20,12);w.record(25,10);near(w.remaining(120,39),8,"overlap");
        near(w.remaining(120,40),20,"first expires");
        near(w.remaining(120,45),30,"second expires");
        w.record(46,8);near(w.remaining(120,44),30,"clock rewind clears");
        w.record(44,100);w.clear();near(w.remaining(140,44),35,"respawn clear");
        Random rng=new Random(42);float[] history=new float[2000];
        for(int tick=0;tick<history.length;tick++){
            float total=0;for(int t=Math.max(0,tick-19);t<tick;t++)total+=history[t];
            near(w.remaining(120,tick),Math.max(0,30-total),"rolling random "+tick);
            float hit=Math.min(w.remaining(120,tick),PvpBalance.damage(rng.nextFloat()*150,120,rng.nextInt(4)));
            w.record(tick,hit);history[tick]=hit;
        }
        check(!DomainPlayerRules.exempt(true,false)&&!DomainPlayerRules.exempt(true,true),"all player modes restricted");
        check(DomainPlayerRules.exempt(false,true),"nonplayer spectator");
        check(DomainPlayerRules.permitsDestination(true,18,19),"inside permitted");
        check(!DomainPlayerRules.permitsDestination(true,18.1,19),"no exit");
        check(!DomainPlayerRules.permitsDestination(false,19.5,19),"no entry");
        check(DomainPlayerRules.permitsDestination(false,20,19),"outside permitted");
        check(!DomainPlayerRules.permitsDestination(false,Double.NaN,19),"invalid position");
        check(DomainPlayerRules.immobilizes(true,true,true,true,false),"enemy locked");
        check(!DomainPlayerRules.immobilizes(true,true,true,true,true),"simple domain protects");
        check(!DomainPlayerRules.immobilizes(true,true,true,false,false),"owner or contested exempt from freeze");
        check(!DomainPlayerRules.immobilizes(true,false,true,true,false),"other domains not immobilizing");
        check(!DomainPlayerRules.permitsTeleport(true,true,true),"locked teleport");
        check(!DomainPlayerRules.permitsTeleport(false,true,false),"cross dimension escape");
        check(DomainPlayerRules.permitsTeleport(true,true,false),"owner within barrier");
        check(DomainPlayerRules.permitsTeleport(false,false,false),"untrapped dimension travel");
        System.out.println("PASS "+n+" checks");
    }
}
