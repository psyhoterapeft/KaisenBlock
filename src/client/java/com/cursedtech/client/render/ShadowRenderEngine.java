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

/** Character-specific transient ribbons and wisps; no gameplay or camera effects. */
public final class ShadowRenderEngine {
    private static final String NAME="cursedtech_shadow";
    private static final boolean IRIS=FabricLoader.getInstance().isModLoaded("iris");
    private static ShaderProgram shader;
    private static boolean attempted;
    private static volatile boolean reload;
    private ShadowRenderEngine() {}

    public static void init() {
        ResourceManagerHelper.get(ResourceType.CLIENT_RESOURCES).registerReloadListener(new SimpleSynchronousResourceReloadListener(){
            @Override public Identifier getFabricId(){return CursedTech.id("shadow_render_reload");}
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
                CursedTech.LOGGER.info("Cursed Render Engine: Ten Shadows shader loaded");
            }catch(Exception|LinkageError error){
                close();CursedTech.LOGGER.warn("Ten Shadows shader unavailable; using mesh effects",error);
            }
        }
        return shader!=null;
    }
    static ShaderProgram program(){
        if(shader!=null){
            var q=shader.getUniform("ShadowQuality");
            if(q!=null)q.set(RenderQuality.current().ordinal());
        }
        return shader;
    }
    private static void v(VertexConsumer vc,Matrix4f m,Vec3d pt,float u,float w,int color){
        vc.vertex(m,(float)pt.x,(float)pt.y,(float)pt.z).texture(u,w).color(color);
    }
    private static void quad(VertexConsumerProvider p,Matrix4f m,Vec3d a,Vec3d b,Vec3d c,Vec3d d,int mode,float age,float alpha,int tint){
        int color=ClientUtil.argb((Math.round(Math.max(0,Math.min(1,age))*255)<<16)|((tint&255)<<8)|255,alpha);
        var vc=p.getBuffer(CursedRenderLayers.SHADOW);
        float u=mode*2f;
        v(vc,m,a,u,0,color);v(vc,m,b,u,1,color);v(vc,m,c,u+1,1,color);v(vc,m,d,u+1,0,color);
    }
    private static void pool(VertexConsumerProvider p,Matrix4f m,Vec3d c,double r,int mode,float age,float alpha,int tint){
        quad(p,m,c.add(-r,0,-r),c.add(-r,0,r),c.add(r,0,r),c.add(r,0,-r),mode,age,alpha,tint);
    }
    private static void ribbon(VertexConsumerProvider p,Matrix4f m,Vec3d a,Vec3d b,Vec3d cam,double width,int mode,float age,float alpha,int tint){
        Vec3d dir=b.subtract(a);
        if(dir.lengthSquared()<.0001)return;
        Vec3d side=dir.crossProduct(cam.subtract(a.lerp(b,.5)));
        if(side.lengthSquared()<.0001)side=FxDraw.perp(dir.normalize());
        side=side.normalize().multiply(width);
        quad(p,m,a.subtract(side),a.add(side),b.add(side),b.subtract(side),mode,age,alpha,tint);
    }
    public static boolean flow(VertexConsumerProvider p,Matrix4f m,Vec3d c,double scale,float age,float alpha,
                               int phase,int color,Vec3d cam,int lod,long seed){
        if(!ready()||scale<=0)return false;
        int tint=color==0xFFE45A?255:color==0xC8C8E8?160:0;
        double growth=phase==1?1-.75*age:phase==2?.18+.82*(1-Math.pow(1-age,2)):.35+.65*Math.sin(Math.PI*age);
        double r=scale*growth;
        pool(p,m,c.add(0,.045,0),r,0,age,alpha,tint);
        if(phase==3)return true;
        int count=lod>1?4:RenderQuality.current()==RenderQuality.ULTRA?13:8;
        double angle=(seed&1023)*.0061359;
        for(int i=0;i<count;i++){
            double a=angle+i*2.39996323+age*.8;
            double radius=r*(.45+.32*(i%3)/2.0);
            Vec3d from=c.add(Math.cos(a)*radius,.07,Math.sin(a)*radius);
            double h=(phase==2?1.8:1.55)*Math.sin(Math.PI*age);
            Vec3d to=c.add(Math.cos(a+.46)*(radius+r*.17),h,Math.sin(a+.46)*(radius+r*.17));
            if(cam.squaredDistanceTo(from)<.55||cam.squaredDistanceTo(to)<.55)continue;
            ribbon(p,m,from,to,cam,Math.min(.62,.19+r*.12),1,age,alpha*.67f,tint);
        }
        return true;
    }
    /** Bounded 3D lightning path, deterministic within a short flicker interval. */
    public static boolean bolt(VertexConsumerProvider p,Matrix4f m,Vec3d from,Vec3d end,double width,float age,float alpha,Vec3d cam,int lod,long seed){
        if(!ready())return false;
        Vec3d delta=end.subtract(from);
        double length=delta.length();
        if(length<.01)return true;
        Vec3d axis=delta.normalize(),side=FxDraw.perp(axis),up=axis.crossProduct(side).normalize();
        var rng=new java.util.Random(seed);
        int n=Math.min(36,Math.max(4,(int)(length*(lod>1?.75:1.4))));
        Vec3d prev=from;
        for(int i=1;i<=n;i++){
            double f=i/(double)n,amp=Math.min(.75,length*.12)*Math.sin(f*Math.PI);
            Vec3d next=i==n?end:from.lerp(end,f).add(side.multiply((rng.nextDouble()-.5)*2*amp)).add(up.multiply((rng.nextDouble()-.5)*2*amp));
            ribbon(p,m,prev,next,cam,width*1.65,2,age,alpha,255);
            if(i%3==0&&i<n&&lod==1){
                Vec3d branch=next.add(side.multiply((rng.nextDouble()-.5)*2.1)).add(up.multiply((rng.nextDouble()-.5)*1.5)).add(axis.multiply(length/n));
                ribbon(p,m,next,branch,cam,width*.65,2,age,alpha*.55f,255);
            }
            prev=next;
        }
        for(int i=0;i<5;i++){
            double a=i*1.256637+age*.8;
            Vec3d dest=end.add(Math.cos(a)*(.4+age),.2+.65*age,Math.sin(a)*(.4+age));
            ribbon(p,m,end,dest,cam,width*.55,2,age,alpha*.8f,255);
        }
        return true;
    }
    public static boolean garden(VertexConsumerProvider.Immediate p,Matrix4f m,Vec3d center,double radius,float presence,float age){
        if(!ready()||presence<.015||radius<=0)return false;
        // Shadow surface deliberately remains visible in this domain.
        GardenSurface.draw(p.getBuffer(CursedRenderLayers.SHADOW), m, center, radius, presence, age, true);
        p.draw(CursedRenderLayers.SHADOW);
        return true;
    }
    public static void gardenWisps(VertexConsumerProvider.Immediate p,Matrix4f m,Vec3d center,double radius,float presence,float age,long seed){
        if(!ready()||presence<.015)return;
        int count=RenderQuality.current()==RenderQuality.ULTRA?18:RenderQuality.current()==RenderQuality.HIGH?12:7;
        for(int i=0;i<count;i++){
            double a=i*2.39996323+age*.004,phase=(i*.618034+age*.013)%1;
            double r=radius*(.29+(i%5)*.12);
            double x=Math.cos(a)*r, z=Math.sin(a)*r;
            double floor=GardenSurface.height(center,x,z);
            if(!Double.isFinite(floor)) continue;
            Vec3d from=center.add(x,floor-.15+phase*.6,z);
            Vec3d to=from.add(Math.cos(a+.8)*.9,1.8+phase*2.2,Math.sin(a+.8)*.9);
            if(from.lengthSquared()<2||to.lengthSquared()<2)continue;
            ribbon(p,m,from,to,Vec3d.ZERO,.55+phase*.55,1,(float)phase,
                (float)(presence*.45*Math.sin(Math.PI*phase)),0);
        }
        p.draw(CursedRenderLayers.SHADOW);
    }
}
