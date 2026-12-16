import com.cursedtech.client.render.WorldLightPass;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL;
import java.nio.file.*;
import java.nio.FloatBuffer;
import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL32.*;

public final class DistortionShaderCheck {
    static final int SIZE=128;
    static FloatBuffer f(float... a){return BufferUtils.createFloatBuffer(a.length).put(a).flip();}
    static void check(boolean b,String msg){if(!b)throw new AssertionError(msg);}
    static int pixel(int x,int y,int c){
        var b=BufferUtils.createByteBuffer(4);glReadPixels(x,y,1,1,GL_RGBA,GL_UNSIGNED_BYTE,b);return b.get(c)&255;
    }
    static int texture(int internal,int format,int type){
        int id=glGenTextures();glBindTexture(GL_TEXTURE_2D,id);
        glTexImage2D(GL_TEXTURE_2D,0,internal,SIZE,SIZE,0,format,type,0L);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_NEAREST);
        return id;
    }
    static void paint(double depth){
        glClearDepth(depth);glClear(GL_DEPTH_BUFFER_BIT);
        glEnable(GL_SCISSOR_TEST);
        for(int x=0;x<SIZE;x++){
            glScissor(x,0,1,SIZE);glClearColor(x/(float)(SIZE-1),.2f,.3f,.6f);glClear(GL_COLOR_BUFFER_BIT);
        }
        glDisable(GL_SCISSOR_TEST);
    }
    static FloatBuffer inverse(){
        float a=-100.1f/99.9f,b=-20f/99.9f;
        return f(1,0,0,0,0,1,0,0,0,0,0,1/b,0,0,-1,a/b);
    }
    static double depth(double distance){return (100.1/99.9-20/99.9/distance+1)/2;}
    static boolean draw(WorldLightPass pass,int fb,int c,int d,float x,int mode,float t){
        return pass.render(fb,c,d,SIZE,SIZE,inverse(),null,null,0,
            f(x,0,-4,2.1f),f(.5f+x/8f,.5f,mode,1.3f),1,t);
    }
    static int difference(int x,int y){return Math.abs(pixel(x,y,0)-Math.round(x*255f/(SIZE-1)));}
    public static void main(String[] args)throws Exception{
        check(glfwInit(),"GLFW");glfwWindowHint(GLFW_VISIBLE,GLFW_FALSE);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR,3);glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR,2);
        glfwWindowHint(GLFW_OPENGL_PROFILE,GLFW_OPENGL_CORE_PROFILE);
        long win=glfwCreateWindow(SIZE,SIZE,"Distortion check",0,0);check(win!=0,"context");
        try{
            glfwMakeContextCurrent(win);GL.createCapabilities();
            System.out.println(glGetString(GL_VERSION)+" / "+glGetString(GL_RENDERER));
            Path post=Path.of(args[0]).resolveSibling("post");
            int fb=glGenFramebuffers();glBindFramebuffer(GL_FRAMEBUFFER,fb);
            int c=texture(GL_RGBA8,GL_RGBA,GL_UNSIGNED_BYTE),d=texture(GL_DEPTH_COMPONENT32F,GL_DEPTH_COMPONENT,GL_FLOAT);
            glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,c,0);
            glFramebufferTexture2D(GL_FRAMEBUFFER,GL_DEPTH_ATTACHMENT,GL_TEXTURE_2D,d,0);
            check(glCheckFramebufferStatus(GL_FRAMEBUFFER)==GL_FRAMEBUFFER_COMPLETE,"FBO");
            glViewport(0,0,SIZE,SIZE);
            try(var pass=new WorldLightPass(Files.readString(post.resolve("cursedtech_bloom.vsh")),Files.readString(post.resolve("cursedtech_world_light.fsh")))){
                int purple=0,blue=0;
                for(int mode=0;mode<4;mode++){
                    paint(depth(10));
                    check(draw(pass,fb,c,d,0,mode,.42f),"warp-only render "+mode);
                    int max=0;for(int x=72;x<95;x++)for(int y=52;y<76;y+=4)max=Math.max(max,difference(x,y));
                    System.out.println("mode="+mode+" displacement readback="+max);
                    check(max>=7,"visible displacement mode "+mode);
                    check(difference(4,4)<=1 && difference(64,64)<=1,"outside and center unchanged");
                    check(pixel(80,64,3)==153,"alpha unchanged");
                    if(mode==0) purple=pixel(82,64,0);
                    if(mode==1) blue=pixel(82,64,0);
                }
                check(purple>blue+8,"Purple and Blue bend in opposite directions");
                paint(depth(10));check(draw(pass,fb,c,d,0,3,0),"heat haze frame A");
                int heatA=pixel(82,64,0);
                paint(depth(10));check(draw(pass,fb,c,d,0,3,.35f),"heat haze frame B");
                check(Math.abs(heatA-pixel(82,64,0))>3,"heat haze moves over time");
                paint(depth(1));check(draw(pass,fb,c,d,0,0,0),"occluded warp pass");
                check(difference(82,64)<=1,"foreground protected");
                paint(depth(10));check(draw(pass,fb,c,d,1.2f,0,0),"moving warp");
                check(difference(100,64)>5,"warp moves with source");
                paint(1);check(draw(pass,fb,c,d,0,0,0),"sky warp");
                check(difference(82,64)>5,"background sky distorted");
                var db=BufferUtils.createFloatBuffer(1);glReadPixels(82,64,1,1,GL_DEPTH_COMPONENT,GL_FLOAT,db);
                check(db.get(0)==1,"depth preserved");
                check(glGetError()==GL_NO_ERROR,"no GL errors");
            }finally{glDeleteFramebuffers(fb);glDeleteTextures(c);glDeleteTextures(d);}
            System.out.println("DistortionShaderCheck passed");
        }finally{glfwDestroyWindow(win);glfwTerminate();}
    }
}
