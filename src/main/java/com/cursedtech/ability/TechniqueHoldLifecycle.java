package com.cursedtech.ability;

/** Pure server-tick state machine for one player's hold/release request stream. */
public final class TechniqueHoldLifecycle {
    public enum Status { STARTED, REPLACED, RELEASED, TOO_EARLY, CANCELLED, AUTO_RELEASED, STALE, INVALID, NONE, INVALIDATED }
    public record Result(Status status, int chargeTicks) {}

    private static final long MAX_REQUEST_ID_JUMP = 1024;
    private long lastRequestId;
    private long activeRequestId;
    private int activeAbilityIndex = -1;
    private long startedAtTick;
    private int minTicks;
    private int maxTicks;

    public Result start(long requestId, int abilityIndex, long serverTick, int minTicks, int maxTicks) {
        if (!isNewRequest(requestId)) return result(Status.STALE);
        lastRequestId = requestId;
        if (abilityIndex < 0 || serverTick < 0 || minTicks < 1 || maxTicks < minTicks
            || maxTicks > ChargeSpec.MAX_ALLOWED_TICKS)
            return result(Status.INVALID);

        boolean replaced = isActive();
        activeRequestId = requestId;
        activeAbilityIndex = abilityIndex;
        startedAtTick = serverTick;
        this.minTicks = minTicks;
        this.maxTicks = maxTicks;
        return result(replaced ? Status.REPLACED : Status.STARTED);
    }

    public Result release(long requestId, int abilityIndex, long serverTick) {
        if (!matches(requestId, abilityIndex)) {
            tombstone(requestId);
            return result(Status.STALE);
        }
        int elapsed = elapsed(serverTick);
        int requiredTicks = minTicks;
        int maximumTicks = maxTicks;
        clearActive();
        if (elapsed < requiredTicks) return result(Status.TOO_EARLY, elapsed);
        return result(Status.RELEASED, Math.min(elapsed, maximumTicks));
    }

    public Result cancel(long requestId, int abilityIndex) {
        if (!matches(requestId, abilityIndex)) {
            tombstone(requestId);
            return result(Status.STALE);
        }
        clearActive();
        return result(Status.CANCELLED);
    }

    /** Consumes a rejected request without cancelling a different or already active hold. */
    public Result reject(long requestId) {
        if (!isNewRequest(requestId)) return result(Status.STALE);
        lastRequestId = requestId;
        return result(Status.INVALID);
    }

    public boolean canAccept(long requestId) {
        return isNewRequest(requestId);
    }

    /** Returns AUTO_RELEASED exactly once when the server-side maximum is reached. */
    public Result tick(long serverTick) {
        if (!isActive() || serverTick < startedAtTick || serverTick - startedAtTick < maxTicks)
            return result(Status.NONE);
        int maximumTicks = maxTicks;
        clearActive();
        return result(Status.AUTO_RELEASED, maximumTicks);
    }

    public Result invalidate() {
        if (!isActive()) return result(Status.NONE);
        clearActive();
        return result(Status.INVALIDATED);
    }

    private boolean matches(long requestId, int abilityIndex) {
        return isActive() && requestId == activeRequestId && abilityIndex == activeAbilityIndex;
    }

    /** Consumes an unseen terminal event so a delayed START with the same ID cannot resurrect it. */
    private boolean isNewRequest(long requestId) {
        return requestId > lastRequestId && requestId - lastRequestId <= MAX_REQUEST_ID_JUMP;
    }

    private void tombstone(long requestId) {
        if (isNewRequest(requestId)) lastRequestId = requestId;
    }

    private int elapsed(long serverTick) {
        if (serverTick <= startedAtTick) return 0;
        return (int) Math.min(Integer.MAX_VALUE, serverTick - startedAtTick);
    }

    private void clearActive() {
        activeRequestId = 0;
        activeAbilityIndex = -1;
        startedAtTick = 0;
        minTicks = maxTicks = 0;
    }

    private Result result(Status status) { return result(status, 0); }
    private Result result(Status status, int chargeTicks) { return new Result(status, chargeTicks); }
    public boolean isActive() { return activeRequestId > 0; }
    public long activeRequestId() { return activeRequestId; }
    public int activeAbilityIndex() { return activeAbilityIndex; }
    public long lastRequestId() { return lastRequestId; }
}