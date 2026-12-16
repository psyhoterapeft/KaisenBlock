import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL;
import java.nio.file.*;
import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL32.*;

public final class HdrEmissionShaderCheck {
    static final int SIZE=128;
    static void check(boolean b,String msg){if(!b)throw new AssertionError(msg);}
    static int compile(int type,Path p)throws Exception{
        int id=glCreateShader(type);glShaderSource(id,Files.readString(p));glCompileShader(id);
        check(glGetShaderi(id,GL_COMPILE_STATUS)==GL_TRUE,p+": "+glGetShaderInfoLog(id));return id;
    }
    static void f(int prog,String name,float value){
        int l=glGetUniformLocation(prog,name);if(l>=0)glUniform1f(l,value);
    }
    static void i(int prog,String name,int value){
        int l=glGetUniformLocation(prog,name);if(l>=0)glUniform1i(l,value);
    }
    static float draw(int program,int mode,float[] tint,float hdr){
        float u=mode*2f;
        float[] data={
            -1,-1,0,u,0,tint[0],tint[1],tint[2],1,
            1,-1,0,u+1,0,tint[0],tint[1],tint[2],1,
            1,1,0,u+1,1,tint[0],tint[1],tint[2],1,
            -1,1,0,u,1,tint[0],tint[1],tint[2],1
        };
        int vao=glGenVertexArrays(),vbo=glGenBuffers();
        glBindVertexArray(vao);glBindBuffer(GL_ARRAY_BUFFER,vbo);glBufferData(GL_ARRAY_BUFFER,data,GL_STATIC_DRAW);
        String[] names={"Position","UV0","Color"};int[] sizes={3,2,4};long[] offsets={0,12,20};
        for(int j=0;j<3;j++){int l=glGetAttribLocation(program,names[j]);if(l>=0){glEnableVertexAttribArray(l);glVertexAttribPointer(l,sizes[j],GL_FLOAT,false,36,offsets[j]);}}
        f(program,"HdrEmission",hdr);
        glClearColor(0,0,0,0);glClear(GL_COLOR_BUFFER_BIT);
        glDrawArrays(GL_TRIANGLE_FAN,0,4);
        var b=BufferUtils.createFloatBuffer(SIZE*SIZE*4);
        glReadPixels(0,0,SIZE,SIZE,GL_RGBA,GL_FLOAT,b);
        float peak=0;for(int j=0;j<SIZE*SIZE*4;j++)if(j%4!=3){check(Float.isFinite(b.get(j)),"finite color");peak=Math.max(peak,b.get(j));}
        glDeleteBuffers(vbo);glDeleteVertexArrays(vao);
        return peak;
    }
    static void profile(Path root,String name,int[] modes,float[][] tints)throws Exception{
        int v=compile(GL_VERTEX_SHADER,root.resolve("cursedtech_"+name+".vsh")),f=compile(GL_FRAGMENT_SHADER,root.resolve("cursedtech_"+name+".fsh"));
        int p=glCreateProgram();glAttachShader(p,v);glAttachShader(p,f);glLinkProgram(p);
        check(glGetProgrami(p,GL_LINK_STATUS)==GL_TRUE,glGetProgramInfoLog(p));glUseProgram(p);
        float[] identity={1,0,0,0,0,1,0,0,0,0,1,0,0,0,0,1};
        glUniformMatrix4fv(glGetUniformLocation(p,"ModelViewMat"),false,identity);
        glUniformMatrix4fv(glGetUniformLocation(p,"ProjMat"),false,identity);
        glUniform4f(glGetUniformLocation(p,"ColorModulator"),1,1,1,1);
        f(p,"GameTime",.12f);i(p,"CursedSamples",20);i(p,"FireQuality",3);i(p,"SlashQuality",3);
        check(glGetUniformLocation(p,"HdrEmission")>=0,"HDR uniform");
        for(int j=0;j<modes.length;j++){
            float sdr=draw(p,modes[j],tints[j],0),hdr=draw(p,modes[j],tints[j],1);
            System.out.println(name+" mode="+modes[j]+" SDR="+sdr+" HDR="+hdr);
            check(sdr<=1.001f&&hdr>1.08f&&hdr>sdr+.12f,"emission above SDR: "+name+" "+modes[j]);
        }
        glDeleteProgram(p);glDeleteShader(v);glDeleteShader(f);
    }
    public static void main(String[] args)throws Exception{
        check(glfwInit(),"GLFW");glfwWindowHint(GLFW_VISIBLE,GLFW_FALSE);glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR,3);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR,2);glfwWindowHint(GLFW_OPENGL_PROFILE,GLFW_OPENGL_CORE_PROFILE);
        long win=glfwCreateWindow(SIZE,SIZE,"HDR emission check",0,0);check(win!=0,"context");
        try{
            glfwMakeContextCurrent(win);GL.createCapabilities();
            System.out.println(glGetString(GL_VERSION)+" / "+glGetString(GL_RENDERER));
            int fb=glGenFramebuffers(),tex=glGenTextures();glBindFramebuffer(GL_FRAMEBUFFER,fb);glBindTexture(GL_TEXTURE_2D,tex);
            glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA16F,SIZE,SIZE,0,GL_RGBA,GL_FLOAT,0L);
            glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,tex,0);
            check(glCheckFramebufferStatus(GL_FRAMEBUFFER)==GL_FRAMEBUFFER_COMPLETE,"float FBO");
            glViewport(0,0,SIZE,SIZE);
            Path root=Path.of(args[0]);
            profile(root,"purple",new int[]{0,2,4},new float[][]{{.63f,.25f,1},{.25f,.66f,1},{1,.16f,.23f}});
            profile(root,"fire",new int[]{0,2},new float[][]{{1,1,1},{1,1,1}});
            profile(root,"slash",new int[]{0},new float[][]{{.10f,1,1}});
            check(glGetError()==GL_NO_ERROR,"no GL errors");
            glDeleteFramebuffers(fb);glDeleteTextures(tex);
            System.out.println("HdrEmissionShaderCheck passed");
        }finally{glfwDestroyWindow(win);glfwTerminate();}
    }
}
