import com.cursedtech.ability.TechniqueCastLifecycle;
import com.cursedtech.ability.FixedWindup;

public class FixedWindupCheck {
    private static int checks;
    private static void check(boolean ok, String name) {
        if (!ok) throw new AssertionError(name);
        checks++;
    }

    public static void main(String[] args) {
        int[][] expected = {{3,4},{1,9},{13,14},{5,6},{10,12},{1,22}};
        FixedWindup[] profiles = FixedWindup.values();
        check(profiles.length == expected.length, "all migrated profiles");
        for (int i=0; i<profiles.length; i++) {
            var profile=profiles[i];
            int release=expected[i][0], recovery=expected[i][1];
            check(profile.releaseTick()==release && profile.recoveryTicks()==recovery, profile+" old timing");
            var cast=new TechniqueCastLifecycle(10,profile.releaseTick(),profile.recoveryTicks());
            int releases=0, completes=0;
            for (int tick=1;tick<=recovery+2;tick++) {
                var event=cast.tick(10);
                if (event==TechniqueCastLifecycle.Event.RELEASE) {
                    releases++;
                    check(tick==release,profile+" release exact");
                    check(!cast.interrupt(),profile+" released cast cannot interrupt");
                }
                if (event==TechniqueCastLifecycle.Event.COMPLETE) {
                    completes++;
                    check(tick==recovery,profile+" recovery exact");
                }
            }
            check(releases==1 && completes==1,profile+" one release and completion");
            var abort=new TechniqueCastLifecycle(10,release,recovery);
            for (int tick=1;tick<release;tick++) abort.tick(10);
            check(abort.invalidate(),profile+" cancellation needs cleanup before release");
            check(!abort.invalidate(),profile+" cancellation cleanup one shot");
            check(abort.tick(10)==TechniqueCastLifecycle.Event.NONE,profile+" no release after abort");
            var released=new TechniqueCastLifecycle(10,release,recovery);
            for (int tick=1;tick<=release;tick++) released.tick(10);
            check(!released.invalidate(),profile+" no windup cleanup after release");
        }
        check(FixedWindup.cleaveFollowupDelay(1)==2, "second cut at tick three");
        check(FixedWindup.cleaveFollowupDelay(2)==4, "third cut at tick five");
        check(FixedWindup.cleaveFollowupDelay(3)==6, "last cut at tick seven");
        boolean rejected=false;
        try { FixedWindup.cleaveFollowupDelay(0); } catch(IllegalArgumentException ex) { rejected=true; }
        check(rejected,"first cut must be release, not delayed");
        System.out.println("PASS "+checks+" checks");
    }
}
