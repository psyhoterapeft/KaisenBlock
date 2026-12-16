package com.cursedtech.client.screen;

import com.cursedtech.ability.CharacterDef;
import com.cursedtech.client.CastControlMode;
import com.cursedtech.client.ClientState;
import com.cursedtech.client.ClientUtil;
import com.cursedtech.client.CursedTechClient;
import com.cursedtech.client.EnglishKeyLabels;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.narration.NarrationMessageBuilder;
import net.minecraft.client.gui.screen.narration.NarrationPart;
import net.minecraft.client.gui.screen.option.KeybindsScreen;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.sound.SoundManager;
import net.minecraft.text.MutableText;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import org.lwjgl.glfw.GLFW;

import static com.cursedtech.client.screen.CursedUi.*;
import static com.cursedtech.client.screen.KeyHelpLayout.*;

/** A reference to the current controls; only the existing mode switch and Controls screen change them. */
public final class KeyHelpScreen extends Screen {
    private static final String PREFIX = "gui.cursedtech.keyhelp.";
    private static final int CAP_TOP = 0xff293949, CAP_BOTTOM = 0xff1a2531, CAP_STROKE = 0xff43576c;
    private static final int HOVER_SURFACE = 0xff1c2a38;
    private Frame frame;
    private HelpList list;
    private CharacterDef character;
    private CastControlMode mode;

    public KeyHelpScreen() { super(tr("title")); }
    private static MutableText tr(String key, Object... args) { return Text.translatable(PREFIX + key, args); }
    @Override public boolean shouldPause() { return false; }

    @Override protected void init() {
        double oldScroll = list == null ? 0 : list.scroll;
        int oldSelected = list == null ? 0 : list.selected;
        frame = KeyHelpLayout.frame(width, height);
        mode = CastControlMode.current();
        character = ClientState.def();
        list = addDrawableChild(new HelpList(frame.body()));
        list.rebuild(oldScroll, oldSelected);

        Text change = tr("change");
        addDrawableChild(new HelpButton(frame.change(),
            textRenderer.getWidth(change) + 10 <= frame.change().w() ? change : tr("change_short"),
            change, false, button -> {
                CastControlMode.toggle();
                refresh();
            }));
        addDrawableChild(new HelpButton(frame.rebind(), tr("rebind"), Text.translatable("gui.cursedtech.rebind"),
            false, button -> client.setScreen(new KeybindsScreen(this, client.options))));
        Text done = Text.translatable("gui.done");
        addDrawableChild(new HelpButton(frame.done(), done, done, true, button -> close()));
    }

    @Override protected void setInitialFocus() { setInitialFocus(list); }

    private void refresh() {
        CastControlMode current = CastControlMode.current();
        CharacterDef selected = ClientState.def();
        if (mode == current && character == selected) return;
        boolean layoutChanged = mode != current;
        mode = current;
        character = selected;
        list.rebuild(layoutChanged ? 0 : list.scroll, layoutChanged ? 0 : list.selected);
    }

    @Override public void tick() { refresh(); }

    @Override public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (CursedTechClient.KEY_HELP.matchesKey(keyCode, scanCode)) {
            close();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        background(context, width, height);
        Rect p = frame.panel();
        panel(context, p.x(), p.y(), p.w(), p.h(), ACCENT);
        int left = frame.body().x();
        int right = frame.body().right();
        if (!frame.compact()) {
            context.drawText(textRenderer, tr("kicker"), left, p.y() + 10, ACCENT, false);
            Text hint = tr("scroll_hint");
            int hintX = right - textRenderer.getWidth(hint);
            if (hintX > left + textRenderer.getWidth(tr("kicker")) + 12) {
                context.drawText(textRenderer, hint, hintX, p.y() + 10, MUTED, false);
            }
        }
        Text headline = title.copy().formatted(Formatting.BOLD);
        context.drawText(textRenderer, trim(headline, right - left), left,
            p.y() + (frame.compact() ? 9 : 23), INK, false);
        Text modeName = CastControlMode.label();
        int modeRoom = frame.mode().w() - 13;
        Text briefMode = textRenderer.getWidth(modeName) <= modeRoom ? modeName
            : tr(mode == CastControlMode.RADIAL ? "mode_radial_short" : "mode_hotkeys_short");
        badge(context, frame.mode(), tr("mode"), briefMode, ACCENT);
        badge(context, frame.character(), tr("character"), characterName(),
            character == null ? MUTED : accent(character.color()));
        if (frame.mode().contains(mouseX, mouseY)) setTooltip(modeName);
        if (frame.character().contains(mouseX, mouseY)) setTooltip(characterName());
        ClientUtil.fill(context, left, frame.change().y() - 4, right, frame.change().y() - 3, BORDER);
    }

