package com.cursedtech.client.render;

import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.MathHelper;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

/** Emissive layer (texture_glowmask.png) whose brightness pulses like the old eye layers. */
public class PulsingGlowLayer<T extends Entity & GeoAnimatable> extends AutoGlowingGeoLayer<T> {
    private final float speed;
    private final float min;

    public PulsingGlowLayer(GeoRenderer<T> renderer, float speed, float min) {
        super(renderer);
        this.speed = speed;
        this.min = min;
    }

    @Override
    public void render(MatrixStack poseStack, T animatable, BakedGeoModel bakedModel, @Nullable RenderLayer renderType,
                       VertexConsumerProvider bufferSource, @Nullable VertexConsumer buffer, float partialTick, int packedLight, int packedOverlay) {
        if (animatable.isInvisible()) return;
        RenderLayer glow = getRenderType(animatable);
        if (glow == null) return;
        float pulse = min + (1f - min) * (0.5f + 0.5f * MathHelper.sin((animatable.age + partialTick) * speed));
        int k = MathHelper.clamp((int) (255 * pulse), 0, 255);
        int argb = 0xFF000000 | (k << 16) | (k << 8) | k;
        getRenderer().reRender(bakedModel, poseStack, bufferSource, animatable, glow, bufferSource.getBuffer(glow), partialTick,
            LightmapTextureManager.MAX_LIGHT_COORDINATE, packedOverlay, argb);
    }
}
