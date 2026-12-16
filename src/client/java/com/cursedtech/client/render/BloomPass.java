package com.cursedtech.client.render;

import org.lwjgl.system.MemoryStack;
import org.lwjgl.opengl.GL;

import java.util.Arrays;

import static org.lwjgl.opengl.GL33.*;

/** Bloom with an optional scoped floating-point color attachment for the FX batch. */
public final class BloomPass implements AutoCloseable {
    private static final int BEFORE = 0, AFTER = 1, FILTER = 2;

    private final int[] targets = new int[3];
    private final int[] textures = new int[3];
    private int program;
    private int vertexArray;
    private final int sourceUniform, baselineUniform, modeUniform, stepUniform, strengthUniform;
    private int width, height;
    private int scene, sceneWidth, sceneHeight;
    private boolean captured, floatTargets;
    private int hdrTarget, hdrTexture, hdrWidth, hdrHeight, originalColor;
    private static final float[] BLACK = new float[4];
    // Null means the legacy full viewport path. Scene UVs and framebuffer dimensions never change.
    private RenderRegion.Rect affected, downsample, hdrCopy;


    public BloomPass(String vertexSource, String fragmentSource) {
        int vertex = compile(GL_VERTEX_SHADER, vertexSource);
        int fragment = 0;
        try {
            fragment = compile(GL_FRAGMENT_SHADER, fragmentSource);
            program = glCreateProgram();
            glAttachShader(program, vertex);
            glAttachShader(program, fragment);
            glLinkProgram(program);
            if (glGetProgrami(program, GL_LINK_STATUS) == GL_FALSE) {
                throw new IllegalStateException(glGetProgramInfoLog(program));
            }
            sourceUniform = glGetUniformLocation(program, "Source");
            baselineUniform = glGetUniformLocation(program, "Baseline");
            modeUniform = glGetUniformLocation(program, "BloomMode");
            stepUniform = glGetUniformLocation(program, "Step");
            strengthUniform = glGetUniformLocation(program, "Strength");
            vertexArray = glGenVertexArrays();
        } catch (RuntimeException | LinkageError error) {
            close();
            throw error;
        } finally {
            glDeleteShader(vertex);
            if (fragment != 0) glDeleteShader(fragment);
        }
    }

    public boolean capture(int framebuffer, int framebufferWidth, int framebufferHeight, int divisor) {
        return capture(framebuffer, framebufferWidth, framebufferHeight, divisor, 0);
    }

    /** Passing the known vanilla color texture opts into HDR when the attachment is compatible. */
    public boolean capture(int framebuffer, int framebufferWidth, int framebufferHeight, int divisor, int colorTexture) {
        return capture(framebuffer, framebufferWidth, framebufferHeight, divisor, colorTexture, null);
    }

