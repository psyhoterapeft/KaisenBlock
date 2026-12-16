package com.cursedtech.client;

import com.cursedtech.ability.Ability;
import com.cursedtech.ability.CharacterDef;
import com.cursedtech.client.fx.FxManager;
import com.cursedtech.client.render.RenderQuality;
import com.cursedtech.client.screen.CursedUi;
import com.cursedtech.client.screen.RadialMenuScreen;
import com.cursedtech.client.screen.TechniqueMenuScreen;
import com.cursedtech.client.screen.CharacterSelectScreen;
import com.cursedtech.client.screen.KeyHelpScreen;
import com.cursedtech.client.screen.PresentationScreen;
import com.cursedtech.client.fx.ShrineVisualRules;
import com.cursedtech.net.DomainStatePayload;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.text.Text;
import net.minecraft.util.Util;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

public final class CursedHud {
    private static final int[] DOMAIN_COLORS = {0x8FD8FF, 0xE0303A, 0x8A6CFF, 0xE5AFE9, com.cursedtech.domain.CoffinRules.COLOR};
    private static final int[] VIGNETTE = {0x3A8CFF, 0x8A0010, 0x1A0B33, 0x4A234D, 0x612212};
    private static final String[] DOMAIN_KEYS = {"void", "shrine", "garden", "swords", "coffin"};
    private static int chipId = -1;
    private static float chipHp = 1f;
    private static int lastEntity = -1;
    private static CharacterDef hintedDef;
    private static CastControlMode hintedMode;
    private static int hintStart;

    private CursedHud() {}

