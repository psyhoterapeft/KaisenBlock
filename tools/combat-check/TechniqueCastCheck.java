import com.cursedtech.ability.TechniqueCastLifecycle;

public class TechniqueCastCheck {
    private static int checks;
    private static void check(boolean ok, String name) {
        if (!ok) throw new AssertionError(name);
        checks++;
        System.out.println("PASS " + name);
    }

    public static void main(String[] args) {
        var cast = new TechniqueCastLifecycle(7, 7, 9);
        check(cast.phase() == TechniqueCastLifecycle.Phase.WINDUP, "starts in windup");
        for (int tick = 1; tick <= 6; tick++) {
            check(cast.tick(7) == TechniqueCastLifecycle.Event.NONE, "no release before tick " + (tick + 1));
        }
        check(cast.tick(7) == TechniqueCastLifecycle.Event.RELEASE, "release exactly on tick seven");
        check(cast.phase() == TechniqueCastLifecycle.Phase.RECOVERY, "enters recovery after release");
        check(cast.tick(7) == TechniqueCastLifecycle.Event.NONE, "recovery continues on tick eight");
        check(cast.phase() == TechniqueCastLifecycle.Phase.RECOVERY, "still recovering on tick eight");
        check(cast.tick(7) == TechniqueCastLifecycle.Event.COMPLETE, "recovery ends on tick nine");
        check(cast.phase() == TechniqueCastLifecycle.Phase.COMPLETE, "completed phase is terminal");
        check(cast.tick(7) == TechniqueCastLifecycle.Event.NONE, "completed cast cannot tick twice");
        check(cast.elapsedTicks() == 9, "completed cast elapsed exactly nine ticks");

        var interrupted = new TechniqueCastLifecycle(3, 7, 9);
        for (int tick = 0; tick < 6; tick++) interrupted.tick(3);
        check(interrupted.interrupt(), "windup can be interrupted");
        check(interrupted.phase() == TechniqueCastLifecycle.Phase.INTERRUPTED, "interrupt is terminal");
        check(interrupted.tick(3) == TechniqueCastLifecycle.Event.NONE, "interrupted cast never releases");

        var released = new TechniqueCastLifecycle(4, 7, 9);
        for (int tick = 0; tick < 7; tick++) released.tick(4);
        check(!released.interrupt(), "released cast cannot be interrupted");
        check(released.phase() == TechniqueCastLifecycle.Phase.RECOVERY, "post-release phase remains recovery");

        var stale = new TechniqueCastLifecycle(5, 7, 9);
        check(stale.tick(6) == TechniqueCastLifecycle.Event.NONE, "stale epoch suppresses tick");
        check(stale.phase() == TechniqueCastLifecycle.Phase.INVALIDATED, "stale epoch invalidates cast");
        for (int tick = 0; tick < 9; tick++) stale.tick(5);
        check(stale.phase() == TechniqueCastLifecycle.Phase.INVALIDATED, "stale cast never resumes");

        var first = new TechniqueCastLifecycle(8, 7, 9);
        var second = new TechniqueCastLifecycle(8, 7, 9);
        check(first.interrupt(), "first cast can be interrupted independently");
        check(second.phase() == TechniqueCastLifecycle.Phase.WINDUP, "another cast instance remains active");
        for (int tick = 0; tick < 7; tick++) second.tick(8);
        check(second.phase() == TechniqueCastLifecycle.Phase.RECOVERY, "other cast instance still releases");

        var invalidated = new TechniqueCastLifecycle(9, 7, 9);
        invalidated.invalidate();
        check(invalidated.phase() == TechniqueCastLifecycle.Phase.INVALIDATED, "explicit invalidation");
        check(!invalidated.interrupt(), "invalidated cast cannot be interrupted again");

        System.out.println("PASS " + checks + " checks");
    }
}