    private Text characterName() {
        return character == null ? tr("character_missing") : Text.translatable("character.cursedtech." + character.id());
    }

    private void badge(DrawContext context, Rect box, Text label, Text value, int color) {
        ClientUtil.fill(context, box.x(), box.y(), box.right(), box.bottom(), SURFACE);
        ClientUtil.border(context, box.x(), box.y(), box.w(), box.h(), BORDER);
        ClientUtil.fill(context, box.x(), box.y() + 5, box.x() + 2, box.bottom() - 5, color);
        int available = box.w() - 13;
        context.drawText(textRenderer, trim(label, available), box.x() + 7, box.y() + 3, MUTED, false);
        context.drawText(textRenderer, trim(value, available), box.x() + 7, box.y() + 13, INK, false);
    }

    private Text trim(Text text, int limit) {
        if (limit <= 0) return Text.empty();
        if (textRenderer.getWidth(text) <= limit) return text;
        int ellipsis = textRenderer.getWidth("…");
        return limit < ellipsis ? Text.empty()
            : Text.literal(textRenderer.trimToWidth(text.getString(), limit - ellipsis) + "…");
    }

    private record Cap(Text label, Text full, boolean unbound) {}

    private static Cap key(KeyBinding binding) {
        if (binding.isUnbound()) return new Cap(tr("unbound"), tr("unbound"), true);
        Text shortName = switch (binding.getBoundKeyTranslationKey()) {
            case "key.mouse.left" -> tr("mouse_left");
            case "key.mouse.right" -> tr("mouse_right");
            case "key.mouse.middle" -> tr("mouse_middle");
            case "key.keyboard.left.control" -> tr("ctrl_left");
            case "key.keyboard.right.control" -> tr("ctrl_right");
            default -> EnglishKeyLabels.of(binding);
        };
        return new Cap(shortName, binding.getBoundKeyLocalizedText(), false);
    }

    private enum Section { TECHNIQUES, COMBAT, OPTIONS }
    private record Group(int top, int number, Text label) {}
    private record Row(int top, int height, Caps geometry, Text label, Text detail, List<Cap> caps,
                       List<OrderedText> titleLines, List<OrderedText> detailLines, boolean muted) {
        int bottom() { return top + height; }

        Text describedKeys() {
            MutableText description = Text.empty();
            for (Cap cap : caps) {
                if (!description.getSiblings().isEmpty()) description.append(tr("narration_plus"));
                description.append(cap.full);
            }
            return description;
        }
    }

    private final class HelpList extends ClickableWidget {
        private final Rect body;
        private final List<Row> rows = new ArrayList<>();
        private final List<Group> groups = new ArrayList<>();
        private int contentHeight;
        private int selected;
        private double scroll;
        private int grabOffset = -1;

        HelpList(Rect body) {
            super(body.x(), body.y(), body.w(), body.h(), tr("list"));
            this.body = body;
        }

