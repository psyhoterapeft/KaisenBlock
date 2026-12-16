package com.cursedtech.client.fx;

import com.cursedtech.vfx.EffectProfile;
import com.cursedtech.domain.CoffinRules;

import com.cursedtech.client.render.BloomRenderer;
import com.cursedtech.client.render.RenderBudget;
import com.cursedtech.client.render.RenderDiagnostics;
import com.cursedtech.client.render.RenderQuality;
import com.cursedtech.client.render.RenderRegion;
import com.cursedtech.entity.TechniqueProjectileEntity;
import com.cursedtech.Fx;
import com.cursedtech.vfx.VfxEngine;
import com.cursedtech.client.ClientDomains;
import com.cursedtech.client.ClientUtil;
import com.cursedtech.net.DomainStatePayload;
import com.cursedtech.net.FxPayload;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

public final class FxManager {
    private static final class Effect {
        int type, color, duration, id, age;
        float scale;
        Vec3d pos, dir;
        EffectProfile profile;
        long seed;
        double roll, frameDistance;
        boolean collapsing, briefVoid;
        int collapseAge;
        float hitFlash;
        float waveAge = 5f;
        int waveIndex;
    }

    private static final int DOME = 2;
    private static final int REMOVE = 8;
    private static final int RIPPLE = 11;
    private static final List<Effect> EFFECTS = new ArrayList<>();
    private static final class Smoke {
        final Vec3d origin, emberOrigin;
        final float scale;
        int age;
        Smoke(Vec3d origin,float scale) {
            this.origin=origin;
            this.emberOrigin=origin.add(0,.35,0);
            this.scale=scale;
        }
    }
    private static final List<Smoke> SMOKE = new ArrayList<>();
    private static final int SMOKE_TICKS = 100, MAX_SMOKE = 24;
    private static void addSmoke(Effect e) {
        if (e.type != Fx.PILLAR || e.profile != EffectProfile.FUGA) return;
        if(SMOKE.size()>=MAX_SMOKE) SMOKE.removeFirst();
        SMOKE.add(new Smoke(e.pos,Math.min(6f,e.scale)));
    }
    private static final class ProjectileVisual {
        TechniqueProjectileEntity entity;
        float td;
        final Matrix4f matrix = new Matrix4f();
    }
    private static final BloomRenderer.Footprint BLOOM_FOOTPRINT = new BloomRenderer.Footprint();
    private static final int MAX_PROJECTILE_VISUALS = 64;
    private static final ProjectileVisual[] PROJECTILES = new ProjectileVisual[MAX_PROJECTILE_VISUALS];
    private static int projectileCount;
    private static boolean acceptProjectiles;

    private static void clearProjectiles() {
        // Keep only the matrix storage, never an entity (which would keep its whole world alive).
        while (projectileCount > 0) PROJECTILES[--projectileCount].entity = null;
    }

    public static boolean deferProjectile(TechniqueProjectileEntity entity, float td, Matrix4f matrix) {
        if (entity.getKind() == TechniqueProjectileEntity.PURPLE && RenderQuality.current() != RenderQuality.LOW
            && RenderQuality.particles() > 0) {
            PurpleWake.sample(entity.getId(), entity.age, entity.getPos(), entity.getFxScale());
        }
        if (!acceptProjectiles || projectileCount == MAX_PROJECTILE_VISUALS || !BloomRenderer.canDeferProjectile()) return false;
        int kind = entity.getKind();
        if (kind != TechniqueProjectileEntity.RED && kind != TechniqueProjectileEntity.PURPLE
            && kind != TechniqueProjectileEntity.FIRE_ARROW && kind != TechniqueProjectileEntity.FIRE) return false;
        var slot = PROJECTILES[projectileCount];
        if (slot == null) PROJECTILES[projectileCount] = slot = new ProjectileVisual();
        slot.matrix.set(matrix);
        slot.td = td;
        slot.entity = entity;
        projectileCount++;
        return true;
    }
    private static final int MAX_TRANSIENT = 240;
    private static final Random RANDOM = new Random();
    private static ClientWorld world;
    private static boolean insideHiddenDomain;
    public static float flashAlpha;
    public static int flashColor;

    private FxManager() {}

    public static void clear() {
        EFFECTS.clear();
        DangerZones.clear();
        TimelineOverlays.clear();
        PurpleWake.clear();
        SMOKE.clear();
        clearProjectiles();
        acceptProjectiles = false;
        if (world != null) BloomRenderer.release();
        SimpleDomainEffects.clear();
        world = null;
        insideHiddenDomain = false;
        flashAlpha = 0;
        ScreenShake.clear();
    }

    private static void checkWorld() {
        ClientWorld current = MinecraftClient.getInstance().world;
        if (current == world) return;
        clear();
        world = current;
    }

