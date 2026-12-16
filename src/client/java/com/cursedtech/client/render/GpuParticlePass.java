package com.cursedtech.client.render;

import java.nio.FloatBuffer;
import java.util.List;
import org.lwjgl.BufferUtils;
import java.nio.IntBuffer;
import static org.lwjgl.opengl.GL32.*;

/** One instanced draw for all visible emitters. No particle objects or simulation on CPU. */
public final class GpuParticlePass implements AutoCloseable {
    public static final int MAX_EMITTERS=24, MAX_PARTICLES=3072;
    /** Reused by the render-thread collector. No entity/world references survive a frame. */
    public static final class Emitter {
        private float x,y,z,dx,dy,dz,scale,age,life;
        private int color,mode,seed,count;
        Emitter() {}
        public Emitter(float x,float y,float z,float dx,float dy,float dz,float scale,
                       float age,float life,int color,int mode,int seed,int count) {
            set(x,y,z,dx,dy,dz,scale,age,life,color,mode,seed,count);
        }
        void set(float x,float y,float z,float dx,float dy,float dz,float scale,
                 float age,float life,int color,int mode,int seed,int count) {
            this.x=x;this.y=y;this.z=z;this.dx=dx;this.dy=dy;this.dz=dz;this.scale=scale;
            this.age=age;this.life=life;this.color=color;this.mode=mode;this.seed=seed;this.count=count;
        }
    }
    private int program,vao;
    private final int view, projection, originScale, directionAge, tintLife, spans, batches, emission;
    // Render-thread scratch buffers, bounded at 1536 bytes for a full 24-emitter batch.
    private final FloatBuffer origins = BufferUtils.createFloatBuffer(MAX_EMITTERS * 4);
    private final FloatBuffer directions = BufferUtils.createFloatBuffer(MAX_EMITTERS * 4);
    private final FloatBuffer tints = BufferUtils.createFloatBuffer(MAX_EMITTERS * 4);
    private final IntBuffer ranges = BufferUtils.createIntBuffer(MAX_EMITTERS * 4);
    public GpuParticlePass(String vertex,String fragment) {
        int vs=compile(GL_VERTEX_SHADER,vertex),fs=0;
        try {
            fs=compile(GL_FRAGMENT_SHADER,fragment);
            program=glCreateProgram();glAttachShader(program,vs);glAttachShader(program,fs);glLinkProgram(program);
            if(glGetProgrami(program,GL_LINK_STATUS)!=GL_TRUE) throw new IllegalStateException(glGetProgramInfoLog(program));
            vao=glGenVertexArrays();
            view=uniform("View");projection=uniform("Projection");emission=uniform("Emission");
            originScale=uniform("Origins[0]");directionAge=uniform("Directions[0]");
            tintLife=uniform("Tints[0]");spans=uniform("Ranges[0]");batches=uniform("BatchCount");
        } catch(RuntimeException|LinkageError error){close();throw error;}
        finally {glDeleteShader(vs);if(fs!=0)glDeleteShader(fs);}
    }
    private int uniform(String name){int n=glGetUniformLocation(program,name);if(n<0)throw new IllegalStateException(name);return n;}
    private static int compile(int type,String source){
        int shader=glCreateShader(type);glShaderSource(shader,source);glCompileShader(shader);
        if(glGetShaderi(shader,GL_COMPILE_STATUS)!=GL_TRUE){String log=glGetShaderInfoLog(shader);glDeleteShader(shader);throw new IllegalStateException(log);}
        return shader;
    }
    public int render(int framebuffer,FloatBuffer viewMatrix,FloatBuffer projectionMatrix,List<Emitter> emitters,
                      int budget,float hdr) {
        if(emitters.isEmpty()||budget<=0||framebuffer<=0||glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING)!=framebuffer
            ||glIsEnabled(GL_RASTERIZER_DISCARD)||glGetInteger(GL_DRAW_BUFFER)!=GL_COLOR_ATTACHMENT0
            ||glGetInteger(GL_DRAW_BUFFER1)!=GL_NONE||glGetInteger(GL_SAMPLES)>1)return 0;
        int remaining=Math.min(MAX_PARTICLES,budget);
        int limit=Math.min(MAX_EMITTERS,emitters.size());
        origins.clear();
        directions.clear();
        tints.clear();
        ranges.clear();
        int drawn=0, sources=0;
        for(int i=0;i<limit && remaining>0;i++){
            Emitter e=emitters.get(i);
            int count=Math.min(remaining,e.count);
            if(count<=0||e.scale<=0||e.life<=0||e.age<0||!Float.isFinite(e.age)
                ||!Float.isFinite(e.life)||!Float.isFinite(e.scale)||e.mode<0||e.mode>2
                ||!Float.isFinite(e.x)||!Float.isFinite(e.y)||!Float.isFinite(e.z)
                ||!Float.isFinite(e.dx)||!Float.isFinite(e.dy)||!Float.isFinite(e.dz)
                ||(e.mode!=2&&e.age>=e.life))continue;
            origins.put(e.x).put(e.y).put(e.z).put(e.scale);
            directions.put(e.dx).put(e.dy).put(e.dz).put(e.age);
            tints.put(((e.color>>16)&255)/255f).put(((e.color>>8)&255)/255f).put((e.color&255)/255f).put(e.life);
            // Closed-open span preserves local instance IDs and the exact submitted order.
            ranges.put(drawn).put(drawn + count).put(e.seed).put(e.mode);
            drawn+=count;
            remaining-=count;
            sources++;
        }
        if(drawn==0)return 0;
        boolean depthMask=glGetBoolean(GL_DEPTH_WRITEMASK);
        int depthFunc=glGetInteger(GL_DEPTH_FUNC);
        try(var state=new BloomPass.GlState()){
            glEnable(GL_DEPTH_TEST);glDepthFunc(GL_LEQUAL);glDepthMask(false);
            glDisable(GL_CULL_FACE);glDisable(GL_STENCIL_TEST);glEnable(GL_BLEND);
            glBlendEquation(GL_FUNC_ADD);glBlendFunc(GL_SRC_ALPHA,GL_ONE);
            glColorMask(true,true,true,false);
            glUseProgram(program);glBindVertexArray(vao);
            glUniformMatrix4fv(view,false,viewMatrix);glUniformMatrix4fv(projection,false,projectionMatrix);
            glUniform1f(emission,Math.max(0,Math.min(1,hdr)));
            glUniform1i(batches,sources);
            glUniform4fv(originScale,origins.flip());
            glUniform4fv(directionAge,directions.flip());
            glUniform4fv(tintLife,tints.flip());
            glUniform4iv(spans,ranges.flip());
            glDrawArraysInstanced(GL_TRIANGLE_STRIP,0,4,drawn);
        }finally{glDepthMask(depthMask);glDepthFunc(depthFunc);}
        return drawn;
    }
    @Override public void close(){if(vao!=0)glDeleteVertexArrays(vao);if(program!=0)glDeleteProgram(program);vao=program=0;}
}
