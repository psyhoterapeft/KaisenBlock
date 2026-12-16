package com.cursedtech.client.render;

import com.cursedtech.CursedTech;
import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.resource.ResourceManager;
import net.minecraft.resource.ResourceType;
import net.minecraft.util.Identifier;
import org.lwjgl.opengl.GL;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** Adds bloom around the mod's effect batch while leaving the base world and HUD alone. */
public final class BloomRenderer {
    private static final boolean IRIS = FabricLoader.getInstance().isModLoaded("iris");
    private static BloomPass pass;
    private static boolean failed;
    private static volatile boolean reload;
    private static RenderQuality previousQuality;
    private static boolean previousFabulous;
    private static boolean reportedCapture, reportedHdr;

    private BloomRenderer() {}

    public static void init() {
        ResourceManagerHelper.get(ResourceType.CLIENT_RESOURCES).registerReloadListener(new SimpleSynchronousResourceReloadListener() {
            @Override
            public Identifier getFabricId() {
                return CursedTech.id("bloom_reload");
            }

            @Override
            public void reload(ResourceManager manager) {
                reload = true;
            }
        });
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> release());
    }

    /** At START, before either timer or capture begins. Also runs when there are no effects to draw. */
    public static void prepareFrame() {
        var quality = RenderQuality.current();
        boolean fabulous = MinecraftClient.isFabulousGraphicsOrBetter();
        if (reload || quality != previousQuality || fabulous != previousFabulous) {
            reload = false;
            release();
            previousQuality = quality;
            previousFabulous = fabulous;
        }
    }

    /** Dispose immediately on disconnect rather than waiting for the next populated world. */
    public static void release() {
        if (!RenderSystem.isOnRenderThread()) {
            RenderSystem.recordRenderCall(BloomRenderer::release);
            return;
        }
        close();
        WorldLightRenderer.reset();
        GpuParticleRenderer.reset();
        RenderBudget.resetFrame();
        RenderDiagnostics.close();
        failed = reportedCapture = reportedHdr = false;
    }

    /** Defer only our own projectile visuals, and only on the quality presets that can use HDR. */
    public static boolean canDeferProjectile() {
        var quality = RenderQuality.current();
        return !failed && !IRIS && RenderSystem.isOnRenderThread() && GL.getCapabilities().OpenGL32
            && !MinecraftClient.isFabulousGraphicsOrBetter()
            && (quality == RenderQuality.HIGH || quality == RenderQuality.ULTRA);
    }

    public static boolean available() {
        return !failed && !IRIS && RenderSystem.isOnRenderThread() && GL.getCapabilities().OpenGL32
            && RenderQuality.bloom()>0 && RenderQuality.current()!=RenderQuality.LOW && !MinecraftClient.isFabulousGraphicsOrBetter();
    }

    public static boolean capture(RenderRegion.Rect footprint) {
        if (!available() || (footprint!=null && footprint.empty())) return false;
        RenderQuality quality = RenderQuality.current();
        MinecraftClient client = MinecraftClient.getInstance();
        try {
            var framebuffer = client.getFramebuffer();
            if (pass == null) {
                ResourceManager resources = client.getResourceManager();
                pass = new BloomPass(readShader(resources, "vsh"), readShader(resources, "fsh"));
            }
            int divisor = quality == RenderQuality.MEDIUM ? 4 : 2;
            int color = quality == RenderQuality.MEDIUM ? 0 : framebuffer.getColorAttachment();
            boolean captured = pass.capture(framebuffer.fbo, framebuffer.viewportWidth, framebuffer.viewportHeight,
                divisor, color, footprint);
            if(captured)RenderDiagnostics.bloom(pass.coveredPixels(),framebuffer.viewportWidth*framebuffer.viewportHeight);
            if (captured && !reportedCapture) {
                reportedCapture = true;
                CursedTech.LOGGER.info("Cursed Render Engine: bloom capture active (quality {})", quality);
            }
            if (captured && pass.hdrActive() && !reportedHdr) {
                reportedHdr = true;
                CursedTech.LOGGER.info("Cursed Render Engine: RGBA16F emission active");
            }
            return captured;
        } catch (IOException | RuntimeException | LinkageError error) {
            fallback(error);
            return false;
        }
    }

    /** Reuses projections of all sources that can write into this render pass. */
    public static final class Footprint {
        private final Matrix4f viewProjection = new Matrix4f(), scratch = new Matrix4f();
        private final float[] geometry = new float[16], particles = new float[16], models = new float[16];
        private final RenderRegion region = new RenderRegion(geometry);
        private double x,y,z,pad;
        private int width,height;

        public void begin(WorldRenderContext ctx, Matrix4f model) {
            Vec3d camera=ctx.camera().getPos();
            x=camera.x;y=camera.y;z=camera.z;
            // Many legacy mesh writers cast world coordinates to float before applying -camera.
            // Cover the rounding error at high world coordinates without changing their positions.
            pad=.05+4.0*Math.max(Math.ulp((float)x),Math.max(Math.ulp((float)y),Math.ulp((float)z)));
            viewProjection.set(RenderSystem.getProjectionMatrix()).mul(RenderSystem.getModelViewMatrix());
            scratch.set(viewProjection).mul(model).get(geometry);
            scratch.set(ctx.projectionMatrix()).mul(ctx.positionMatrix()).get(particles);
            var fb=MinecraftClient.getInstance().getFramebuffer();
            width=fb.viewportWidth;height=fb.viewportHeight;
            region.clear();
        }

        public boolean full() {return region.isFull();}
        public void geometry(double atX,double atY,double atZ,double rx,double ry,double rz) {
            region.add(geometry,atX-x,atY-y,atZ-z,rx+pad,ry+pad,rz+pad);
        }
        public void model(Matrix4f model,double extent) {
            if(region.isFull())return;
            scratch.set(viewProjection).mul(model).get(models);
            region.add(models,0,0,0,extent,extent,extent);
        }
        public void particles(Vec3d at,double scale) {
            // Particle trajectories and camera-facing quads are computed with a different View matrix.
            double ext=7.5*Math.min(8,scale)+.1;
            region.add(particles,at.x-x,at.y-y,at.z-z,ext,ext,ext);
        }
        public RenderRegion.Rect pixels(){return region.pixels(width,height);}
    }

    public static float emission() {
        return pass != null && pass.hdrActive() ? (RenderQuality.current() == RenderQuality.ULTRA ? 1f : .72f) : 0f;
    }

    public static void composite() {
        if (pass == null) return;
        try {
            switch (RenderQuality.current()) {
                case MEDIUM -> pass.composite(RenderQuality.bloom()*.32f, .85f);
                case HIGH -> pass.composite(RenderQuality.bloom()*.48f, 1f);
                case ULTRA -> pass.composite(RenderQuality.bloom()*.58f, 1.32f);
                case LOW -> close();
            }
        } catch (RuntimeException | LinkageError error) {
            fallback(error);
        }
    }

    public static void abort() {
        if (pass != null) pass.abort();
    }

    private static String readShader(ResourceManager manager, String extension) throws IOException {
        try (var input = manager.open(CursedTech.id("shaders/post/cursedtech_bloom." + extension))) {
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static void fallback(Throwable error) {
        failed = true;
        close();
        CursedTech.LOGGER.warn("Bloom unavailable; using the regular effect renderer", error);
    }

    private static void close() {
        if (pass == null) return;
        pass.close();
        pass = null;
    }
}
