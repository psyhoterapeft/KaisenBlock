package com.cursedtech.ability;

/** Pure server-tick lifecycle for a phased technique cast. */
public final class TechniqueCastLifecycle {
    public enum Phase { WINDUP, RECOVERY, COMPLETE, INTERRUPTED, INVALIDATED }
    public enum Event { NONE, RELEASE, COMPLETE }

    private final long epoch;
    private final int releaseTick;
    private final int recoveryTicks;
    private int elapsedTicks;
    private Phase phase = Phase.WINDUP;

    public TechniqueCastLifecycle(long epoch, int releaseTick, int recoveryTicks) {
        if (releaseTick < 1 || recoveryTicks <= releaseTick) {
            throw new IllegalArgumentException("Invalid cast timing");
        }
        this.epoch = epoch;
        this.releaseTick = releaseTick;
        this.recoveryTicks = recoveryTicks;
    }

    /** Advances one server tick and emits release/completion at most once. */
    public Event tick(long currentEpoch) {
        if (isTerminal()) return Event.NONE;
        if (currentEpoch != epoch) {
            phase = Phase.INVALIDATED;
            return Event.NONE;
        }
        elapsedTicks++;
        if (phase == Phase.WINDUP && elapsedTicks >= releaseTick) {
            phase = Phase.RECOVERY;
            return Event.RELEASE;
        }
        if (phase == Phase.RECOVERY && elapsedTicks >= recoveryTicks) {
            phase = Phase.COMPLETE;
            return Event.COMPLETE;
        }
        return Event.NONE;
    }

    /** Only an unreleased cast can be interrupted by incoming damage. */
    public boolean interrupt() {
        if (phase != Phase.WINDUP) return false;
        phase = Phase.INTERRUPTED;
        return true;
    }

    /** Returns true exactly once if an unreleased windup needs cancellation cleanup. */
    public boolean invalidate() {
        boolean needsCleanup = phase == Phase.WINDUP;
        if (!isTerminal()) phase = Phase.INVALIDATED;
        return needsCleanup;
    }

    public Phase phase() { return phase; }
    public int elapsedTicks() { return elapsedTicks; }
    public int releaseTick() { return releaseTick; }

    public boolean isTerminal() {
        return phase == Phase.COMPLETE || phase == Phase.INTERRUPTED || phase == Phase.INVALIDATED;
    }
}
