import com.cursedtech.ability.ChargedCastTiming;

public class ChargedTimingCheck {
    private static int checks;
    private static void check(boolean ok, String name) {
        if (!ok) throw new AssertionError(name);
        checks++;
        System.out.println("PASS " + name);
    }
    public static void main(String[] args) {
        var full = ChargedCastTiming.afterCharge(640, 32, 31);
        check(full.cooldownTicks() == 610, "full charge cooldown preserves activation-time accounting");
        check(full.recoveryTicks() == 2, "full charge recovery preserves activation-time accounting");
        var early = ChargedCastTiming.afterCharge(640, 32, 12);
        check(early.cooldownTicks() == 629, "early release cooldown includes charge time");
        check(early.recoveryTicks() == 21, "early release recovery includes charge time");
        var longCharge = ChargedCastTiming.afterCharge(20, 10, 31);
        check(longCharge.cooldownTicks() == 0, "cooldown may expire during long charge");
        check(longCharge.recoveryTicks() == 0, "recovery may expire during long charge");
        check(ChargedCastTiming.afterCharge(0, 1, 1).cooldownTicks() == 0, "zero cooldown remains zero");
        boolean invalid = false;
        try { ChargedCastTiming.afterCharge(-1, 2, 1); } catch (IllegalArgumentException expected) { invalid = true; }
        check(invalid, "negative cooldown rejected");
        System.out.println("PASS " + checks + " checks");
    }
}