package com.cursedtech.client.render;

import com.cursedtech.client.fx.FxDraw;
import com.sun.management.ThreadMXBean;
import java.lang.management.ManagementFactory;
import java.util.Arrays;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

/** Exercise the actual head-local and projectile geometry without a GL context. */
public final class JogoVolcanicsCheck {
    private static class Sink implements VertexConsumer {
        int count, hot, amber;
        double min = Double.POSITIVE_INFINITY, max = Double.NEGATIVE_INFINITY, width, back;
        public VertexConsumer vertex(float x, float y, float z) {
            check(Float.isFinite(x+y+z), "non-finite vertex");
            min = Math.min(min, y);
            max = Math.max(max, y);
            width = Math.max(width, Math.abs(x));
            back = Math.min(back, z);
            return this;
        }
        public VertexConsumer color(int r,int g,int b,int a) {
            count++;
            if (r > 220 && g > 55) hot++;
            if (r==255 && g==218 && b==70) amber++;
            return this;
        }
        public VertexConsumer texture(float u,float v) { throw new AssertionError(); }
        public VertexConsumer overlay(int u,int v) { throw new AssertionError(); }
        public VertexConsumer light(int u,int v) { throw new AssertionError(); }
        public VertexConsumer normal(float x,float y,float z) { throw new AssertionError(); }
    }

    private static void check(boolean b,String message) { if(!b)throw new AssertionError(message); }

    /** Prior-release geometry oracle, kept out of the shipped client. */
    private static void referenceCrater(VertexConsumer out, Matrix4f m, double time, float heat, float detail) {
        Vec3d vent = new Vec3d(0,29.54/16,-1.68/16);
        double pulse=.9+.1*Math.sin(time*.49);
        FxDraw.ring(out,m,vent,0,.063,0xFFFFF3A9,0xFFFF5708,10);
        FxDraw.cylinder(out,m,vent,.063,.039,(.049+.103*heat)*pulse,
            ((int)(heat*135)<<24) | 0xFF7013,0x00FF3500,8);
        for (int i=0;i<Math.clamp((int)(7*detail),0,7);i++) {
            double q=(time*(.029+.019*heat)+i*.381966)%1;
            double a=i*2.399963+q*1.6;
            double radius=.019+q*q*.121;
            Vec3d pos=vent.add(radius*Math.cos(a),.04+q*(.20+.36*heat),radius*Math.sin(a));
            if (i%3==0)
                FxDraw.sphere(out,m,pos,.025+q*.067,((int)(48*Math.sin(q*Math.PI))<<24)|0x56434A,2,5,-Math.PI/2,false);
            else
                FxDraw.sphere(out,m,pos,.009*(1-q*.65),((int)((1-q)*224)<<24)|0xFFB32C,2,4,-Math.PI/2,false);
        }
    }

    private static final class Buffer extends Sink {
        final int[] rgbaAndXyz = new int[4*392];
        float x,y,z;
        public VertexConsumer vertex(float x,float y,float z) {this.x=x;this.y=y;this.z=z;return this;}
        public VertexConsumer color(int r,int g,int b,int a) {
            rgbaAndXyz[count*4]=a<<24|r<<16|g<<8|b;
            rgbaAndXyz[count*4+1]=Float.floatToIntBits(x);
            rgbaAndXyz[count*4+2]=Float.floatToIntBits(y);
            rgbaAndXyz[count*4+3]=Float.floatToIntBits(z);
            count++;
            return this;
        }
    }

    private static void traceCore() {
        Buffer baseline=new Buffer(), current=new Buffer();
        Matrix4f pose=new Matrix4f().translate(-1.3f,.6f,12).rotateY(1.33f).rotateX(-.2f).scale(1.61f);
        for (int i=0;i<240;i++) {
            float heat=new float[]{.32f,.51f,.62f,.70f,.89f,1f}[i%6];
            baseline.count=current.count=0;
            referenceCrater(baseline,pose,i*.731,heat,1f);
            JogoVolcanics.crater(current,pose,i*.731,heat,1f,true);
            check(current.count==392 && Arrays.equals(baseline.rgbaAndXyz,current.rgbaAndXyz),"action crater altered");
            current.count=0;
            JogoVolcanics.crater(current,pose,i*.731,heat,1f,false);
            for (int v=0;v<104;v++) {
                int prior=v<40 ? (v/4)*8+v%4 : v+40;
                for (int channel=0;channel<4;channel++)
                    check(baseline.rgbaAndXyz[prior*4+channel]==current.rgbaAndXyz[v*4+channel],"cold glow/neck changed");
            }
        }
        System.out.println("JOGO_CRATER_TRACE_PASS 240 exact cast meshes and matching cold disc/throat");
    }

