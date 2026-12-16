package com.cursedtech.client.screen;

import com.cursedtech.ability.Ability;
import com.cursedtech.ability.CharacterDef;
import com.cursedtech.ability.MaximumOutputInputRules;
import com.cursedtech.client.ClientState;
import com.cursedtech.client.ClientUtil;
import com.cursedtech.client.CursedTechClient;
import com.cursedtech.client.EnglishKeyLabels;
import com.cursedtech.client.HudRules;
import com.cursedtech.client.TechniqueRequests;
import com.cursedtech.net.TechniqueHoldPayload;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.util.Util;
import net.minecraft.util.math.MathHelper;

import java.util.List;

public class RadialMenuScreen extends Screen {
    private final long opened = Util.getMeasuringTimeMs();
    private int hovered = -1;
    private int activeHoldIndex = -1;
    private long activeHoldRequestId;
    private boolean activeMaximumOutput;
    private float energyAtStart;
    private final String character = ClientState.character;

    public RadialMenuScreen() {
        super(Text.translatable("gui.cursedtech.radial"));
    }

    @Override
    public void tick() {
        if (client == null || !client.isWindowFocused() || client.player == null
            || !client.player.isAlive() || client.player.isSpectator()
            || !character.equals(ClientState.character)) close();
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void renderBackground(DrawContext ctx, int mouseX, int mouseY, float delta) {
        float a = Math.min(1f, (Util.getMeasuringTimeMs() - opened) / 200f);
        ClientUtil.gradient(ctx,0, 0, this.width, this.height, ClientUtil.argb(0x000000, 0.35f * a), ClientUtil.argb(0x05000A, 0.65f * a));
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        CharacterDef def = ClientState.def();
        if (def == null || !character.equals(ClientState.character)) {
            close();
            return;
        }
        List<Ability> list = def.abilities();
        int n = list.size();
        UiLayout.Radial layout = UiLayout.radial(width, height);
        float cx = layout.cx(), cy = layout.cy();
        long now = Util.getMeasuringTimeMs();
        float raw = Math.min(1f, (now - opened) / 220f);
        float anim = 1f - (1f - raw) * (1f - raw) * (1f - raw);
        float r1 = layout.radius() * anim, r0 = r1 * .41f;
        double step = Math.PI * 2 / n;

        double dx = mouseX - cx, dy = mouseY - cy;
        hovered = -1;
        if (dx * dx + dy * dy > layout.deadZone() * layout.deadZone()) {
            double ang = Math.atan2(dy, dx) + Math.PI / 2 + step / 2;
            ang = ((ang % (Math.PI * 2)) + Math.PI * 2) % (Math.PI * 2);
            hovered = MathHelper.clamp((int) (ang / step), 0, n - 1);
        }
        updateHoldSelection(list);

        float emphasis = Math.min(7f, layout.radius() * .08f) * anim;
        for (int i = 0; i < n; i++) {
            double mid = -Math.PI / 2 + i * step;
            double a0 = mid - step / 2 + 0.035, a1 = mid + step / 2 - 0.035;
            boolean h = i == hovered;
            Ability ability = list.get(i);
            var mode = selectedMode(ability, i);
            boolean unavailable = reason(ability, i, mode) != HudRules.Reason.NONE;
            float outer = h ? r1 + emphasis : r1;
            int inner = h ? CursedUi.tint(def.color(), CursedUi.PANEL, .24f) : CursedUi.PANEL;
            int out = h ? CursedUi.tint(def.color(), CursedUi.SURFACE, .48f) :
                unavailable ? CursedUi.tint(CursedUi.DANGER, CursedUi.SURFACE, .12f) : CursedUi.SURFACE;
            int edge = h ? (unavailable ? CursedUi.DANGER : CursedUi.accent(def.color()))
                : CursedUi.tint(def.color(), CursedUi.BORDER, .36f);
            ClientUtil.arc(ctx, cx, cy, r0, outer, a0, a1, inner, out);
            ClientUtil.arc(ctx, cx, cy, outer, outer + (h ? 2f : 1f) * anim, a0, a1, edge, edge);
            int ticks = ClientState.cooldown(i);
            if (ticks > 0) {
                int duration = mode == MaximumOutputInputRules.Mode.MAXIMUM_OUTPUT
                    ? ability.maximumOutputSpec().cooldown() : ability.cooldown();
                float fraction = Math.min(1f, ticks / (float) Math.max(1, duration));
                ClientUtil.arc(ctx, cx, cy, outer - 2*anim, outer, a0, a0 + (a1-a0)*fraction,
                    CursedUi.DANGER, CursedUi.DANGER);
            }
            if (h) {
                ClientUtil.arc(ctx, cx, cy, r0, r0+anim*2, a0+.07, a1-.07, edge, edge);
            }
        }
        int rim = CursedUi.tint(def.color(), CursedUi.BORDER, .55f);
        ClientUtil.arc(ctx, cx, cy, Math.max(0,r0 - 3), Math.max(0,r0 - 1), 0, Math.PI * 2, rim, rim);
        ClientUtil.arc(ctx, cx, cy, 0, Math.max(0,r0 - 3), 0, Math.PI * 2, CursedUi.PANEL, CursedUi.SURFACE);
        ctx.draw();
        float emblem = Math.min(58f, r0 * 1.5f);
        if (hovered < 0 && emblem > 0) {
            ClientUtil.tex(ctx, ClientUtil.emblem(def.id()), cx - emblem / 2, cy - emblem / 2, emblem, 128, anim);
        } else if (hovered >= 0) {
            Ability selected = list.get(hovered);
            var problem = reason(selected, hovered, selectedMode(selected, hovered));
            int ink = problem == HudRules.Reason.NONE ? CursedUi.accent(def.color()) : CursedUi.DANGER;
            TechniqueGlyph.draw(ctx, selected.id(), (int)cx, (int)cy,
                Math.min(4, (int)((r0 - 4) / 8)), ink);
        }

        for (int i = 0; i < n; i++) {
            Ability ab = list.get(i);
            double mid = -Math.PI / 2 + i * step;
            boolean h = i == hovered;
            float rr = (r0 + (h ? r1 + emphasis : r1)) / 2f;
            float size = Math.min(h ? 30f : 24f, r1 * .40f);
            float ix = cx + (float) Math.cos(mid) * rr - size / 2;
            float iy = cy + (float) Math.sin(mid) * rr - size / 2;
            int cdt = ClientState.cooldown(i);
            boolean blocked = reason(ab, i, selectedMode(ab,i)) != HudRules.Reason.NONE;
            ClientUtil.tex(ctx, ClientUtil.abilityIcon(ab.id()), ix, iy, size, 32, anim * (blocked ? .45f : 1f));
            if (cdt > 0 && size >= 10f) {
                Text seconds = Text.literal(CursedUi.seconds(cdt));
                int x = (int)(ix + size / 2), y = (int)(iy + size / 2 - 4);
                int maxWidth = (int)size + 2;
                int half = (Math.min(textRenderer.getWidth(seconds), maxWidth) + 1) / 2 + 2;
                // Keep the remaining time legible over the kanji, even on a highlighted sector.
                ClientUtil.fill(ctx, x - half, y - 2, x + half, y + textRenderer.fontHeight + 1, CursedUi.PANEL);
                ctx.getMatrices().push();
                try {
                    ctx.getMatrices().translate(0, 0, 300);
                    CursedUi.fit(ctx, textRenderer, seconds, x, y, maxWidth, 1, CursedUi.DANGER, true);
                } finally {
                    ctx.getMatrices().pop();
                }
            }
        }

        renderTooltip(ctx, layout.tooltip(), def, hovered >= 0 ? list.get(hovered) : null);
    }

    private MaximumOutputInputRules.Mode selectedMode(Ability ability, int slot) {
        return MaximumOutputInputRules.resolveSelection(CursedTechClient.MAXIMUM_OUTPUT.isPressed(),
            ability.maximumOutputSpec() != null, ability.chargeSpec() != null,
            activeHoldIndex == slot && activeMaximumOutput);
    }

    private static int cost(Ability a, MaximumOutputInputRules.Mode mode) {
        return mode == MaximumOutputInputRules.Mode.MAXIMUM_OUTPUT ? a.maximumOutputSpec().cost() : a.cost();
    }

    private float balance(int slot) {
        // A START is not an acknowledgement. Freeze the pre-reservation balance for this request only.
        return activeHoldIndex == slot ? energyAtStart : ClientState.energy;
    }

    private HudRules.Reason reason(Ability a, int slot, MaximumOutputInputRules.Mode mode) {
        return HudRules.reason(mode == MaximumOutputInputRules.Mode.UNAVAILABLE,
            ClientState.lock, ClientState.cooldown(slot), balance(slot), cost(a,mode),
            client != null && client.player != null && client.player.isCreative());
    }

    private void renderTooltip(DrawContext ctx, UiLayout.Rect box, CharacterDef def, Ability ability) {
        if (box.w() < 36 || box.h() < 18) return;
        CursedUi.panel(ctx, box, def.color());
        int textWidth = box.w() - 15, x = box.x() + 8, y = box.y() + 6, end = box.bottom() - 5;
        int lineH = CursedUi.lineHeight(textRenderer);
        ctx.enableScissor(box.x() + 1, box.y() + 1, box.right() - 1, box.bottom() - 1);
        try {
            if (ability == null) {
                CursedUi.fit(ctx, textRenderer, Text.translatable("character.cursedtech." + def.id()),
                    x, y, textWidth, 1, CursedUi.accent(def.color()), false);
                CursedUi.fit(ctx, textRenderer, Text.translatable("gui.cursedtech.cost",
                    (int) ClientState.energy + " / " + ClientState.maxEnergy), x, y+lineH, textWidth, 1, CursedUi.MUTED, false);
                return;
            }

            String key = "ability.cursedtech." + ability.id();
            var mode = selectedMode(ability, hovered);
            int price = cost(ability, mode);
            boolean maximum = mode == MaximumOutputInputRules.Mode.MAXIMUM_OUTPUT;
            var problem = reason(ability, hovered, mode);
            Text message = switch (problem) {
                case MAXIMUM -> PresentationScreen.label("maximum");
                case LOCK -> PresentationScreen.label("lock", CursedUi.seconds(ClientState.lock));
                case COOLDOWN -> PresentationScreen.label("cooldown", CursedUi.seconds(ClientState.cooldown(hovered)));
                case ENERGY -> PresentationScreen.label("shortage", Math.max(1,(int)Math.ceil(price-balance(hovered))));
                case NONE -> null;
            };
            // Always reserve a line for price and cause; longer translated names wrap above it.
            Text title = Text.translatable(key);
            List<OrderedText> lines = CursedUi.wrap(textRenderer, title, textWidth);
            int needed = message != null ? 2 : 1;
            if (y + (lines.size()+needed)*lineH <= end) {
                y = CursedUi.drawLines(ctx, textRenderer, lines, x, y, CursedUi.INK);
            } else {
                CursedUi.fit(ctx, textRenderer, title, x, y, textWidth, 1, CursedUi.INK, false);
                y += lineH;
            }
            Text cost = ability.id().equals(com.cursedtech.ability.TenShadows.SLOT_ID)
                ? Text.translatable("gui.cursedtech.shadow_variable_cost")
                : maximum ? PresentationScreen.label("max_price", price) : PresentationScreen.label("price", price);
            if (message != null && y+lineH*2 > end) {
                cost = PresentationScreen.label("combo", cost, message);
                message = null;
            }
            CursedUi.fit(ctx, textRenderer, cost, x, y, textWidth, 1,
                problem == HudRules.Reason.NONE || message != null ? CursedUi.ACCENT : CursedUi.DANGER, false);
            y += lineH;
            if (message != null) {
                CursedUi.fit(ctx, textRenderer, message, x, y, textWidth, 1, CursedUi.DANGER, false);
                y += lineH;
            } else if (problem == HudRules.Reason.NONE
                    && (maximum || mode == MaximumOutputInputRules.Mode.CHARGED) && y + lineH <= end) {
                CursedUi.fit(ctx, textRenderer, Text.translatable("gui.cursedtech.ui.radial_release",
                    EnglishKeyLabels.of(CursedTechClient.RADIAL)), x, y, textWidth, 1, CursedUi.MUTED, false);
                y += lineH;
            }
            if (y + lineH > end) return;
            List<OrderedText> desc = CursedUi.wrap(textRenderer, Text.translatable(key + ".desc"), textWidth);
            if (y + desc.size() * lineH <= end) {
                CursedUi.drawLines(ctx, textRenderer, desc, x, y, CursedUi.MUTED);
            } else {
                CursedUi.fit(ctx, textRenderer, Text.translatable("gui.cursedtech.ui.details_key",
                    EnglishKeyLabels.of(CursedTechClient.MENU)), x, y, textWidth, 1, CursedUi.MUTED, false);
            }
        } finally { ctx.disableScissor(); }
    }

    private void updateHoldSelection(List<Ability> abilities) {
        int next = -1;
        boolean nextMaximumOutput = false;
        if (hovered >= 0) {
            Ability ability = abilities.get(hovered);
            boolean activeMaximumSameSlot = activeHoldIndex == hovered && activeMaximumOutput;
            MaximumOutputInputRules.Mode mode = MaximumOutputInputRules.resolveSelection(
                CursedTechClient.MAXIMUM_OUTPUT.isPressed(), ability.maximumOutputSpec() != null,
                ability.chargeSpec() != null, activeMaximumSameSlot);
            if (mode == MaximumOutputInputRules.Mode.CHARGED || mode == MaximumOutputInputRules.Mode.MAXIMUM_OUTPUT) {
                next = hovered;
                nextMaximumOutput = mode == MaximumOutputInputRules.Mode.MAXIMUM_OUTPUT;
            }
        }
        if (next == activeHoldIndex && nextMaximumOutput == activeMaximumOutput) return;
        finishHold(TechniqueHoldPayload.CANCEL);
        if (next < 0) return;
        energyAtStart = ClientState.energy;
        long id = TechniqueRequests.start(next, nextMaximumOutput);
        if (id > 0) {
            activeHoldIndex = next;
            activeHoldRequestId = id;
            activeMaximumOutput = nextMaximumOutput;
        }
    }

    private void finishHold(int action) {
        if (activeHoldIndex < 0) return;
        TechniqueRequests.finish(action, activeHoldIndex, activeHoldRequestId, activeMaximumOutput);
        activeHoldIndex = -1;
        activeHoldRequestId = 0;
        activeMaximumOutput = false;
        energyAtStart = 0;
    }

    private void cast(int i) {
        CharacterDef def = ClientState.def();
        if (def == null || !character.equals(ClientState.character) || i < 0 || i >= def.abilities().size()) return;
        Ability ability = def.abilities().get(i);
        MaximumOutputInputRules.Mode mode = MaximumOutputInputRules.resolveSelection(
            CursedTechClient.MAXIMUM_OUTPUT.isPressed(), ability.maximumOutputSpec() != null,
            ability.chargeSpec() != null, activeHoldIndex == i && activeMaximumOutput);
        if (mode == MaximumOutputInputRules.Mode.UNAVAILABLE) {
            if (client != null && client.player != null)
                client.player.sendMessage(Text.translatable("msg.cursedtech.maximum_output_unavailable"), true);
            close();
            return;
        }
        if (mode == MaximumOutputInputRules.Mode.CHARGED || mode == MaximumOutputInputRules.Mode.MAXIMUM_OUTPUT) {
            if (activeHoldIndex == i) finishHold(TechniqueHoldPayload.RELEASE);
            close();
            return;
        }
        TechniqueRequests.cast(i);
        close();
    }

    @Override
    public void removed() {
        finishHold(TechniqueHoldPayload.CANCEL);
        super.removed();
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        if (CursedTechClient.RADIAL.matchesKey(keyCode, scanCode)) {
            if (!character.equals(ClientState.character)) { close(); return true; }
            if (activeHoldIndex >= 0) {
                finishHold(hovered == activeHoldIndex ? TechniqueHoldPayload.RELEASE : TechniqueHoldPayload.CANCEL);
                close();
            } else if (hovered >= 0) {
                cast(hovered);
            } else if (Util.getMeasuringTimeMs() - opened > 250) close();
            return true;
        }
        return super.keyReleased(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (!character.equals(ClientState.character)) { close(); return true; }
        if (button == 0 && hovered >= 0) {
            if (activeHoldIndex == hovered) {
                finishHold(TechniqueHoldPayload.RELEASE);
                close();
            } else {
                cast(hovered);
            }
            return true;
        }
        if (button == 1) {
            close();
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }
}
