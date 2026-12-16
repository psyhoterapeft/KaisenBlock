package com.cursedtech.client.mixin;

import com.cursedtech.client.audio.ClientAudioEngine;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.client.sound.SoundSystem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Vanilla uses the scalar overload at start, then the instance overload for ticks and volume refresh. */
@Mixin(SoundSystem.class)
public abstract class DomainAmbienceMixin {
    @ModifyExpressionValue(method = "play(Lnet/minecraft/client/sound/SoundInstance;)V",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/sound/SoundSystem;getAdjustedVolume(FLnet/minecraft/sound/SoundCategory;)F"))
    private float cursedtech$startAmbient(float adjusted, SoundInstance sound) {
        return ClientAudioEngine.ambientVolume(adjusted, sound);
    }

    @ModifyReturnValue(method = "getAdjustedVolume(Lnet/minecraft/client/sound/SoundInstance;)F", at = @At("RETURN"))
    private float cursedtech$refreshAmbient(float adjusted, SoundInstance sound) {
        return ClientAudioEngine.ambientVolume(adjusted, sound);
    }
}
