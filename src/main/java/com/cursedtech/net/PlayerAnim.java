package com.cursedtech.net;

import net.minecraft.server.network.ServerPlayerEntity;

/** Sends a body animation (PlayerAnimator) to the player and everyone who can see them. */
public final class PlayerAnim {
    private PlayerAnim() {}

    public static void play(ServerPlayerEntity player, String anim) {
        AnimationEngine.play(player, anim, 10);
    }
}
