package com.cursedtech.client.render;

import java.util.Properties;

/** Immutable client settings; the screen edits a draft, not the live renderer. */
public record PresentationSettings(float shake, float flash, float bloom, float distortion, float particles,
                                   float hudScale, boolean minimalHud, boolean cinematicTitles, boolean adaptive) {
    public static final PresentationSettings DEFAULTS = new PresentationSettings(1,1,1,1,1,1,false,true,true);

    public PresentationSettings {
        shake = limit(shake, 0, 1);
        flash = limit(flash, 0, 1);
        bloom = limit(bloom, 0, 1);
        distortion = limit(distortion, 0, 1);
        particles = limit(particles, 0, 1);
        hudScale = limit(hudScale, .75f, 1.25f);
    }

    private static float limit(float value, float min, float max) {
        return Float.isFinite(value) ? Math.clamp(value, min, max) : 1f;
    }

    private static float number(Properties p, String key) {
        try { return Float.parseFloat(p.getProperty(key, "1")); }
        catch (NumberFormatException ignored) { return 1; }
    }

    private static boolean flag(Properties p, String key, boolean fallback) {
        return switch (p.getProperty(key, "").trim().toLowerCase(java.util.Locale.ROOT)) {
            case "true" -> true;
            case "false" -> false;
            default -> fallback;
        };
    }

    public static PresentationSettings read(Properties p) {
        return new PresentationSettings(number(p,"shake"), number(p,"flash"), number(p,"bloom"),
            number(p,"distortion"), number(p,"particles"), number(p,"hudScale"),
            flag(p,"minimalHud",false), flag(p,"cinematicTitles",true), flag(p,"adaptive",true));
    }

    public void write(Properties p) {
        p.setProperty("shake", Float.toString(shake));
        p.setProperty("flash", Float.toString(flash));
        p.setProperty("bloom", Float.toString(bloom));
        p.setProperty("distortion", Float.toString(distortion));
        p.setProperty("particles", Float.toString(particles));
        p.setProperty("hudScale", Float.toString(hudScale));
        p.setProperty("minimalHud", Boolean.toString(minimalHud));
        p.setProperty("cinematicTitles", Boolean.toString(cinematicTitles));
        p.setProperty("adaptive", Boolean.toString(adaptive));
    }
}
