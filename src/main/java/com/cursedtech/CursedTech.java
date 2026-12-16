package com.cursedtech;

import com.cursedtech.ability.YutaTechniques;
import com.cursedtech.config.ModConfig;
import com.cursedtech.domain.DomainManager;
import com.cursedtech.net.Network;
import com.cursedtech.registry.ModAttachments;
import com.cursedtech.registry.ModEntities;
import com.cursedtech.registry.ModItems;
import com.cursedtech.registry.ModParticles;
import com.cursedtech.registry.ModSounds;
import com.cursedtech.state.PlayerStates;
import net.fabricmc.api.ModInitializer;
import net.minecraft.util.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class CursedTech implements ModInitializer {
    public static final String MOD_ID = "cursedtech";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public static Identifier id(String path) {
        return Identifier.of(MOD_ID, path);
    }

    @Override
    public void onInitialize() {
        ModConfig.load();
        ModAttachments.init();
        ModParticles.init();
        ModSounds.init();
        ModEntities.init();
        ModItems.init();
        Network.init();
        com.cursedtech.vfx.ImpactWarnings.init();
        Scheduler.init();
        com.cursedtech.ability.TechniqueEngine.init();
        PlayerStates.init();
        com.cursedtech.combat.CombatSystem.init();
        PlayerStates.initInfinity();
        com.cursedtech.net.AnimationEngine.init();
        YutaTechniques.init();
        com.cursedtech.ability.TenShadows.init();
        DomainManager.init();
        ModCommands.init();
        LOGGER.info("Cursed techniques loaded: {} characters", com.cursedtech.ability.Characters.ALL.size());
    }
}
