package com.cursedtech.client.render;

import java.nio.FloatBuffer;
import static org.lwjgl.opengl.GL33.*;

/** Screen-space lighting. Samples the main attachments only while drawing to a separate FBO. */
public final class WorldLightPass implements AutoCloseable {
    public static final int MAX_LIGHTS = 12, MAX_WARPS = 12, MAX_VOLUMES = 6;
    private int program, vao, target, texture, width, height;
    private final int[] uniforms=new int[15];
    private final int[] oldScissor=new int[4];
    private String status = "not attempted";
    public String status() { return status; }
    private boolean skip(String reason) { status = reason; return false; }

    public WorldLightPass(String vertex, String fragment) {
        int vs = compile(GL_VERTEX_SHADER, vertex), fs = 0;
        try {
            fs = compile(GL_FRAGMENT_SHADER, fragment);
            program = glCreateProgram();
            glAttachShader(program, vs);
            glAttachShader(program, fs);
            glLinkProgram(program);
            if (glGetProgrami(program, GL_LINK_STATUS) == GL_FALSE)
                throw new IllegalStateException(glGetProgramInfoLog(program));
            vao = glGenVertexArrays();
            String[] names={"Scene","Depth","InverseViewProjection","Count","Lights[0]","Colors[0]","WarpCount","WarpTime","Warps[0]","WarpParams[0]","VolumeCount","VolumeSteps","Volumes[0]","VolumeColors[0]","VolumeParams[0]"};
            for(int i=0;i<names.length;i++) uniforms[i]=glGetUniformLocation(program,names[i]);
        } catch (RuntimeException | LinkageError e) {
            close();
            throw e;
        } finally {
            glDeleteShader(vs);
            if (fs != 0) glDeleteShader(fs);
        }
    }

    private static int compile(int type, String source) {
        int shader = glCreateShader(type);
        glShaderSource(shader, source);
        glCompileShader(shader);
        if (glGetShaderi(shader, GL_COMPILE_STATUS) == GL_FALSE) {
            String error = glGetShaderInfoLog(shader);
            glDeleteShader(shader);
            throw new IllegalStateException(error);
        }
        return shader;
    }

    public boolean render(int scene, int color, int depth, int w, int h, FloatBuffer inverse,
                          FloatBuffer positions, FloatBuffer colors, int count) {
        return render(scene,color,depth,w,h,inverse,positions,colors,count,null,null,0,0f);
    }

    public boolean render(int scene, int color, int depth, int w, int h, FloatBuffer inverse,
                          FloatBuffer positions, FloatBuffer colors, int count, FloatBuffer warps,
                          FloatBuffer warpParams, int warpCount, float time) {
        return render(scene,color,depth,w,h,inverse,positions,colors,count,warps,warpParams,warpCount,time,null,null,null,0,0);
    }

    public boolean render(int scene,int color,int depth,int w,int h,FloatBuffer inverse,
                          FloatBuffer positions,FloatBuffer colors,int count,FloatBuffer warps,
                          FloatBuffer warpParams,int warpCount,float time,FloatBuffer volumes,
                          FloatBuffer volumeColors,FloatBuffer volumeParams,int volumeCount,int volumeSteps) {
        return render(scene,color,depth,w,h,inverse,positions,colors,count,warps,warpParams,warpCount,time,
            volumes,volumeColors,volumeParams,volumeCount,volumeSteps,RenderRegion.Rect.full(w,h));
    }

