package com.cursedtech.client.fx;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL33.*;

/** Inspect the packaged mesh through its production decoder and test every vertex against the caster and barrier. */
public final class ShrineModelCheck {
    private static final int WIDTH = 1600, HEIGHT = 1200;

    private static void clearance(ShrineGeometry.Model model) {
        float nearest = Float.MAX_VALUE, farthest = 0;
        for (int yaw : new int[]{0,45,90,135,180,225,270,315,-73,395}) {
            var forward = new Vector3f((float)-Math.sin(Math.toRadians(yaw)),0,(float)Math.cos(Math.toRadians(yaw)));
            for (float reveal : new float[]{0,.33f,1}) {
                Matrix4f pose = ShrinePose.pavilion(new Matrix4f(),yaw,reveal);
                var facing = pose.transformDirection(new Vector3f(0,0,1)).normalize();
                if (facing.dot(forward) < .99999f) throw new AssertionError("Entrance facing at " + yaw);
                for (var part : new ShrineGeometry.Part[]{model.pavilion(),model.mandible()}) {
                    for (float pulse : new float[]{0,1}) {
                        Matrix4f matrix = part == model.pavilion() ? pose : ShrinePose.mandible(pose,pulse);
                        float[] p = part.position();
                        Vector3f at = new Vector3f();
                        for (int i=0;i<p.length;i+=3) {
                            matrix.transformPosition(at.set(p[i],p[i+1],p[i+2]));
                            nearest = Math.min(nearest,-at.dot(forward));
                            farthest = Math.max(farthest,at.length());
                        }
                    }
                }
            }
        }
        if (!(nearest >= 4 && farthest < 28)) throw new AssertionError("Model bounds " + nearest + " / " + farthest);
        System.out.printf("All vertices behind caster by >= %.2f blocks, inside radius <= %.2f blocks%n",nearest,farthest);
    }

    private static int shader(int type, String source) {
        int id=glCreateShader(type);
        glShaderSource(id,source);
        glCompileShader(id);
        if(glGetShaderi(id,GL_COMPILE_STATUS)==0) throw new AssertionError(glGetShaderInfoLog(id));
        return id;
    }

    private static int upload(ShrineGeometry.Part part) {
        var vertices=BufferUtils.createByteBuffer(part.triangles().length*24);
        for(int ix: part.triangles()) {
            for(int i=0;i<3;i++) vertices.putFloat(part.position()[ix*3+i]);
            int c=part.color()[ix];
            vertices.put((byte)(c>>16)).put((byte)(c>>8)).put((byte)c).put((byte)255);
            vertices.putFloat(part.uv()[ix*2]).putFloat(part.uv()[ix*2+1]);
        }
        vertices.flip();
        int vbo=glGenBuffers();
        glBindBuffer(GL_ARRAY_BUFFER,vbo);
        glBufferData(GL_ARRAY_BUFFER,vertices,GL_STATIC_DRAW);
        return vbo;
    }

    private static void drawVbo(int vbo, int vertexCount, Matrix4f transform, int uniform) {
        glBindBuffer(GL_ARRAY_BUFFER,vbo);
        glVertexAttribPointer(0,3,GL_FLOAT,false,24,0);
        glVertexAttribPointer(1,4,GL_UNSIGNED_BYTE,true,24,12);
        glVertexAttribPointer(2,2,GL_FLOAT,false,24,16);
        glUniformMatrix4fv(uniform,false,transform.get(new float[16]));
        glDrawArrays(GL_TRIANGLES,0,vertexCount);
    }

    private static void draw(ShrineGeometry.Part part, Matrix4f transform,int uniform) {
        int vbo=upload(part);
        drawVbo(vbo,part.triangles().length,transform,uniform);
        glDeleteBuffers(vbo);
    }

