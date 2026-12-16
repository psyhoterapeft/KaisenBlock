package com.cursedtech.client.screen;

import com.cursedtech.ability.CharacterDef;
import com.cursedtech.ability.Characters;
import com.cursedtech.client.ClientState;
import com.cursedtech.client.ClientUtil;
import com.cursedtech.net.SelectCharacterPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.narration.NarrationMessageBuilder;
import net.minecraft.client.gui.widget.PressableWidget;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

public final class CharacterSelectScreen extends Screen {
    private final boolean forced;
    private final Screen previous;
    private final List<CharacterDef> defs = Characters.ALL;
    private final List<RosterCard> cards = new ArrayList<>();
    private UiLayout.Menu layout;
    private TechniqueListWidget details;
    private CursedUi.Button choose;
    private int selected = -1;

    public CharacterSelectScreen(boolean forced) { this(forced, null); }

    CharacterSelectScreen(boolean forced, Screen previous) {
        super(Text.translatable("gui.cursedtech.select"));
        this.forced = forced;
        this.previous = previous;
    }

    @Override public boolean shouldCloseOnEsc() { return !forced; }
    @Override public boolean shouldPause() { return false; }

    @Override public void close() {
        if (!forced && previous != null && client != null && client.player != null) client.setScreen(previous);
        else super.close();
    }

    @Override protected void init() {
        layout = UiLayout.menu(width, height, defs.size());
        if (selected < 0 || selected >= defs.size()) {
            selected = 0;
            for (int i = 0; i < defs.size(); i++) {
                if (defs.get(i).id().equals(ClientState.character)) {
                    selected = i;
                    break;
                }
            }
        }
        cards.clear();
        for (int i = 0; i < defs.size(); i++) cards.add(addDrawableChild(new RosterCard(i, layout.card(i, defs.size()))));
        details = addDrawableChild(new TechniqueListWidget(layout.detail(), textRenderer, false));
        UiLayout.Rect footer = layout.footer();
        int confirmW = Math.min(154, footer.w() * (forced ? 2 : 1) / 2);
        if (!forced) {
            int backW = Math.min(80, Math.max(0, footer.w() - confirmW - 8));
            addDrawableChild(new CursedUi.Button(new UiLayout.Rect(footer.x(), footer.y(), backW, footer.h()),
                Text.translatable("gui.back"), textRenderer, this::color, false, this::close));
        }
        choose = addDrawableChild(new CursedUi.Button(new UiLayout.Rect(footer.right() - confirmW, footer.y(), confirmW, footer.h()),
            Text.translatable("gui.cursedtech.ui.choose"), textRenderer, this::color, true, this::confirm));
        focusCharacter(selected);
        setInitialFocus(cards.get(selected));
    }

    private int color() { return defs.get(selected).color(); }

    private void focusCharacter(int index) {
        selected = index;
        CharacterDef def = defs.get(index);
        boolean current = def.id().equals(ClientState.character);
        details.show(def, current);
        choose.setMessage(Text.translatable(current ? "gui.cursedtech.ui.keep" : "gui.cursedtech.ui.choose"));
    }

    private void confirm() {
        if (client == null || client.player == null || selected < 0 || selected >= defs.size()) return;
        String id = defs.get(selected).id();
        if (!id.equals(ClientState.character)) {
            if (!ClientPlayNetworking.canSend(SelectCharacterPayload.ID)) return;
            ClientPlayNetworking.send(new SelectCharacterPayload(id));
        }
        client.setScreen(null);
    }

    @Override public void tick() {
        if (client != null && client.player == null) client.setScreen(null);
    }

