package com.cursedtech.registry;

import com.cursedtech.CursedTech;
import net.fabricmc.fabric.api.particle.v1.FabricParticleTypes;
import net.minecraft.particle.SimpleParticleType;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;

/** Custom particles: drifting ink shadows (Ten Shadows) and glowing cursed-energy sparks. */
public final class ModParticles {
    public static final SimpleParticleType SHADOW = register("shadow", false);
    public static final SimpleParticleType SPARK = register("spark", true);

    private ModParticles() {}

    private static SimpleParticleType register(String name, boolean alwaysShow) {
        return Registry.register(Registries.PARTICLE_TYPE, CursedTech.id(name), FabricParticleTypes.simple(alwaysShow));
    }

    public static void init() {}
}
