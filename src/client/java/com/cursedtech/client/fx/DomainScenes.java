package com.cursedtech.client.fx;

import com.cursedtech.client.ClientUtil;
import com.cursedtech.domain.SwordLayout;
import com.cursedtech.domain.CoffinRules;
import com.cursedtech.client.render.RenderQuality;
import com.cursedtech.client.render.RenderBudget;
import com.cursedtech.client.render.GardenSurface;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

import java.util.Random;

/** Client-only scenery in the server's domain sphere. All coordinates are relative to the cast point. */
final class DomainScenes {
    static final int COLLAPSE_TICKS = 32;
    private static final float OPEN_TICKS = 24f;
    static final int VOID = 0;
    static final int SHRINE = ShrineVisualRules.TYPE;
    static final int GARDEN = 2;
    static final int SWORDS = 3;
    static final int COFFIN = CoffinRules.TYPE_ID;
    private static final double TAU = Math.PI * 2;
    private static final double GOLDEN_ANGLE = 2.399963229728653;
    private static final float[] SHRINE_EDGE_FAR = ShrineVisualRules.buildBoundary(false);
    private static final float[] SHRINE_EDGE_NEAR = ShrineVisualRules.buildBoundary(true);

    private DomainScenes() {}

    /** Only closed interiors supply a full replacement for terrain, sky and block entities. */
    static boolean replacesTerrain(int kind, boolean collapsing, double cameraDistanceSquared, double radius) {
        return !collapsing && (kind == VOID || kind == SWORDS)
            && radius > 0 && cameraDistanceSquared < radius * radius;
    }

    record Frame(Vec3d center, double radius, int kind, int color, float time, float collapse,
                 float waveAge, int waveIndex, float heading, long seed, float hitFlash, float hp, boolean briefVoid) {
        private float revealTicks() { return briefVoid ? 1.35f : OPEN_TICKS; }

        float open() {
            return ease(time / revealTicks());
        }

        float openingCue(float delay) {
            float opening = revealTicks();
            float offset = briefVoid ? delay * .06f : delay;
            if (collapse >= 0 || time <= offset || time >= opening) return 0f;
            return (float) Math.sin(Math.PI * (time - offset) / (opening - offset));
        }

        float decay() {
            return clamp(collapse / (briefVoid ? 6f : COLLAPSE_TICKS));
        }

        float presence() {
            return open() * (1f - ease(decay()));
        }

        boolean visible(Vec3d camera) {
            double range = radius + 76;
            return radius > 0 && center.squaredDistanceTo(camera) < range * range;
        }

        boolean contains(Vec3d camera) {
            return center.squaredDistanceTo(camera) < radius * radius;
        }

        float wave() {
            return collapse >= 0 ? 0f : 1f - clamp(waveAge / 5f);
        }

        int accent() {
            return switch (kind) {
                case VOID -> 0x8BC6FF;
                case SHRINE -> 0xE13B49;
                case GARDEN -> 0xA283F2;
                default -> color;
            };
        }
    }

    static void shell(Frame scene, VertexConsumer vertices, Matrix4f matrix) {
        if (scene.kind == GARDEN) return;
        if (scene.kind == SHRINE) return; // Malevolent Shrine is an OPEN domain, not an opaque dome.
        if (scene.kind == COFFIN) {
            CoffinScenery.shell(vertices, matrix, scene.center, scene.radius, scene.time, scene.hitFlash,
                scene.seed, coffinDetail(scene));
            return;
        }
        boolean near = scene.visible(Vec3d.ZERO);
        FxDraw.sphere(vertices, matrix, scene.center, scene.radius, 0xFF000000,
            near ? 24 : 12, near ? 64 : 32, -Math.PI / 2, false);
        if (scene.kind == VOID && scene.contains(Vec3d.ZERO)) {
            VoidVortex.core(scene, vertices, matrix);
        }
    }

    static void solids(Frame scene, VertexConsumer vertices, Matrix4f matrix) {
        float appear = scene.presence();
        if (appear < 0.025f || scene.kind == VOID) return;
        Matrix4f local = new Matrix4f(matrix).translate((float) scene.center.x, (float) scene.center.y, (float) scene.center.z);
        switch (scene.kind) {
            case GARDEN -> gardenModels(new Mesh(vertices, local), scene);
            case SWORDS -> swordField(new Mesh(vertices, local), scene);
        }
    }

    static void shade(Frame scene, VertexConsumer vertices, Matrix4f matrix) {
        float appear = scene.presence();
        if (appear < 0.015f) return;
        double radius = scene.radius * (0.14 + 0.86 * scene.open()) * (1 - 0.32 * scene.decay());
        switch (scene.kind) {
            case VOID -> {}
            case SHRINE -> {
                shrineCuts(vertices, matrix, scene, false);
            }
            case GARDEN -> GardenSurface.draw(vertices, matrix, scene.center, radius, appear, scene.time, false);
            case SWORDS -> floor(vertices, matrix, scene, radius * 0.94, 0x3B173A, 0x945A82, 0.48f, 0.15);
            case COFFIN -> {
                if (scene.collapse < 0 && scene.contains(Vec3d.ZERO)) {
                    float density = RenderQuality.particles() * RenderBudget.detail() * (coffinDetail(scene) ? 1f : .28f);
                    CoffinScenery.falls(vertices, matrix, scene.center, scene.radius, scene.time, appear, scene.seed, density);
                }
            }
        }
    }

