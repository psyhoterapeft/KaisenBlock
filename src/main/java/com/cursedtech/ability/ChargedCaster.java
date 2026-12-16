package com.cursedtech.ability;

import com.cursedtech.state.PlayerState;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;

/** Server-side hooks for a technique that charges while its radial-menu sector is held. */
public interface ChargedCaster {
    default boolean canStart(ServerPlayerEntity player, ServerWorld world, PlayerState state) { return true; }
    default boolean canMaintain(ServerPlayerEntity player, ServerWorld world, PlayerState state) { return true; }
    default void start(ServerPlayerEntity player, ServerWorld world, PlayerState state) {}
    default void tick(ServerPlayerEntity player, ServerWorld world, PlayerState state, int chargeTicks) {}
    boolean cast(ServerPlayerEntity player, ServerWorld world, PlayerState state, int chargeTicks);
    default void cancel(ServerPlayerEntity player, ServerWorld world, PlayerState state, int chargeTicks) {}
}
