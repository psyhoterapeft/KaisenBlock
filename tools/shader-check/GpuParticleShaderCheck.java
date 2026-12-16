import com.cursedtech.client.render.GpuParticlePass;
import com.cursedtech.client.render.RenderBudget;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL32.*;

public final class GpuParticleShaderCheck {
    static final int SIZE=128;
    static void check(boolean b,String msg){if(!b)throw new AssertionError(msg);}
    static FloatBuffer f(float... a){return BufferUtils.createFloatBuffer(a.length).put(a).flip();}
    static FloatBuffer identity(){return f(1,0,0,0,0,1,0,0,0,0,1,0,0,0,0,1);}
    static FloatBuffer projection(){return f(1,0,0,0,0,1,0,0,0,0,-100.1f/99.9f,-1,0,0,-20f/99.9f,0);}
    static GpuParticlePass.Emitter emitter(int mode,float age,int seed,int count){
        return new GpuParticlePass.Emitter(0,0,-6,1,0,0,1,age,40,0xA040FF,mode,seed,count);
    }
    static void clear(double depth){
        glDepthMask(true);glColorMask(true,true,true,true);glClearColor(.03f,.03f,.03f,.6f);glClearDepth(depth);
        glClear(GL_COLOR_BUFFER_BIT|GL_DEPTH_BUFFER_BIT);
    }
    static byte[] read(){
        var pixels=BufferUtils.createByteBuffer(SIZE*SIZE*4);glReadPixels(0,0,SIZE,SIZE,GL_RGBA,GL_UNSIGNED_BYTE,pixels);
        byte[] bytes=new byte[pixels.remaining()];pixels.get(bytes);return bytes;
    }
    static int lit(byte[] pixels){
        int n=0;for(int i=0;i<pixels.length;i+=4){if((pixels[i]&255)>16||(pixels[i+2]&255)>16)n++;check((pixels[i+3]&255)==153,"alpha unchanged");}
        return n;
    }
    private static ArrayList<GpuParticlePass.Emitter> mixed(int count) {
        var list=new ArrayList<GpuParticlePass.Emitter>();
        for(int i=0;i<count;i++) list.add(new GpuParticlePass.Emitter(
            (i%6-2.5f)*1.1f, (i/6-1.5f)*1.3f,-8-i%3,1,.1f,.05f, .8f+i*.01f,7+i%4,
            35,0x8520EE+(i*731),i%3,i*0x3a1c6989,128));
        return list;
    }

    private static void mixedParity(GpuParticlePass pass,int fb) {
        var list=mixed(24);
        for(int budget:new int[]{1,127,128,129,1309,3072}) {
            clear(1);
            int n=0;
            for(var e:list) if(n<budget)n+=pass.render(fb,identity(),projection(),List.of(e),budget-n,1);
            byte[] ref=read();
            clear(1);
            check(n==budget && pass.render(fb,identity(),projection(),list,budget,1)==budget,"partial emitter budget");
            byte[] actual=read();
            check(Arrays.equals(ref,actual),"packed batch changed profile, per-emitter seed or order at "+budget);
            if(budget==3072)System.out.println("24 emitters, 3072 particles RGBA hash "+Arrays.hashCode(actual));
        }
        var invalid=new GpuParticlePass.Emitter(Float.NaN,0,-6,1,0,0,1,12,40,0xffeeee,1,0,128);
        clear(1);
        pass.render(fb,identity(),projection(),List.of(invalid,emitter(1,12,123,128)),128,1);
        check(lit(read())>30,"non-finite origin must not starve valid emitters");
    }

