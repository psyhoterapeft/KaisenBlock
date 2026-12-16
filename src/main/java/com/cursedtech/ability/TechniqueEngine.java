package com.cursedtech.ability;

import com.cursedtech.Fx;
import com.cursedtech.Tech;
import com.cursedtech.audio.AudioEngine;
import com.cursedtech.combat.EnergyRhythm;
import com.cursedtech.domain.SwordCopy;
import com.cursedtech.combat.TechniqueComboRules;
import com.cursedtech.net.AnimationEngine;
import com.cursedtech.state.PlayerState;
import com.cursedtech.state.PlayerStates;
import com.cursedtech.net.OpenSelectPayload;
import com.cursedtech.net.TechniqueHoldPayload;
import com.cursedtech.vfx.TechniqueVisuals;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.Vec3d;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;

public final class TechniqueEngine {
    private static final ThreadLocal<Cast> CURRENT = new ThreadLocal<>();
    private static final Map<UUID, Preparation> PREPARATIONS = new HashMap<>();
    private static final Map<UUID, TechniqueHoldLifecycle> HOLD_LIFECYCLES = new HashMap<>();
    private static final Map<UUID, HoldSession> HOLDS = new HashMap<>();
    private static long serverTick;
    private static final class Cast {
        final ServerPlayerEntity player;
        final ServerWorld world;
        final long epoch;
        final String abilityId;
        final int recoveryTicks;
        final CastRelease release = new CastRelease();
        boolean accepted;
        SwordCopy copy;
        boolean blackFlashConfirmed;
        boolean visualContact;
        Vec3d pendingVisual;
        boolean comboRecorded;
        TechniqueComboRules.Step pendingCombo;
        Cast(ServerPlayerEntity p, ServerWorld w, long e, String abilityId, int recoveryTicks) {
            player=p; world=w; epoch=e; this.abilityId=abilityId; this.recoveryTicks=recoveryTicks;
        }
        boolean valid() {
            return accepted && player.isAlive() && !player.isRemoved() && !player.isSpectator()
                && player.getWorld() == world && PlayerStates.get(player).castEpoch == epoch;
        }
    }
    private static final class Preparation {
        final Cast cast;
        final TechniqueCastLifecycle lifecycle;
        final int fxId;
        int visualId;
        final Runnable release;
        final Runnable cancel;
        final BooleanSupplier canRelease;
        Preparation(Cast cast, TechniqueCastLifecycle lifecycle, int fxId, Runnable release, Runnable cancel,
                    BooleanSupplier canRelease) {
            this.cast=cast; this.lifecycle=lifecycle; this.fxId=fxId; this.release=release; this.cancel=cancel;
            this.canRelease=canRelease;
        }
    }
    private static final class HoldSession {
        final ServerPlayerEntity player;
        final ServerWorld world;
        final String characterId;
        final Ability ability;
        final int abilityIndex;
        final long requestId;
        final long epoch;
        final long startedAtTick;
        final boolean creative;
        final ChargeSpec chargeSpec;
        final ChargedCaster caster;
        final boolean maximumOutput;
        final int cooldownTicks;
        final int recoveryTicks;
        float reservedEnergy;
        boolean resourcesCommitted;
        boolean windupStarted;
        int visualId;
        boolean cancelled;

        HoldSession(ServerPlayerEntity player, String characterId, Ability ability, int abilityIndex,
                    long requestId, long epoch, long startedAtTick, boolean creative,
                    float reservedEnergy, ChargeSpec chargeSpec, ChargedCaster caster,
                    boolean maximumOutput, int cooldownTicks, int recoveryTicks) {
            this.player=player; this.world=player.getServerWorld(); this.characterId=characterId;
            this.ability=ability; this.abilityIndex=abilityIndex; this.requestId=requestId;
            this.epoch=epoch; this.startedAtTick=startedAtTick; this.creative=creative;
            this.reservedEnergy=reservedEnergy; this.chargeSpec=chargeSpec; this.caster=caster;
            this.maximumOutput=maximumOutput; this.cooldownTicks=cooldownTicks; this.recoveryTicks=recoveryTicks;
        }
    }

    private TechniqueEngine() {}

