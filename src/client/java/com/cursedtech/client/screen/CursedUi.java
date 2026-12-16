package com.cursedtech.client.screen;

import com.cursedtech.client.ClientUtil;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.narration.NarrationMessageBuilder;
import net.minecraft.client.gui.widget.PressableWidget;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;

import java.util.List;
import java.util.function.IntSupplier;

/** A small, depth-independent UI palette. All rectangles use the Iris-safe GUI layer. */
public final class CursedUi {
    public static final int PANEL = 0xFF101720, SURFACE = 0xFF151E29, BORDER = 0xFF253140;
    public static final int ACCENT = 0xFF6DDCFF, INK = 0xFFF0F5FC, MUTED = 0xFFADBCCE;
    public static final int DIM = 0xFF8092A8, DANGER = 0xFFFF98A3, READY = 0xFFA8F1D0;
    private CursedUi() {}

    public static int tint(int rgb, int surface, float amount) {
        return 0xFF000000 | ClientUtil.mix(surface, rgb, amount);
    }

    public static int accent(int rgb) { return tint(rgb, INK, .64f); }

    public static void background(DrawContext ctx, int width, int height) {
        ClientUtil.gradient(ctx, 0, 0, width, height, 0xEA080B12, 0xF40C0B19);
        if (width > 30 && height > 30) {
            ClientUtil.fill(ctx, 12, 12, 30, 13, 0x50881C46);
            ClientUtil.fill(ctx, 12, 13, 13, 27, 0x50881C46);
            ClientUtil.fill(ctx, width - 30, height - 13, width - 12, height - 12, 0x406DDCFF);
            ClientUtil.fill(ctx, width - 13, height - 27, width - 12, height - 13, 0x406DDCFF);
        }
    }

    public static void panel(DrawContext ctx, int x, int y, int w, int h, int accentRgb) {
        if (w < 2 || h < 2) return;
        ClientUtil.gradient(ctx, x, y, x + w, y + h, tint(accentRgb, PANEL, .07f), PANEL);
        ClientUtil.border(ctx, x, y, w, h, BORDER);
        ClientUtil.fill(ctx, x + 1, y + 1, x + Math.min(w - 1, 25), y + 2, accent(accentRgb));
    }

    static void panel(DrawContext ctx, UiLayout.Rect rect, int accentRgb) {
        panel(ctx, rect.x(), rect.y(), rect.w(), rect.h(), accentRgb);
    }

    static int lineHeight(TextRenderer tr) { return tr.fontHeight + 2; }

    static List<OrderedText> wrap(TextRenderer tr, Text text, int width) {
        return tr.wrapLines(text, Math.max(1, width));
    }

    static int drawLines(DrawContext ctx, TextRenderer tr, List<OrderedText> lines, int x, int y, int color) {
        for (OrderedText line : lines) {
            ctx.drawText(tr, line, x, y, color, false);
            y += lineHeight(tr);
        }
        return y;
    }

    /** Used only for compact headers/badges/controls; full-length technique copy always wraps. */
    public static void fit(DrawContext ctx, TextRenderer tr, Text text, int x, int y,
                           int maxWidth, float nominalScale, int color, boolean centered) {
        if (maxWidth <= 0) return;
        int textWidth = Math.max(1, tr.getWidth(text));
        float scale = Math.min(nominalScale, maxWidth / (float) textWidth);
        if (scale <= 0f) return;
        var matrices = ctx.getMatrices();
        matrices.push();
        try {
            matrices.translate(x, y, 0);
            matrices.scale(scale, scale, 1);
            ctx.drawText(tr, text, centered ? -textWidth / 2 : 0, 0, color, false);
        } finally { matrices.pop(); }
    }

    static void header(DrawContext ctx, TextRenderer tr, UiLayout.Rect box, Text title, boolean selection, int color) {
        Text tag = Text.translatable(selection ? "gui.cursedtech.ui.roster" : "gui.cursedtech.ui.dossier");
        if (box.h() >= 28) {
            fit(ctx, tr, tag, box.x(), box.y() + 1, box.w() - 3, 1f, accent(color), false);
            fit(ctx, tr, title, box.x(), box.y() + 14, box.w() - 3, 1.35f, INK, false);
        } else {
            fit(ctx, tr, title, box.x(), box.y() + 4, box.w() - 3, 1.15f, INK, false);
        }
        ClientUtil.fill(ctx, box.x(), box.bottom() - 1, box.right(), box.bottom(), BORDER);
    }

    public static String seconds(int ticks) {
        if (ticks >= 200) return Integer.toString((int) Math.ceil(ticks / 20f));
        int tenths = Math.max(0, ticks + 1) / 2;
        return tenths / 10 + "." + tenths % 10;
    }

    static final class Button extends PressableWidget {
        private final Runnable action;
        private final TextRenderer textRenderer;
        private final IntSupplier color;
        private final boolean primary;

        Button(UiLayout.Rect rect, Text label, TextRenderer renderer, IntSupplier color, boolean primary, Runnable action) {
            super(rect.x(), rect.y(), rect.w(), rect.h(), label);
            this.action = action;
            this.textRenderer = renderer;
            this.color = color;
            this.primary = primary;
        }

        @Override public void onPress() { action.run(); }

        @Override protected void appendClickableNarrations(NarrationMessageBuilder builder) {
            appendDefaultNarrations(builder);
        }

        @Override protected void renderWidget(DrawContext ctx, int mouseX, int mouseY, float delta) {
            int x = getX(), y = getY(), w = getWidth(), h = getHeight(), c = color.getAsInt();
            boolean hot = isHovered() || isFocused();
            int fill = tint(c, SURFACE, hot ? .27f : primary ? .17f : .03f);
            ClientUtil.fill(ctx, x, y, x + w, y + h, fill);
            ClientUtil.border(ctx, x, y, w, h, hot ? accent(c) : primary ? tint(c, BORDER, .45f) : BORDER);
            if (primary) ClientUtil.fill(ctx, x + 1, y + 3, x + 3, y + h - 3, accent(c));
            fit(ctx, textRenderer, getMessage(), x + w / 2, y + (h - textRenderer.fontHeight) / 2,
                w - 12, 1f, active ? INK : DIM, true);
        }
    }
}
