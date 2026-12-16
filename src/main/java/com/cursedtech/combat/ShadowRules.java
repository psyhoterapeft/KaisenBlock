package com.cursedtech.combat;

import com.cursedtech.ability.ShadowKind;
import static com.cursedtech.ability.ShadowKind.*;

/** Deterministic limits shared by the server runtime and standalone verifier. */
public final class ShadowRules {
    private ShadowRules() {}

    public static int required(ShadowKind form) {
        return switch (form) {
            case TOAD, RABBIT_ESCAPE -> 0;
            case MAX_ELEPHANT -> TOAD.masteryBit() | RABBIT_ESCAPE.masteryBit();
            default -> at(form.ordinal() - 1).masteryBit();
        };
    }

    public static boolean unlocked(ShadowKind form, int mastery) {
        int requirement = required(form);
        return (mastery & requirement) == requirement;
    }

    public static int master(int mastery, ShadowKind form) {
        return ((mastery & MASK) | (unlocked(form, mastery) ? form.masteryBit() : 0));
    }

    public static ShadowKind selected(int ordinal, int mastery) {
        ShadowKind form = at(ordinal);
        return unlocked(form, mastery) ? form : TOAD;
    }

    public static ShadowKind next(ShadowKind form, int mastery) {
        for (int i = 1; i < COUNT; i++) {
            ShadowKind candidate = at((form.ordinal() + i) % COUNT);
            if (unlocked(candidate, mastery)) return candidate;
        }
        return form;
    }

    public static int remaining(long deadline, long now) {
        if (deadline <= now || deadline < 0 || now < 0) return 0;
        return (int) Math.min(MAX_COOLDOWN, deadline - now);
    }

    /** Count only accepted real manifestations. Commons always share the per-owner slot. */
    public static boolean admit(boolean replacementInWorld, int dimensionCount, int serverCount) {
        return replacementInWorld || (dimensionCount < 4 && serverCount < 16);
    }

    public static float oxPower(double distance) {
        return (float) (10 + 13 * Math.min(1, Math.max(0, Double.isFinite(distance) ? distance / 14 : 0)));
    }

    public enum Phenomenon { MELEE, PROJECTILE, TECHNIQUE, HEAT, EXPLOSION }

    /** At most three turns per phenomenon. Three actual contacts, >=10 ticks apart, per turn. */
    public static final class Adaptation {
        private static final float[] MULTIPLIERS = {1, .88f, .76f, .64f};
        private static final int SIZE = Phenomenon.values().length;
        private final long[] lastContact = new long[SIZE], turnedAt = new long[SIZE];
        private final byte[] stacks = new byte[SIZE], samples = new byte[SIZE];
        private long lastTurn = -100;
        private int wheel;
        {
            java.util.Arrays.fill(lastContact, -100);
            java.util.Arrays.fill(turnedAt, -100);
        }

        public boolean observe(Phenomenon kind, long tick) {
            if (kind == null || tick < 0) return false;
            int k = kind.ordinal();
            if (stacks[k] >= MULTIPLIERS.length - 1 || tick - lastContact[k] < 10) return false;
            // Do not bank ancient hits to come out of a lull with instant resistance.
            if (tick - lastContact[k] > 100) samples[k] = 0;
            lastContact[k] = tick;
            samples[k] = (byte) Math.min(3, samples[k] + 1);
            if (samples[k] < 3 || tick - turnedAt[k] < 26 || tick - lastTurn < 8) return false;
            samples[k] = 0;
            turnedAt[k] = lastTurn = tick;
            ++stacks[k];
            ++wheel;
            return true;
        }

        public int wheelStep() { return wheel; }
        public float multiplier(Phenomenon kind) { return kind == null ? 1 : MULTIPLIERS[stacks[kind.ordinal()]]; }
        public int percent(Phenomenon kind) { return kind == null ? 0 : stacks[kind.ordinal()] * 12; }
    }
}

