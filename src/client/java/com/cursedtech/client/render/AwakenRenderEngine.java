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
public final class AwakenRenderEngine {
    private static final String NAME="cursedtech_awaken";
    private static final boolean IRIS=FabricLoader.getInstance().isModLoaded("iris");
    private static ShaderProgram shader;
    private static boolean attempted;
    private static volatile boolean reload;
    private AwakenRenderEngine() {}

    public static void init() {
        ResourceManagerHelper.get(ResourceType.CLIENT_RESOURCES).registerReloadListener(new SimpleSynchronousResourceReloadListener(){
            @Override public Identifier getFabricId(){return CursedTech.id("awaken_render_reload");}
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
                CursedTech.LOGGER.info("Cursed Render Engine: character awakening shader loaded");
            }catch(Exception|LinkageError error){
                close();CursedTech.LOGGER.warn("Awakening shader unavailable; using thin mesh effects",error);
            }
        }
        return shader!=null;
    }
    static ShaderProgram program(){
        if(shader!=null){
            var q=shader.getUniform("AwakenQuality");
            if(q!=null)q.set(RenderQuality.current().ordinal());
        }
        return shader;
    }
    private static final int[] COLORS={0x8BDFFF,0xF34346,0x8974ED,0xFF4357,0xE4C5FF};
    private static final int[] LIGHT={0xE9FAFF,0xFFF0E8,0xB6A1FF,0xFFD8CC,0xFFF1FF};

    private static void vertex(VertexConsumer v,Matrix4f m,Vec3d pt,float u,float w,int color){
        v.vertex(m,(float)pt.x,(float)pt.y,(float)pt.z).texture(u,w).color(color);
    }

    private static void stroke(VertexConsumerProvider p,Matrix4f m,Vec3d a,Vec3d b,double width,
                               Vec3d camera,int profile,float progress,float alpha,boolean shader){
        Vec3d delta=b.subtract(a);
        if(delta.lengthSquared()<.0001||alpha<.012)return;
        if(!shader){
            var v=p.getBuffer(RenderLayer.getLightning());
            FxDraw.beam(v,m,a,delta,delta.length(),width*.20,.008,
                ClientUtil.argb(LIGHT[profile],alpha*.85f),ClientUtil.argb(COLORS[profile],0));
            return;
        }
        Vec3d side=delta.crossProduct(camera.subtract(a.lerp(b,.5)));
        if(side.lengthSquared()<.0001)side=FxDraw.perp(delta.normalize());
        side=side.normalize().multiply(width);
        int color=ClientUtil.argb((Math.round(progress*255)<<16)|0xFFFF,alpha);
        float u=profile*2f;
        var v=p.getBuffer(CursedRenderLayers.AWAKEN);
        vertex(v,m,a.subtract(side),u,0,color);vertex(v,m,a.add(side),u,1,color);
        vertex(v,m,b.add(side),u+1,1,color);vertex(v,m,b.subtract(side),u+1,0,color);
    }

    private static Vec3d polar(Vec3d origin,double r,double angle,double y){
        return origin.add(Math.cos(angle)*r,y,Math.sin(angle)*r);
    }
    public static void draw(VertexConsumerProvider p,Matrix4f m,Vec3d feet,int profile,float progress,
                            float alpha,Vec3d camera,int lod,boolean first,long seed){
        if(profile<0||profile>4||alpha<=.01f)return;
        boolean shader=ready();
        int q=RenderQuality.current().ordinal();
        double time=progress*26;
        int n=(lod>1?5:7+q*2);
        double turn=(seed&1023)*.006135923;
        for(int i=0;i<n;i++){
            double a=turn+i*2.39996323;
            double f=i/(double)n;
            float pulse=(float)(.65+.35*Math.sin(Math.PI*Math.min(1,progress*1.25+f*.23)));
            Vec3d from,to;
            double width;
            switch(profile){
                case 0 -> { // Gojo: paired cool trajectories converge and fly past.
                    double angle=a+time*(i%2==0?.14:-.14);
                    double r=1.55-.47*Math.sin(progress*Math.PI);
                    double y=.28+1.85*f;
                    from=polar(feet,r,angle,y);
                    to=polar(feet,r+.20,angle+.83,y+.37);
                    width=.19;
                }
                case 1 -> { // Sukuna: isolated diagonal cutting strokes.
                    double r=1.18+.75*progress;
                    from=polar(feet,r,a,.19+1.65*f);
                    to=polar(feet,r+.31,a+(i%2==0?.63:-.63),.92+1.65*f);
                    width=.23;
                }
                case 2 -> { // Megumi: slow, smoky ink wisps rising out of shadow.
                    double angle=a-time*.055;
                    double r=.85+.46*f;
                    from=polar(feet,r,angle,-.08+.48*progress);
                    to=polar(feet,r+.20,angle+.36,.80+1.07*progress+.46*f);
                    width=.44;
                }
                case 3 -> { // Yuji: short, explosive black/red flashes.
                    double burst=.62+1.36*Math.min(1,progress*1.65);
                    from=polar(feet,burst,a,.38+1.15*f);
                    to=polar(feet,burst+.58,a+.17,.52+1.47*f);
                    width=.17;
                }
                default -> { // Yuta: pale cursed energy lifting in smooth rising streams.
                    double angle=a+time*.086;
                    double r=1.14+.26*Math.sin(f*6+progress*4);
                    from=polar(feet,r,angle,.10+f*.67);
                    to=polar(feet,r+.21,angle+.58,1.67+f*.72);
                    width=.27;
                }
            }
            // In first person omit strokes that cross the camera's immediate field.
            if(first&&(camera.squaredDistanceTo(from)<.95||camera.squaredDistanceTo(to)<.95||
                camera.squaredDistanceTo(from.lerp(to,.5))<1.10))continue;
            stroke(p,m,from,to,width,camera,profile,progress,alpha*pulse,shader);
        }
        // Sparse sparks are true 3D geometry, with no solid sphere or cylindrical pillar.
        if(lod>1)return;
        var v=p.getBuffer(RenderLayer.getLightning());
        int count=6+q*4;
        for(int i=0;i<count;i++){
            double a=turn+i*2.39996323+time*.045;
            double r=.85+progress*.95+(i%3)*.22;
            double y=.12+((i*.61803399+progress*.65)%1)*2.25;
            Vec3d pt=polar(feet,r,a,y);
            if(first&&camera.squaredDistanceTo(pt)<1.5)continue;
            Vec3d dir=new Vec3d(Math.cos(a)*.5,.65,Math.sin(a)*.5);
            FxDraw.beam(v,m,pt,dir,.12+(i%3)*.08,.015,.002,
                ClientUtil.argb(LIGHT[profile],alpha*.65f),ClientUtil.argb(COLORS[profile],0));
        }
    }
}
