package com.cursedtech.client.screen;

import com.cursedtech.client.ClientState;
import com.cursedtech.client.ClientUtil;
import com.cursedtech.client.render.PresentationSettings;
import com.cursedtech.client.render.RenderQuality;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.SliderWidget;
import net.minecraft.text.Text;

/** J → Effects & HUD. Esc/cancel never change the renderer or the file. */
public final class PresentationScreen extends Screen {
    private final Screen parent;
    private UiLayout.Menu layout;
    private final float[] levels = new float[6];
    private final boolean[] flags = new boolean[3];
    private boolean saveFailed;

    public PresentationScreen(Screen parent) {
        super(label("title"));
        this.parent = parent;
        draft(RenderQuality.settings());
    }

    static Text label(String id, Object... args) {
        return Text.translatable("gui.cursedtech.display." + id, args);
    }

    private void draft(PresentationSettings s) {
        levels[0] = s.shake(); levels[1] = s.flash(); levels[2] = s.bloom();
        levels[3] = s.distortion(); levels[4] = s.particles(); levels[5] = s.hudScale();
        flags[0] = s.minimalHud(); flags[1] = s.cinematicTitles(); flags[2] = s.adaptive();
    }

    private void apply() {
        var next = new PresentationSettings(levels[0], levels[1], levels[2], levels[3], levels[4], levels[5],
            flags[0], flags[1], flags[2]);
        if (RenderQuality.apply(next)) close();
        else saveFailed = true;
    }

    private int color() {
        var def = ClientState.def();
        return def == null ? CursedUi.ACCENT : def.color();
    }

    private UiLayout.Rect cell(int row, int column) {
        return layout.detail().part(row, 5, 4, false).part(column, 2, 6, true);
    }

    @Override protected void init() {
        layout = UiLayout.menu(width, height, 0);
        String[] channels = {"shake","flash","bloom","distortion","particles"};
        for (int i=0; i<channels.length; i++) addDrawableChild(new Level(cell(i,0), i, channels[i], 0, 1));
        addDrawableChild(new Level(cell(0,1), 5, "scale", .75f, 1.25f));
        toggle(0, "minimal");
        toggle(1, "titles");
        toggle(2, "adaptive");
        addDrawableChild(new CursedUi.Button(cell(4,1), label("reset"), textRenderer, this::color, false, () -> {
            draft(PresentationSettings.DEFAULTS);
            clearAndInit();
        }));
        addDrawableChild(new CursedUi.Button(layout.footer().part(0,2,6,true), Text.translatable("gui.cancel"),
            textRenderer, this::color, false, this::close));
        addDrawableChild(new CursedUi.Button(layout.footer().part(1,2,6,true), label("apply"),
            textRenderer, this::color, true, this::apply));
    }

    private Text toggleLabel(String id, boolean enabled) {
        return label(id, Text.translatable(enabled ? "options.on" : "options.off"));
    }

    private void toggle(int i, String id) {
        CursedUi.Button button = new CursedUi.Button(cell(i+1,1), toggleLabel(id, flags[i]),
            textRenderer, this::color, false, () -> {
                flags[i] = !flags[i];
                toggles[i].setMessage(toggleLabel(id, flags[i]));
            });
        addDrawableChild(button);
        // Refresh narration as soon as keyboard or pointer input toggles the setting.
        button.setTooltip(net.minecraft.client.gui.tooltip.Tooltip.of(label(id + "_hint")));
        toggles[i] = button;
    }

    private final CursedUi.Button[] toggles = new CursedUi.Button[3];

    @Override public boolean shouldPause() { return false; }
    @Override public void close() {
        if (client != null) client.setScreen(client.player == null || ClientState.def() == null ? null : parent);
    }

    @Override public void renderBackground(DrawContext ctx, int mx, int my, float delta) {
        CursedUi.background(ctx, width, height);
        if (layout == null) return;
        CursedUi.panel(ctx, layout.frame(), color());
        UiLayout.Rect box = layout.header();
        CursedUi.fit(ctx, textRenderer, saveFailed ? label("failed") : title,
            box.x(), box.centerY()-5, box.w(), 1.2f, saveFailed ? CursedUi.DANGER : CursedUi.INK, false);
        ClientUtil.fill(ctx, box.x(), box.bottom()-1, box.right(), box.bottom(), CursedUi.BORDER);
    }

    private final class Level extends SliderWidget {
        private final int index;
        private final float min, max;
        private final String id;

        Level(UiLayout.Rect r, int index, String id, float min, float max) {
            super(r.x(), r.y(), r.w(), r.h(), Text.empty(), (levels[index] - min) / (max - min));
            this.id = id;
            this.index = index;
            this.min = min;
            this.max = max;
            if (index == 5) setTooltip(net.minecraft.client.gui.tooltip.Tooltip.of(label("scale_hint")));
            updateMessage();
        }

        @Override protected void updateMessage() {
            setMessage(label(id, Math.round(100 * levels[index]) + "%"));
        }

        @Override protected void applyValue() {
            levels[index] = Math.round(100 * (min + value * (max - min))) / 100f;
        }

        @Override public void renderWidget(DrawContext ctx, int mx, int my, float delta) {
            int x = getX(), y = getY(), w = getWidth(), h = getHeight(), accent = CursedUi.accent(color());
            boolean hot = isFocused() || isHovered();
            ClientUtil.fill(ctx, x, y, x+w, y+h, CursedUi.SURFACE);
            ClientUtil.border(ctx, x, y, w, h, hot ? accent : CursedUi.BORDER);
            int start = x+4, end = x+w-4, k = start + (int)Math.round(value * (end-start));
            ClientUtil.fill(ctx, start, y+h-5, end, y+h-3, CursedUi.BORDER);
            ClientUtil.fill(ctx, start, y+h-5, k, y+h-3, accent);
            ClientUtil.fill(ctx, k-1, y+h-6, k+1, y+h-2, CursedUi.INK);
            CursedUi.fit(ctx, textRenderer, getMessage(), x+w/2, y + Math.max(1,(h-5-textRenderer.fontHeight)/2),
                w-9, 1f, hot ? accent : CursedUi.INK, true);
        }
    }
}
