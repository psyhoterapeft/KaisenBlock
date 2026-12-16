import java.nio.ByteBuffer;
import java.nio.file.Path;
import org.lwjgl.BufferUtils;

import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL33.*;

public final class SimpleDomainShaderCheck {
    private static final int SIDE = 128;
    private static final int BACKGROUND = 64;
    private static final String PROGRAM = "cursedtech_simple_domain";

    public static void main(String[] args) throws Exception {
        if (!glfwInit()) throw new IllegalStateException("GLFW init failed");
        long window = 0;
        try {
            glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE);
            glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 3);
            glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 3);
            glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE);
            window = glfwCreateWindow(SIDE, SIDE, "Simple Domain shader check", 0, 0);
            if (window == 0) throw new IllegalStateException("Hidden OpenGL context unavailable");
            glfwMakeContextCurrent(window);
            org.lwjgl.opengl.GL.createCapabilities();
            System.out.println("OpenGL: " + glGetString(GL_VERSION) + " / " + glGetString(GL_RENDERER));

            Path root = Path.of(args[0]);
            int vertex = CursedShaderCheck.compile(GL_VERTEX_SHADER, root.resolve(PROGRAM + ".vsh"));
            int fragment = CursedShaderCheck.compile(GL_FRAGMENT_SHADER, root.resolve(PROGRAM + ".fsh"));
            int program = glCreateProgram();
            glAttachShader(program, vertex);
            glAttachShader(program, fragment);
            glLinkProgram(program);
            if (glGetProgrami(program, GL_LINK_STATUS) != GL_TRUE) throw new IllegalStateException(glGetProgramInfoLog(program));
            glUseProgram(program);
            CursedShaderCheck.mat(program, "ModelViewMat");
            CursedShaderCheck.mat(program, "ProjMat");
            glUniform4f(glGetUniformLocation(program, "ColorModulator"), 1, 1, 1, 1);
            glEnable(GL_BLEND);
            glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
            glViewport(0, 0, SIDE, SIDE);
            glClearColor(.25f, .25f, .25f, 1);

            int vao = glGenVertexArrays(), vbo = glGenBuffers();
            glBindVertexArray(vao);
            glBindBuffer(GL_ARRAY_BUFFER, vbo);
            attribute(program, "Position", 3, 0);
            attribute(program, "UV0", 2, 12);
            attribute(program, "Color", 4, 20);
            for (int quality = 1; quality <= 3; quality++) {
                CursedShaderCheck.i(program, "SimpleDomainQuality", quality);
                for (float age : new float[]{.06f, .5f, .95f}) {
                    ByteBuffer idle = render(age, 1f, .25f, 1f);
                    check(blue(idle, 63) > BACKGROUND + 32, "the equatorial boundary should be visible");
                    check(blue(idle, 80) < BACKGROUND + 18, "the shell should stay transparent away from the rim");
                    ByteBuffer brightRim = render(age, 1f, .95f, 1f);
                    check(blue(brightRim, 80) > blue(idle, 80) + 15, "grazing angle should brighten the rim");
                    ByteBuffer lower = render(age, .25f, .25f, 1f);
                    ByteBuffer upper = render(age, .65f, .25f, 1f);
                    int lowerRow = rippleRow(.25f), upperRow = rippleRow(.65f);
                    check(blue(lower, lowerRow) > blue(upper, lowerRow) + 28, "ripple should start near the equator");
                    check(blue(upper, upperRow) > blue(lower, upperRow) + 15, "ripple should move toward the pole");
                    ByteBuffer faded = render(age, 1f, .25f, .15f);
                    check(blue(faded, 63) > BACKGROUND && blue(faded, 63) < blue(idle, 63) - 20, "fade should preserve transparency");
                    ByteBuffer hidden = render(age, .25f, .95f, 0f);
                    check(blue(hidden, lowerRow) == BACKGROUND && blue(hidden, 63) == BACKGROUND, "zero visibility should leave the background unchanged");
                    System.out.println("PASS quality=" + quality + " age=" + age);
                }
            }
            glDeleteBuffers(vbo);
            glDeleteVertexArrays(vao);
            glDeleteProgram(program);
            glDeleteShader(vertex);
            glDeleteShader(fragment);
        } finally {
            if (window != 0) glfwDestroyWindow(window);
            glfwTerminate();
        }
    }

    private static void attribute(int program, String name, int components, long offset) {
        int location = glGetAttribLocation(program, name);
        check(location >= 0, "missing vertex attribute " + name);
        glEnableVertexAttribArray(location);
        glVertexAttribPointer(location, components, GL_FLOAT, false, 36, offset);
    }

    private static ByteBuffer render(float age, float ripple, float rim, float visibility) {
        glBufferData(GL_ARRAY_BUFFER, new float[]{
            -1, -1, 0, 0, 0, age, ripple, rim, visibility,
             1, -1, 0, 1, 0, age, ripple, rim, visibility,
             1,  1, 0, 1, 1, age, ripple, rim, visibility,
            -1,  1, 0, 0, 1, age, ripple, rim, visibility
        }, GL_STREAM_DRAW);
        glClear(GL_COLOR_BUFFER_BIT);
        glDrawArrays(GL_TRIANGLE_FAN, 0, 4);
        ByteBuffer pixels = BufferUtils.createByteBuffer(SIDE * SIDE * 4);
        glReadPixels(0, 0, SIDE, SIDE, GL_RGBA, GL_UNSIGNED_BYTE, pixels);
        int error = glGetError();
        check(error == GL_NO_ERROR, "unexpected OpenGL error " + error);
        return pixels;
    }

    private static int rippleRow(float phase) {
        double latitude = Math.asin(.06 + .88 * phase) / Math.PI;
        return (int) ((.5 + latitude) * SIDE);
    }

    private static int blue(ByteBuffer pixels, int row) {
        int sum = 0;
        for (int column = 0; column < SIDE; column++) {
            sum += pixels.get((row * SIDE + column) * 4 + 2) & 255;
        }
        return sum / SIDE;
    }

    private static void check(boolean pass, String detail) {
        if (!pass) throw new IllegalStateException(detail);
    }
}
