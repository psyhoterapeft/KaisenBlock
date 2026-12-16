package com.cursedtech.client.screen;

import com.cursedtech.ability.Ability;
import com.cursedtech.ability.CharacterDef;
import com.cursedtech.client.CastControlMode;
import com.cursedtech.client.ClientState;
import com.cursedtech.client.ClientUtil;
import com.cursedtech.client.CursedTechClient;
import com.cursedtech.client.EnglishKeyLabels;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.narration.NarrationMessageBuilder;
import net.minecraft.client.gui.screen.narration.NarrationPart;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Measured rows shared by the character preview and technique dossier. No horizontal text clipping. */
final class TechniqueListWidget extends ClickableWidget {
    private static final int PAD = 7, GAP = 4;
    private static final int ICON = 22;
    final TextRenderer textRenderer;
    private final boolean full, condensed;
    private final int lineH;
    private CharacterDef def;
    private Identifier emblem;
    private boolean currentCharacter;
    private List<OrderedText> heroName = List.of(), heroTitle = List.of(), heroStats = List.of();
    private List<Row> rows = List.of();
    private int heroSize, heroH, contentH, offset;
    private int expanded = -1, focusedRow = -1;
    private boolean dragging;

    private record Row(Ability ability, Identifier icon, List<OrderedText> name, List<OrderedText> stats,
                       List<OrderedText> description, List<OrderedText> maximum, int top, int height, int briefH) {
        int bottom() { return top + height; }
    }

    TechniqueListWidget(UiLayout.Rect rect, TextRenderer renderer, boolean full) {
        super(rect.x(), rect.y(), rect.w(), rect.h(), Text.translatable("gui.cursedtech.radial"));
        this.textRenderer = renderer;
        this.full = full;
        this.condensed = !full && rect.h() < 146;
        this.lineH = CursedUi.lineHeight(renderer);
    }

    void show(CharacterDef character, boolean current) {
        currentCharacter = current;
        if (def == character) return;
        def = character;
        offset = 0;
        expanded = focusedRow = -1;
        if (def != null) {
            emblem = ClientUtil.emblem(def.id());
            setMessage(Text.translatable("character.cursedtech." + def.id())
                .append(" · ").append(Text.translatable("gui.cursedtech.radial")));
            layoutRows();
        }
    }

    private void layoutRows() {
        int paneW = Math.max(1, getWidth() - PAD * 2 - 5);
        heroSize = condensed ? 0 : paneW >= 248 ? 49 : 34;
        int heroTextW = Math.max(1, paneW - heroSize - (condensed ? 21 : 25));
        var nameText = Text.translatable("character.cursedtech." + def.id());
        Text capacity = Text.translatable("gui.cursedtech.ui.energy_capacity", def.maxEnergy());
        if (condensed) nameText.append("  ·  ").append(capacity);
        heroName = textRenderer.wrapLines(nameText, heroTextW);
        heroTitle = textRenderer.wrapLines(Text.translatable("character.cursedtech." + def.id() + ".title"), heroTextW);
        heroStats = condensed ? List.of() : textRenderer.wrapLines(capacity, heroTextW);
        heroH = Math.max(heroSize + 10, (heroName.size() + heroTitle.size() + heroStats.size()) * lineH
            + (condensed ? 8 : 14));
        int nextTop = PAD + heroH + GAP;
        List<Row> next = new ArrayList<>(def.abilities().size());
        for (int i = 0; i < def.abilities().size(); i++) {
            Ability a = def.abilities().get(i);
            String key = "ability.cursedtech." + a.id();
            int iconSize = condensed ? 16 : ICON;
            int textW = Math.max(1, paneW - iconSize - 27);
            List<OrderedText> name = textRenderer.wrapLines(Text.translatable(key), textW);
            var statText = a.id().equals(com.cursedtech.ability.TenShadows.SLOT_ID)
                ? Text.translatable("gui.cursedtech.shadow_variable_cost")
                : Text.translatable("gui.cursedtech.ui.tech_stats", a.cost(), duration(a.cooldown()));
            if (a.chargeSpec() != null) statText.append("  ·  ").append(Text.translatable("gui.cursedtech.ui.charge",
                a.chargeSpec().minTicks(), a.chargeSpec().maxTicks()));
            boolean open = full || expanded == i;
            List<OrderedText> stats = condensed && !open ? List.of() : textRenderer.wrapLines(statText, textW);
            List<OrderedText> description = List.of(), maximum = List.of();
            if (open) {
                description = textRenderer.wrapLines(Text.translatable(key + ".desc"), paneW - 16);
                if (a.maximumOutputSpec() != null) {
                    var alt = a.maximumOutputSpec();
                    maximum = textRenderer.wrapLines(Text.translatable("gui.cursedtech.ui.max_profile", alt.cost(),
                        duration(alt.cooldown()), alt.chargeSpec().minTicks(), alt.chargeSpec().maxTicks()), paneW - 16);
                }
            }
            int brief = Math.max(iconSize + (condensed ? 0 : 4), (name.size() + stats.size()) * lineH + (full ? lineH : 0));
            int rowH = (condensed ? 8 : 10) + brief + (open ? (description.size() + maximum.size()) * lineH + 6 : 0)
                + (maximum.isEmpty() ? 0 : 3);
            next.add(new Row(a, ClientUtil.abilityIcon(a.id()), name, stats, description, maximum,
                nextTop, rowH, brief));
            nextTop += rowH + GAP;
        }
        rows = List.copyOf(next);
        contentH = nextTop + PAD - GAP;
        offset = UiLayout.scroll(offset, contentH, getHeight());
    }