    @Override public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        boolean onRoster = getFocused() == null || getFocused() instanceof RosterCard;
        if (onRoster && (keyCode == GLFW.GLFW_KEY_LEFT || keyCode == GLFW.GLFW_KEY_RIGHT
            || (layout.side() && (keyCode == GLFW.GLFW_KEY_UP || keyCode == GLFW.GLFW_KEY_DOWN)))) {
            int delta = keyCode == GLFW.GLFW_KEY_LEFT || keyCode == GLFW.GLFW_KEY_UP ? -1 : 1;
            focusCharacter(UiLayout.cycle(selected, delta, defs.size()));
            setInitialFocus(cards.get(selected));
            return true;
        }
        if (onRoster && (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER)) {
            confirm();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_PAGE_UP || keyCode == GLFW.GLFW_KEY_PAGE_DOWN) {
            details.page(keyCode == GLFW.GLFW_KEY_PAGE_UP ? -1 : 1);
            return true;
        }
        boolean handled = super.keyPressed(keyCode, scanCode, modifiers);
        if (handled && getFocused() instanceof RosterCard card && selected != card.index) focusCharacter(card.index);
        return handled;
    }

    @Override public void renderBackground(DrawContext ctx, int mx, int my, float delta) {
        CursedUi.background(ctx, width, height);
        if (layout != null) {
            CursedUi.panel(ctx, layout.frame(), color());
            CursedUi.header(ctx, textRenderer, layout.header(), title, true, color());
        }
    }

    @Override public void render(DrawContext ctx, int mx, int my, float delta) {
        super.render(ctx, mx, my, delta);
        int left = layout.footer().x() + (forced ? 4 : 89);
        int right = choose.getX() - 8;
        Text hint = Text.translatable("gui.cursedtech.ui.select_nav");
        if (right - left < textRenderer.getWidth(hint) && details.scrollable())
            hint = Text.translatable("gui.cursedtech.ui.scroll_hint");
        if (right - left >= textRenderer.getWidth(hint)) {
            ctx.drawText(textRenderer, hint, (left + right - textRenderer.getWidth(hint)) / 2,
                layout.footer().y() + (layout.footer().h() - textRenderer.fontHeight) / 2, CursedUi.MUTED, false);
        }
    }

    private final class RosterCard extends PressableWidget {
        private final int index;
        private final CharacterDef def;
        private final Identifier emblem;
        private final List<OrderedText> name;
        private final Text number;

        private RosterCard(int index, UiLayout.Rect r) {
            super(r.x(), r.y(), r.w(), r.h(), Text.translatable("character.cursedtech." + defs.get(index).id()));
            this.index = index;
            this.def = defs.get(index);
            this.emblem = ClientUtil.emblem(def.id());
            this.name = CursedUi.wrap(textRenderer, getMessage(), r.w() - 61);
            this.number = Text.literal("0" + (index + 1));
        }

        @Override public void onPress() { focusCharacter(index); }

        @Override protected void appendClickableNarrations(NarrationMessageBuilder builder) { appendDefaultNarrations(builder); }

        @Override protected void renderWidget(DrawContext ctx, int mouseX, int mouseY, float delta) {
            int x = getX(), y = getY(), w = getWidth(), h = getHeight(), color = def.color();
            if (w < 4 || h < 4) return;
            boolean picked = index == selected, hot = isHovered() || isFocused();
            boolean current = def.id().equals(ClientState.character);
            int edge = picked || hot ? CursedUi.accent(color) : CursedUi.tint(color, CursedUi.BORDER, .28f);
            ClientUtil.gradient(ctx, x, y, x + w, y + h,
                CursedUi.tint(color, CursedUi.SURFACE, picked ? .31f : hot ? .20f : .11f), CursedUi.PANEL);
            ClientUtil.border(ctx, x, y, w, h, edge);
            ClientUtil.fill(ctx, x + 1, y + 1, x + 3, y + h - 1, picked ? CursedUi.accent(color) : edge);
            int size = layout.side() ? Math.min(35, h - 4) : Math.min(Math.min(32, h - 3), w - 5);
            int ex = layout.side() ? x + 8 : x + (w - size) / 2;
            ClientUtil.tex(ctx, emblem, ex, y + (h - size) / 2f, size, 128, picked || hot ? 1f : .88f);
            if (layout.side()) {
                int rowH = CursedUi.lineHeight(textRenderer);
                CursedUi.drawLines(ctx, textRenderer, name, x + 48, y + Math.max(3, (h - name.size() * rowH) / 2 + 1),
                    picked ? CursedUi.INK : CursedUi.MUTED);
            } else if (w >= 43) {
                CursedUi.fit(ctx, textRenderer, number, x + 5, y + 5, 14, .8f, CursedUi.MUTED, false);
            }
            if (current) ClientUtil.fill(ctx, x + w - 7, y + 4, x + w - 3, y + 8, CursedUi.READY);
        }
    }
}
