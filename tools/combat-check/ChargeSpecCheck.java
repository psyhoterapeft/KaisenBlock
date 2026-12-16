import com.cursedtech.ability.ChargeSpec;

public class ChargeSpecCheck {
    private static int checks;
    private static void check(boolean ok, String name) {
        if (!ok) throw new AssertionError(name);
        checks++;
        System.out.println("PASS " + name);
    }
    private static void invalid(int min, int max, String name) {
        boolean rejected = false;
        try { new ChargeSpec(min, max); } catch (IllegalArgumentException expected) { rejected = true; }
        check(rejected, name);
    }
    public static void main(String[] args) {
        var spec = new ChargeSpec(5, 40);
        check(spec.minTicks() == 5 && spec.maxTicks() == 40, "server charge bounds retained");
        check(new ChargeSpec(1, 1).maxTicks() == 1, "single-tick charge is valid");
        check(new ChargeSpec(12, ChargeSpec.MAX_ALLOWED_TICKS).maxTicks() == 200, "global maximum accepted");
        invalid(0, 10, "zero minimum rejected");
        invalid(-1, 10, "negative minimum rejected");
        invalid(10, 9, "maximum below minimum rejected");
        invalid(1, 201, "unbounded charge rejected");
        System.out.println("PASS " + checks + " checks");
    }
}