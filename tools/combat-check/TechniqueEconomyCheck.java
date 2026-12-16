import com.cursedtech.combat.EnergyRhythm;
import com.cursedtech.combat.TechniqueComboRules;
import java.util.UUID;

/** Standalone payment and regeneration checks; no game, client clock or packet input. */
public final class TechniqueEconomyCheck {
    private static int checks;
    private static void check(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
        checks++;
    }
    private static void eq(float actual, float expected, String label) {
        check(Math.abs(actual - expected) < .0001f, label + ": " + actual + " != " + expected);
    }
    private static void advance(EnergyRhythm r, int ticks) {
        for (int i = 0; i < ticks; i++) r.tick();
    }

    public static void main(String[] args) {
        EnergyRhythm r = new EnergyRhythm();
        for (float invalid : new float[]{Float.NaN, Float.NEGATIVE_INFINITY, Float.POSITIVE_INFINITY, -1}) {
            check(!EnergyRhythm.canPay(invalid, 1), "invalid available balance");
            check(!EnergyRhythm.canPay(145, invalid), "invalid price");
        }
        check(!EnergyRhythm.canPay(71.99f, 72), "maximum requires entire price");
        check(EnergyRhythm.canPay(72, 72), "exact payment accepted");
        r.reset(72);
        eq(r.spend(72, 72), 0, "last point is spendable");
        r.observe(72); // an unrelated credit entirely masked this debit in the same tick
        eq(r.multiplier(false, false, false), .35f, "paid despite positive net balance");
        advance(r, 19);
        eq(r.multiplier(false, false, false), .35f, "full spend window");
        r.paid(0);
        advance(r, 1);
        eq(r.multiplier(false, false, false), .60f, "free cast does not refresh spend");
        advance(r, 60);
        eq(r.multiplier(false, false, false), 1, "idle after 80 ticks");

        r.reset(60);
        float guarded = r.spend(60, .45f);
        r.observe(guarded);
        eq(r.multiplier(true, false, false), 0, "guard blocks regeneration");
        eq(r.multiplier(false, false, false), 1, "guard drain alone stays below threshold");
        r.snapshot(r.spend(guarded, 1));
        eq(r.multiplier(false, false, false), .35f, "passive spent after sampling");
        eq(r.multiplier(false, false, true), .2f, "burnout still wins");
        eq(r.multiplier(true, false, true), 0, "guard still wins");

        r.reset(220);
        float available = 220 - 142;
        available = r.spend(available, 5);
        eq(EnergyRhythm.refund(available, 142, 220), 215, "refund preserves independent drain");
        eq(EnergyRhythm.refund(100, 142, 220), 220, "refund capped after regeneration");
        eq(EnergyRhythm.refund(72.5f, 54, 220), 126.5f, "fractional reservation return");
        eq(EnergyRhythm.refund(0, 0, 220), 0, "creative payment cannot mint energy");
        float restored = EnergyRhythm.refund(0, 142, 220);
        check(EnergyRhythm.canPay(restored, 72), "replacing hold includes old reservation");
        eq(restored - 72, 70, "replace maximum purple with maximum blue");

        // Start from the full reservoir: debit before either capped credit, never afterwards.
        UUID target = new UUID(3, 5);
        var open = TechniqueComboRules.hit(null, "divergent_fist", target, 40, 4);
        var finish = TechniqueComboRules.hit(open.next(), "black_flash", target, 55, 4);
        check(finish.next() == null && finish.bonus() != null, "one consumed chain");
        r.reset(145);
        float energy = r.spend(145, 24);
        energy = Math.min(145, energy + 10);
        energy = Math.min(145, energy + finish.bonus().energy());
        eq(energy, 135, "crit and combo both retained at full energy");
        eq(r.spend(r.spend(r.spend(220, 90), 96), 34), 0,
            "existing Void, Purple, Red sequence remains affordable");
        System.out.println("PASS " + checks + " technique economy checks");
    }
}