    /** Model pass only. Match the production two static buffers and animated mandible. */
    private static void profile(ShrineGeometry.Model model,int uniform,int color,int depth) {
        int width=1920,height=1080;
        glBindRenderbuffer(GL_RENDERBUFFER,color);
        glRenderbufferStorage(GL_RENDERBUFFER,GL_RGBA8,width,height);
        glBindRenderbuffer(GL_RENDERBUFFER,depth);
        glRenderbufferStorage(GL_RENDERBUFFER,GL_DEPTH_COMPONENT24,width,height);
        if(glCheckFramebufferStatus(GL_FRAMEBUFFER)!=GL_FRAMEBUFFER_COMPLETE) throw new AssertionError("Profile FBO");
        glViewport(0,0,width,height);
        int pavilion=upload(model.pavilion()),jaw=upload(model.mandible()),q=glGenQueries();
        int pv=model.pavilion().triangles().length,jv=model.mandible().triangles().length;
        System.out.printf("Shrine 1080p FOV 70, two static VBOs: %,d faces, %,d bytes%n",(pv+jv)/3,(pv+jv)*24);
        try {
            for(float distance:new float[]{13,48,90}) {
                Matrix4f scene=new Matrix4f().perspective((float)Math.toRadians(70),(float)width/height,.05f,256)
                    .lookAt(0,3.8f,distance,0,3.8f,0,0,1,0).scale(1.28f);
                double[] times=new double[41];
                for(int i=-15;i<times.length;i++) {
                    var pulse=ShrinePose.mandible(scene,(float)(.5+.5*Math.sin(i*.25)));
                    glClear(GL_COLOR_BUFFER_BIT|GL_DEPTH_BUFFER_BIT);
                    glBeginQuery(GL_TIME_ELAPSED,q);
                    drawVbo(pavilion,pv,scene,uniform);
                    drawVbo(jaw,jv,pulse,uniform);
                    glEndQuery(GL_TIME_ELAPSED);
                    // Synchronous results only in this offline harness, never in the game client.
                    long ns=glGetQueryObjectui64(q,GL_QUERY_RESULT);
                    if(i>=0)times[i]=ns/1e6;
                }
                java.util.Arrays.sort(times);
                System.out.printf(java.util.Locale.ROOT,
                    "%.0f blocks: GL_TIME_ELAPSED p50 %.4f, p95 %.4f, p99 %.4f ms (41 samples)%n",
                    distance,times[20],times[38],times[40]);
                if(glGetError()!=GL_NO_ERROR)throw new AssertionError("Shrine GPU timer error");
            }
        }finally{glDeleteBuffers(pavilion);glDeleteBuffers(jaw);glDeleteQueries(q);}
    }

    private static void render(Path file,ShrineGeometry.Model model,Vector3f eye,Vector3f target,float fov,int uniform) throws Exception {
        Matrix4f camera=new Matrix4f().perspective((float)Math.toRadians(fov),(float)WIDTH/HEIGHT,.1f,100)
            .lookAt(eye,target,new Vector3f(0,1,0));
        glClearColor(.088f,.057f,.084f,1);
        glClear(GL_COLOR_BUFFER_BIT|GL_DEPTH_BUFFER_BIT);
        draw(model.pavilion(),camera,uniform);
        draw(model.mandible(),ShrinePose.mandible(camera,.35f),uniform);
        ByteBuffer pixels=BufferUtils.createByteBuffer(WIDTH*HEIGHT*4);
        glReadPixels(0,0,WIDTH,HEIGHT,GL_RGBA,GL_UNSIGNED_BYTE,pixels);
        var raw=new BufferedImage(WIDTH,HEIGHT,BufferedImage.TYPE_INT_RGB);
        int painted=0,background=pixels.getInt(0);
        for(int y=0;y<HEIGHT;y++) for(int x=0;x<WIDTH;x++) {
            int i=(y*WIDTH+x)*4;
            if(pixels.getInt(i)!=background) painted++;
            raw.setRGB(x,HEIGHT-y-1,(pixels.get(i)&255)<<16|(pixels.get(i+1)&255)<<8|(pixels.get(i+2)&255));
        }
        if(glGetError()!=GL_NO_ERROR || painted<WIDTH*HEIGHT*.12) throw new AssertionError("Empty or failed view " + file);
        var out=new BufferedImage(WIDTH*3/4,HEIGHT*3/4,BufferedImage.TYPE_INT_RGB);
        var g=out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.drawImage(raw,0,0,out.getWidth(),out.getHeight(),null);
        g.dispose();
        ImageIO.write(out,"png",file.toFile());
    }