    public boolean render(int scene,int color,int depth,int w,int h,FloatBuffer inverse,
                          FloatBuffer positions,FloatBuffer colors,int count,FloatBuffer warps,
                          FloatBuffer warpParams,int warpCount,float time,FloatBuffer volumes,
                          FloatBuffer volumeColors,FloatBuffer volumeParams,int volumeCount,int volumeSteps,
                          RenderRegion.Rect region) {
        if(region==null||region.empty()||region.x()<0||region.y()<0
            ||region.width()>w-region.x()||region.height()>h-region.y()) return skip("empty or invalid region");
        if (count < 0 || count > MAX_LIGHTS || warpCount < 0 || warpCount > MAX_WARPS
            || volumeCount < 0 || volumeCount > MAX_VOLUMES || volumeSteps < 0 || volumeSteps > 6
            || (volumeCount>0 && volumeSteps<1)
            || count+warpCount+volumeCount == 0 || scene <= 0 || color <= 0 || depth <= 0
            || w < 1 || h < 1 || glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING) != scene
            || glGetInteger(GL_SAMPLES) > 1 || glIsEnabled(GL_RASTERIZER_DISCARD)
            || glIsEnabled(GL_SCISSOR_TEST)) return skip("framebuffer binding, size, samples or raster state");
        try (var state = new BloomPass.GlState()) {
            if (!state.fullViewport(w, h) || glGetInteger(GL_DRAW_BUFFER) != GL_COLOR_ATTACHMENT0
                || !attachment(GL_COLOR_ATTACHMENT0, color) || !attachment(GL_DEPTH_ATTACHMENT, depth)) return skip("viewport or attachment mismatch");
            if (glGetInteger(GL_DRAW_BUFFER1) != GL_NONE) return skip("multiple draw buffers");
            glActiveTexture(GL_TEXTURE0);
            glBindTexture(GL_TEXTURE_2D, color);
            if (!dimensions(w,h) || glGetTexLevelParameteri(GL_TEXTURE_2D, 0, GL_TEXTURE_INTERNAL_FORMAT) != GL_RGBA8) return skip("unsupported color texture");
            glActiveTexture(GL_TEXTURE1);
            glBindTexture(GL_TEXTURE_2D, depth);
            if (!dimensions(w,h) || glGetTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_COMPARE_MODE) != GL_NONE) return skip("unsupported depth texture");
            glBindFramebuffer(GL_READ_FRAMEBUFFER, scene);
            if (glGetInteger(GL_READ_BUFFER) != GL_COLOR_ATTACHMENT0) return skip("unsupported read buffer");
            resize(w,h);
            glDisable(GL_SCISSOR_TEST);
            glDisable(GL_DEPTH_TEST);
            glDisable(GL_STENCIL_TEST);
            glDisable(GL_CULL_FACE);
            glDisable(GL_BLEND);
            glColorMask(true,true,true,true);
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER, target);
            glUseProgram(program);
            glBindVertexArray(vao);
            glActiveTexture(GL_TEXTURE0);
            glBindTexture(GL_TEXTURE_2D, color);
            BloomPass.bindSampler(0,0);
            glActiveTexture(GL_TEXTURE1);
            glBindTexture(GL_TEXTURE_2D, depth);
            BloomPass.bindSampler(1,0);
            glUniform1i(uniforms[0],0);
            glUniform1i(uniforms[1],1);
            glUniformMatrix4fv(uniforms[2],false,inverse);
            glUniform1i(uniforms[3],count);
            if(count>0) {
                glUniform4fv(uniforms[4],positions);
                glUniform4fv(uniforms[5],colors);
            }
            glUniform1i(uniforms[6],warpCount);
            glUniform1f(uniforms[7],time);
            if(warpCount>0) {
                glUniform4fv(uniforms[8],warps);
                glUniform4fv(uniforms[9],warpParams);
            }
            glUniform1i(uniforms[10],volumeCount);
            glUniform1i(uniforms[11],volumeSteps);
            if(volumeCount>0) {
                glUniform4fv(uniforms[12],volumes);
                glUniform4fv(uniforms[13],volumeColors);
                glUniform4fv(uniforms[14],volumeParams);
            }
            int x=region.x(),y=region.y(),rw=region.width(),rh=region.height();
            boolean cropped=rw!=w||rh!=h;
            if(cropped) {
                glGetIntegerv(GL_SCISSOR_BOX,oldScissor);
                glScissor(x,y,rw,rh);
                glEnable(GL_SCISSOR_TEST);
            }
            try { glDrawArrays(GL_TRIANGLES,0,3); }
            finally {
                if(cropped) {
                    glDisable(GL_SCISSOR_TEST);
                    glScissor(oldScissor[0],oldScissor[1],oldScissor[2],oldScissor[3]);
                }
            }
            glBindFramebuffer(GL_READ_FRAMEBUFFER,target);
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER,scene);
            glBlitFramebuffer(x,y,x+rw,y+rh,x,y,x+rw,y+rh,GL_COLOR_BUFFER_BIT,GL_NEAREST);
            status = "active";
            return true;
        }
    }

    private static boolean dimensions(int w,int h) {
        return glGetTexLevelParameteri(GL_TEXTURE_2D,0,GL_TEXTURE_WIDTH)==w
            && glGetTexLevelParameteri(GL_TEXTURE_2D,0,GL_TEXTURE_HEIGHT)==h;
    }

    private static boolean attachment(int point,int id) {
        return glGetFramebufferAttachmentParameteri(GL_DRAW_FRAMEBUFFER,point,GL_FRAMEBUFFER_ATTACHMENT_OBJECT_TYPE)==GL_TEXTURE
            && glGetFramebufferAttachmentParameteri(GL_DRAW_FRAMEBUFFER,point,GL_FRAMEBUFFER_ATTACHMENT_OBJECT_NAME)==id
            && glGetFramebufferAttachmentParameteri(GL_DRAW_FRAMEBUFFER,point,GL_FRAMEBUFFER_ATTACHMENT_TEXTURE_LEVEL)==0;
    }

    private void resize(int w,int h) {
        if (target != 0 && width == w && height == h) return;
        deleteTarget();
        int unpack = glGetInteger(GL_PIXEL_UNPACK_BUFFER_BINDING);
        glBindBuffer(GL_PIXEL_UNPACK_BUFFER,0);
        try {
            glActiveTexture(GL_TEXTURE0);
            texture = glGenTextures();
            glBindTexture(GL_TEXTURE_2D,texture);
            glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_NEAREST);
            glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_NEAREST);
            glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA8,w,h,0,GL_RGBA,GL_UNSIGNED_BYTE,0L);
            target = glGenFramebuffers();
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER,target);
            glFramebufferTexture2D(GL_DRAW_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,texture,0);
            if (glCheckFramebufferStatus(GL_DRAW_FRAMEBUFFER)!=GL_FRAMEBUFFER_COMPLETE)
                throw new IllegalStateException("World lighting framebuffer incomplete");
            width=w; height=h;
        } finally {
            glBindBuffer(GL_PIXEL_UNPACK_BUFFER,unpack);
        }
    }

    private void deleteTarget() {
        if(target!=0) glDeleteFramebuffers(target);
        if(texture!=0) glDeleteTextures(texture);
        target=texture=0;
    }

    @Override public void close() {
        deleteTarget();
        if(vao!=0) glDeleteVertexArrays(vao);
        if(program!=0) glDeleteProgram(program);
        vao=program=0;
    }
}