    public static void handle(FxPayload p) {
        checkWorld();
        switch (p.type()) {
            case Fx.ERUPTION_WARNING, Fx.METEOR_WARNING -> DangerZones.receive(p);
            case Fx.TECHNIQUE_PHASE -> TimelineOverlays.receive(p);
            case Fx.SIMPLE_DOMAIN -> SimpleDomainEffects.update(p);
            case Fx.SIMPLE_DOMAIN_RIPPLE -> SimpleDomainEffects.ripple(p.color());
            case 7 -> ScreenShake.add(p.scale(), p.duration());
            case Fx.HITSTOP -> {
                com.cursedtech.client.anim.PlayerAnims.hitstop((int)p.dx(),p.duration());
                if((int)p.dy()!=(int)p.dx())com.cursedtech.client.anim.PlayerAnims.hitstop((int)p.dy(),p.duration());
            }
            case 6 -> {
                flashColor = p.color();
                flashAlpha = Math.max(flashAlpha, p.scale());
            }
            case REMOVE -> remove(p.id(), p.scale() > 0.5f);
            case Fx.DOMAIN_PULSE -> {
                for (Effect e : EFFECTS) {
                    if (e.type != DOME || e.id != p.id() || e.collapsing) continue;
                    e.waveAge = 0f;
                    e.waveIndex = (int) p.dx();
                }
            }
            default -> {
                if (!Float.isFinite(p.scale()) || p.scale() < 0 || !Double.isFinite(p.x())
                    || !Double.isFinite(p.y()) || !Double.isFinite(p.z()) || !Float.isFinite(p.dx())
                    || !Float.isFinite(p.dy()) || !Float.isFinite(p.dz())) return;
                Effect e = new Effect();
                e.type = p.type();
                e.pos = new Vec3d(p.x(), p.y(), p.z());
                e.dir = new Vec3d(p.dx(), p.dy(), p.dz());
                e.profile = EffectProfile.of(e.type, e.dir);
                e.color = p.color();
                e.scale = p.scale();
                e.duration = Math.max(1, p.duration());
                e.id = p.id();
                addSmoke(e);
                e.seed = RANDOM.nextLong();
                e.roll = RANDOM.nextDouble() * Math.PI * 2;
                if (e.type == DOME && e.id != 0) {
                    e.seed = 0x9E3779B97F4A7C15L * e.id;
                    e.briefVoid = Math.round(p.dx()) == DomainScenes.VOID
                        && e.duration + p.dy() == com.cursedtech.domain.BriefVoidRules.ACTIVE_TICKS;
                    int interval = com.cursedtech.domain.DomainManager.SHRINE_PULSE_INTERVAL;
                    if (Math.round(p.dx()) == DomainScenes.SHRINE && p.dy() >= interval) {
                        e.waveAge = Math.min(5f, p.dy() % interval);
                        e.waveIndex = (int) (p.dy() / interval);
                    } else if (Math.round(p.dx()) == DomainScenes.COFFIN) {
                        e.waveIndex = CoffinRules.pulseIndex((int)p.dy());
                        e.waveAge = Math.min(5f, CoffinRules.pulseAge((int)p.dy()));
                    }
                    EFFECTS.removeIf(x -> x.type == DOME && x.id == e.id);
                }
                if(e.type==Fx.CHARACTER_AWAKEN)
                    EFFECTS.removeIf(x -> x.type==Fx.CHARACTER_AWAKEN && x.dir.y==e.dir.y);
                if (e.type == RIPPLE) onRipple(e);
                if (e.type == DOME || (e.id != 0 && e.type != Fx.YUTA_AURA && e.type != Fx.RIPPLE)
                    || EFFECTS.size() < MAX_TRANSIENT) EFFECTS.add(e);
                else {
                    for (int i = 0; i < EFFECTS.size(); i++) {
                        Effect old = EFFECTS.get(i);
                        if (old.id == 0 && VfxEngine.canReplace(e.type, old.type, old.age * 2 >= old.duration)) {
                            EFFECTS.set(i, e);
                            break;
                        }
                    }
                }
            }
        }
    }

    /** animate = the barrier shatters (domain ended); otherwise it vanishes silently (e.g. changing worlds). */
    private static void remove(int id, boolean animate) {
        if (id == 0) return;
        DangerZones.remove(id);
        TimelineOverlays.remove(id);
        Iterator<Effect> it = EFFECTS.iterator();
        while (it.hasNext()) {
            Effect e = it.next();
            if (e.id != id) continue;
            if (animate && e.type == DOME) {
                if (!e.collapsing) {
                    e.collapsing = true;
                    e.collapseAge = 0;
                }
            } else {
                it.remove();
            }
        }
    }

