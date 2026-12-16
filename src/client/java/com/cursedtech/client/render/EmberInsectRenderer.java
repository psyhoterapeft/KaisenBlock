package com.cursedtech.client.render;

import com.cursedtech.CursedTech;
import com.cursedtech.client.fx.FxLayers;
import com.cursedtech.entity.EmberInsectEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;

/** Keep the interceptable silhouette visible even on LOW or with decorative particles turned off. */
public final class EmberInsectRenderer extends EntityRenderer<EmberInsectEntity> {
    private static final Identifier ATLAS = CursedTech.id("textures/entity/jogo.png");

    public EmberInsectRenderer(EntityRendererFactory.Context context) { super(context); }

    @Override
    public void render(EmberInsectEntity insect, float yaw, float td, MatrixStack matrices,
                       VertexConsumerProvider buffers, int light) {
        if (!insect.isInvisible()) {
            var m = matrices.peek().getPositionMatrix();
            boolean detail = RenderQuality.current()!=RenderQuality.LOW && m.m32()>-32f && RenderBudget.detail()>.5f;
            JogoVolcanics.insect(buffers.getBuffer(FxLayers.SHADE),m,insect.getVelocity(),
                insect.age + td + insect.lane()*.52,detail);
        }
        super.render(insect, yaw, td, matrices, buffers, light);
    }

    @Override
    public Identifier getTexture(EmberInsectEntity entity) {
        return ATLAS; // Geometry is POSITION_COLOR only; no extra texture is loaded.
    }
}
