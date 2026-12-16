package com.cursedtech.client.fx;

import com.cursedtech.client.ClientUtil;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.SkinTextures;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

/** Short-lived shadow of the current player's skin. Own models so drawing it never touches the
 * renderer, PlayerAnimator pose, equipment or visibility flags of a real player. */
final class ShadowEcho {
    private static PlayerEntityModel<AbstractClientPlayerEntity> wide, slim;

    private ShadowEcho() {}

    static void draw(VertexConsumerProvider buffers, Matrix4f matrix, Vec3d pos, int playerId,
                     float yaw, float progress, float alpha, Vec3d camera) {
        double distance2 = pos.squaredDistanceTo(camera);
        if (distance2 > 56*56 || distance2 < 1 || alpha < .02f) return;
        var client = MinecraftClient.getInstance();
        if (client.world == null || !(client.world.getEntityById(playerId) instanceof AbstractClientPlayerEntity player))
            return;
        SkinTextures skin = player.getSkinTextures();
        boolean narrow = skin.model() == SkinTextures.Model.SLIM;
        var model = narrow ? slim : wide;
        if (model == null) {
            var layer = narrow ? EntityModelLayers.PLAYER_SLIM : EntityModelLayers.PLAYER;
            model = new PlayerEntityModel<>(client.getEntityModelLoader().getModelPart(layer), narrow);
            if (narrow) slim = model;
            else wide = model;
        }

        // Peak reach at tick 8 of 16: the server checks the original target at that instant.
        float reach = Math.max(0, 1 - Math.abs(progress - .5f) * 4);
        reach = reach*reach*(3 - 2*reach);
        float rise = Math.min(1, Math.min(progress, 1 - progress) * 4);
        model.head.pitch = .17f - .24f*reach;
        model.body.yaw = .25f - .54f*reach;
        model.rightArm.pitch = -.58f - 1.10f*reach;
        model.rightArm.roll = .29f - .24f*reach;
        model.leftArm.pitch = -1.02f + .84f*reach;
        model.leftArm.roll = -.30f;
        model.rightLeg.pitch = .44f + .19f*reach;
        model.leftLeg.pitch = -.53f;
        model.hat.copyTransform(model.head);
        model.jacket.copyTransform(model.body);
        model.rightSleeve.copyTransform(model.rightArm);
        model.leftSleeve.copyTransform(model.leftArm);
        model.rightPants.copyTransform(model.rightLeg);
        model.leftPants.copyTransform(model.leftLeg);
        var pose = new MatrixStack();
        pose.multiplyPositionMatrix(matrix);
        pose.translate(pos.x, pos.y - .16 - .07*reach, pos.z);
        pose.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180 - yaw));
        pose.translate(0, 0, -.26f * reach);
        pose.scale(-1, -(.20f + .8f*rise), 1);
        pose.translate(0, -1.501, 0);
        model.render(pose, buffers.getBuffer(RenderLayer.getEntityTranslucent(skin.texture())),
            LightmapTextureManager.MAX_LIGHT_COORDINATE, OverlayTexture.DEFAULT_UV,
            ClientUtil.argb(ClientUtil.mix(0x432970, 0x946CDF, reach*.55f), .82f * alpha));
    }
}
