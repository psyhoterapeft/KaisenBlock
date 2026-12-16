import com.cursedtech.ability.CastRelease;
import com.cursedtech.ability.FixedWindup;
import com.cursedtech.ability.ReleasedTimeline;
import com.cursedtech.ability.TechniqueCastLifecycle;

public class CastReleaseCheck {
    private static int checks;
    private static void check(boolean ok,String name) {
        if (!ok) throw new AssertionError(name);
        checks++;
    }
    public static void main(String[] args) {
        var instant=new CastRelease();
        check(!instant.released(),"pending cannot schedule released actions");
        check(!instant.canAccept(true),"unclassified successful caster cannot be accepted");
        check(instant.releaseNow(),"instant release");
        check(instant.released(),"released actions enabled");
        check(instant.canAccept(true),"successful immediate cast accepted");
        check(!instant.canAccept(false),"failed immediate action not accepted");
        check(!instant.releaseNow(),"instant cannot fire twice");
        check(!instant.prepare(),"released cannot enter windup");
        check(!instant.releasePrepared(),"cannot emit prepared release again");
        var fixed=new CastRelease();
        check(fixed.prepare(),"fixed preparation");
        check(fixed.canAccept(true),"successful preparation accepted before release");
        check(!fixed.canAccept(false),"failed preparation not accepted");
        check(!fixed.prepare(),"cannot prepare twice");
        check(!fixed.releaseNow(),"cannot bypass preparation");
        check(!fixed.released(),"no followups during windup");
        check(fixed.releasePrepared(),"prepared release");
        check(fixed.released(),"followups enabled");
        check(!fixed.releasePrepared(),"prepared release once");
        var pending=new CastRelease();
        check(!pending.releasePrepared(),"unprepared cast cannot fire fixed release");
        check(FixedWindup.COMBO.releaseTick()==1 && FixedWindup.COMBO.recoveryTicks()==22,"combo timing");
        for (int i=1;i<6;i++) check(ReleasedTimeline.comboFollowupDelay(i)+1==1+3*i,"combo tick "+i);
        check(ReleasedTimeline.COMBO_FINISH_DELAY+1==20,"combo finisher tick");
        check(ReleasedTimeline.DIVERGENT_DELAY==8,"divergent echo");
        check(ReleasedTimeline.DASH_TICKS==9,"dash duration");
        check(ReleasedTimeline.BLUE_TICKS==60,"blue duration");
        check(ReleasedTimeline.SHADOW_DURATION==96,"shadow duration");
        check(ReleasedTimeline.SHADOW_TRAIL_INTERVAL==5 && ReleasedTimeline.SHADOW_TRAIL_COUNT==19,"shadow trail");
        var lifecycle=new TechniqueCastLifecycle(1,1,22);
        check(lifecycle.tick(1)==TechniqueCastLifecycle.Event.RELEASE,"combo releases on first tick");
        check(!lifecycle.interrupt(),"released combo is not cancelled by damage");
        boolean invalid=false;
        try { ReleasedTimeline.comboFollowupDelay(0); } catch (IllegalArgumentException ex) {invalid=true;}
        check(invalid,"initial combo strike not a followup");
        System.out.println("PASS "+checks+" checks");
    }
}
