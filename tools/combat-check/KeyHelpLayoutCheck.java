package com.cursedtech.client.screen;

import static com.cursedtech.client.screen.KeyHelpLayout.*;

public final class KeyHelpLayoutCheck {
    private static int checks;
    private static void check(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
        checks++;
    }

    private static void sized(int width, int height) {
        Frame f = frame(width, height);
        Rect screen = new Rect(0, 0, width, height);
        check(screen.contains(f.panel()), "panel bounds " + width + "x" + height);
        for (Rect child : new Rect[] { f.mode(), f.character(), f.body(), f.change(), f.rebind(), f.done() }) {
            check(child.w() > 0 && child.h() > 0 && f.panel().contains(child), "child " + child + " / " + f);
        }
        check(f.mode().right() <= f.character().x() && f.mode().bottom() <= f.body().y()
            && f.character().bottom() <= f.body().y(), "badges are outside list");
        check(f.body().bottom() <= f.change().y() && f.change().right() <= f.rebind().x()
            && f.rebind().right() <= f.done().x(), "footer is fixed/non-overlapping");
        check(f.body().h() >= 26 && f.body().w() >= 100, "native text remains readable");
        check(f.change().h() >= 19 && f.done().h() >= 19
            && f.change().w() >= 45 && f.done().w() >= 31, "buttons target size");
        int content = f.body().h() * 3;
        Scrollbar bar = scrollbar(f.body(), content, 0);
        check(bar.track().contains(bar.thumb()) && bar.thumb().y() == f.body().y(), "thumb at top");
        Scrollbar last = scrollbar(f.body(), content, content);
        check(last.track().contains(last.thumb()) && last.thumb().bottom() == f.body().bottom(), "thumb at bottom");
        check(last.drag(last.thumb().y(), 0) == scrollMax(f.body(), content), "draggable through bottom");
        check(last.drag(-100, 0) == 0, "draggable through top");
        check(scrollbar(f.body(), 10, 0).max() == 0, "short list needs no scrollbar");
        Caps pair = caps(f.body().w() - 34, 26, 60);
        check(pair.width() <= (f.body().w() - 34) / 2 && pair.first() >= 19 && pair.second() >= 19,
            "narrow chord never overlaps label");
        Caps cap = caps(f.body().w() - 34, 180, 0);
        check(cap.width() <= (f.body().w() - 34) / 2 && cap.second() == 0, "clip long devices, not labels");
    }

    public static void main(String[] args) {
        for (int[] viewport : new int[][] {{220, 134}, {256, 150}, {320, 180}, {384, 216}, {640, 430}, {1280, 720}}) {
            sized(viewport[0], viewport[1]);
        }
        Rect view = new Rect(16, 16, 240, 100);
        check(reveal(view, 650, 6, 70, 95) == 6, "visible row stable");
        check(reveal(view, 650, 0, 110, 142) == 42, "keyboard brings next row into view");
        check(reveal(view, 650, 42, 0, 30) == 0, "up brings row above into view");
        check(reveal(view, 650, 42, 100, 340) == 100, "surprisingly long translation still starts at row top");
        check(reveal(view, 650, 1000, 630, 650) == 550, "end clamped");
        check(reveal(view, 100, 50, 20, 50) == 0, "resize clears excess scroll");
        System.out.println("KeyHelpLayoutCheck PASS " + checks);
    }
}
