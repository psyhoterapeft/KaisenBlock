package com.cursedtech.client.render;

import com.cursedtech.CursedTech;
import com.cursedtech.entity.DivineDogEntity;
import net.minecraft.client.render.entity.EntityRendererFactory;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/** GeckoLib renderer: animated model + pulsing emissive layer. */
public class DivineDogRenderer extends GeoEntityRenderer<DivineDogEntity> {
    public DivineDogRenderer(EntityRendererFactory.Context ctx) {
        super(ctx, new DivineDogGeoModel());
        withScale(1.0f);
        addRenderLayer(new PulsingGlowLayer<>(this, 0.0f, 1.0f));
        this.shadowRadius = 0.7f;
    }

    @Override
    protected float getDeathMaxRotation(DivineDogEntity entity) {
        return 0f;
    }
}
