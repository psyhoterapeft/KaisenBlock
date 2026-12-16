package com.cursedtech.client;

import com.cursedtech.client.anim.PlayerAnims;
import com.cursedtech.client.fx.FxManager;
import com.cursedtech.client.fx.ScreenShake;
import com.cursedtech.client.particle.ShadowParticle;
import com.cursedtech.client.particle.SparkParticle;
import com.cursedtech.client.render.BloomRenderer;
import com.cursedtech.client.render.DivineDogRenderer;
import com.cursedtech.client.render.JogoRenderer;
import com.cursedtech.client.render.EmberInsectRenderer;
import com.cursedtech.client.render.NueRenderer;
import com.cursedtech.client.render.RikaRenderer;
import com.cursedtech.client.render.SpiritRenderer;
import com.cursedtech.client.render.ShadowSpiritRenderer;
import com.cursedtech.client.render.TechniqueProjectileRenderer;
import com.cursedtech.client.screen.CharacterSelectScreen;
import com.cursedtech.client.screen.RadialMenuScreen;
import com.cursedtech.client.screen.TechniqueMenuScreen;
import com.cursedtech.net.DomainStatePayload;
import com.cursedtech.net.FxPayload;
import com.cursedtech.net.OpenSelectPayload;
import com.cursedtech.net.SyncPayload;
import com.cursedtech.registry.ModEntities;
import com.cursedtech.registry.ModParticles;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientWorldEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.particle.v1.FabricSpriteProvider;
import net.fabricmc.fabric.api.client.particle.v1.ParticleFactoryRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

public class CursedTechClient implements ClientModInitializer {
    public static KeyBinding RADIAL;
    public static KeyBinding MENU;
    public static KeyBinding CAST_MODE;
    public static KeyBinding MAXIMUM_OUTPUT;
    public static final KeyBinding[] ABILITY_KEYS = new KeyBinding[5];
    private static boolean modeWasDown;
    public static KeyBinding DODGE, PARRY, SIMPLE_DOMAIN, GUARD, RENDER_QUALITY, KEY_HELP, RENDER_DIAGNOSTICS;

