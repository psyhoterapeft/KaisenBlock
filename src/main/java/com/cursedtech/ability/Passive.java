package com.cursedtech.ability;

import com.cursedtech.state.PlayerState;
import net.minecraft.server.network.ServerPlayerEntity;

@FunctionalInterface
public interface Passive {
    void tick(ServerPlayerEntity player, PlayerState state);
}
