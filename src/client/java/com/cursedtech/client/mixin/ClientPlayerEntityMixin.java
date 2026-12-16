package com.cursedtech.client.mixin;

import com.cursedtech.client.ClientDomains;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Predicts the domain barrier on the client so the wall feels solid instead of rubber-banding. */
@Mixin(ClientPlayerEntity.class)
public abstract class ClientPlayerEntityMixin {
    @ModifyVariable(method = "move", at = @At("HEAD"), argsOnly = true)
    private Vec3d cursedtech$domainWall(Vec3d movement) {
        return ClientDomains.constrain((ClientPlayerEntity) (Object) this, movement);
    }
}
