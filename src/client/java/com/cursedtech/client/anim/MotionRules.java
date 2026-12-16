package com.cursedtech.client.anim;

/** Visual-only state machine; hops, landings and blocked vanilla poses never move the player. */
final class MotionRules {
    enum State {
        VANILLA(0, 0), READY(.035f, .12f), RUN(.12f, .025f),
        RISE(-.07f, .10f), FALL(.14f, .13f), LAND(.22f, .12f);
        final float pitch, arm;
        State(float pitch, float arm) { this.pitch = pitch; this.arm = arm; }
    }

    private int airTicks, landingTicks;
    private double lastYMotion;

    State step(boolean enabled, boolean grounded, boolean sprinting, boolean walking, double vertical) {
        if (!enabled || !Double.isFinite(vertical) || Math.abs(vertical) > 2.5) {
            airTicks = landingTicks = 0;
            lastYMotion = 0;
            return State.VANILLA;
        }
        if (!grounded) {
            airTicks = Math.min(200, airTicks + 1);
            landingTicks = 0;
            lastYMotion = vertical;
            return airTicks < 2 ? State.VANILLA : vertical > .045 ? State.RISE : State.FALL;
        }
        if (airTicks >= 3 && lastYMotion < -.135) landingTicks = 4;
        airTicks = 0;
        if (landingTicks > 0) { landingTicks--; return State.LAND; }
        return sprinting && walking ? State.RUN : walking ? State.VANILLA : State.READY;
    }
}