    static void glow(Frame scene, VertexConsumer vertices, Matrix4f matrix, Vec3d camera, boolean enhancedVoid) {
        float appear = scene.presence();
        float decay = scene.decay();
        int accent = scene.accent();
        int bright = ClientUtil.mix(accent, 0xFFF2EC, 0.62f);
        double radius = scene.radius * (0.14 + 0.86 * scene.open());
        if (scene.kind == SHRINE && (scene.collapse < 0 || appear > 0.015f)) {
            if (scene.collapse < 0) shrineDamageBoundary(vertices, matrix, scene);
            openBoundary(vertices, matrix, scene, radius, accent, bright);
        } else if (scene.kind != GARDEN && ((scene.kind != VOID && scene.kind != SWORDS) || !scene.contains(camera))
            && (scene.collapse < 0 || appear > 0.015f)) {
            boundary(vertices, matrix, scene, camera, scene.radius, accent, bright);
        }
        if (appear > 0.015f) {
            switch (scene.kind) {
                case VOID -> voidLight(vertices, matrix, scene, camera, radius, enhancedVoid);
                case COFFIN -> {
                    if (scene.collapse < 0 && scene.contains(camera))
                        CoffinScenery.streams(vertices, matrix, scene.center, scene.radius,
                            scene.time, appear, scene.wave(), scene.seed, coffinDetail(scene));
                }
                case SHRINE -> {
                    shrineAsh(vertices,matrix,scene,camera);
                    shrineCuts(vertices, matrix, scene, true);
                }
                case GARDEN -> {
                    if(!enhancedVoid){
                        shadowFumes(vertices, matrix, scene, radius);
                    }
                }
                case SWORDS -> {
                    swordSeals(vertices, matrix, scene);
                    if(!enhancedVoid){
                        ripples(vertices, matrix, scene, radius * 0.91, 0xF0AACC, 2, 0.07);
                        swordThreads(vertices, matrix, scene, radius);
                    }
                }
            }
            if (scene.kind != SHRINE && scene.kind != GARDEN && scene.contains(camera) && scene.wave() > 0) {
                fieldPulse(vertices, matrix, scene, bright);
            }
        }
        if (scene.kind != GARDEN && scene.kind != SHRINE && scene.collapse >= 0 && decay < 1) {
            float opacity = 1 - decay;
            FxDraw.shards(vertices, matrix, scene.center, radius, scene.seed, scene.collapse,
                rgb(bright, opacity * 0.65f), rgb(accent, opacity * 0.24f));
            double retreat = radius * (1 - decay * 0.70);
            FxDraw.ring(vertices, matrix, scene.center.add(0, 0.12, 0), Math.max(0, retreat - 0.65), retreat,
                rgb(accent, 0), rgb(bright, opacity * 0.65f), 56);
        }
    }

    private static boolean coffinDetail(Frame scene) {
        double range = scene.radius + 22;
        return RenderQuality.current() != RenderQuality.LOW && RenderBudget.detail() > .55f
            && scene.center.lengthSquared() < range * range;
    }

    /** The same beat that runs server-side sure-hit damage briefly lights each closed field. */
    private static void fieldPulse(VertexConsumer vc, Matrix4f m, Frame scene, int bright) {
        double advance = 1 - scene.wave();
        double radius = scene.radius * scene.open() * switch (scene.kind) {
            case VOID -> 0.88 - advance * 0.66;
            default -> 0.28 + advance * 0.59;
        };
        Vec3d at = scene.center.add(0, switch (scene.kind) {
            case VOID -> 1.8 + advance * 0.8;
            default -> 0.9 + advance * 0.40;
        }, 0);
        float opacity = 0.38f * scene.wave() * scene.presence();
        FxDraw.ring(vc, m, at, Math.max(0, radius - 0.23), radius,
            rgb(scene.accent(), 0), rgb(bright, opacity), 32);
    }

