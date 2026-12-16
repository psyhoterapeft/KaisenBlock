import com.cursedtech.combat.LineClashRules;
import com.cursedtech.combat.TechniqueClashRules;
import com.cursedtech.ability.YutaBalance;
import java.util.*;

public final class LineClashCheck {
    private static int checks;
    static void check(boolean ok,String label){if(!ok)throw new AssertionError(label);checks++;}
    static void near(double actual,double expected,String label){check(Math.abs(actual-expected)<1e-6,label+" "+actual);}
    static LineClashRules.Point p(double x,double y,double z){return new LineClashRules.Point(x,y,z);}
    static LineClashRules.Contact contact(LineClashRules.Point a,LineClashRules.Point b,LineClashRules.Point c,LineClashRules.Point d,double r){
        return LineClashRules.contact(a,b,c,d,r);
    }
    static LineClashRules.Pair pair(int a,int b,double da,double db){
        return new LineClashRules.Pair(a,b,new LineClashRules.Contact(da,db,p(0,0,0)));
    }
    public static void main(String[] args){
        var head=contact(p(0,0,0),p(36,0,0),p(20,0,0),p(-31,0,0),3.95);
        check(head!=null,"head-on");near(head.firstDistance(),10,"beam halfway");near(head.secondDistance(),10,"slash halfway");near(head.midpoint().x(),10,"shared position");
        var rev=contact(p(20,0,0),p(-31,0,0),p(0,0,0),p(36,0,0),3.95);
        near(rev.firstDistance(),head.secondDistance(),"reverse order");near(rev.secondDistance(),head.firstDistance(),"reverse distance");
        var cross=contact(p(0,0,0),p(36,0,0),p(7,-20,0),p(7,31,0),3.95);
        check(cross!=null,"unequal travel times still intersect instantaneous lines");near(cross.firstDistance(),7,"cross beam");near(cross.secondDistance(),20,"cross slash");
        near(cross.midpoint().x(),7,"cross x");near(cross.midpoint().y(),0,"cross y");
        var skew=contact(p(0,0,0),p(10,0,0),p(5,-5,2),p(5,5,2),2);
        check(skew!=null,"tangent included");near(skew.midpoint().z(),1,"between axes");
        check(contact(p(0,0,0),p(10,0,0),p(5,-5,2.01),p(5,5,2.01),2)==null,"outside radius");
        check(contact(p(0,0,0),p(4,0,0),p(8,-5,0),p(8,5,0),1)==null,"clipped wall or barrier");
        check(contact(p(0,0,0),p(4,0,0),p(7,0,0),p(10,0,0),2)==null,"parallel gap");
        var gap=contact(p(0,0,0),p(4,0,0),p(6,0,0),p(10,0,0),2);
        check(gap!=null,"endpoint tangent");near(gap.firstDistance(),4,"first endpoint");near(gap.secondDistance(),0,"second endpoint");
        var parallel=contact(p(0,0,0),p(10,0,0),p(2,1,0),p(8,1,0),1);
        check(parallel!=null,"parallel overlap");near(parallel.midpoint().x(),5,"parallel midpoint");
        check(contact(p(0,0,0),p(0,0,0),p(1,0,0),p(2,0,0),3)==null,"empty line");
        check(contact(p(Double.NaN,0,0),p(4,0,0),p(1,0,0),p(2,0,0),3)==null,"invalid coordinate");
        check(contact(p(0,0,0),p(4,0,0),p(1,0,0),p(2,0,0),Double.NaN)==null,"invalid radius");
        var ordinary=LineClashRules.resolvePair(YutaBalance.beam(false),46);
        near(ordinary.first(),0,"normal beam stops");near(ordinary.second(),10,"slash residual");
        var amplified=LineClashRules.resolvePair(YutaBalance.beam(true),46);
        near(amplified.first(),0,"amplified draw beam");near(amplified.second(),0,"amplified draw slash");
        var stronger=LineClashRules.resolvePair(60,46);
        near(stronger.first(),14,"future stronger beam wins");near(stronger.second(),0,"slash stops");
        var inverted=LineClashRules.resolvePair(46,YutaBalance.beam(false));
        near(inverted.first(),ordinary.second(),"power symmetric");near(inverted.second(),ordinary.first(),"power symmetric loser");
        near(TechniqueClashRules.linePower(46,ordinary.second(),10,9.9),46,"before collision");
        near(TechniqueClashRules.linePower(46,ordinary.second(),10,10),10,"at collision");
        near(TechniqueClashRules.linePower(36,ordinary.first(),10,11),0,"stopped line behind");
        near(TechniqueClashRules.lineTerrainEnd(10,1.9,true),8.1,"terrain stops before contact");
        double inf=Double.POSITIVE_INFINITY;
        var a=pair(0,1,9,10);var b=pair(0,2,2,3);var c=pair(1,3,4,5);
        var selected=LineClashRules.match(4,List.of(a,b,c),new double[]{inf,inf,inf,inf});
        check(selected.equals(List.of(b,c)),"one pair per line nearest first");
        check(LineClashRules.match(4,List.of(c,a,b),new double[]{inf,inf,inf,inf}).equals(selected),"candidate order independent");
        check(LineClashRules.match(4,List.of(b),new double[]{1,inf,inf,inf}).isEmpty(),"earlier projectile on first preempts");
        check(LineClashRules.match(4,List.of(b),new double[]{inf,inf,2,inf}).isEmpty(),"earlier projectile on second preempts");
        check(LineClashRules.match(4,List.of(b),new double[]{2,inf,3,inf}).size()==1,"line wins exact distance tie");
        check(LineClashRules.match(4,List.of(b,b),new double[]{inf,inf,inf,inf}).size()==1,"duplicate pair ignored");
        check(LineClashRules.match(0,List.of(),new double[]{}).isEmpty(),"idle batch");
        Random rng=new Random(42);
        for(int i=0;i<1000;i++){
            var q=p(rng.nextDouble()*20,rng.nextDouble()*20,rng.nextDouble()*20);
            var r=p(rng.nextDouble()*20,rng.nextDouble()*20,rng.nextDouble()*20);
            var s=p(rng.nextDouble()*20,rng.nextDouble()*20,rng.nextDouble()*20);
            var t=p(rng.nextDouble()*20,rng.nextDouble()*20,rng.nextDouble()*20);
            var ab=contact(q,r,s,t,3.95);var ba=contact(s,t,q,r,3.95);
            check((ab==null)==(ba==null),"random contact symmetric "+i);
            if(ab!=null){near(ab.firstDistance(),ba.secondDistance(),"random distance A");near(ab.secondDistance(),ba.firstDistance(),"random distance B");}
        }
        System.out.println("PASS "+checks+" checks");
    }
}