    public static void render(DrawContext ctx, RenderTickCounter counter) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) return;
        int sw = ctx.getScaledWindowWidth();
        int sh = ctx.getScaledWindowHeight();
        if (FxManager.flashAlpha > 0.01f) ClientUtil.fill(ctx,0, 0, sw, sh, ClientUtil.argb(FxManager.flashColor, FxManager.flashAlpha * RenderQuality.flash()));
        DomainStatePayload.Entry trap = ClientDomains.trappedIn();
        if (trap != null) vignette(ctx, sw, sh, VIGNETTE[MathHelper.clamp(trap.type(), 0, DOMAIN_KEYS.length - 1)], Util.getMeasuringTimeMs());
        if (mc.options.hudHidden) return;
        if (trap == null && !FxManager.hidesWorld()) {
            float presence = ClientDomains.shrineAtmosphere(mc.world, counter.getTickDelta(false));
            // An atmospheric edge is still visible underground or when vanilla fog is disabled.
            if (presence > .01f) {
                int depth = Math.max(6, sh / 9);
                int tint = ClientUtil.argb(0x7C061A, .30f * presence);
                ClientUtil.gradient(ctx,0, 0, sw, depth, tint, 0x007C061A);
                ClientUtil.gradient(ctx,0, sh - depth, sw, sh, 0x007C061A, tint);
            }
        }
        if (mc.currentScreen instanceof RadialMenuScreen || mc.currentScreen instanceof TechniqueMenuScreen
            || mc.currentScreen instanceof CharacterSelectScreen || mc.currentScreen instanceof KeyHelpScreen
            || mc.currentScreen instanceof PresentationScreen) return;
        float scale = HudRules.scale(sw, sh, RenderQuality.hudScale());
        var matrices = ctx.getMatrices();
        matrices.push();
        try {
            // Vanilla HUD elements may have left nearer depth (notably the boss bar).
            matrices.translate(0, 0, 300);
            matrices.scale(scale, scale, 1);
            drawStatus(ctx, mc, (int) (sw / scale), (int) (sh / scale), scale, counter.getTickDelta(false));
        } finally { matrices.pop(); }
    }

    private static void drawStatus(DrawContext ctx, MinecraftClient mc, int sw, int sh, float scale, float delta) {
        CharacterDef def = ClientState.def();
        boolean minimal = RenderQuality.minimalHud();
        int age = mc.player.age;
        if (def != hintedDef || CastControlMode.current() != hintedMode || mc.player.getId() != lastEntity || age < hintStart) {
            hintStart = age;
            hintedDef = def;
            hintedMode = CastControlMode.current();
            lastEntity = mc.player.getId();
        }
        int domainBottom = domainBar(ctx, mc, sw, sh, def != null, delta);
        boolean hints = !minimal && domainBottom == 0 && age - hintStart < 100;
        // Don't compete with vanilla boss / status effects in the top-right corner.
        if (hints && mc.player.getStatusEffects().isEmpty() && sw * scale > 460) {
            Text helpKey = EnglishKeyLabels.of(CursedTechClient.KEY_HELP);
            Text keys = Text.translatable("hud.cursedtech.key_help", helpKey);
            int room = sw / 2 - (int) Math.ceil(99 / scale) - 13;
            if (mc.textRenderer.getWidth(keys) > room) keys = helpKey;
            int kw = mc.textRenderer.getWidth(keys);
            if (kw <= room) {
                ClientUtil.fill(ctx, sw - kw - 13, 4, sw - 4, 17, 0xD7101720);
                ClientUtil.border(ctx, sw - kw - 13, 4, kw + 9, 13, CursedUi.BORDER);
                ctx.drawText(mc.textRenderer, keys, sw - kw - 8, 6, CursedUi.MUTED, false);
            }
        }
        if(mc.crosshairTarget instanceof net.minecraft.util.hit.EntityHitResult hit
            &&hit.getEntity() instanceof net.minecraft.entity.player.PlayerEntity opponent
            &&opponent!=mc.player&&opponent.isAlive()&&!opponent.isSpectator()){
            int barWidth = Math.min(104, sw - 10), barY = Math.max(sh / 2 + 21, domainBottom + 13);
            if (barWidth > 0 && barY + 9 < sh - 21) {
                CursedUi.fit(ctx, mc.textRenderer, opponent.getDisplayName(), sw / 2, barY - 10,
                    Math.min(sw-10, 178), 1f, CursedUi.INK, true);
                HealthBar.draw(ctx,opponent,sw/2-barWidth/2,barY,barWidth);
            }
        }
        if (def == null || sw < 168) return;
        TextRenderer tr = mc.textRenderer;
        ClientState.displayEnergy = MathHelper.lerp(0.15f, ClientState.displayEnergy, ClientState.energy);

        // Reserve the first vanilla boss row where it could intersect the character card.
        int x = 6, y = (sw / 2 - 160) * scale < 96 ? (int)Math.ceil(22 / scale) + 2 : 6;
        CursedUi.panel(ctx, x - 2, y - 2, 152, 34, def.color());
        ClientUtil.tex(ctx, ClientUtil.emblem(def.id()), x + 2, y + 2, 27, 128, 1f);

        int bx = x + 34, by = y + 14, bw = 110, bh = 6;
        CursedUi.fit(ctx, tr, Text.translatable("character.cursedtech." + def.id()), bx, y + 2, bw, 1, CursedUi.INK, false);
        ClientUtil.fill(ctx,bx - 1, by - 1, bx + bw + 1, by + bh + 1, 0xFF000000);
        ClientUtil.fill(ctx,bx, by, bx + bw, by + bh, 0xFF1A1A22);
        float frac = MathHelper.clamp(ClientState.displayEnergy / ClientState.maxEnergy, 0f, 1f);
        int fw = (int) (bw * frac);
        int light = ClientUtil.mix(def.color(), 0xFFFFFF, 0.45f);
        ClientUtil.fill(ctx,bx, by, bx + fw, by + bh, ClientUtil.argb(def.color(), 1f));
        ClientUtil.fill(ctx,bx, by, bx + fw, by + 3, ClientUtil.argb(light, 1f));
        String num = Math.max(0, (int) ClientState.energy) + " / " + ClientState.maxEnergy;
        ctx.drawText(tr, num, bx + bw - tr.getWidth(num), by + bh + 2, 0xFFBBBBCC, true);

        int iy = y + 38;
        int size = 20;
        boolean hotkeys = CastControlMode.current() == CastControlMode.HOTKEYS;
        boolean hasMaximum = false;
        int visible = 0;
        for (int i = 0; i < def.abilities().size(); i++) {
            Ability a = def.abilities().get(i);
            int cd = ClientState.cooldown(i);
            if (minimal && cd <= 0) continue;
            int ix = x + visible++ * (size + 4);
            boolean ready = cd <= 0 && ClientState.lock <= 0;
            boolean canPay = mc.player.isCreative() || ClientState.energy >= a.cost();
            boolean maximum = a.maximumOutputSpec() != null;
            hasMaximum |= maximum;
            ClientUtil.fill(ctx, ix - 1, iy - 1, ix + size + 1, iy + size + 1, CursedUi.PANEL);
            ClientUtil.border(ctx, ix - 1, iy - 1, size + 2, size + 2,
                ready && canPay ? CursedUi.accent(def.color()) : CursedUi.BORDER);
            ClientUtil.tex(ctx, ClientUtil.abilityIcon(a.id()), ix, iy, size, 32, ready && canPay ? 1f : 0.56f);
            if (maximum) ClientUtil.fill(ctx, ix + size - 4, iy + 1, ix + size - 1, iy + 4, CursedUi.ACCENT);
            if (cd > 0) {
                float f = MathHelper.clamp(cd / (float) a.cooldown(), 0f, 1f);
                ClientUtil.fill(ctx,ix, iy, ix + size, iy + (int) (size * f), 0xAA000000);
                String s = CursedUi.seconds(cd);
                ctx.getMatrices().push();
                ctx.getMatrices().translate(0, 0, 200);
                ctx.drawCenteredTextWithShadow(tr, s, ix + size / 2, iy + 6, 0xFFFFFFFF);
                ctx.getMatrices().pop();
            }
            if (!minimal && hotkeys && i < CursedTechClient.ABILITY_KEYS.length) {
                Text key = EnglishKeyLabels.of(CursedTechClient.ABILITY_KEYS[i]);
                float keyScale = Math.min(1f, 22f / Math.max(1, tr.getWidth(key)));
                ctx.getMatrices().push();
                ctx.getMatrices().translate(ix + size / 2f, iy + size + 3, 0);
                ctx.getMatrices().scale(keyScale, keyScale, 1);
                ctx.drawCenteredTextWithShadow(tr, key, 0, 0, 0xFFE0E7F5);
                ctx.getMatrices().pop();
            }
        }
        if (!hints && ClientState.lock <= 0) return;
        int hintY = iy + (visible > 0 ? size + (hotkeys && !minimal ? 15 : 4) : 0);
        if (ClientState.lock > 0) {
            CursedUi.fit(ctx, tr, Text.translatable("hud.cursedtech.locked"), x, hintY,
                Math.min(sw - 12, 144), 1f, CursedUi.DANGER, false);
        } else {
            Text hint = hotkeys
                ? Text.translatable("hud.cursedtech.hotkeys", EnglishKeyLabels.of(CursedTechClient.CAST_MODE))
                : Text.translatable("hud.cursedtech.hint", EnglishKeyLabels.of(CursedTechClient.RADIAL));
            CursedUi.fit(ctx, tr, hint, x, hintY, Math.min(140, sw - 12), 1f, CursedUi.MUTED, false);
        }
        if (hasMaximum && ClientState.lock <= 0 && hintY + 19 < sh / 2 - 10) {
            Text hint = Text.translatable("gui.cursedtech.ui.hud_max",
                EnglishKeyLabels.of(CursedTechClient.MAXIMUM_OUTPUT));
            CursedUi.fit(ctx, tr, hint, x, hintY + 10, Math.min(148, sw - 12), 1f, CursedUi.ACCENT, false);
        }
    }

    /** Pulsing tinted edges while locked inside a domain. */
    private static void vignette(DrawContext ctx, int sw, int sh, int rgb, long time) {
        float pulse = 0.85f + 0.15f * (float) Math.sin(time / 450.0);
        int steps = 12;
        int depth = Math.max(16, Math.min(sw, sh) / 6);
        int band = Math.max(1, depth / steps);
        for (int i = 0; i < steps; i++) {
            float f = 1f - i / (float) steps;
            int c = ClientUtil.argb(rgb, 0.5f * f * f * pulse);
            int in = i * band;
            ClientUtil.fill(ctx,in, in, sw - in, in + band, c);
            ClientUtil.fill(ctx,in, sh - in - band, sw - in, sh - in, c);
            ClientUtil.fill(ctx,in, in + band, in + band, sh - in - band, c);
            ClientUtil.fill(ctx,sw - in - band, in + band, sw - in, sh - in - band, c);
        }
    }

    private static Text status(String id, Object... args) {
        return Text.translatable("gui.cursedtech.display." + id, args);
    }

    /** One active strip, not a second HUD over a large vanilla title. No cast/damage authority. */
    private static int domainBar(DrawContext ctx, MinecraftClient mc, int sw, int sh, boolean hasPanel, float delta) {
        DomainStatePayload.Entry best = null;
        double bestKey = Double.MAX_VALUE;
        Vec3d pos = mc.player.getPos();
        for (DomainStatePayload.Entry d : ClientDomains.all()) {
            if (ClientDomains.remaining(d) == 0 && d.duration() > 1) continue;
            double dist = ShrineVisualRules.distanceToEdge(pos.x - d.x(), pos.y - d.y(), pos.z - d.z(), d.radius());
            if (!d.trapped() && dist > 32) continue;
            double key = d.trapped() ? -1.0E9 : dist;
            if (key < bestKey) {
                bestKey = key;
                best = d;
            }
        }
        if (best == null) best = ClientDomains.nearestShrine(pos);
        if (best == null) {
            chipId = -1;
            return 0;
        }

        int type = MathHelper.clamp(best.type(), 0, DOMAIN_KEYS.length - 1);
        int color = DOMAIN_COLORS[type], accent = CursedUi.accent(color);
        int remaining = ClientDomains.remaining(best), seconds = (remaining + 19) / 20;
        double dx = pos.x - best.x(), dy = pos.y - best.y(), dz = pos.z - best.z();
        double edge = ShrineVisualRules.distanceToEdge(dx, dy, dz, best.radius());
        // Distant dimension-wide ambience keeps the compact strip, never a remote title.
        float intro = HudRules.intro(best.duration() - remaining + delta, RenderQuality.cinematicTitles()
            && !RenderQuality.minimalHud() && remaining > 0 && (best.trapped() || edge < best.radius()));
        DomainStatePayload.Entry rival = null;
        for (DomainStatePayload.Entry other : ClientDomains.all()) {
            if (other.id() == best.id() || ClientDomains.remaining(other) <= 0) continue;
            if (HudRules.overlap(best.x()-other.x(), best.y()-other.y(), best.z()-other.z(),
                    best.radius(), other.radius())) {
                rival = other;
                break;
            }
        }
        var card = HudRules.banner(sw, sh, hasPanel, rival != null, !mc.player.getStatusEffects().isEmpty(), intro);
        if (card.w() < 60) return 0;
        TextRenderer tr = mc.textRenderer;
        CursedUi.panel(ctx, card.x(), card.y(), card.w(), card.h(), color);
        int cx = card.centerX(), x = card.x() + 6, w = card.w() - 12;
        int y = card.y() + 16 + Math.round(12 * intro);
        Text name = Text.translatable("domain.cursedtech." + DOMAIN_KEYS[type]);
        CursedUi.fit(ctx, tr, name, cx, card.y() + 4, w, 1 + 1.1f * intro, accent, true);
        float time = MathHelper.clamp(remaining / (float) Math.max(1, best.duration()), 0f, 1f);
        Text detail;
        int ink;
        ClientUtil.fill(ctx, x, y, x + w, y + 4, CursedUi.BORDER);
        if (!best.barrier()) {
            chipId = -1;
            ClientUtil.fill(ctx, x, y, x + (int)(w * time), y + 4, ClientUtil.argb(color, 1f));
            boolean inside = ShrineVisualRules.inside(dx, dy, dz, best.radius());
            int blocks = HudRules.edgeBlocks(edge);
            if (type == ShrineVisualRules.TYPE) {
                // In a clash this is the marked Shrine edge, not a guarantee of absolute safety.
                detail = status(inside ? "shrine_exit" : "shrine_edge", blocks, seconds);
            } else {
                detail = status("incomplete", seconds);
            }
            ink = type == ShrineVisualRules.TYPE && inside ? CursedUi.DANGER : CursedUi.INK;
        } else {
            float hp = MathHelper.clamp(best.hp(), 0f, 1f);
            if (chipId != best.id()) {
                chipId = best.id();
                chipHp = hp;
            }
            chipHp = Math.max(hp, MathHelper.lerp(.04f, chipHp, hp));
            int cw = (int) (w * chipHp), fw = (int) (w * hp);
            if (cw > fw) ClientUtil.fill(ctx, x + fw, y, x + cw, y + 4, 0xCCFFFFFF);
            ClientUtil.fill(ctx, x, y, x + fw, y + 4, ClientUtil.argb(color, 1f));
            String pct = Math.round(hp * 100) + "%";
            boolean heating = type == com.cursedtech.domain.CoffinRules.TYPE_ID && best.trapped()
                && best.duration() - remaining < com.cursedtech.domain.CoffinRules.FIRST_PULSE;
            detail = remaining > 0 ? status(heating ? "coffin_heating" : best.trapped() ? "trapped" : "barrier", pct, seconds)
                : Text.translatable(best.trapped() ? "hud.cursedtech.domain_trapped" : "hud.cursedtech.domain_barrier", pct);
            ink = best.trapped() ? CursedUi.DANGER : CursedUi.INK;
        }
        CursedUi.fit(ctx, tr, detail, cx, y+7, w, 1f, ink, true);
        if (rival != null) {
            int other = MathHelper.clamp(rival.type(), 0, DOMAIN_KEYS.length - 1);
            Text clash = status("clash", Text.translatable("domain.cursedtech." + DOMAIN_KEYS[other]));
            CursedUi.fit(ctx, tr, clash, cx, y+18, w, 1f, CursedUi.accent(DOMAIN_COLORS[other]), true);
        }
        return card.bottom();
    }
}
