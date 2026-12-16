import com.cursedtech.ability.ProjectileChargeProfile;
import com.cursedtech.ability.TechniqueHoldLifecycle;

public class ProjectileChargeCheck {
    private static int checks;
    private static void check(boolean ok, String name) {
        if (!ok) throw new AssertionError(name);
        checks++;
    }
    private static boolean near(double a, double b) { return Math.abs(a-b)<0.0001; }
    public static void main(String[] args) {
        var red = ProjectileChargeProfile.RED;
        var fuga = ProjectileChargeProfile.FUGA;
        check(red.minTicks()==6 && red.maxTicks()==11, "red charge bounds");
        check(fuga.minTicks()==10 && fuga.maxTicks()==21, "fuga charge bounds");
        var r=red.at(11); var f=fuga.at(21);
        check(near(r.damage(),16) && near(r.scale(),1.16) && near(r.speed(),2.4), "red full charge unchanged");
        check(near(f.damage(),24) && near(f.scale(),1.95) && near(f.speed(),2.6), "fuga full charge unchanged");
        for (var profile : new ProjectileChargeProfile[]{red, fuga, ProjectileChargeProfile.MAXIMUM_FUGA}) {
            var low=profile.at(profile.minTicks());
            var high=profile.at(profile.maxTicks());
            check(low.equals(profile.at(-1)), "lower clamp");
            check(high.equals(profile.at(999)), "upper clamp");
            check(low.damage()<high.damage() && low.scale()<high.scale() && low.speed()<high.speed(), "partial charge lower");
            for(int i=profile.minTicks()+1;i<=profile.maxTicks();i++) {
                var a=profile.at(i-1); var b=profile.at(i);
                check(a.damage()<b.damage() && a.scale()<b.scale() && a.speed()<b.speed(), "monotonic profile");
            }
            var lifecycle=new TechniqueHoldLifecycle();
            lifecycle.start(1,0,100,profile.minTicks(),profile.maxTicks());
            check(lifecycle.release(1,0,100+profile.minTicks()-1).status()==TechniqueHoldLifecycle.Status.TOO_EARLY,"early cancel");
            lifecycle.start(2,0,200,profile.minTicks(),profile.maxTicks());
            check(lifecycle.release(2,0,200+profile.minTicks()).chargeTicks()==profile.minTicks(),"minimum release");
            lifecycle.start(3,0,300,profile.minTicks(),profile.maxTicks());
            var result=lifecycle.tick(300+profile.maxTicks());
            check(result.status()==TechniqueHoldLifecycle.Status.AUTO_RELEASED && result.chargeTicks()==profile.maxTicks(),"max auto release");
            check(lifecycle.release(3,0,400).status()==TechniqueHoldLifecycle.Status.STALE,"no duplicate release");
        }
        System.out.println("PASS "+checks+" checks");
    }
}
