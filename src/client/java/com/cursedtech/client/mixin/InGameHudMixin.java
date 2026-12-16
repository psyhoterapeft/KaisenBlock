package com.cursedtech.client.mixin;

import com.cursedtech.client.ClientUtil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(InGameHud.class)
public abstract class InGameHudMixin {
    @ModifyArg(method="renderStatusBars",at=@At(value="INVOKE",target="Lnet/minecraft/util/math/MathHelper;ceil(F)I",ordinal=2),index=0)
    private float cursedtech$oneHealthRow(float original){return 1f;}

    @Inject(method="renderHealthBar",at=@At("HEAD"),cancellable=true)
    private void cursedtech$healthBar(DrawContext ctx,PlayerEntity player,int x,int y,int lines,int regen,
            float max,int last,int renderHealth,int absorption,boolean blinking,CallbackInfo ci){
        ci.cancel();
        com.cursedtech.client.HealthBar.draw(ctx,player,x,y,81);
    }
}
