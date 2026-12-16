package com.cursedtech.client.render;

import com.cursedtech.CursedTech;
import com.cursedtech.entity.DivineDogEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;

/** One geometry for all dogs; texture by kind, Totality swaps the ruff for a big mane. */
public class DivineDogGeoModel extends DefaultedEntityGeoModel<DivineDogEntity> {
    private static final Identifier[] TEXTURES = {
        CursedTech.id("textures/entity/divine_dog_white.png"),
        CursedTech.id("textures/entity/divine_dog_black.png"),
        CursedTech.id("textures/entity/divine_dog_totality.png")
    };

    public DivineDogGeoModel() {
        super(CursedTech.id("divine_dog"), true);
    }

    @Override
    public Identifier getTextureResource(DivineDogEntity dog) {
        return TEXTURES[MathHelper.clamp(dog.getKind(), 0, TEXTURES.length - 1)];
    }

    @Override
    public void setCustomAnimations(DivineDogEntity dog, long instanceId, AnimationState<DivineDogEntity> state) {
        super.setCustomAnimations(dog, instanceId, state);
        boolean totality = dog.getKind() == DivineDogEntity.TOTALITY;
        getBone("mane").ifPresent(b -> b.setHidden(!totality));
        getBone("ruff").ifPresent(b -> b.setHidden(totality));
    }
}
