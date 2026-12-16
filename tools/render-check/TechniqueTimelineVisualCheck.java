package com.cursedtech.client.fx;

import com.cursedtech.Fx;
import com.cursedtech.net.FxPayload;
import com.cursedtech.vfx.TechniqueTimeline;
import com.cursedtech.vfx.TechniqueTimeline.Phase;
import com.cursedtech.vfx.TechniqueTimeline.Plan;
import com.cursedtech.vfx.TechniqueTimeline.Route;
import com.cursedtech.vfx.TechniqueTimeline.Stage;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import java.util.HashSet;

public final class TechniqueTimelineVisualCheck {
    private static void must(boolean condition, String reason) {
        if (!condition) throw new AssertionError(reason);
    }
    private static final class Sink implements VertexConsumer {
        int n, hash = 1;
        public VertexConsumer vertex(float x, float y, float z) {
            must(Float.isFinite(x+y+z) && Math.abs(x) < 6 && Math.abs(y) < 6 && Math.abs(z) < 6, "out-of-bounds overlay");
            hash = 31 * hash + Float.floatToIntBits(x);
            hash = 31 * hash + Float.floatToIntBits(y);
            hash = 31 * hash + Float.floatToIntBits(z);
            return this;
        }
        public VertexConsumer color(int r,int g,int b,int a) { n++; return this; }
        public VertexConsumer texture(float u,float v) { throw new AssertionError("textured"); }
        public VertexConsumer overlay(int u,int v) { throw new AssertionError("overlay"); }
        public VertexConsumer light(int u,int v) { throw new AssertionError("light"); }
        public VertexConsumer normal(float x,float y,float z) { throw new AssertionError("normal"); }
    }

    private static FxPayload phase(int id,int color,float size,int duration) {
        return new FxPayload(Fx.TECHNIQUE_PHASE,0,0,0,0,0,1,color,size,duration,id);
    }

    public static void main(String[] args) {
        int count = 0, peak = 0;
        var axis = new Vec3d(.45, .2, 1).normalize();
        var mx = new Matrix4f();
        var silhouettes = new HashSet<Integer>();
        for (var plan : Plan.values()) for (var phase : Phase.values()) {
            if (plan.route(phase) != Route.OVERLAY) continue;
            for (int lod = 1; lod <= 3; lod++) for (double t : new double[]{.09, .40, .80}) {
                Sink sink = new Sink();
                TimelineOverlays.drawShape(sink,mx,new Stage(plan,phase),Vec3d.ZERO,axis,1.5f,t,lod);
                must(sink.n >= 8 && sink.n <= 32 && sink.n % 4 == 0, "missing or excessive geometry " + plan + "/" + phase);
                count++;
                peak = Math.max(peak, sink.n);
                if (phase == Phase.RELEASE && lod == 1 && t == .09) silhouettes.add(sink.hash);
            }
        }
        must(silhouettes.size() >= 26, "palette-only differentiation: " + silhouettes.size());
        var tag = TechniqueTimeline.tag(Plan.PURPLE,Phase.CHARGE);
        for (int i = 0; i < 50; i++) TimelineOverlays.receive(phase(i,tag,1,7));
        must(TimelineOverlays.size() == TimelineOverlays.CAP, "client budget bypass");
        var key = phase(49,tag,1,7);
        TimelineOverlays.receive(key);
        TimelineOverlays.remove(49);
        must(TimelineOverlays.size() == TimelineOverlays.CAP - 1, "persistent charge duplicated");
        TimelineOverlays.clear();
        TimelineOverlays.receive(phase(1,tag,Float.NaN,7));
        TimelineOverlays.receive(phase(2,tag,1,49));
        TimelineOverlays.receive(phase(3,0x545600FF,1,7));
        must(TimelineOverlays.size() == 0, "invalid wire parameters accepted");
        TimelineOverlays.receive(key);
        // One accepted phase, with no companion effect: exactly one footprint, even on LOW.
        for (int quality : new int[]{0, 2}) {
            Sink actual = new Sink(), expected = new Sink();
            TimelineOverlays.draw(actual, mx, Vec3d.ZERO, .5f, null, quality);
            TimelineOverlays.drawShape(expected, mx, Stage.decode(tag), Vec3d.ZERO,
                new Vec3d(0,0,1), 1f, .5f / 7, quality == 0 ? 3 : 1);
            must(actual.n > 0 && actual.n == expected.n && actual.hash == expected.hash,
                "isolated phase absent, duplicated or wrong LOD: " + quality);
        }
        for (int j = 0; j < 6; j++) TimelineOverlays.tick();
        must(TimelineOverlays.size() == 1, "early cleanup");
        TimelineOverlays.tick();
        must(TimelineOverlays.size() == 0, "late cleanup");
        Sink expired = new Sink();
        TimelineOverlays.draw(expired, mx, Vec3d.ZERO, .5f, null, 2);
        must(expired.n == 0, "expired overlay still visible");
        System.out.printf("TechniqueTimelineVisualCheck PASS: %d samples, %d distinctive release footprints, peak %d vertices; capped %d overlays%n",
            count, silhouettes.size(), peak, TimelineOverlays.CAP);
    }
}
