import com.cursedtech.client.fx.FxDraw;
import com.sun.management.ThreadMXBean;
import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

/** Compile with named Minecraft (1.21.1) and JOML, then run with java -cp ... FxGeometryCheck. */
public final class FxGeometryCheck {
    private static volatile long checksum;
    private static final int COL=0x9FE8AD51;
    private record Vertex(float x,float y,float z,int argb) {}
    private static class Sink implements VertexConsumer {
        long hash;
        int n;
        float x,y,z;
        public VertexConsumer vertex(float x,float y,float z){this.x=x;this.y=y;this.z=z;return this;}
        public VertexConsumer color(int r,int g,int b,int a){
            n++;
            hash+=Float.floatToIntBits(x)^Float.floatToIntBits(y)^Float.floatToIntBits(z)^((a<<24)|(r<<16)|(g<<8)|b);
            return this;
        }
        public VertexConsumer texture(float u,float v){throw new AssertionError("not a textured mesh");}
        public VertexConsumer overlay(int u,int v){throw new AssertionError("not an overlay");}
        public VertexConsumer light(int u,int v){throw new AssertionError("not a lightmap pass");}
        public VertexConsumer normal(float x,float y,float z){throw new AssertionError("not a normal pass");}
    }
    private static final class Recording extends Sink {
        final List<Vertex> vertices=new ArrayList<>();
        @Override public VertexConsumer color(int r,int g,int b,int a){
            vertices.add(new Vertex(x,y,z,(a<<24)|(r<<16)|(g<<8)|b));return this;
        }
    }
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static Vec3d point(Vec3d c,double r,double t,double p){
        return new Vec3d(c.x+Math.cos(t)*Math.cos(p)*r,c.y+Math.sin(t)*r,c.z+Math.cos(t)*Math.sin(p)*r);
    }
    private static void reference(VertexConsumer sink,Matrix4f m,Vec3d c,double r,int lat,int lon,double min,boolean both) {
        for(int i=0;i<lat;i++)for(int j=0;j<lon;j++){
            double t0=min+(Math.PI/2-min)*i/lat,t1=min+(Math.PI/2-min)*(i+1)/lat;
            double p0=Math.PI*2*j/lon,p1=Math.PI*2*(j+1)/lon;
            Vec3d a=point(c,r,t0,p0),b=point(c,r,t0,p1),d=point(c,r,t1,p0),cc=point(c,r,t1,p1);
            vertex(sink,m,a);vertex(sink,m,b);vertex(sink,m,cc);vertex(sink,m,d);
            if(both){vertex(sink,m,a);vertex(sink,m,d);vertex(sink,m,cc);vertex(sink,m,b);}
        }
    }
    private static void vertex(VertexConsumer sink,Matrix4f m,Vec3d v){
        sink.vertex(m,(float)v.x,(float)v.y,(float)v.z).color(232,173,81,159);
    }
    private static void meshParity() {
        var m=new Matrix4f().rotateX(.231f).rotateY(1.13f).translate(1.2f,.03f,-4f);
        for(double min:new double[]{-Math.PI/2,0,-.55})for(boolean both:new boolean[]{false,true}){
            var c=new Vec3d(-29998000.37,.25,3.8);
            for(int[] detail:new int[][]{{4,6},{10,16},{18,48}}){
                var expected=new Recording();var got=new Recording();
                reference(expected,m,c,.82,detail[0],detail[1],min,both);
                FxDraw.sphere(got,m,c,.82,COL,detail[0],detail[1],min,both);
                check(got.vertices.equals(expected.vertices),"exact position, winding and channels for "+min+"/"+both);
            }
        }
        Vec3d c=new Vec3d(1712,1,-.114);
        for(int seg : new int[]{8,40,64}) for(double h : new double[]{0, .35}) {
            double r0=2.2,r1=3.5;
            Recording ref=new Recording(), actual=new Recording();
            for(int i=0;i<seg;i++) {
                double a=Math.PI*2*i/seg, b=Math.PI*2*(i+1)/seg;
                FxDraw.quad(ref,m,c.add(Math.cos(a)*r0,0,Math.sin(a)*r0),c.add(Math.cos(b)*r0,0,Math.sin(b)*r0),
                    c.add(Math.cos(b)*r1,h,Math.sin(b)*r1), c.add(Math.cos(a)*r1,h,Math.sin(a)*r1), 81,99,true);
            }
            if(h==0)FxDraw.ring(actual,m,c,r0,r1,81,99,seg);
            else FxDraw.cylinder(actual,m,c,r0,r1,h,81,99,seg);
            if(!actual.vertices.equals(ref.vertices)) throw new AssertionError("band "+seg);
        }
        System.out.println("ring/cylinder parity: 6 meshes");
        System.out.println("vertex parity: 18 meshes, including far coordinates/both windings and same subdivision with varying latMin");
    }
    private static void series(Sink s,Matrix4f m,Vec3d c,int count,boolean direct){
        long before=s.n;
        for(int i=0;i<count;i++){
            // Vary radius like an actor's pulse, without changing topology.
            double r=.92+.004*(i%13);
            if(direct)reference(s,m,c,r,10,16,-Math.PI/2,true);
            else FxDraw.sphere(s,m,c,r,COL,10,16,-Math.PI/2,true);
        }
        check(s.n-before==count*1280,"same vertex work");
        checksum=s.hash;
    }
    // Frozen geometric reference, not a call to production beam/slash. Preserve winding and byte colors.
    /** Two crossed tapered quads along dir. */
    private static void referenceBeam(VertexConsumer vc, Matrix4f m, Vec3d from, Vec3d dir, double len, double w0, double w1, int c0, int c1) {
        Vec3d n = dir.normalize();
        Vec3d u = FxDraw.perp(n);
        Vec3d v = n.crossProduct(u).normalize();
        Vec3d to = from.add(n.multiply(len));
        for (Vec3d k : new Vec3d[]{u, v}) {
            FxDraw.quad(vc, m, from.add(k.multiply(w0)), from.subtract(k.multiply(w0)), to.subtract(k.multiply(w1)), to.add(k.multiply(w1)), c0, c1, true);
        }
    }

