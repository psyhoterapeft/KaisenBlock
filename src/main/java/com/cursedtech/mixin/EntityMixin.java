package com.cursedtech.mixin;

import com.cursedtech.domain.DomainManager;
import net.minecraft.block.Portal;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Entities locked inside a domain cannot use portals. */
@Mixin(Entity.class)
public abstract class EntityMixin {
    @Inject(method = "canUsePortals", at = @At("HEAD"), cancellable = true)
    private void cursedtech$barrierBlocksPortals(boolean allowVehicles, CallbackInfoReturnable<Boolean> cir) {
        Entity self = (Entity) (Object) this;
        if (!self.getWorld().isClient && DomainManager.isTrapped(self)) cir.setReturnValue(false);
    }

    @Inject(method = "tryUsePortal", at = @At("HEAD"), cancellable = true)
    private void cursedtech$barrierBlocksPortalUse(Portal portal, BlockPos pos, CallbackInfo ci) {
        Entity self = (Entity) (Object) this;
        if (!self.getWorld().isClient && DomainManager.isTrapped(self)) ci.cancel();
    }
}
