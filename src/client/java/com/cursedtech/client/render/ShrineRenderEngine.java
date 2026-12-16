package com.cursedtech.client.render;

import com.cursedtech.CursedTech;
import com.cursedtech.client.ClientUtil;
import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.resource.ResourceFactory;
import net.minecraft.resource.ResourceManager;
import net.minecraft.resource.ResourceType;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

/** Crimson storm backdrop and sparse depth-tested fog wisps for the Shrine. */
public final class ShrineRenderEngine {
    private static final String NAME="cursedtech_shrine";
    private static final boolean IRIS=FabricLoader.getInstance().isModLoaded("iris");
    private static final int LAT=24, LON=48;
    private static final Vec3d[][] UNIT=makeSphere();
    private static ShaderProgram shader;
    private static boolean attempted;
    private static volatile boolean reload;
    private static Vec3d skyCenter=Vec3d.ZERO;
    private static float wave;
    private static float sceneAge;
    private static float seed;
    private ShrineRenderEngine() {}

    public static void init() {
        ResourceManagerHelper.get(ResourceType.CLIENT_RESOURCES).registerReloadListener(new SimpleSynchronousResourceReloadListener() {
            @Override public Identifier getFabricId() { return CursedTech.id("shrine_render_reload"); }
            @Override public void reload(ResourceManager manager) { reload=true; }
        });
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> close());
    }
    private static void close() {
        if (shader!=null) { shader.close(); shader=null; }
    }
    private static boolean ready() {
        if (!RenderSystem.isOnRenderThread() || IRIS || RenderQuality.current()==RenderQuality.LOW) return false;
        if (reload) { reload=false; close(); attempted=false; }
        if (!attempted) {
            attempted=true;
            try {
                ResourceManager manager=MinecraftClient.getInstance().getResourceManager();
                ResourceFactory own=id -> id.getPath().startsWith("shaders/core/"+NAME)
                    ? manager.getResource(CursedTech.id(id.getPath())) : manager.getResource(id);
                shader=new ShaderProgram(own,NAME,VertexFormats.POSITION_TEXTURE_COLOR);
                CursedTech.LOGGER.info("Cursed Render Engine: Malevolent Shrine shader loaded");
            } catch (Exception | LinkageError error) {
                close();
                CursedTech.LOGGER.warn("Malevolent Shrine shader unavailable; using original interior",error);
            }
        }
        return shader!=null;
    }
    static ShaderProgram program() {
        if (shader!=null) {
            var c=shader.getUniform("ShrineCenter");
            if(c!=null)c.set((float)skyCenter.x,(float)skyCenter.y,(float)skyCenter.z);
            var pulse=shader.getUniform("ShrineWave");
            if(pulse!=null)pulse.set(wave);
            var age=shader.getUniform("ShrineAge");
            if(age!=null)age.set(sceneAge);
            var q=shader.getUniform("ShrineQuality");
            if(q!=null)q.set(RenderQuality.current().ordinal());
            var s=shader.getUniform("ShrineSeed");
            if(s!=null)s.set(seed);
        }
        return shader;
    }
    private static Vec3d[][] makeSphere() {
        Vec3d[][] result=new Vec3d[LAT+1][LON+1];
        for(int i=0;i<=LAT;i++){
            double a=-Math.PI/2+Math.PI*i/LAT;
            for(int j=0;j<=LON;j++){
                double b=2*Math.PI*j/LON;
                result[i][j]=new Vec3d(Math.cos(a)*Math.cos(b),Math.sin(a),Math.cos(a)*Math.sin(b));
            }
        }
        return result;
    }

    /** Coordinates are camera-relative, just like DomainScenes.shell. Draw behind living entities. */
    public static boolean sky(VertexConsumerProvider.Immediate buffers, Matrix4f matrix, Vec3d center,
                              double radius, float presence, long domainSeed, float age, float pulse) {
        double r=radius*.982;
        if(presence<.015f || r<=0 || center.lengthSquared()>=r*r || !ready()) return false;
        skyCenter=center.multiply(1/r);
        wave=pulse;
        sceneAge=age;
        seed=(float)((domainSeed>>>12)&4095L)*.013f;
        int color=ClientUtil.argb(0xFFFFFF,presence);
        var v=buffers.getBuffer(CursedRenderLayers.SHRINE);
        for(int i=0;i<LAT;i++)for(int j=0;j<LON;j++){
            emit(v,matrix,center,r,i,j,color);
            emit(v,matrix,center,r,i,j+1,color);
            emit(v,matrix,center,r,i+1,j+1,color);
            emit(v,matrix,center,r,i+1,j,color);
        }
        buffers.draw(CursedRenderLayers.SHRINE);
        return true;
    }
    private static void emit(VertexConsumer v,Matrix4f m,Vec3d c,double r,int i,int j,int color) {
        Vec3d pt=UNIT[i][j];
        v.vertex(m,(float)(c.x+r*pt.x),(float)(c.y+r*pt.y),(float)(c.z+r*pt.z))
            .texture(j/(float)LON,i/(float)LAT).color(color);
    }

    /** Floating, separate fog patches, never a horizontal floor or full-screen overlay. */
    public static void mist(VertexConsumerProvider.Immediate buffers,Matrix4f matrix,Vec3d center,
                            double radius,float presence,long domainSeed,float age){
        if(!ready()||presence<.015f)return;
        var rng=new java.util.Random(domainSeed^0x49AB735L);
        var v=buffers.getBuffer(CursedRenderLayers.SHRINE);
        int count=RenderBudget.decoration(
            RenderQuality.current()==RenderQuality.ULTRA?13:RenderQuality.current()==RenderQuality.HIGH?9:5,1);
        for(int i=0;i<count;i++){
            double angle=rng.nextDouble()*Math.PI*2+age*.003*(i%2==0?1:-1);
            double distance=radius*(.29+.35*rng.nextDouble());
            double y=radius*(-.22+.48*rng.nextDouble())+Math.sin(age*.025+i)*.7;
            Vec3d pt=center.add(Math.cos(angle)*distance,y,Math.sin(angle)*distance);
            if(pt.lengthSquared()<9)continue;
            Vec3d side=new Vec3d(-pt.z,0,pt.x).normalize();
            if(side.lengthSquared()<.01)side=new Vec3d(1,0,0);
            Vec3d r=side.multiply(radius*(.13+.075*rng.nextDouble())),u=new Vec3d(0,radius*.067,0);
            int color=ClientUtil.argb(0xFFFFFF,presence*.27f);
            vertex(v,matrix,pt.subtract(r).subtract(u),2,0,color);
            vertex(v,matrix,pt.subtract(r).add(u),2,1,color);
            vertex(v,matrix,pt.add(r).add(u),3,1,color);
            vertex(v,matrix,pt.add(r).subtract(u),3,0,color);
        }
        buffers.draw(CursedRenderLayers.SHRINE);
    }
    private static void vertex(VertexConsumer v,Matrix4f m,Vec3d pt,float u,float w,int color){
        v.vertex(m,(float)pt.x,(float)pt.y,(float)pt.z).texture(u,w).color(color);
    }
}
