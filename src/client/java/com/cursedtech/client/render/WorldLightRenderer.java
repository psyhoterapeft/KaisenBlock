package com.cursedtech.client.render;

import com.cursedtech.vfx.EffectProfile;

import com.cursedtech.CursedTech;
import com.cursedtech.Fx;
import com.cursedtech.client.fx.FxManager;
import com.cursedtech.client.fx.JogoSky;
import com.cursedtech.entity.TechniqueProjectileEntity;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector4f;
import net.minecraft.util.TypeFilter;
import net.minecraft.entity.Entity;
import org.lwjgl.opengl.GL;
import org.lwjgl.system.MemoryStack;

import java.util.ArrayList;
import java.nio.charset.StandardCharsets;

/** Client-only, bounded point lights. Coordinates remain camera-relative for large worlds. */
public final class WorldLightRenderer {
    private static final boolean IRIS = FabricLoader.getInstance().isModLoaded("iris");
    private static WorldLightPass pass;
    private static boolean failed;
    private static final java.util.Set<String> reported = new java.util.HashSet<>();
    private static void report(String status) {
        if (reported.add(status)) CursedTech.LOGGER.info("Cursed Render Engine: world lighting {}", status);
    }
    private WorldLightRenderer() {}

    private static final TypeFilter<Entity,TechniqueProjectileEntity> PROJECTILE_TYPE =
        TypeFilter.instanceOf(TechniqueProjectileEntity.class);
    private static final int MAX_PROJECTILE_LIGHTS = 256;
    private static final Collector collector = new Collector();
    private static boolean acceptingEntities;

    /** START resets the same pools used by the post pass. No extra world query or retained entity. */
    public static void beginFrame(WorldRenderContext ctx) {
        RenderQuality quality = RenderQuality.current();
        acceptingEntities = quality != RenderQuality.LOW && !IRIS && !failed && !FxManager.hidesWorld()
            && !ctx.advancedTranslucency();
        if (acceptingEntities) collector.begin(ctx.camera().getPos(), quality);
    }

    /** Visible bosses contribute through the existing ranked budgets; heat is purely visual. */
    public static void submitCrater(Vec3d center, float heat) {
        if (!acceptingEntities || !Float.isFinite(heat) || heat <= 0) return;
        heat = Math.min(1, heat);
        collector.add(center, 0xFF7324, 2.8f + heat*2.7f, heat*1.25f);
        collector.warp(center, .52f + .46f*heat, .30f*heat, 3);
    }

    private static final class Light {
        final Vector3d pos = new Vector3d();
        int color;
        float radius, power;
    }
    private static final class Warp {
        final Vector3d pos = new Vector3d();
        int mode;
        float radius, power;
    }
    private static final class Volume {
        final Vector3d pos = new Vector3d();
        int color;
        float radius, density, mode, age, heat, aspect;
    }

    /** All mutable buffers are private to one synchronous render-thread pass. */
    public static final class Collector {
        private Vec3d camera = Vec3d.ZERO;
        private boolean advanced;
        private final RenderBudget.Slots<Light> lights = new RenderBudget.Slots<>(WorldLightPass.MAX_LIGHTS, Light::new);
        // Keep extra warps until projection has rejected behind-camera / off-screen centers.
        private final RenderBudget.Slots<Warp> warps = new RenderBudget.Slots<>(48, Warp::new);
        private final RenderBudget.Slots<Volume> volumes = new RenderBudget.Slots<>(WorldLightPass.MAX_VOLUMES, Volume::new);
        private final ArrayList<TechniqueProjectileEntity> projectiles = new ArrayList<>(MAX_PROJECTILE_LIGHTS);
        private final Vector3d relative = new Vector3d();
        private final Vector4f clip = new Vector4f();
        private final Matrix4f projection = new Matrix4f(), inverse = new Matrix4f();
        private final float[] projectionData = new float[16];
        private final RenderRegion region = new RenderRegion(projectionData);
        private Collector() {}

