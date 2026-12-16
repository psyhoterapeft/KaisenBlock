package com.cursedtech.state;

import com.cursedtech.Fx;
import com.cursedtech.Scheduler;
import com.cursedtech.Tech;
import com.cursedtech.ability.CharacterDef;
import com.cursedtech.ability.Characters;
import com.cursedtech.ability.YutaTechniques;
import com.cursedtech.ability.TenShadows;
import com.cursedtech.combat.CombatActions;
import com.cursedtech.net.OpenSelectPayload;
import com.cursedtech.net.SyncPayload;
import com.cursedtech.config.ModConfig;
import com.cursedtech.domain.DomainManager;
import com.cursedtech.registry.ModAttachments;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.Vec3d;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class PlayerStates {
    private static final Map<UUID, PlayerState> STATES = new HashMap<>();
    private static final int CORRECTION_TICKS = 40;
    private static final int REGEN_SYNC_TICKS = 4;
    private static final int DRAIN_SYNC_TICKS = 2;

    private PlayerStates() {}

    public static PlayerState get(PlayerEntity p) {
        return STATES.computeIfAbsent(p.getUuid(), u -> new PlayerState());
    }

    public static CharacterDef character(PlayerEntity p) {
        String id = p.getAttached(ModAttachments.CHARACTER);
        return id == null ? null : Characters.get(id);
    }

    public static boolean is(PlayerEntity p, String characterId) {
        CharacterDef def = character(p);
        return def != null && def.id().equals(characterId);
    }

    public static void init() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayerEntity p : server.getPlayerManager().getPlayerList()) tick(p);
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> { STATES.clear(); com.cursedtech.ability.TechniqueEngine.clear(); });
        net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((p, from, to) -> {
            invalidateCast(p, from);
            sync(p);
        });
        net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer,newPlayer,alive)->{
            com.cursedtech.combat.PvpHealth.apply(newPlayer,character(newPlayer));
            if(!alive){get(newPlayer).pvpDamage.clear();newPlayer.setHealth(newPlayer.getMaxHealth());}
            sync(newPlayer);
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity instanceof ServerPlayerEntity p) invalidateCast(p, p.getServerWorld());
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> invalidateCast(handler.player, handler.player.getServerWorld()));
        EntityTrackingEvents.START_TRACKING.register((entity, viewer) -> {
            if (entity instanceof ServerPlayerEntity owner) CombatActions.replaySimpleDomain(owner, viewer);
        });

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayerEntity p = handler.getPlayer();
            CharacterDef def = character(p);
            com.cursedtech.combat.PvpHealth.apply(p,def);
            PlayerState st = get(p);
            if (def != null && !st.energyInitialized) {
                st.energy = def.maxEnergy();
                st.energyInitialized=true;st.energyRhythm.reset(st.energy);
            }
            sync(p);
            Scheduler.later(40, () -> {
                if (p.isRemoved()) return;
                sync(p);
                if (character(p) == null) ServerPlayNetworking.send(p, new OpenSelectPayload(true));
            });
        });

        ServerLivingEntityEvents.AFTER_DAMAGE.register((target,source,base,taken,blocked)->{
            if(blocked||taken<=0)return;
            if(target instanceof ServerPlayerEntity victim)get(victim).energyRhythm.activity();
            if(source.getAttacker() instanceof ServerPlayerEntity attacker)get(attacker).energyRhythm.activity();
        });

    }

    /** Active dodge/guard listeners must run first, including on vanilla damage. */
    public static void initInfinity() {
        com.cursedtech.combat.InfinityField.init();
        // One payment only at contact. RED/PURPLE/SLASH/FIRE_ARROW/FIRE/KATANA are
        // flying techniques, sometimes indirectMagic without IS_PROJECTILE. World
        // Slash, Cleave, domain sure-hits, spear and melee do not travel as projectiles.
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            if (entity instanceof ServerPlayerEntity p && p.isAlive() && !p.isSpectator() && is(p, "gojo")) {
                PlayerState st = get(p);
                boolean interceptable = amount > 0 && Float.isFinite(amount)
                    && !source.isIn(DamageTypeTags.IS_EXPLOSION)
                    && (source.isIn(DamageTypeTags.IS_PROJECTILE)
                        || source.getSource() instanceof com.cursedtech.entity.TechniqueProjectileEntity);
                if (interceptable && st.lock <= 0 && (com.cursedtech.combat.EnergyRhythm.canPay(st.energy,5) || p.isCreative())) {
                    if (!p.isCreative()) st.energy = st.energyRhythm.spend(st.energy,5);
                    sync(p);
                    Vec3d c = p.getPos().add(0, 1, 0);
                    Entity projectile = source.getSource();
                    Vec3d contact = projectile == null ? Vec3d.ZERO : projectile.getPos().subtract(c);
                    if (contact.lengthSquared() < 0.04 && projectile != null) contact = projectile.getVelocity().negate();
                    if (contact.lengthSquared() < 1.0E-6) contact = Tech.look(p);
                    Fx.send(p.getServerWorld(), Fx.INFINITY_IMPACT, c, contact.normalize(), 0x8FD8FF, 1.05f, 10, 0);
                    com.cursedtech.audio.AudioEngine.impact(p.getServerWorld(), c, "infinity");
                    p.sendMessage(Text.translatable("msg.cursedtech.infinity").formatted(Formatting.AQUA), true);
                    return false;
                }
            }
            return true;
        });
    }

    private static void invalidateCast(ServerPlayerEntity p, ServerWorld previousWorld) {
        PlayerState state = get(p);
        CombatActions.stopSimpleDomain(previousWorld, p, state);
        TenShadows.dismiss(p);
        com.cursedtech.ability.TechniqueEngine.invalidate(p);
        state.invalidateCast();
    }

    static void tick(ServerPlayerEntity p) {
        PlayerState st = get(p);
        // Invalidate released continuations as well as windups on entering spectator.
        // Otherwise an old delayed action may resume when the player leaves spectator.
        boolean spectator = p.isSpectator();
        if (spectator && !st.wasSpectator) invalidateCast(p, p.getServerWorld());
        st.wasSpectator = spectator;
        CharacterDef def = character(p);
        com.cursedtech.combat.PvpHealth.apply(p,def);
        if (st.switchCooldown > 0) st.switchCooldown--;
        if (st.castRecovery > 0) st.castRecovery--;
        if(st.blackFocusTicks>0 && --st.blackFocusTicks==0)st.blackFocus=0;
        CombatActions.tick(p, st);
        if (def == null) {
            syncIfDue(p, st, null);
            return;
        }
        st.energyRhythm.observe(st.energy);
        if (p.isAlive() && !p.isSpectator())
            st.energy = com.cursedtech.combat.EnergyRhythm.regenerate(st.energy,def.maxEnergy(),.22f*def.regen(),
                st.energyRhythm.multiplier(st.guardTicks>0,st.castRecovery>0,st.lock>0));
        st.energyRhythm.tick();
        if (st.energy > def.maxEnergy()) st.energy = def.maxEnergy();
        for (int i = 0; i < st.cooldowns.length; i++) if (st.cooldowns[i] > 0) st.cooldowns[i]--;
        if (st.lock > 0) st.lock--;
        if (def.passive() != null && p.isAlive() && !p.isSpectator()) def.passive().tick(p, st);
        st.energyRhythm.snapshot(st.energy);
        if(st.techniqueCombo!=null&&!st.techniqueCombo.valid(p.getServerWorld().getTime(),st.castEpoch))st.techniqueCombo=null;
        syncIfDue(p, st, def);
    }

    private static void syncIfDue(ServerPlayerEntity p, PlayerState st, CharacterDef def) {
        int elapsed = ++st.syncTimer;
        if (elapsed >= CORRECTION_TICKS || changed(st, def, elapsed)) sync(p);
    }

    /** Compare against the same countdown the HUD runs. No array allocation on idle ticks. */
    private static boolean changed(PlayerState st, CharacterDef def, int elapsed) {
        SyncPayload prev = st.lastSent;
        if (prev == null) return true;
        if (def == null) return !prev.character().isEmpty();
        if (!prev.character().equals(def.id()) || prev.maxEnergy() != def.maxEnergy()
            || prev.cooldowns().length != def.abilities().size()
            || st.lock != Math.max(0, prev.lock()-elapsed)) return true;
        for (int i=0; i<prev.cooldowns().length; i++) {
            if (st.cooldowns[i] != Math.max(0, prev.cooldowns()[i]-elapsed)) return true;
        }
        // Only batch cosmetic changes to the meter. Never let the HUD show an
        // unaffordable cast as ready (guard drain), or delay a newly usable cast.
        // Explicit spends and lifecycle transitions still call sync() directly.
        float before = prev.energy(), now = st.energy;
        if (Float.compare(now, before) == 0) return false;
        if (now >= def.maxEnergy() || elapsed >= (now > before ? REGEN_SYNC_TICKS : DRAIN_SYNC_TICKS)) return true;
        for (int i = 0; i < def.abilities().size(); i++) {
            var ability = def.abilities().get(i);
            if ((before >= ability.cost()) != (now >= ability.cost())) return true;
            var max = ability.maximumOutputSpec();
            if (max != null && (before >= max.cost()) != (now >= max.cost())) return true;
        }
        return false;
    }

    public static void sync(ServerPlayerEntity p) {
        CharacterDef def = character(p);
        PlayerState st = get(p);
        if (def == Characters.MEGUMI) TenShadows.restoreCooldown(p, st);
        SyncPayload snapshot = def == null ? new SyncPayload("", 0, 100, 0, new int[0])
            : new SyncPayload(def.id(), st.energy, def.maxEnergy(), st.lock,
                java.util.Arrays.copyOf(st.cooldowns, def.abilities().size()));
        ServerPlayNetworking.send(p, snapshot);
        st.lastSent = snapshot;
        st.syncTimer = 0;
    }

    public static void cast(ServerPlayerEntity p, int index) {
        com.cursedtech.ability.TechniqueEngine.cast(p, index);
    }

    public static void select(ServerPlayerEntity p, String id) {
        CharacterDef def = Characters.get(id);
        if (def == null) return;
        CharacterDef prev = character(p);
        PlayerState st = get(p);
        if (prev != null && prev.id().equals(id)) {
            p.sendMessage(Text.translatable("msg.cursedtech.switch_same").formatted(Formatting.GRAY), true);
            return;
        }
        if (prev != null) {
            if (DomainManager.isInvolved(p)) {
                p.sendMessage(Text.translatable("msg.cursedtech.switch_domain").formatted(Formatting.RED), true);
                return;
            }
            if (st.switchCooldown > 0) {
                p.sendMessage(Text.translatable("msg.cursedtech.switch_cooldown", (st.switchCooldown + 19) / 20)
                    .formatted(Formatting.RED), true);
                return;
            }
        }
        if (prev == Characters.YUTA) YutaTechniques.dismiss(p);
        if (prev == Characters.MEGUMI) TenShadows.dismiss(p);
        CombatActions.stopSimpleDomain(p.getServerWorld(), p, st);
        com.cursedtech.ability.TechniqueEngine.invalidate(p);
        p.setAttached(ModAttachments.CHARACTER, id);
        com.cursedtech.combat.PvpHealth.apply(p,def);
        if (prev == null) {
            st.reset(def.maxEnergy());
        } else {
            // switching keeps burnout, empties energy and puts every technique on cooldown
            int lock = st.lock;
            st.reset(0);
            st.lock = lock;
            java.util.Arrays.fill(st.cooldowns, ModConfig.get().switchPenaltyTicks);
            st.switchCooldown = ModConfig.get().switchCooldownTicks;
            p.sendMessage(Text.translatable("msg.cursedtech.switch_penalty").formatted(Formatting.GRAY), false);
        }
        sync(p);
        Vec3d c = p.getPos();
        int profile = switch (id) {
            case "gojo" -> 0;
            case "sukuna" -> 1;
            case "megumi" -> 2;
            case "yuji" -> 3;
            case "yuta" -> 4;
            default -> 0;
        };
        Fx.send(p.getServerWorld(), Fx.CHARACTER_AWAKEN, c, new Vec3d(profile,p.getId(),0), def.color(), 2.4f, 26, 0);
        Tech.sound(p.getWorld(), c, SoundEvents.BLOCK_BEACON_POWER_SELECT, 1f, 1.2f);
        Tech.sound(p.getWorld(), c, SoundEvents.ENTITY_ILLUSIONER_CAST_SPELL, 1f, 0.8f);
        p.sendMessage(Text.translatable("msg.cursedtech.selected",
            Text.translatable("character.cursedtech." + id).formatted(Formatting.BOLD)), false);
        p.sendMessage(Text.translatable("msg.cursedtech.hint").formatted(Formatting.GRAY), false);
    }
}
