package com.cursedtech.client.fx;

import com.cursedtech.client.ClientUtil;
import com.cursedtech.net.FxPayload;
import com.cursedtech.vfx.TechniqueTimeline;
import com.cursedtech.vfx.TechniqueTimeline.Phase;
import com.cursedtech.vfx.TechniqueTimeline.Route;
import com.cursedtech.vfx.TechniqueTimeline.Stage;
import net.minecraft.client.render.Frustum;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

import java.util.ArrayList;

/** Always optional, bounded accents. Their lit silhouettes do not need bloom, Iris resources, or extra passes. */
final class TimelineOverlays {
    static final int CAP = 24;
    private static final ArrayList<Effect> ACTIVE = new ArrayList<>(CAP);
    private static final double GOLD = 2.399963229728653;
    private static final Vec3d UP = new Vec3d(0, 1, 0);

    private static final class Effect {
        final Stage stage;
        final Vec3d site, dir;
        final int id, ticks;
        final float size;
        int age;
        Effect(Stage stage, FxPayload data) {
            this.stage = stage;
            site = new Vec3d(data.x(), data.y(), data.z());
            var d = new Vec3d(data.dx(), data.dy(), data.dz());
            dir = d.lengthSquared() < 1e-8 ? UP : d.normalize();
            id = data.id();
            ticks = data.duration();
            size = data.scale();
        }
    }

    static void receive(FxPayload data) {
        Stage stage = Stage.decode(data.color());
        if (stage == null || stage.plan().route(stage.phase()) != Route.OVERLAY
            || !Double.isFinite(data.x()) || !Double.isFinite(data.y()) || !Double.isFinite(data.z())
            || !Float.isFinite(data.dx()) || !Float.isFinite(data.dy()) || !Float.isFinite(data.dz())
            || !(data.scale() >= .35f && data.scale() <= 2.45f) || data.duration() < 1 || data.duration() > 48) return;
        remove(data.id());
        if (ACTIVE.size() == CAP) ACTIVE.removeFirst();
        ACTIVE.add(new Effect(stage, data));
    }

    static int size() { return ACTIVE.size(); }
    static void clear() { ACTIVE.clear(); }
    static void remove(int id) { if (id != 0) ACTIVE.removeIf(e -> e.id == id); }
    static void tick() { ACTIVE.removeIf(e -> ++e.age >= e.ticks); }

    static void draw(VertexConsumer out, Matrix4f matrix, Vec3d eye, float td, Frustum frustum, int quality) {
        for (var e : ACTIVE) {
            double distance = eye.squaredDistanceTo(e.site);
            if (distance > 72 * 72 || (frustum != null && distance > 12 * 12
                && !frustum.isVisible(Box.of(e.site, 6 * e.size, 6 * e.size, 6 * e.size)))) continue;
            int lod = quality == 0 || distance > 44 * 44 ? 3 : quality == 1 || distance > 24 * 24 ? 2 : 1;
            drawShape(out, matrix, e.stage, e.site, e.dir, e.size, (e.age + td) / e.ticks, lod);
        }
    }

