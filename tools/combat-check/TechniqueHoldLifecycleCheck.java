import com.cursedtech.ability.TechniqueHoldLifecycle;

public class TechniqueHoldLifecycleCheck {
    private static int checks;
    private static void check(boolean ok, String name) {
        if (!ok) throw new AssertionError(name);
        checks++;
        System.out.println("PASS " + name);
    }
    private static void status(TechniqueHoldLifecycle.Result result, TechniqueHoldLifecycle.Status expected, int ticks, String name) {
        check(result.status() == expected && result.chargeTicks() == ticks, name + " (" + result + ")");
    }
    public static void main(String[] args) {
        var hold = new TechniqueHoldLifecycle();
        status(hold.start(1, 2, 100, 5, 20), TechniqueHoldLifecycle.Status.STARTED, 0, "valid start accepted");
        check(hold.isActive() && hold.activeAbilityIndex() == 2, "active hold binds ability index");
        status(hold.tick(104), TechniqueHoldLifecycle.Status.NONE, 0, "no auto release before max");
        status(hold.release(1, 2, 104), TechniqueHoldLifecycle.Status.TOO_EARLY, 4, "release before minimum cancels");
        check(!hold.isActive(), "early release closes hold");
        status(hold.release(1, 2, 105), TechniqueHoldLifecycle.Status.STALE, 0, "duplicate release ignored");

        status(hold.start(2, 1, 200, 5, 20), TechniqueHoldLifecycle.Status.STARTED, 0, "second request accepted");
        status(hold.release(2, 1, 207), TechniqueHoldLifecycle.Status.RELEASED, 7, "release uses server tick duration");
        status(hold.release(2, 1, 207), TechniqueHoldLifecycle.Status.STALE, 0, "release can fire only once");

        status(hold.start(3, 0, 300, 5, 10), TechniqueHoldLifecycle.Status.STARTED, 0, "max test starts");
        status(hold.tick(309), TechniqueHoldLifecycle.Status.NONE, 0, "max timer waits until exact limit");
        status(hold.tick(310), TechniqueHoldLifecycle.Status.AUTO_RELEASED, 10, "server auto releases at max");
        status(hold.tick(311), TechniqueHoldLifecycle.Status.NONE, 0, "auto release is one-shot");

        status(hold.start(4, 3, 400, 2, 8), TechniqueHoldLifecycle.Status.STARTED, 0, "clamp test starts");
        status(hold.release(4, 3, 999), TechniqueHoldLifecycle.Status.RELEASED, 8, "charge duration clamps at max");

        status(hold.start(5, 1, 500, 2, 10), TechniqueHoldLifecycle.Status.STARTED, 0, "replacement old hold starts");
        status(hold.start(6, 4, 501, 3, 12), TechniqueHoldLifecycle.Status.REPLACED, 0, "newer start replaces active hold");
        status(hold.cancel(5, 1), TechniqueHoldLifecycle.Status.STALE, 0, "old cancel cannot cancel replacement");
        check(hold.isActive() && hold.activeRequestId() == 6 && hold.activeAbilityIndex() == 4, "replacement remains active");
        status(hold.release(6, 4, 506), TechniqueHoldLifecycle.Status.RELEASED, 5, "replacement releases normally");

        status(hold.start(7, 2, 600, 2, 10), TechniqueHoldLifecycle.Status.STARTED, 0, "mismatch test starts");
        status(hold.release(7, 3, 604), TechniqueHoldLifecycle.Status.STALE, 0, "wrong ability cannot release active hold");
        check(hold.isActive(), "mismatched release leaves hold intact");
        status(hold.cancel(7, 2), TechniqueHoldLifecycle.Status.CANCELLED, 0, "matching cancel works");

        status(hold.release(8, 2, 700), TechniqueHoldLifecycle.Status.STALE, 0, "release arriving before start is tombstoned");
        status(hold.start(8, 2, 701, 2, 10), TechniqueHoldLifecycle.Status.STALE, 0, "delayed start after release is rejected");
        status(hold.cancel(9, 2), TechniqueHoldLifecycle.Status.STALE, 0, "cancel arriving before start is tombstoned");
        status(hold.start(9, 2, 702, 2, 10), TechniqueHoldLifecycle.Status.STALE, 0, "delayed start after cancel is rejected");

        status(hold.start(11, 1, 800, 2, 10), TechniqueHoldLifecycle.Status.STARTED, 0, "monotonic sequence may skip lost IDs");
        status(hold.start(10, 1, 801, 2, 10), TechniqueHoldLifecycle.Status.STALE, 0, "older reordered start rejected");
        check(hold.isActive() && hold.activeRequestId() == 11, "stale start cannot reset active timer");
        status(hold.invalidate(), TechniqueHoldLifecycle.Status.INVALIDATED, 0, "lifecycle invalidates active hold");
        check(!hold.isActive(), "invalidated hold is cleared");
        status(hold.start(11, 1, 802, 2, 10), TechniqueHoldLifecycle.Status.STALE, 0, "invalidated request cannot replay");
        status(hold.start(12, 1, 803, 0, 10), TechniqueHoldLifecycle.Status.INVALID, 0, "zero minimum is rejected");
        status(hold.start(13, 1, 803, 10, 2), TechniqueHoldLifecycle.Status.INVALID, 0, "max below minimum is rejected");
        status(hold.start(14, -1, 803, 2, 10), TechniqueHoldLifecycle.Status.INVALID, 0, "negative ability index is rejected");
        status(hold.start(15, 1, 803, 2, 10), TechniqueHoldLifecycle.Status.STARTED, 0, "valid hold recovers after invalid metadata");
        status(hold.release(15, 1, 800), TechniqueHoldLifecycle.Status.TOO_EARLY, 0, "backwards server tick cannot create charge time");
        status(hold.start(16, 1, 804, 2, 201), TechniqueHoldLifecycle.Status.INVALID, 0, "lifecycle enforces absolute charge maximum");
        status(hold.start(17, 1, 805, 2, 10), TechniqueHoldLifecycle.Status.STARTED, 0, "valid hold follows rejected excessive maximum");

        var bounded = new TechniqueHoldLifecycle();
        status(bounded.start(1025, 0, 900, 1, 5), TechniqueHoldLifecycle.Status.STALE, 0, "implausible request ID jump rejected");
        status(bounded.start(1024, 0, 900, 1, 5), TechniqueHoldLifecycle.Status.STARTED, 0, "bounded request ID jump accepted");

        var rejected = new TechniqueHoldLifecycle();
        check(!rejected.canAccept(0), "zero request ID cannot be accepted");
        status(rejected.start(1, 2, 1000, 2, 10), TechniqueHoldLifecycle.Status.STARTED, 0, "active hold for rejected-start checks");
        check(!rejected.canAccept(1), "duplicate active request ID cannot be accepted");
        check(rejected.canAccept(2), "next monotonic request ID can be accepted");
        status(rejected.reject(1), TechniqueHoldLifecycle.Status.STALE, 0, "duplicate rejected start cannot cancel active hold");
        check(rejected.isActive(), "duplicate rejected start leaves active hold intact");
        status(rejected.reject(2), TechniqueHoldLifecycle.Status.INVALID, 0, "new rejected start consumes its ID");
        check(rejected.isActive(), "rejected newer start does not cancel previous hold");
        status(rejected.start(2, 2, 1001, 2, 10), TechniqueHoldLifecycle.Status.STALE, 0, "rejected request cannot later start");
        status(rejected.release(1, 2, 1002), TechniqueHoldLifecycle.Status.RELEASED, 2, "previous hold can still finish after newer rejection");
        System.out.println("PASS " + checks + " checks");
    }
}