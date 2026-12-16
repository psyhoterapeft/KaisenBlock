package com.cursedtech.client.render;

import com.cursedtech.CursedTech;
import com.cursedtech.entity.JogoEntity;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.util.math.MathHelper;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/** Native GeckoLib renderer for the supplied character model. */
public class JogoRenderer extends GeoEntityRenderer<JogoEntity> {
    public JogoRenderer(EntityRendererFactory.Context ctx) {
        super(ctx, new JogoModel());
        // 29.775 model pixels * 1.61 / 16 ≈ 3 blocks: visual fit only, not the hitbox.
        withScale(1.61f);
        this.shadowRadius = 0.9f;
        addRenderLayer(new CraterLayer());
    }

    /** Capture the animated head without changing vertex buffers in the middle of GeckoLib's bone pass. */
    private final class CraterLayer extends GeoRenderLayer<JogoEntity> {
        private final Matrix4f head = new Matrix4f(), relative = new Matrix4f();
        private final Vector3f anchor = new Vector3f();
        private int captured = -1;

        CraterLayer() { super(JogoRenderer.this); }

        @Override
        public void preRender(MatrixStack stack, JogoEntity entity, BakedGeoModel model, RenderLayer type,
                              VertexConsumerProvider buffers, VertexConsumer buffer, float td, int light, int overlay) {
            captured = -1;
        }

        @Override
        public void renderForBone(MatrixStack stack, JogoEntity entity, GeoBone bone, RenderLayer type,
                                  VertexConsumerProvider buffers, VertexConsumer buffer, float td, int light, int overlay) {
            if ("head".equals(bone.getName()) && buffer != null && !bone.isHidden()) {
                head.set(stack.peek().getPositionMatrix());
                captured = entity.getId();
            }
        }

        @Override
        public void render(MatrixStack stack, JogoEntity entity, BakedGeoModel model, RenderLayer type,
                           VertexConsumerProvider buffers, VertexConsumer buffer, float td, int light, int overlay) {
            if (captured != entity.getId() || buffer == null || entity.isInvisible() || entity.isDead() || !head.isFinite()) return;
            captured = -1;
            var action = entity.getAnimatableInstanceCache().getManagerForId(entity.getId())
                .getAnimationControllers().get("action");
            boolean triggered = action != null && action.isPlayingTriggeredAnimation();
            float heat = .32f + (entity.phase()-1)*.19f + (triggered ? .30f : 0f);
            // Idle still burns locally; don't start a world post pass just because Jogo is visible.
            if (triggered) {
                var vent = JogoVolcanics.VENT;
                // Keep the authored rotations, bob and scale, remove renderer-space translation.
                relative.set(entityRenderTranslations).invert().mul(head)
                    .transformPosition((float)vent.x, (float)vent.y, (float)vent.z, anchor);
                if (anchor.isFinite())
                    WorldLightRenderer.submitCrater(entity.getLerpedPos(td).add(anchor.x, anchor.y, anchor.z), heat);
            }
            float detail = RenderQuality.current() == RenderQuality.LOW ? 0f
                : JogoVolcanics.plumeDetail(head, RenderQuality.particles()*RenderBudget.detail());
            JogoCraterBatch.emit(buffers, head, entity.age + td, heat, detail, triggered);
        }
    }

    private static final class JogoModel extends DefaultedEntityGeoModel<JogoEntity> {
        JogoModel() {
            super(CursedTech.id("jogo")); // The automatic head tracker would replace the author's rotations.
        }

        @Override
        public void setCustomAnimations(JogoEntity entity, long instanceId, AnimationState<JogoEntity> state) {
            var action = entity.getAnimatableInstanceCache().getManagerForId(instanceId)
                .getAnimationControllers().get("action");
            if (entity.isDead() || (action != null && action.isPlayingTriggeredAnimation())) return;
            var head = getAnimationProcessor().getBone("head");
            var looking = state.getData(DataTickets.ENTITY_MODEL_DATA);
            if (head == null || looking == null) return;
            // Each supplied idle/walk pose keys the head every frame: add a bounded look without erasing it.
            head.setRotX(head.getRotX() + MathHelper.clamp(looking.headPitch(), -24f, 24f) * MathHelper.RADIANS_PER_DEGREE);
            head.setRotY(head.getRotY() + MathHelper.clamp(looking.netHeadYaw(), -38f, 38f) * MathHelper.RADIANS_PER_DEGREE);
        }
    }

    @Override
    protected float getDeathMaxRotation(JogoEntity entity) {
        return 0f;
    }
}
