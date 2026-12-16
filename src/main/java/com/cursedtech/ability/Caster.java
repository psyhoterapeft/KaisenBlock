package com.cursedtech.ability;

import com.cursedtech.state.PlayerState;
import net.minecraft.server.network.ServerPlayerEntity;

@FunctionalInterface
public interface Caster {
    /** @return true if the technique was used (energy and cooldown are then consumed). */
    boolean cast(ServerPlayerEntity player, PlayerState state);
}
