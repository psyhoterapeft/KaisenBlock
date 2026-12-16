import com.cursedtech.client.render.BloomPass;
import com.cursedtech.client.render.GpuTimer;
import com.cursedtech.client.render.RenderRegion;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL33.*;

/** Same halo and HDR resolve, less fragment work for localized screen coverage. */
public final class BloomRegionCheck {
    private static void check(boolean ok, String m) { if (!ok) throw new AssertionError(m); }

    private static void mark(int x, int y, int w, int h, float v) {
        glEnable(GL_SCISSOR_TEST); glScissor(x,y,w,h);
        glClearColor(v, 0.1f, 0.36f, 0.72f); glClear(GL_COLOR_BUFFER_BIT);
        glDisable(GL_SCISSOR_TEST);
    }

    private static void background(int w, int h) {
        glDisable(GL_SCISSOR_TEST); glColorMask(true,true,true,true);
        glClearColor(0.13f,0.24f,0.56f,.6f); glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);
        mark(0,0,w/3,h,.4f);
        mark(w/4,h/3,w/7,h/19,.18f);
        mark(w/2,0,w/2,h/2,.83f);
    }

    private record Scene(int fbo,int color,int depth,int w,int h) implements AutoCloseable {
        static Scene create(int w,int h) {
            int fb=glGenFramebuffers(),c=glGenTextures(),d=glGenRenderbuffers();
            glBindFramebuffer(GL_FRAMEBUFFER,fb);
            glBindTexture(GL_TEXTURE_2D,c);
            glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA8,w,h,0,GL_RGBA,GL_UNSIGNED_BYTE,0L);
            glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,c,0);
            glBindRenderbuffer(GL_RENDERBUFFER,d);
            glRenderbufferStorage(GL_RENDERBUFFER,GL_DEPTH_COMPONENT24,w,h);
            glFramebufferRenderbuffer(GL_FRAMEBUFFER,GL_DEPTH_ATTACHMENT,GL_RENDERBUFFER,d);
            check(glCheckFramebufferStatus(GL_FRAMEBUFFER)==GL_FRAMEBUFFER_COMPLETE,"scene FBO");
            glViewport(0,0,w,h);
            return new Scene(fb,c,d,w,h);
        }
        byte[] read() {
            var b=BufferUtils.createByteBuffer(w*h*4);
            glReadPixels(0,0,w,h,GL_RGBA,GL_UNSIGNED_BYTE,b);
            var p=new byte[b.remaining()]; b.get(p);
            return p;
        }
        public void close() {
            glDeleteRenderbuffers(depth);glDeleteFramebuffers(fbo);glDeleteTextures(color);
        }
    }

    private static void capture(BloomPass pass, Scene scene,int divisor, boolean hdr, RenderRegion.Rect region) throws Exception {
        int tex=hdr?scene.color:0;
        boolean active=pass.capture(scene.fbo,scene.w,scene.h,divisor,tex,region);
        check(active && pass.hdrActive()==hdr,"capture");
    }

    private static void frame(BloomPass pass,Scene scene,int divisor,boolean hdr,RenderRegion.Rect r,boolean cropped,float blur) throws Exception {
        capture(pass,scene,divisor,hdr,cropped?r:null);
        mark(r.x(),r.y(),r.width(),r.height(),hdr?2.45f:1f);
        glEnable(GL_SCISSOR_TEST);glScissor(0,0,scene.w-1,scene.h-3);
        pass.composite(.58f,blur);
        int[] box=new int[4];glGetIntegerv(GL_SCISSOR_BOX,box);
        check(glIsEnabled(GL_SCISSOR_TEST)&&Arrays.equals(box,new int[]{0,0,scene.w-1,scene.h-3}),"scissor unchanged");
        glDisable(GL_SCISSOR_TEST);
        check(glGetFramebufferAttachmentParameteri(GL_DRAW_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_FRAMEBUFFER_ATTACHMENT_OBJECT_NAME)
            ==scene.color,"original scene restored");
    }

    private static void pixels(BloomPass pass) throws Exception {
        try (var s=Scene.create(279,163)) { // odd dimensions exercise global downsample phase
            check(!pass.capture(s.fbo,s.w,s.h,2,s.color,new RenderRegion.Rect(0,0,0,0)), "empty skips post processing");
            check(glGetFramebufferAttachmentParameteri(GL_DRAW_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_FRAMEBUFFER_ATTACHMENT_OBJECT_NAME)
                ==s.color,"empty leaves scene attachment intact");
            for(int divisor:new int[]{2,4})for(boolean hdr:new boolean[]{false,true}) {
                int n=0;
                for(var r:new RenderRegion.Rect[]{new RenderRegion.Rect(99,60,11,7),new RenderRegion.Rect(0,0,6,9),
                    new RenderRegion.Rect(271,154,8,9),new RenderRegion.Rect(112,42,8,11)}){
                    background(s.w,s.h);frame(pass,s,divisor,hdr,r,false,1.32f);byte[] ref=s.read();
                    // Fill scratch with a bright, wholly different frame before the cropped pass.
                    background(s.w,s.h);frame(pass,s,divisor,hdr,RenderRegion.Rect.full(s.w,s.h),false,.85f);
                    background(s.w,s.h);frame(pass,s,divisor,hdr,r,true,1.32f);byte[] got=s.read();
                    for(int i=0;i<ref.length;i++)check(Math.abs((ref[i]&255)-(got[i]&255))<=1,
                        "cropped differs at byte "+i+" for "+r+" divisor="+divisor+" hdr="+hdr);
                    n++;
                }
                System.out.printf("pixel parity: divisor %d, HDR=%s, %d cases%n",divisor,hdr,n);
                background(s.w,s.h);
                var r=new RenderRegion.Rect(131,61,15,12);
                capture(pass,s,divisor,hdr,r);
                mark(r.x(),r.y(),r.width(),r.height(),1);
                pass.abort();
                byte[] got=s.read();
                background(s.w,s.h);mark(r.x(),r.y(),r.width(),r.height(),1);
                check(Arrays.equals(s.read(),got),"abort restores existing content and only our region changed");
            }
        }
    }

    private static void benchmark(BloomPass pass)throws Exception {
        try(var s=Scene.create(1920,1080);var timer=new GpuTimer()) {
            var r=new RenderRegion.Rect(891,492,110,67);
            double[][] ms=new double[2][15];
            int[] fragments=new int[2];
            int query=glGenQueries();
            try {
                for(int i=-5;i<15;i++)for(int k=0;k<2;k++){
                    int m=(i&1)^k;
                    background(s.w,s.h);glFinish();
                    boolean timed=timer.begin();
                    glBeginQuery(GL_SAMPLES_PASSED,query);
                    frame(pass,s,2,true,r,m==1,1.32f);
                    glEndQuery(GL_SAMPLES_PASSED);
                    if(timed)timer.end();
                    glFinish();
                    fragments[m]=glGetQueryObjecti(query,GL_QUERY_RESULT);
                    if(i>=0)ms[m][i]=timed?timer.poll():-1;
                }
            } finally {glDeleteQueries(query);}
            for(double[] a:ms)Arrays.sort(a);
            System.out.printf("1080p GPU test, 110x67 mark: %d → %d fragments, median %.4f → %.4f ms%n",
                fragments[0],fragments[1],ms[0][7],ms[1][7]);
            check(fragments[0]>2_000_000 && fragments[1]<fragments[0]/10,
                "localized bloom still rasterizes essentially the full screen");
        }
    }

    public static void main(String[] args)throws Exception {
        check(glfwInit(),"GLFW");
        glfwWindowHint(GLFW_VISIBLE,GLFW_FALSE);glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR,3);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR,2);glfwWindowHint(GLFW_OPENGL_PROFILE,GLFW_OPENGL_CORE_PROFILE);
        long win=glfwCreateWindow(64,64,"Bloom ROI check",0,0);check(win!=0,"context");
        try {
            glfwMakeContextCurrent(win);GL.createCapabilities();
            System.out.println(glGetString(GL_VERSION)+" / "+glGetString(GL_RENDERER));
            Path post=Path.of(args[0]).resolveSibling("post");
            try(var pass=new BloomPass(Files.readString(post.resolve("cursedtech_bloom.vsh")),
                                       Files.readString(post.resolve("cursedtech_bloom.fsh")))){
                pixels(pass);
                benchmark(pass);
                check(glGetError()==GL_NO_ERROR,"GL error");
            }
            System.out.println("BloomRegionCheck passed");
        } finally {glfwDestroyWindow(win);glfwTerminate();}
    }
}
