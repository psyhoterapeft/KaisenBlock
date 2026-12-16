package com.cursedtech.client.render;

import com.cursedtech.CursedTech;
import com.cursedtech.entity.CursedSpiritEntity;
import net.minecraft.client.render.entity.EntityRendererFactory;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/** GeckoLib renderer: animated model + pulsing emissive layer. */
public class SpiritRenderer extends GeoEntityRenderer<CursedSpiritEntity> {
    public SpiritRenderer(EntityRendererFactory.Context ctx) {
        super(ctx, new DefaultedEntityGeoModel<>(CursedTech.id("cursed_spirit"), true));
        withScale(1.34f);
        addRenderLayer(new PulsingGlowLayer<>(this, 0.3f, 0.6f));
        this.shadowRadius = 0.55f;
    }

    @Override
    protected float getDeathMaxRotation(CursedSpiritEntity entity) {
        return 0f;
    }
}
