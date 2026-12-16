package com.cursedtech.client.mixin;

import com.cursedtech.client.fx.FxManager;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.render.block.BlockRenderManager;
import net.minecraft.client.render.block.entity.BlockEntityRenderDispatcher;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.BlockRenderView;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(WorldRenderer.class)
public abstract class WorldRendererMixin {
    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/RenderSystem;clear(IZ)V"))
    private void cursedtech$blackBackdrop(CallbackInfo ci) {
        if (FxManager.hidesWorld()) RenderSystem.clearColor(0f, 0f, 0f, 1f);
    }

    @Inject(method = "renderSky", at = @At("HEAD"), cancellable = true)
    private void cursedtech$hideSky(Matrix4f position, Matrix4f projection, float tickDelta,
                                    Camera camera, boolean thickFog, Runnable fogSetup, CallbackInfo ci) {
        if (!FxManager.hidesWorld()) return;
        fogSetup.run();
        ci.cancel();
    }

    @Inject(method = {"renderLayer", "renderClouds", "renderWeather", "renderWorldBorder", "drawBlockOutline"},
        at = @At("HEAD"), cancellable = true)
    private void cursedtech$hideScenery(CallbackInfo ci) {
        if (FxManager.hidesWorld()) ci.cancel();
    }

    @WrapWithCondition(method = "render", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/render/block/entity/BlockEntityRenderDispatcher;render(Lnet/minecraft/block/entity/BlockEntity;FLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;)V"))
    private boolean cursedtech$showBlockEntity(BlockEntityRenderDispatcher dispatcher, BlockEntity entity,
                                               float tickDelta, MatrixStack matrices, VertexConsumerProvider vertices) {
        return !FxManager.hidesWorld();
    }

    @WrapWithCondition(method = "render", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/render/block/BlockRenderManager;renderDamage(Lnet/minecraft/block/BlockState;Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/world/BlockRenderView;Lnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumer;)V"))
    private boolean cursedtech$showBreakingBlock(BlockRenderManager renderer, BlockState block, BlockPos pos,
                                                 BlockRenderView world, MatrixStack matrices, VertexConsumer vertices) {
        return !FxManager.hidesWorld();
    }
}