        void rebuild(double oldScroll, int oldSelected) {
            rows.clear();
            groups.clear();
            contentHeight = 2;
            boolean wheel = mode == CastControlMode.RADIAL;
            group(Section.TECHNIQUES, "section.techniques");
            add(Text.translatable(CursedTechClient.RADIAL.getTranslationKey()),
                tr(wheel ? "wheel_hint" : "wheel_inactive"), !wheel, CursedTechClient.RADIAL);
            if (!wheel) {
                for (int i = 0; i < CursedTechClient.ABILITY_KEYS.length; i++) {
                    KeyBinding binding = CursedTechClient.ABILITY_KEYS[i];
                    var ability = character != null && i < character.abilities().size() ? character.abilities().get(i) : null;
                    Text label = ability == null ? Text.translatable(binding.getTranslationKey())
                        : Text.translatable("ability.cursedtech." + ability.id());
                    Text details = Text.empty();
                    if (ability != null) {
                        if (ability.chargeSpec() != null) details = tr(ability.maximumOutputSpec() == null ? "hold" : "hold_maximum");
                        else if (ability.maximumOutputSpec() != null) details = tr("maximum");
                    } else if (character != null) details = tr("unused_slot");
                    add(label, details, character != null && ability == null, binding);
                }
            }
            add(Text.translatable(CursedTechClient.MAXIMUM_OUTPUT.getTranslationKey()),
                tr("modifier_hint"), false, CursedTechClient.MAXIMUM_OUTPUT);
            add(CursedTechClient.MENU);

            group(Section.COMBAT, "section.combat");
            add(CursedTechClient.DODGE);
            add(CursedTechClient.PARRY);
            add(CursedTechClient.GUARD);
            add(CursedTechClient.SIMPLE_DOMAIN);
            var options = client.options;
            add(Text.translatable("gui.cursedtech.combo_key"), Text.empty(), false, options.attackKey);
            add(Text.translatable("gui.cursedtech.launch_key"), tr("launch_hint"), false, options.sneakKey, options.attackKey);
            add(Text.translatable("gui.cursedtech.charge_key"), Text.empty(), false, options.useKey);

            group(Section.OPTIONS, "section.options");
            add(CursedTechClient.CAST_MODE);
            add(CursedTechClient.RENDER_QUALITY);
            add(CursedTechClient.RENDER_DIAGNOSTICS);
            add(CursedTechClient.KEY_HELP);
            scroll = Math.clamp(oldScroll, 0, scrollMax(body, contentHeight));
            selected = Math.clamp(oldSelected, 0, rows.size() - 1);
            updateSelectionAfterScroll();
        }

        private void group(Section section, String label) {
            if (!groups.isEmpty()) contentHeight += 8;
            groups.add(new Group(contentHeight, section.ordinal() + 1, tr(label)));
            contentHeight += 17;
        }

        private void add(KeyBinding binding) {
            add(Text.translatable(binding.getTranslationKey()), Text.empty(), false, binding);
        }

        private void add(Text label, Text detail, boolean muted, KeyBinding... keys) {
            List<Cap> caps = new ArrayList<>(keys.length);
            for (KeyBinding binding : keys) caps.add(key(binding));
            int width = Math.max(12, body.w() - 32);
            Caps measured = KeyHelpLayout.caps(width, textRenderer.getWidth(caps.get(0).label),
                caps.size() > 1 ? textRenderer.getWidth(caps.get(1).label) : 0);
            int wrap = Math.max(1, width - measured.width());
            var title = textRenderer.wrapLines(label, wrap);
            var details = detail.getString().isBlank() ? List.<OrderedText>of() : textRenderer.wrapLines(detail, wrap);
            int rowHeight = Math.max(23, (title.size() + details.size()) * lineHeight() + 9);
            rows.add(new Row(contentHeight, rowHeight, measured, label, detail, List.copyOf(caps), title, details, muted));
            contentHeight += rowHeight + 3;
        }

        private int lineHeight() { return textRenderer.fontHeight + 2; }
        private int offset() { return (int) Math.round(scroll); }

