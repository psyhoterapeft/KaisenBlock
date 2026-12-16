package com.cursedtech.client.screen;

/** Integer GUI geometry. This is intentionally independent of Minecraft's renderer. */
final class KeyHelpLayout {
    static final int CAP_GAP = 12;

    record Rect(int x, int y, int w, int h) {
        int right() { return x + w; }
        int bottom() { return y + h; }
        boolean contains(double px, double py) {
            return px >= x && px < right() && py >= y && py < bottom();
        }
        boolean contains(Rect other) {
            return other.x >= x && other.y >= y && other.right() <= right() && other.bottom() <= bottom();
        }
    }

    record Frame(Rect panel, Rect mode, Rect character, Rect body,
                 Rect change, Rect rebind, Rect done, boolean compact) {}
    record Caps(int first, int second) {
        int width() { return first + (second > 0 ? CAP_GAP + second : 0); }
    }

    record Scrollbar(Rect track, Rect thumb, int max) {
        int drag(double mouseY, int thumbGrab) {
            int travel = track.h - thumb.h;
            if (max == 0 || travel <= 0) return 0;
            double fraction = (mouseY - track.y - thumbGrab) / travel;
            return (int) Math.round(Math.clamp(fraction, 0, 1) * max);
        }
    }

    private KeyHelpLayout() {}

    static Frame frame(int width, int height) {
        int edge = Math.clamp(Math.min(width, height) / 26, 2, 12);
        int w = Math.max(1, Math.min(484, width - 2 * edge));
        int h = Math.max(1, Math.min(470, height - 2 * edge));
        int x = (width - w) / 2;
        int y = (height - h) / 2;
        int inset = w >= 330 ? 14 : 8;
        boolean compact = h < 213;
        int left = x + inset;
        int inner = Math.max(1, w - inset * 2);
        int gap = w < 330 ? 5 : 8;
        Rect panel = new Rect(x, y, w, h);
        int metaY = y + (compact ? 24 : 38);
        int modeW = (inner - gap) * 44 / 100;
        Rect mode = new Rect(left, metaY, modeW, 24);
        Rect character = new Rect(mode.right() + gap, metaY, inner - modeW - gap, 24);
        int footH = compact ? 21 : 23;
        int footY = panel.bottom() - footH - inset;
        int doneW = Math.min(74, inner / 5 + 6);
        int changeW = (inner - doneW - 2 * gap) / 2;
        Rect change = new Rect(left, footY, changeW, footH);
        Rect rebind = new Rect(change.right() + gap, footY, inner - doneW - changeW - 2 * gap, footH);
        Rect done = new Rect(rebind.right() + gap, footY, doneW, footH);
        int listY = mode.bottom() + 8;
        Rect body = new Rect(left, listY, inner, Math.max(1, footY - listY - 8));
        return new Frame(panel, mode, character, body, change, rebind, done, compact);
    }

    /** At least half the row is always available to the translated action text. */
    static Caps caps(int width, int firstText, int secondText) {
        int budget = Math.max(1, width / 2);
        int first = Math.max(23, firstText + 12);
        if (secondText <= 0) return new Caps(Math.min(budget, first), 0);
        budget = Math.max(2, budget - CAP_GAP);
        int second = Math.max(23, secondText + 12);
        if (first + second > budget) {
            int half = budget / 2;
            if (first <= half) second = budget - first;
            else if (second <= half) first = budget - second;
            else { first = half; second = budget - half; }
        }
        return new Caps(first, second);
    }

    static int scrollMax(Rect body, int contentHeight) { return Math.max(0, contentHeight - body.h); }

    static Scrollbar scrollbar(Rect body, int contentHeight, int scroll) {
        int max = scrollMax(body, contentHeight);
        Rect track = new Rect(body.right() - 6, body.y, 5, body.h);
        if (max == 0) return new Scrollbar(track, track, 0);
        int height = Math.clamp((int)((long) body.h * body.h / contentHeight), Math.min(15, body.h), body.h);
        int top = (int) Math.round((body.h - height) * (double) Math.clamp(scroll, 0, max) / max);
        return new Scrollbar(track, new Rect(track.x, track.y + top, track.w, height), max);
    }

    static int reveal(Rect body, int contentHeight, int scroll, int rowTop, int rowBottom) {
        int change = scroll;
        if (rowTop < scroll || rowBottom - rowTop >= body.h) change = rowTop;
        else if (rowBottom > scroll + body.h) change = rowBottom - body.h;
        return Math.clamp(change, 0, scrollMax(body, contentHeight));
    }
}
