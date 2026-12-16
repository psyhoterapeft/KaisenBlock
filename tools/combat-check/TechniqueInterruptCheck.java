import com.cursedtech.ability.TechniqueInterruptRules;

public class TechniqueInterruptCheck {
    private static int checks;
    private static void check(boolean ok, String name) {
        if (!ok) throw new AssertionError(name);
        checks++;
        System.out.println("PASS " + name);
    }

    public static void main(String[] args) {
        check(TechniqueInterruptRules.shouldInterrupt(true, false, true), "confirmed hostile damage interrupts");
        check(!TechniqueInterruptRules.shouldInterrupt(false, false, true), "no applied damage does not interrupt");
        check(!TechniqueInterruptRules.shouldInterrupt(true, true, true), "fully blocked damage does not interrupt");
        check(!TechniqueInterruptRules.shouldInterrupt(true, false, false), "ally or environment does not interrupt");
        check(!TechniqueInterruptRules.shouldInterrupt(false, true, true), "parry or dodge without damage does not interrupt");
        check(TechniqueInterruptRules.shouldInterrupt(true, false, true), "guard break with actual damage interrupts");
        check(!TechniqueInterruptRules.shouldInterrupt(false, false, false), "missing attacker does not interrupt");
        System.out.println("PASS " + checks + " checks");
    }
}
