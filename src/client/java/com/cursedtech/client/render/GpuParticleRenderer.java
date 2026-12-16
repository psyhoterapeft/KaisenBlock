package com.cursedtech.client.render;

import com.cursedtech.CursedTech;
import com.cursedtech.client.fx.FxManager;
import com.cursedtech.entity.TechniqueProjectileEntity;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.opengl.GL;
import org.lwjgl.system.MemoryStack;
import java.nio.charset.StandardCharsets;

public final class GpuParticleRenderer {
    private static final boolean IRIS=FabricLoader.getInstance().isModLoaded("iris");
    private static GpuParticlePass pass;
    private static final Collector collector = new Collector();
    private static boolean failed,reported;
    private GpuParticleRenderer(){}
    static void reset(){close();failed=false;reported=false;collector.clear();}
    public static void close(){if(pass!=null)pass.close();pass=null;}
    public static final class Collector {
        private Vec3d camera = Vec3d.ZERO;
        private int quality;
        private float fraction;
        private net.minecraft.client.render.Frustum frustum;
        private final RenderBudget.Slots<GpuParticlePass.Emitter> candidates =
            new RenderBudget.Slots<>(GpuParticlePass.MAX_EMITTERS, GpuParticlePass.Emitter::new);
        private Collector() {}
        private void begin(WorldRenderContext ctx, int quality) {
            this.camera = ctx.camera().getPos();
            this.quality = quality;
            fraction=RenderQuality.particles()*RenderBudget.detail();
            this.frustum = ctx.frustum();
            candidates.begin(quality == 3 ? 24 : 12);
        }
        private void clear() {
            frustum = null;
            camera = Vec3d.ZERO;
            candidates.begin(0);
        }

        public void add(Vec3d world,Vec3d direction,float scale,float age,float life,int color,int mode,int seed,int count){
            if(!Float.isFinite(scale)||!Float.isFinite(age)||!Float.isFinite(life)
                ||scale<=0||age<0||life<=0||(mode!=2&&age>=life))return;
            scale=Math.min(8,scale);
            double distance=Math.max(0,world.distanceTo(camera)-scale*6.5);
            count=(int)(fraction*RenderBudget.particleCount(count,quality,distance));
            if(count<=0)return;
            double extent=scale*7;
            if(distance>8&&frustum!=null&&!frustum.isVisible(net.minecraft.util.math.Box.of(world,extent*2,extent*2,extent*2)))return;
            double score=(mode==0?2.2:mode==1?1.4:1)*scale/(1+distance*.09);
            var slot=candidates.offer(score);
            if(slot==null)return;
            double len2=direction.lengthSquared();
            double norm=Double.isFinite(len2)&&len2>.00001?1/Math.sqrt(len2):0;
            slot.set((float)(world.x-camera.x),(float)(world.y-camera.y),(float)(world.z-camera.z),
                norm==0?0:(float)(direction.x*norm),norm==0?0:(float)(direction.y*norm),norm==0?1:(float)(direction.z*norm),
                scale,age,life,color,mode,seed,count);
        }
        public void projectile(TechniqueProjectileEntity e,float td){
            int color=switch(e.getKind()){
                case TechniqueProjectileEntity.RED->0xFF3449;
                case TechniqueProjectileEntity.PURPLE->0xB34AFF;
                case TechniqueProjectileEntity.FIRE_ARROW,TechniqueProjectileEntity.FIRE->0xFF9729;
                default->0;
            };
            if(color!=0)add(e.getLerpedPos(td),e.getVelocity(),e.getFxScale(),e.age+td,24,color,2,e.getId(),quality==3?144:80);
        }
    }
    public static void render(WorldRenderContext ctx,float td){
        var quality=RenderQuality.current();
        if(quality.ordinal()<2||RenderQuality.particles()<=0||IRIS||ctx.advancedTranslucency()||FxManager.hidesWorld()||failed
            ||!GL.getCapabilities().OpenGL32)return;
        try(var stack=MemoryStack.stackPush()){
            collector.begin(ctx,quality.ordinal());
            FxManager.collectParticles(collector,td);
            if(collector.candidates.isEmpty())return;
            var client=MinecraftClient.getInstance();
            if(pass==null){
                var rm=client.getResourceManager();
                try(var v=rm.open(CursedTech.id("shaders/post/cursedtech_particles.vsh"));
                    var f=rm.open(CursedTech.id("shaders/post/cursedtech_particles.fsh"))){
                    pass=new GpuParticlePass(new String(v.readAllBytes(),StandardCharsets.UTF_8),new String(f.readAllBytes(),StandardCharsets.UTF_8));
                }
            }
            int drawn=pass.render(client.getFramebuffer().fbo,ctx.positionMatrix().get(stack.mallocFloat(16)),
                ctx.projectionMatrix().get(stack.mallocFloat(16)),collector.candidates,quality==RenderQuality.ULTRA?3072:1536,BloomRenderer.emission());
            RenderDiagnostics.particles(drawn);
            if(drawn>0&&!reported){reported=true;CursedTech.LOGGER.info("Cursed Render Engine: GPU particles active ({})",quality);}
        }catch(java.io.IOException|RuntimeException|LinkageError error){
            failed=true;close();CursedTech.LOGGER.warn("GPU particles unavailable; regular visuals retained",error);
        }finally{
            collector.clear();
        }
    }
}