        private void begin(Vec3d camera, RenderQuality quality) {
            this.camera = camera;
            advanced = quality != RenderQuality.MEDIUM;
            lights.begin(quality == RenderQuality.ULTRA ? 12 : advanced ? 8 : 4);
            warps.begin(advanced ? 48 : 0);
            volumes.begin(RenderBudget.decoration(quality == RenderQuality.ULTRA ? 6 : advanced ? 4 : 0, 2));
        }

        private Vector3d relative(Vec3d world) {
            return relative.set(world.x-camera.x, world.y-camera.y, world.z-camera.z);
        }

        public void add(Vec3d world, int color, float radius, float power) {
            Vector3d p = relative(world);
            if (!Double.isFinite(p.lengthSquared()) || !Float.isFinite(radius) || !Float.isFinite(power)
                || radius <= 0 || power <= .015f) return;
            radius = Math.min(24f,radius);
            power = Math.min(5f,power);
            double distance = p.length();
            if (distance > 72 + radius) return;
            double score = power * radius / (1 + Math.max(0,distance-radius)*.12);
            // Repeated charge packets overlap; keep one light rather than stacking every packet.
            int match = -1;
            for (int i=0;i<lights.size();i++) {
                Light old=lights.get(i);
                if (old.color == color && old.pos.distanceSquared(p) < .64) { match=i; break; }
            }
            Light slot = match < 0 ? lights.offer(score) : lights.improve(match,score);
            if (slot == null) return;
            slot.pos.set(p);
            slot.color=color;
            slot.radius=radius;
            slot.power=power;
        }

        public void warp(Vec3d world, float radius, float power, int mode) {
            if(!advanced)return;
            power*=RenderQuality.distortion();
            if (power<=.025f) return;
            Vector3d p=relative(world);
            if(!Double.isFinite(p.lengthSquared()) || !Float.isFinite(radius) || !Float.isFinite(power)
                || radius<=0 || power<=.025f) return;
            radius=Math.min(12f,radius);
            double distance=p.length();
            if(distance>80+radius || distance<.15) return;
            double score=power*radius/(1+Math.max(0,distance-radius)*.12);
            int match=-1;
            for(int i=0;i<warps.size();i++) {
                Warp old=warps.get(i);
                if(old.mode==mode && old.pos.distanceSquared(p)<Math.min(.64,radius*radius*.12)) { match=i; break; }
            }
            Warp slot=match<0 ? warps.offer(score) : warps.improve(match,score);
            if(slot==null)return;
            slot.pos.set(p);
            slot.radius=radius;
            slot.power=Math.min(1.5f,power);
            slot.mode=mode;
        }

        private void volume(Vec3d world,float radius,int color,float density,float mode,float age,float heat,float aspect) {
            if(!advanced)return;
            Vector3d p=relative(world);
            if(!Double.isFinite(p.lengthSquared()) || !Float.isFinite(radius) || !Float.isFinite(density)
                || radius<=0 || density<.012f) return;
            radius=Math.min(12f,radius);
            double distance=p.length();
            if(distance>72+radius*aspect) return;
            double score=density*radius*(mode>0?1.7:1)/(1+Math.max(0,distance-radius)*.12);
            int match=-1;
            for(int i=0;i<volumes.size();i++) {
                Volume old=volumes.get(i);
                if(old.mode==mode && old.color==color && old.pos.distanceSquared(p)<.45) { match=i; break; }
            }
            Volume slot=match<0 ? volumes.offer(score) : volumes.improve(match,score);
            if(slot==null)return;
            slot.pos.set(p);
            slot.radius=radius;
            slot.color=color;
            slot.density=Math.min(2f,density);
            slot.mode=mode;
            slot.age=age;
            slot.heat=heat;
            slot.aspect=aspect;
        }

        public void smoke(Vec3d origin,float scale,float age) {
            if(!advanced)return;
            if(age>=1 || age<0) return;
            float density=Math.min(1f,age*9f)*(float)Math.pow(1-age,1.3);
            float heat=(float)Math.exp(-age*5.5);
            // Lower billow spreads; the upper column rises and cools, both stop after five seconds.
            volume(origin.add(0,scale*(.48+age*.9),0),scale*(1.15f+age*1.35f),0x554840,
                density*1.15f,1,age,heat,.83f);
            volume(origin.add(0,scale*(1.4+age*3.1),0),scale*(.86f+age*1.2f),0x625751,
                density*.83f,1,age,heat*.48f,1.55f);
        }