    /** Open from either side. The dashed guide stays on the server radius from the first tick. */
    private static void shrineDamageBoundary(VertexConsumer vertices, Matrix4f matrix, Frame scene) {
        var quality = com.cursedtech.client.render.RenderQuality.current();
        float[] mesh = scene.center.lengthSquared() < 60 * 60 && quality.ordinal() >= 2
            ? SHRINE_EDGE_NEAR : SHRINE_EDGE_FAR;
        int color = rgb(0xFF594F, .68f + .20f * scene.wave());
        float r = (float) scene.radius, x = (float) scene.center.x, y = (float) scene.center.y, z = (float) scene.center.z;
        for (int i = 0; i < mesh.length; i += 12) {
            shrineEdgeVertex(vertices, matrix, mesh, i, r, x, y, z, color);
            shrineEdgeVertex(vertices, matrix, mesh, i + 3, r, x, y, z, color);
            shrineEdgeVertex(vertices, matrix, mesh, i + 6, r, x, y, z, color);
            shrineEdgeVertex(vertices, matrix, mesh, i + 9, r, x, y, z, color);
            // The vanilla glow layer can cull, so the guide is explicitly double sided.
            shrineEdgeVertex(vertices, matrix, mesh, i, r, x, y, z, color);
            shrineEdgeVertex(vertices, matrix, mesh, i + 9, r, x, y, z, color);
            shrineEdgeVertex(vertices, matrix, mesh, i + 6, r, x, y, z, color);
            shrineEdgeVertex(vertices, matrix, mesh, i + 3, r, x, y, z, color);
        }
    }

    private static void shrineEdgeVertex(VertexConsumer v, Matrix4f m, float[] mesh, int i, float r,
                                         float x, float y, float z, int color) {
        v.vertex(m, x + r * mesh[i], y + r * mesh[i + 1], z + r * mesh[i + 2]);
        ClientUtil.color(v, color);
    }

    /** The expanding runes are decoration; the dashed sphere above is the actual damage boundary. */
    private static void openBoundary(VertexConsumer vc, Matrix4f m, Frame scene,
                                      double radius, int accent, int bright) {
        float presence = scene.presence();
        // An open field disperses rather than shedding fragments of a nonexistent wall.
        radius *= 0.965 * (1 - 0.24 * ease(scene.decay()));
        float pulse = Math.max(scene.wave(), (float) (0.5 + 0.5 * Math.sin(scene.time * 0.19)));
        float reveal = scene.openingCue(5);
        Vec3d ground = scene.center.add(0, 0.12, 0);
        FxDraw.ring(vc, m, ground, Math.max(0, radius - 0.28), radius + 0.04,
            rgb(accent, 0), rgb(bright, presence * (0.28f + pulse * 0.17f + reveal * 0.15f)), 96);
        FxDraw.runeBand(vc, m, scene.center, radius * 0.965, 0.055, 0.13,
            scene.time * 0.006, 48, scene.seed, rgb(bright, presence * 0.34f));
        for (int i = 0; i < 8; i++) {
            double angle = TAU * i / 8.0 + scene.time * 0.0015;
            Vec3d marker = scene.center.add(Math.cos(angle) * radius, 0.18,
                Math.sin(angle) * radius);
            FxDraw.ring(vc, m, marker, 0.075, 0.19, rgb(accent, 0),
                rgb(bright, presence * (0.30f + pulse * 0.16f + reveal * 0.20f)), 16);
        }
    }

    private static void boundary(VertexConsumer vc, Matrix4f m, Frame scene, Vec3d camera,
                                 double radius, int accent, int bright) {
        float presence = scene.presence();
        float edgePresence = scene.collapse < 0 ? Math.max(0.22f, presence) : presence;
        boolean inside = scene.contains(camera);
        double detailRadius = radius * (inside ? 0.991 : 1.009);

        // Put the thin accents on the viewer's side of the opaque shell.
        int seams = switch (scene.kind) {
            case VOID -> 5;
            case SHRINE -> 8;
            case GARDEN -> 6;
            default -> 7;
        };
        for (int i = 0; i < seams; i++) {
            double longitude = TAU * i / seams + scene.time * 0.002;
            FxDraw.meridian(vc, m, scene.center, detailRadius, longitude, scene.open(), 0.055,
                rgb(accent, (0.21f + scene.hitFlash * 0.26f) * presence));
        }
        Vec3d equator = scene.center.add(0, 0.065, 0);
        FxDraw.ring(vc, m, equator, Math.max(0, detailRadius - 0.24), detailRadius,
            rgb(accent, 0), rgb(bright, edgePresence * 0.72f), 64);
        FxDraw.runeBand(vc, m, scene.center, detailRadius, 0.09, 0.138, scene.time * 0.004,
            seams * 3, scene.seed, rgb(bright, presence * 0.32f));
        int cracks = (int) ((1f - scene.hp) * 21);
        if (cracks > 0) {
            FxDraw.cracks(vc, m, scene.center, detailRadius, scene.seed, cracks, 0.052,
                rgb(bright, (0.62f + scene.hitFlash * 0.28f) * presence));
        }
        float reveal = scene.openingCue(scene.kind == GARDEN ? 6 : 2);
        if (reveal > 0) {
            double advance = detailRadius * (0.1 + 0.90 * scene.open());
            double height = switch (scene.kind) {
                case VOID -> -1f + scene.open() * 2.8;
                case GARDEN -> 0.09;
                default -> 0.08 + scene.open() * 0.9;
            };
            FxDraw.ring(vc, m, scene.center.add(0, height, 0), Math.max(0, advance - 0.7), advance,
                rgb(accent, 0f), rgb(bright, reveal * 0.60f), 48);
        }
    }

