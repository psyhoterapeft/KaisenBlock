package com.cursedtech.registry;

import com.cursedtech.CursedTech;
import com.cursedtech.entity.CursedSpiritEntity;
import com.cursedtech.entity.DivineDogEntity;
import com.cursedtech.entity.JogoEntity;
import com.cursedtech.entity.EmberInsectEntity;
import com.cursedtech.entity.NueEntity;
import com.cursedtech.entity.RikaEntity;
import com.cursedtech.entity.ShadowSpiritEntity;
import com.cursedtech.entity.TechniqueProjectileEntity;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;

public final class ModEntities {
    public static final EntityType<TechniqueProjectileEntity> TECHNIQUE = Registry.register(Registries.ENTITY_TYPE,
        CursedTech.id("technique"),
        EntityType.Builder.<TechniqueProjectileEntity>create(TechniqueProjectileEntity::new, SpawnGroup.MISC)
            .dimensions(0.6f, 0.6f).maxTrackingRange(10).trackingTickInterval(1).makeFireImmune()
            .build("technique"));

    public static final EntityType<CursedSpiritEntity> CURSED_SPIRIT = Registry.register(Registries.ENTITY_TYPE,
        CursedTech.id("cursed_spirit"),
        EntityType.Builder.<CursedSpiritEntity>create(CursedSpiritEntity::new, SpawnGroup.MONSTER)
            .dimensions(0.7f, 2.1f).maxTrackingRange(8)
            .build("cursed_spirit"));

    public static final EntityType<JogoEntity> JOGO = Registry.register(Registries.ENTITY_TYPE,
        CursedTech.id("jogo"),
        EntityType.Builder.<JogoEntity>create(JogoEntity::new, SpawnGroup.MONSTER)
            .dimensions(0.95f, 3.0f).maxTrackingRange(10).makeFireImmune()
            .build("jogo"));

    public static final EntityType<DivineDogEntity> DIVINE_DOG = Registry.register(Registries.ENTITY_TYPE,
        CursedTech.id("divine_dog"),
        EntityType.Builder.<DivineDogEntity>create(DivineDogEntity::new, SpawnGroup.CREATURE)
            .dimensions(0.9f, 1.3f).maxTrackingRange(10)
            .build("divine_dog"));

    public static final EntityType<NueEntity> NUE = Registry.register(Registries.ENTITY_TYPE,
        CursedTech.id("nue"),
        EntityType.Builder.<NueEntity>create(NueEntity::new, SpawnGroup.MISC)
            .dimensions(1.5f, 1.4f).passengerAttachments(1.05f).maxTrackingRange(10).trackingTickInterval(1).makeFireImmune()
            .build("nue"));

    public static final EntityType<RikaEntity> RIKA = Registry.register(Registries.ENTITY_TYPE,
        CursedTech.id("rika"),
        EntityType.Builder.<RikaEntity>create(RikaEntity::new, SpawnGroup.MISC)
            .dimensions(1.55f, 3.1f).maxTrackingRange(10).trackingTickInterval(2)
            .build("rika"));

    // Append to preserve the order of the pre-existing type registrations.
    public static final EntityType<EmberInsectEntity> EMBER_INSECT = Registry.register(Registries.ENTITY_TYPE,
        CursedTech.id("ember_insect"),
        EntityType.Builder.<EmberInsectEntity>create(EmberInsectEntity::new, SpawnGroup.MISC)
            .dimensions(.56f, .46f).maxTrackingRange(6).trackingTickInterval(2)
            .disableSaving().disableSummon().makeFireImmune().build("ember_insect"));

    public static final EntityType<ShadowSpiritEntity> SHADOW_SPIRIT = Registry.register(Registries.ENTITY_TYPE,
        CursedTech.id("shadow_spirit"),
        EntityType.Builder.<ShadowSpiritEntity>create(ShadowSpiritEntity::new, SpawnGroup.MISC)
            .dimensions(.95f, .85f).maxTrackingRange(10).trackingTickInterval(2)
            .disableSaving().disableSummon().build("shadow_spirit"));

    private ModEntities() {}

    public static void init() {
        FabricDefaultAttributeRegistry.register(CURSED_SPIRIT, CursedSpiritEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(JOGO, JogoEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(DIVINE_DOG, DivineDogEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(NUE, NueEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(RIKA, RikaEntity.createAttributes());
        FabricDefaultAttributeRegistry.register(SHADOW_SPIRIT, ShadowSpiritEntity.createAttributes());
    }
}
