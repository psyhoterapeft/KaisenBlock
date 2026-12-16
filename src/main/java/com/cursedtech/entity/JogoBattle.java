package com.cursedtech.entity;

import com.cursedtech.domain.CoffinRules;

/** Server-owned recovery and move selection. Durations are ticks, independent of client animation speed. */
final class JogoBattle {
    enum Move { VOLLEY, ERUPTION, SUMMON, SWARM, METEOR, COFFIN }

    static final int METEOR_COOLDOWN = 280;
    private Move previous;
    private long busyUntil;
    private long meteorReady;
    private long coffinReady;
    private long burnoutUntil;
    private boolean coffinUsed;
    private int lastPhase = 1;

    boolean busy(long now) { return now < busyUntil; }

    void recover(long now, int ticks) {
        busyUntil = Math.max(busyUntil, now + ticks);
    }

    void commit(long now, Move move, int ticks) {
        recover(now, ticks);
        previous = move;
        if (move == Move.METEOR) meteorReady = now + METEOR_COOLDOWN;
    }

    int meteorCooldown(long now) { return Math.clamp(meteorReady-now, 0, METEOR_COOLDOWN); }

    void restoreCooldown(long now, int ticks) {
        meteorReady = now + Math.clamp(ticks, 0, METEOR_COOLDOWN);
    }

    void retryLater(long now) { meteorReady = now + 40; }

    boolean advance(int phase) {
        if (phase <= lastPhase) return false;
        lastPhase = phase;
        return true;
    }

    boolean canCoffin(long now) { return !coffinUsed && now >= coffinReady && !burnedOut(now); }
    boolean coffinUsed() { return coffinUsed; }
    void restoreCoffin(boolean used) { coffinUsed = used; }
    void completeCoffin() { coffinUsed = true; }
    void abortCoffin(long now) {
        coffinReady = now + CoffinRules.RETRY_TICKS;
        // Preserve the last successful move; after an aborted charge require at least one other action.
    }

    void burnout(long now) {
        burnoutUntil = now + CoffinRules.BURNOUT_TICKS;
        recover(now, CoffinRules.BURNOUT_TICKS);
    }
    boolean burnedOut(long now) { return now < burnoutUntil; }

    Move next(int phase, long now, int roll, boolean room, boolean openSky, boolean coffinTarget) {
        boolean meteor = openSky && now >= meteorReady;
        // Dawn of the final phase: show the Meteor first if sky & budget allow.
        if (phase == 3 && coffinTarget && canCoffin(now) && (!meteor || previous == Move.METEOR)
            && previous != Move.COFFIN) return Move.COFFIN;
        return choose(phase, previous, roll, room, meteor);
    }

    /** Test availability before animation dispatch. A full roster never consumes an extra trigger. */
    static Move choose(int phase, Move previous, int roll, boolean room, boolean meteorReady) {
        if (phase == 3 && meteorReady && previous != Move.METEOR) return Move.METEOR;
        Move next = roll < 3 && phase >= 2 ? Move.SWARM
            : roll < 5 ? Move.VOLLEY
            : roll < 8 || !room ? Move.ERUPTION : Move.SUMMON;
        if (next != previous) return next;
        return previous == Move.VOLLEY ? Move.ERUPTION : Move.VOLLEY;
    }
}
