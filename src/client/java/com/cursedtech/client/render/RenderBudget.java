package com.cursedtech.client.render;

import java.util.AbstractList;
import java.util.Arrays;
import java.util.Objects;
import java.util.function.Supplier;

/** Pure render-thread policies. No game state, GL context, or clock is needed to exercise them. */
public final class RenderBudget {
    private RenderBudget() {}

    /** Always keep near cues. Only thin the geometry of distant effects when the visible scene is busy. */
    public static int lod(double distance, int visible, int quality) {
        int threshold = switch (quality) { case 0 -> 24; case 1 -> 40; case 2 -> 64; default -> 96; };
        int near = 32, far = 64;
        if (visible >= threshold * 2) { near = 12; far = 32; }
        else if (visible >= threshold) { near = 20; far = 48; }
        return distance > far ? 3 : distance > near ? 2 : 1;
    }

    private static final FramePressure pressure = new FramePressure();
    private static long previousFrame;
    private static float detail = 1;

    /** One interval per WorldRenderEvents.START, including frames with zero active effects. */
    public static long beginFrame(long now, boolean adaptive) {
        long dt = previousFrame == 0 ? 0 : now - previousFrame;
        previousFrame = now;
        if (!adaptive) pressure.clear();
        detail = adaptive ? pressure.sample(dt) : 1;
        return Math.max(0, dt);
    }

    /** Flush elapsed time on F9, resource reload and world transitions, not when F10 is toggled. */
    public static void resetFrame() {
        previousFrame = 0;
        detail = 1;
        pressure.clear();
    }

    public static float detail() { return detail; }

    /** This must never be applied to warnings, boundaries, hit shapes, or authoritative timings. */
    public static int decoration(int nominal, int floor) {
        return Math.clamp((int) (nominal * detail), Math.min(floor, nominal), nominal);
    }

    /** Ignore loading stalls; lower only decorative spawning after sustained slow frames. */
    public static final class FramePressure {
        private int slow, fast;
        private float fraction=1;
        public void clear() { slow = fast = 0; fraction = 1; }
        public float sample(long nanos) {
            if(nanos>0 && nanos<250_000_000L) {
                slow = nanos>33_333_333L ? slow+1 : 0;
                fast = nanos<23_000_000L ? fast+1 : 0;
                if (slow>=12) { fraction=Math.max(.25f,fraction-.25f); slow=0; }
                if (fast>=60) { fraction=Math.min(1,fraction+.25f); fast=0; }
            } else slow=fast=0;
            return fraction;
        }
    }

    public static int particleCount(int requested, int quality, double distance) {
        if (quality < 2 || requested <= 0 || !Double.isFinite(distance) || distance > 80) return 0;
        int n = Math.min(quality == 3 ? 256 : 144, requested);
        return distance > 48 ? n / 4 : distance > 24 ? n / 2 : n;
    }

    /**
     * Stable descending top-K over preallocated value objects. Objects must not own game references.
     * A returned slot is borrowed only until the next mutation: fill every field before offering again.
     * Rejected candidates do not allocate, displace a tie or force a separate sort/list for the pass.
     */
    public static final class Slots<T> extends AbstractList<T> {
        private final Object[] slots;
        private final double[] scores;
        private int size, limit;

        public Slots(int capacity, Supplier<T> factory) {
            if (capacity < 1) throw new IllegalArgumentException("capacity");
            slots = new Object[capacity];
            scores = new double[capacity];
            for (int i = 0; i < capacity; i++) slots[i] = Objects.requireNonNull(factory.get());
            limit = capacity;
        }

        public void begin(int limit) {
            if (limit < 0 || limit > slots.length) throw new IllegalArgumentException("limit");
            this.limit = limit;
            size = 0;
        }

        @Override public int size() { return size; }
        @SuppressWarnings("unchecked")
        @Override public T get(int index) { return (T) slots[Objects.checkIndex(index, size)]; }

        public T offer(double score) {
            if (limit == 0 || !Double.isFinite(score) || (size == limit && score <= scores[size-1])) return null;
            if (size < limit) size++;
            return insert(size - 1, score);
        }

        /** Replace an overlapping source only if it got stronger; preserve descending order. */
        public T improve(int index, double score) {
            Objects.checkIndex(index, size);
            return Double.isFinite(score) && score > scores[index] ? insert(index, score) : null;
        }

        private T insert(int index, double score) {
            T slot = get(index);
            while (index > 0 && score > scores[index-1]) {
                scores[index] = scores[index-1];
                slots[index] = slots[index-1];
                index--;
            }
            scores[index] = score;
            slots[index] = slot;
            return slot;
        }
    }

    /** Fixed-size ring. Sort the scratch array once per display update, never during sample collection. */
    public static final class Window {
        private final double[] values = new double[120], scratch = new double[120];
        private int size, next;

        private boolean dirty;
        public void clear() { size = next = 0; dirty = false; }
        public int size() { return size; }
        public void record(double millis) {
            if (!Double.isFinite(millis) || millis < 0) return;
            values[next] = millis;
            next = (next + 1) % values.length;
            size = Math.min(size + 1, values.length);
            dirty = true;
        }

        private void sort() {
            if (!dirty) return;
            System.arraycopy(values, 0, scratch, 0, size);
            Arrays.sort(scratch, 0, size);
            dirty = false;
        }

        private double percentile(int percent) {
            if (size == 0) return -1;
            sort();
            return scratch[(size * percent - 1) / 100];
        }

        public double p95() { return percentile(95); }
        public double p99() { return percentile(99); }

        public double fps() {
            double millis = 0;
            for (int i = 0; i < size; i++) millis += values[i];
            return millis > 0 ? 1000.0 * size / millis : -1;
        }

        /** Inverse mean frame time of the slowest ceil(n/100) intervals. */
        public double onePercentLow() {
            if (size < 100) return -1;
            sort();
            int slowest = (size + 99) / 100;
            double millis = 0;
            for (int i = size - slowest; i < size; i++) millis += scratch[i];
            return millis > 0 ? 1000.0 * slowest / millis : -1;
        }
    }
}
