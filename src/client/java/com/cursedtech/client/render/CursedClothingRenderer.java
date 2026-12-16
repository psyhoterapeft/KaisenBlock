package com.cursedtech.client.render;

import com.cursedtech.CursedTech;
import com.cursedtech.item.CursedClothingItem;
import com.cursedtech.registry.ModClothing;
import net.fabricmc.fabric.api.client.rendering.v1.ArmorRenderer;
import net.minecraft.client.model.*;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemConvertible;
import net.minecraft.item.ItemStack;

import java.util.HashMap;
import java.util.Map;

/** Clothing geometry is attached to vanilla biped joints, so it follows combat animations. */
public final class CursedClothingRenderer implements ArmorRenderer {
    private final Map<String, BipedEntityModel<LivingEntity>> models = new HashMap<>();

    public static void init() {
        ArmorRenderer.register(new CursedClothingRenderer(), ModClothing.ITEMS.toArray(ItemConvertible[]::new));
    }

    @Override
    public void render(MatrixStack matrices, VertexConsumerProvider consumers, ItemStack stack,
                       LivingEntity entity, EquipmentSlot slot, int light, BipedEntityModel<LivingEntity> context) {
        if (!(stack.getItem() instanceof CursedClothingItem clothing)) return;
        String outfit = clothing.outfit();
        BipedEntityModel<LivingEntity> model = models.computeIfAbsent(outfit + "/" + slot,
            key -> create(outfit, slot));
        context.copyBipedStateTo(model);
        model.setVisible(false);
        switch (slot) {
            case HEAD -> model.head.visible = true;
            case CHEST -> {
                model.body.visible = true;
                model.rightArm.visible = true;
                model.leftArm.visible = true;
            }
            case LEGS, FEET -> {
                model.rightLeg.visible = true;
                model.leftLeg.visible = true;
            }
            default -> { return; }
        }
        ArmorRenderer.renderPart(matrices, consumers, light, stack, model,
            CursedTech.id("textures/models/armor/" + outfit + "_clothing.png"));
    }

    private static ModelPartBuilder box(int uv, float x, float y, float z, float w, float h, float d) {
        return ModelPartBuilder.create().uv((uv % 3) * 40, (uv / 3) * 40).cuboid(x, y, z, w, h, d);
    }

    private static void detail(ModelPartData part, String name, int uv, float x, float y, float z,
                               float w, float h, float d) {
        part.addChild(name, box(uv, x, y, z, w, h, d), ModelTransform.NONE);
    }

