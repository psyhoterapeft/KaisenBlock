import java.nio.*;
import java.nio.file.*;
import org.lwjgl.BufferUtils;
import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL33.*;

public class BondShaderCheck {
    static int compile(int type, Path path) throws Exception {
        int id=glCreateShader(type);
        glShaderSource(id,Files.readString(path));
        glCompileShader(id);
        if(glGetShaderi(id,GL_COMPILE_STATUS)!=GL_TRUE) throw new Exception(path+": "+glGetShaderInfoLog(id));
        return id;
    }
    static void i(int prog,String name,int x){int l=glGetUniformLocation(prog,name);if(l>=0)glUniform1i(l,x);}
    static void f(int prog,String name,float x){int l=glGetUniformLocation(prog,name);if(l>=0)glUniform1f(l,x);}
    static void v3(int prog,String name,float x,float y,float z){int l=glGetUniformLocation(prog,name);if(l>=0)glUniform3f(l,x,y,z);}
    static void mat(int prog,String name){int l=glGetUniformLocation(prog,name);if(l>=0)glUniformMatrix4fv(l,false,new float[]{1,0,0,0,0,1,0,0,0,0,1,0,0,0,0,1});}
    static void draw(int prog, int mode, int quality, float age, float palette) {
        float a=mode*2f,b=a+1f,c=0f,d=1f;
        float[] data={-1,-1,0,a,c,age,palette,1,1, 1,-1,0,b,c,age,palette,1,1, 1,1,0,b,d,age,palette,1,1, -1,1,0,a,d,age,palette,1,1};
        int vao=glGenVertexArrays(),vbo=glGenBuffers();
        glBindVertexArray(vao);glBindBuffer(GL_ARRAY_BUFFER,vbo);
        glBufferData(GL_ARRAY_BUFFER,data,GL_STATIC_DRAW);
        String[] names={"Position","UV0","Color"};int[] sizes={3,2,4};long[] offsets={0,12,20};
        for(int j=0;j<3;j++){int l=glGetAttribLocation(prog,names[j]);if(l>=0){glEnableVertexAttribArray(l);glVertexAttribPointer(l,sizes[j],GL_FLOAT,false,36,offsets[j]);}}
        i(prog,"BondQuality",quality);
        glViewport(0,0,128,128);glClearColor(.25f,.25f,.25f,1);glClear(GL_COLOR_BUFFER_BIT);
        glDrawArrays(GL_TRIANGLE_FAN,0,4);glFinish();
        ByteBuffer pixels=BufferUtils.createByteBuffer(128*128*4);
        glReadPixels(0,0,128,128,GL_RGBA,GL_UNSIGNED_BYTE,pixels);
        int lit=0,peak=0;for(int j=0;j<128*128;j++){int m=Math.max(pixels.get(j*4)&255,Math.max(pixels.get(j*4+1)&255,pixels.get(j*4+2)&255));if(m>90||m<40)lit++;peak=Math.max(peak,m);}
        int err=glGetError();
        if(err!=GL_NO_ERROR||lit<5)throw new IllegalStateException("render mode="+mode+" quality="+quality+" lit="+lit+" err="+err);
        System.out.println("PASS mode="+mode+" quality="+quality+" age="+age+" lit="+lit+" peak="+peak);
        glDeleteBuffers(vbo);glDeleteVertexArrays(vao);
    }
    public static void main(String[] args) throws Exception {
        if(!glfwInit())throw new IllegalStateException("GLFW init failed");
        long window=0;
        try{
            glfwWindowHint(GLFW_VISIBLE,GLFW_FALSE);glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR,3);glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR,3);glfwWindowHint(GLFW_OPENGL_PROFILE,GLFW_OPENGL_CORE_PROFILE);
            window=glfwCreateWindow(128,128,"Shader validation",0,0);
            if(window==0)throw new IllegalStateException("GLFW hidden context unavailable");
            glfwMakeContextCurrent(window);org.lwjgl.opengl.GL.createCapabilities();
            System.out.println("OpenGL: "+glGetString(GL_VERSION)+" / "+glGetString(GL_RENDERER));
            Path root=Path.of(args[0]);int v=compile(GL_VERTEX_SHADER,root.resolve("cursedtech_bond.vsh")), f=compile(GL_FRAGMENT_SHADER,root.resolve("cursedtech_bond.fsh"));
            int prog=glCreateProgram();glAttachShader(prog,v);glAttachShader(prog,f);glLinkProgram(prog);
            if(glGetProgrami(prog,GL_LINK_STATUS)!=GL_TRUE)throw new Exception(glGetProgramInfoLog(prog));
            System.out.println("GLSL vertex/fragment compile and link PASS");
            glUseProgram(prog);mat(prog,"ModelViewMat");mat(prog,"ProjMat");v3(prog,"VoidCenter",0,0,0);v3(prog,"VoidFocus",.1f,.1f,.35f);
            f(prog,"GameTime",.12f);f(prog,"VoidSeed",.3f);f(prog,"VoidAge",32f);int l=glGetUniformLocation(prog,"ColorModulator");glUniform4f(l,1,1,1,1);
            glEnable(GL_BLEND);glBlendFunc(GL_SRC_ALPHA,GL_ONE_MINUS_SRC_ALPHA);
            for(int q=1;q<=3;q++)for(int mode=0;mode<5;mode++)for(float age:new float[]{.08f,.50f,.90f})for(float palette:new float[]{0f,1f})draw(prog,mode,q,age,palette);
            glDeleteProgram(prog);glDeleteShader(v);glDeleteShader(f);
        }finally{if(window!=0)glfwDestroyWindow(window);glfwTerminate();}
    }
}