        public void glowVolume(Vec3d world,int color,float radius,float density) {
            volume(world,radius,color,density,0,0,0,1);
        }

        public void effect(int type, Vec3d pos, Vec3d dir, int color, float scale, float progress) {
            if (progress >= 1f) return;
            if (type == Fx.METEOR_WARNING) {
                // Use the same analytic trajectory as the warning. No client-side gameplay decisions.
                float radius = Math.min(3.2f, scale*.4f);
                Vec3d center = pos.add(0, JogoSky.height(progress) + radius*.74, 0);
                add(center, color, 8 + radius*2, 1.8f + progress*1.6f);
                warp(center, radius * 1.38f, .52f + .35f*progress, 3);
                glowVolume(center, color, radius*1.52f, .25f + .18f*progress);
                return;
            }
            float fade = Math.max(0f,1f-progress);
            var profile = EffectProfile.of(type, dir);
            if (profile == EffectProfile.FUGA) {
                if(type!=Fx.RING) warp(type==Fx.PILLAR?pos.add(0,Math.min(3,scale),0):pos,
                    1.8f+scale*1.5f,.8f*fade,3);
                if(type==Fx.SPHERE) glowVolume(pos,0xFF8A28,Math.max(1.6f,scale*2.7f),.42f*fade);
                add(type==Fx.PILLAR?pos.add(0,Math.min(3,scale),0):pos,0xFF701A,
                    5f+scale*2.2f, (1.1f+Math.min(scale,4)*.65f)*fade);
            } else if (profile.gojo() && type != Fx.SPIRAL) {
                add(pos,color,4.5f+scale*2f,(1.1f+Math.min(scale,4)*.55f)*fade);
                if(type!=Fx.RING) glowVolume(pos,color,Math.max(1.4f,scale*3.3f),.30f*fade);
                if (type != Fx.RING && (profile == EffectProfile.PURPLE || profile == EffectProfile.BLUE))
                    warp(pos, Math.max(1.1f,scale*2.9f), .95f*fade, profile == EffectProfile.BLUE ? 1 : 0);
            } else if (type == Fx.INFINITY_IMPACT) {
                Vec3d contact = pos.add(dir.multiply(scale));
                warp(contact, Math.max(.45f, scale*.82f), .43f*fade*fade, 1);
                add(contact, color, 1.7f, .52f*fade);
            } else if(type==Fx.WIDE_BEAM && dir.lengthSquared()>.01) {
                int n=Math.min(8,Math.max(2,(int)Math.ceil(dir.length()/3.5)));
                float radius=Math.min(6f,Math.max(1.2f,(float)dir.length()/n*.72f+scale*.30f));
                for(int i=0;i<n;i++) warp(pos.add(dir.multiply((i+.5)/n)),radius,1.15f*fade,2);
            } else if(type==Fx.WORLD_SLASH_CHARGE) {
                warp(pos,Math.max(1.2f,scale*1.6f),.5f*fade,2);
            }
        }
    }

    static void reset() {
        close();
        failed=false;
        reported.clear();
        collector.projectiles.clear();
        collector.camera=Vec3d.ZERO;
        acceptingEntities=false;
    }
    public static void close() {
        if(pass!=null) pass.close();
        pass=null;
    }

    private static boolean emitsLight(TechniqueProjectileEntity e) {
        if (e.isRemoved()) return false;
        return switch (e.getKind()) {
            case TechniqueProjectileEntity.RED, TechniqueProjectileEntity.PURPLE,
                 TechniqueProjectileEntity.FIRE, TechniqueProjectileEntity.FIRE_ARROW -> true;
            default -> false;
        };
    }