    private static void floor(VertexConsumer vc, Matrix4f m, Frame scene, double radius, int deep, int edge,
                              float alpha, double turbulence) {
        int sectors = 40;
        int bands = 6;
        Vec3d origin = scene.center.add(0, 0.023, 0);
        Vec3d[] inner = new Vec3d[sectors + 1];
        Vec3d[] outer = new Vec3d[sectors + 1];
        int[] innerColors = new int[sectors + 1];
        int[] outerColors = new int[sectors + 1];
        float presence = scene.presence();
        for (int j = 0; j <= sectors; j++) {
            inner[j] = origin;
            innerColors[j] = rgb(deep, alpha * presence);
        }
        for (int band = 1; band <= bands; band++) {
            double f = band / (double) bands;
            for (int j = 0; j <= sectors; j++) {
                double a = TAU * j / sectors;
                double wave = Math.sin(a * 4 + band * 1.12 - scene.time * 0.16)
                    * Math.cos(a * 3 - band * 0.67 + scene.time * 0.09);
                double waveRadius = Math.min(scene.radius, radius * f * (1 + turbulence * 0.17 * wave));
                double y = turbulence * (0.24 + wave * 0.23) * Math.sin(Math.PI * f);
                outer[j] = origin.add(polar(waveRadius, a, y));
                int tint = ClientUtil.mix(deep, edge, (float) ((0.22 + 0.18 * wave) * f));
                float opacity = band == bands ? 0f : (float) (alpha * presence * (1 - f * 0.36 + wave * 0.10));
                outerColors[j] = rgb(tint, opacity);
            }
            for (int j = 0; j < sectors; j++) {
                FxDraw.v(vc, m, inner[j], innerColors[j]);
                FxDraw.v(vc, m, inner[j + 1], innerColors[j + 1]);
                FxDraw.v(vc, m, outer[j + 1], outerColors[j + 1]);
                FxDraw.v(vc, m, outer[j], outerColors[j]);
            }
            Vec3d[] positions = inner;
            inner = outer;
            outer = positions;
            int[] colors = innerColors;
            innerColors = outerColors;
            outerColors = colors;
        }
    }

    private static void ripples(VertexConsumer vc, Matrix4f m, Frame scene, double radius, int accent,
                                int count, double warp) {
        float wave = scene.kind == SHRINE ? scene.wave() : 0;
        float presence = scene.presence();
        for (int i = 0; i < count; i++) {
            double f = (i / (double) count + scene.time * (scene.kind == SHRINE ? 0.027 : 0.013)) % 1;
            double r = radius * (0.12 + 0.83 * f);
            float opacity = (float) Math.sin(Math.PI * f) * presence * (0.29f + wave * 0.36f);
            int outer = rgb(accent, opacity);
            int inner = rgb(accent, 0f);
            for (int j = 0; j < 36; j++) {
                double a = TAU * j / 36;
                double b = TAU * (j + 1) / 36;
                Vec3d p = ripplePoint(scene, r, warp, i, a);
                Vec3d q = ripplePoint(scene, r, warp, i, b);
                Vec3d u = p.subtract(polar(0.20 + 0.21 * wave, a, 0));
                Vec3d v = q.subtract(polar(0.20 + 0.21 * wave, b, 0));
                FxDraw.quad(vc, m, u, v, q, p, inner, outer, true);
            }
        }
    }

    private static Vec3d ripplePoint(Frame scene, double radius, double warp, int layer, double angle) {
        double shift = Math.sin(angle * 5 - scene.time * 0.16 + layer) * warp;
        double lift = 0.14 + 0.09 * Math.cos(angle * 3 + layer + scene.time * 0.12);
        return scene.center.add(polar(Math.min(scene.radius * 0.98, radius * (1 + shift)), angle, lift));
    }

    private static void voidLight(VertexConsumer vc, Matrix4f m, Frame scene, Vec3d camera, double radius, boolean enhanced) {
        if (!scene.contains(camera)) return;
        float presence = scene.presence();
        Random stars = new Random(scene.seed);
        for (int layer = 0; layer < 3; layer++) {
            int count = enhanced ? 4 + layer * 4 : 12 + layer * 9;
            double shell = radius * (0.40 + 0.23 * layer);
            for (int i = 0; i < count; i++) {
                double a = stars.nextDouble() * TAU + scene.time * (0.006 - layer * 0.0015);
                double lat = Math.asin(stars.nextDouble() * 2.0 - 1.0);
                double spread = (0.80 + stars.nextDouble() * 0.20) * shell;
                Vec3d point = scene.center.add(polar(spread * Math.cos(lat), a, spread * Math.sin(lat)));
                float near = clamp((float) (point.distanceTo(camera) / 3));
                float twinkle = (float) (0.67 + 0.33 * Math.sin(scene.time * 0.18 + i * 1.43));
                int color = rgb(layer == 1 ? 0x9B9FFF : 0xC9F4FF, near * twinkle * presence * 0.73f);
                double size = 0.054 + layer * 0.014 + stars.nextDouble() * 0.043;
                star(vc, m, camera, point, size * near, color);
            }
        }
        if (scene.collapse < 0) VoidVortex.glow(scene, vc, m, enhanced);
    }