    /** Crescent slash perpendicular to normal. progress 0..1 controls how much of the arc is drawn. */
    private static void referenceSlash(VertexConsumer vc, Matrix4f m, Vec3d c, Vec3d normal, double radius, double thick, double roll,
                             double progress, int edge, int core) {
        Vec3d n = normal.lengthSquared() < 1.0E-6 ? new Vec3d(0, 0, 1) : normal.normalize();
        Vec3d a = FxDraw.perp(n);
        Vec3d b = n.crossProduct(a).normalize();
        Vec3d e1 = a.multiply(Math.cos(roll)).add(b.multiply(Math.sin(roll)));
        Vec3d e2 = a.multiply(-Math.sin(roll)).add(b.multiply(Math.cos(roll)));
        int seg = 24;
        double span = Math.toRadians(150);
        double start = -span / 2;
        int drawn = Math.max(1, (int) (seg * Math.min(1.0, progress)));
        for (int i = 0; i < drawn; i++) {
            double f0 = i / (double) seg, f1 = (i + 1) / (double) seg;
            double t0 = start + span * f0, t1 = start + span * f1;
            double w0 = thick * Math.sin(Math.PI * f0), w1 = thick * Math.sin(Math.PI * f1);
            Vec3d d0 = e1.multiply(Math.cos(t0)).add(e2.multiply(Math.sin(t0)));
            Vec3d d1 = e1.multiply(Math.cos(t1)).add(e2.multiply(Math.sin(t1)));
            Vec3d o0 = c.add(d0.multiply(radius)), o1 = c.add(d1.multiply(radius));
            Vec3d i0 = c.add(d0.multiply(radius - w0)), i1 = c.add(d1.multiply(radius - w1));
            FxDraw.quad(vc, m, i0, i1, o1, o0, core, edge, true);
        }
    }