    /** The caller supplies conservative bounds of all writes while captured, or null if unknown. */
    public boolean capture(int framebuffer,int framebufferWidth,int framebufferHeight,int divisor,int colorTexture,
                           RenderRegion.Rect footprint) {
        abort();
        if (framebuffer <= 0 || framebufferWidth <= 0 || framebufferHeight <= 0 || divisor < 1
            || glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING) != framebuffer || glGetInteger(GL_SAMPLES) > 1
            || glIsEnabled(GL_RASTERIZER_DISCARD) || glGetInteger(GL_DRAW_BUFFER) != GL_COLOR_ATTACHMENT0
            || glGetInteger(GL_DRAW_BUFFER1) != GL_NONE) return false;
        scene = framebuffer;
        sceneWidth = framebufferWidth;
        sceneHeight = framebufferHeight;
        if(footprint!=null && footprint.empty()) return false;
        affected = footprint != null && footprint.x()>=0 && footprint.y()>=0
            && footprint.width()<=sceneWidth-footprint.x() && footprint.height()<=sceneHeight-footprint.y()
            && (long)footprint.width()*footprint.height()*4 < (long)sceneWidth*sceneHeight*3 ? footprint : null;
        try (var saved = new GlState(affected!=null)) {
            if (!saved.fullViewport(sceneWidth, sceneHeight)) return false;
            glBindFramebuffer(GL_READ_FRAMEBUFFER, scene);
            if (glGetInteger(GL_READ_BUFFER) != GL_COLOR_ATTACHMENT0) return false;
            glDisable(GL_SCISSOR_TEST);
            boolean hdr = colorTexture > 0 && compatibleColor(colorTexture);
            resize(Math.max(1, sceneWidth / divisor), Math.max(1, sceneHeight / divisor), hdr);
            downsample = affected==null ? null : affected.scale(sceneWidth,sceneHeight,width,height,2,2);
            // Snapshot uses the original full-screen blit phase. Its cropped pixels may sample
            // outside the footprint, so copy the required bilinear guard before swapping attachments.
            hdrCopy = downsample==null ? null : downsample.scale(width,height,sceneWidth,sceneHeight,2,2);
            snapshot(BEFORE);
            glDisable(GL_SCISSOR_TEST);
            if (hdr) {
                try {
                    beginHdr(colorTexture);
                } catch (RuntimeException | LinkageError error) {
                    // The original color attachment and depth remain usable for SDR bloom.
                    restoreColor();
                    deleteHdr();
                }
            } else {
                deleteHdr();
            }
        }
        captured = true;
        return true;
    }

    public boolean hdrActive() { return captured && originalColor != 0; }
    int coveredPixels(){return affected==null ? sceneWidth*sceneHeight : affected.width()*affected.height();}

    public void composite(float strength, float blurRadius) {
        if (!captured) return;
        captured = false;
        if (glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING) != scene) {
            abort();
            return;
        }
        try (var saved = new GlState(affected!=null)) {
            if (!saved.fullViewport(sceneWidth, sceneHeight)) {
                abort();
                return;
            }
            glDisable(GL_SCISSOR_TEST);
            glDisable(GL_DEPTH_TEST);
            glDisable(GL_STENCIL_TEST);
            glDisable(GL_CULL_FACE);
            glDisable(GL_BLEND);
            glColorMask(true, true, true, true);
            snapshot(AFTER);

            glUseProgram(program);
            glBindVertexArray(vertexArray);
            glUniform1i(sourceUniform, 0);
            glUniform1i(baselineUniform, 1);
            bindSampler(0, 0);
            bindSampler(1, 0);

            if (originalColor != 0) {
                // Capture happened before restoring the SDR attachment, so bloom sees >1.
                restoreColor();
                glViewport(0, 0, sceneWidth, sceneHeight);
                try {
                    scissor(affected);
                    draw(scene, hdrTexture, 3);
                } catch (RuntimeException | LinkageError error) {
                    copyHdrBack();
                    throw error;
                }
            }
            glViewport(0, 0, width, height);

            int reach = (int)Math.min(Math.max(width,height),Math.ceil(3.230769 * Math.abs(blurRadius)) + 1);
            var horizontal = downsample==null ? null : downsample.scale(width,height,width,height,reach,0);
            var vertical = horizontal==null ? null : horizontal.scale(width,height,width,height,0,reach);

            bindTexture(GL_TEXTURE1, textures[BEFORE]);
            drawMasked(targets[FILTER], textures[AFTER], 0, downsample);
            bindTexture(GL_TEXTURE1, 0);
            glUniform2f(stepUniform, blurRadius / width, 0);
            drawMasked(targets[BEFORE], textures[FILTER], 1, horizontal);
            glUniform2f(stepUniform, 0, blurRadius / height);
            drawMasked(targets[AFTER], textures[BEFORE], 1, vertical);

            glViewport(0, 0, sceneWidth, sceneHeight);
            var glow = vertical==null ? null : vertical.scale(width,height,sceneWidth,sceneHeight,2,2);
            if (glow != null) {
                if(saved.scissor)glow=glow.intersect(saved.scissorBox);
                if(glow.empty())return;
                scissor(glow);
            } else if(saved.scissor) glEnable(GL_SCISSOR_TEST);
            glColorMask(saved.red, saved.green, saved.blue, false);
            glEnable(GL_BLEND);
            glBlendEquation(GL_FUNC_ADD);
            glBlendFunc(GL_ONE, GL_ONE);
            glUniform1f(strengthUniform, strength);
            draw(scene, textures[AFTER], 2);
        } finally {
            // A failed post pass must never leave Minecraft rendering into our attachment.
            abort();
        }
    }

    private boolean compatibleColor(int colorTexture) {
        glBindFramebuffer(GL_READ_FRAMEBUFFER, scene);
        glBindFramebuffer(GL_DRAW_FRAMEBUFFER, scene);
        if (glGetInteger(GL_DRAW_BUFFER) != GL_COLOR_ATTACHMENT0
            || glGetInteger(GL_READ_BUFFER) != GL_COLOR_ATTACHMENT0
            || glGetFramebufferAttachmentParameteri(GL_DRAW_FRAMEBUFFER, GL_COLOR_ATTACHMENT0,
                GL_FRAMEBUFFER_ATTACHMENT_OBJECT_TYPE) != GL_TEXTURE
            || glGetFramebufferAttachmentParameteri(GL_DRAW_FRAMEBUFFER, GL_COLOR_ATTACHMENT0,
                GL_FRAMEBUFFER_ATTACHMENT_OBJECT_NAME) != colorTexture
            || glGetFramebufferAttachmentParameteri(GL_DRAW_FRAMEBUFFER, GL_COLOR_ATTACHMENT0,
                GL_FRAMEBUFFER_ATTACHMENT_TEXTURE_LEVEL) != 0) return false;
        bindTexture(GL_TEXTURE0, colorTexture);
        return glGetTexLevelParameteri(GL_TEXTURE_2D, 0, GL_TEXTURE_INTERNAL_FORMAT) == GL_RGBA8
            && glGetTexLevelParameteri(GL_TEXTURE_2D, 0, GL_TEXTURE_WIDTH) == sceneWidth
            && glGetTexLevelParameteri(GL_TEXTURE_2D, 0, GL_TEXTURE_HEIGHT) == sceneHeight;
    }

    private void beginHdr(int colorTexture) {
        if (hdrWidth != sceneWidth || hdrHeight != sceneHeight || hdrTarget == 0) {
            deleteHdr();
            int unpack = glGetInteger(GL_PIXEL_UNPACK_BUFFER_BINDING);
            glBindBuffer(GL_PIXEL_UNPACK_BUFFER, 0);
            try {
                hdrTexture = glGenTextures();
                bindTexture(GL_TEXTURE0, hdrTexture);
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
                glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA16F, sceneWidth, sceneHeight, 0, GL_RGBA, GL_FLOAT, 0L);
                hdrTarget = glGenFramebuffers();
                glBindFramebuffer(GL_DRAW_FRAMEBUFFER, hdrTarget);
                glFramebufferTexture2D(GL_DRAW_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, hdrTexture, 0);
                if (glCheckFramebufferStatus(GL_DRAW_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE)
                    throw new IllegalStateException("Incomplete HDR target");
                hdrWidth = sceneWidth;
                hdrHeight = sceneHeight;
            } finally {
                glBindBuffer(GL_PIXEL_UNPACK_BUFFER, unpack);
            }
        }
        glBindFramebuffer(GL_READ_FRAMEBUFFER, scene);
        glBindFramebuffer(GL_DRAW_FRAMEBUFFER, hdrTarget);
        copy(hdrCopy);
        glBindFramebuffer(GL_DRAW_FRAMEBUFFER, scene);
        // Keep the main FBO identity and existing world depth attachment during all FX layers.
        originalColor = colorTexture;
        glFramebufferTexture2D(GL_DRAW_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, hdrTexture, 0);
        if (glCheckFramebufferStatus(GL_DRAW_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE)
            throw new IllegalStateException("Incomplete HDR scene");
    }

    private void restoreColor() {
        if (originalColor == 0) return;
        glBindFramebuffer(GL_DRAW_FRAMEBUFFER, scene);
        glFramebufferTexture2D(GL_DRAW_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, originalColor, 0);
        originalColor = 0;
    }

    private void copyHdrBack() {
        glDisable(GL_SCISSOR_TEST);
        glBindFramebuffer(GL_READ_FRAMEBUFFER, hdrTarget);
        glBindFramebuffer(GL_DRAW_FRAMEBUFFER, scene);
        copy(affected);
    }

    private void copy(RenderRegion.Rect rect) {
        int x=rect==null ? 0 : rect.x(), y=rect==null ? 0 : rect.y();
        int right=rect==null ? sceneWidth : x+rect.width(), top=rect==null ? sceneHeight : y+rect.height();
        glBlitFramebuffer(x,y,right,top,x,y,right,top,GL_COLOR_BUFFER_BIT,GL_NEAREST);
    }

    /** Restore the vanilla attachment even if FX rendering or composition fails. */
    public void abort() {
        captured = false;
        if (originalColor == 0) return;
        try (var saved = new GlState()) {
            restoreColor();
            copyHdrBack();
        }
    }

    private void deleteHdr() {
        if (hdrTarget != 0) glDeleteFramebuffers(hdrTarget);
        if (hdrTexture != 0) glDeleteTextures(hdrTexture);
        hdrTarget = hdrTexture = hdrWidth = hdrHeight = 0;
    }

    private void snapshot(int destination) {
        scissor(downsample);
        glBindFramebuffer(GL_READ_FRAMEBUFFER, scene);
        glBindFramebuffer(GL_DRAW_FRAMEBUFFER, targets[destination]);
        glBlitFramebuffer(0, 0, sceneWidth, sceneHeight, 0, 0, width, height, GL_COLOR_BUFFER_BIT, GL_LINEAR);
    }

    private static void scissor(RenderRegion.Rect rect) {
        if(rect==null)glDisable(GL_SCISSOR_TEST);
        else {
            glEnable(GL_SCISSOR_TEST);
            glScissor(rect.x(),rect.y(),rect.width(),rect.height());
        }
    }

    private void drawMasked(int framebuffer,int texture,int mode,RenderRegion.Rect rect) {
        if(rect!=null) {
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER,framebuffer);
            glDisable(GL_SCISSOR_TEST);
            // Outside the affected support, this pass mathematically produces black.
            // A clear prevents stale pixels from the previous frame entering bilinear taps.
            glClearBufferfv(GL_COLOR,0,BLACK);
        }
        scissor(rect);
        draw(framebuffer,texture,mode);
    }

    private void draw(int framebuffer, int texture, int mode) {
        glBindFramebuffer(GL_DRAW_FRAMEBUFFER, framebuffer);
        bindTexture(GL_TEXTURE0, texture);
        glUniform1i(modeUniform, mode);
        glDrawArrays(GL_TRIANGLES, 0, 3);
    }

    private void resize(int newWidth, int newHeight, boolean hdr) {
        if (width == newWidth && height == newHeight && floatTargets == hdr) return;
        deleteTargets();
        int unpackBuffer = glGetInteger(GL_PIXEL_UNPACK_BUFFER_BINDING);
        glBindBuffer(GL_PIXEL_UNPACK_BUFFER, 0);
        try {
            for (int i = 0; i < targets.length; i++) {
                textures[i] = glGenTextures();
                bindTexture(GL_TEXTURE0, textures[i]);
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
                glTexImage2D(GL_TEXTURE_2D, 0, hdr ? GL_RGBA16F : GL_RGBA8, newWidth, newHeight, 0,
                    GL_RGBA, hdr ? GL_FLOAT : GL_UNSIGNED_BYTE, 0L);

                targets[i] = glGenFramebuffers();
                glBindFramebuffer(GL_DRAW_FRAMEBUFFER, targets[i]);
                glFramebufferTexture2D(GL_DRAW_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, textures[i], 0);
                int status = glCheckFramebufferStatus(GL_DRAW_FRAMEBUFFER);
                if (status != GL_FRAMEBUFFER_COMPLETE) throw new IllegalStateException("Bloom framebuffer status " + status);
            }
        } finally {
            glBindBuffer(GL_PIXEL_UNPACK_BUFFER, unpackBuffer);
        }
        width = newWidth;
        height = newHeight;
        floatTargets = hdr;
    }

    private static void bindTexture(int slot, int texture) {
        glActiveTexture(slot);
        glBindTexture(GL_TEXTURE_2D, texture);
    }

    private static int compile(int stage, String source) {
        int shader = glCreateShader(stage);
        glShaderSource(shader, source);
        glCompileShader(shader);
        if (glGetShaderi(shader, GL_COMPILE_STATUS) == GL_TRUE) return shader;
        String error = glGetShaderInfoLog(shader);
        glDeleteShader(shader);
        throw new IllegalStateException(error);
    }

    private void deleteTargets() {
        glDeleteFramebuffers(targets);
        glDeleteTextures(textures);
        Arrays.fill(targets, 0);
        Arrays.fill(textures, 0);
        width = height = 0;
    }

    @Override
    public void close() {
        abort();
        deleteHdr();
        deleteTargets();
        if (vertexArray != 0) glDeleteVertexArrays(vertexArray);
        if (program != 0) glDeleteProgram(program);
        vertexArray = program = 0;
        captured = false;
    }

    static boolean samplerObjects() {
        var caps = GL.getCapabilities();
        return caps.OpenGL33 || caps.GL_ARB_sampler_objects;
    }

    static void bindSampler(int unit, int sampler) {
        if (samplerObjects()) glBindSampler(unit, sampler);
    }

    /** Keep raw GL calls invisible to Minecraft's cached render state. */
    static final class GlState implements AutoCloseable {
        private final int drawFramebuffer = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
        private final int readFramebuffer = glGetInteger(GL_READ_FRAMEBUFFER_BINDING);
        private final int program = glGetInteger(GL_CURRENT_PROGRAM);
        private final int vertexArray = glGetInteger(GL_VERTEX_ARRAY_BINDING);
        private final int activeTexture = glGetInteger(GL_ACTIVE_TEXTURE);
        private final int texture0, texture1, sampler0, sampler1;
        private final int viewportX, viewportY, viewportWidth, viewportHeight;
        private final boolean red, green, blue, alpha;
        private final boolean scissor = glIsEnabled(GL_SCISSOR_TEST);
        private final RenderRegion.Rect scissorBox;
        private final boolean depth = glIsEnabled(GL_DEPTH_TEST);
        private final boolean stencil = glIsEnabled(GL_STENCIL_TEST);
        private final boolean cull = glIsEnabled(GL_CULL_FACE);
        private final boolean blend = glIsEnabled(GL_BLEND);
        private final int blendSrcRgb = glGetInteger(GL_BLEND_SRC_RGB);
        private final int blendDstRgb = glGetInteger(GL_BLEND_DST_RGB);
        private final int blendSrcAlpha = glGetInteger(GL_BLEND_SRC_ALPHA);
        private final int blendDstAlpha = glGetInteger(GL_BLEND_DST_ALPHA);
        private final int blendRgbEquation = glGetInteger(GL_BLEND_EQUATION_RGB);
        private final int blendAlphaEquation = glGetInteger(GL_BLEND_EQUATION_ALPHA);

        GlState() {this(false);}
        GlState(boolean saveScissor) {
            try (MemoryStack stack = MemoryStack.stackPush()) {
                var viewport = stack.mallocInt(4);
                glGetIntegerv(GL_VIEWPORT, viewport);
                viewportX = viewport.get(0);
                viewportY = viewport.get(1);
                viewportWidth = viewport.get(2);
                viewportHeight = viewport.get(3);
                if(saveScissor) {
                    glGetIntegerv(GL_SCISSOR_BOX,viewport);
                    scissorBox=new RenderRegion.Rect(viewport.get(0),viewport.get(1),viewport.get(2),viewport.get(3));
                } else scissorBox=null;
                var color = stack.malloc(4);
                glGetBooleanv(GL_COLOR_WRITEMASK, color);
                red = color.get(0) != 0;
                green = color.get(1) != 0;
                blue = color.get(2) != 0;
                alpha = color.get(3) != 0;
            }
            glActiveTexture(GL_TEXTURE0);
            texture0 = glGetInteger(GL_TEXTURE_BINDING_2D);
            sampler0 = samplerObjects() ? glGetInteger(GL_SAMPLER_BINDING) : 0;
            glActiveTexture(GL_TEXTURE1);
            texture1 = glGetInteger(GL_TEXTURE_BINDING_2D);
            sampler1 = samplerObjects() ? glGetInteger(GL_SAMPLER_BINDING) : 0;
            glActiveTexture(activeTexture);
        }

        boolean fullViewport(int width, int height) {
            return viewportX == 0 && viewportY == 0 && viewportWidth == width && viewportHeight == height;
        }

        @Override
        public void close() {
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER, drawFramebuffer);
            glBindFramebuffer(GL_READ_FRAMEBUFFER, readFramebuffer);
            glViewport(viewportX, viewportY, viewportWidth, viewportHeight);
            glUseProgram(program);
            glBindVertexArray(vertexArray);
            bindTexture(GL_TEXTURE0, texture0);
            bindTexture(GL_TEXTURE1, texture1);
            bindSampler(0, sampler0);
            bindSampler(1, sampler1);
            glActiveTexture(activeTexture);
            glColorMask(red, green, blue, alpha);
            glBlendFuncSeparate(blendSrcRgb, blendDstRgb, blendSrcAlpha, blendDstAlpha);
            glBlendEquationSeparate(blendRgbEquation, blendAlphaEquation);
            if(scissorBox!=null)glScissor(scissorBox.x(),scissorBox.y(),scissorBox.width(),scissorBox.height());
            enabled(GL_SCISSOR_TEST, scissor);
            enabled(GL_DEPTH_TEST, depth);
            enabled(GL_STENCIL_TEST, stencil);
            enabled(GL_CULL_FACE, cull);
            enabled(GL_BLEND, blend);
        }

        private static void enabled(int capability, boolean enabled) {
            if (enabled) glEnable(capability);
            else glDisable(capability);
        }
    }
}
