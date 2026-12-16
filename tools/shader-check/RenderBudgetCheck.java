import com.cursedtech.client.render.RenderBudget;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.Random;

/** CPU-only regression tests for the same selectors and diagnostics used by the render hooks. */
public final class RenderBudgetCheck {
    private static final class Slot { int index; }
    private record Score(int index, int score) {}

    private static void check(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
    }

    private static void stressSlots() {
        var allocated = new IdentityHashMap<Slot, Boolean>();
        var slots = new RenderBudget.Slots<Slot>(48, () -> {
            Slot s = new Slot();
            allocated.put(s, true);
            return s;
        });
        int[] limits = {0, 4, 6, 8, 12, 24, 48};
        Random random = new Random(19872);
        for (int frame = 0; frame < 1000; frame++) {
            int limit = limits[frame % limits.length];
            slots.begin(limit);
            check(slots.isEmpty(), "new frame must have no stale candidates");
            var expected = new ArrayList<Score>();
            for (int i = 0; i < 320; i++) {
                int score = random.nextInt(64); // frequent ties, including the last allowed slot
                expected.add(new Score(i, score));
                var s = slots.offer(score);
                if (s != null) s.index = i;
            }
            expected.sort(Comparator.comparingInt(Score::score).reversed());
            check(slots.size() == limit, "budget changes immediately");
            check(slots.offer(Double.NaN) == null && slots.offer(Double.POSITIVE_INFINITY) == null, "reject non-finite ranks");
            for (int i = 0; i < limit; i++) {
                check(allocated.containsKey(slots.get(i)), "slot came from preallocated pool");
                check(slots.get(i).index == expected.get(i).index, "stable top-K parity");
            }
        }
        check(allocated.size() == 48, "slot storage stays bounded over 320,000 offers");
        slots.begin(3);
        slots.offer(5).index = 1;
        slots.offer(5).index = 2;
        slots.offer(1).index = 3;
        var last = slots.get(2);
        check(slots.improve(2, 1) == null && slots.improve(2, .5) == null, "ignore weaker duplicate");
        check(slots.improve(2, 7) == last && slots.get(0) == last && slots.size() == 3, "promote stronger duplicate in place");
        check(slots.get(1).index == 1 && slots.get(2).index == 2, "promotion preserves stable peers");
        check(slots.offer(5) == null && slots.offer(6).index == 2, "replace only the weakest");
    }

    private static void lod() {
        for (int q = 0; q <= 3; q++) {
            for (int distance = 0; distance <= 120; distance++) {
                int previous = 1;
                for (int visible = 0; visible <= 320; visible++) {
                    int lod = RenderBudget.lod(distance, visible, q);
                    check(lod >= previous && lod <= 3, "crowding only reduces detail, never removes the cue");
                    if (distance <= 12) check(lod == 1, "preserve near attacks");
                    if (visible == 0) check(lod == (distance > 64 ? 3 : distance > 32 ? 2 : 1), "quiet scene parity");
                    if (q > 0) check(lod <= RenderBudget.lod(distance, visible, q-1), "higher preset cannot thin more");
                    previous = lod;
                }
            }
        }
        check(RenderBudget.lod(24, 64, 2) == 2 && RenderBudget.lod(24, 64, 3) == 1, "preset thresholds");
        check(RenderBudget.particleCount(999, 2, 24) == 144, "high cap");
        check(RenderBudget.particleCount(999, 3, 24) == 256, "ultra cap");
        check(RenderBudget.particleCount(256, 3, 48) == 128, "half rate");
        check(RenderBudget.particleCount(256, 3, 80) == 64, "quarter rate");
        check(RenderBudget.particleCount(256, 3, 81) == 0, "distance cutoff");
        check(RenderBudget.particleCount(256, 1, 0) == 0 && RenderBudget.particleCount(256, 0, 0) == 0, "low and medium");
        check(RenderBudget.particleCount(256, 3, Double.NaN) == 0 && RenderBudget.particleCount(-1, 3, 0) == 0, "invalid candidates");
    }

    private static void timings() {
        var w = new RenderBudget.Window();
        w.record(-1);
        w.record(Double.NaN);
        w.record(Double.POSITIVE_INFINITY);
        check(w.size() == 0 && w.p95() < 0, "unsupported timer is not a zero sample");
        for (int i = 1; i <= 120; i++) w.record(i);
        check(w.size() == 120 && w.p95() == 114 && w.p95() == 114, "p95 nearest rank, read twice");
        for (int i = 121; i <= 240; i++) w.record(i);
        check(w.size() == 120 && w.p95() == 234, "old frames roll out");
        check(w.p99() == 239, "nearest-rank p99 with a wrapped ring");
        check(Math.abs(w.onePercentLow() - 1000.0/239.5) < 1E-8, "mean frame time of slowest 1 percent");
        check(Math.abs(w.fps() - 1000.0/180.5) < 1E-8, "FPS from total time, not mean instantaneous FPS");
        w.clear();
        check(w.p99()<0 && w.onePercentLow()<0 && w.fps()<0, "don't display old metrics after reset");
        w.record(.5);
        check(w.onePercentLow()<0, "1 percent low needs at least 100 complete frames");
        check(w.size() == 1 && w.p95() == .5, "world/preset reset");
    }

    public static void main(String[] args) {
        stressSlots();
        lod();
        timings();
        var pressure = new RenderBudget.FramePressure();
        for(int i=0;i<11;i++) check(pressure.sample(40_000_000)==1,"premature LOD");
        check(pressure.sample(40_000_000)==.75f,"adaptive pressure");
        for(int i=0;i<59;i++) check(pressure.sample(16_000_000)==.75f,"premature recovery");
        check(pressure.sample(16_000_000)==1,"recovery");
        RenderBudget.resetFrame();
        long now=1_000_000_000L;
        RenderBudget.beginFrame(now, true);
        for(int i=0;i<36;i++)RenderBudget.beginFrame(now+=40_000_000L, true);
        check(RenderBudget.detail()==.25f, "sustained slow frames halve decoration without changing preset");
        check(RenderBudget.decoration(78,0)==19 && RenderBudget.decoration(6,2)==2,"particle count and volume minimum");
        for(int i=0;i<60;i++)RenderBudget.beginFrame(now+=500_000_000L,true);
        check(RenderBudget.detail()==.25f, "loading stalls are not recovery");
        RenderBudget.beginFrame(now+=16_000_000L,false);
        check(RenderBudget.detail()==1, "disabling adaptive mode restores configured quality");
        for(int i=0;i<36;i++)RenderBudget.beginFrame(now+=40_000_000L,true);
        RenderBudget.resetFrame();
        check(RenderBudget.detail()==1 && RenderBudget.decoration(0,2)==0, "clear pressure at world/quality change; never add a disabled layer");
        check(RenderBudget.beginFrame(now+=5_000_000_000L,true)==0, "no cross-world clock sample");
        System.out.println("RenderBudgetCheck passed: 320000 ranked offers, 4 presets, frame pressure, p95/p99/1% low");
    }
}
