package com.cursedtech.mixin;

import com.cursedtech.domain.DomainManager;
import net.minecraft.network.packet.s2c.play.PositionFlag;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import java.util.Set;

@Mixin(ServerPlayerEntity.class)
public abstract class ServerPlayerEntityMixin {
    private boolean cursedtech$allowed(ServerWorld world,double x,double y,double z){
        ServerPlayerEntity self=(ServerPlayerEntity)(Object)this;
        return !self.isAlive()||DomainManager.allowTeleport(self,world,new Vec3d(x,y,z));
    }
    @Inject(method="teleport(Lnet/minecraft/server/world/ServerWorld;DDDLjava/util/Set;FF)Z",at=@At("HEAD"),cancellable=true)
    private void cursedtech$blockCommandTeleport(ServerWorld world,double x,double y,double z,Set<PositionFlag> flags,float yaw,float pitch,CallbackInfoReturnable<Boolean> ci){
        if(!cursedtech$allowed(world,x,y,z))ci.setReturnValue(false);
    }
    @Inject(method="teleport(Lnet/minecraft/server/world/ServerWorld;DDDFF)V",at=@At("HEAD"),cancellable=true)
    private void cursedtech$blockDirectTeleport(ServerWorld world,double x,double y,double z,float yaw,float pitch,CallbackInfo ci){
        if(!cursedtech$allowed(world,x,y,z))ci.cancel();
    }
    @Inject(method="requestTeleport(DDD)V",at=@At("HEAD"),cancellable=true)
    private void cursedtech$blockRequestedTeleport(double x,double y,double z,CallbackInfo ci){
        ServerPlayerEntity self=(ServerPlayerEntity)(Object)this;
        if(!cursedtech$allowed(self.getServerWorld(),x,y,z))ci.cancel();
    }
}
