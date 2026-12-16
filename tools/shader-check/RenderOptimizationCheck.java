import com.cursedtech.client.render.*;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL;
import java.nio.*;
import java.nio.file.*;
import java.util.Arrays;
import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL33.*;

public final class RenderOptimizationCheck {
    static final int SIZE=128;
    static final float[] P={1,0,0,0,0,1,0,0,0,0,-100.1f/99.9f,-1,0,0,-20f/99.9f,0};
    static void check(boolean b,String message){if(!b)throw new AssertionError(message);}
    static RenderRegion.Rect region(float x,float y,float z,float r,float aspect){
        var b=new RenderRegion(P);b.add(x,y,z,r,r*aspect,r);return b.pixels(SIZE,SIZE);
    }
    static byte[] read(){
        var pixels=BufferUtils.createByteBuffer(SIZE*SIZE*4);glReadPixels(0,0,SIZE,SIZE,GL_RGBA,GL_UNSIGNED_BYTE,pixels);
        byte[] result=new byte[pixels.remaining()];pixels.get(result);return result;
    }
    static boolean draw(WorldLightPass pass,int fb,int c,int d,float x,float y,float z,float radius,float aspect,RenderRegion.Rect rect){
        return pass.render(fb,c,d,SIZE,SIZE,DistortionShaderCheck.inverse(),
            DistortionShaderCheck.f(x,y,z,radius),DistortionShaderCheck.f(1,.2f,.1f,2),1,
            DistortionShaderCheck.f(x,y,z,radius),DistortionShaderCheck.f(.5f+x/(-2*z),.5f+y/(-2*z),0,1.3f),1,.25f,
            DistortionShaderCheck.f(x,y,z,radius),DistortionShaderCheck.f(.3f,.2f,.1f,.8f),
            DistortionShaderCheck.f(1,.25f,.7f,aspect),1,6,rect);
    }
    static void compare(WorldLightPass pass,int fb,int c,int d,float x,float y,float z,float r,float aspect,double depth){
        var rect=region(x,y,z,r,Math.max(1,aspect));
        check(!rect.empty(),"nonempty projected volume");
        DistortionShaderCheck.paint(depth);
        check(draw(pass,fb,c,d,x,y,z,r,aspect,RenderRegion.Rect.full(SIZE,SIZE)),"full render");
        byte[] expected=read();
        DistortionShaderCheck.paint(depth);glScissor(3,5,11,13);
        check(draw(pass,fb,c,d,x,y,z,r,aspect,rect),"region render");
        byte[] actual=read();
        int max=0;for(int i=0;i<actual.length;i++)max=Math.max(max,Math.abs((actual[i]&255)-(expected[i]&255)));
        check(max<=1,"cropped output differs by "+max);
        int[] box=new int[4];glGetIntegerv(GL_SCISSOR_BOX,box);
        check(Arrays.equals(box,new int[]{3,5,11,13})&&!glIsEnabled(GL_SCISSOR_TEST),"scissor state restored");
        System.out.printf("region %dx%d (%.2f%%), max pixel error %d%n",rect.width(),rect.height(),
            100.0*rect.width()*rect.height()/(SIZE*SIZE),max);
    }
    static void timer(){
        if(!GpuTimer.supported()){System.out.println("GPU timer extension not available; CPU fallback");return;}
        try(var a=new GpuTimer();var b=new GpuTimer()){
            check(a.begin(),"timer begins");
            check(!b.begin(),"nested foreign timer skipped");
            glClear(GL_COLOR_BUFFER_BIT);
            a.end();glFinish(); // test only: guarantee asynchronous result is ready
            double ms=a.poll();
            check(Double.isFinite(ms)&&ms>=0,"query result");
            long first=a.sampleId();
            check(first==1 && a.poll()==ms && a.sampleId()==first,"polling an old sample does not advance statistics");
            System.out.println("GPU query result ms="+ms);
            for(int i=0;i<12;i++){
                if(a.begin()){glClear(GL_COLOR_BUFFER_BIT);a.end();}
                a.poll();
            }
            glFinish();check(a.poll()>=0 && a.sampleId()>first,"ring recycles");
        }
        check(glGetQueryi(GL_TIME_ELAPSED,GL_CURRENT_QUERY)==0,"no active query leak");
    }
    static void benchmark(Path post)throws Exception{
        if(!GpuTimer.supported())return;
        int w=1920,h=1080;
        int fb=glGenFramebuffers();glBindFramebuffer(GL_FRAMEBUFFER,fb);
        int c=glGenTextures(),d=glGenTextures();
        glBindTexture(GL_TEXTURE_2D,c);glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA8,w,h,0,GL_RGBA,GL_UNSIGNED_BYTE,0L);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_NEAREST);glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_NEAREST);
        glBindTexture(GL_TEXTURE_2D,d);glTexImage2D(GL_TEXTURE_2D,0,GL_DEPTH_COMPONENT32F,w,h,0,GL_DEPTH_COMPONENT,GL_FLOAT,0L);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_NEAREST);glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_NEAREST);
        glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,c,0);
        glFramebufferTexture2D(GL_FRAMEBUFFER,GL_DEPTH_ATTACHMENT,GL_TEXTURE_2D,d,0);
        check(glCheckFramebufferStatus(GL_FRAMEBUFFER)==GL_FRAMEBUFFER_COMPLETE,"benchmark FBO");
        glViewport(0,0,w,h);
        float[] p=P.clone();p[0]=(float)h/w;
        var bounds=new RenderRegion(p);bounds.add(0,0,-12,1.2f,1.8f,1.2f);
        var crop=bounds.pixels(w,h);
        double[][] times=new double[2][9];
        try(var pass=new WorldLightPass(Files.readString(post.resolve("cursedtech_bloom.vsh")),Files.readString(post.resolve("cursedtech_world_light.fsh")));
            var query=new GpuTimer()){
            var baseInverse=DistortionShaderCheck.inverse();
            baseInverse.put(0,(float)w/h);
            for(int i=-3;i<9;i++)for(int k=0;k<2;k++){
                // Alternate order to reduce thermal/clock bias.
                int mode=(i&1)==0?k:1-k;
                glClearColor(.15f,.2f,.25f,.6f);glClearDepth(DistortionShaderCheck.depth(13));
                glClear(GL_COLOR_BUFFER_BIT|GL_DEPTH_BUFFER_BIT);glFinish();
                check(query.begin(),"benchmark timer");
                check(pass.render(fb,c,d,w,h,baseInverse,
                    DistortionShaderCheck.f(0,0,-12,1.2f),DistortionShaderCheck.f(1,.2f,.1f,2),1,
                    DistortionShaderCheck.f(0,0,-12,1.2f),DistortionShaderCheck.f(.5f,.5f,0,1.3f),1,.25f,
                    DistortionShaderCheck.f(0,0,-12,1.2f),DistortionShaderCheck.f(.3f,.2f,.1f,.8f),
                    DistortionShaderCheck.f(1,.25f,.7f,1.5f),1,6,
                    mode==0?RenderRegion.Rect.full(w,h):crop),"benchmark pass");
                query.end();glFinish();
                double ms=query.poll();check(Double.isFinite(ms)&&ms>=0,"benchmark result");
                if(i>=0)times[mode][i]=ms;
            }
            Arrays.sort(times[0]);Arrays.sort(times[1]);
            System.out.printf(java.util.Locale.ROOT,"1080p synthetic median full=%.4f ms cropped=%.4f ms area=%.2f%%%n",
                times[0][4],times[1][4],100.0*crop.width()*crop.height()/(w*h));
        }finally{glDeleteFramebuffers(fb);glDeleteTextures(c);glDeleteTextures(d);}
    }
    public static void main(String[] args)throws Exception{
        check(region(0,0,-12,1,1).width()<24,"small distant projection");
        check(region(0,0,-.2f,1,1).equals(RenderRegion.Rect.full(SIZE,SIZE)),"near plane fallback");
        check(region(0,0,4,1,1).empty(),"behind camera");
        check(region(100,0,-10,1,1).empty(),"outside view");
        var union=new RenderRegion(P);union.add(-3,0,-10,1,1,1);union.add(3,0,-10,1,1,1);
        check(union.pixels(SIZE,SIZE).width()>50,"union includes two disjoint sources");
        union.clear();
        check(union.pixels(SIZE,SIZE).empty(),"reusing a region clears the union");
        union.add(0,0,-.2f,1,1,1);
        check(union.pixels(SIZE,SIZE).equals(RenderRegion.Rect.full(SIZE,SIZE)),"full-screen fallback");
        union.clear();
        union.add(0,0,-12,1,1,1);
        check(union.pixels(SIZE,SIZE).equals(region(0,0,-12,1,1)),"no stale full-screen flag");
        check(glfwInit(),"GLFW");glfwWindowHint(GLFW_VISIBLE,GLFW_FALSE);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR,3);glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR,2);
        glfwWindowHint(GLFW_OPENGL_PROFILE,GLFW_OPENGL_CORE_PROFILE);
        long win=glfwCreateWindow(SIZE,SIZE,"Optimization check",0,0);check(win!=0,"context");
        try{
            glfwMakeContextCurrent(win);GL.createCapabilities();
            System.out.println(glGetString(GL_VERSION)+" / "+glGetString(GL_RENDERER));
            Path post=Path.of(args[0]).resolveSibling("post");
            int fb=glGenFramebuffers();glBindFramebuffer(GL_FRAMEBUFFER,fb);
            int c=DistortionShaderCheck.texture(GL_RGBA8,GL_RGBA,GL_UNSIGNED_BYTE);
            int d=DistortionShaderCheck.texture(GL_DEPTH_COMPONENT32F,GL_DEPTH_COMPONENT,GL_FLOAT);
            glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,c,0);
            glFramebufferTexture2D(GL_FRAMEBUFFER,GL_DEPTH_ATTACHMENT,GL_TEXTURE_2D,d,0);
            check(glCheckFramebufferStatus(GL_FRAMEBUFFER)==GL_FRAMEBUFFER_COMPLETE,"FBO");
            glViewport(0,0,SIZE,SIZE);
            try(var pass=new WorldLightPass(Files.readString(post.resolve("cursedtech_bloom.vsh")),Files.readString(post.resolve("cursedtech_world_light.fsh")))){
                compare(pass,fb,c,d,0,0,-12,1.2f,1.5f,DistortionShaderCheck.depth(12));
                compare(pass,fb,c,d,2,1,-7,1.3f,1.8f,1);
                compare(pass,fb,c,d,6,0,-7,1.5f,.8f,DistortionShaderCheck.depth(8));
                compare(pass,fb,c,d,0,0,-2,2.4f,1.5f,DistortionShaderCheck.depth(6));
                check(!pass.render(fb,c,d,SIZE,SIZE,DistortionShaderCheck.inverse(),null,null,0,null,null,0,0,
                    null,null,null,0,0,new RenderRegion.Rect(0,0,0,0)),"empty region rejected");
                timer();
                check(glGetError()==GL_NO_ERROR,"no GL errors");
            }finally{glDeleteFramebuffers(fb);glDeleteTextures(c);glDeleteTextures(d);}
            benchmark(post);
            check(glGetError()==GL_NO_ERROR,"benchmark GL errors");
            System.out.println("RenderOptimizationCheck passed");
        }finally{glfwDestroyWindow(win);glfwTerminate();}
    }
}