    @Override
    public void onInitializeClient() {
        RADIAL = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.cursedtech.radial", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_R, "key.categories.cursedtech"));
        MENU = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.cursedtech.menu", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_J, "key.categories.cursedtech"));
        CAST_MODE = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.cursedtech.cast_mode", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_F6, "key.categories.cursedtech"));
        MAXIMUM_OUTPUT = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.cursedtech.maximum_output", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_M, "key.categories.cursedtech"));
        int[] defaults = {GLFW.GLFW_KEY_Z, GLFW.GLFW_KEY_H, GLFW.GLFW_KEY_Y, GLFW.GLFW_KEY_U, GLFW.GLFW_KEY_I};
        for (int i = 0; i < ABILITY_KEYS.length; i++) {
            ABILITY_KEYS[i] = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.cursedtech.ability_" + (i + 1),
                InputUtil.Type.KEYSYM, defaults[i], "key.categories.cursedtech"));
        }
        CastControlMode.load();

        DODGE = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.cursedtech.dodge", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_V, "key.categories.cursedtech"));
        PARRY = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.cursedtech.parry", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_B, "key.categories.cursedtech"));
        SIMPLE_DOMAIN = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.cursedtech.simple_domain", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_N, "key.categories.cursedtech"));

        GUARD = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.cursedtech.guard", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_G, "key.categories.cursedtech"));
        KEY_HELP = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.cursedtech.key_help", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_F8, "key.categories.cursedtech"));
        ClientPlayNetworking.registerGlobalReceiver(SyncPayload.ID, (payload, context) -> ClientState.apply(payload));
        ClientPlayNetworking.registerGlobalReceiver(FxPayload.ID, (payload, context) -> FxManager.handle(payload));
        ClientPlayNetworking.registerGlobalReceiver(DomainStatePayload.ID, (payload, context) -> ClientDomains.apply(payload));
        ClientPlayNetworking.registerGlobalReceiver(OpenSelectPayload.ID, (payload, context) -> {
            MinecraftClient client = context.client();
            if (client.currentScreen == null) client.setScreen(new CharacterSelectScreen(payload.forced()));
            else ClientState.pendingSelect = payload.forced() ? 2 : 1;
        });
        com.cursedtech.client.render.CursedRenderEngine.init();
        BloomRenderer.init();
        RENDER_QUALITY = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.cursedtech.render_quality", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_F9, "key.categories.cursedtech"));
        RENDER_DIAGNOSTICS = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.cursedtech.render_diagnostics", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_F10, "key.categories.cursedtech"));
        PlayerAnims.init();
        com.cursedtech.client.audio.ClientAudioEngine.init();
        com.cursedtech.client.render.CursedClothingRenderer.init();
        ClientWorldEvents.AFTER_CLIENT_WORLD_CHANGE.register((client, world) -> ClientDomains.clear());
        ClientTickEvents.END_WORLD_TICK.register(world -> {
            ClientState.tick();
            ClientDomains.tick(world);
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            if (client.currentScreen instanceof RadialMenuScreen) client.setScreen(null);
            ClientState.reset();
            modeWasDown = false;
            HotkeyCasting.reset();
            TechniqueRequests.reset();
            FxManager.clear();
            ClientDomains.clear();
        });

        EntityRendererRegistry.register(ModEntities.TECHNIQUE, TechniqueProjectileRenderer::new);
        EntityRendererRegistry.register(ModEntities.CURSED_SPIRIT, SpiritRenderer::new);
        EntityRendererRegistry.register(ModEntities.JOGO, JogoRenderer::new);
        EntityRendererRegistry.register(ModEntities.EMBER_INSECT, EmberInsectRenderer::new);
        EntityRendererRegistry.register(ModEntities.DIVINE_DOG, DivineDogRenderer::new);
        EntityRendererRegistry.register(ModEntities.NUE, NueRenderer::new);
        EntityRendererRegistry.register(ModEntities.SHADOW_SPIRIT, ShadowSpiritRenderer::new);
        EntityRendererRegistry.register(ModEntities.RIKA, RikaRenderer::new);
        ParticleFactoryRegistry.getInstance().register(ModParticles.SHADOW, (FabricSpriteProvider sprites) -> new ShadowParticle.Factory(sprites));
        ParticleFactoryRegistry.getInstance().register(ModParticles.SPARK, (FabricSpriteProvider sprites) -> new SparkParticle.Factory(sprites));

        HudRenderCallback.EVENT.register(CursedHud::render);
        HudRenderCallback.EVENT.register(com.cursedtech.client.render.RenderDiagnostics::hud);
        com.cursedtech.client.render.JogoCraterBatch.register();
        WorldRenderEvents.START.register(ctx -> { com.cursedtech.client.render.RenderDiagnostics.startFrame(); FxManager.beginFrame(ctx); });
        WorldRenderEvents.AFTER_ENTITIES.register(ctx -> com.cursedtech.client.render.RenderDiagnostics.measure(
            com.cursedtech.client.render.RenderDiagnostics.Stage.FX, () -> FxManager.render(ctx)));
        WorldRenderEvents.AFTER_TRANSLUCENT.register(ctx -> com.cursedtech.client.render.RenderDiagnostics.measure(
            com.cursedtech.client.render.RenderDiagnostics.Stage.WORLD, () -> com.cursedtech.client.render.WorldLightRenderer.render(ctx)));

        WorldRenderEvents.LAST.register(FxManager::renderWarnings);
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            FxManager.tick();
            ScreenShake.tick();
            while (MAXIMUM_OUTPUT.wasPressed()) {}
            if (client.player == null) {
                HotkeyCasting.tick(client);
                while (CAST_MODE.wasPressed()) {}
                modeWasDown = CAST_MODE.isPressed();
                return;
            }
            boolean toggleMode = false;
            while (CAST_MODE.wasPressed()) toggleMode = true;
            boolean freshModePress = toggleMode && !modeWasDown;
            modeWasDown = CAST_MODE.isPressed();
            if (freshModePress && client.currentScreen == null && client.isWindowFocused()) {
                CastControlMode.toggle();
                client.player.sendMessage(CastControlMode.buttonText(), true);
            }
            while (RENDER_QUALITY.wasPressed()) {
                if (client.currentScreen != null) continue;
                var quality = com.cursedtech.client.render.RenderQuality.cycle();
                client.player.sendMessage(net.minecraft.text.Text.translatable("msg.cursedtech.render_quality", quality.label()), true);
            }
            while(RENDER_DIAGNOSTICS.wasPressed()){
                if(client.currentScreen!=null)continue;
                boolean active=com.cursedtech.client.render.RenderDiagnostics.toggle();
                client.player.sendMessage(net.minecraft.text.Text.translatable(active?"msg.cursedtech.render_diagnostics_on":"msg.cursedtech.render_diagnostics_off"),true);
            }
            while(KEY_HELP.wasPressed()){
                if(client.currentScreen==null)client.setScreen(new com.cursedtech.client.screen.KeyHelpScreen());
            }
            while (DODGE.wasPressed()) sendCombat(client, 0);
            while (PARRY.wasPressed()) sendCombat(client, 1);
            while (SIMPLE_DOMAIN.wasPressed()) sendCombat(client, 2);
            while (GUARD.wasPressed()) sendCombat(client, 3);
            if (ClientState.pendingSelect != 0 && client.currentScreen == null) {
                client.setScreen(new CharacterSelectScreen(ClientState.pendingSelect == 2));
                ClientState.pendingSelect = 0;
            }
            while (MENU.wasPressed()) {
                if (client.currentScreen != null) continue;
                if (ClientState.def() == null) client.setScreen(new CharacterSelectScreen(false));
                else client.setScreen(new TechniqueMenuScreen());
            }
            while (RADIAL.wasPressed()) {
                // consumed; opening is driven by isPressed below
            }
            if (CastControlMode.current() == CastControlMode.RADIAL && RADIAL.isPressed()
                && client.currentScreen == null && client.isWindowFocused()) {
                if (ClientState.def() == null) client.setScreen(new CharacterSelectScreen(false));
                else client.setScreen(new RadialMenuScreen());
            }
            HotkeyCasting.tick(client);
        });
    }
    private static void sendCombat(MinecraftClient client, int action) {
        if (client.currentScreen == null && ClientPlayNetworking.canSend(com.cursedtech.net.CombatActionPayload.ID))
            ClientPlayNetworking.send(new com.cursedtech.net.CombatActionPayload(action));
    }
}
