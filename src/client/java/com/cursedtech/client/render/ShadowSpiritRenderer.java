package com.cursedtech.client.render;

import com.cursedtech.CursedTech;
import com.cursedtech.entity.ShadowSpiritEntity;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.constant.dataticket.DataTicket;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

import java.util.Map;

/** One entity type, independent skeletons. No model rebuild when two kinds alternate in a frame. */
public final class ShadowSpiritRenderer extends GeoEntityRenderer<ShadowSpiritEntity> {
    private final Map<String, GeoModel<ShadowSpiritEntity>> forms = Map.of(
        "toad", model,
        "rabbit_escape", new DefaultedEntityGeoModel<>(CursedTech.id("rabbit_escape")),
        "max_elephant", new DefaultedEntityGeoModel<>(CursedTech.id("max_elephant")),
        "great_serpent", new DefaultedEntityGeoModel<>(CursedTech.id("great_serpent")),
        "round_deer", new DefaultedEntityGeoModel<>(CursedTech.id("round_deer")),
        "piercing_ox", new DefaultedEntityGeoModel<>(CursedTech.id("piercing_ox")),
        "mahoraga", new WheelModel());

    public ShadowSpiritRenderer(EntityRendererFactory.Context context) {
        super(context, new DefaultedEntityGeoModel<>(CursedTech.id("toad")));
        shadowRadius = .45f;
    }

    @Override
    public GeoModel<ShadowSpiritEntity> getGeoModel() {
        return animatable == null ? model : forms.getOrDefault(animatable.variantName(), model);
    }

    @Override
    public Identifier getTexture(ShadowSpiritEntity spirit) {
        return forms.getOrDefault(spirit.variantName(), model).getTextureResource(spirit, this);
    }

    @Override
    public void renderCubesOfBone(MatrixStack stack, GeoBone bone, VertexConsumer vertices,
                                  int light, int overlay, int colour) {
        // Local full-bright eye/highlight geometry. Do not redraw a whole herd for a glow pass.
        int local = bone.getName().startsWith("lit_") ? LightmapTextureManager.MAX_LIGHT_COORDINATE : light;
        super.renderCubesOfBone(stack, bone, vertices, local, overlay, colour);
    }

    @Override
    protected void applyRotations(ShadowSpiritEntity spirit, MatrixStack matrices, float age, float bodyYaw,
                                  float tickDelta, float nativeScale) {
        // Vanilla's stationary body controller can trail by 75 degrees although the server's
        // attack yaw is already synchronized. Keep its walk/idle rotation for other poses.
        String kind = spirit.variantName();
        if (kind.equals("max_elephant") || kind.equals("piercing_ox") || alignedAttack(spirit, kind))
            bodyYaw = MathHelper.lerpAngleDegrees(tickDelta, spirit.prevYaw, spirit.getYaw());
        super.applyRotations(spirit, matrices, age, bodyYaw, tickDelta, nativeScale);
    }

    private boolean alignedAttack(ShadowSpiritEntity spirit, String kind) {
        if (!kind.equals("toad") && !kind.equals("great_serpent") && !kind.equals("mahoraga")) return false;
        var controller = spirit.getAnimatableInstanceCache().getManagerForId(getInstanceId(spirit))
            .getAnimationControllers().get("action");
        if (controller == null || !controller.isPlayingTriggeredAnimation()) return false;
        return controller.getTriggeredAnimation().getAnimationStages().getFirst().animationName().endsWith(".attack");
    }

    @Override
    protected float getDeathMaxRotation(ShadowSpiritEntity entity) {
        return 0f;
    }

    private static final class WheelModel extends DefaultedEntityGeoModel<ShadowSpiritEntity> {
        private static final DataTicket<ShadowDial> DIAL =
            new DataTicket<>("cursedtech:shadow_dial", ShadowDial.class);
        private static final String[] RUNES = {
            "lit_rune_0", "lit_rune_1", "lit_rune_2", "lit_rune_3",
            "lit_rune_4", "lit_rune_5", "lit_rune_6", "lit_rune_7"
        };

        WheelModel() { super(CursedTech.id("mahoraga")); }

        @Override
        public void setCustomAnimations(ShadowSpiritEntity spirit, long id, AnimationState<ShadowSpiritEntity> state) {
            // Lifetime follows this particular entity, not a global ID map or the shared model.
            var manager = spirit.getAnimatableInstanceCache().getManagerForId(id);
            ShadowDial dial = manager.getData(DIAL);
            if (dial == null) {
                dial = new ShadowDial();
                manager.setData(DIAL, dial);
            }
            float degrees = dial.angle(spirit.wheelStep(), spirit.age + state.getPartialTick());
            GeoBone wheel = getAnimationProcessor().getBone("wheel");
            if (wheel != null) wheel.setRotZ(degrees * MathHelper.RADIANS_PER_DEGREE);
            for (int i = 0; i < RUNES.length; i++) {
                GeoBone rune = getAnimationProcessor().getBone(RUNES[i]);
                if (rune != null) rune.setHidden(!dial.lit(i));
            }
            GeoBone seal = getAnimationProcessor().getBone("lit_cycle");
            if (seal != null) seal.setHidden(!dial.secondLap());
        }
    }
}