    static void drawShape(VertexConsumer out, Matrix4f matrix, Stage pack, Vec3d at, Vec3d axis,
                          float size, double progress, int lod) {
        var plan = pack.plan();
        var sample = TechniqueTimeline.sample(plan, pack.phase(), progress);
        double t = sample.progress();
        if (sample.alpha() < .025 || !(size > 0) || axis.lengthSquared() < 1e-6) return;
        Vec3d side = FxDraw.perp(axis);
        Vec3d up = axis.crossProduct(side);
        int pieces = Math.clamp((plan.flair + 1) / Math.max(1, lod), 2, 8);
        boolean residue = sample.phase() == Phase.TRACE;
        boolean charging = sample.phase() == Phase.CHARGE || sample.phase() == Phase.PREPARATION;
        double scale = size * (charging ? .48 + .42 * (1 - t * t)
            : residue ? 1.08 + .36 * t : .52 + .72 * t);
        double angle = .62 * t;
        double stretch = 1, twist = 0, raise = .24, span = .31;
        // Shape signatures: converge, recoil, counter-rotate, sever, rise, trail, or settle.
        switch (plan.shape) {
            case PULL -> { angle *= -3.1; stretch = .61; twist = -1.15; span = -.39; }
            case PRESSURE -> { angle *= .8; raise = .12; span = .77; }
            case FUSION -> { angle *= 5; twist = 1.05; raise = .09; }
            case STEP -> { stretch = .37; raise = .76; twist = 1.4; }
            case HORIZON -> { stretch = 1.22; angle *= -1.4; twist = .94; raise = .06; }
            case CUT -> { stretch = .27; raise = .40; span = .69; }
            case CLAW -> { stretch = .69; span = .53; twist = .83; }
            case HEAT -> { stretch = .23; raise = .87; span = .65; twist = -.23; }
            case RIFT -> { stretch = .09; raise = .71; span = 1.16; }
            case ASH -> { stretch = 1.03; raise = .95; span = -.14; }
            case SHADOW -> { stretch = 1.26; raise = -.5; span = .56; }
            case WING -> { stretch = .98; raise = .47; span = .73; twist = -.68; }
            case INK -> { stretch = 1.44; raise = -.67; twist = 1.29; }
            case CRACK -> { stretch = .72; raise = .51; span = .74; twist = -1.32; }
            case PUNCH -> { stretch = .45; span = .61; raise = .02; }
            case SPRINT -> { stretch = .16; raise = -.18; span = -1.20; }
            case ARCS -> { stretch = .58; twist = 1.69; raise = .42; }
            case BLADE -> { stretch = .31; raise = .67; span = .91; }
            case BOND -> { stretch = .82; raise = .55; twist = -.79; }
            case LANCE -> { stretch = .14; raise = .37; span = 1.25; }
            case HEAL -> { stretch = .81; raise = .92; twist = .88; }
            case SWORDS -> {
                boolean wheel = plan == TechniqueTimeline.Plan.MAHORAGA;
                stretch = wheel ? .96 : .22;
                raise = wheel ? .29 : .72;
                twist = wheel ? 1.13 : .31;
                span = .89;
            }
        }
        int tint = plan.color;
        if (residue) tint = ClientUtil.mix(tint, 0x434055, .42f);
        for (int i = 0; i < pieces; i++) {
            double a = i * GOLD + angle * ((plan.shape == TechniqueTimeline.Shape.FUSION && i % 2 == 0) ? -1 : 1);
            double b = a + twist;
            double offset = (.30 + .16 * (i % 5)) * scale, end = offset + span * scale;
            double height = (.18 + .12 * (i % 4)) * scale;
            Vec3d start = at.add(side.multiply(Math.cos(a) * offset * stretch))
                .add(up.multiply(Math.sin(a) * offset)).add(axis.multiply(height));
            Vec3d tip = at.add(side.multiply(Math.cos(b) * end * stretch))
                .add(up.multiply(Math.sin(b) * end)).add(axis.multiply(height + scale * raise));
            Vec3d width = side.multiply((residue ? .018 : .045) * size * (1 - .5*t));
            int luminous = plan.shape == TechniqueTimeline.Shape.FUSION
                ? ((i & 1) == 0 ? 0x70D2FF : 0xFF695E) : ClientUtil.mix(tint, 0xFFFFFF, residue ? .05f : .45f);
            int core = ClientUtil.argb(luminous, (float)sample.alpha());
            int edge = ClientUtil.argb(tint, (float)(sample.alpha() * .28));
            FxDraw.quad(out, matrix, start.subtract(width), start.add(width),
                tip.add(width.multiply(.22)), tip.subtract(width.multiply(.22)), edge, core, false);
        }
    }

    private TimelineOverlays() {}
}
