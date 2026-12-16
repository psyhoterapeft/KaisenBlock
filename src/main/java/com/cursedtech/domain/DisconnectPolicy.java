package com.cursedtech.domain;

import com.cursedtech.config.ModConfig;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.text.TranslatableTextContent;

import java.util.Map;
import java.util.WeakHashMap;

/** Server-thread only. A TCP close is not proof of intent. Never parse translated or user-supplied strings. */
public final class DisconnectPolicy {
    private static final int MENU_QUIT_TICKS = 10;
    private static final Map<ServerPlayNetworkHandler, Integer> MENU_QUITS = new WeakHashMap<>();

    private DisconnectPolicy() {}

    public static void markMenuQuit(ServerPlayerEntity player) {
        if (!player.isRemoved() && player.networkHandler != null && DomainManager.isTrapped(player)) {
            MENU_QUITS.put(player.networkHandler, player.server.getTicks());
        }
    }

    /** A lost, late or unsupported hint is harmless: preserve the configured network-loss behavior. */
    public static boolean consumeMenuQuit(ServerPlayerEntity player) {
        Integer sent = MENU_QUITS.remove(player.networkHandler);
        if (sent == null) return false;
        int age = player.server.getTicks() - sent;
        return age >= 0 && age <= MENU_QUIT_TICKS;
    }

    public static boolean penalize(ModConfig config, Text reason, boolean stopping, boolean host) {
        return penalize(config, reason, stopping, host, false);
    }

    static boolean penalize(ModConfig config, Text reason, boolean stopping, boolean host, boolean menuQuit) {
        if (stopping || host || !config.logoutKills || config.disconnectMode != ModConfig.DisconnectMode.COMPETITIVE)
            return false;
        if (reason == null || !(reason.getContent() instanceof TranslatableTextContent key)) return false;
        return switch (key.getKey()) {
            case "multiplayer.status.quitting", "disconnect.quitting", "multiplayer.disconnect.quitting" -> true;
            // A normal remote menu quit usually arrives as the same close as a network loss.
            case "disconnect.endOfStream", "disconnect.disconnected" -> menuQuit || config.timeoutKills;
            // Fallback when vanilla receives no terminal reason. Do not penalize this without the hint.
            case "multiplayer.disconnect.generic" -> menuQuit;
            case "disconnect.timeout", "multiplayer.disconnect.timeout", "disconnect.genericReason" -> config.timeoutKills;
            default -> false; // shutdown, maintenance, administrator kick or unknown origin
        };
    }
}
