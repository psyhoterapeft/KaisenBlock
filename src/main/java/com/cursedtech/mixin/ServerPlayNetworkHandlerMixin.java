package com.cursedtech.mixin;

import com.cursedtech.domain.DomainManager;
import net.minecraft.network.DisconnectionInfo;
import net.minecraft.network.packet.c2s.play.HandSwingC2SPacket;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayNetworkHandler.class)
public abstract class ServerPlayNetworkHandlerMixin {
    @Shadow
    public ServerPlayerEntity player;

    /** Runs before the player is removed from the world, so the death is handled normally. */
    @Inject(method = "onDisconnected", at = @At("HEAD"))
    private void cursedtech$leaveDomain(DisconnectionInfo info, CallbackInfo ci) {
        DomainManager.onDisconnect(this.player, info.reason());
    }

    @Inject(method="onPlayerMove",at=@At("RETURN"))
    private void cursedtech$domainMovement(net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket packet,CallbackInfo ci){
        if(player.getServer()!=null&&player.getServer().isOnThread())DomainManager.enforcePlayerPosition(player);
    }
    @Inject(method="onVehicleMove",at=@At("RETURN"))
    private void cursedtech$domainVehicle(net.minecraft.network.packet.c2s.play.VehicleMoveC2SPacket packet,CallbackInfo ci){
        if(player.getServer()!=null&&player.getServer().isOnThread())DomainManager.enforcePlayerPosition(player);
    }

    /** TAIL: the method re-schedules itself on the main thread first. */
    @Inject(method = "onHandSwing", at = @At("TAIL"))
    private void cursedtech$hitBarrier(HandSwingC2SPacket packet, CallbackInfo ci) {
        DomainManager.onSwing(this.player);
    }
}
