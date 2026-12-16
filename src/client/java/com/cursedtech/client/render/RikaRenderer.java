package com.cursedtech.client.render;

import com.cursedtech.CursedTech;
import com.cursedtech.entity.RikaEntity;
import net.minecraft.client.render.entity.EntityRendererFactory;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

public final class RikaRenderer extends GeoEntityRenderer<RikaEntity> {
    public RikaRenderer(EntityRendererFactory.Context context) {
        super(context, new DefaultedEntityGeoModel<>(CursedTech.id("rika"), false));
        addRenderLayer(new PulsingGlowLayer<>(this, 0.32f, 0.72f));
        shadowRadius = 0.95f;
    }

    @Override
    protected float getDeathMaxRotation(RikaEntity entity) {
        return 0f;
    }
}