        @Override protected void renderWidget(DrawContext context, int mouseX, int mouseY, float delta) {
            Rect bounds = body;
            int scrollY = offset();
            ClientUtil.fill(context, bounds.x(), bounds.y(), bounds.right(), bounds.bottom(), 0xff0d141d);
            context.enableScissor(bounds.x(), bounds.y(), bounds.right(), bounds.bottom());
            try {
                for (Group group : groups) {
                    int y = bounds.y() + group.top - scrollY;
                    if (y + 15 < bounds.y() || y >= bounds.bottom()) continue;
                    int x = bounds.x() + 7;
                    context.drawText(textRenderer, "0" + group.number, x, y + 3, ACCENT, false);
                    context.drawText(textRenderer, group.label.copy().formatted(Formatting.BOLD),
                        x + 19, y + 3, INK, false);
                    int start = x + 25 + textRenderer.getWidth(group.label.copy().formatted(Formatting.BOLD));
                    if (start < bounds.right() - 14) {
                        ClientUtil.fill(context, start, y + 7, bounds.right() - 14, y + 8, BORDER);
                    }
                }
                for (int i = 0; i < rows.size(); i++) {
                    Row row = rows.get(i);
                    int y = bounds.y() + row.top - scrollY;
                    if (y + row.height <= bounds.y() || y >= bounds.bottom()) continue;
                    int left = bounds.x() + 4;
                    int right = bounds.right() - 11;
                    boolean underMouse = isHovered() && mouseX >= left && mouseX < right
                        && mouseY >= y && mouseY < y + row.height;
                    boolean focused = isFocused() && i == selected;
                    paintRow(context, row, left, right, y, focused, underMouse);
                }
            } finally { context.disableScissor(); }
            Scrollbar bar = scrollbar(body, contentHeight, scrollY);
            if (bar.max() > 0) {
                fillRect(context, bar.track(), BORDER);
                fillRect(context, bar.thumb(), grabOffset >= 0 || bar.track().contains(mouseX, mouseY)
                    ? ACCENT : 0xff64839c);
            }
            if (isFocused()) ClientUtil.border(context, body.x(), body.y(), body.w(), body.h(), 0xff4a8297);
        }

        private void paintRow(DrawContext context, Row row, int left, int right, int y, boolean focus, boolean hover) {
            ClientUtil.fill(context, left, y, right, y + row.height, focus || hover ? HOVER_SURFACE : SURFACE);
            ClientUtil.fill(context, left, y + row.height - 1, right, y + row.height, BORDER);
            if (focus) ClientUtil.fill(context, left, y, left + 2, y + row.height - 1, ACCENT);
            int textY = y + (row.height - (row.titleLines.size() + row.detailLines.size()) * lineHeight()) / 2 + 1;
            for (OrderedText text : row.titleLines) {
                context.drawText(textRenderer, text, left + 8, textY, row.muted ? MUTED : INK, false);
                textY += lineHeight();
            }
            for (OrderedText text : row.detailLines) {
                context.drawText(textRenderer, text, left + 8, textY, MUTED, false);
                textY += lineHeight();
            }
            int capY = y + (row.height - 17) / 2;
            int capX = right - 5 - row.geometry.width();
            paintCap(context, row.caps.getFirst(), capX, capY, row.geometry.first());
            if (row.geometry.second() != 0) {
                int gapX = capX + row.geometry.first();
                context.drawText(textRenderer, "+", gapX + (CAP_GAP - textRenderer.getWidth("+")) / 2,
                    capY + 4, MUTED, false);
                paintCap(context, row.caps.get(1), gapX + CAP_GAP, capY, row.geometry.second());
            }
            if (hover && (textRenderer.getWidth(row.caps.getFirst().label) > row.geometry.first() - 8
                || row.caps.size() > 1 && textRenderer.getWidth(row.caps.get(1).label) > row.geometry.second() - 8)) {
                KeyHelpScreen.this.setTooltip(row.describedKeys());
            }
        }

        private void paintCap(DrawContext context, Cap cap, int x, int y, int w) {
            ClientUtil.fill(context, x, y + 2, x + w, y + 17, 0xff070b10);
            ClientUtil.gradient(context, x, y, x + w, y + 15, CAP_TOP, CAP_BOTTOM);
            ClientUtil.border(context, x, y, w, 15, CAP_STROKE);
            Text label = trim(cap.label, w - 8);
            context.drawText(textRenderer, label, x + (w - textRenderer.getWidth(label)) / 2,
                y + 3, cap.unbound ? MUTED : ACCENT, false);
        }

        private int rowAt(int contentY) {
            for (int i = 0; i < rows.size(); i++) if (contentY < rows.get(i).bottom()) return i;
            return rows.size() - 1;
        }

        private void updateSelectionAfterScroll() {
            Row row = rows.get(selected);
            if (row.bottom() <= offset() || row.top >= offset() + body.h()) selected = rowAt(offset());
        }

        private void scrollTo(double position) {
            scroll = Math.clamp(position, 0, scrollMax(body, contentHeight));
            updateSelectionAfterScroll();
        }

