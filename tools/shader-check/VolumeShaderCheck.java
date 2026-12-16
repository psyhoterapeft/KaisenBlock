import com.cursedtech.client.render.WorldLightPass;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL;
import java.nio.file.*;
import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL32.*;

public final class VolumeShaderCheck {
    static final int SIZE=128;
    static void check(boolean b,String msg){if(!b)throw new AssertionError(msg);}
    static int pixel(int x,int y,int c){
        var b=BufferUtils.createByteBuffer(4);glReadPixels(x,y,1,1,GL_RGBA,GL_UNSIGNED_BYTE,b);return b.get(c)&255;
    }
    static void paint(float brightness,double depth){
        glClearColor(brightness,brightness,brightness,.6f);glClearDepth(depth);
        glClear(GL_COLOR_BUFFER_BIT|GL_DEPTH_BUFFER_BIT);
    }
    static boolean draw(WorldLightPass pass,int fb,int c,int d,float x,float y,float z,float radius,
                        float r,float g,float b,float density,float mode,float age,float heat,float aspect,int steps){
        return pass.render(fb,c,d,SIZE,SIZE,DistortionShaderCheck.inverse(),null,null,0,
            null,null,0,0,DistortionShaderCheck.f(x,y,z,radius),DistortionShaderCheck.f(r,g,b,density),
            DistortionShaderCheck.f(mode,age,heat,aspect),1,steps);
    }
    public static void main(String[] args)throws Exception{
        check(glfwInit(),"GLFW");glfwWindowHint(GLFW_VISIBLE,GLFW_FALSE);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR,3);glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR,2);
        glfwWindowHint(GLFW_OPENGL_PROFILE,GLFW_OPENGL_CORE_PROFILE);
        long win=glfwCreateWindow(SIZE,SIZE,"Volume check",0,0);check(win!=0,"context");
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
                for(int steps:new int[]{4,6}){
                    paint(.10f,1);
                    check(draw(pass,fb,c,d,0,0,-4,2,.65f,.2f,1,.6f,0,0,0,1,steps),"glow-only pass");
                    int sky=pixel(64,64,2),red=pixel(64,64,0),green=pixel(64,64,1);
                    System.out.println("steps="+steps+" sky blue="+sky+" red="+red+" green="+green);
                    check(sky>100&&sky>green+45,"colored light in empty space");
                    check(Math.abs(pixel(4,4,2)-26)<=1,"outside volume unchanged");
                    check(pixel(64,64,3)==153,"alpha unchanged");
                    paint(.10f,DistortionShaderCheck.depth(1));
                    check(draw(pass,fb,c,d,0,0,-4,2,.65f,.2f,1,.6f,0,0,0,1,steps),"occluded volume pass");
                    check(Math.abs(pixel(64,64,2)-26)<=1,"foreground wall protected");
                    paint(.10f,DistortionShaderCheck.depth(3));
                    check(draw(pass,fb,c,d,0,0,-4,2,.65f,.2f,1,.6f,0,0,0,1,steps),"partial volume");
                    int partial=pixel(64,64,2);
                    check(partial>26&&partial<sky,"depth clips integration inside volume");
                    paint(.85f,DistortionShaderCheck.depth(10));
                    check(draw(pass,fb,c,d,0,0,-4,2,.22f,.20f,.18f,1.2f,1,.4f,0,1.35f,steps),"smoke");
                    int smoke=pixel(64,64,0);
                    System.out.println("smoke="+smoke+" partial="+partial);
                    check(smoke<180,"smoke attenuates background");
                    check(pixel(4,4,0)>=216,"outside smoke unchanged");
                    paint(.85f,DistortionShaderCheck.depth(10));
                    check(draw(pass,fb,c,d,0,0,-4,2,.22f,.20f,.18f,1.2f,1,.4f,1,1.35f,steps),"hot smoke");
                    check(pixel(64,64,0)>smoke+10,"hot smoke scatters orange light");
                    paint(.85f,DistortionShaderCheck.depth(10));
                    check(draw(pass,fb,c,d,0,0,-4,2,.22f,.20f,.18f,.12f,1,.4f,0,1.35f,steps),"faded smoke");
                    check(pixel(64,64,0)>smoke+20,"smoke fades");
                    paint(.10f,1);
                    check(draw(pass,fb,c,d,0,0,-.3f,2,.65f,.2f,1,.6f,0,0,0,1,steps),"camera inside volume");
                    check(pixel(64,64,2)>50,"inside volume visible");
                    var db=BufferUtils.createFloatBuffer(1);glReadPixels(64,64,1,1,GL_DEPTH_COMPONENT,GL_FLOAT,db);
                    check(db.get(0)==1,"depth preserved");
                }
                paint(.10f,DistortionShaderCheck.depth(10));
                check(pass.render(fb,c,d,SIZE,SIZE,DistortionShaderCheck.inverse(),
                    DistortionShaderCheck.f(0,0,-8,6),DistortionShaderCheck.f(1,.2f,.1f,2),1,
                    DistortionShaderCheck.f(0,0,-4,2),DistortionShaderCheck.f(.5f,.5f,0,1),1,.25f,
                    DistortionShaderCheck.f(0,0,-4,2,0,.7f,-5,2),
                    DistortionShaderCheck.f(.6f,.2f,1,.6f,.22f,.2f,.18f,.6f),
                    DistortionShaderCheck.f(0,0,0,1,1,.4f,.3f,1.3f),2,6),"combined pass");
                check(pixel(64,64,2)>50,"combined volume visible");
                check(pixel(64,64,3)==153,"combined alpha preserved");
                paint(.10f,1);
                check(pass.render(fb,c,d,SIZE,SIZE,DistortionShaderCheck.inverse(),
                    DistortionShaderCheck.f(0,0,-4,6),DistortionShaderCheck.f(1,.2f,.1f,2),1),
                    "legacy lighting overload after volumes");
                check(Math.abs(pixel(64,64,2)-26)<=1,"no stale volume when disabled");
                check(!pass.render(fb,c,d,SIZE,SIZE,DistortionShaderCheck.inverse(),null,null,0,
                    null,null,0,0,null,null,null,7,6),"volume budget enforced");
                check(glGetError()==GL_NO_ERROR,"no GL errors");
            }finally{glDeleteFramebuffers(fb);glDeleteTextures(c);glDeleteTextures(d);}
            System.out.println("VolumeShaderCheck passed");
        }finally{glfwDestroyWindow(win);glfwTerminate();}
    }
}