    private static void profile(GpuParticlePass pass,int fb) {
        if(!GL.getCapabilities().OpenGL33&&!GL.getCapabilities().GL_ARB_timer_query)return;
        var view=identity();var projection=projection();
        int q=glGenQueries();
        for(int count:new int[]{1,12,24}) {
            var list=mixed(count);
            long[] times=new long[101],cpu=new long[101];
            for(int i=-100;i<times.length;i++) {
                clear(1);
                glBeginQuery(org.lwjgl.opengl.GL33.GL_TIME_ELAPSED,q);
                long start=System.nanoTime();
                int n=pass.render(fb,view,projection,list,3072,1);
                long ns=System.nanoTime()-start;
                glEndQuery(org.lwjgl.opengl.GL33.GL_TIME_ELAPSED);
                long gpu=org.lwjgl.opengl.GL33.glGetQueryObjectui64(q,GL_QUERY_RESULT);
                check(n==128*count,"profile work mismatch");
                if(i>=0){times[i]=gpu;cpu[i]=ns;}
            }
            Arrays.sort(times);Arrays.sort(cpu);
            System.out.printf(java.util.Locale.ROOT,"%d emitters x 128 particles at 128², ms p50 GPU %.5f, CPU submit %.5f%n",
                count,times[50]/1e6,cpu[50]/1e6);
        }
        glDeleteQueries(q);
    }
    public static void main(String[] args)throws Exception{
        check(glfwInit(),"GLFW");glfwWindowHint(GLFW_VISIBLE,GLFW_FALSE);glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR,3);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR,2);glfwWindowHint(GLFW_OPENGL_PROFILE,GLFW_OPENGL_CORE_PROFILE);
        long win=glfwCreateWindow(SIZE,SIZE,"GPU particle check",0,0);check(win!=0,"context");
        try{
            glfwMakeContextCurrent(win);GL.createCapabilities();
            System.out.println(glGetString(GL_VERSION)+" / "+glGetString(GL_RENDERER));
            Path post=Path.of(args[0]).resolveSibling("post");
            int fb=glGenFramebuffers();glBindFramebuffer(GL_FRAMEBUFFER,fb);
            int c=glGenTextures();glBindTexture(GL_TEXTURE_2D,c);glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA8,SIZE,SIZE,0,GL_RGBA,GL_UNSIGNED_BYTE,0L);
            int d=glGenTextures();glBindTexture(GL_TEXTURE_2D,d);glTexImage2D(GL_TEXTURE_2D,0,GL_DEPTH_COMPONENT32F,SIZE,SIZE,0,GL_DEPTH_COMPONENT,GL_FLOAT,0L);
            glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,c,0);
            glFramebufferTexture2D(GL_FRAMEBUFFER,GL_DEPTH_ATTACHMENT,GL_TEXTURE_2D,d,0);
            check(glCheckFramebufferStatus(GL_FRAMEBUFFER)==GL_FRAMEBUFFER_COMPLETE,"FBO");
            glViewport(0,0,SIZE,SIZE);
            try(var pass=new GpuParticlePass(Files.readString(post.resolve("cursedtech_particles.vsh")),Files.readString(post.resolve("cursedtech_particles.fsh")))){
                for(int mode=0;mode<3;mode++){
                    clear(1);glDisable(GL_BLEND);glDisable(GL_DEPTH_TEST);glEnable(GL_CULL_FACE);glDepthFunc(GL_GREATER);
                    check(pass.render(fb,identity(),projection(),List.of(emitter(mode,12,123,128)),128,1)==128,"instance count");
                    byte[] a=read();int n=lit(a);System.out.println("mode="+mode+" lit="+n);
                    check(n>30,"particles visible");
                    check(!glIsEnabled(GL_BLEND)&&!glIsEnabled(GL_DEPTH_TEST)&&glIsEnabled(GL_CULL_FACE)
                        &&glGetBoolean(GL_DEPTH_WRITEMASK)&&glGetInteger(GL_DEPTH_FUNC)==GL_GREATER,"state restored");
                    var z=BufferUtils.createFloatBuffer(1);glReadPixels(64,64,1,1,GL_DEPTH_COMPONENT,GL_FLOAT,z);check(z.get(0)==1,"no depth writes");
                    clear(1);pass.render(fb,identity(),projection(),List.of(emitter(mode,12,123,128)),128,1);
                    check(Arrays.equals(a,read()),"deterministic at same time");
                    clear(1);pass.render(fb,identity(),projection(),List.of(emitter(mode,19,123,128)),128,1);
                    check(!Arrays.equals(a,read()),"moves with time");
                    clear(.1);pass.render(fb,identity(),projection(),List.of(emitter(mode,12,123,128)),128,1);
                    check(lit(read())==0,"foreground occludes particles");
                }
                clear(1);pass.render(fb,identity(),projection(),List.of(emitter(0,41,123,128)),128,1);
                check(lit(read())==0,"expired particles invisible");
                clear(1);check(pass.render(fb,identity(),projection(),List.of(emitter(1,12,123,128),emitter(2,12,124,128)),150,0)==150,"global budget");
                check(pass.render(fb,identity(),projection(),List.of(),128,0)==0,"empty skip");
                var batch=new RenderBudget.Slots<GpuParticlePass.Emitter>(24,()->emitter(1,12,123,256));
                for(int i=0;i<320;i++)batch.offer(i);
                check(pass.render(fb,identity(),projection(),batch,9999,1)==3072,"pooled saturated global cap");
                batch.begin(12);
                for(int i=0;i<320;i++)batch.offer(i);
                check(pass.render(fb,identity(),projection(),batch,1536,1)==1536,"high quality cap");
                batch.begin(12);
                check(pass.render(fb,identity(),projection(),batch,1536,1)==0,"no stale emitters across frames");
                check(pass.render(fb,identity(),projection(),List.of(emitter(0,41,123,256),emitter(1,10,123,128)),128,1)==128,
                    "expired source leaves room for a valid one");
                if(Arrays.asList(args).contains("--profile"))profile(pass,fb);
                mixedParity(pass,fb);
                glDrawBuffer(GL_NONE);
                check(pass.render(fb,identity(),projection(),List.of(emitter(0,10,123,128)),128,1)==0,
                    "incompatible draw buffer skips the GPU pass");
                check(glGetInteger(GL_DRAW_BUFFER)==GL_NONE,"draw buffer unchanged");
                glDrawBuffer(GL_COLOR_ATTACHMENT0);
                check(glGetError()==GL_NO_ERROR,"no GL errors");
            }finally{glDeleteFramebuffers(fb);glDeleteTextures(c);glDeleteTextures(d);}
            System.out.println("GpuParticleShaderCheck passed");
        }finally{glfwDestroyWindow(win);glfwTerminate();}
    }
}
