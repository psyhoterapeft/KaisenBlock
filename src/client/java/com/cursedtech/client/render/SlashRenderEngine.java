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

/** Spatial slash: depth-tested procedural incision, silver edges and residual fragments. */
public final class SlashRenderEngine {
    private static final String NAME="cursedtech_slash";
    private static final boolean IRIS=FabricLoader.getInstance().isModLoaded("iris");
    private static ShaderProgram shader;
    private static boolean attempted;
    private static volatile boolean reload;
    private SlashRenderEngine() {}

    public static void init() {
        ResourceManagerHelper.get(ResourceType.CLIENT_RESOURCES).registerReloadListener(new SimpleSynchronousResourceReloadListener(){
            @Override public Identifier getFabricId(){return CursedTech.id("slash_render_reload");}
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
                CursedTech.LOGGER.info("Cursed Render Engine: World Cutting Slash shader loaded");
            }catch(Exception|LinkageError error){
                close();CursedTech.LOGGER.warn("World Cutting Slash shader unavailable; using legacy effects",error);
            }
        }
        return shader!=null;
    }
    static ShaderProgram program(){
        if(shader!=null){
            var q=shader.getUniform("SlashQuality");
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
    private static void quad(VertexConsumerProvider p,Matrix4f m,Vec3d a,Vec3d b,Vec3d c,Vec3d d,int mode,float progress,float alpha){
        int age=Math.round(255*Math.max(0,Math.min(1,progress)));
        int color=ClientUtil.argb((age<<16)|0xFFFF,alpha);
        float u=mode*2f;
        var v=p.getBuffer(CursedRenderLayers.SLASH);
        vertex(v,m,a,u,0,color);vertex(v,m,b,u,1,color);
        vertex(v,m,c,u+1,1,color);vertex(v,m,d,u+1,0,color);
    }

    /** Small, caster-oriented incision across the hand. Reuses the tested cut shader. */
    public static boolean charge(VertexConsumerProvider p,Matrix4f m,Vec3d center,Vec3d direction,
                                 double scale,float progress){
        if(!ready()||scale<=0||direction.lengthSquared()<.001)return false;
        Vec3d forward=direction.normalize();
        Vec3d side=FxDraw.perp(forward);
        Vec3d up=forward.crossProduct(side).normalize();
        Vec3d diagonal=side.multiply(.84).add(up.multiply(.54)).normalize();
        Vec3d across=forward.crossProduct(diagonal).normalize();
        double growth=.48+.52*Math.min(1,progress*2.7);
        Vec3d length=diagonal.multiply(scale*growth),width=across.multiply(scale*.30);
        float alpha=(float)(.85*Math.sin(Math.PI*Math.min(1,Math.max(0,progress))));
        quad(p,m,center.subtract(length).subtract(width),center.subtract(length).add(width),
            center.add(length).add(width),center.add(length).subtract(width),0,progress*.35f,alpha);
        return true;
    }

    private static void blade(VertexConsumerProvider p,Matrix4f m,Vec3d center,Vec3d along,Vec3d across,
                              double length,double width,int mode,float age,float alpha){
        Vec3d a=along.multiply(length),b=across.multiply(width);
        quad(p,m,center.subtract(a).subtract(b),center.subtract(a).add(b),
            center.add(a).add(b),center.add(a).subtract(b),mode,age,alpha);
    }

    /** Thin crescent across the flight direction, with a swept side profile visible edge-on. */
    public static boolean dismantle(VertexConsumerProvider p,Matrix4f m,Vec3d velocity,double scale,float age,int id){
        if(!ready()||velocity.lengthSquared()<.001||scale<=0)return false;
        Vec3d n=velocity.normalize(),side=FxDraw.perp(n),up=n.crossProduct(side).normalize();
        double roll=.22+(Math.floorMod(id,3)-1)*.52;
        Vec3d axis=side.multiply(Math.cos(roll)).add(up.multiply(Math.sin(roll)));
        Vec3d across=n.crossProduct(axis).normalize();
        blade(p,m,Vec3d.ZERO,axis,across,scale*1.04,scale*.33,2,.10f,.98f);
        blade(p,m,n.multiply(-scale*.16),axis,n,scale*.94,scale*.37,2,.20f,.68f);
        int trails=RenderQuality.current()==RenderQuality.MEDIUM?1:2;
        for(int i=1;i<=trails;i++){
            blade(p,m,n.multiply(-scale*.48*i),axis,across,scale*(1-.12*i),scale*.25,
                2,.2f+.18f*i,.30f/i);
        }
        return true;
    }

    /** Localized cuts across a struck target; heavier Cleave has a second intersecting incision. */
    public static boolean closeCut(VertexConsumerProvider p,Matrix4f m,Vec3d center,Vec3d direction,
                                   double scale,float progress,boolean heavy,long seed){
        if(!ready()||scale<=0)return false;
        Vec3d n=direction.lengthSquared()<.001?new Vec3d(0,0,1):direction.normalize();
        Vec3d side=FxDraw.perp(n),up=n.crossProduct(side).normalize();
        double roll=((seed&255)/255.0-.5)*1.3;
        float a=(float)((1-progress)*Math.min(1,progress*8+.28));
        int count=heavy&&scale>1.3?2:1;
        for(int i=0;i<count;i++){
            double angle=roll+i*1.43;
            Vec3d axis=side.multiply(Math.cos(angle)).add(up.multiply(Math.sin(angle)));
            Vec3d across=n.crossProduct(axis).normalize();
            double len=scale*(.48+.38*Math.min(1,progress*3))*(i==0?1:.75);
            blade(p,m,center,axis,across,len,scale*(heavy?.29:.20),heavy?3:2,progress,a*(i==0?1:.73f));
        }
        return true;
    }

    /** The server-supplied reach is authoritative; never draw beyond the cut endpoint. */
    public static boolean worldCut(VertexConsumerProvider p,Matrix4f m,Vec3d start,Vec3d reach,double radius,
                                   float age,float progress,Vec3d camera,int lod){
        double length=reach.length();
        if(length<.05||radius<=0||!ready())return false;
        Vec3d axis=reach.multiply(1/length);
        Vec3d end=start.add(reach);
        float alpha=(float)Math.pow(1-Math.max(0,Math.min(1,progress)),.68);
        double offset=Math.min(.65,length*.12);
        Vec3d from=start.add(axis.multiply(offset));
        Vec3d midpoint=from.lerp(end,.5);
        Vec3d toCamera=camera.subtract(midpoint);
        Vec3d side=axis.crossProduct(toCamera);
        if(side.lengthSquared()<.002)side=axis.crossProduct(cameraAxis(0,0,1));
        if(side.lengthSquared()<.002)side=FxDraw.perp(axis);
        side=side.normalize();
        double width=radius*(.86+.25*(1-progress));
        Vec3d w=side.multiply(width);
        quad(p,m,from.subtract(w),from.add(w),end.add(w),end.subtract(w),0,progress,alpha);
        // End-on views still see the blade's cross section, not a featureless cylindrical beam.
        Vec3d right=cameraAxis(1,0,0).multiply(radius*.92);
        Vec3d up=cameraAxis(0,1,0).multiply(radius*.92);
        quad(p,m,end.subtract(right).subtract(up),end.subtract(right).add(up),end.add(right).add(up),end.add(right).subtract(up),
            1,progress,alpha*.85f);

        // A sparse cloud of narrow, three-dimensional silver/red splinters drifts away from the incision.
        var vc=p.getBuffer(RenderLayer.getLightning());
        Vec3d normal=axis.crossProduct(side).normalize();
        int count=lod>1?9:RenderQuality.current()==RenderQuality.ULTRA?30:18;
        for(int i=0;i<count;i++){
            double f=(i*.61803398875+.19)%1;
            double sign=i%2==0?1:-1;
            double theta=i*2.39996323;
            double distance=radius*(.18+.65*progress)*sign;
            Vec3d at=from.lerp(end,f).add(side.multiply(distance*(.65+.35*Math.sin(theta))))
                .add(normal.multiply(Math.cos(theta)*radius*.26*progress));
            Vec3d dir=axis.add(side.multiply(sign*(.12+.27*progress))).normalize();
            float a=alpha*(float)(.36+.44*Math.abs(Math.sin(theta+age*.12)));
            FxDraw.beam(vc,m,at,dir,Math.min(1.05,length*.1),.027,.003,
                ClientUtil.argb(i%4==0?0xD74661:0xF5E9FF,a),ClientUtil.argb(0xE0303A,0));
        }
        return true;
    }
}
