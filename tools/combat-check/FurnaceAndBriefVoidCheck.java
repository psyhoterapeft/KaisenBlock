import com.cursedtech.ability.FurnaceRules;
import com.cursedtech.domain.BriefVoidRules;
import com.cursedtech.combat.PvpBalance;

public final class FurnaceAndBriefVoidCheck {
    private static void must(boolean ok, String message) { if (!ok) throw new AssertionError(message); }

    public static void main(String[] args) {
        var fluid = new FurnaceRules.Window();
        long lease = fluid.lease();
        must(!fluid.ready(190), "unqualified");
        must(fluid.mark(FurnaceRules.Primer.CLEAVE, 200, lease) && !fluid.ready(200), "only Cleave");
        must(!fluid.consume(200, lease), "premature spend");
        must(fluid.mark(FurnaceRules.Primer.DISMANTLE, 220, lease) && fluid.ready(220), "unordered alternating contacts");
        must(fluid.ready(200 + FurnaceRules.WINDOW_TICKS - 1), "expired one tick early");
        must(!fluid.ready(200 + FurnaceRules.WINDOW_TICKS), "slow charge can keep stale primer");
        must(!fluid.ready(199) && !fluid.ready(206), "clock regression unlocked");
        must(fluid.consume(221, lease) && !fluid.ready(221), "single use");
        must(!fluid.mark(FurnaceRules.Primer.DISMANTLE, 222, lease), "in-flight pre-release Dismantle could re-prime");
        lease = fluid.lease();
        must(fluid.mark(FurnaceRules.Primer.CLEAVE, 230, lease), "new contact discarded");
        fluid.clear();
        must(!fluid.mark(FurnaceRules.Primer.DISMANTLE, 231, lease), "stale epoch accepted");
        must(!fluid.ready(231), "reset bypass");
        for (int launch : new int[]{0, 7, 9}) for (int impact : new int[]{0, 7, 9})
            for (int victim : new int[]{0, 7, 9}) {
                float bonus = FurnaceRules.shrineBonus(24f, launch, impact, victim);
                must(bonus == (launch != 0 && launch == impact && launch == victim ? 3f : 0f), "outside Shrine or re-opened");
            }
        must(FurnaceRules.shrineBonus(10f,7,7,7) == 1.5f, "uncapped proportional bonus");
        must(FurnaceRules.shrineBonus(Float.NaN,7,7,7) == 0f && FurnaceRules.shrineBonus(-6f,7,7,7) == 0f,"invalid power");
        must(BriefVoidRules.ACTIVE_TICKS == 4 && BriefVoidRules.RADIUS < 19
            && BriefVoidRules.COST > 90 && BriefVoidRules.COOLDOWN == 1800
            && BriefVoidRules.RECOVERY_TICKS > BriefVoidRules.STARTUP_TICKS + BriefVoidRules.ACTIVE_TICKS
            && BriefVoidRules.PULSE_DAMAGE < 6, "brief Void balance");
        must(BriefVoidRules.PULSE_TICK > 0 && BriefVoidRules.PULSE_TICK < BriefVoidRules.ACTIVE_TICKS,
            "brief pulse accidentally scheduled at/beyond close");
        must(PvpBalance.cooldown("void_fast", BriefVoidRules.COOLDOWN) == PvpBalance.cooldown("void_domain", 1800),
            "brief cast has a different effective PvP cooldown in the shared slot");
        System.out.println("FurnaceAndBriefVoidCheck PASS: 44 checks");
    }
}
