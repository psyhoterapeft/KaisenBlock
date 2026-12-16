package com.cursedtech.client.mixin;

import com.cursedtech.client.ClientDomains;
import com.cursedtech.client.fx.FxManager;
import com.cursedtech.client.render.ShrineAtmosphereTint;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClientWorld.class)
public abstract class ShrineSkyMixin {
    @Inject(method = "getSkyColor", at = @At("RETURN"), cancellable = true)
    private void cursedtech$shrineSky(Vec3d position, float tickDelta, CallbackInfoReturnable<Vec3d> callback) {
        cursedtech$tint(tickDelta, callback);
    }

    @Inject(method = "getCloudsColor", at = @At("RETURN"), cancellable = true)
    private void cursedtech$shrineClouds(float tickDelta, CallbackInfoReturnable<Vec3d> callback) {
        cursedtech$tint(tickDelta, callback);
    }

    private void cursedtech$tint(float tickDelta, CallbackInfoReturnable<Vec3d> callback) {
        if (FxManager.hidesWorld()) return; // Local closed-domain backdrops keep their existing palettes.
        float presence = ClientDomains.shrineAtmosphere((ClientWorld) (Object) this, tickDelta);
        if (presence > 0f) callback.setReturnValue(ShrineAtmosphereTint.apply(callback.getReturnValue(), presence));
    }
}