    public static void init() {
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            clear();
            serverTick = 0;
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            serverTick++;
            tickHolds();
            com.cursedtech.combat.TechniqueClashEngine.flushLines();
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> clearConnection(handler.player));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> clear());
    }

    public static Runnable scoped(Runnable action) {
        Cast cast = CURRENT.get();
        if (cast == null) return action;
        return () -> {
            if (!cast.valid()) return;
            Cast previous = CURRENT.get();
            CURRENT.set(cast);
            try { action.run(); }
            finally { if (previous == null) CURRENT.remove(); else CURRENT.set(previous); }
        };
    }

    /** First confirmed health-damaging contact per scoped cast. No client-supplied combo data. */
    public static void onConfirmedHit(ServerPlayerEntity p,LivingEntity target) {
        var cast = CURRENT.get();
        if (cast != null && !cast.visualContact && cast.player == p && cast.release.released()
            && p.getWorld() == cast.world && target.getWorld() == cast.world
            && PlayerStates.get(p).castEpoch == cast.epoch) {
            cast.visualContact = true;
            Vec3d at = target.getBoundingBox().getCenter();
            if (cast.accepted) showContact(cast, at);
            else cast.pendingVisual = at;  // Buffered until the instant cast actually accepts.
        }
        recordConfirmedHit(cast,p,target);
    }

    private static void showContact(Cast cast, Vec3d at) {
        if (!cast.valid() || (cast.abilityId.equals("black_flash") && !cast.blackFlashConfirmed)) return;
        TechniqueVisuals.contact(cast.world, cast.abilityId, at, at.subtract(cast.player.getEyePos()).normalize(), 1);
    }

    private static void showRelease(Cast cast, boolean maximum) {
        if (cast.abilityId.equals("black_flash") && !cast.blackFlashConfirmed) return;
        TechniqueVisuals.release(cast.player, cast.abilityId, maximum);
        if (cast.pendingVisual != null) {
            showContact(cast, cast.pendingVisual);
            cast.pendingVisual = null;
        }
    }

    /** Capture only a released player cast; all spawned sources share its single-use contact flag. */
    public static java.util.function.Consumer<LivingEntity> captureCombo(Entity owner,String expectedAbility,int lifetime){
        Cast cast=CURRENT.get();
        if(!(owner instanceof ServerPlayerEntity p)||cast==null||cast.player!=p||!cast.release.released()
            ||p.isCreative()||(expectedAbility!=null&&!expectedAbility.equals(cast.abilityId)))return null;
        long start=cast.world.getTime();
        return target->{
            if(!cast.valid()||p.getServer()==null||p.getServer().getPlayerManager().getPlayer(p.getUuid())!=p
                ||!com.cursedtech.combat.DeferredComboRules.valid(start,cast.world.getTime(),lifetime,cast.epoch,PlayerStates.get(p).castEpoch))return;
            recordConfirmedHit(cast,p,target);
        };
    }

    private static void recordConfirmedHit(Cast cast,ServerPlayerEntity p,LivingEntity target) {
        if(cast==null||cast.player!=p||cast.comboRecorded||!cast.release.released()||!p.isAlive()||p.isRemoved()||p.isSpectator()||p.isCreative()
            ||p.getWorld()!=cast.world||target.getWorld()!=cast.world||target==p||target.isSpectator()
            ||Tech.isAlly(p,target)||Tech.isAlly(target,p)||p.isTeammate(target))return;
        PlayerState st=PlayerStates.get(p);
        if(st.castEpoch!=cast.epoch)return;
        CharacterDef def=PlayerStates.character(p);
        if(def==null)return;
        cast.comboRecorded=true;
        var step=TechniqueComboRules.hit(st.techniqueCombo,cast.abilityId,
            target.getUuid(),cast.world.getTime(),cast.epoch);
        // An instant strike runs inside the caster before it has returned success.
        // Never consume a window or award its bonus if that caster rejects or throws.
        if (!cast.accepted) cast.pendingCombo = step;
        else applyCombo(cast, st, def, step);
    }

    private static void accept(Cast cast, PlayerState st, CharacterDef def) {
        cast.accepted = true;
        var step = cast.pendingCombo;
        cast.pendingCombo = null;
        if (step != null && cast.valid() && !cast.player.isCreative()) applyCombo(cast, st, def, step);
    }

    private static void applyCombo(Cast cast, PlayerState st, CharacterDef def, TechniqueComboRules.Step step) {
        ServerPlayerEntity p = cast.player;
        st.techniqueCombo=step.next();
        if(step.bonus()==null)return;
        float before = st.energy;
        st.energy=Math.min(def.maxEnergy(),st.energy+step.bonus().energy());
        // A delayed hit may land after regeneration has filled the reservoir.
        if (st.energy <= before) return;
        float gain = st.energy - before;
        String display = gain >= step.bonus().energy() - .0001f
            ? Integer.toString(step.bonus().energy())
            : gain < .1f ? "<0.1" : String.format(java.util.Locale.ROOT, "%.1f", gain);
        p.sendMessage(Text.translatable("msg.cursedtech.technique_combo",display).formatted(Formatting.AQUA),true);
        Tech.sound(cast.world,p.getPos(),net.minecraft.sound.SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME,.7f,1.6f);
    }

    /** Prevent a whiff, block or ordinary roll from playing the Black Flash subtitle and audio tail. */
    static void confirmBlackFlash(ServerPlayerEntity p) {
        Cast cast = CURRENT.get();
        if (cast != null && cast.player == p && cast.abilityId.equals("black_flash")) cast.blackFlashConfirmed = true;
    }

    /** Marks an immediate ability's release once, after its preflight checks. */
    public static boolean releaseNow(ServerPlayerEntity p) {
        Cast cast = CURRENT.get();
        return cast != null && cast.player == p && !cast.accepted
            && p.isAlive() && !p.isRemoved() && !p.isSpectator()
            && p.getServerWorld() == cast.world && PlayerStates.get(p).castEpoch == cast.epoch
            && cast.release.releaseNow();
    }

    /** Capture the released cast context until the end of the current scheduler batch.
     * Validity is snapshotted before resolving damage, so simultaneous releases can trade. */
    public static void queueLineRelease(ServerPlayerEntity p,net.minecraft.util.math.Vec3d from,
            net.minecraft.util.math.Vec3d to,double radius,float power,int color,boolean piercesBlocks,
            java.util.function.Consumer<com.cursedtech.combat.TechniqueClashEngine.LineClash> finish) {
        requireReleased(p);
        Cast cast=CURRENT.get();
        com.cursedtech.combat.TechniqueClashEngine.enqueueLine(
            new com.cursedtech.combat.TechniqueClashEngine.LineRelease(cast.world,p,from,to,radius,power,color,piercesBlocks,
                cast::valid,clash->{
                    Cast previous=CURRENT.get();
                    CURRENT.set(cast);
                    try{finish.accept(clash);}
                    finally{if(previous==null)CURRENT.remove();else CURRENT.set(previous);}
                }));
    }

    /** Explicit continuations of a released cast; Scheduler keeps the owning epoch and world. */
    public static void afterRelease(ServerPlayerEntity p, int delay, Runnable action) {
        requireReleased(p);
        if (delay < 1 || action == null) throw new IllegalArgumentException("Invalid follow-up");
        com.cursedtech.Scheduler.later(delay, action);
    }

    public static void repeatAfterRelease(ServerPlayerEntity p, int times, int interval,
                                          java.util.function.IntConsumer action) {
        requireReleased(p);
        if (times < 1 || interval < 1 || action == null) throw new IllegalArgumentException("Invalid follow-up");
        com.cursedtech.Scheduler.repeat(times, interval, action);
    }

    private static void requireReleased(ServerPlayerEntity p) {
        Cast cast = CURRENT.get();
        if (cast == null || cast.player != p || !cast.release.released())
            throw new IllegalStateException("Follow-up outside released cast");
    }

    public static boolean beginItem(ServerPlayerEntity p, String id, int cost, int recoveryTicks) {
        if (!p.isAlive() || p.isRemoved() || p.isSpectator() || HOLDS.containsKey(p.getUuid())) return false;
        PlayerState st = PlayerStates.get(p);
        if (st.lock > 0) {
            p.sendMessage(Text.translatable("msg.cursedtech.locked").formatted(Formatting.DARK_RED), true);
            return false;
        }
        if (com.cursedtech.combat.CombatRhythm.staggered(p) || st.guardTicks>0 || st.castRecovery > 0 || CURRENT.get() != null) {
            p.sendMessage(Text.translatable("msg.cursedtech.recovering").formatted(Formatting.GRAY), true);
            return false;
        }
        if (cost < 0 || (!p.isCreative() && !EnergyRhythm.canPay(st.energy, cost))) {
            p.sendMessage(Text.translatable("msg.cursedtech.no_energy").formatted(Formatting.RED), true);
            return false;
        }
        if (!p.isCreative()) st.energy = st.energyRhythm.spend(st.energy, cost);
        st.castRecovery = recoveryTicks;
        AnimationEngine.play(p, id, recoveryTicks);
        PlayerStates.sync(p);
        return true;
    }

    /** Explicitly scopes an item release, which originates outside the ability registry. */
    public static Runnable itemAction(ServerPlayerEntity p, Runnable action) {
        Cast cast = new Cast(p, p.getServerWorld(), PlayerStates.get(p).castEpoch, "", 0);
        cast.accepted = true;
        return () -> { if (cast.valid()) action.run(); };
    }

    public static void cast(ServerPlayerEntity p, int index) {
        CharacterDef def = PlayerStates.character(p);
        if (def == null) {
            ServerPlayNetworking.send(p, new OpenSelectPayload(true));
            return;
        }
        if (index < 0 || index >= def.abilities().size() || !p.isAlive() || p.isRemoved() || p.isSpectator()) return;
        PlayerState st = PlayerStates.get(p);
        Ability a = def.abilities().get(index);
        if (def == Characters.MEGUMI && index == TenShadows.SLOT && a.id().equals(TenShadows.SLOT_ID)) {
            if (p.isSneaking()) { TenShadows.cycle(p); return; }
            TenShadows.restoreCooldown(p, st);
            a = TenShadows.resolve(p);
        }
        if (a.chargeSpec() != null || HOLDS.containsKey(p.getUuid())) return;
        if (st.lock > 0) {
            p.sendMessage(Text.translatable("msg.cursedtech.locked").formatted(Formatting.DARK_RED), true);
            return;
        }
        if (com.cursedtech.combat.CombatRhythm.staggered(p) || st.guardTicks>0 || st.castRecovery > 0 || CURRENT.get() != null) {
            p.sendMessage(Text.translatable("msg.cursedtech.recovering").formatted(Formatting.GRAY), true);
            return;
        }
        if (def == Characters.YUTA && a.id().equals("yuta_slash") && p.isSneaking()) {
            SwordCopy hand = SwordCopy.active(p);
            if (hand != null) {
                Ability copy = hand.drawOrReady(p);
                if (copy != null && castFixed(p, def, st, copy, -1, hand)) hand.consume(copy);
                return; // A rejected pick/cast must never fall back to a normal slash.
            }
        }
        if (index >= st.cooldowns.length) return;
        if (st.cooldowns[index] > 0) {
            p.sendMessage(Text.translatable("msg.cursedtech.cooldown",
                Text.translatable("ability.cursedtech." + a.id()), String.format("%.1f", st.cooldowns[index] / 20f))
                .formatted(Formatting.GRAY), true);
            return;
        }
        Ability selected = def == Characters.GOJO && a.id().equals("void_domain") && p.isSneaking()
            ? GojoTechniques.BRIEF_VOID : a;
        castFixed(p, def, st, selected, index, null);
    }

    /** Normal and copied casts share release, reservation, rejection/refund and hit accounting.
     * Copies have a finite, nonrenewable sword instead of a native cooldown slot. */
    private static boolean castFixed(ServerPlayerEntity p, CharacterDef def, PlayerState st, Ability a,
                                     int index, SwordCopy copy) {
        if (!p.isCreative() && !EnergyRhythm.canPay(st.energy, a.cost())) {
            p.sendMessage(Text.translatable("msg.cursedtech.no_energy").formatted(Formatting.RED), true);
            return false;
        }
        boolean ok;
        Cast cast = new Cast(p, p.getServerWorld(), st.castEpoch, a.id(), a.recovery());
        cast.copy = copy;
        // Reserve before synchronous hit effects. At full energy a capped Black Flash
        // refund used to disappear because the cost was not debited until afterwards.
        float cost = p.isCreative() ? 0 : a.cost();
        st.energy -= cost;
        CURRENT.set(cast);
        try {
            ok = a.caster().cast(p, st);
        } catch (Exception e) {
            com.cursedtech.CursedTech.LOGGER.error("Technique {} failed", a.id(), e);
            ok = false;
        } finally { CURRENT.remove(); }
        if (ok && !cast.release.canAccept(true)) {
            com.cursedtech.CursedTech.LOGGER.error("Technique {} returned success without declaring its release", a.id());
            ok = false;
        }
        if (!ok || st.castEpoch != cast.epoch) {
            discardPreparation(p, cast);
            if (cost > 0 && st.castEpoch == cast.epoch && PlayerStates.character(p) == def)
                st.energy = EnergyRhythm.refund(st.energy, cost, def.maxEnergy());
            return false;
        }
        st.energyRhythm.paid(cost);
        st.castRecovery = a.recovery();
        if (index >= 0) st.cooldowns[index] = a.cooldown();
        if (def == Characters.MEGUMI && index == TenShadows.SLOT) TenShadows.persistCooldown(p, a.cooldown());
        accept(cast, st, def);
        var preparation = PREPARATIONS.get(p.getUuid());
        if (!cast.release.released() && preparation != null && preparation.cast == cast)
            preparation.visualId = TechniqueVisuals.prepare(p,
                def == Characters.MEGUMI && index == TenShadows.SLOT ? TenShadows.SLOT_ID : a.id(),
                preparation.lifecycle.releaseTick());
        if (cast.release.released()) {
            showRelease(cast, false);
            if (!a.id().equals("black_flash") || cast.blackFlashConfirmed) AudioEngine.release(p, a.id(), st.castRecovery);
        } else AudioEngine.windup(p, a.id());
        if (!cast.release.released() && preparation != null && preparation.cast == cast) {
            AnimationEngine.playPrepared(p, a.id(), preparation.lifecycle.releaseTick(), st.castRecovery);
        } else AnimationEngine.play(p, a.id(), st.castRecovery);
        PlayerStates.sync(p);
        return true;
    }

    private static void executeCharged(HoldSession hold, int chargeTicks) {
        ServerPlayerEntity p = hold.player;
        if (!validHoldContext(hold)) {
            cancelCharge(hold, serverTick);
            return;
        }
        CharacterDef def = PlayerStates.character(p);
        if (def == null || hold.abilityIndex >= def.abilities().size()) {
            cancelCharge(hold, serverTick);
            return;
        }
        Ability a = def.abilities().get(hold.abilityIndex);
        PlayerState st = PlayerStates.get(p);
        boolean profileValid = hold.maximumOutput
            ? a.maximumOutputSpec() != null && a.maximumOutputSpec().caster() == hold.caster
                && a.maximumOutputSpec().chargeSpec().equals(hold.chargeSpec)
            : a.chargeSpec() != null && a.chargedCaster() == hold.caster
                && a.chargeSpec().equals(hold.chargeSpec);
        if (!a.id().equals(hold.ability.id()) || !profileValid || hold.abilityIndex >= st.cooldowns.length
            || st.lock > 0 || com.cursedtech.combat.CombatRhythm.staggered(p)
            || st.guardTicks > 0 || st.castRecovery > 0 || CURRENT.get() != null
            || st.cooldowns[hold.abilityIndex] > 0) {
            cancelCharge(hold, serverTick);
            return;
        }

        Cast cast = new Cast(p, hold.world, hold.epoch, a.id(), hold.recoveryTicks);
        CURRENT.set(cast);
        boolean ok;
        try {
            ok = cast.release.releaseNow()
                && hold.caster.cast(p, hold.world, st, Math.min(chargeTicks, hold.chargeSpec.maxTicks()));
        } catch (Exception e) {
            com.cursedtech.CursedTech.LOGGER.error("Charged technique {} failed", a.id(), e);
            ok = false;
        } finally {
            CURRENT.remove();
        }
        if (ok && st.castEpoch == cast.epoch) {
            hold.resourcesCommitted = true;
            hold.reservedEnergy = 0;
            int baseCooldown = hold.cooldownTicks;
            ChargedCastTiming timing = ChargedCastTiming.afterCharge(baseCooldown, hold.recoveryTicks, chargeTicks);
            st.castRecovery = Math.max(12,timing.recoveryTicks());
            st.cooldowns[hold.abilityIndex] = timing.cooldownTicks();
            accept(cast, st, def);
            endHoldVisual(hold);
            showRelease(cast, hold.maximumOutput);
            AudioEngine.release(p, a.id(), st.castRecovery);
            AnimationEngine.playChargedRelease(p, a.id(), st.castRecovery, hold.maximumOutput);
            PlayerStates.sync(p);
        } else {
            cancelCharge(hold, serverTick);
        }
    }

    private static boolean validHoldContext(HoldSession hold) {
        ServerPlayerEntity p = hold.player;
        if (!p.isAlive() || p.isRemoved() || p.isSpectator() || p.isCreative() != hold.creative
            || p.getServerWorld() != hold.world || PlayerStates.get(p).castEpoch != hold.epoch) return false;
        CharacterDef def = PlayerStates.character(p);
        if (def == null || !def.id().equals(hold.characterId) || hold.abilityIndex >= def.abilities().size())
            return false;
        Ability ability = def.abilities().get(hold.abilityIndex);
        if (!ability.id().equals(hold.ability.id()) || !hold.caster.canMaintain(p,hold.world,PlayerStates.get(p))) return false;
        return hold.maximumOutput
            ? ability.maximumOutputSpec() != null && ability.maximumOutputSpec().caster() == hold.caster
                && ability.maximumOutputSpec().chargeSpec().equals(hold.chargeSpec)
            : ability.chargeSpec() != null && ability.chargedCaster() == hold.caster
                && ability.chargeSpec().equals(hold.chargeSpec);
    }

    private static TechniqueHoldLifecycle holdLifecycle(ServerPlayerEntity p) {
        return HOLD_LIFECYCLES.computeIfAbsent(p.getUuid(), id -> new TechniqueHoldLifecycle());
    }

    public static void handleHold(ServerPlayerEntity p, TechniqueHoldPayload payload) {
        if (p.isRemoved() || p.getServer() == null
            || p.getServer().getPlayerManager().getPlayer(p.getUuid()) != p) return;
        switch (payload.action()) {
            case TechniqueHoldPayload.START -> beginHold(p, payload.index(), payload.requestId(), payload.maximumOutput());
            case TechniqueHoldPayload.RELEASE -> releaseHold(p, payload.index(), payload.requestId(), payload.maximumOutput());
            case TechniqueHoldPayload.CANCEL -> cancelHold(p, payload.index(), payload.requestId(), payload.maximumOutput());
            default -> holdLifecycle(p).reject(payload.requestId());
        }
    }

    private static boolean beginHold(ServerPlayerEntity p, int index, long requestId, boolean maximumOutput) {
        TechniqueHoldLifecycle lifecycle = holdLifecycle(p);
        if (!lifecycle.canAccept(requestId)) return false;
        HoldSession previous = HOLDS.get(p.getUuid());

        CharacterDef def = PlayerStates.character(p);
        if (def == null || index < 0 || index >= def.abilities().size()
            || !p.isAlive() || p.isRemoved() || p.isSpectator()) {
            lifecycle.reject(requestId);
            return false;
        }
        Ability a = def.abilities().get(index);
        MaximumOutputSpec maximumSpec = maximumOutput ? a.maximumOutputSpec() : null;
        if (maximumOutput && maximumSpec == null) {
            lifecycle.reject(requestId);
            p.sendMessage(Text.translatable("msg.cursedtech.maximum_output_unavailable").formatted(Formatting.GRAY), true);
            return false;
        }
        ChargeSpec charge = maximumOutput ? maximumSpec.chargeSpec() : a.chargeSpec();
        ChargedCaster caster = maximumOutput ? maximumSpec.caster() : a.chargedCaster();
        int cost = maximumOutput ? maximumSpec.cost() : a.cost();
        int cooldown = maximumOutput ? maximumSpec.cooldown() : a.cooldown();
        int recovery = maximumOutput ? maximumSpec.recovery() : a.recovery();
        PlayerState st = PlayerStates.get(p);
        float availableEnergy = st.energy;
        if (previous != null && previous.player == p && previous.characterId.equals(def.id())
            && previous.epoch == st.castEpoch && Float.isFinite(availableEnergy))
            availableEnergy = EnergyRhythm.refund(availableEnergy, previous.reservedEnergy, def.maxEnergy());
        if (charge == null || caster == null || index >= st.cooldowns.length
            || st.lock > 0 || com.cursedtech.combat.CombatRhythm.staggered(p) || st.guardTicks > 0
            || st.castRecovery > 0 || CURRENT.get() != null || st.cooldowns[index] > 0) {
            lifecycle.reject(requestId);
            return false;
        }
        if (!p.isCreative() && !EnergyRhythm.canPay(availableEnergy, cost)) {
            lifecycle.reject(requestId);
            if (maximumOutput) p.sendMessage(Text.translatable("msg.cursedtech.no_energy"), true);
            return false;
        }
        if (!caster.canStart(p,p.getServerWorld(),st)) {
            lifecycle.reject(requestId);
            return false;
        }
        if (previous != null) cancelActiveHold(p);
        TechniqueHoldLifecycle.Result result =
            lifecycle.start(requestId, index, serverTick, charge.minTicks(), charge.maxTicks());
        if (result.status() != TechniqueHoldLifecycle.Status.STARTED
            && result.status() != TechniqueHoldLifecycle.Status.REPLACED) return false;

        boolean creative = p.isCreative();
        float reservedEnergy = creative ? 0 : cost;
        HoldSession hold = new HoldSession(p, def.id(), a, index, requestId, st.castEpoch,
            serverTick, creative, reservedEnergy, charge, caster, maximumOutput, cooldown, recovery);
        HOLDS.put(p.getUuid(), hold);
        if (reservedEnergy > 0) {
            st.energy = Math.max(0, st.energy - reservedEnergy);
            try {
                PlayerStates.sync(p);
            } catch (Exception e) {
                HOLDS.remove(p.getUuid(), hold);
                lifecycle.invalidate();
                cancelCharge(hold, serverTick);
                com.cursedtech.CursedTech.LOGGER.error("Charged technique {} could not reserve energy", a.id(), e);
                return false;
            }
        }
        try {
            caster.start(p, hold.world, st);
            if (HOLDS.get(p.getUuid()) != hold) return false;
            hold.visualId = TechniqueVisuals.prepare(p, a.id(), Math.min(7, charge.minTicks()));
            AnimationEngine.playWindup(p, a.id(), charge.minTicks(), charge.maxTicks());
            AudioEngine.windup(p, a.id());
            hold.windupStarted = true;
        } catch (Exception e) {
            HOLDS.remove(p.getUuid(), hold);
            lifecycle.invalidate();
            cancelCharge(hold, serverTick);
            com.cursedtech.CursedTech.LOGGER.error("Charged technique {} failed to start", a.id(), e);
            return false;
        }
        return true;
    }

    private static boolean releaseHold(ServerPlayerEntity p, int index, long requestId, boolean maximumOutput) {
        TechniqueHoldLifecycle lifecycle = holdLifecycle(p);
        HoldSession hold = HOLDS.get(p.getUuid());
        if (hold == null || hold.requestId != requestId || hold.abilityIndex != index) {
            lifecycle.release(requestId, index, serverTick);
            return false;
        }
        if (hold.maximumOutput != maximumOutput) {
            cancelActiveHold(p);
            return false;
        }
        TechniqueHoldLifecycle.Result result = lifecycle.release(requestId, index, serverTick);
        if (result.status() == TechniqueHoldLifecycle.Status.TOO_EARLY
            || result.status() == TechniqueHoldLifecycle.Status.RELEASED) {
            if (!HOLDS.remove(p.getUuid(), hold)) return false;
            if (result.status() == TechniqueHoldLifecycle.Status.RELEASED) {
                executeCharged(hold, result.chargeTicks());
                return true;
            }
            cancelCharge(hold, serverTick);
        }
        return false;
    }

    private static boolean cancelHold(ServerPlayerEntity p, int index, long requestId, boolean maximumOutput) {
        TechniqueHoldLifecycle lifecycle = holdLifecycle(p);
        HoldSession hold = HOLDS.get(p.getUuid());
        if (hold != null && hold.requestId == requestId && hold.abilityIndex == index
            && hold.maximumOutput != maximumOutput) {
            cancelActiveHold(p);
            return false;
        }
        TechniqueHoldLifecycle.Result result = lifecycle.cancel(requestId, index);
        if (result.status() != TechniqueHoldLifecycle.Status.CANCELLED) return false;
        if (hold != null && hold.requestId == requestId && hold.abilityIndex == index) {
            HOLDS.remove(p.getUuid(), hold);
            cancelCharge(hold, serverTick);
        }
        return true;
    }

    private static void tickHolds() {
        if (HOLDS.isEmpty()) return;
        // A release or hook may synchronously interrupt another player's hold.
        // Iterate a snapshot, and never advance or remove a replaced session.
        for (HoldSession hold : java.util.List.copyOf(HOLDS.values())) {
            UUID id = hold.player.getUuid();
            if (HOLDS.get(id) != hold) continue;
            PlayerState st = PlayerStates.get(hold.player);
            TechniqueHoldLifecycle lifecycle = HOLD_LIFECYCLES.get(id);
            if (lifecycle == null || !validHoldContext(hold) || st.lock > 0
                || st.guardTicks > 0 || st.castRecovery > 0
                || com.cursedtech.combat.CombatRhythm.staggered(hold.player)) {
                if (HOLDS.remove(id, hold)) {
                    if (lifecycle != null) lifecycle.invalidate();
                    cancelCharge(hold, serverTick);
                }
                continue;
            }
            int elapsed = (int) Math.min(hold.chargeSpec.maxTicks(), Math.max(0, serverTick - hold.startedAtTick));
            // Match the first observed reservation tick, even if a simultaneous
            // refund or a cheaper replacement masks the net debit. No second charge
            // on release and no fatigue for an unstarted/same-tick cancelled hold.
            if (elapsed == 1) st.energyRhythm.paid(hold.reservedEnergy);
            try {
                hold.caster.tick(hold.player, hold.world, st, elapsed);
                if (HOLDS.get(id) == hold) TechniqueVisuals.charge(hold.player, hold.ability.id(),
                    hold.visualId, elapsed, hold.chargeSpec.maxTicks(), hold.maximumOutput);
            } catch (Exception e) {
                if (HOLDS.remove(id, hold)) {
                    lifecycle.invalidate();
                    cancelCharge(hold, serverTick);
                }
                com.cursedtech.CursedTech.LOGGER.error("Charged technique {} tick failed", hold.ability.id(), e);
                continue;
            }
            if (HOLDS.get(id) != hold || HOLD_LIFECYCLES.get(id) != lifecycle) continue;
            TechniqueHoldLifecycle.Result result = lifecycle.tick(serverTick);
            if (result.status() == TechniqueHoldLifecycle.Status.AUTO_RELEASED && HOLDS.remove(id, hold)) {
                executeCharged(hold, result.chargeTicks());
            }
        }
    }

    private static boolean cancelActiveHold(ServerPlayerEntity p) {
        UUID id = p.getUuid();
        HoldSession hold = HOLDS.remove(id);
        if (hold == null) return false;
        TechniqueHoldLifecycle lifecycle = HOLD_LIFECYCLES.get(id);
        if (lifecycle != null) lifecycle.cancel(hold.requestId, hold.abilityIndex);
        cancelCharge(hold, serverTick);
        return true;
    }

    private static void endHoldVisual(HoldSession hold) {
        if (hold.visualId != 0) {
            Fx.remove(hold.world, hold.visualId);
            hold.visualId = 0;
        }
    }

    private static void cancelCharge(HoldSession hold, long tick) {
        if (hold.cancelled || hold.resourcesCommitted) return;
        hold.cancelled = true;
        endHoldVisual(hold);
        int elapsed = (int) Math.min(hold.chargeSpec.maxTicks(), Math.max(0, tick - hold.startedAtTick));
        try {
            hold.caster.cancel(hold.player, hold.world, PlayerStates.get(hold.player), elapsed);
        } catch (Exception e) {
            com.cursedtech.CursedTech.LOGGER.error("Charged technique {} cancel failed", hold.ability.id(), e);
        }
        try {
            if (hold.windupStarted) AudioEngine.cancel(hold.player, hold.ability.id());
            AnimationEngine.stopTechnique(hold.player, hold.ability.id());
        } catch (Exception e) {
            com.cursedtech.CursedTech.LOGGER.error("Could not stop charged animation {}", hold.ability.id(), e);
        } finally {
            refundHoldResources(hold);
        }
    }

    private static void refundHoldResources(HoldSession hold) {
        if (hold.resourcesCommitted || hold.reservedEnergy <= 0) return;
        CharacterDef def = PlayerStates.character(hold.player);
        if (def == null || !def.id().equals(hold.characterId)) {
            hold.reservedEnergy = 0;
            return;
        }
        PlayerState st = PlayerStates.get(hold.player);
        if (st.castEpoch != hold.epoch) {
            hold.reservedEnergy = 0;
            return;
        }
        st.energy = EnergyRhythm.refund(st.energy, hold.reservedEnergy, def.maxEnergy());
        hold.reservedEnergy = 0;
        try {
            if (!hold.player.isRemoved()) PlayerStates.sync(hold.player);
        } catch (Exception e) {
            com.cursedtech.CursedTech.LOGGER.error("Could not sync refunded charged energy", e);
        }
    }

    private static void clearConnection(ServerPlayerEntity p) {
        invalidate(p);
        HOLD_LIFECYCLES.remove(p.getUuid());
    }

    /** Starts a server-owned preparation/release/recovery cycle for the currently accepted cast. */
    public static boolean prepare(ServerPlayerEntity p, int releaseTick, int effectId, Runnable releaseAction) {
        return prepare(p, releaseTick, effectId, releaseAction, null, null);
    }

    public static boolean prepare(ServerPlayerEntity p, FixedWindup timing, int effectId, Runnable releaseAction) {
        return prepare(p, timing, effectId, releaseAction, null);
    }

    public static boolean prepare(ServerPlayerEntity p, FixedWindup timing, int effectId, Runnable releaseAction, Runnable cancelAction) {
        return prepare(p, timing, effectId, releaseAction, cancelAction, null);
    }

    /** Recheck a required partner or other live prerequisite before committing the release frame. */
    static boolean prepare(ServerPlayerEntity p, FixedWindup timing, int effectId, Runnable releaseAction,
                           Runnable cancelAction, BooleanSupplier canRelease) {
        Cast cast = CURRENT.get();
        if (cast == null || cast.recoveryTicks < timing.recoveryTicks()) return false;
        return prepare(p, timing.releaseTick(), effectId, releaseAction, cancelAction, canRelease);
    }

    static boolean prepare(ServerPlayerEntity p, int releaseTick, int effectId, Runnable releaseAction,
                                   Runnable cancelAction, BooleanSupplier canRelease) {
        Cast cast = CURRENT.get();
        if (cast == null || cast.player != p || releaseAction == null || cast.recoveryTicks <= releaseTick
            || !p.isAlive() || p.isRemoved() || p.isSpectator() || p.getServerWorld() != cast.world
            || PlayerStates.get(p).castEpoch != cast.epoch) return false;

        UUID id = p.getUuid();
        Preparation current = PREPARATIONS.get(id);
        if (current != null && !current.lifecycle.isTerminal()) return false;
        if (current != null) PREPARATIONS.remove(id, current);

        if (!cast.release.prepare()) return false;
        Preparation preparation = new Preparation(cast,
            new TechniqueCastLifecycle(cast.epoch, releaseTick, cast.recoveryTicks), effectId, releaseAction, cancelAction, canRelease);
        PREPARATIONS.put(id, preparation);
        com.cursedtech.Scheduler.repeat(cast.recoveryTicks, 1, tick -> tickPreparation(preparation));
        return true;
    }

    private static void tickPreparation(Preparation preparation) {
        ServerPlayerEntity p = preparation.cast.player;
        UUID id = p.getUuid();
        if (PREPARATIONS.get(id) != preparation) return;
        if (!preparation.cast.valid()) {
            invalidate(p);
            return;
        }

        TechniqueCastLifecycle.Event event = preparation.lifecycle.tick(PlayerStates.get(p).castEpoch);
        if (event == TechniqueCastLifecycle.Event.RELEASE) {
            if ((preparation.cast.copy != null && SwordCopy.active(p) != preparation.cast.copy)
                || (preparation.canRelease != null && !preparation.canRelease.getAsBoolean())) {
                PREPARATIONS.remove(id, preparation);
                cancelWindup(preparation);
                AnimationEngine.stopTechnique(p, preparation.cast.abilityId);
                return;
            }
            removeWindup(preparation);
            if (preparation.cast.release.releasePrepared()) {
                showRelease(preparation.cast, false);
                AudioEngine.release(p, preparation.cast.abilityId, PlayerStates.get(p).castRecovery);
                preparation.release.run();
                if (preparation.cast.valid()) {
                    AnimationEngine.playRelease(p, preparation.cast.abilityId, PlayerStates.get(p).castRecovery);
                }
            }
        } else if (event == TechniqueCastLifecycle.Event.COMPLETE) {
            PREPARATIONS.remove(id, preparation);
        } else if (preparation.lifecycle.phase() == TechniqueCastLifecycle.Phase.INVALIDATED) {
            PREPARATIONS.remove(id, preparation);
            removeWindup(preparation);
        }
    }

    /** A confirmed hostile hit interrupts only the victim's unreleased preparation. */
    public static void onDamage(LivingEntity victim, Entity attacker, boolean applied, boolean blocked) {
        if (!(victim instanceof ServerPlayerEntity player)) return;
        boolean hostile = attacker != null && attacker != victim
            && !Tech.isAlly(attacker, victim) && !Tech.isAlly(victim, attacker);
        if (TechniqueInterruptRules.shouldInterrupt(applied, blocked, hostile)) interrupt(player);
    }

    public static boolean interrupt(ServerPlayerEntity p) {
        boolean holdInterrupted = cancelActiveHold(p);
        UUID id = p.getUuid();
        Preparation preparation = PREPARATIONS.get(id);
        if (preparation == null || preparation.cast.player != p) return holdInterrupted;
        if (!preparation.cast.valid()) {
            invalidate(p);
            return false;
        }
        if (!preparation.lifecycle.interrupt()) return false;
        PREPARATIONS.remove(id, preparation);
        cancelWindup(preparation);
        AnimationEngine.interruptTechnique(p, preparation.cast.abilityId, "melee_recoil");
        return true;
    }

    /** Cancels a preparation when the owning player changes lifecycle or character epoch. */
    public static void invalidate(ServerPlayerEntity p) {
        UUID id = p.getUuid();
        cancelActiveHold(p);
        TechniqueHoldLifecycle holdLifecycle = HOLD_LIFECYCLES.get(id);
        if (holdLifecycle != null) holdLifecycle.invalidate();
        AnimationEngine.clearPlayer(p);
        Preparation preparation = PREPARATIONS.get(id);
        if (preparation == null || preparation.cast.player != p) return;
        PREPARATIONS.remove(id, preparation);
        if (preparation.lifecycle.invalidate()) cancelWindup(preparation);
    }

    public static void clear() {
        for (Preparation preparation : PREPARATIONS.values()) preparation.lifecycle.invalidate();
        for (TechniqueHoldLifecycle lifecycle : HOLD_LIFECYCLES.values()) lifecycle.invalidate();
        PREPARATIONS.clear();
        com.cursedtech.combat.TechniqueClashEngine.clearLines();
        HOLDS.clear();
        HOLD_LIFECYCLES.clear();
        serverTick = 0;
    }

    private static void discardPreparation(ServerPlayerEntity p, Cast cast) {
        Preparation preparation = PREPARATIONS.get(p.getUuid());
        if (preparation == null || preparation.cast != cast) return;
        PREPARATIONS.remove(p.getUuid(), preparation);
        if (preparation.lifecycle.invalidate()) cancelWindup(preparation);
    }

    private static void cancelWindup(Preparation preparation) {
        try {
            if (preparation.cast.accepted) AudioEngine.cancel(preparation.cast.player, preparation.cast.abilityId);
            removeWindup(preparation);
        } finally {
            if (preparation.cancel != null) {
                try { preparation.cancel.run(); }
                catch (Exception e) {
                    com.cursedtech.CursedTech.LOGGER.error("Technique {} cancellation failed", preparation.cast.abilityId, e);
                }
            }
        }
    }

    private static void removeWindup(Preparation preparation) {
        if (preparation.fxId != 0) Fx.remove(preparation.cast.world, preparation.fxId);
        if (preparation.visualId != 0) {
            Fx.remove(preparation.cast.world, preparation.visualId);
            preparation.visualId = 0;
        }
    }
}
