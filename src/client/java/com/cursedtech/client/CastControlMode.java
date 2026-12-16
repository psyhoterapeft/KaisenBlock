package com.cursedtech.client;

import com.cursedtech.CursedTech;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.text.Text;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/** Client preference only; no server or balance changes. */
public enum CastControlMode {
    RADIAL, HOTKEYS;
    private static CastControlMode current = RADIAL;
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("cursedtech-controls.properties");

    public static CastControlMode current() { return current; }
    public static Text label() {
        return Text.translatable("gui.cursedtech.mode." + (current == RADIAL ? "radial" : "hotkeys"));
    }
    public static Text buttonText() { return Text.translatable("gui.cursedtech.mode", label()); }
    public static void load() {
        if (!Files.isRegularFile(FILE)) return;
        try (var in = Files.newInputStream(FILE)) {
            Properties p = new Properties();
            p.load(in);
            current = valueOf(p.getProperty("mode", "RADIAL"));
        } catch (Exception e) {
            current = RADIAL;
            CursedTech.LOGGER.warn("Invalid cast control mode; using radial", e);
        }
    }
    public static void toggle() {
        HotkeyCasting.cancel();
        current = current == RADIAL ? HOTKEYS : RADIAL;
        try {
            Files.createDirectories(FILE.getParent());
            Properties p = new Properties();
            p.setProperty("mode", current.name());
            try (var out = Files.newOutputStream(FILE)) { p.store(out, "KaisenBlock controls"); }
        } catch (Exception e) {
            CursedTech.LOGGER.warn("Could not save cast control mode", e);
        }
    }
}
