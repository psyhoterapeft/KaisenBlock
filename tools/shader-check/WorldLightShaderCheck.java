import com.cursedtech.client.render.WorldLightPass;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL;
import java.nio.file.*;
import java.nio.FloatBuffer;
import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL33.*;

public final class WorldLightShaderCheck {
    static final int SIZE=96;
    static FloatBuffer floats(float... values) {
        return BufferUtils.createFloatBuffer(values.length).put(values).flip();
    }
    static void check(boolean ok,String message) {
        if(!ok) throw new AssertionError(message);
    }
    static int pixel(int x,int y,int c) {
        var b=BufferUtils.createByteBuffer(4);
        glReadPixels(x,y,1,1,GL_RGBA,GL_UNSIGNED_BYTE,b);
        return b.get(c)&255;
    }
    static int texture(int internal,int format,int type) {
        int id=glGenTextures();
        glBindTexture(GL_TEXTURE_2D,id);
        glTexImage2D(GL_TEXTURE_2D,0,internal,SIZE,SIZE,0,format,type,0L);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_NEAREST);
        return id;
    }
    static void reset() {
        glDisable(GL_SCISSOR_TEST);
        glClearColor(.15f,.15f,.15f,.6f);
        glClearDepth(.25);
        glClear(GL_COLOR_BUFFER_BIT|GL_DEPTH_BUFFER_BIT);
        glEnable(GL_SCISSOR_TEST);
        glScissor(0,0,SIZE,8);
        glClearDepth(1);
        glClear(GL_DEPTH_BUFFER_BIT);
        glDisable(GL_SCISSOR_TEST);
    }
    public static void main(String[] args) throws Exception {
        check(glfwInit(),"GLFW");
        glfwWindowHint(GLFW_VISIBLE,GLFW_FALSE);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR,3);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR,2);
        glfwWindowHint(GLFW_OPENGL_PROFILE,GLFW_OPENGL_CORE_PROFILE);
        long window=glfwCreateWindow(SIZE,SIZE,"World light check",0,0);
        check(window!=0,"context");
        try {
            glfwMakeContextCurrent(window);
            GL.createCapabilities();
            System.out.println("GL version: " + glGetString(GL_VERSION) + ", sampler objects: " + (GL.getCapabilities().OpenGL33 || GL.getCapabilities().GL_ARB_sampler_objects));
            System.out.println(glGetString(GL_RENDERER));
            Path post=Path.of(args[0]).resolveSibling("post");
            int fbo=glGenFramebuffers();
            glBindFramebuffer(GL_FRAMEBUFFER,fbo);
            int color=texture(GL_RGBA8,GL_RGBA,GL_UNSIGNED_BYTE);
            int depth=texture(GL_DEPTH_COMPONENT32F,GL_DEPTH_COMPONENT,GL_FLOAT);
            glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,color,0);
            glFramebufferTexture2D(GL_FRAMEBUFFER,GL_DEPTH_ATTACHMENT,GL_TEXTURE_2D,depth,0);
            check(glCheckFramebufferStatus(GL_FRAMEBUFFER)==GL_FRAMEBUFFER_COMPLETE,"FBO complete");
            glViewport(0,0,SIZE,SIZE);
            var matrix=floats(1,0,0,0,0,1,0,0,0,0,1,0,0,0,0,1);
            try(var pass=new WorldLightPass(Files.readString(post.resolve("cursedtech_bloom.vsh")),
                Files.readString(post.resolve("cursedtech_world_light.fsh")))) {
                reset();
                glActiveTexture(GL_TEXTURE3);
                glEnable(GL_BLEND);
                glEnable(GL_DEPTH_TEST);
                check(pass.render(fbo,color,depth,SIZE,SIZE,matrix,floats(0,0,-.2f,.7f),floats(1,.1f,.15f,3),1),"pass executed");
                int center=pixel(48,48,0), green=pixel(48,48,1);
                System.out.println("red center="+center+" green="+green+" outside="+pixel(90,90,0));
                check(center>80 && center>green+35,"visible colored illumination");
                check(pixel(90,90,0)==38 && pixel(48,4,0)==38,"outside radius and sky unchanged");
                check(pixel(48,48,3)==153,"alpha unchanged");
                var db=BufferUtils.createFloatBuffer(1);
                glReadPixels(48,48,1,1,GL_DEPTH_COMPONENT,GL_FLOAT,db);
                check(Math.abs(db.get(0)-.25f)<.00001,"depth unchanged");
                check(glGetInteger(GL_ACTIVE_TEXTURE)==GL_TEXTURE3 && glIsEnabled(GL_BLEND)
                    && glIsEnabled(GL_DEPTH_TEST) && glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING)==fbo,"state restored");
                reset();
                check(pass.render(fbo,color,depth,SIZE,SIZE,matrix,floats(.55f,0,-.2f,.7f),floats(.2f,.1f,1,3),1),"moving light");
                check(pixel(75,48,2)>pixel(25,48,2)+45,"light moves and changes hue");
                check(!pass.render(fbo,color,depth,SIZE,SIZE,matrix,floats(0,0,0,1),floats(1,1,1,1),0),"empty skip");
                check(!pass.render(fbo,color,color,SIZE,SIZE,matrix,floats(0,0,0,1),floats(1,1,1,1),1),"bad depth skip");
                check(glGetError()==GL_NO_ERROR,"no GL errors");
            } finally {
                glDeleteFramebuffers(fbo);glDeleteTextures(color);glDeleteTextures(depth);
            }
            System.out.println("WorldLightShaderCheck passed");
        } finally {glfwDestroyWindow(window);glfwTerminate();}
    }
}
