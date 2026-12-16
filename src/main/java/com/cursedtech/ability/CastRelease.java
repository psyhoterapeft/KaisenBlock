package com.cursedtech.ability;

/** One release per accepted cast; a prepared cast cannot bypass its windup. */
public final class CastRelease {
    private enum State { PENDING, WINDUP, RELEASED }
    private State state = State.PENDING;
    public boolean prepare() { return transition(State.PENDING, State.WINDUP); }
    public boolean releaseNow() { return transition(State.PENDING, State.RELEASED); }
    public boolean releasePrepared() { return transition(State.WINDUP, State.RELEASED); }
    public boolean released() { return state == State.RELEASED; }
    /** A successful registry caster must either release now or register its windup. */
    public boolean canAccept(boolean succeeded) { return succeeded && state != State.PENDING; }
    private boolean transition(State expected, State next) {
        if (state != expected) return false;
        state = next;
        return true;
    }
}
