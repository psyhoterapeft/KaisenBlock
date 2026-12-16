package com.cursedtech.state;

import java.util.Arrays;

public class PlayerState {
    public float energy;
    public final com.cursedtech.combat.PvpBalance.DamageWindow pvpDamage=new com.cursedtech.combat.PvpBalance.DamageWindow();
    public boolean energyInitialized;
    public final com.cursedtech.combat.EnergyRhythm energyRhythm=new com.cursedtech.combat.EnergyRhythm();
    public com.cursedtech.combat.TechniqueComboRules.Window techniqueCombo;
    public final com.cursedtech.ability.FurnaceRules.Window furnace = new com.cursedtech.ability.FurnaceRules.Window();
    public final int[] cooldowns = new int[8];
    public int lock;
    public int castRecovery;
    public long castEpoch;
    public long shadowChoiceAfter;
    boolean wasSpectator;
    public int dodgeWindow, dodgeCooldown, parryWindow, parryCooldown;
    public int simpleDomainTicks, simpleDomainCooldown;
    public int simpleDomainRippleCooldown;
    public int guardTicks, guardCooldown;
    public int blackFocus, blackFocusTicks;
    public net.minecraft.util.math.Vec3d simpleDomainCenter;
    public void clearDefense() {
        dodgeWindow = parryWindow = guardTicks = 0;
        clearSimpleDomain();
    }
    public void clearSimpleDomain() {
        simpleDomainTicks = simpleDomainRippleCooldown = 0;
        simpleDomainCenter = null;
    }
    public int passiveTimer;
    int syncTimer;
    com.cursedtech.net.SyncPayload lastSent;
    /** Ticks until the player may switch character again. Not cleared by reset(). */
    public int switchCooldown;

    public void invalidateCast() { techniqueCombo=null; furnace.clear(); castEpoch++; castRecovery = 0; blackFocus=blackFocusTicks=0; clearDefense(); }

    public void reset(float energy) {
        invalidateCast();
        this.energy = energy;
        energyInitialized=true;energyRhythm.reset(energy);
        Arrays.fill(cooldowns, 0);
        lock = 0;
    }
}