    public static void render(WorldRenderContext ctx) {
        boolean prepared=acceptingEntities;
        acceptingEntities=false;
        var quality=RenderQuality.current();
        if (quality==RenderQuality.LOW || IRIS || ctx.advancedTranslucency()
            || FxManager.hidesWorld() || failed || !GL.getCapabilities().OpenGL32) return;
        var client=MinecraftClient.getInstance();
        if(!prepared)collector.begin(ctx.camera().getPos(),quality);
        float td=ctx.tickCounter().getTickDelta(false);
        FxManager.collectLights(collector,td);
        try {
            ctx.world().collectEntitiesByType(PROJECTILE_TYPE,
                net.minecraft.util.math.Box.of(ctx.camera().getPos(),192,192,192),
                WorldLightRenderer::emitsLight,collector.projectiles,MAX_PROJECTILE_LIGHTS);
            for (int i=0;i<collector.projectiles.size();i++) {
                var projectile=collector.projectiles.get(i);
                float scale=projectile.getFxScale();
                int color;
                float radius,power;
                switch(projectile.getKind()) {
                    case TechniqueProjectileEntity.RED -> {color=0xFF2A3A;radius=8;power=2.7f;}
                    case TechniqueProjectileEntity.PURPLE -> {color=0xA040FF;radius=11;power=3.4f;}
                    case TechniqueProjectileEntity.FIRE_ARROW -> {color=0xFF701A;radius=10;power=3.2f;}
                    case TechniqueProjectileEntity.FIRE -> {color=0xFF701A;radius=6;power=2.1f;}
                    default -> {continue;}
                }
                Vec3d at=projectile.getLerpedPos(td);
                collector.add(at,color,radius*Math.max(.7f,Math.min(2f,scale)),power);
                collector.glowVolume(at,color,Math.max(1.8f,scale*3.5f),.34f);
                if(projectile.getKind()==TechniqueProjectileEntity.PURPLE)
                    collector.warp(at,Math.max(1.4f,scale*3.1f),1.25f,0);
                else if(projectile.getKind()==TechniqueProjectileEntity.FIRE_ARROW || projectile.getKind()==TechniqueProjectileEntity.FIRE)
                    collector.warp(at,Math.max(1.4f,scale*2.3f),.75f,3);
            }
        } finally {
            // The retained scratch array must never pin an entity or its world.
            collector.projectiles.clear();
        }
        if(collector.lights.isEmpty() && (quality==RenderQuality.MEDIUM
            || (collector.warps.isEmpty() && collector.volumes.isEmpty()))) return;
        int count=collector.lights.size();
        try(var stack=MemoryStack.stackPush()) {
            if(pass==null) {
                var resources=client.getResourceManager();
                try(var vertex=resources.open(CursedTech.id("shaders/post/cursedtech_bloom.vsh"));
                    var fragment=resources.open(CursedTech.id("shaders/post/cursedtech_world_light.fsh"))) {
                    pass=new WorldLightPass(new String(vertex.readAllBytes(),StandardCharsets.UTF_8),
                        new String(fragment.readAllBytes(),StandardCharsets.UTF_8));
                }
            }
            var projection=collector.projection.set(ctx.projectionMatrix()).mul(ctx.positionMatrix());
            var matrix=collector.inverse.set(projection).invert();
            if(!matrix.isFinite()) return;
            var inverse=matrix.get(stack.mallocFloat(16));
            projection.get(collector.projectionData);
            var region=collector.region;
            region.clear();
            int warpLimit=quality==RenderQuality.ULTRA?12:quality==RenderQuality.HIGH?8:0;
            var warps=stack.mallocFloat(48);
            var warpParams=stack.mallocFloat(48);
            int warpCount=0;
            for(int i=0;i<collector.warps.size() && warpCount<warpLimit;i++) {
                Warp warp=collector.warps.get(i);
                var clip=projection.transform(collector.clip.set((float)warp.pos.x,(float)warp.pos.y,(float)warp.pos.z,1f));
                if(!clip.isFinite() || clip.w<=.15f) continue;
                float x=.5f+.5f*clip.x/clip.w,y=.5f+.5f*clip.y/clip.w;
                if(Math.abs(x-.5f)>2 || Math.abs(y-.5f)>2) continue;
                warps.put((float)warp.pos.x).put((float)warp.pos.y).put((float)warp.pos.z).put(warp.radius);
                warpParams.put(x).put(y).put(warp.mode).put(warp.power);
                region.add((float)warp.pos.x,(float)warp.pos.y,(float)warp.pos.z,warp.radius,warp.radius,warp.radius);
                warpCount++;
            }
            warps.flip();warpParams.flip();
            int volumeCount=collector.volumes.size();
            var volumes=stack.mallocFloat(volumeCount*4);
            var volumeColors=stack.mallocFloat(volumeCount*4);
            var volumeParams=stack.mallocFloat(volumeCount*4);
            for(int i=0;i<volumeCount;i++) {
                Volume v=collector.volumes.get(i);
                volumes.put((float)v.pos.x).put((float)v.pos.y).put((float)v.pos.z).put(v.radius);
                float r=((v.color>>16)&255)/255f,g=((v.color>>8)&255)/255f,b=(v.color&255)/255f;
                if(v.mode>0) {
                    // Approximate incident light at the cloud center, once per volume on CPU.
                    float lr=0,lg=0,lb=0;
                    for(int j=0;j<count;j++) {
                        Light light=collector.lights.get(j);
                        float falloff=Math.max(0,1-(float)v.pos.distance(light.pos)/light.radius);
                        float energy=falloff*falloff*light.power*.30f;
                        lr+=((light.color>>16)&255)/255f*energy;
                        lg+=((light.color>>8)&255)/255f*energy;
                        lb+=(light.color&255)/255f*energy;
                    }
                    r+=(1-r)*(1-(float)Math.exp(-lr))*.78f;
                    g+=(1-g)*(1-(float)Math.exp(-lg))*.78f;
                    b+=(1-b)*(1-(float)Math.exp(-lb))*.78f;
                }
                volumeColors.put(r).put(g).put(b).put(v.density);
                volumeParams.put(v.mode).put(v.age).put(v.heat).put(v.aspect);
                region.add((float)v.pos.x,(float)v.pos.y,(float)v.pos.z,v.radius,v.radius*v.aspect,v.radius);
            }
            volumes.flip();volumeColors.flip();volumeParams.flip();
            if(count+warpCount+volumeCount==0) return;
            var positions=stack.mallocFloat(count*4);
            var colors=stack.mallocFloat(count*4);
            for(int i=0;i<count;i++) {
                Light light=collector.lights.get(i);
                positions.put((float)light.pos.x).put((float)light.pos.y).put((float)light.pos.z).put(light.radius);
                colors.put(((light.color>>16)&255)/255f).put(((light.color>>8)&255)/255f)
                    .put((light.color&255)/255f).put(light.power);
                region.add((float)light.pos.x,(float)light.pos.y,(float)light.pos.z,light.radius,light.radius,light.radius);
            }
            positions.flip();colors.flip();
            var fb=client.getFramebuffer();
            var rect=region.pixels(fb.viewportWidth,fb.viewportHeight);
            if(rect.empty()) return;
            boolean drawn = pass.render(fb.fbo,fb.getColorAttachment(),fb.getDepthAttachment(),fb.viewportWidth,fb.viewportHeight,
                inverse,positions,colors,count,warps,warpParams,warpCount,
                (ctx.world().getTime()%24000L+td)*.05f,volumes,volumeColors,volumeParams,volumeCount,
                RenderBudget.decoration(quality==RenderQuality.ULTRA?6:4,2),rect);
            if(drawn) RenderDiagnostics.post(count,warpCount,volumeCount,rect.width()*rect.height(),fb.viewportWidth*fb.viewportHeight);
            report(drawn ? "active (quality " + quality + ")" : "skipped: " + pass.status());
            if(warpCount>0 && drawn) report("distortion active (quality " + quality + ")");
            if(volumeCount>0 && drawn) report("volumetric effects active (quality " + quality + ")");
        } catch(java.io.IOException | RuntimeException | LinkageError error) {
            failed=true;
            close();
            CursedTech.LOGGER.warn("World lighting unavailable; using regular renderer",error);
        }
    }
}
