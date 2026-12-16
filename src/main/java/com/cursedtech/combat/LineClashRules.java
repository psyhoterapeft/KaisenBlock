package com.cursedtech.combat;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Pure finite-segment geometry and deterministic, one-contact-per-release matching. */
public final class LineClashRules {
    private LineClashRules() {}
    public record Point(double x,double y,double z) {
        Point add(Point o){return new Point(x+o.x,y+o.y,z+o.z);}
        Point sub(Point o){return new Point(x-o.x,y-o.y,z-o.z);}
        Point mul(double f){return new Point(x*f,y*f,z*f);}
        double dot(Point o){return x*o.x+y*o.y+z*o.z;}
        double norm2(){return dot(this);}
        boolean finite(){return Double.isFinite(x)&&Double.isFinite(y)&&Double.isFinite(z);}
    }
    public record Contact(double firstDistance,double secondDistance,Point midpoint) {}
    public record Pair(int first,int second,Contact contact) {}
    public record Residual(float first,float second) {}
    public static Residual resolvePair(float first,float second){
        var result=TechniqueClashRules.resolve(first,second);
        return new Residual(
            result.outcome()==TechniqueClashRules.Outcome.FIRST_WINS?result.remainingPower():0,
            result.outcome()==TechniqueClashRules.Outcome.SECOND_WINS?result.remainingPower():0);
    }
    private static double clamp(double t,double max){return Math.max(0,Math.min(max,t));}

    /** The closest independent points of two finite lines; parallel overlap uses its midpoint. */
    public static Contact contact(Point a,Point b,Point c,Point d,double radius){
        if(!a.finite()||!b.finite()||!c.finite()||!d.finite()||!Double.isFinite(radius)||radius<0)return null;
        Point u=b.sub(a),v=d.sub(c),r=a.sub(c);
        double l=Math.sqrt(u.norm2()),m=Math.sqrt(v.norm2());
        if(!Double.isFinite(l)||!Double.isFinite(m)||l<.05||m<.05)return null;
        u=u.mul(1/l);v=v.mul(1/m);
        double uv=u.dot(v),ur=u.dot(r),vr=v.dot(r);
        double denom=1-uv*uv,s,t;
        if(denom<1e-10){
            double cProjection=-ur,dProjection=cProjection+uv*m;
            double lo=Math.max(0,Math.min(cProjection,dProjection));
            double hi=Math.min(l,Math.max(cProjection,dProjection));
            s=lo<=hi?(lo+hi)*.5:clamp((cProjection+dProjection)*.5,l);
            t=clamp(vr+uv*s,m);
            s=clamp(uv*t-ur,l);
        }else{
            s=clamp((uv*vr-ur)/denom,l);
            t=clamp(vr+uv*s,m);
            s=clamp(uv*t-ur,l);
        }
        Point first=a.add(u.mul(s)),second=c.add(v.mul(t));
        if(first.sub(second).norm2()>radius*radius+1e-9)return null;
        return new Contact(s,t,first.add(second).mul(.5));
    }

    /** Sorted by physical contact distance; earlier projectile contacts preempt line pairs. */
    public static List<Pair> match(int size,List<Pair> candidates,double[] projectileDistances){
        if(projectileDistances.length!=size)throw new IllegalArgumentException("candidate count");
        var sorted=new ArrayList<>(candidates);
        sorted.sort(Comparator.comparingDouble((Pair p)->Math.max(p.contact.firstDistance,p.contact.secondDistance))
            .thenComparingDouble(p->Math.min(p.contact.firstDistance,p.contact.secondDistance))
            .thenComparingInt(Pair::first).thenComparingInt(Pair::second));
        boolean[] used=new boolean[size];
        var result=new ArrayList<Pair>();
        for(Pair p:sorted){
            int a=p.first,b=p.second;
            if(a<0||b<=a||b>=size||used[a]||used[b])continue;
            if(p.contact.firstDistance>projectileDistances[a]||p.contact.secondDistance>projectileDistances[b])continue;
            used[a]=used[b]=true;result.add(p);
        }
        return List.copyOf(result);
    }
}