    private static volatile int checksum;
    private static final int RUN=2048;
    private static void series(Buffer sink, Matrix4f matrix, boolean reference) {
        int verify=0;
        for (int i=0;i<RUN;i++) {
            sink.count=0;
            if (reference) referenceCrater(sink,matrix,i*.213,.32f,1);
            else JogoVolcanics.crater(sink,matrix,i*.213,.32f,1,false);
            verify+=sink.rgbaAndXyz[sink.count*4-1]^sink.count;
        }
        checksum=verify;
    }
    private static void profile() {
        ThreadMXBean bean=(ThreadMXBean)ManagementFactory.getThreadMXBean();
        check(bean.isThreadAllocatedMemorySupported(),"thread allocation counters not supported");
        bean.setThreadAllocatedMemoryEnabled(true);
        var sink=new Buffer();
        var matrix=new Matrix4f().translate(.13f,-.2f,8).rotateY(1.33f).scale(1.61f);
        for (int i=0;i<24;i++) {series(sink,matrix,true);series(sink,matrix,false);}
        long[][] cpu=new long[2][13],bytes=new long[2][13];
        for (int i=0;i<13;i++) for (int q=0;q<2;q++) {
            int k=(i+q)&1;
            long a=bean.getCurrentThreadAllocatedBytes(), t=System.nanoTime();
            series(sink,matrix,k==0);
            cpu[k][i]=System.nanoTime()-t;
            bytes[k][i]=bean.getCurrentThreadAllocatedBytes()-a;
        }
        for (int k=0;k<2;k++) {Arrays.sort(cpu[k]);Arrays.sort(bytes[k]);}
        System.out.printf(java.util.Locale.ROOT,
            "CPU sink %d cold craters: %d → %d vertices; median %.4f → %.4f ms, allocated %d → %d B%n",
            RUN,RUN*392,RUN*188,cpu[0][6]/1e6,cpu[1][6]/1e6,bytes[0][6],bytes[1][6]);
    }

    public static void main(String[] args) {
        Matrix4f identity = new Matrix4f();
        for (int tick=0;tick<60;tick++) {
            for (float detail : new float[]{0, 1}) {
                for (float heat : new float[]{.32f, .9f}) for (boolean active : new boolean[]{false,true}) {
                    Sink crater = new Sink();
                    JogoVolcanics.crater(crater,identity,tick,heat,detail,active);
                    int expected = active ? (detail==0 ? 144 : 392) : (detail==0 ? 104 : 188);
                    check(crater.count==expected && crater.hot>0, "missing or excessive crater art: " + crater.count);
                    check(crater.min>1.8 && crater.max<2.6 && crater.width<.32, "emission detached from authored head");
                    if (detail==0) check(crater.max < 2.03, "smoke retained at zero density");
                }
                for (Vec3d v: new Vec3d[]{Vec3d.ZERO, new Vec3d(0,0,1.3), new Vec3d(0,1.3,0)}) {
                    Sink insect = new Sink();
                    JogoVolcanics.insect(insect,identity,v,tick,detail>0);
                    check(insect.count>40 && insect.count<=640 && insect.count%4 == 0 && insect.hot>0, "missing or excessive insect art");
                    if(detail>0) check(insect.amber>0, "missing segmented abdomen");
                    if(v==Vec3d.ZERO) check(insect.width>.19 && insect.min>-.16 && insect.max<.65,"hover silhouette");
                    if(v.z>0) check(insect.back<-.5, "dash trail not opposite velocity");
                }
            }
        }
        for (int sign : new int[]{-1,1}) {
            float fade = JogoVolcanics.plumeDetail(new Matrix4f().translation(0,0,36*sign),1);
            check(fade==.5f, "directional rather than radial distance budget");
            check(JogoVolcanics.plumeDetail(new Matrix4f().translation(48*sign,0,0),1)==0, "far plume retained");
        }
        check(JogoVolcanics.plumeDetail(identity,.43f)==.43f, "near density not preserved");
        check(JogoVolcanics.plumeDetail(identity,Float.NaN)==0, "invalid density");
        check(JogoVolcanics.plumeDetail(new Matrix4f().translation(Float.POSITIVE_INFINITY,0,0),1)==0, "invalid position");
        traceCore();
        System.out.println("JOGO_VOLCANICS_PASS 480 idle/action crater poses / 360 swarm poses / radial LOD");
        if (args.length==1 && args[0].equals("--profile")) profile();
    }
}