    private static void star(VertexConsumer vc, Matrix4f m, Vec3d camera, Vec3d point, double size, int color) {
        if (size < 0.01) return;
        Vec3d n = camera.subtract(point).normalize();
        Vec3d right = FxDraw.perp(n).multiply(size);
        Vec3d up = n.crossProduct(right).multiply(1.55);
        FxDraw.quad(vc, m, point.subtract(up), point.add(right), point.add(up), point.subtract(right), color, color, true);
    }

    private static void shrineAsh(VertexConsumer vc,Matrix4f m,Frame scene,Vec3d camera){
        if(!scene.contains(camera))return;
        int q=com.cursedtech.client.render.RenderQuality.current().ordinal();
        int count=(int)(com.cursedtech.client.render.RenderQuality.particles()
            * com.cursedtech.client.render.RenderBudget.decoration(q == 0 ? 8 : 24+q*18,0));
        Random rnd=new Random(scene.seed^0x7F413BA5L);
        for(int i=0;i<count;i++){
            double a=rnd.nextDouble()*TAU+scene.time*.004;
            double r=scene.radius*(.18+.65*Math.sqrt(rnd.nextDouble()));
            double phase=(rnd.nextDouble()+scene.time*(.0025+.0015*(i%3)))%1;
            double y=(phase-.50)*scene.radius*.78;
            Vec3d pt=scene.center.add(polar(r,a,y));
            if(pt.squaredDistanceTo(scene.center)>scene.radius*scene.radius*.88)continue;
            float fade=(float)Math.sin(phase*Math.PI)*scene.presence()*clamp((float)(pt.distanceTo(camera)/3));
            Vec3d drift=new Vec3d(.35*Math.cos(a+.6),.85,.35*Math.sin(a+.6));
            double len=.13+.33*rnd.nextDouble();
            int col=i%5==0?0xFFB788:i%3==0?0xD43B39:0x9B4A46;
            FxDraw.beam(vc,m,pt,drift,len,.018+.022*rnd.nextDouble(),.002,rgb(col,fade*.64f),rgb(col,0));
        }
    }

    private static void shrineCuts(VertexConsumer vc, Matrix4f m, Frame scene, boolean glow) {
        float wave = scene.wave() * scene.presence();
        if (wave <= 0) return;
        double phase = scene.waveAge() / 5.0;
        double radius = scene.radius * (0.20 + phase * 0.38);
        double waveIndex = scene.waveIndex;
        int count=com.cursedtech.client.render.RenderQuality.current().ordinal()>=2?7:4;
        for (int i = 0; i < count; i++) {
            double a = waveIndex * GOLDEN_ANGLE + i * TAU / count;
            Vec3d c = scene.center.add(polar(scene.radius * (0.08 + i * 0.025), a, -2.5 + i * 1.12));
            Vec3d plane = polar(1, a, 0.18 + i * 0.37).normalize();
            int edge = rgb(glow ? 0xFFE0DC : 0x080005, wave * (glow ? 0.86f : 0.78f));
            int core = rgb(glow ? 0xCC182A : 0x3B0712, wave * (glow ? 0.19f : 0.34f));
            FxDraw.slash(vc, m, c, plane, radius, glow ? 0.12 : 0.26, a * 0.66 + 0.4, 0.43 + phase * 0.57, edge, core);
        }
    }

    private static void gardenModels(Mesh ground, Frame scene) {
        for (int i = 0; i < 12; i++) {
            double phase = scene.time * 0.057 + i * 1.87;
            float lift = ease((float) (0.55 + 0.49 * Math.sin(phase))) * scene.presence();
            if (lift < 0.055f) continue;
            double a = i * GOLDEN_ANGLE + 0.35;
            double radius = scene.radius * (0.36 + i % 4 * 0.12) * scene.open();
            Vec3d point = polar(radius, a, -0.11);
            double floor = GardenSurface.height(scene.center, point.x, point.z);
            if (!Double.isFinite(floor)) continue;
            point = point.add(0, floor, 0);
            Mesh shape = ground.transform(new Matrix4f().translate((float) point.x, (float) point.y, (float) point.z)
                .rotateY((float) (-a + Math.PI * 0.5)).scale(1, lift, 1));
            if (i % 4 == 0) {
                shadowDog(shape);
            } else if (i % 4 == 1) {
                shadowBird(shape, phase);
            } else {
                for (int j = 0; j < 4; j++) {
                    double angle = TAU * j / 4 + phase * 0.34;
                    double height = 0.73 + j * 0.28;
                    var base = polar(0.28, angle, 0);
                    shape.horn(new Vec3d[]{base, polar(0.48, angle, height * 0.42), polar(0.72, angle, height),
                        polar(0.50, angle, height + 0.48)}, 0.22, Material.INK, 0xB18BF1);
                }
            }
        }
    }