    public static void main(String[] args) throws Exception {
        var model=ShrineGeometry.read(Files.readAllBytes(Path.of(args[0])));
        Path out=Files.createDirectories(Path.of(args[1]));
        clearance(model);
        if(!glfwInit()) throw new AssertionError("GLFW");
        try {
            glfwWindowHint(GLFW_VISIBLE,GLFW_FALSE);
            glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR,3);
            glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR,3);
            glfwWindowHint(GLFW_OPENGL_PROFILE,GLFW_OPENGL_CORE_PROFILE);
            glfwWindowHint(GLFW_SAMPLES,4);
            long window=glfwCreateWindow(WIDTH,HEIGHT,"Shrine mesh check",0,0);
            if(window==0) throw new AssertionError("OpenGL");
            glfwMakeContextCurrent(window);
            GL.createCapabilities();
            System.out.println(glGetString(GL_RENDERER));
            int program=glCreateProgram();
            glAttachShader(program,shader(GL_VERTEX_SHADER,"#version 330 core\nlayout(location=0) in vec3 pos; layout(location=1) in vec4 col; layout(location=2) in vec2 uv; uniform mat4 m; out vec4 color; out vec2 tex; void main(){gl_Position=m*vec4(pos,1);color=col;tex=uv;}"));
            glAttachShader(program,shader(GL_FRAGMENT_SHADER,"#version 330 core\nin vec4 color; in vec2 tex; uniform sampler2D atlas; out vec4 pixel; void main(){pixel=color*texture(atlas,tex);}"));
            glLinkProgram(program);
            if(glGetProgrami(program,GL_LINK_STATUS)==0) throw new AssertionError(glGetProgramInfoLog(program));
            glUseProgram(program);
            glBindVertexArray(glGenVertexArrays());
            glEnableVertexAttribArray(0);
            glEnableVertexAttribArray(1);
            glEnableVertexAttribArray(2);
            Path atlas=Path.of(args[0]).resolveSibling("../../textures/effect/shrine_surfaces.png").normalize();
            var image=ImageIO.read(atlas.toFile());
            ByteBuffer pixels=BufferUtils.createByteBuffer(image.getWidth()*image.getHeight()*4);
            for(int y=0;y<image.getHeight();y++) for(int x=0;x<image.getWidth();x++) {
                int rgb=image.getRGB(x,y);
                pixels.put((byte)(rgb>>16)).put((byte)(rgb>>8)).put((byte)rgb).put((byte)255);
            }
            pixels.flip();
            glBindTexture(GL_TEXTURE_2D,glGenTextures());
            glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA8,image.getWidth(),image.getHeight(),0,GL_RGBA,GL_UNSIGNED_BYTE,pixels);
            glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR);
            glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_LINEAR);
            glEnable(GL_DEPTH_TEST);
            // Explicit offscreen storage also works on desktops smaller than the preview.
            int framebuffer=glGenFramebuffers();
            glBindFramebuffer(GL_FRAMEBUFFER,framebuffer);
            int color=glGenRenderbuffers();
            glBindRenderbuffer(GL_RENDERBUFFER,color);
            glRenderbufferStorage(GL_RENDERBUFFER,GL_RGBA8,WIDTH,HEIGHT);
            glFramebufferRenderbuffer(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_RENDERBUFFER,color);
            int depth=glGenRenderbuffers();
            glBindRenderbuffer(GL_RENDERBUFFER,depth);
            glRenderbufferStorage(GL_RENDERBUFFER,GL_DEPTH_COMPONENT24,WIDTH,HEIGHT);
            glFramebufferRenderbuffer(GL_FRAMEBUFFER,GL_DEPTH_ATTACHMENT,GL_RENDERBUFFER,depth);
            if(glCheckFramebufferStatus(GL_FRAMEBUFFER)!=GL_FRAMEBUFFER_COMPLETE) throw new AssertionError("Preview framebuffer");
            glViewport(0,0,WIDTH,HEIGHT);
            var target=new Vector3f(0,4.1f,0);
            int uniform=glGetUniformLocation(program,"m");
            render(out.resolve("shrine-front.png"),model,new Vector3f(0,3.1f,21),target,36,uniform);
            render(out.resolve("shrine-three-quarter.png"),model,new Vector3f(11,8,20),target,34,uniform);
            render(out.resolve("shrine-rear.png"),model,new Vector3f(-12,6,-18),target,34,uniform);
            if(java.util.Arrays.asList(args).contains("--profile"))profile(model,uniform,color,depth);
            glfwDestroyWindow(window);
        } finally { glfwTerminate(); }
    }
}
