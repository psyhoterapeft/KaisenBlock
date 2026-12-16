package com.cursedtech.client.render;

import com.cursedtech.CursedTech;
import com.cursedtech.entity.NueEntity;
import net.minecraft.client.render.entity.EntityRendererFactory;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/** GeckoLib renderer: animated model + pulsing emissive layer. */
public class NueRenderer extends GeoEntityRenderer<NueEntity> {
    public NueRenderer(EntityRendererFactory.Context ctx) {
        super(ctx, new DefaultedEntityGeoModel<>(CursedTech.id("nue"), true));
        withScale(1.25f);
        addRenderLayer(new PulsingGlowLayer<>(this, 0.45f, 0.75f));
        this.shadowRadius = 1.0f;
    }

    @Override
    protected float getDeathMaxRotation(NueEntity entity) {
        return 0f;
    }
}