    private static void shadowDog(Mesh m) {
        int violet = 0xC190F8;
        m.box(0, 0.99, -0.17, 0.74, 0.60, 1.58, Material.INK, violet);
        m.box(0, 1.44, 0.62, 0.58, 0.64, 0.70, Material.INK, 0xE7BCFF);
        m.box(0, 1.34, 1.04, 0.44, 0.31, 0.46, Material.INK, violet);
        m.horn(new Vec3d[]{pos(0, 1.05, -0.87), pos(0, 1.17, -1.23), pos(0.14, 1.68, -1.66)}, 0.16,
            Material.INK, violet);
        for (int side : new int[]{-1, 1}) {
            m.horn(new Vec3d[]{pos(side * 0.20, 1.58, 0.64), pos(side * 0.25, 1.89, 0.59),
                pos(side * 0.38, 2.19, 0.48)}, 0.17, Material.INK, 0xFFE5FF);
            m.box(side * 0.20, 1.53, 0.981, 0.10, 0.07, 0.025, Material.METAL, 0xE1B3FF);
            for (double z : new double[]{-0.68, 0.46}) {
                m.line(pos(side * 0.26, 0.94, z), pos(side * 0.29, 0.12, z + 0.20), 0.12, Material.INK, violet);
            }
        }
    }

    private static void shadowBird(Mesh m, double phase) {
        int purple = 0xBA90F2;
        m.line(pos(0, 0, -0.91), pos(0, 1.54, -0.33), 0.28, Material.INK, purple);
        m.box(0, 1.67, 0.02, 0.48, 0.43, 1.05, Material.INK, 0xCA9BF2);
        m.box(0, 1.88, 0.55, 0.37, 0.42, 0.42, Material.INK, 0xE5ABFF);
        m.horn(new Vec3d[]{pos(0, 1.84, 0.68), pos(0, 1.81, 0.99), pos(0, 1.65, 1.14)}, 0.13, Material.INK, 0xECCDFF);
        for (int side : new int[]{-1, 1}) {
            double flap = 0.29 * Math.sin(phase);
            Vec3d a = pos(side * 0.16, 1.77, 0.37);
            Vec3d b = pos(side * 0.91, 2.23 + flap * 0.4, 0.21);
            Vec3d c = pos(side * 2.18, 2.54 + flap, -0.17);
            Vec3d d = pos(side * 1.08, 1.70 + flap * 0.3, -0.74);
            m.face(a, b, c, d, Material.INK, 0xE5B2FF);
            m.line(a, b, 0.08, Material.INK, 0xFFF0FF);
            m.line(b, c, 0.065, Material.INK, 0xF9D4FF);
            for (int feather = 0; feather < 5; feather++) {
                double angle = (feather + 1) / 6.0;
                Vec3d root = c.lerp(d, angle);
                Vec3d tip = root.add(side * 0.21, -0.06 - angle * 0.20, -0.32 - angle * 0.21);
                m.face(root, root.lerp(d, 0.15).add(0, 0.08, 0.04), tip, tip, Material.INK, purple);
            }
        }
    }

    private static void shadowFumes(VertexConsumer vc, Matrix4f m, Frame scene, double radius) {
        for (int i = 0; i < 10; i++) {
            double phase = (scene.time * 0.024 + i * 0.618034) % 1;
            double a = GOLDEN_ANGLE * i - phase * 0.31;
            Vec3d offset = polar(radius * (0.23 + i % 4 * 0.15), a, phase * (1.6 + i % 5 * 0.46));
            double floor = GardenSurface.height(scene.center, offset.x, offset.z);
            if (!Double.isFinite(floor)) continue;
            Vec3d base = scene.center.add(offset.x, offset.y + floor, offset.z);
            int dark = rgb(0x5A3A9B, (float) Math.sin(phase * Math.PI) * scene.presence() * 0.42f);
            FxDraw.beam(vc, m, base, polar(0.34, a, 1), 0.44 + phase * 1.12, 0.19, 0.018, dark, rgb(0x947BF0, 0));
        }
    }

    /** SWORDS uses the spare DOME heading component as its three-bit drawn mask. */
    private static boolean swordDrawn(Frame scene, int index) {
        return SwordLayout.drawn((int) scene.heading, index);
    }

    private static void swordSeals(VertexConsumer vc, Matrix4f m, Frame scene) {
        if (scene.collapse >= 0) return;
        for (int i = 0; i < SwordLayout.OFFSETS.size(); ++i) {
            if (swordDrawn(scene, i)) continue;
            Vec3d base = scene.center.add(SwordLayout.OFFSETS.get(i)).add(0, .09, 0);
            float light = scene.presence() * (.72f + .18f * (float) Math.sin(scene.time * .18 + i * TAU / 3));
            int gold = rgb(0xFFCA5A, light);
            FxDraw.ring(vc, m, base, .60, .67, gold, rgb(0xFFF4BC, light), 24);
            FxDraw.ring(vc, m, base, .68, .94, gold, rgb(0xFF921C, 0), 24);
            Vec3d crest = base.add(0, 2.45 + .08 * Math.sin(scene.time * .14 + i), 0);
            FxDraw.beam(vc, m, crest, new Vec3d(0, 1, 0), .46, .10, .002, gold, rgb(0xFFF4BC, 0));
        }
    }

