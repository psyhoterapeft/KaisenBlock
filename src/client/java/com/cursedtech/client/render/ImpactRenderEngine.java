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

/** Contact flashes and directional physical attack wakes; no gameplay changes. */
public final class ImpactRenderEngine {
    private static final String NAME="cursedtech_impact";
    private static final boolean IRIS=FabricLoader.getInstance().isModLoaded("iris");
    private static ShaderProgram shader;
    private static boolean attempted;
    private static volatile boolean reload;
    private ImpactRenderEngine() {}

    public static void init() {
        ResourceManagerHelper.get(ResourceType.CLIENT_RESOURCES).registerReloadListener(new SimpleSynchronousResourceReloadListener(){
            @Override public Identifier getFabricId(){return CursedTech.id("impact_render_reload");}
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
                CursedTech.LOGGER.info("Cursed Render Engine: physical impact shader loaded");
            }catch(Exception|LinkageError error){
                close();CursedTech.LOGGER.warn("Impact shader unavailable; using mesh effects",error);
            }
        }
        return shader!=null;
    }
    static ShaderProgram program(){
        if(shader!=null){
            var q=shader.getUniform("ImpactQuality");
            if(q!=null)q.set(RenderQuality.current().ordinal());
        }
        return shader;
    }
    private static void v(VertexConsumer vc,Matrix4f m,Vec3d pt,float u,float w,int color){
        vc.vertex(m,(float)pt.x,(float)pt.y,(float)pt.z).texture(u,w).color(color);
    }
    private static void quad(VertexConsumerProvider p,Matrix4f m,Vec3d a,Vec3d b,Vec3d c,Vec3d d,int mode,float age,float alpha){
        int color=ClientUtil.argb((Math.round(Math.max(0,Math.min(1,age))*255)<<16)|0xFFFF,alpha);
        var vc=p.getBuffer(CursedRenderLayers.IMPACT);
        float u=mode*2f;
        v(vc,m,a,u,0,color);v(vc,m,b,u,1,color);v(vc,m,c,u+1,1,color);v(vc,m,d,u+1,0,color);
    }
    private static void plane(VertexConsumerProvider p,Matrix4f m,Vec3d center,Vec3d a,Vec3d b,int mode,float age,float alpha){
        quad(p,m,center.subtract(a).subtract(b),center.subtract(a).add(b),
            center.add(a).add(b),center.add(a).subtract(b),mode,age,alpha);
    }
    private static void ribbon(VertexConsumerProvider p,Matrix4f m,Vec3d a,Vec3d b,Vec3d cam,double width,int mode,float age,float alpha){
        Vec3d dir=b.subtract(a);
        if(dir.lengthSquared()<.0001)return;
        Vec3d side=dir.crossProduct(cam.subtract(a.lerp(b,.5)));
        if(side.lengthSquared()<.0001)side=FxDraw.perp(dir.normalize());
        side=side.normalize().multiply(width);
        quad(p,m,a.subtract(side),a.add(side),b.add(side),b.subtract(side),mode,age,alpha);
    }
    /** One short impact pulse, oriented to the hit and with bounded spatial lightning. */
    public static boolean impact(VertexConsumerProvider p,Matrix4f m,Vec3d center,Vec3d dir,double scale,
                                 int color,float age,Vec3d camera,int lod,long seed){
        if(!ready()||scale<=0)return false;
        Vec3d n=dir.lengthSquared()<.001?new Vec3d(0,1,0):dir.normalize();
        Vec3d side=FxDraw.perp(n),up=n.crossProduct(side).normalize();
        boolean black=color==0xFF1030,blue=color==0x5AA9FF;
        boolean finisher=color==0xFF8C9D;
        float fade=(float)Math.pow(1-age,1.2);
        double r=scale*(.24+.76*(1-Math.pow(1-age,2)));
        // Avoid a giant plane through the viewer at point-blank range.
        if(camera.squaredDistanceTo(center)>r*r*.20){
            Vec3d view=camera.subtract(center).normalize();
            Vec3d a=FxDraw.perp(view),b=view.crossProduct(a).normalize();
            plane(p,m,center,a.multiply(r),b.multiply(r),black?0:blue?2:1,age,fade*.88f);
            if(blue||finisher)plane(p,m,center,side.multiply(r),up.multiply(r),blue?2:1,age,fade*.65f);
        }
        var random=new java.util.Random(seed);
        int rays=black?(lod>1?6:RenderQuality.current()==RenderQuality.ULTRA?14:10):lod>1?3:6;
        for(int i=0;i<rays;i++){
            double angle=i*2.39996323+random.nextDouble()*.35;
            Vec3d radial=side.multiply(Math.cos(angle)).add(up.multiply(Math.sin(angle)));
            Vec3d axis=radial.add(n.multiply((random.nextDouble()-.35)*.72+(finisher?.85:0))).normalize();
            double len=scale*(.43+.56*random.nextDouble())*(.62+.38*age);
            Vec3d from=center.add(axis.multiply(scale*.08));
            int steps=black?4:2;
            for(int j=1;j<=steps;j++){
                double f=j/(double)steps;
                Vec3d to=center.add(axis.multiply(len*f)).add(radial.crossProduct(n).multiply(
                    black?((j%2==0?1:-1)*scale*.12*(1-f)):0));
                if(camera.squaredDistanceTo(from.lerp(to,.5))>.40)
                    ribbon(p,m,from,to,camera,scale*(black?.085:.038)*(1-.55*f),black?3:blue?4:5,age,fade*(float)(1-.40*f));
                from=to;
            }
        }
        return true;
    }
    public static boolean wake(VertexConsumerProvider p,Matrix4f m,Vec3d center,Vec3d dir,double scale,float age,Vec3d camera,int lod,long seed){
        if(!ready()||dir.lengthSquared()<.001)return false;
        Vec3d n=dir.normalize(),side=FxDraw.perp(n),up=n.crossProduct(side).normalize();
        int count=lod>1?3:7;
        for(int i=0;i<count;i++){
            double angle=i*2.39996323+(seed&255)*.02454;
            Vec3d offset=side.multiply(Math.cos(angle)*(.65+.25*age)).add(up.multiply(Math.sin(angle)*.65));
            Vec3d a=center.add(offset).subtract(n.multiply(scale*(.3+age)));
            Vec3d b=a.subtract(n.multiply(scale*(.6+.12*(i%3))));
            if(camera.squaredDistanceTo(a.lerp(b,.5))<.8)continue;
            ribbon(p,m,a,b,camera,.09+.025*(i%3),5,age,(1-age)*.72f);
        }
        return true;
    }
}
