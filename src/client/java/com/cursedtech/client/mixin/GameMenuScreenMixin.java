package com.cursedtech.client.mixin;

import com.cursedtech.net.MenuQuitPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.GameMenuScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameMenuScreen.class)
public abstract class GameMenuScreenMixin {
    // Vanilla keeps the menu reason on the client. Send just before close, never for a kick,
    // a lost socket, an integrated host or a server that did not advertise this channel.
    @Inject(method = "disconnect", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/world/ClientWorld;disconnect()V"))
    private void cursedtech$announceMenuQuit(CallbackInfo ci) {
        MinecraftClient client = MinecraftClient.getInstance();
        var handler = client.getNetworkHandler();
        if (!client.isInSingleplayer() && handler != null && handler.getConnection().isOpen()
                && ClientPlayNetworking.canSend(MenuQuitPayload.ID)) {
            ClientPlayNetworking.send(MenuQuitPayload.INSTANCE);
        }
    }
}