    private static void swordField(Mesh ground, Frame scene) {
        // Fixed interactive blades are never thinned or placed by the decorative LOD sampler.
        for (int i = 0; i < SwordLayout.OFFSETS.size(); ++i) {
            if (swordDrawn(scene, i)) continue;
            Vec3d point = SwordLayout.OFFSETS.get(i);
            float rise = ease(scene.time / 10f) * (1 - ease(scene.decay()));
            Mesh sword = ground.transform(new Matrix4f()
                .translate((float) point.x, .03f - (1 - rise) * 2.4f, (float) point.z)
                .rotateY((float) Math.atan2(point.x, point.z)).rotateZ(.04f));
            katana(sword, 4);
        }
        int quality=com.cursedtech.client.render.RenderQuality.current().ordinal();
        int count=quality>=3?72:quality>=2?52:30;
        if(scene.center.lengthSquared()>55*55)count=30;
        for (int i = 0; i < count; i++) {
            double a = GOLDEN_ANGLE * i;
            double spread = scene.radius * (0.16 + 0.72*Math.sqrt((i+.5)/count)) * scene.open();
            Vec3d point = polar(spread, a, 0.03);
            float rise = ease((scene.time - (i % 5) * 2f) / 22f) * (1 - ease(scene.decay()));
            if (rise < 0.04f) continue;
            float tilt = (float) (0.12 + 0.33 * Math.sin(i * 1.38));
            float size = (i % 6 == 0 ? 1.28f : 0.70f + (i % 5) * 0.115f);
            Mesh sword = ground.transform(new Matrix4f().translate((float) point.x, (float) point.y - (1 - rise) * 2.2f,
                (float) point.z).rotateY((float) (a * 0.72)).rotateZ(tilt).scale(size));
            katana(sword, i % 4);
        }
    }

    private static void katana(Mesh m, int trim) {
        boolean gold = trim == 4;
        int metal = gold ? 0xFFE392 : trim % 2 == 0 ? 0xE9DCFF : 0xADD7FF;
        Vec3d[] blade = {pos(-0.11, 1.66, 0), pos(0.095, 1.66, 0), pos(0.33, -0.14, 0), pos(0.16, 0.13, 0)};
        Vec3d spine = pos(-0.041, 1.64, 0.055);
        Vec3d tip = pos(0.24, 0.11, 0.039);
        m.face(blade[0], spine, tip, blade[3], Material.METAL, gold ? 0xCB8126 : 0xB78EC4);
        m.face(spine, blade[1], blade[2], tip, Material.METAL, metal);
        m.face(blade[3], blade[2], blade[1], blade[0], Material.METAL, metal);
        m.box(0, 1.70, 0, gold ? 0.84 : 0.48, 0.09, 0.30, Material.INSCRIPTION, gold ? 0xFFBD37 : 0xFFD1BE);
        m.box(0, 1.97, 0, 0.19, 0.53, 0.16, Material.CLOTH, gold ? 0xFFDF71 : trim % 2 == 0 ? 0xFF9DE2 : 0xCCAAFF);
        m.box(0, 2.23, 0, 0.21, 0.075, 0.178, Material.INSCRIPTION, gold ? 0xFFF3BD : 0xF5B9C1);
        for(int k=0;k<4;k++){
            double y=1.77+k*.115;
            m.box(0,y,0,.207,.038,.177,Material.CLOTH,trim%2==0?0x5D314C:0x392D53);
        }
        m.box(0,1.61,0,.23,.095,.105,Material.METAL,0xC8B2CD);
        m.horn(new Vec3d[]{pos(0.03, 2.23, 0), pos(0.26, 2.16, 0.07), pos(0.31, 1.90, 0.14),
            pos(0.46, 1.79, 0.12)}, 0.043, Material.CLOTH, gold ? 0xFFAD29 : 0xFFAFD4);
    }

    private static void swordThreads(VertexConsumer vc, Matrix4f m, Frame scene, double radius) {
        for (int band = 0; band < 3; band++) {
            double r = radius * (0.27 + band * 0.19);
            double baseY = 2.3 + band * 1.4;
            for (int i = 0; i < 16; i++) {
                double a = TAU * i / 16 + (band % 2 == 0 ? 1 : -1) * scene.time * 0.018;
                double b = a + 0.26;
                Vec3d begin = scene.center.add(polar(r, a, baseY + 0.63 * Math.sin(a * 3)));
                Vec3d end = scene.center.add(polar(r, b, baseY + 0.63 * Math.sin(b * 3)));
                int core = rgb(band == 1 ? 0xE7BFFF : 0xEFB4DD, scene.presence() * 0.56f);
                FxDraw.beam(vc, m, begin, end.subtract(begin), end.distanceTo(begin), 0.035, 0.008, core, rgb(0xFAD7EC, 0f));
            }
        }
    }

