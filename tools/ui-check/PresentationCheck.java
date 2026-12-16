import com.cursedtech.client.HudRules;
import com.cursedtech.client.render.PresentationSettings;
import com.cursedtech.client.screen.UiLayout;

import java.util.Properties;

public final class PresentationCheck {
    private static int checked;
    private static void check(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
        checked++;
    }

    public static void main(String[] args) {
        Properties p = new Properties();
        check(PresentationSettings.read(p).equals(PresentationSettings.DEFAULTS), "first run");
        p.setProperty("quality", "ULTRA");
        p.setProperty("otherSetting", "preserved");
        p.setProperty("shake", "0.37");
        p.setProperty("flash", "0");
        p.setProperty("bloom", "3");
        p.setProperty("distortion", "-2");
        p.setProperty("particles", "NaN");
        p.setProperty("hudScale", "Infinity");
        p.setProperty("cinematicTitles", "false");
        p.setProperty("minimalHud", "true");
        p.setProperty("adaptive", "oops");
        PresentationSettings old = PresentationSettings.read(p);
        check(old.shake() == .37f && old.flash() == 0 && old.bloom() == 1 && old.distortion() == 0, "controls");
        check(old.particles() == 1 && old.hudScale() == 1 && old.adaptive(), "bad input");
        check(!old.cinematicTitles() && old.minimalHud(), "true and false");
        var changed = new PresentationSettings(.3f, .4f, .5f, .6f, .7f, 1.25f, true, false, false);
        changed.write(p);
        check(changed.equals(PresentationSettings.read(p)), "settings round trip");
        check("ULTRA".equals(p.getProperty("quality")) && "preserved".equals(p.getProperty("otherSetting")), "F9 and extensions");
        check(new PresentationSettings(1,1,1,1,1,99,false,true,true).hudScale() == 1.25f, "oversize HUD");
        check(new PresentationSettings(1,1,1,1,1,-1,false,true,true).hudScale() == .75f, "tiny HUD");
        check(HudRules.intro(2,false) == 0 && HudRules.intro(80,true) == 0, "titles disabled / late snapshot");
        check(HudRules.intro(5,true) == 1 && HudRules.intro(20,true) > 0, "opening");
        for (int i=14; i<36; i++) check(HudRules.intro(i,true) >= HudRules.intro(i+.5f,true), "smooth shrink");
        check(HudRules.edgeBlocks(-28) == 29 && HudRules.edgeBlocks(-.01) == 1, "inclusive danger edge");
        check(HudRules.edgeBlocks(0) == 1 && HudRules.edgeBlocks(1.2) == 2, "outside rounding");
        check(HudRules.overlap(0,0,45,28,18) && !HudRules.overlap(0,46,0,28,18), "strict spherical clash");
        check(HudRules.reason(true,9,4,0,50,false) == HudRules.Reason.MAXIMUM, "modifier");
        check(HudRules.reason(false,9,4,0,50,false) == HudRules.Reason.LOCK, "lock");
        check(HudRules.reason(false,0,4,0,50,false) == HudRules.Reason.COOLDOWN, "cooldown");
        check(HudRules.reason(false,0,0,49,50,false) == HudRules.Reason.ENERGY, "price");
        check(HudRules.reason(false,0,0,0,50,true) == HudRules.Reason.NONE, "creative");
        check(HudRules.reason(false,0,0,50,50,false) == HudRules.Reason.NONE, "exact balance");
        for (int[] display : new int[][]{{640,480},{1152,720},{1920,1080},{2560,1440}}) {
            for (int gui = 1; display[0]/gui>=320 && display[1]/gui>=240; gui++) {
                int w = display[0]/gui, h = display[1]/gui;
                for (float scale : new float[]{.75f,.9f,1,1.1f,1.25f}) {
                    float k = HudRules.scale(w,h,scale);
                    int sw = (int)(w/k), sh = (int)(h/k);
                    check(sw>=319 && sh>=191, "min viewport");
                    for (int flags=0;flags<8;flags++) for(int frame=0;frame<38;frame++) {
                        boolean panel = (flags&1)!=0, clash = (flags&2)!=0, effects=(flags&4)!=0;
                        var r = HudRules.banner(sw, sh, panel, clash, effects, HudRules.intro(frame,true));
                        check(r.x()>=3 && r.right()<=sw-3 && r.y()>=3, "bounds");
                        check(!panel || r.x()>=160, "no character collision");
                        check(r.w()>=148 && r.bottom()<=sh/2-12, "min title width; crosshair clear");
                    }
                }
                var layout = UiLayout.menu(w,h,0);
                for (int i=0;i<5;i++) {
                    var r = layout.detail().part(i,5,4,false).part(0,2,6,true);
                    check(r.h()>=19 && r.w()>=125, "settings hit area");
                }
            }
        }
        System.out.println("PRESENTATION_OK: " + checked + " assertions, four resolutions at every vanilla GUI scale");
    }
}
