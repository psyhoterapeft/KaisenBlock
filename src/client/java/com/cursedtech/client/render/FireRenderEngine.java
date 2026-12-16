package com.cursedtech.client.render;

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
import net.minecraft.client.render.*;
import net.minecraft.resource.*;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Fuga: animated emissive fire surfaces, elongated trails and a rising impact plume. */
public final class FireRenderEngine {
    private static final String NAME="cursedtech_fire";
    private static final boolean IRIS=FabricLoader.getInstance().isModLoaded("iris");
    private static ShaderProgram shader;
    private static boolean attempted;
    private static volatile boolean reload;
    private FireRenderEngine() {}

    public static void init() {
        ResourceManagerHelper.get(ResourceType.CLIENT_RESOURCES).registerReloadListener(new SimpleSynchronousResourceReloadListener(){
            @Override public Identifier getFabricId(){return CursedTech.id("fire_render_reload");}
            @Override public void reload(ResourceManager manager){reload=true;}
        });
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> close());
    }
    private static void close(){if(shader!=null){shader.close();shader=null;}}
    private static boolean ready(){
        if(!RenderSystem.isOnRenderThread() || IRIS || RenderQuality.current()==RenderQuality.LOW)return false;
        if(reload){reload=false;close();attempted=false;}
        if(!attempted){
            attempted=true;
            try{
                ResourceManager manager=MinecraftClient.getInstance().getResourceManager();
                ResourceFactory own=id->id.getPath().startsWith("shaders/core/"+NAME)
                    ?manager.getResource(CursedTech.id(id.getPath())):manager.getResource(id);
                shader=new ShaderProgram(own,NAME,VertexFormats.POSITION_TEXTURE_COLOR);
                CursedTech.LOGGER.info("Cursed Render Engine: Fuga fire shader loaded");
            }catch(Exception|LinkageError error){
                close();CursedTech.LOGGER.warn("Fuga shader unavailable; using legacy fire effects",error);
            }
        }
        return shader!=null;
    }
    static ShaderProgram program(){
        if(shader!=null){
            var q=shader.getUniform("FireQuality");
            if(q!=null)q.set(RenderQuality.current().ordinal());
        }
        if (shader != null) {
            var emission = shader.getUniform("HdrEmission");
            if (emission != null) emission.set(BloomRenderer.emission());
        }
        return shader;
    }
    private static Vec3d cameraAxis(float x,float y,float z){
        Vector3f v=MinecraftClient.getInstance().gameRenderer.getCamera().getRotation().transform(new Vector3f(x,y,z));
        return new Vec3d(v.x,v.y,v.z);
    }
    private static void vertex(VertexConsumer v,Matrix4f m,Vec3d pt,float u,float w,int color){
        v.vertex(m,(float)pt.x,(float)pt.y,(float)pt.z).texture(u,w).color(color);
    }
    private static void quad(VertexConsumerProvider p,Matrix4f m,Vec3d a,Vec3d b,Vec3d c,Vec3d d,int mode,float alpha){
        int color=ClientUtil.argb(0xFFFFFF,alpha);float u=mode*2f;
        var v=p.getBuffer(CursedRenderLayers.FIRE);
        vertex(v,m,a,u,0,color);vertex(v,m,b,u,1,color);
        vertex(v,m,c,u+1,1,color);vertex(v,m,d,u+1,0,color);
    }
    private static void disc(VertexConsumerProvider p,Matrix4f m,Vec3d center,double radius,int mode,float alpha){
        Vec3d r=cameraAxis(1,0,0).multiply(radius),u=cameraAxis(0,1,0).multiply(radius);
        quad(p,m,center.subtract(r).subtract(u),center.subtract(r).add(u),center.add(r).add(u),center.add(r).subtract(u),mode,alpha);
    }
    private static void ribbon(VertexConsumerProvider p,Matrix4f m,Vec3d start,Vec3d axis,double length,double width,int mode,float alpha){
        // A world-oriented plane facing the viewer as closely as possible.
        Vec3d side=axis.crossProduct(cameraAxis(0,0,1));
        if(side.lengthSquared()<.002)side=FxDraw.perp(axis);
        side=side.normalize().multiply(width);
        Vec3d end=start.add(axis.multiply(length));
        quad(p,m,start.subtract(side),start.add(side),end.add(side),end.subtract(side),mode,alpha);
    }
    public static boolean arrow(VertexConsumerProvider p,Matrix4f m,Vec3d center,Vec3d velocity,double scale,float age,double distance){
        if(!ready()||scale<=0||distance<scale*.22||distance>120+scale)return false;
        Vec3d forward=velocity.normalize();
        if(forward.lengthSquared()<.001)return false;
        Vec3d head=center.add(forward.multiply(scale*1.05)),back=forward.negate();
        ribbon(p,m,head,back,scale*6.0,scale*.93,1,.96f);
        disc(p,m,head,scale*.87,0,.98f);
        // A few real spatial embers give the flame depth instead of a flat sprite.
        var vc=p.getBuffer(RenderLayer.getLightning());
        Vec3d side=FxDraw.perp(back),up=back.crossProduct(side).normalize();
        int count=distance>48?7:RenderQuality.current()==RenderQuality.ULTRA?22:14;
        for(int i=0;i<count;i++){
            double f=(age*.115+i*.61803399)%1,theta=i*2.39996323+age*.12;
            double spread=scale*(.18+.65*f);
            Vec3d at=head.add(back.multiply(scale*(.3+5.4*f))).add(side.multiply(Math.cos(theta)*spread)).add(up.multiply(Math.sin(theta)*spread));
            float a=(float)((1-f)*.78);
            FxDraw.beam(vc,m,at,back,scale*(.18+.36*f),.045,.008,ClientUtil.argb(0xFFE7A0,a),ClientUtil.argb(0xFF4300,0));
        }
        return true;
    }
    public static boolean sphere(VertexConsumerProvider p,Matrix4f m,Vec3d at,double scale,float progress,float alpha,double distance){
        if(!ready()||scale<=0||distance<scale*.32||distance>120+scale)return false;
        boolean blast=scale>2;
        double radius=blast?scale*(.55+1.35*Math.sin(progress*Math.PI*.72)):scale*1.9;
        disc(p,m,at,radius,blast?2:0,alpha);
        return true;
    }
    public static boolean plume(VertexConsumerProvider p,Matrix4f m,Vec3d at,double scale,float age,float progress,float alpha,double distance,int lod){
        if(!ready()||scale<=0||distance<scale*.40||distance>120+scale)return false;
        double height=scale*4.8*Math.min(1,age/7.0)*(1-.18*progress);
        double width=scale*(1.15+.46*progress);
        ribbon(p,m,at,new Vec3d(0,1,0),height,width,3,alpha*.96f);
        var vc=p.getBuffer(RenderLayer.getLightning());
        int count=lod>1?12:RenderQuality.current()==RenderQuality.ULTRA?36:24;
        for(int i=0;i<count;i++){
            double phase=(age*.036+i*.61803399)%1,angle=i*2.39996323;
            double radius=scale*(.35+2.25*phase);
            Vec3d pt=at.add(Math.cos(angle)*radius,scale*(.3+3.3*phase-1.6*phase*phase),Math.sin(angle)*radius);
            Vec3d dir=new Vec3d(Math.cos(angle),.65-phase,Math.sin(angle)).normalize();
            float a=(float)(alpha*Math.sin(Math.PI*phase));
            FxDraw.beam(vc,m,pt,dir,scale*(.12+.34*phase),.045,.009,ClientUtil.argb(0xFFD280,a),ClientUtil.argb(0xFF3D00,0));
        }
        return true;
    }
    public static void shock(VertexConsumerProvider p,Matrix4f m,Vec3d at,double radius,float alpha,double distance){
        if(radius<.1||alpha<=0||distance<radius*.25||!ready())return;
        disc(p,m,at,radius*1.12,4,alpha*.72f);
    }
}
