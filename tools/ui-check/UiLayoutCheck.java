import com.cursedtech.client.screen.UiLayout;
import com.cursedtech.client.screen.UiLayout.Rect;

/** No Minecraft or graphics context is required. Coordinates are scaled GUI pixels. */
public final class UiLayoutCheck {
    private static int checks;
    private static void check(boolean value, String label) {
        if (!value) throw new AssertionError(label);
        checks++;
    }
    private static boolean inside(Rect small, Rect large) {
        return small.x() >= large.x() && small.y() >= large.y()
            && small.right() <= large.right() && small.bottom() <= large.bottom();
    }
    private static boolean overlaps(Rect a, Rect b) {
        return Math.max(a.x(), b.x()) < Math.min(a.right(), b.right())
            && Math.max(a.y(), b.y()) < Math.min(a.bottom(), b.bottom());
    }
    public static void main(String[] args) {
        int[][] windows = {{240,140},{320,180},{320,240},{426,240},{480,270},{540,176},
            {640,360},{854,480},{960,540},{1280,720},{1600,320},{320,1000}};
        for (int[] screen : windows) {
            int w = screen[0], h = screen[1];
            Rect bounds = new Rect(0,0,w,h);
            var menu = UiLayout.menu(w,h,5);
            check(inside(menu.frame(),bounds), "selection fits window");
            check(menu.frame().w() <= 652 && menu.frame().h() <= 372, "frame size bounded");
            check(inside(menu.roster(),menu.frame()) && inside(menu.detail(),menu.frame()), "body in frame");
            check(!overlaps(menu.roster(),menu.detail()), "roster and details cannot overlap");
            check(menu.detail().w() >= 170 && menu.detail().h() >= 36, "details readable without scaling");
            check(!overlaps(menu.header(),menu.detail()) && !overlaps(menu.footer(),menu.detail())
                && !overlaps(menu.footer(),menu.roster()), "fixed header and footer");
            for (int i = 0; i < 5; i++) {
                Rect card = menu.card(i,5);
                check(inside(card, menu.roster()) && card.w() >= 32 && card.h() >= 24, "legible card");
                check(card.contains(card.centerX(),card.centerY()), "center clickable");
                check(!card.contains(card.right(),card.y()) && !card.contains(card.x(),card.bottom()), "exclusive edges");
                for (int j = 0; j < i; j++) check(!overlaps(card,menu.card(j,5)), "distinct hit areas");
            }

            var techniques = UiLayout.menu(w,h,0);
            check(inside(techniques.detail(),techniques.frame()) && techniques.roster().h()==0, "J detail fills body");
            check(!overlaps(techniques.header(),techniques.detail()) && !overlaps(techniques.footer(),techniques.detail()), "J navigation fixed");
            Rect change = techniques.footer().part(0,2,6,true);
            Rect mode = techniques.footer().part(1,2,6,true);
            check(change.w()>=94 && inside(change,techniques.footer()) && !overlaps(change,mode), "footer controls in reach");

            var radial = UiLayout.radial(w,h);
            check(inside(radial.tooltip(),bounds), "tooltip stays in window");
            int radius = radial.radius() + UiLayout.RADIAL_EDGE;
            Rect disk = new Rect(radial.cx()-radius, radial.cy()-radius, 2*radius, 2*radius);
            check(inside(disk,bounds), "all sectors stay in window");
            check(!overlaps(disk,radial.tooltip()), "tooltip doesn't cover sectors");
            check(radial.deadZone() > 0 && radial.deadZone() < radial.radius(), "central dead zone");
        }
        check(UiLayout.menu(640, 360, 5).side(), "wide layout uses roster sidebar");
        check(!UiLayout.menu(426, 240, 5).side(), "narrow layout uses a horizontal roster");
        check(!UiLayout.menu(640, 160, 5).side(), "short layout doesn't squeeze vertical roster");
        check(UiLayout.cycle(0,-1,5)==4 && UiLayout.cycle(4,1,5)==0, "arrows wrap");
        check(UiLayout.scroll(-20,200,100)==0 && UiLayout.scroll(120,200,100)==100, "scroll limits");
        check(UiLayout.scroll(30,50,100)==0, "no scroll for fitting content");
        check(UiLayout.reveal(0,100,170,190,300)==90, "scroll to new lower row");
        check(UiLayout.reveal(120,100,80,97,300)==80, "scroll to new upper row");
        check(UiLayout.reveal(120,100,30,160,300)==30, "tall card keeps title reachable");
        check(UiLayout.reveal(80,100,96,156,300)==80, "already visible doesn't jump");
        System.out.println("PASS "+checks+" UI layout checks");
    }
}
