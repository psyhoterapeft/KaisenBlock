package com.cursedtech;

import com.cursedtech.ability.TechniqueEngine;
import com.cursedtech.ability.TenShadows;
import com.cursedtech.combat.CombatActions;
import com.cursedtech.net.OpenSelectPayload;
import com.cursedtech.registry.ModAttachments;
import com.cursedtech.state.PlayerState;
import com.cursedtech.state.PlayerStates;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.command.argument.EntityArgumentType;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

public final class ModCommands {
    private ModCommands() {}

    public static void init() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> dispatcher.register(
            CommandManager.literal("cursed")
                .then(TenShadows.command())
                .then(CommandManager.literal("select").executes(ctx -> {
                    ServerPlayerEntity p = ctx.getSource().getPlayerOrThrow();
                    ServerPlayNetworking.send(p, new OpenSelectPayload(false));
                    return 1;
                }))
                .then(CommandManager.literal("reset")
                    .requires(src -> src.hasPermissionLevel(2))
                    .executes(ctx -> reset(ctx.getSource().getPlayerOrThrow()))
                    .then(CommandManager.argument("player", EntityArgumentType.player())
                        .executes(ctx -> reset(EntityArgumentType.getPlayer(ctx, "player")))))
                .then(CommandManager.literal("refill")
                    .requires(src -> src.hasPermissionLevel(2))
                    .executes(ctx -> {
                        ServerPlayerEntity p = ctx.getSource().getPlayerOrThrow();
                        var def = PlayerStates.character(p);
                        if (def == null) {
                            ServerPlayNetworking.send(p, new OpenSelectPayload(true));
                            return 0;
                        }
                        PlayerState st = PlayerStates.get(p);
                        st.energy = def.maxEnergy();
                        java.util.Arrays.fill(st.cooldowns, 0);
                        TenShadows.clearCooldown(p);
                        PlayerStates.sync(p);
                        p.sendMessage(Text.translatable("msg.cursedtech.refill"), true);
                        return 1;
                    }))
        ));
    }

    private static int reset(ServerPlayerEntity p) {
        PlayerState st = PlayerStates.get(p);
        // Clear server windups and return any reservation while the old character
        // and epoch still exist. Otherwise scoped tasks skip their own cleanup.
        CombatActions.stopSimpleDomain(p.getServerWorld(), p, st);
        TenShadows.dismiss(p);
        TechniqueEngine.invalidate(p);
        p.removeAttached(ModAttachments.CHARACTER);
        st.reset(0);
        PlayerStates.sync(p);
        ServerPlayNetworking.send(p, new OpenSelectPayload(true));
        return 1;
    }
}
