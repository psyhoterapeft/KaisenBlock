package com.cursedtech.client.render;

import com.cursedtech.vfx.EffectProfile;

import com.cursedtech.CursedTech;
import com.cursedtech.client.ClientUtil;
import com.cursedtech.client.fx.FxDraw;
import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.resource.ResourceFactory;
import net.minecraft.resource.ResourceManager;
import net.minecraft.resource.ResourceType;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Client-only procedural GPU effects. Shader creation is lazy and failure leaves the old VFX intact. */
public final class CursedRenderEngine {
    private static final String NAME = "cursedtech_purple";
    // Each profile occupies a disjoint UV range, so all effects can share one batched shader.
    private static float mode(EffectProfile profile, boolean shock) {
        if (profile == EffectProfile.BLUE) return shock ? 6f : 4f;
        if (profile == EffectProfile.RED) return shock ? 10f : 8f;
        return shock ? 2f : 0f;
    }
    private static final boolean IRIS = FabricLoader.getInstance().isModLoaded("iris");
    private static ShaderProgram shader;
    private static boolean attempted;
    private static volatile boolean reload;
    private CursedRenderEngine() {}

    public static void init() {
        RenderQuality.load();
        VoidRenderEngine.init();
        FireRenderEngine.init();
        SlashRenderEngine.init();
        ShrineRenderEngine.init();
        com.cursedtech.client.fx.MalevolentShrineModel.init();
        AwakenRenderEngine.init();
        ShadowRenderEngine.init();
        ImpactRenderEngine.init();
        BondRenderEngine.init();
        SimpleDomainRenderEngine.init();
        ResourceManagerHelper.get(ResourceType.CLIENT_RESOURCES).registerReloadListener(new SimpleSynchronousResourceReloadListener() {
            @Override public Identifier getFabricId() { return CursedTech.id("render_reload"); }
            @Override public void reload(ResourceManager manager) { reload = true; }
        });
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> close());
    }

    private static void close() {
        if (shader != null) { shader.close(); shader = null; }
    }

    private static boolean ready() {
        if (!RenderSystem.isOnRenderThread() || IRIS || RenderQuality.current() == RenderQuality.LOW) return false;
        if (reload) { reload = false; close(); attempted = false; }
        if (!attempted) {
            attempted = true;
            try {
                ResourceManager manager = MinecraftClient.getInstance().getResourceManager();
                // Use the public ShaderProgram API. Redirect only our uniquely named shader resources.
                ResourceFactory own = id -> id.getPath().startsWith("shaders/core/" + NAME)
                    ? manager.getResource(CursedTech.id(id.getPath())) : manager.getResource(id);
                shader = new ShaderProgram(own, NAME, VertexFormats.POSITION_TEXTURE_COLOR);
                CursedTech.LOGGER.info("Cursed Render Engine: procedural purple shader loaded");
            } catch (Exception | LinkageError error) {
                close();
                CursedTech.LOGGER.warn("Cursed Render Engine: shader unavailable, legacy effects selected", error);
            }
        }
        return shader != null;
    }

    static ShaderProgram program() {
        if (shader != null) {
            var quality = shader.getUniform("CursedSamples");
            if (quality != null) quality.set(RenderQuality.current().samples);
        }
        if (shader != null) {
            var emission = shader.getUniform("HdrEmission");
            if (emission != null) emission.set(BloomRenderer.emission());
        }
        return shader;
    }

    /** Sphere with GPU procedural plasma and integrated soft halo; one camera-facing quad. */
    public static boolean orb(VertexConsumerProvider buffers, Matrix4f matrix, Vec3d center, EffectProfile profile,
                              double radius, int color, float alpha, double cameraDistance) {
        if (radius <= 0 || cameraDistance < radius * .55 || cameraDistance > 100 + radius || !ready()) return false;
        double envelope = profile == EffectProfile.BLUE ? 1.8 : profile == EffectProfile.RED ? 1.65 : 2.15;
        billboard(buffers, matrix, center, profile, radius * envelope, color, alpha, false);
        return true;
    }

    /** Procedural shell/shockwave, distinct from the existing ground ring. */
    public static boolean shock(VertexConsumerProvider buffers, Matrix4f matrix, Vec3d center, EffectProfile profile,
                                double radius, int color, float alpha, double cameraDistance) {
        if (radius <= .05 || cameraDistance < radius * .35 || cameraDistance > 100 + radius || !ready()) return false;
        billboard(buffers, matrix, center, profile, radius * 1.15, color, alpha, true);
        return true;
    }

    private static void billboard(VertexConsumerProvider buffers, Matrix4f matrix, Vec3d center, EffectProfile profile,
                                  double radius, int rgb, float alpha, boolean shock) {
        var rotation = MinecraftClient.getInstance().gameRenderer.getCamera().getRotation();
        Vector3f right = rotation.transform(new Vector3f((float)radius,0,0));
        Vector3f up = rotation.transform(new Vector3f(0,(float)radius,0));
        Vec3d r = new Vec3d(right.x,right.y,right.z), u = new Vec3d(up.x,up.y,up.z);
        int color = ClientUtil.argb(rgb, Math.max(0, Math.min(1, alpha)));
        var v = buffers.getBuffer(CursedRenderLayers.PLASMA);
        float offset = mode(profile, shock);
        vertex(v,matrix,center.subtract(r).subtract(u),offset,1,color);
        vertex(v,matrix,center.add(r).subtract(u),offset+1,1,color);
        vertex(v,matrix,center.add(r).add(u),offset+1,0,color);
        vertex(v,matrix,center.subtract(r).add(u),offset,0,color);
    }

    private static void vertex(net.minecraft.client.render.VertexConsumer v, Matrix4f m, Vec3d at, float u, float w, int rgba) {
        v.vertex(m,(float)at.x,(float)at.y,(float)at.z).texture(u,w).color(rgba);
    }

    /** Three-dimensional helical energy ribbons and filaments; counts scale with quality and distance. */
    public static void purpleTrail(VertexConsumerProvider buffers, Matrix4f matrix, Vec3d velocity,
                                   double radius, float age, double distance) {
        var vc = buffers.getBuffer(RenderLayer.getLightning());
        var axis = velocity.normalize().negate();
        if (axis.lengthSquared() < .001) return;
        var side = FxDraw.perp(axis);
        var up = axis.crossProduct(side).normalize();
        int count = Math.max(1, RenderQuality.current().ribbons - (distance > 48 ? 1 : 0));
        int segments = distance > 48 ? 8 : RenderQuality.current() == RenderQuality.ULTRA ? 20 : 12;
        double length = radius * 6.4;
        for (int ribbon = 0; ribbon < count; ribbon++) {
            Vec3d prev = Vec3d.ZERO;
            int color = ribbon % 2 == 0 ? 0x725AFF : 0xF348C3;
            for (int i=1;i<=segments;i++) {
                double f = i/(double)segments;
                double theta = age*.24*(ribbon%2==0?1:-1) + ribbon*2*Math.PI/count + f*8;
                double w = radius * (.15+.9*Math.sin(Math.PI*f))*(1-f);
                Vec3d point=axis.multiply(length*f).add(side.multiply(Math.cos(theta)*w)).add(up.multiply(Math.sin(theta)*w));
                Vec3d delta=point.subtract(prev);
                float alpha=(float)(.65*(1-f));
                FxDraw.beam(vc,matrix,prev,delta,delta.length(),radius*.065*(1-f)+.015,radius*.035*(1-f)+.01,
                    ClientUtil.argb(color,alpha),ClientUtil.argb(0xE9BCFF,alpha*.8f));
                prev=point;
            }
        }
        FxDraw.beam(vc,matrix,Vec3d.ZERO,axis,length*.9,radius*.45,.04,
            ClientUtil.argb(0xAE49FF,.42f),ClientUtil.argb(0x7642FF,0));
        for (int i=0;i<count;i++) {
            Vec3d normal = side.multiply(Math.cos(age*.14+i*2.1)).add(up.multiply(Math.sin(age*.14+i*2.1))).add(axis.multiply(.25)).normalize();
            FxDraw.slash(vc,matrix,Vec3d.ZERO,normal,radius*1.35,radius*.18,age*.24+i*2.1,1,
                ClientUtil.argb(0x763BFF,0),ClientUtil.argb(0xF2CBFF,.75f));
        }
    }

    /** Inward-flowing, sparse 3D streamers. No changes to the pull radius or gameplay. */
    public static boolean blueVortex(VertexConsumerProvider buffers, Matrix4f matrix, Vec3d center,
                                     double radius, float age, float alpha, int lod) {
        if (radius <= 0 || !ready()) return false;
        int arms = RenderQuality.current() == RenderQuality.ULTRA && lod == 1 ? 3 : 2;
        int segments = lod > 1 ? 8 : 13;
        var vc = buffers.getBuffer(RenderLayer.getLightning());
        for (int arm=0;arm<arms;arm++) {
            double phase = arm*2*Math.PI/arms;
            Vec3d prev = null;
            for (int i=0;i<=segments;i++) {
                double f = i/(double)segments;
                double r = radius*(.10+.82*(1-f)*(1-f));
                double a = phase + f*4.4 - age*.105;
                Vec3d point=center.add(Math.cos(a)*r, Math.sin(a*.8+phase)*r*.23, Math.sin(a)*r);
                if (prev != null) {
                    double pulse = .38+.62*Math.pow(.5+.5*Math.cos(f*17-age*.48+phase),3);
                    float strength = (float)(alpha*pulse*(.12+.32*f));
                    Vec3d d=point.subtract(prev);
                    double w=.025+.043*f;
                    FxDraw.beam(vc,matrix,prev,d,d.length(),w,w,
                        ClientUtil.argb(0x2479E3,strength*.7f),ClientUtil.argb(0xA1DFFF,strength));
                }
                prev=point;
            }
        }
        return true;
    }

    /** Short, straight repulsive wake with a restrained pair of hot streaks. */
    public static void redTrail(VertexConsumerProvider buffers, Matrix4f matrix, Vec3d velocity,
                                double radius, float age, double distance) {
        var axis=velocity.normalize().negate();
        if (axis.lengthSquared() < .001) return;
        var vc=buffers.getBuffer(RenderLayer.getLightning());
        double length=radius*3.1;
        FxDraw.beam(vc,matrix,Vec3d.ZERO,axis,length,radius*.32,.015,
            ClientUtil.argb(0xF32C40,.48f),ClientUtil.argb(0xF32C40,0));
        FxDraw.beam(vc,matrix,Vec3d.ZERO,axis,length*.78,radius*.085,.008,
            ClientUtil.argb(0xFFC4B5,.72f),ClientUtil.argb(0xFF3344,0));
        if (distance > 48 || RenderQuality.current() == RenderQuality.MEDIUM) return;
        Vec3d side=FxDraw.perp(axis), up=axis.crossProduct(side).normalize();
        for (int i=0;i<2;i++) {
            double a=age*.22+i*Math.PI;
            Vec3d offset=side.multiply(Math.cos(a)*radius*.56).add(up.multiply(Math.sin(a)*radius*.56));
            Vec3d start=offset.add(axis.multiply(radius*.35));
            Vec3d end=offset.multiply(.28).add(axis.multiply(length*.86));
            Vec3d d=end.subtract(start);
            FxDraw.beam(vc,matrix,start,d,d.length(),radius*.046,.009,
                ClientUtil.argb(0xFF5260,.45f),ClientUtil.argb(0xFF5260,0));
        }
    }

    public static boolean usingLegacy() { return IRIS || RenderQuality.current() == RenderQuality.LOW || (attempted && shader == null); }
}
