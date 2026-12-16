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

/** Yuta: emissive bond energy, katana cuts, healing and sword field. */
public final class BondRenderEngine {
    private static final String NAME="cursedtech_bond";
    private static final boolean IRIS=FabricLoader.getInstance().isModLoaded("iris");
    private static ShaderProgram shader;
    private static boolean attempted;
    private static volatile boolean reload;
    private BondRenderEngine() {}

    public static void init() {
        ResourceManagerHelper.get(ResourceType.CLIENT_RESOURCES).registerReloadListener(new SimpleSynchronousResourceReloadListener(){
            @Override public Identifier getFabricId(){return CursedTech.id("bond_render_reload");}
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
                CursedTech.LOGGER.info("Cursed Render Engine: Yuta bond shader loaded");
            }catch(Exception|LinkageError error){
                close();CursedTech.LOGGER.warn("Bond shader unavailable; using mesh effects",error);
            }
        }
        return shader!=null;
    }
    static ShaderProgram program(){
        if(shader!=null){
            var q=shader.getUniform("BondQuality");
            if(q!=null)q.set(RenderQuality.current().ordinal());
        }
        return shader;
    }
    private static void v(VertexConsumer vc,Matrix4f m,Vec3d pt,float u,float w,int color){
        vc.vertex(m,(float)pt.x,(float)pt.y,(float)pt.z).texture(u,w).color(color);
    }
    private static void quad(VertexConsumerProvider p,Matrix4f m,Vec3d a,Vec3d b,Vec3d c,Vec3d d,int mode,float age,float alpha,boolean pink){
        int color=ClientUtil.argb((Math.round(Math.max(0,Math.min(1,age))*255)<<16)|(pink?0xFFFF:0x00FF),alpha);
        var vc=p.getBuffer(CursedRenderLayers.BOND);
        float u=mode*2f;
        v(vc,m,a,u,0,color);v(vc,m,b,u,1,color);v(vc,m,c,u+1,1,color);v(vc,m,d,u+1,0,color);
    }
    private static void plane(VertexConsumerProvider p,Matrix4f m,Vec3d center,Vec3d a,Vec3d b,int mode,float age,float alpha,boolean pink){
        quad(p,m,center.subtract(a).subtract(b),center.subtract(a).add(b),center.add(a).add(b),center.add(a).subtract(b),mode,age,alpha,pink);
    }
    private static void ribbon(VertexConsumerProvider p,Matrix4f m,Vec3d a,Vec3d b,Vec3d cam,double width,int mode,float age,float alpha,boolean pink){
        Vec3d axis=b.subtract(a);
        if(axis.lengthSquared()<.0001)return;
        Vec3d side=axis.crossProduct(cam.subtract(a.lerp(b,.5)));
        if(side.lengthSquared()<.0001)side=FxDraw.perp(axis.normalize());
        side=side.normalize().multiply(width);
        quad(p,m,a.subtract(side),a.add(side),b.add(side),b.subtract(side),mode,age,alpha,pink);
    }
    public static boolean trace(VertexConsumerProvider p,Matrix4f m,Vec3d start,Vec3d reach,double radius,int color,float age,Vec3d cam,int lod){
        if(!ready()||radius<=0||reach.lengthSquared()<.002)return false;
        Vec3d n=reach.normalize(),end=start.add(reach);
        boolean pink=color==0xF485BF,beam=pink&&radius>.5;
        float fade=(float)Math.pow(1-age,.7);
        Vec3d from=start.add(n.multiply(Math.min(beam?.65:.40,reach.length()*.22)));
        ribbon(p,m,from,end,cam,radius*(beam?1.12:.45),beam?0:pink?2:1,age,fade,pink);
        if(beam){
            // A second spatial plane prevents a flat beam from vanishing at a grazing angle.
            Vec3d side=FxDraw.perp(n).multiply(radius*.90);
            quad(p,m,from.subtract(side),from.add(side),end.add(side),end.subtract(side),0,age,fade*.56f,true);
        }
        int count=lod>1?5:RenderQuality.current()==RenderQuality.ULTRA?18:10;
        Vec3d side=FxDraw.perp(n),up=n.crossProduct(side).normalize();
        for(int i=0;i<count;i++){
            double f=(i*.618034+age*.6)%1,angle=i*2.39996323+age*7;
            double r=radius*(.47+.30*Math.sin(f*Math.PI));
            Vec3d off=side.multiply(Math.cos(angle)*r).add(up.multiply(Math.sin(angle)*r));
            Vec3d a=from.lerp(end,f).add(off),b=from.lerp(end,Math.min(1,f+.08)).add(off.multiply(.82));
            if(cam.squaredDistanceTo(a)>1.1)ribbon(p,m,a,b,cam,radius*.095,2,age,fade*.72f,pink);
        }
        return true;
    }
    public static boolean aura(VertexConsumerProvider p,Matrix4f m,Vec3d center,double scale,int color,int phase,float age,float alpha,Vec3d cam,int lod,long seed){
        if(!ready()||scale<=0)return false;
        boolean pink=color==0xF485BF;
        int count=lod>1?5:RenderQuality.current()==RenderQuality.ULTRA?15:10;
        double turn=(seed&1023)*.0061359,spin=age*(phase==2?-4:3);
        double r=scale*(phase==2?1-.75*age:phase==4?1-.7*age:.35+.40*Math.sin(age*Math.PI));
        for(int i=0;i<count;i++){
            double a=turn+i*2.39996323+spin, f=i/(double)count;
            double h=phase==0?2.8:phase==1?2.1:phase==4?2.4:.75;
            double y=phase==2?(f-.5)*scale*.7:phase==3?(f-.5)*.8:.10+f*.48;
            Vec3d from=center.add(Math.cos(a)*r,y,Math.sin(a)*r);
            Vec3d to=center.add(Math.cos(a+.5)*r*.71,y+h*(.35+.65*Math.sin(age*Math.PI)),Math.sin(a+.5)*r*.71);
            if(phase==2)to=center.add(0,0,0);
            if(cam.squaredDistanceTo(from.lerp(to,.5))<.8)continue;
            ribbon(p,m,from,to,cam,Math.min(.48,scale*.17),3,age,alpha*.85f,pink);
        }
        return true;
    }
    public static boolean field(VertexConsumerProvider.Immediate p,Matrix4f m,Vec3d center,double radius,float presence,float age){
        if(!ready()||presence<.015||radius<=0)return false;
        double r=radius*.97;
        plane(p,m,center.add(0,.045,0),new Vec3d(r,0,0),new Vec3d(0,0,r),4,Math.min(1,age/24f),presence,true);
        p.draw(CursedRenderLayers.BOND);
        return true;
    }
    public static void fieldThreads(VertexConsumerProvider.Immediate p,Matrix4f m,Vec3d center,double radius,float presence,float age){
        if(!ready()||presence<.015)return;
        int count=RenderQuality.current()==RenderQuality.ULTRA?18:12;
        for(int i=0;i<count;i++){
            double angle=i*2.39996323+age*.003, r=radius*(.36+(i%5)*.105);
            double y=2.9+Math.sin(age*.018+i)*1.5+(i%3)*1.4;
            Vec3d a=center.add(Math.cos(angle)*r,y,Math.sin(angle)*r);
            Vec3d b=center.add(Math.cos(angle+1.1)*r,y+Math.sin(i)*1.4,Math.sin(angle+1.1)*r);
            if(a.lerp(b,.5).lengthSquared()<4)continue;
            ribbon(p,m,a,b,Vec3d.ZERO,.21,2,.22f,presence*.52f,i%3!=0);
        }
        p.draw(CursedRenderLayers.BOND);
    }
}
