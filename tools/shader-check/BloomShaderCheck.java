import com.cursedtech.client.render.BloomPass;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL33.*;

/** Exercises the production framebuffer passes using a synthetic scene and an emissive mark. */
public final class BloomShaderCheck {
    private static final int SIZE = 96;

    public static void main(String[] args) throws Exception {
        if (!glfwInit()) throw new IllegalStateException("GLFW init failed");
        long window = 0;
        try {
            glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE);
            glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 3);
            glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 2);
            glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE);
            window = glfwCreateWindow(SIZE, SIZE, "CursedTech bloom check", 0, 0);
            require(window != 0, "hidden OpenGL context available");
            glfwMakeContextCurrent(window);
            GL.createCapabilities();
            System.out.println("GL version: " + glGetString(GL_VERSION) + ", sampler objects: " + (GL.getCapabilities().OpenGL33 || GL.getCapabilities().GL_ARB_sampler_objects));
            System.out.println("OpenGL: " + glGetString(GL_RENDERER));
            Path post = Path.of(args[0]).resolveSibling("post");
            try (var bloom = new BloomPass(Files.readString(post.resolve("cursedtech_bloom.vsh")),
                                           Files.readString(post.resolve("cursedtech_bloom.fsh")))) {
                int scene = glGenFramebuffers(), texture = glGenTextures(), depth = glGenRenderbuffers();
                glBindFramebuffer(GL_FRAMEBUFFER, scene);
                glBindTexture(GL_TEXTURE_2D, texture);
                glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, SIZE, SIZE, 0, GL_RGBA, GL_UNSIGNED_BYTE, 0L);
                glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, texture, 0);
                glBindRenderbuffer(GL_RENDERBUFFER, depth);
                glRenderbufferStorage(GL_RENDERBUFFER, GL_DEPTH_COMPONENT24, SIZE, SIZE);
                glFramebufferRenderbuffer(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_RENDERBUFFER, depth);
                require(glCheckFramebufferStatus(GL_FRAMEBUFFER) == GL_FRAMEBUFFER_COMPLETE, "test framebuffer complete");
                try {
                    checkScene(bloom, scene);
                    checkHdr(bloom, scene, texture);
                    checkCompatibility(bloom, scene, texture);
                    checkReload(post, scene, texture);
                } finally {
                    glDeleteRenderbuffers(depth);
                    glDeleteTextures(texture);
                    glDeleteFramebuffers(scene);
                }
            }
            require(glGetError() == GL_NO_ERROR, "OpenGL error-free");
            System.out.println("BloomShaderCheck passed");
        } finally {
            if (window != 0) glfwDestroyWindow(window);
            glfwTerminate();
        }
    }

    private static void checkCompatibility(BloomPass bloom, int scene, int texture) {
        glBindFramebuffer(GL_FRAMEBUFFER, scene);
        glEnable(GL_RASTERIZER_DISCARD);
        require(!bloom.capture(scene, SIZE, SIZE, 2, texture), "skip rasterizer discard");
        require(glIsEnabled(GL_RASTERIZER_DISCARD), "discard state untouched");
        glDisable(GL_RASTERIZER_DISCARD);
        glReadBuffer(GL_NONE);
        require(!bloom.capture(scene, SIZE, SIZE, 2, texture), "skip incompatible read buffer");
        require(glGetInteger(GL_READ_BUFFER) == GL_NONE, "read buffer unchanged");
        glReadBuffer(GL_COLOR_ATTACHMENT0);
        int aux = glGenTextures();
        try {
            glBindTexture(GL_TEXTURE_2D, aux);
            glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, SIZE, SIZE, 0, GL_RGBA, GL_UNSIGNED_BYTE, 0L);
            glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT1, GL_TEXTURE_2D, aux, 0);
            glDrawBuffers(new int[]{GL_COLOR_ATTACHMENT0, GL_COLOR_ATTACHMENT1});
            require(glCheckFramebufferStatus(GL_FRAMEBUFFER) == GL_FRAMEBUFFER_COMPLETE, "valid multi-target scene");
            require(!bloom.capture(scene, SIZE, SIZE, 2, texture), "never overwrite a second render target");
            require(glGetInteger(GL_DRAW_BUFFER1) == GL_COLOR_ATTACHMENT1 && attachment() == texture,
                "fallback leaves attachments intact");
        } finally {
            glDrawBuffer(GL_COLOR_ATTACHMENT0);
            glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT1, GL_TEXTURE_2D, 0, 0);
            glDeleteTextures(aux);
        }
    }

    private static void checkReload(Path post, int scene, int texture) throws Exception {
        String vertex = Files.readString(post.resolve("cursedtech_bloom.vsh"));
        String fragment = Files.readString(post.resolve("cursedtech_bloom.fsh"));
        for (int i = 0; i < 8; i++) {
            int scratch;
            try (var pass = new BloomPass(vertex, fragment)) {
                glBindFramebuffer(GL_FRAMEBUFFER, scene);
                require(pass.capture(scene, SIZE, SIZE, 2, texture), "reload capture");
                scratch = attachment();
                require(scratch != texture && glIsTexture(scratch), "active HDR texture");
                // Abandon an active capture, as when a render or a preset switch interrupts a pass.
            }
            require(attachment() == texture && glIsTexture(texture), "close restores the game's attachment");
            require(!glIsTexture(scratch), "close releases the abandoned HDR texture");
            require(glGetError() == GL_NO_ERROR, "no errors across repeated rebuilds");
        }
    }

    private static void checkScene(BloomPass bloom, int scene) {
        glViewport(0, 0, SIZE, SIZE);
        glClearColor(.10f, .10f, .10f, .52f);
        glClearDepth(.6);
        glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);
        paint(10, 10, 8, 8, 1f, 1f, 1f);

        glViewport(1, 0, SIZE - 1, SIZE);
        require(!bloom.capture(scene, SIZE, SIZE, 2), "a partial viewport is skipped");
        glViewport(0, 0, SIZE, SIZE);
        require(bloom.capture(scene, SIZE, SIZE, 2), "capture main framebuffer");
        paint(45, 45, 6, 6, 1f, .28f, .72f);
        paint(64, 28, 6, 6, 1f, .28f, .72f);
        paint(32, 72, 6, 6, .02f, .02f, .02f);
        glEnable(GL_SCISSOR_TEST);
        glScissor(0, 0, 57, SIZE);
        glEnable(GL_DEPTH_TEST);
        glEnable(GL_BLEND);
        glBlendFuncSeparate(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA, GL_ONE, GL_ZERO);
        glBlendEquationSeparate(GL_FUNC_REVERSE_SUBTRACT, GL_FUNC_ADD);
        glActiveTexture(GL_TEXTURE3);
        glBindFramebuffer(GL_READ_FRAMEBUFFER, 0);
        bloom.composite(.7f, 1f);

        require(glGetInteger(GL_READ_FRAMEBUFFER_BINDING) == 0, "read framebuffer restored independently");
        glBindFramebuffer(GL_READ_FRAMEBUFFER, scene);
        require(pixel(54, 48, 0) > 30, "halo spreads horizontally past effect");
        require(pixel(48, 54, 0) > 30, "halo spreads vertically past effect");
        require(pixel(54, 48, 0) > pixel(54, 48, 1), "halo retains emissive color");
        require(Math.abs(pixel(20, 14, 0) - 26) <= 1, "unchanged white world region produces no halo");
        require(Math.abs(pixel(30, 75, 0) - 26) <= 1, "darkening is excluded from bloom");
        require(Math.abs(pixel(72, 31, 0) - 26) <= 1, "composition respects the original scissor");
        require(Math.abs(pixel(54, 48, 3) - 133) <= 1, "destination alpha preserved");
        require(glIsEnabled(GL_SCISSOR_TEST) && glIsEnabled(GL_DEPTH_TEST), "render switches restored");
        require(glIsEnabled(GL_BLEND) && glGetInteger(GL_BLEND_DST_RGB) == GL_ONE_MINUS_SRC_ALPHA
            && glGetInteger(GL_BLEND_EQUATION_RGB) == GL_FUNC_REVERSE_SUBTRACT, "blend state restored");
        require(glGetInteger(GL_ACTIVE_TEXTURE) == GL_TEXTURE3, "active texture restored");
        require(glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING) == scene, "framebuffer restored");
        var depth = BufferUtils.createFloatBuffer(1);
        glReadPixels(54, 48, 1, 1, GL_DEPTH_COMPONENT, GL_FLOAT, depth);
        require(Math.abs(depth.get(0) - .6f) < .001f, "world depth preserved");
        glDisable(GL_SCISSOR_TEST);

        int red = pixel(54, 48, 0);
        int unpack = glGenBuffers();
        glBindBuffer(GL_PIXEL_UNPACK_BUFFER, unpack);
        try {
            require(bloom.capture(scene, SIZE, SIZE, 4), "capture reallocates for quality change");
            require(glGetInteger(GL_PIXEL_UNPACK_BUFFER_BINDING) == unpack, "unpack buffer restored after resize");
        } finally {
            glDeleteBuffers(unpack);
        }
        bloom.composite(.7f, 1f);
        require(pixel(54, 48, 0) == red, "unchanged second frame adds no glow");
    }

    private static void checkHdr(BloomPass bloom, int scene, int texture) {
        int vertex = glCreateShader(GL_VERTEX_SHADER), fragment = glCreateShader(GL_FRAGMENT_SHADER);
        glShaderSource(vertex, """
            #version 150
            uniform float Z;
            void main() {
                vec2 p = vec2((gl_VertexID << 1) & 2, gl_VertexID & 2);
                gl_Position = vec4(p * 2.0 - 1.0, Z, 1.0);
            }
            """);
        glShaderSource(fragment, """
            #version 150
            out vec4 color;
            void main() { color = vec4(3.2, 0.8, 0.2, 0.0); }
            """);
        glCompileShader(vertex);
        glCompileShader(fragment);
        require(glGetShaderi(vertex, GL_COMPILE_STATUS) == GL_TRUE, glGetShaderInfoLog(vertex));
        require(glGetShaderi(fragment, GL_COMPILE_STATUS) == GL_TRUE, glGetShaderInfoLog(fragment));
        int program = glCreateProgram(), vao = glGenVertexArrays();
        glAttachShader(program, vertex);
        glAttachShader(program, fragment);
        glLinkProgram(program);
        require(glGetProgrami(program, GL_LINK_STATUS) == GL_TRUE, glGetProgramInfoLog(program));
        try {
            glBindFramebuffer(GL_FRAMEBUFFER, scene);
            glViewport(0, 0, SIZE, SIZE);
            glColorMask(true, true, true, true);
            glDisable(GL_SCISSOR_TEST);
            glDisable(GL_BLEND);
            glDisable(GL_DEPTH_TEST);
            clearHdrScene();
            require(bloom.capture(scene, SIZE, SIZE, 2), "SDR comparison capture");
            drawHdrMark(program, vao, 0f, 45, 45);
            bloom.composite(.7f, 1f);
            int sdrHalo = pixel(56, 48, 0);
            clearHdrScene();

            require(bloom.capture(scene, SIZE, SIZE, 2, texture), "HDR capture");
            require(glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING) == scene, "same main framebuffer identity");
            require(attachment() != texture, "float color attachment substituted");
            drawHdrMark(program, vao, .8f, 18, 45);
            require(Math.abs(floatPixel(20, 48) - .1f) < .002f, "world depth occludes HDR geometry");
            drawHdrMark(program, vao, 0f, 45, 45);
            float emissive = floatPixel(48, 48);
            require(emissive > 3.0f, "real additive draw retains energy above 1: " + emissive);
            bloom.composite(.7f, 1f);
            require(attachment() == texture, "original color restored after resolve");
            require(pixel(56, 48, 0) > sdrHalo + 8, "HDR glow retains over-range energy");
            require(pixel(48, 48, 1) < 180 && pixel(48, 48, 0) > 240, "over-range hue survives SDR resolve");
            require(Math.abs(pixel(12, 12, 0) - 255) <= 1, "bright background preserved");
            require(Math.abs(pixel(30, 30, 0) - 26) <= 1, "unchanged background preserved");
            require(Math.abs(pixel(48, 48, 3) - 133) <= 1, "HDR resolve preserves effect alpha");
            var depth = BufferUtils.createFloatBuffer(1);
            glReadPixels(48, 48, 1, 1, GL_DEPTH_COMPONENT, GL_FLOAT, depth);
            require(Math.abs(depth.get(0) - .6f) < .001f, "shared depth unchanged");
            System.out.println("HDR emission=" + emissive + ", halo SDR=" + sdrHalo + ", HDR=" + pixel(56, 48, 0));

            require(bloom.capture(scene, SIZE, SIZE, 2, texture), "HDR repeat capture");
            bloom.composite(.7f, 1f);
            require(attachment() == texture, "repeat resolve restores attachment");
            int before = pixel(30, 30, 0);
            require(bloom.capture(scene, SIZE, SIZE, 2, texture), "HDR abort capture");
            bloom.abort();
            require(attachment() == texture && pixel(30, 30, 0) == before, "abort restores scene");
            require(bloom.capture(scene, SIZE, SIZE, 2, Integer.MAX_VALUE), "unknown attachment uses SDR");
            require(attachment() == texture, "incompatible texture not replaced");
            bloom.composite(.7f, 1f);
            require(glGetError() == GL_NO_ERROR, "HDR GL error-free");
        } finally {
            glUseProgram(0);
            glBindVertexArray(0);
            glDeleteVertexArrays(vao);
            glDeleteProgram(program);
            glDeleteShader(vertex);
            glDeleteShader(fragment);
            glDepthMask(true);
            glDisable(GL_DEPTH_TEST);
            glDisable(GL_BLEND);
        }
    }

    private static void clearHdrScene() {
        glDisable(GL_SCISSOR_TEST);
        glDepthMask(true);
        glClearColor(.1f, .1f, .1f, .52f);
        glClearDepth(.6);
        glClear(GL_COLOR_BUFFER_BIT | GL_DEPTH_BUFFER_BIT);
        paint(10, 10, 8, 8, 1, 1, 1);
    }

    private static void drawHdrMark(int program, int vao, float z, int x, int y) {
        glUseProgram(program);
        glBindVertexArray(vao);
        glUniform1f(glGetUniformLocation(program, "Z"), z);
        glEnable(GL_SCISSOR_TEST);
        glScissor(x, y, 6, 6);
        glEnable(GL_DEPTH_TEST);
        glDepthFunc(GL_LESS);
        glDepthMask(false);
        glEnable(GL_BLEND);
        glBlendEquation(GL_FUNC_ADD);
        glBlendFuncSeparate(GL_ONE, GL_ONE, GL_ZERO, GL_ONE);
        glDrawArrays(GL_TRIANGLES, 0, 3);
        glDisable(GL_SCISSOR_TEST);
    }

    private static int attachment() {
        return glGetFramebufferAttachmentParameteri(GL_DRAW_FRAMEBUFFER, GL_COLOR_ATTACHMENT0,
            GL_FRAMEBUFFER_ATTACHMENT_OBJECT_NAME);
    }

    private static float floatPixel(int x, int y) {
        var pixel = BufferUtils.createFloatBuffer(4);
        glReadPixels(x, y, 1, 1, GL_RGBA, GL_FLOAT, pixel);
        return pixel.get(0);
    }

    private static void paint(int x, int y, int width, int height, float r, float g, float b) {
        glEnable(GL_SCISSOR_TEST);
        glScissor(x, y, width, height);
        glClearColor(r, g, b, .52f);
        glClear(GL_COLOR_BUFFER_BIT);
        glDisable(GL_SCISSOR_TEST);
    }

    private static int pixel(int x, int y, int channel) {
        var pixel = BufferUtils.createByteBuffer(4);
        glReadPixels(x, y, 1, 1, GL_RGBA, GL_UNSIGNED_BYTE, pixel);
        return Byte.toUnsignedInt(pixel.get(channel));
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
