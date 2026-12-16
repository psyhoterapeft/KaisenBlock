package com.cursedtech.config;

import com.cursedtech.CursedTech;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

/** config/cursedtech.json - created with defaults on first launch. */
public final class ModConfig {
    public enum DisconnectMode { COOP, COMPETITIVE }
    /** New installs are forgiving. Files predating this option keep the two original switches. */
    public DisconnectMode disconnectMode = DisconnectMode.COOP;
    /** Logging out while locked in a domain counts as death. */
    public boolean logoutKills = true;
    /** Losing connection (timeout) while locked in also counts as death. */
    public boolean timeoutKills = true;
    /** Barrier durability against attacks from outside. */
    public float barrierHp = 60f;
    /** Owner burnout after the domain ends (techniques locked), ticks. */
    public int burnoutTicks = 300;
    /** Base Shrine damage per second, before its 3x multiplier and target armor. */
    public float shrineDps = 3.5f;
    /** Cooldown put on every technique after switching character, ticks. */
    public int switchPenaltyTicks = 200;
    /** Minimum time between character switches, ticks. */
    public int switchCooldownTicks = 1200;
    /** Legacy config key, retained for loading old configs; no longer grants exemptions. */
    public boolean opsIgnoreBarrier = false;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static ModConfig instance = new ModConfig();

    public static ModConfig get() {
        return instance;
    }

    /** Migrate old opt-ins once. A misspelled or null mode must never become COMPETITIVE on restart. */
    public static ModConfig fromJson(com.google.gson.JsonObject json) {
        var normalized = json.deepCopy();
        var mode = normalized.get("disconnectMode");
        boolean legacy = mode == null && (json.has("logoutKills") || json.has("timeoutKills"));
        boolean competitive = mode != null && mode.isJsonPrimitive()
            && "COMPETITIVE".equalsIgnoreCase(mode.getAsString().trim());
        normalized.addProperty("disconnectMode",
            (legacy || competitive ? DisconnectMode.COMPETITIVE : DisconnectMode.COOP).name());
        return GSON.fromJson(normalized, ModConfig.class);
    }

    public static void load() {
        Path path = FabricLoader.getInstance().getConfigDir().resolve("cursedtech.json");
        try {
            if (Files.exists(path)) {
                try (Reader r = Files.newBufferedReader(path)) {
                    var json = com.google.gson.JsonParser.parseReader(r).getAsJsonObject();
                    instance = fromJson(json);
                }
            }
            Files.createDirectories(path.getParent());
            try (Writer w = Files.newBufferedWriter(path)) {
                GSON.toJson(instance, w);
            }
        } catch (Exception e) {
            CursedTech.LOGGER.warn("Could not read {}, using defaults", path, e);
        }
    }
}
