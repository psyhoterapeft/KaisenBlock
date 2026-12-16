package com.cursedtech.client.mixin;

import com.cursedtech.client.ClientDomains;
import com.cursedtech.client.fx.FxManager;
import com.cursedtech.client.render.ShrineAtmosphereTint;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.block.enums.CameraSubmersionType;
import net.minecraft.client.render.BackgroundRenderer;
import net.minecraft.client.render.Camera;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BackgroundRenderer.class)
public abstract class ShrineFogMixin {
    @Shadow private static float red;
    @Shadow private static float green;
    @Shadow private static float blue;

    @Inject(method = "render", at = @At("TAIL"))
    private static void cursedtech$shrineFog(Camera camera, float tickDelta, ClientWorld world,
                                             int viewDistance, float skyDarkness, CallbackInfo callback) {
        if (FxManager.hidesWorld() || camera.getSubmersionType() != CameraSubmersionType.NONE) return;
        float presence = ClientDomains.shrineAtmosphere(world, tickDelta);
        if (presence <= 0f || (camera.getFocusedEntity() instanceof LivingEntity entity
            && (entity.hasStatusEffect(StatusEffects.BLINDNESS) || entity.hasStatusEffect(StatusEffects.DARKNESS)))) return;
        Vec3d tinted = ShrineAtmosphereTint.apply(new Vec3d(red, green, blue), presence * .74f);
        red = (float) tinted.x;
        green = (float) tinted.y;
        blue = (float) tinted.z;
        RenderSystem.clearColor(red, green, blue, 0f);
    }
}
