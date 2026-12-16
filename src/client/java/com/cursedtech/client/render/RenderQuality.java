package com.cursedtech.client.render;

import com.cursedtech.CursedTech;
import net.fabricmc.loader.api.FabricLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/** Client-only quality settings; independent of combat and network state. */
public enum RenderQuality {
    LOW(0, 0), MEDIUM(6, 2), HIGH(12, 3), ULTRA(20, 4);
    final int samples, ribbons;
    private static RenderQuality current = HIGH;
    private static final Properties options = new Properties();
    private static PresentationSettings display = PresentationSettings.DEFAULTS;
    public static PresentationSettings settings() { return display; }
    public static float shake() { return display.shake(); }
    public static float flash() { return display.flash(); }
    public static float bloom() { return display.bloom(); }
    public static float distortion() { return display.distortion(); }
    public static float particles() { return display.particles(); }
    public static float hudScale() { return display.hudScale(); }
    public static boolean minimalHud() { return display.minimalHud(); }
    public static boolean cinematicTitles() { return display.cinematicTitles(); }
    public static boolean adaptive() { return display.adaptive(); }

    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("cursedtech-render.properties");
    RenderQuality(int samples, int ribbons) { this.samples = samples; this.ribbons = ribbons; }
    public net.minecraft.text.Text label() {
        return net.minecraft.text.Text.translatable("gui.cursedtech.quality." + name().toLowerCase(java.util.Locale.ROOT));
    }

    public static RenderQuality current() { return current; }
    public static void load() {
        options.clear();
        display = PresentationSettings.DEFAULTS;
        current = HIGH;
        if (!Files.isRegularFile(FILE)) { save(display); return; }
        try (var in = Files.newInputStream(FILE)) {
            options.load(in);
            display = PresentationSettings.read(options);
            current = valueOf(options.getProperty("quality", "HIGH").trim().toUpperCase(java.util.Locale.ROOT));
        } catch (Exception e) { CursedTech.LOGGER.warn("Invalid render config, using HIGH", e); current = HIGH; }
    }

    public static RenderQuality cycle() {
        current = values()[(current.ordinal() + 1) % values().length];
        save(display);
        return current;
    }

    public static boolean apply(PresentationSettings requested) {
        if (!save(requested)) return false;
        display = requested;
        return true;
    }

    private static boolean save(PresentationSettings requested) {
        try {
            Files.createDirectories(FILE.getParent());
            Properties p = new Properties();
            p.putAll(options);
            requested.write(p);
            p.setProperty("quality", current.name());
            Path temp = Files.createTempFile(FILE.getParent(), "cursedtech-render-", ".tmp");
            try {
                try (var out = Files.newOutputStream(temp)) { p.store(out, "Cursed Render Engine - F9 changes quality"); }
                try {
                    Files.move(temp, FILE, java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                        java.nio.file.StandardCopyOption.ATOMIC_MOVE);
                } catch (java.nio.file.AtomicMoveNotSupportedException e) {
                    Files.move(temp, FILE, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                }
            } finally { Files.deleteIfExists(temp); }
            return true;
        } catch (Exception e) {
            CursedTech.LOGGER.warn("Could not save render config", e);
            return false;
        }
    }
}
