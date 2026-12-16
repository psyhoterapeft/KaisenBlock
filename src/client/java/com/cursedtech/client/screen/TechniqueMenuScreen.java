package com.cursedtech.client.screen;

import com.cursedtech.ability.CharacterDef;
import com.cursedtech.client.CastControlMode;
import com.cursedtech.client.ClientState;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

public final class TechniqueMenuScreen extends Screen {
    private UiLayout.Menu layout;
    private UiLayout.Rect titleArea;
    private TechniqueListWidget list;
    private CursedUi.Button mode;

    public TechniqueMenuScreen() { super(Text.translatable("gui.cursedtech.menu")); }

    @Override public boolean shouldPause() { return false; }

    @Override protected void init() {
        layout = UiLayout.menu(width, height, 0);
        list = addDrawableChild(new TechniqueListWidget(layout.detail(), textRenderer, true));
        list.show(ClientState.def(), true);
        UiLayout.Rect head = layout.header();
        int buttonWidth = Math.min(115, head.w() * 2 / 5);
        int buttonHeight = Math.min(22, head.h());
        titleArea = new UiLayout.Rect(head.x(), head.y(), head.w() - buttonWidth - 7, head.h());
        UiLayout.Rect settings = new UiLayout.Rect(head.right() - buttonWidth,
            head.centerY() - buttonHeight / 2, buttonWidth, buttonHeight);
        addDrawableChild(new CursedUi.Button(settings, PresentationScreen.label("title"),
            textRenderer, this::color, false, () -> client.setScreen(new PresentationScreen(this))));
        UiLayout.Rect footer = layout.footer();
        addDrawableChild(new CursedUi.Button(footer.part(0, 2, 6, true), Text.translatable("gui.cursedtech.change"),
            textRenderer, this::color, false, () -> client.setScreen(new CharacterSelectScreen(false, this))));
        mode = addDrawableChild(new CursedUi.Button(footer.part(1, 2, 6, true), CastControlMode.buttonText(),
            textRenderer, this::color, true, () -> {
                CastControlMode.toggle();
                mode.setMessage(CastControlMode.buttonText());
            }));
        setInitialFocus(list);
    }

    private int color() {
        CharacterDef d = ClientState.def();
        return d == null ? CursedUi.ACCENT : d.color();
    }

    @Override public void tick() {
        CharacterDef def = ClientState.def();
        if (def == null || client == null || client.player == null) close();
        else list.show(def, true);
    }

    @Override public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_PAGE_UP || keyCode == GLFW.GLFW_KEY_PAGE_DOWN) {
            list.page(keyCode == GLFW.GLFW_KEY_PAGE_UP ? -1 : 1);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override public void renderBackground(DrawContext ctx, int mx, int my, float delta) {
        CursedUi.background(ctx, width, height);
        if (layout != null) {
            CursedUi.panel(ctx, layout.frame(), color());
            CursedUi.header(ctx, textRenderer, titleArea, title, false, color());
        }
    }
}