    private static int rgb(int color, float alpha) {
        return ClientUtil.argb(color, alpha);
    }

    private static float clamp(float value) {
        return Math.max(0, Math.min(1, value));
    }

    private static float ease(float f) {
        float v = clamp(f);
        return v * v * (3 - 2 * v);
    }

    private static Vec3d pos(double x, double y, double z) {
        return new Vec3d(x, y, z);
    }

    private static Vec3d polar(double radius, double angle, double y) {
        return pos(radius * Math.cos(angle), y, radius * Math.sin(angle));
    }

    /** Tile order in textures/effect/domain_materials.png. */
    private enum Material {WOOD, TILE, STONE, BONE, INK, METAL, CLOTH, INSCRIPTION}

    /** Textured solid geometry, with light and shadow baked into the face tint. */
    private record Mesh(VertexConsumer vertices, Matrix4f matrix) {
        Mesh transform(Matrix4f local) {
            return new Mesh(vertices, new Matrix4f(matrix).mul(local));
        }

        void face(Vec3d a, Vec3d b, Vec3d c, Vec3d d, Material material, int tint) {
            int index = material.ordinal();
            float u = (index % 4) * 0.25f;
            float v = (index / 4) * 0.50f;
            float insetU = 0.004f;
            float insetV = 0.008f;
            emit(a, tint, u + insetU, v + 0.50f - insetV);
            emit(b, tint, u + 0.25f - insetU, v + 0.50f - insetV);
            emit(c, tint, u + 0.25f - insetU, v + insetV);
            emit(d, tint, u + insetU, v + insetV);
        }

        private void emit(Vec3d p, int tint, float u, float v) {
            vertices.vertex(matrix, (float) p.x, (float) p.y, (float) p.z)
                .color(0xFF000000 | tint).texture(u, v).light(0xF000F0);
        }

        void box(double x, double y, double z, double w, double h, double d, Material material, int tint) {
            double left = x - w / 2, right = x + w / 2;
            double bottom = y - h / 2, top = y + h / 2;
            double rear = z - d / 2, front = z + d / 2;
            Vec3d a = pos(left, bottom, rear), b = pos(right, bottom, rear), c = pos(right, bottom, front), e = pos(left, bottom, front);
            Vec3d aa = pos(left, top, rear), bb = pos(right, top, rear), cc = pos(right, top, front), ee = pos(left, top, front);
            int side = ClientUtil.mix(tint, 0, 0.25f);
            int under = ClientUtil.mix(tint, 0, 0.46f);
            face(a, b, bb, aa, material, side);
            face(b, c, cc, bb, material, under);
            face(e, a, aa, ee, material, side);
            face(e, c, cc, ee, material, tint);
            face(aa, bb, cc, ee, material, tint);
            face(a, b, c, e, material, under);
        }

        void line(Vec3d a, Vec3d b, double radius, Material material, int tint) {
            Vec3d u = FxDraw.perp(b.subtract(a).normalize()).multiply(radius);
            Vec3d v = b.subtract(a).normalize().crossProduct(u);
            face(a.add(u), a.add(v), b.add(v), b.add(u), material, tint);
            face(a.add(v), a.subtract(u), b.subtract(u), b.add(v), material, ClientUtil.mix(tint, 0, 0.17f));
            face(a.subtract(u), a.subtract(v), b.subtract(v), b.subtract(u), material, ClientUtil.mix(tint, 0, 0.29f));
            face(a.subtract(v), a.add(u), b.add(u), b.subtract(v), material, tint);
        }

        void horn(Vec3d[] path, double radius, Material material, int tint) {
            Vec3d[] last = null;
            for (int i = 0; i < path.length; i++) {
                Vec3d forward = path[Math.min(i + 1, path.length - 1)].subtract(path[Math.max(0, i - 1)]).normalize();
                Vec3d u = FxDraw.perp(forward);
                Vec3d v = forward.crossProduct(u);
                double width = radius * Math.max(0.025, 1 - i / (double) (path.length - 1));
                Vec3d[] ring = new Vec3d[5];
                for (int j = 0; j < ring.length; j++) {
                    double a = TAU * j / ring.length;
                    ring[j] = path[i].add(u.multiply(width * Math.cos(a))).add(v.multiply(width * Math.sin(a)));
                }
                if (last != null) {
                    for (int j = 0; j < ring.length; j++) {
                        int k = (j + 1) % ring.length;
                        int lit = ClientUtil.mix(tint, 0, j * 0.067f);
                        face(last[j], last[k], ring[k], ring[j], material, lit);
                    }
                }
                last = ring;
            }
        }

    }
}
