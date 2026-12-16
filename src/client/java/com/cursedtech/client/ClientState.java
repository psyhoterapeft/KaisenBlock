package com.cursedtech.client;

import com.cursedtech.ability.CharacterDef;
import com.cursedtech.ability.Characters;
import com.cursedtech.net.SyncPayload;

public final class ClientState {
    public static String character = "";
    public static float energy;
    public static float displayEnergy;
    public static int maxEnergy = 100;
    public static int lock;
    public static int[] cooldowns = new int[0];
    /** 0 = none, 1 = open select screen, 2 = open forced select screen. */
    public static int pendingSelect;

    private ClientState() {}

    /** Display only. Casting and cost checks still run on the server. */
    public static void tick() {
        if (lock > 0) lock--;
        for (int i=0; i<cooldowns.length; i++) if (cooldowns[i]>0) cooldowns[i]--;
    }

    public static CharacterDef def() {
        return character.isEmpty() ? null : Characters.get(character);
    }

    public static void apply(SyncPayload p) {
        if (!p.character().equals(character)) displayEnergy = p.energy();
        character = p.character();
        energy = p.energy();
        maxEnergy = Math.max(1, p.maxEnergy());
        lock = p.lock();
        cooldowns = p.cooldowns();
    }

    public static int cooldown(int i) {
        return i < cooldowns.length ? cooldowns[i] : 0;
    }

    public static void reset() {
        character = "";
        energy = 0;
        displayEnergy = 0;
        lock = 0;
        cooldowns = new int[0];
        pendingSelect = 0;
    }
}