        @Override public void onClick(double x, double y) {
            Scrollbar bar = scrollbar(body, contentHeight, offset());
            if (bar.max() > 0 && x >= bar.track().x() - 3) {
                grabOffset = bar.thumb().contains(x, y) ? (int) (y - bar.thumb().y()) : bar.thumb().h() / 2;
                scrollTo(bar.drag(y, grabOffset));
            } else {
                selected = rowAt((int) (y - body.y()) + offset());
            }
        }

        @Override public void onRelease(double x, double y) { grabOffset = -1; }
        @Override public void playDownSound(SoundManager manager) { /* Selecting a help row never executes it. */ }

        @Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
            if (button != 0 || grabOffset < 0) return false;
            scrollTo(scrollbar(body, contentHeight, offset()).drag(y, grabOffset));
            return true;
        }

        @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
            if (vertical == 0 || !Double.isFinite(vertical) || !body.contains(x, y)) return false;
            scrollTo(scroll - vertical * 28);
            return true;
        }

        @Override public boolean keyPressed(int key, int scan, int mods) {
            if (!isFocused()) return false;
            int page = Math.max(23, body.h() - 21);
            int next = switch (key) {
                case GLFW.GLFW_KEY_UP -> selected - 1;
                case GLFW.GLFW_KEY_DOWN -> selected + 1;
                case GLFW.GLFW_KEY_PAGE_UP -> Math.min(selected - 1, rowAt(rows.get(selected).top - page));
                case GLFW.GLFW_KEY_PAGE_DOWN -> Math.max(selected + 1, rowAt(rows.get(selected).top + page));
                case GLFW.GLFW_KEY_HOME -> 0;
                case GLFW.GLFW_KEY_END -> rows.size() - 1;
                default -> Integer.MIN_VALUE;
            };
            if (next == Integer.MIN_VALUE) return false;
            selected = Math.clamp(next, 0, rows.size() - 1);
            Row row = rows.get(selected);
            scroll = reveal(body, contentHeight, offset(), row.top, row.bottom());
            return true;
        }

        @Override protected void appendClickableNarrations(NarrationMessageBuilder narrator) {
            Row row = rows.get(selected);
            narrator.put(NarrationPart.TITLE, tr("narration", row.label, row.describedKeys()));
            narrator.put(NarrationPart.POSITION, tr("narration_position", selected + 1, rows.size()));
            narrator.put(NarrationPart.HINT, tr("narration_status", CastControlMode.label(), characterName()).append(row.detail));
            if (isFocused()) narrator.put(NarrationPart.USAGE, tr("narration_usage"));
        }
    }

    private static void fillRect(DrawContext context, Rect r, int color) {
        ClientUtil.fill(context, r.x(), r.y(), r.right(), r.bottom(), color);
    }

    private final class HelpButton extends ButtonWidget {
        private final boolean primary;
        private final Text accessible;

        HelpButton(Rect r, Text label, Text accessible, boolean primary, PressAction onPress) {
            super(r.x(), r.y(), r.w(), r.h(), label, onPress, DEFAULT_NARRATION_SUPPLIER);
            this.primary = primary;
            this.accessible = accessible;
            if (!label.equals(accessible)) setTooltip(Tooltip.of(accessible));
        }

        @Override protected MutableText getNarrationMessage() { return getNarrationMessage(accessible); }

        @Override protected void renderWidget(DrawContext context, int mouseX, int mouseY, float delta) {
            boolean lit = isFocused() || isHovered();
            int x = getX();
            int y = getY();
            int w = getWidth();
            int h = getHeight();
            ClientUtil.fill(context, x, y, x + w, y + h, primary ? (lit ? 0xffb3ecff : ACCENT) : (lit ? HOVER_SURFACE : SURFACE));
            ClientUtil.border(context, x, y, w, h, lit ? INK : (primary ? ACCENT : CAP_STROKE));
            Text label = trim(getMessage(), w - 10);
            context.drawText(textRenderer, label, x + (w - textRenderer.getWidth(label)) / 2,
                y + (h - textRenderer.fontHeight) / 2 + 1, primary ? PANEL : INK, false);
        }
    }
}