    private static void traceParity() {
        var m=new Matrix4f().rotateX(.231f).rotateY(1.13f).translate(1.2f,.03f,-4f);
        int n=0;
        for(var dir:new Vec3d[]{Vec3d.ZERO, new Vec3d(0,0,1e-5),new Vec3d(-1.3,1,.4),
                new Vec3d(0,-1,0),new Vec3d(.1,6,.01)}) {
            for(var c:new Vec3d[]{Vec3d.ZERO,new Vec3d(-12.2,3.2,-6.3),new Vec3d(29999000.5,50,-24000)}) {
                for(double roll:new double[]{0, .48, -3.32}) for(double t:new double[]{0, .01, .5, .99, 1, 2}) {
                    var ref=new Recording();var actual=new Recording();
                    referenceSlash(ref,m,c,dir,2.1,.81,roll,t,0x126AB4C8,COL);
                    FxDraw.slash(actual,m,c,dir,2.1,.81,roll,t,0x126AB4C8,COL);
                    check(actual.vertices.equals(ref.vertices),"slash vertices, colors or winding: "+dir+" @ "+t);
                    n++;
                }
                var ref=new Recording();var actual=new Recording();
                referenceBeam(ref,m,c,dir,105.4,.15,.07,0x126AB4C8,COL);
                FxDraw.beam(actual,m,c,dir,105.4,.15,.07,0x126AB4C8,COL);
                check(actual.vertices.equals(ref.vertices),"crossed beam shape or channels: "+dir);
                n++;
            }
        }
        System.out.println("slash/beam parity: "+n+" meshes");
    }
    private static void traceSeries(Sink s,Matrix4f m,Vec3d c,Vec3d dir,boolean ref){
        int start=s.n;
        for(int i=0;i<160;i++) {
            double roll=i*.117;
            if(ref)referenceSlash(s,m,c,dir,3.2,.12,roll,1,0x12345678,COL);
            else FxDraw.slash(s,m,c,dir,3.2,.12,roll,1,0x12345678,COL);
        }
        for(int i=0;i<720;i++) {
            double len=1+.1*(i%13);
            if(ref)referenceBeam(s,m,c,dir,len,.085,.014,0x12345678,COL);
            else FxDraw.beam(s,m,c,dir,len,.085,.014,0x12345678,COL);
        }
        check(s.n-start==42240,"skip/extra trace vertices");
        checksum=s.hash;
    }
    private static void traceCost(boolean budget) {
        var mx=(ThreadMXBean)ManagementFactory.getThreadMXBean();
        var s=new Sink(); var m=new Matrix4f().rotateY(.6f);
        var c=new Vec3d(-12.2,3.2,-6.3);var d=new Vec3d(3,.31,-7.2);
        long[][] t=new long[2][19], b=new long[2][19];
        for(int i=-180;i<19;i++)for(int j=0;j<2;j++) {
            int mode=(i&1)^j;
            long allocated=mx.getCurrentThreadAllocatedBytes();
            long start=System.nanoTime();
            traceSeries(s,m,c,d,mode==0);
            long elapsed=System.nanoTime()-start;
            if(i>=0){t[mode][i]=elapsed;b[mode][i]=mx.getCurrentThreadAllocatedBytes()-allocated;}
        }
        for(var a:t)Arrays.sort(a);
        for(var a:b)Arrays.sort(a);
        System.out.printf(java.util.Locale.ROOT,
            "160 slashes + 720 crossed beams (42240 vertices), median %.4f -> %.4f ms, allocation %d -> %d B%n",
            t[0][9]/1e6,t[1][9]/1e6,b[0][9],b[1][9]);
        if(budget&&b[0][9]>64*1024)check(b[1][9]<b[0][9]/2,"transient slash and beam heap overhead not reduced");
    }
    public static void main(String[] args) {
        traceParity();
        traceCost(java.util.Arrays.asList(args).contains("--require-budget"));
        meshParity();
        var bean=(ThreadMXBean)ManagementFactory.getThreadMXBean();
        var s=new Sink();var m=new Matrix4f().rotateY(.6f);var c=new Vec3d(-12.2,3.2,-6.3);
        for(int i=0;i<5;i++){series(s,m,c,1000,true);series(s,m,c,1000,false);}
        long[][] t=new long[2][13],bytes=new long[2][13];
        int count=160;
        for(int i=0;i<t[0].length;i++)for(int j=0;j<2;j++){
            int mode=(i&1)^j;
            long allocated=bean.getCurrentThreadAllocatedBytes();
            long start=System.nanoTime();
            series(s,m,c,count,mode==0);
            t[mode][i]=System.nanoTime()-start;
            bytes[mode][i]=bean.getCurrentThreadAllocatedBytes()-allocated;
        }
        for(var a:t)Arrays.sort(a);
        for(var a:bytes)Arrays.sort(a);
        System.out.printf("160 spheres, 204800 vertices, median %.4f -> %.4f ms, allocation %d -> %d B%n",
            t[0][6]/1e6,t[1][6]/1e6,bytes[0][6],bytes[1][6]);
        if(args.length>0&&args[0].equals("--require-budget"))
            check(t[1][6]<t[0][6]*.7,"unchanged tessellation cost dominates repeated primitive submissions");
        System.out.println("FxGeometryCheck passed");
    }
}