    private static BipedEntityModel<LivingEntity> create(String outfit, EquipmentSlot slot) {
        ModelData data = BipedEntityModel.getModelData(Dilation.NONE, 0);
        ModelPartData root = data.getRoot();
        if (slot == EquipmentSlot.HEAD) {
            ModelPartData head = root.addChild("head", box(3, -4.25f, -5.7f, -4.35f, 8.5f, 3.2f, 8.7f), ModelTransform.NONE);
            detail(head, "fold", 2, -4.3f, -5.8f, -4.5f, 8.6f, .55f, .3f);
            detail(head, "knot", 3, 2.5f, -5.1f, 4.2f, 2.2f, 2, 1.4f);
        } else if (slot == EquipmentSlot.CHEST) {
            boolean sukuna = outfit.equals("sukuna"), yuji = outfit.equals("yuji"), toji = outfit.equals("toji");
            ModelPartData body = root.addChild("body", box(0, -4.3f, -.15f, -2.35f, 8.6f, 12.35f, 4.7f), ModelTransform.NONE);
            if (!toji) {
                if (yuji) {
                    detail(body, "hood_back", 1, -3.4f, -.8f, 1.5f, 6.8f, 4.5f, 2.4f);
                    detail(body, "hood_rim", 1, -4.45f, -.6f, -2.65f, 8.9f, 2.1f, 5.3f);
                    detail(body, "hood_front", 2, -2, 1.2f, -2.85f, 4, .65f, .35f);
                } else if (sukuna) {
                    detail(body, "scarf", 3, -4.65f, -1.2f, -2.8f, 9.3f, 2.7f, 5.6f);
                    detail(body, "scarf_fold", 1, -4.3f, .5f, -2.95f, 8.6f, 1.1f, .6f);
                    body.addChild("lapel", box(1, -.8f, 0, -.2f, 1.6f, 10.1f, .5f),
                        ModelTransform.of(3.2f, .8f, -2.45f, 0, 0, .62f));
                    detail(body, "obi", 1, -4.5f, 9.8f, -2.55f, 9, 2.5f, 5.1f);
                    for (int i=0;i<5;i++) detail(body, "obi_pattern"+i, 7, -3.8f+i*1.7f, 10.4f, -2.8f, .8f, .7f, .3f);
                } else {
                    int collar = outfit.equals("megumi") ? 1 : 0;
                    detail(body, "collar_back", collar, -4.1f, -1.75f, 1.55f, 8.2f, 2.9f, 1.1f);
                    detail(body, "collar_left", collar, -4.1f, -1.65f, -2.1f, 1.1f, 2.8f, 3.8f);
                    detail(body, "collar_right", collar, 3, -1.65f, -2.1f, 1.1f, 2.8f, 3.8f);
                    detail(body, "seam", 2, -.22f, 1, -2.6f, .44f, 10.3f, .3f);
                    for (int i=0;i<3;i++) detail(body, "button"+i, 7, .8f, 2.3f+2.6f*i, -2.72f, .65f, .65f, .35f);
                }
            }
            for (boolean right : new boolean[]{true,false}) {
                float x = right ? -3 : -1;
                float armWidth = sukuna ? 5.8f : 4.5f;
                float start = x - (armWidth-4)/2;
                float length = toji ? 4.4f : 11.4f;
                String name = right ? "right_arm" : "left_arm";
                ModelPartData arm = root.addChild(name, box(0, start, -2.2f, -armWidth/2, armWidth, length, armWidth),
                    ModelTransform.pivot(right ? -5 : 5, 2, 0));
                detail(arm, "cuff", sukuna ? 1 : toji ? 2 : outfit.equals("yuji") ? 1 : 3,
                    start-.08f, length-3.1f, -armWidth/2-.08f, armWidth+.16f, 1.05f, armWidth+.16f);
            }
        } else {
            for (boolean right : new boolean[]{true,false}) {
                String name = right ? "right_leg" : "left_leg";
                float width = outfit.equals("sukuna") ? 5.0f : outfit.equals("toji") ? 4.7f : 4.3f;
                ModelPartData leg;
                if (slot == EquipmentSlot.LEGS) {
                    leg = root.addChild(name, box(4, -width/2, -.2f, -width/2, width, outfit.equals("sukuna") ? 10.2f : 9.7f, width),
                        ModelTransform.pivot(right ? -1.9f : 1.9f, 12, 0));
                    detail(leg, "seam", 2, right ? -width/2-.07f : width/2-.07f, .5f, -.18f, .14f, 8.6f, .36f);
                    if (outfit.equals("toji")) detail(leg, "fold", 2, -.8f, 7.5f, -width/2-.1f, 1.6f, .5f, .2f);
                } else {
                    leg = root.addChild(name, box(5, -2.2f, 8.1f, -2.8f, 4.4f, 4.1f, 5.1f),
                        ModelTransform.pivot(right ? -1.9f : 1.9f, 12, 0));
                    detail(leg, "sole", 6, -2.3f, 11.3f, -3.05f, 4.6f, 1.05f, 5.5f);
                    detail(leg, "rim", 1, -2.25f, 8.1f, -2.9f, 4.5f, .65f, 5.3f);
                    for (int i=0;i<2;i++) detail(leg, "strap"+i, 2, -1.3f, 9.05f+i*.85f, -2.95f, 2.6f, .32f, .22f);
                }
            }
        }
        return new BipedEntityModel<>(TexturedModelData.of(data, 128, 128).createModel());
    }
}