    private static void onRipple(Effect r) {
        if (r.id != 0) {
            for (Effect e : EFFECTS) if (e.type == DOME && e.id == r.id && !e.collapsing) e.hitFlash = 1f;
        }
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player != null && Math.abs(mc.player.getPos().distanceTo(r.pos) - r.scale) < 8) ScreenShake.add(0.20f, 5);
    }

    public static void tick() {
        checkWorld();
        if (!MinecraftClient.getInstance().isPaused()) {
            SimpleDomainEffects.tick();
            DangerZones.tick();
            TimelineOverlays.tick();
            PurpleWake.tick();
        }
        Iterator<Effect> it = EFFECTS.iterator();
        while (it.hasNext()) {
            Effect e = it.next();
            e.age++;
            if(e.type==Fx.CHARACTER_AWAKEN && world!=null){
                var entity=world.getEntityById((int)e.dir.y);
                if(entity!=null && entity.isAlive())e.pos=entity.getPos();
                else {it.remove();continue;}
            }
            e.hitFlash *= 0.85f;
            if (e.type == DOME) {
                e.waveAge = Math.min(5f, e.waveAge + 1f);
                if (e.collapsing && ++e.collapseAge > (e.briefVoid ? 7 : DomainScenes.COLLAPSE_TICKS)) it.remove();
            } else if (e.age > e.duration) {
                it.remove();
            }
        }
        SMOKE.removeIf(s -> ++s.age >= SMOKE_TICKS);
        flashAlpha *= 0.82f;
    }

    public static void beginFrame(WorldRenderContext ctx) {
        checkWorld();
        BloomRenderer.prepareFrame();
        clearProjectiles();
        acceptProjectiles = true;
        Vec3d camera = ctx.camera().getPos();
        insideHiddenDomain = false;
        for (Effect e : EFFECTS) {
            if (e.type == DOME && DomainScenes.replacesTerrain((int)Math.round(e.dir.x), e.collapsing,
                e.pos.squaredDistanceTo(camera), e.scale)) {
                insideHiddenDomain = true;
                break;
            }
        }
        com.cursedtech.client.render.WorldLightRenderer.beginFrame(ctx);
    }

    public static boolean hidesWorld() {
        return insideHiddenDomain;
    }

    public static void collectParticles(com.cursedtech.client.render.GpuParticleRenderer.Collector collector,float td) {
        for(Smoke s:SMOKE) collector.add(s.emberOrigin,Vec3d.ZERO,s.scale,s.age+td,72,
            0xFF8120,0,s.origin.hashCode(),256);
        for(Effect e:EFFECTS) {
            float age=e.age+td;
            if (e.type == Fx.RING && e.profile.gojo())
                collector.add(e.pos,Vec3d.ZERO,Math.max(.5f,e.scale*.55f),age,e.duration,e.color,1,(int)e.seed,144);
            else if(e.type==Fx.PHYSICAL_IMPACT || e.type==Fx.CREATURE_HIT || e.type==Fx.INFINITY_IMPACT)
                collector.add(e.pos,e.dir,Math.max(.5f,e.scale),age,e.duration,e.color,1,(int)e.seed,56);
        }
        for(int i=0;i<projectileCount;i++) collector.projectile(PROJECTILES[i].entity,PROJECTILES[i].td);
    }

    public static void collectLights(com.cursedtech.client.render.WorldLightRenderer.Collector collector, float td) {
        DangerZones.collectLights(collector, td);
        Vec3d camera = null;
        for (Effect e : EFFECTS) {
            if (e.type == DOME && Math.round(e.dir.x) == DomainScenes.COFFIN) {
                if (e.collapsing) continue;
                if (camera == null) camera = MinecraftClient.getInstance().gameRenderer.getCamera().getPos();
                if (e.pos.squaredDistanceTo(camera) < e.scale * e.scale) {
                    float time = e.age + td + Math.max(0, (float)e.dir.y);
                    float heat = CoffinRules.heat(time);
                    float beat = Math.max(0f, 1f - (e.waveAge + td)/5f);
                    float opening = Math.clamp(time/24f, 0f, 1f);
                    double a = Math.TAU * (e.seed & 1023) / 1024;
                    var lips = e.pos.add(Math.cos(a) * e.scale * .82, 1.6, Math.sin(a) * e.scale * .82);
                    collector.add(lips, 0xFF741A, 12, (.27f + heat*.83f + beat*.35f)*opening);
                    collector.add(e.pos.add(0,2.4,0), 0xF94617, 7, (.1f+heat*.26f)*opening);
                    collector.warp(lips, 5, (.19f+heat*.28f+beat*.1f)*opening, 3);
                }
                continue;
            }
            collector.effect(e.type, e.pos, e.dir, e.color, e.scale, (e.age + td) / e.duration);
        }
        for(Smoke s:SMOKE) collector.smoke(s.origin,s.scale,(s.age+td)/SMOKE_TICKS);
    }

    public static void render(WorldRenderContext ctx) {
        checkWorld();
        acceptProjectiles = false;
        boolean particleTail = false;
        if (!SMOKE.isEmpty() && !insideHiddenDomain && BloomRenderer.canDeferProjectile()) {
            for (Smoke s : SMOKE) if (s.age < 72) { particleTail = true; break; }
        }
        if (!PurpleWake.isEmpty() && RenderQuality.current() != RenderQuality.LOW && RenderQuality.particles() > 0) {
            var matrix = ctx.matrixStack() != null ? ctx.matrixStack() : new MatrixStack();
            PurpleWake.draw(MinecraftClient.getInstance().getBufferBuilders().getEffectVertexConsumers(),
                matrix.peek().getPositionMatrix(), ctx.camera().getPos(), ctx.tickCounter().getTickDelta(false));
        }
        boolean overlaysOnly = EFFECTS.isEmpty() && SimpleDomainEffects.isEmpty() && projectileCount == 0 && !particleTail;
        if (overlaysOnly && TimelineOverlays.size() == 0) return;
        try {
            renderFrame(ctx, particleTail, overlaysOnly);
        } finally {
            clearProjectiles();
        }
    }

    private static void renderFrame(WorldRenderContext ctx, boolean particleTail, boolean overlaysOnly) {
        Vec3d cam = ctx.camera().getPos();
        MatrixStack ms = ctx.matrixStack() != null ? ctx.matrixStack() : new MatrixStack();
        float td = ctx.tickCounter().getTickDelta(false);
        VertexConsumerProvider.Immediate imm = MinecraftClient.getInstance().getBufferBuilders().getEffectVertexConsumers();
        int visible = 0, culled = 0;
        boolean domains = false;
        // Count only visible transients for pressure LOD. Persistent domains are never budgeted here.
        for (Effect e : EFFECTS) {
            if (e.type == DOME) { domains = true; continue; }
            double extent = Math.max(1, com.cursedtech.vfx.VfxEngine.extent(e.type, e.scale, e.dir));
            double distance = Math.max(0, cam.distanceTo(e.pos) - extent);
            if (distance > 120 || (distance > 16 && ctx.frustum() != null
                && !ctx.frustum().isVisible(Box.of(e.pos, extent * 2, extent * 2, extent * 2)))) {
                e.frameDistance = -1;
                culled++;
            } else {
                e.frameDistance = distance;
                visible++;
            }
        }
        if (domains) drawDomains(imm, ms.peek().getPositionMatrix(), td, cam, ctx.frustum());
        // Phase accents are independent of EFFECTS and outside the bloom footprint.
        // Flush on the main target before a different effect captures a cropped HDR region.
        int quality = RenderQuality.current().ordinal();
        if (TimelineOverlays.size() > 0) {
            ms.push();
            try {
                ms.translate(-cam.x, -cam.y, -cam.z);
                TimelineOverlays.draw(dark(imm), ms.peek().getPositionMatrix(), cam, td, ctx.frustum(), quality);
                imm.draw(FxLayers.SHADE);
            } finally {
                ms.pop();
            }
        }
        if (overlaysOnly) return;
        boolean bloom = (particleTail || projectileCount != 0 || !SimpleDomainEffects.isEmpty() || visible > 0)
            && BloomRenderer.available() && BloomRenderer.capture(bloomFootprint(ctx,ms.peek().getPositionMatrix()));
        try {
            for (int i = 0; i < projectileCount; i++) {
                var projectile = PROJECTILES[i];
                com.cursedtech.client.render.TechniqueProjectileRenderer.drawVisual(
                    projectile.entity,projectile.td,projectile.matrix,imm);
            }
            SimpleDomainEffects.render(imm, ms.peek().getPositionMatrix(), td, cam, ctx.frustum());
            int reduced = 0;
            ms.push();
            try {
                ms.translate(-cam.x, -cam.y, -cam.z);
                Matrix4f m = ms.peek().getPositionMatrix();
                for (Effect e : EFFECTS) {
                    if (e.type == DOME || e.frameDistance < 0) continue;
                    int lod = RenderBudget.lod(e.frameDistance, visible + projectileCount, quality);
                    if (lod > 1) reduced++;
                    try {
                        draw(e, imm, m, td, cam, lod);
                    } catch (Exception ignored) {
                    }
                }
            } finally {
                ms.pop();
            }
            RenderDiagnostics.geometry(visible, reduced, culled, projectileCount);
            imm.draw();
            com.cursedtech.client.render.GpuParticleRenderer.render(ctx,td);
            if (bloom) BloomRenderer.composite();
        } finally {
            if (bloom) BloomRenderer.abort();
        }
    }

    /** LAST is after lighting/distortion and the Fabulous translucent combine; keep the rim unwarped. */
    public static void renderWarnings(WorldRenderContext ctx) {
        if (DangerZones.isEmpty()) return;
        var buffers = MinecraftClient.getInstance().getBufferBuilders().getEffectVertexConsumers();
        var matrices = ctx.matrixStack() != null ? ctx.matrixStack() : new MatrixStack();
        DangerZones.render(buffers, matrices.peek().getPositionMatrix(), ctx.tickCounter().getTickDelta(false),
            ctx.camera().getPos());
    }

    /** Only audited, bounded effects opt in. New/definition-driven effects retain the fullscreen pass. */
    private static RenderRegion.Rect bloomFootprint(WorldRenderContext ctx,Matrix4f worldModel) {
        if(!SimpleDomainEffects.isEmpty())return null;
        BLOOM_FOOTPRINT.begin(ctx,worldModel);
        boolean gpuParticles=RenderQuality.current().ordinal()>=2 && !insideHiddenDomain && !ctx.advancedTranslucency();
        for(int i=0;i<projectileCount;i++){
            var p=PROJECTILES[i];
            double scale=p.entity.getFxScale();
            // The longest CPU trail spans 6.4× scale; account for width and the arrow tip.
            BLOOM_FOOTPRINT.model(p.matrix,7.6*scale+.1);
            if(gpuParticles)BLOOM_FOOTPRINT.particles(p.entity.getLerpedPos(p.td),scale);
            if(BLOOM_FOOTPRINT.full())return null;
        }
        for(Effect e:EFFECTS) {
            if(e.type==DOME)continue;
            // Particles don't share the CPU frustum/extent and can outlive a culled mesh.
            if(gpuParticles){
                if (e.type == Fx.RING && e.profile.gojo())
                    BLOOM_FOOTPRINT.particles(e.pos,Math.max(.5,e.scale*.55));
                else if(e.type==Fx.PHYSICAL_IMPACT || e.type==Fx.CREATURE_HIT || e.type==Fx.INFINITY_IMPACT)
                    BLOOM_FOOTPRINT.particles(e.pos,Math.max(.5,e.scale));
            }
            if(e.frameDistance<0)continue;
            double size=e.scale,reach=0,y=e.pos.y;
            double rx,ry,rz;
            switch(e.type){
                case Fx.SPHERE,Fx.PURPLE_CHARGE -> rx=ry=rz=3.6*size+.15;
                case Fx.RING -> rx=ry=rz=1.75*size+1.25;
                case Fx.SPIRAL -> rx=ry=rz=1.5*size+.8;
                case Fx.PILLAR -> {
                    y+=2.5*size;
                    rx=rz=3.3*size+.15;
                    ry=2.65*size+.15;
                }
                case Fx.WORLD_SLASH_CHARGE -> rx=ry=rz=Math.max(7.0,2.1*size+1.5);
                case Fx.CREATURE_HIT,Fx.INFINITY_IMPACT,Fx.PHYSICAL_IMPACT,
                     Fx.DOMAIN_CLASH,Fx.DISMANTLE_CUT,Fx.CLEAVE_CUT,Fx.SLASH,Fx.RIPPLE,Fx.BOLTS -> rx=ry=rz=2.1*size+1.5;
                case Fx.WIDE_BEAM,Fx.YUTA_TRACE,Fx.BLINK_TRACE -> {rx=ry=rz=size*2.9+1.4;reach=.5;}
                case Fx.BEAM -> {
                    double len=e.dir.length();
                    reach=len>1.0E-6?size/(2*len):0;
                    rx=ry=rz=1.8;
                }
                // These can spawn alternate meshes, follow entities, or have evolving shapes.
                default -> {return null;}
            }
            BLOOM_FOOTPRINT.geometry(e.pos.x+e.dir.x*reach,y+e.dir.y*reach,e.pos.z+e.dir.z*reach,
                rx+Math.abs(e.dir.x*reach),ry+Math.abs(e.dir.y*reach),rz+Math.abs(e.dir.z*reach));
            if(BLOOM_FOOTPRINT.full())return null;
        }
        if(gpuParticles)for(Smoke s:SMOKE)if(s.age<72)BLOOM_FOOTPRINT.particles(s.emberOrigin,s.scale);
        return BLOOM_FOOTPRINT.pixels();
    }

    private static VertexConsumer glow(VertexConsumerProvider p) {
        return p.getBuffer(FxLayers.GLOW);
    }

    private static VertexConsumer dark(VertexConsumerProvider p) {
        return p.getBuffer(FxLayers.SHADE);
    }

    private static float domainHp(int id) {
        for (DomainStatePayload.Entry d : ClientDomains.all()) {
            if (d.id() == id) return Math.max(0f, Math.min(1f, d.hp()));
        }
        return 1f;
    }

    private static void drawDomains(VertexConsumerProvider.Immediate buffers, Matrix4f matrices, float tickDelta,
                                    Vec3d camera, Frustum frustum) {
        List<DomainScenes.Frame> scenes = null;
        boolean drewShell = false;
        for (Effect e : EFFECTS) {
            if (e.type != DOME || e.scale <= 0) continue;
            int kind = (int) Math.round(e.dir.x);
            double diameter = e.scale * 2.0;
            if (kind == DomainScenes.SHRINE || kind == DomainScenes.COFFIN) {
                double d2 = e.pos.squaredDistanceTo(camera);
                double range = e.scale + (kind == DomainScenes.COFFIN ? 48 : 76);
                // Skip local scenery off-screen (dimension-wide Shrine tint uses ClientDomains).
                if (d2 >= range * range
                    || (d2 > e.scale * e.scale && frustum != null && !frustum.isVisible(Box.of(e.pos, diameter, diameter, diameter)))) continue;
            }
            Vec3d center = e.pos.subtract(camera);
            float collapse = e.collapsing ? e.collapseAge + tickDelta : -1f;
            DomainScenes.Frame scene = new DomainScenes.Frame(center, e.scale, kind, e.color,
                e.age + tickDelta + Math.max(0, (float) e.dir.y), collapse, e.waveAge + tickDelta, e.waveIndex,
                (float) e.dir.z, e.seed, e.hitFlash, domainHp(e.id), e.briefVoid);
            if (kind != DomainScenes.SHRINE && kind != DomainScenes.GARDEN && !e.collapsing
                && (frustum == null || frustum.isVisible(Box.of(e.pos, diameter, diameter, diameter)))) {
                DomainScenes.shell(scene, buffers.getBuffer(FxLayers.DOMAIN_SHELL), matrices);
                drewShell = true;
            }
            if (scene.visible(Vec3d.ZERO)) {
                if (kind == DomainScenes.GARDEN)
                    com.cursedtech.client.render.GardenSurface.prepare(scene.center(), e.pos);
                if (scenes == null) scenes = new ArrayList<>();
                scenes.add(scene);
            }
        }
        if (drewShell) buffers.draw(FxLayers.DOMAIN_SHELL);
        if (scenes == null) return;
        DomainScenes.Frame enhancedVoid = null;
        for (DomainScenes.Frame scene : scenes) {
            if (scene.kind() != DomainScenes.VOID || scene.collapse() >= 0 || !scene.contains(Vec3d.ZERO)) continue;
            if (enhancedVoid == null || scene.center().lengthSquared() < enhancedVoid.center().lengthSquared()) enhancedVoid = scene;
        }
        if (enhancedVoid != null) {
            if (com.cursedtech.client.render.VoidRenderEngine.sky(buffers, matrices, enhancedVoid.center(),
                enhancedVoid.radius(), enhancedVoid.presence(), enhancedVoid.seed(), VoidVortex.skyFocus(enhancedVoid), enhancedVoid.time())) {
                VoidVortex.shaderHorizon(enhancedVoid, buffers, matrices);
            } else enhancedVoid = null;
        }
        // Preserve Void precedence in overlaps; only one interior backdrop is painted.
        DomainScenes.Frame enhancedShrine=null;
        if(enhancedVoid==null)for(DomainScenes.Frame scene:scenes){
            if(scene.kind()!=DomainScenes.SHRINE || scene.collapse()>=0 || !scene.contains(Vec3d.ZERO))continue;
            if(enhancedShrine==null||scene.center().lengthSquared()<enhancedShrine.center().lengthSquared())enhancedShrine=scene;
        }
        if(enhancedShrine!=null && !com.cursedtech.client.render.ShrineRenderEngine.sky(buffers,matrices,
            enhancedShrine.center(),enhancedShrine.radius(),enhancedShrine.presence(),enhancedShrine.seed(),
            enhancedShrine.time(),enhancedShrine.wave()))enhancedShrine=null;
        DomainScenes.Frame enhancedGarden=null;
        if(enhancedVoid==null&&enhancedShrine==null)for(DomainScenes.Frame scene:scenes){
            if(scene.kind()!=DomainScenes.GARDEN || scene.collapse()>=0 || !scene.contains(Vec3d.ZERO))continue;
            if(enhancedGarden==null||scene.center().lengthSquared()<enhancedGarden.center().lengthSquared())enhancedGarden=scene;
        }
        if(enhancedGarden!=null && !com.cursedtech.client.render.ShadowRenderEngine.garden(buffers,matrices,
            enhancedGarden.center(),enhancedGarden.radius()*enhancedGarden.open(),enhancedGarden.presence(),enhancedGarden.time()))enhancedGarden=null;
        DomainScenes.Frame enhancedSwords=null;
        if(enhancedVoid==null&&enhancedShrine==null&&enhancedGarden==null)for(DomainScenes.Frame scene:scenes){
            if(scene.kind()!=DomainScenes.SWORDS||scene.collapse()>=0||!scene.contains(Vec3d.ZERO))continue;
            if(enhancedSwords==null||scene.center().lengthSquared()<enhancedSwords.center().lengthSquared())enhancedSwords=scene;
        }
        if(enhancedSwords!=null&&!com.cursedtech.client.render.BondRenderEngine.field(buffers,matrices,
            enhancedSwords.center(),enhancedSwords.radius()*enhancedSwords.open(),enhancedSwords.presence(),enhancedSwords.time()))enhancedSwords=null;
        VertexConsumer solid = buffers.getBuffer(FxLayers.DOMAIN_SOLID);
        for (DomainScenes.Frame scene : scenes) DomainScenes.solids(scene, solid, matrices);
        buffers.draw(FxLayers.DOMAIN_SOLID);
        for (DomainScenes.Frame scene : scenes) {
            if (scene.kind() == DomainScenes.SHRINE && MalevolentShrineModel.isVisible(scene, camera, frustum)) {
                MalevolentShrineModel.draw(scene, matrices);
            }
        }
        if(enhancedShrine!=null)com.cursedtech.client.render.ShrineRenderEngine.mist(buffers,matrices,
            enhancedShrine.center(),enhancedShrine.radius(),enhancedShrine.presence(),enhancedShrine.seed(),enhancedShrine.time());

        if(enhancedGarden!=null)com.cursedtech.client.render.ShadowRenderEngine.gardenWisps(buffers,matrices,
            enhancedGarden.center(),enhancedGarden.radius(),enhancedGarden.presence(),enhancedGarden.time(),enhancedGarden.seed());
        if(enhancedSwords!=null)com.cursedtech.client.render.BondRenderEngine.fieldThreads(buffers,matrices,
            enhancedSwords.center(),enhancedSwords.radius(),enhancedSwords.presence(),enhancedSwords.time());
        VertexConsumer shade = dark(buffers);
        for (DomainScenes.Frame scene : scenes) if(scene!=enhancedGarden&&scene!=enhancedSwords)DomainScenes.shade(scene, shade, matrices);
        buffers.draw(FxLayers.SHADE);

        VertexConsumer glow = glow(buffers);
        for (DomainScenes.Frame scene : scenes) DomainScenes.glow(scene, glow, matrices, Vec3d.ZERO, scene == enhancedVoid || scene == enhancedGarden || scene == enhancedSwords);
        buffers.draw(FxLayers.GLOW);
    }

    private static void draw(Effect e, VertexConsumerProvider p, Matrix4f m, float td, Vec3d cam, int lod) {
        float t = e.age + td;
        float prog = Math.min(1f, t / e.duration);
        float fadeIn = Math.min(1f, t / 3f);
        float fadeOut = Math.min(1f, (e.duration - t) / 6f);
        float alpha = Math.max(0f, Math.min(fadeIn, fadeOut));
        int col = e.color;
        boolean fuga = e.profile == EffectProfile.FUGA;
        boolean accents = lod < 3 && RenderQuality.particles() > 0;
        int white = ClientUtil.mix(col, 0xFFFFFF, 0.7f);
        switch (e.type) {
            case Fx.BLINK_TRACE -> BlinkEffect.draw(glow(p), m, e.pos, e.dir, e.scale, col, prog, cam, lod);
            case Fx.INFINITY_IMPACT -> InfinityEffect.draw(glow(p), m, e.pos, e.dir, e.scale, col, prog, cam, lod);
            case Fx.DOMAIN_CLASH -> DomainClashEffect.draw(glow(p), m, e.pos, e.dir, e.scale, col, prog, lod);
            case Fx.CREATURE_HIT -> CreatureHitEffect.draw(glow(p), m, e.pos, e.dir, e.scale, col, prog, cam, lod);
            case Fx.YUTA_TRACE -> {
                if(com.cursedtech.client.render.BondRenderEngine.trace(p,m,e.pos,e.dir,e.scale,col,prog,cam,lod))break;
                FxDraw.beam(glow(p),m,e.pos,e.dir,e.dir.length(),e.scale*.30,.02,ClientUtil.argb(white,1-prog),ClientUtil.argb(col,0));
            }
            case Fx.YUTA_AURA -> {
                if(com.cursedtech.client.render.BondRenderEngine.aura(p,m,e.pos,e.scale,col,(int)e.dir.x,prog,alpha,cam,lod,e.seed))break;
                FxDraw.ring(glow(p),m,e.pos.add(0,.08,0),e.scale*.5,e.scale*.7,ClientUtil.argb(col,0),ClientUtil.argb(white,alpha*.6f),32);
            }
            case Fx.PHYSICAL_IMPACT -> {
                if(com.cursedtech.client.render.ImpactRenderEngine.impact(p,m,e.pos,e.dir,e.scale,col,prog,cam,lod,e.seed))break;
                if(col==0xFF1030){
                    FxDraw.bolts(dark(p),m,e.pos,e.scale,e.seed,.095,ClientUtil.argb(0x000000,1-prog),7);
                    FxDraw.bolts(glow(p),m,e.pos,e.scale,e.seed,.22,ClientUtil.argb(col,.65f*(1-prog)),7);
                }else FxDraw.bolts(glow(p),m,e.pos,e.scale*.65,e.seed,.07,ClientUtil.argb(white,1-prog),5);
            }
            case Fx.DASH_WAKE -> {
                if(com.cursedtech.client.render.ImpactRenderEngine.wake(p,m,e.pos,e.dir,e.scale,prog,cam,lod,e.seed))break;
                FxDraw.beam(glow(p),m,e.pos,e.dir.negate(),e.scale,.13,.01,ClientUtil.argb(white,1-prog),ClientUtil.argb(col,0));
            }
            case Fx.SHADOW_FLOW -> {
                if ((int)e.dir.x == com.cursedtech.domain.ShadowFloor.ECHO_PHASE)
                    ShadowEcho.draw(p, m, e.pos, (int)e.dir.y, (float)e.dir.z, prog, alpha, cam);
                if(com.cursedtech.client.render.ShadowRenderEngine.flow(p,m,e.pos,e.scale,prog,alpha,(int)e.dir.x,col,cam,lod,e.seed))break;
                double r=e.scale*(.25+.75*Math.sin(Math.PI*prog));
                FxDraw.ring(dark(p),m,e.pos.add(0,.06,0),0,r,ClientUtil.argb(0x080412,alpha*.85f),ClientUtil.argb(0x37225B,0),32);
                FxDraw.ring(glow(p),m,e.pos.add(0,.07,0),r*.9,r,ClientUtil.argb(0xA08AE7,alpha*.38f),ClientUtil.argb(col,0),32);
            }
            case Fx.CHARACTER_AWAKEN -> {
                var mc=MinecraftClient.getInstance();
                var entity=world==null?null:world.getEntityById((int)e.dir.y);
                Vec3d feet=entity==null?e.pos:entity.getLerpedPos(td);
                boolean first=entity!=null && mc.getCameraEntity()==entity && mc.options.getPerspective().isFirstPerson();
                com.cursedtech.client.render.AwakenRenderEngine.draw(p,m,feet,(int)e.dir.x,prog,alpha,cam,lod,first,e.seed);
            }
            case Fx.PURPLE_CHARGE -> {
                double r = e.scale*(.65+.35*prog);
                if (accents) TechniqueAccents.fusion(dark(p),m,e.pos,e.scale,prog,lod);
                if (!com.cursedtech.client.render.CursedRenderEngine.orb(p,m,e.pos,e.profile,r,col,alpha,cam.distanceTo(e.pos))) {
                    FxDraw.sphere(glow(p),m,e.pos,r*.65,ClientUtil.argb(0xF5DCFF,alpha),4,8,-Math.PI/2,true);
                }
            }
            case 0 -> { // SPHERE
                double r = e.scale * (1 + 0.08 * Math.sin(t * 0.7));
                if(fuga && com.cursedtech.client.render.FireRenderEngine.sphere(p,m,e.pos,r,prog,alpha,cam.distanceTo(e.pos))) break;
                if (e.profile.gojo()
                    && com.cursedtech.client.render.CursedRenderEngine.orb(p,m,e.pos,e.profile,r,col,alpha,cam.distanceTo(e.pos))) break;
                VertexConsumer vc = glow(p);
                FxDraw.sphere(vc, m, e.pos, r * 0.45, ClientUtil.argb(white, 0.9f * alpha), Math.max(4, 8 / lod), Math.max(6, 14 / lod), -Math.PI / 2, true);
                FxDraw.sphereFresnel(vc, m, e.pos, r, col, 0.15f * alpha, 0.7f * alpha, 1.6, cam, Math.max(4, 10 / lod), Math.max(8, 18 / lod), -Math.PI / 2);
                FxDraw.sphere(vc, m, e.pos, r * 1.5, ClientUtil.argb(col, 0.12f * alpha), Math.max(4, 10 / lod), Math.max(8, 18 / lod), -Math.PI / 2, true);
                double rr = r * 1.9;
                double a = t * 0.25;
                Vec3d axis = new Vec3d(Math.cos(a), 0.6, Math.sin(a)).normalize();
                FxDraw.slash(vc, m, e.pos, axis, rr, r * 0.25, t * 0.3, 1.0, ClientUtil.argb(col, 0.0f), ClientUtil.argb(white, 0.5f * alpha));
            }
            case 1 -> { // RING shockwave
                double ease = 1 - Math.pow(1 - prog, 3);
                double r = e.scale * ease;
                double w = 0.25 + 0.9 * (1 - prog);
                if(fuga) com.cursedtech.client.render.FireRenderEngine.shock(p,m,e.pos,r,1-prog,cam.distanceTo(e.pos));
                if (e.profile.gojo()) {
                    float opacity = e.profile == EffectProfile.BLUE ? .46f : e.profile == EffectProfile.RED ? .8f : 1f;
                    double spread = e.profile == EffectProfile.BLUE ? r*.78 : r;
                    com.cursedtech.client.render.CursedRenderEngine.shock(p,m,e.pos,e.profile,spread,col,
                        opacity*(1-prog),cam.distanceTo(e.pos));
                    if (accents && e.profile != EffectProfile.BLUE && r > .1)
                        TechniqueAccents.burst(dark(p), m, e.pos, e.dir, e.profile, r, prog, lod);
                }
                VertexConsumer vc = glow(p);
                float remaining = 1 - prog;
                FxDraw.ring(vc, m, e.pos, Math.max(0, r - w), r, ClientUtil.argb(col, 0f), ClientUtil.argb(white, 0.8f * remaining), 48 / lod);
                FxDraw.ring(vc, m, e.pos.add(0, 0.05, 0), Math.max(0, r * 0.6 - w), r * 0.6, ClientUtil.argb(col, 0f), ClientUtil.argb(col, 0.5f * remaining), 32 / lod);
                if (lod < 3 && r > 0.1 && prog < 0.65f) {
                    double height = Math.min(1.2, e.scale * 0.24) * remaining * Math.sin(Math.PI * prog);
                    FxDraw.cylinder(vc, m, e.pos, r, r * 0.96, height, ClientUtil.argb(col, 0.32f * remaining), ClientUtil.argb(col, 0f), 32);
                }
            }
            case 3 -> { // BEAM
                double len = e.scale;
                float a = 1 - prog;
                VertexConsumer vc = glow(p);
                FxDraw.beam(vc, m, e.pos, e.dir, len, 0.05 + 0.4 * a, 0.02, ClientUtil.argb(white, 0.95f * a), ClientUtil.argb(col, 0.2f * a));
                FxDraw.beam(vc, m, e.pos, e.dir, len, 0.4 + 1.2 * a, 0.05, ClientUtil.argb(col, 0.35f * a), ClientUtil.argb(col, 0f));
                if (len > 2 && e.dir.lengthSquared() > 1.0E-6) {
                    Vec3d forward = e.dir.normalize();
                    for (int i = 0; i < 3; i++) {
                        double offset = (0.18 + i * 0.24) * len;
                        double radius = (0.9 - i * 0.2) * (0.65 + 0.55 * prog);
                        FxDraw.slash(vc, m, e.pos.add(forward.multiply(offset)), forward, radius, radius * 0.18,
                            t * 0.42 + i * 2.4, 0.7, ClientUtil.argb(white, 0.32f * a), ClientUtil.argb(col, 0f));
                    }
                }
            }
            case Fx.DISMANTLE_CUT, Fx.CLEAVE_CUT -> {
                boolean heavy=e.type==Fx.CLEAVE_CUT;
                if(com.cursedtech.client.render.SlashRenderEngine.closeCut(p,m,e.pos,e.dir,e.scale,prog,heavy,e.seed)) break;
                FxDraw.slash(glow(p),m,e.pos,e.dir,e.scale*.72,e.scale*(heavy?.13:.055),e.roll,
                    Math.min(1,prog*4),ClientUtil.argb(0xFFF0E8,1-prog),ClientUtil.argb(col,0));
            }
            case Fx.WORLD_SLASH_CHARGE -> {
                TechniqueAccents.aim(dark(p),m,e.pos,e.dir,prog);
                if(com.cursedtech.client.render.SlashRenderEngine.charge(p,m,e.pos,e.dir,e.scale,prog)) break;
                // Low/Iris fallback is also a narrow cut, never a sphere.
                double sweep=Math.min(1,prog*2.7);
                FxDraw.slash(glow(p),m,e.pos,e.dir,e.scale*.65,e.scale*.055,.65,sweep,
                    ClientUtil.argb(0xF5E9FF,.75f*alpha),ClientUtil.argb(col,0f));
            }
            case Fx.WIDE_BEAM -> {
                if (e.dir.lengthSquared() < 1.0E-6) return;
                if (e.profile == EffectProfile.WORLD_CUT && com.cursedtech.client.render.SlashRenderEngine.worldCut(
                    p,m,e.pos,e.dir,e.scale,t,prog,cam,lod)) break;
                VertexConsumer vc = glow(p);
                Vec3d end = e.pos.add(e.dir);
                float remaining = 1 - prog;
                FxDraw.tube(vc, m, e.pos, end, e.scale, ClientUtil.argb(col, 0.16f * remaining));
                FxDraw.beam(vc, m, e.pos, e.dir, e.dir.length(), e.scale * 0.45, e.scale * 0.28,
                    ClientUtil.argb(col, 0.56f * remaining), ClientUtil.argb(col, 0.34f * remaining));
                FxDraw.beam(vc, m, e.pos, e.dir, e.dir.length(), e.scale * 0.11, e.scale * 0.08,
                    ClientUtil.argb(white, 0.93f * remaining), ClientUtil.argb(white, 0.74f * remaining));
                FxDraw.slash(vc, m, end, e.dir, e.scale, e.scale * 0.22, t * 0.55, Math.min(1, 0.5 + 2 * prog),
                    ClientUtil.argb(white, 0.6f * remaining), ClientUtil.argb(col, 0f));
            }
            case 4 -> { // SLASH
                double sweep = Math.min(1.0, t / (e.duration * 0.35));
                float a = 1 - prog * prog;
                FxDraw.slash(glow(p), m, e.pos, e.dir, e.scale, e.scale * 0.22, e.roll, sweep, ClientUtil.argb(white, 0.95f * a), ClientUtil.argb(col, 0.2f * a));
                FxDraw.slash(dark(p), m, e.pos, e.dir, e.scale * 0.97, e.scale * 0.08, e.roll, sweep, ClientUtil.argb(0x000000, 0.7f * a), ClientUtil.argb(0x000000, 0.0f));
            }
            case 5 -> { // BOLTS (black flash)
                long seed = e.seed + (long) (t / 2);
                float a = 1 - prog;
                FxDraw.bolts(dark(p), m, e.pos, e.scale, seed, 0.09, ClientUtil.argb(0x000000, 0.95f * a), 7);
                FxDraw.bolts(glow(p), m, e.pos, e.scale, seed, 0.28, ClientUtil.argb(col, 0.6f * a), 7);
                FxDraw.sphere(glow(p), m, e.pos, 0.6 + prog * 0.8, ClientUtil.argb(col, 0.5f * a), 6, 10, -Math.PI / 2, true);
            }
            case Fx.PILLAR -> {
                if (fuga && accents) TechniqueAccents.heat(dark(p),m,e.pos,e.scale,t,1-prog,lod);
                if(fuga && com.cursedtech.client.render.FireRenderEngine.plume(p,m,e.pos,e.scale,t,prog,alpha,cam.distanceTo(e.pos),lod)) break;
                double h = e.scale * 4 * Math.min(1f, t / 5f);
                double r = e.scale * (0.5 + prog * 0.4);
                VertexConsumer vc = glow(p);
                FxDraw.cylinder(vc, m, e.pos, r * 0.5, r * 0.3, h * 1.2, ClientUtil.argb(white, 0.8f * alpha), ClientUtil.argb(col, 0f), 16);
                FxDraw.cylinder(vc, m, e.pos, r, r * 0.6, h, ClientUtil.argb(col, 0.5f * alpha), ClientUtil.argb(col, 0f), 20);
                FxDraw.ring(vc, m, e.pos.add(0, 0.05, 0), r, r * 2.2, ClientUtil.argb(col, 0.6f * alpha), ClientUtil.argb(col, 0f), 24);
            }
            case 10 -> { // SPIRAL into center
                if (accents && e.profile == EffectProfile.BLUE) TechniqueAccents.converge(dark(p),m,e.pos,e.scale,t,alpha,lod);
                if (e.profile == EffectProfile.BLUE && com.cursedtech.client.render.CursedRenderEngine.blueVortex(p,m,e.pos,e.scale,t,alpha,lod)) break;
                VertexConsumer vc = glow(p);
                for (int arm = 0; arm < 5; arm += lod) {
                    Vec3d prev = null;
                    for (int s = 0; s <= 14; s += lod) {
                        double f = s / 14.0;
                        double rr = e.scale * (1 - f);
                        double ang = arm * Math.PI * 2 / 5 + f * 4 - t * 0.35;
                        Vec3d pt = e.pos.add(Math.cos(ang) * rr, Math.sin(ang * 0.7 + arm) * rr * 0.35, Math.sin(ang) * rr);
                        if (prev != null) {
                            Vec3d d = pt.subtract(prev);
                            FxDraw.beam(vc, m, prev, d, d.length(), 0.04 + 0.12 * f, 0.04 + 0.12 * f, ClientUtil.argb(col, 0.55f * alpha * (float) f), ClientUtil.argb(white, 0.7f * alpha * (float) f));
                            if ((s + arm + (int) (t * 0.7)) % 7 == 0) {
                                FxDraw.beam(vc, m, pt, e.pos.subtract(pt), 0.16 + 0.38 * f, 0.04, 0.008,
                                    ClientUtil.argb(white, 0.58f * alpha), ClientUtil.argb(col, 0f));
                            }
                        }
                        prev = pt;
                    }
                }
            }
            case RIPPLE -> { // ring spreading across a barrier from the point of impact
                Vec3d n = e.dir.lengthSquared() < 1.0E-6 ? new Vec3d(0, 1, 0) : e.dir.normalize();
                double ease = 1 - Math.pow(1 - prog, 2);
                double th = 0.04 + 0.55 * ease;
                float a = 1 - prog;
                int rc = ClientUtil.mix(col, 0xFFFFFF, 0.35f);
                VertexConsumer vc = glow(p);
                FxDraw.capRing(vc, m, e.pos, e.scale * 1.012, n, Math.max(0, th - 0.09), th, ClientUtil.argb(rc, 0f), ClientUtil.argb(white, 0.9f * a), 36);
                if (prog < 0.4f) {
                    FxDraw.capRing(vc, m, e.pos, e.scale * 1.014, n, 0, 0.06 + th * 0.3, ClientUtil.argb(0xFFFFFF, 0.7f * (1 - prog / 0.4f)), ClientUtil.argb(white, 0f), 18);
                }
            }
            case 12 -> { // BOLT: jagged lightning arc from pos to pos + dir (Nue strikes)
                long seed = e.seed + (long) (t / 1.5f);
                float a = 1 - prog;
                Vec3d end = e.pos.add(e.dir);
                if(e.profile == EffectProfile.NUE && com.cursedtech.client.render.ShadowRenderEngine.bolt(p,m,e.pos,end,e.scale,prog,a,cam,lod,seed))break;
                FxDraw.bolt(glow(p), m, e.pos, end, seed, e.scale * 2.6, ClientUtil.argb(col, 0.45f * a), cam, 0.35);
                FxDraw.bolt(glow(p), m, e.pos, end, seed, e.scale, ClientUtil.argb(white, 0.95f * a), cam, 0.35);
                FxDraw.sphere(glow(p), m, end, 0.25 + 0.5 * prog, ClientUtil.argb(white, 0.6f * a), 6, 10, -Math.PI / 2, true);
            }
            default -> {}
        }
    }
}
