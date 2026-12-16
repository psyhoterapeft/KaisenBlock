package com.cursedtech.client.screen;

/** Scaled-pixel geometry shared by painting and hit testing. No client, font, or frame-time dependency. */
public final class UiLayout {
    public static final int RADIAL_EDGE = 11;
    private static final int ROSTER_GAP = 4;
    private UiLayout() {}

    public record Rect(int x, int y, int w, int h) {
        public int right() { return x + w; }
        public int bottom() { return y + h; }
        public int centerX() { return x + w / 2; }
        public int centerY() { return y + h / 2; }
        public boolean contains(double mx, double my) {
            return mx >= x && mx < right() && my >= y && my < bottom();
        }
        public Rect part(int index, int count, int gap, boolean horizontal) {
            int run = horizontal ? w : h;
            gap = Math.min(gap, run / count);
            int net = Math.max(0, run - gap * (count - 1));
            int start = index * net / count + index * gap;
            int size = (index + 1) * net / count - index * net / count;
            return horizontal ? new Rect(x + start, y, size, h) : new Rect(x, y + start, w, size);
        }
    }

    public record Menu(Rect frame, Rect header, Rect roster, Rect detail, Rect footer, boolean side) {
        public Rect card(int i, int count) { return roster.part(i, count, ROSTER_GAP, !side); }
    }

    public static Menu menu(int width, int height, int characters) {
        int mx = Math.min(12, width / 32), my = Math.min(10, height / 48);
        int w = Math.min(width - 2 * mx, characters > 0 ? 652 : 528);
        int h = Math.min(height - 2 * my, 372);
        Rect frame = new Rect((width - w) / 2, (height - h) / 2, w, h);
        boolean low = h < 162;
        int pad = Math.min(w / 8, low ? 6 : w < 350 ? 8 : 12);
        int gap = low ? 4 : 7;
        int head = Math.min(Math.max(0, h / 4), low ? 20 : h < 246 ? 30 : 38);
        int foot = Math.min(Math.max(0, h / 4), low ? 22 : 25);
        int x = frame.x + pad, innerW = w - 2 * pad, y = frame.y + pad;
        Rect header = new Rect(x, y, innerW, head);
        Rect footer = new Rect(x, Math.max(header.bottom(), frame.bottom() - pad - foot), innerW, foot);
        int bodyY = header.bottom() + gap;
        Rect body = new Rect(x, bodyY, innerW, Math.max(0, footer.y - gap - bodyY));

        if (characters == 0) return new Menu(frame, header, new Rect(x, bodyY, 0, 0), body, footer, false);
        boolean side = w >= 484 && body.h >= characters * 30 + (characters - 1) * ROSTER_GAP;
        if (side) {
            int railW = Math.min(154, body.w / 3), railH = Math.min(body.h, characters * 50 + (characters - 1) * ROSTER_GAP);
            Rect roster = new Rect(x, bodyY, railW, railH);
            return new Menu(frame, header, roster, new Rect(roster.right() + gap, bodyY,
                body.right() - roster.right() - gap, body.h), footer, true);
        }
        int railH = Math.min(Math.max(0, body.h - gap), low ? 26 : h < 246 ? 33 : 38);
        Rect roster = new Rect(x, bodyY, innerW, railH);
        Rect detail = new Rect(x, roster.bottom() + gap, innerW, Math.max(0, body.bottom() - roster.bottom() - gap));
        return new Menu(frame, header, roster, detail, footer, false);
    }

    public record Radial(int cx, int cy, int radius, int deadZone, Rect tooltip) {}

    /** Keep the default newly grabbed cursor at screen center inside the neutral sector. */
    public static Radial radial(int width, int height) {
        int cx = width / 2;
        if (width >= 630 && height >= 192) {
            int cy = height / 2, radius = Math.max(1, Math.min(108, cy - RADIAL_EDGE - 6));
            int left = cx + radius + RADIAL_EDGE + 10;
            int w = Math.min(282, width - left - 12);
            int h = Math.min(132, height - 14);
            return new Radial(cx, cy, radius, Math.min(30, Math.max(8, radius / 3)),
                new Rect(left, cy - h / 2, w, h));
        }
        int inset = Math.min(6, Math.min(width, height) / 18);
        int h = Math.min(64, height / 4);
        int y = height - inset - h;
        int cy = height / 2 - Math.min(10, height / 20);
        int max = Math.min(Math.min(cx, cy), y - cy - 4) - RADIAL_EDGE;
        int radius = Math.max(1, Math.min(108, max));
        int w = Math.max(0, Math.min(350, width - 2 * inset));
        return new Radial(cx, cy, radius, Math.min(radius - 1, Math.max(12, Math.min(30, radius / 3))),
            new Rect((width - w) / 2, y, w, h));
    }

    public static int cycle(int index, int delta, int count) {
        return count == 0 ? -1 : Math.floorMod(index + delta, count);
    }

    public static int scroll(int offset, int contentHeight, int viewportHeight) {
        return Math.max(0, Math.min(offset, Math.max(0, contentHeight - viewportHeight)));
    }

    public static int reveal(int offset, int viewportHeight, int top, int end, int contentHeight) {
        if (top < offset || end - top > viewportHeight) offset = top;
        else if (end > offset + viewportHeight) offset = end - viewportHeight;
        return scroll(offset, contentHeight, viewportHeight);
    }
}
