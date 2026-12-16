import com.cursedtech.ability.ShadowKind;
import com.cursedtech.combat.ShadowRules;
import static com.cursedtech.ability.ShadowKind.*;
import static com.cursedtech.combat.ShadowRules.Phenomenon.*;

public final class ShadowRulesCheck {
    private static int checks;
    private static void test(boolean ok, String id) {
        ++checks;
        if (!ok) throw new AssertionError(id);
    }
    public static void main(String[] args) {
        test(ShadowKind.values().length == 7, "seven distinct forms");
        int progress = 0;
        test(ShadowRules.unlocked(TOAD, progress) && ShadowRules.unlocked(RABBIT_ESCAPE, progress), "starter forms");
        test(!ShadowRules.unlocked(MAX_ELEPHANT, progress) && ShadowRules.selected(99, progress) == TOAD, "forged selection");
        progress = ShadowRules.master(progress, TOAD);
        test(!ShadowRules.unlocked(MAX_ELEPHANT, progress), "not both starters");
        progress = ShadowRules.master(progress, RABBIT_ESCAPE);
        test(ShadowRules.unlocked(MAX_ELEPHANT, progress) && !ShadowRules.unlocked(GREAT_SERPENT, progress), "require older form");
        test(ShadowRules.next(TOAD, progress) == RABBIT_ESCAPE && ShadowRules.next(MAX_ELEPHANT, progress) == TOAD, "cycle learned");
        test(ShadowRules.master(progress, MAHORAGA) == progress, "can't forge later mastery");
        for (ShadowKind form : new ShadowKind[]{MAX_ELEPHANT, GREAT_SERPENT, ROUND_DEER, PIERCING_OX, MAHORAGA}) {
            test(ShadowRules.unlocked(form, progress), "reachable " + form);
            progress = ShadowRules.master(progress, form);
        }
        test(progress == 127 && ShadowRules.selected(MAHORAGA.ordinal(), progress) == MAHORAGA, "persist full progression");
        test(ShadowRules.remaining(100, 110) == 0 && ShadowRules.remaining(200, 101) == 99
            && ShadowRules.remaining(Long.MAX_VALUE, 1) == ShadowKind.MAX_COOLDOWN, "bounded persistent cooldown");
        test(ShadowRules.admit(false, 0, 0) && !ShadowRules.admit(false, 4, 4), "dimension cap");
        test(!ShadowRules.admit(false, 0, 16) && ShadowRules.admit(true, 4, 16), "replacement cannot add slots");
        test(ShadowRules.oxPower(0) == 10 && ShadowRules.oxPower(50) == 23 && ShadowRules.oxPower(-5) == 10
            && ShadowRules.oxPower(12) > ShadowRules.oxPower(4), "bounded monotone straight-charge damage");

        var wheel = new ShadowRules.Adaptation();
        test(wheel.multiplier(HEAT) == 1 && wheel.wheelStep() == 0, "starts vulnerable");
        test(!wheel.observe(HEAT, 0) && !wheel.observe(HEAT, 1) && !wheel.observe(HEAT, 10), "same-tick spam resistance");
        test(wheel.observe(HEAT, 20) && wheel.wheelStep() == 1 && wheel.multiplier(HEAT) == .88f, "first partial adaptation");
        test(wheel.multiplier(MELEE) == 1 && wheel.multiplier(TECHNIQUE) == 1, "categories remain independent");
        test(!wheel.observe(HEAT, 25) && !wheel.observe(HEAT, 30) && !wheel.observe(HEAT, 40)
            && wheel.observe(HEAT, 50), "no wheel burst within step grace");
        for (int tick = 60; tick <= 550; tick += 10) wheel.observe(HEAT, tick);
        test(wheel.wheelStep() == 3 && wheel.multiplier(HEAT) == .64f && wheel.percent(HEAT) == 36, "never immune");
        test(!wheel.observe(MELEE, 600) && !wheel.observe(MELEE, 610) && wheel.observe(MELEE, 620)
            && wheel.wheelStep() == 4 && wheel.multiplier(HEAT) == .64f, "wheel reveals other phenomena");
        test(new ShadowRules.Adaptation().multiplier(HEAT) == 1 && !wheel.observe(null, 800), "no saved resistance or unclassified hits");
        System.out.println("SHADOW_RULES_OK: " + checks + " assertions, no game runtime");
    }
}