    private static String duration(int ticks) {
        return String.format(Locale.ROOT, "%.1f", ticks / 20f);
    }

    boolean scrollable() { return getHeight() > 0 && contentH > getHeight(); }

    void page(int direction) {
        offset = UiLayout.scroll(offset + direction * Math.max(lineH, getHeight() - lineH), contentH, getHeight());
    }

    private void reveal(int index) {
        Row row = rows.get(index);
        offset = UiLayout.reveal(offset, getHeight(), row.top(), row.bottom(), contentH);
    }

    private void toggle(int index) {
        focusedRow = index;
        if (!full) {
            expanded = expanded == index ? -1 : index;
            layoutRows();
            reveal(index);
        }
    }

    @Override public boolean mouseScrolled(double mx, double my, double horizontal, double vertical) {
        if (!isMouseOver(mx, my) || vertical == 0 || !scrollable()) return false;
        int by = (int) Math.round(vertical * 26);
        offset = UiLayout.scroll(offset - by, contentH, getHeight());
        return true;
    }

    @Override public void onClick(double mx, double my) {
        if (scrollable() && mx >= getX() + getWidth() - 6) {
            dragging = true;
            scrollTo(my);
            return;
        }
        int relativeY = (int) my - getY() + offset;
        if (mx < getX() + PAD || mx >= getX() + getWidth() - PAD - 5) return;
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            if (relativeY >= row.top() && relativeY < row.bottom()) {
                toggle(i);
                return;
            }
        }
    }

    @Override public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (!dragging || button != GLFW.GLFW_MOUSE_BUTTON_LEFT) return false;
        scrollTo(my);
        return true;
    }

    @Override public boolean mouseReleased(double mx, double my, int button) {
        dragging = false;
        return super.mouseReleased(mx, my, button);
    }

    private int thumbHeight() {
        int track = Math.max(1, getHeight() - 6);
        return Math.min(track, Math.max(10, (int) ((long) track * track / Math.max(1, contentH))));
    }

    private void scrollTo(double my) {
        int span = Math.max(1, getHeight() - 6 - thumbHeight());
        double ratio = (my - getY() - 3 - thumbHeight() / 2.0) / span;
        offset = UiLayout.scroll((int) Math.round(ratio * (contentH - getHeight())), contentH, getHeight());
    }

    @Override public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (rows.isEmpty()) return false;
        switch (keyCode) {
            case GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_DOWN -> {
                int next = focusedRow < 0 ? 0 : focusedRow + (keyCode == GLFW.GLFW_KEY_UP ? -1 : 1);
                focusedRow = Math.max(0, Math.min(rows.size() - 1, next));
                reveal(focusedRow);
            }
            case GLFW.GLFW_KEY_PAGE_UP -> page(-1);
            case GLFW.GLFW_KEY_PAGE_DOWN -> page(1);
            case GLFW.GLFW_KEY_HOME -> offset = 0;
            case GLFW.GLFW_KEY_END -> offset = Math.max(0, contentH - getHeight());
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER, GLFW.GLFW_KEY_SPACE -> {
                if (full || focusedRow < 0) return false;
                toggle(focusedRow);
            }
            default -> { return false; }
        }
        return true;
    }

    @Override protected void appendClickableNarrations(NarrationMessageBuilder builder) {
        appendDefaultNarrations(builder);
        if (focusedRow >= 0 && focusedRow < rows.size()) {
            String key = "ability.cursedtech." + rows.get(focusedRow).ability().id();
            Text label = Text.translatable(key);
            if (full || expanded == focusedRow) label = label.copy().append(". ").append(Text.translatable(key + ".desc"));
            builder.put(NarrationPart.USAGE, label);
        }
    }

    @Override protected void renderWidget(DrawContext ctx, int mx, int my, float delta) {
        int x = getX(), y = getY(), w = getWidth(), h = getHeight();
        if (def == null || w < 4 || h < 4) return;
        int color = def.color();
        ClientUtil.fill(ctx, x, y, x + w, y + h, 0xFF0C1119);
        ClientUtil.border(ctx, x, y, w, h, isFocused() ? CursedUi.accent(color) : CursedUi.BORDER);
        int left = x + PAD, paneW = Math.max(1, w - PAD * 2 - 5);
        ctx.enableScissor(x + 1, y + 1, x + w - 1, y + h - 1);
        try {
            int heroTop = y + PAD - offset;
            if (heroTop + heroH > y) drawHero(ctx, left, heroTop, paneW, color);
            for (int i = 0; i < rows.size(); i++) {
                Row row = rows.get(i);
                int top = y + row.top() - offset;
                if (top + row.height() <= y || top >= y + h) continue;
                boolean hover = isHovered() && mx >= left && mx < left + paneW && my >= top && my < top + row.height();
                drawRow(ctx, left, top, paneW, color, row, i, hover || (isFocused() && i == focusedRow));
            }
        } finally { ctx.disableScissor(); }
        if (scrollable()) {
            int trackTop = y + 3, thumbH = thumbHeight(), track = Math.max(0, h - 6 - thumbH);
            int thumbY = trackTop + (int) ((long) track * offset / Math.max(1, contentH - h));
            ClientUtil.fill(ctx, x + w - 5, trackTop, x + w - 3, y + h - 3, CursedUi.BORDER);
            ClientUtil.fill(ctx, x + w - 6, thumbY, x + w - 2, thumbY + thumbH,
                dragging ? CursedUi.accent(color) : CursedUi.tint(color, CursedUi.DIM, .50f));
        }
    }

    private void drawHero(DrawContext ctx, int x, int y, int w, int color) {
        ClientUtil.gradient(ctx, x, y, x + w, y + heroH, CursedUi.tint(color, CursedUi.SURFACE, .17f),
            CursedUi.SURFACE);
        ClientUtil.border(ctx, x, y, w, heroH, CursedUi.tint(color, CursedUi.BORDER, .30f));
        int emblemX = x + w - heroSize - 7;
        if (heroSize > 0) ClientUtil.tex(ctx, emblem, emblemX, y + (heroH - heroSize) / 2f, heroSize, 128, 1f);
        int tx = x + 8;
        int ty = CursedUi.drawLines(ctx, textRenderer, heroName, tx, y + (condensed ? 4 : 6), CursedUi.accent(color));
        ty = CursedUi.drawLines(ctx, textRenderer, heroTitle, tx, ty, CursedUi.INK);
        CursedUi.drawLines(ctx, textRenderer, heroStats, tx, ty + 2, CursedUi.MUTED);
        if (currentCharacter) ClientUtil.fill(ctx, x + w - 9, y + 5, x + w - 5, y + 9, CursedUi.READY);
    }

    private void drawRow(DrawContext ctx, int x, int y, int w, int color, Row row, int i, boolean hot) {
        boolean open = full || expanded == i;
        int edge = hot ? CursedUi.tint(color, CursedUi.BORDER, .52f) : CursedUi.BORDER;
        ClientUtil.fill(ctx, x, y, x + w, y + row.height(), CursedUi.tint(color, CursedUi.SURFACE, hot ? .12f : .03f));
        ClientUtil.border(ctx, x, y, w, row.height(), edge);
        ClientUtil.fill(ctx, x + 1, y + 5, x + 3, y + 14, CursedUi.accent(color));
        int iconSize = condensed ? 16 : ICON;
        int padY = condensed ? 4 : 5;
        ClientUtil.tex(ctx, row.icon(), x + 7, y + padY, iconSize, 32, 1f);
        int tx = x + iconSize + 13, ty = y + padY + (condensed && !open ? 3 : 0);
        ty = CursedUi.drawLines(ctx, textRenderer, row.name(), tx, ty, CursedUi.INK);
        ty = CursedUi.drawLines(ctx, textRenderer, row.stats(), tx, ty, CursedUi.MUTED);
        if (!full) {
            Text marker = Text.literal(open ? "−" : "+");
            ctx.drawText(textRenderer, marker, x + w - 11, y + 6, CursedUi.accent(color), false);
        } else {
            int cd = ClientState.cooldown(i);
            Text status = ClientState.lock > 0
                ? Text.translatable("gui.cursedtech.ui.burnout")
                : cd > 0 ? Text.translatable("gui.cursedtech.ui.cd_live", CursedUi.seconds(cd))
                    : Text.translatable("gui.cursedtech.ui.cd_ready");
            if (CastControlMode.current() == CastControlMode.HOTKEYS && i < CursedTechClient.ABILITY_KEYS.length
                && CursedTechClient.ABILITY_KEYS[i] != null)
                status = status.copy().append("  ·  ").append(EnglishKeyLabels.of(CursedTechClient.ABILITY_KEYS[i]));
            CursedUi.fit(ctx, textRenderer, status, tx, ty, w - ICON - 22, 1,
                ClientState.lock > 0 || cd > 0 ? CursedUi.DANGER : CursedUi.READY, false);
        }
        if (!open) return;
        ty = y + padY + row.briefH() + 4;
        ClientUtil.fill(ctx, x + 8, ty - 3, x + w - 8, ty - 2, edge);
        ty = CursedUi.drawLines(ctx, textRenderer, row.description(), x + 8, ty, CursedUi.MUTED);
        if (!row.maximum().isEmpty()) CursedUi.drawLines(ctx, textRenderer, row.maximum(), x + 8, ty + 3, CursedUi.ACCENT);
    }
}
