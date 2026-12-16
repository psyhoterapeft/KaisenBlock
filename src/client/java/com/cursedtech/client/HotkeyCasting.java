package com.cursedtech.client;

import com.cursedtech.ability.MaximumOutputInputRules;
import com.cursedtech.net.TechniqueHoldPayload;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.text.Text;

/** Direct casting without opening a screen; the server still owns charge time and validity. */
public final class HotkeyCasting {
    private static final HotkeyEdges EDGES = new HotkeyEdges();
    private static int active = -1;
    private static long requestId;
    private static boolean activeMaximumOutput;
    private static Object lastPlayer, lastWorld;
    private static String lastCharacter = "";
    private HotkeyCasting() {}

    public static void tick(MinecraftClient client) {
        int down = 0, pressed = 0;
        KeyBinding[] keys = CursedTechClient.ABILITY_KEYS;
        for (int i = 0; i < keys.length; i++) {
            if (keys[i].isPressed()) down |= 1 << i;
            while (keys[i].wasPressed()) pressed |= 1 << i;
        }
        boolean changed = lastPlayer != client.player || lastWorld != client.world
            || !lastCharacter.equals(ClientState.character);
        lastPlayer = client.player;
        lastWorld = client.world;
        lastCharacter = ClientState.character;
        var def = ClientState.def();
        boolean enabled = CastControlMode.current() == CastControlMode.HOTKEYS
            && client.player != null && client.world != null && client.player.isAlive()
            && !client.player.isSpectator() && client.currentScreen == null
            && client.isWindowFocused() && def != null && !changed;
        int fresh = EDGES.poll(enabled, down, pressed);
        if (!enabled) {
            finish(TechniqueHoldPayload.CANCEL);
            return;
        }
        if (active >= 0 && (down & (1 << active)) == 0) finish(TechniqueHoldPayload.RELEASE);
        // Resolve simultaneous presses deterministically: one new cast intent per tick.
        if (fresh == 0) return;
        int slot = Integer.numberOfTrailingZeros(fresh);
        if (slot >= def.abilities().size()) return;
        finish(TechniqueHoldPayload.CANCEL);

        var ability = def.abilities().get(slot);
        MaximumOutputInputRules.Mode mode = MaximumOutputInputRules.resolve(
            CursedTechClient.MAXIMUM_OUTPUT.isPressed(),
            ability.maximumOutputSpec() != null,
            ability.chargeSpec() != null
        );
        switch (mode) {
            case INSTANT -> TechniqueRequests.cast(slot);
            case CHARGED -> startHold(slot, false, (down & (1 << slot)) != 0);
            case MAXIMUM_OUTPUT -> startHold(slot, true, (down & (1 << slot)) != 0);
            case UNAVAILABLE -> client.player.sendMessage(
                Text.translatable("msg.cursedtech.maximum_output_unavailable"), true);
        }
    }

    private static void startHold(int slot, boolean maximumOutput, boolean keyDown) {
        if (!keyDown) return;
        long id = TechniqueRequests.start(slot, maximumOutput);
        if (id > 0) {
            active = slot;
            requestId = id;
            activeMaximumOutput = maximumOutput;
        }
    }

    private static void finish(int action) {
        if (active >= 0) TechniqueRequests.finish(action, active, requestId, activeMaximumOutput);
        active = -1;
        requestId = 0;
        activeMaximumOutput = false;
    }
    public static void cancel() {
        finish(TechniqueHoldPayload.CANCEL);
        EDGES.reset();
    }
    public static void reset() {
        active = -1;
        requestId = 0;
        activeMaximumOutput = false;
        lastPlayer = lastWorld = null;
        lastCharacter = "";
        EDGES.reset();
    }
}
