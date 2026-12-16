package com.cursedtech.test;

import com.cursedtech.Fx;
import com.cursedtech.ability.Characters;
import com.cursedtech.ability.TechniqueEngine;
import com.cursedtech.combat.CombatActions;
import com.cursedtech.config.ModConfig;
import com.cursedtech.domain.BriefVoidRules;
import com.cursedtech.domain.DomainManager;
import com.cursedtech.domain.DomainManager.Type;
import com.cursedtech.entity.TechniqueProjectileEntity;
import com.cursedtech.net.TechniqueHoldPayload;
import com.cursedtech.registry.ModAttachments;
import com.cursedtech.state.PlayerStates;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

import java.lang.reflect.ParameterizedType;
import java.util.ArrayList;
import java.util.Map;
import java.util.UUID;
import java.util.List;

public final class TechniqueVariantsTests implements FabricGameTest {
    private static Vec3d site(TestContext ctx) {
        // Gametest origins are randomized. Keep live collision fixtures in the template's forced chunk.
        var pos = ctx.getAbsolutePos(BlockPos.ORIGIN);
        return new Vec3d((pos.getX() & ~15) + 5.5, pos.getY() + 38.5, (pos.getZ() & ~15) + 4.5);
    }

    private static ServerPlayerEntity player(TestContext ctx, Vec3d pos, String id) {
        var p = DomainBarrierTests.testSurvivalPlayer(ctx, pos);
        p.setAttached(ModAttachments.CHARACTER, id);
        PlayerStates.get(p).reset(220);
        for (int i = 0; i < 65; i++) p.tick();
        p.setInvulnerable(false);
        p.timeUntilRegen = 0;
        p.refreshPositionAndAngles(pos.x, pos.y, pos.z, 0, 0);
        return p;
    }

    private static <T extends MobEntity> T mob(TestContext ctx, EntityType<T> type, Vec3d pos) {
        var w = ctx.getWorld();
        T animal = type.create(w);
        animal.setAiDisabled(true);
        animal.setNoGravity(true);
        animal.setPosition(pos);
        ctx.assertTrue(w.shouldTickEntity(animal.getBlockPos()) && w.spawnEntity(animal), "entity fixture not tickable");
        return animal;
    }

    private static void remove(ServerPlayerEntity p) {
        TechniqueEngine.invalidate(p);
        DomainManager.closeFor(p.getUuid());
        p.getServerWorld().removePlayer(p, Entity.RemovalReason.DISCARDED);
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "ct_void_alternate")
    public void crouchedVoidHasFourTicksOnePulseAndSharesCooldown(TestContext ctx) {
        var w = ctx.getWorld();
        var c = site(ctx);
        var caster = player(ctx, c, "gojo");
        var protectedPlayer = player(ctx, c.add(4, 0, 0), "yuji");
        var victim = mob(ctx, EntityType.PIG, c.add(0, 0, 4));
        var witness = new DomainBarrierTests.ShrineObserver(caster);
        var state = PlayerStates.get(caster);
        var server = w.getServer();
        boolean oldPvp = server.isPvpEnabled();
        server.setPvpEnabled(true);
        CombatActions.activate(protectedPlayer, CombatActions.SIMPLE_DOMAIN);
        protectedPlayer.timeUntilRegen = 0;
        float protectedHp = protectedPlayer.getHealth(), victimHp = victim.getHealth(), energy = state.energy;
        boolean protectedInitially = CombatActions.simpleDomainProtects(protectedPlayer);
        int slot = Characters.GOJO.abilities().size() - 1;
        int normalCooldown = Characters.GOJO.abilities().get(slot).cooldown();
        caster.setSneaking(true);
        PlayerStates.cast(caster, slot);
        boolean accepted = Math.abs(state.energy - (energy - BriefVoidRules.COST)) < .001
            && state.cooldowns[slot] == normalCooldown && !DomainManager.hasDomain(caster.getUuid());
        List<Integer> observed = new ArrayList<>();
        long[] opened = {Long.MIN_VALUE};
        long start = w.getTime();
        boolean[] geometry = {true, false};
        for (int i = 1; i <= BriefVoidRules.STARTUP_TICKS + BriefVoidRules.ACTIVE_TICKS + 3; i++)
            ctx.waitAndRun(i, () -> {
                for (var domain : DomainManager.active()) if (domain.type() == Type.VOID && domain.center().equals(c)) {
                    if (opened[0] == Long.MIN_VALUE) opened[0] = w.getTime();
                    observed.add(domain.remaining());
                    geometry[1] |= victim.hasStatusEffect(StatusEffects.SLOWNESS);
                    geometry[0] &= domain.radius() == BriefVoidRules.RADIUS && domain.duration() == BriefVoidRules.ACTIVE_TICKS
                        && domain.isTrapped(victim) && domain.isTrapped(protectedPlayer);
                }
            });
        ctx.waitAndRun(BriefVoidRules.STARTUP_TICKS + BriefVoidRules.ACTIVE_TICKS + 4, () -> {
            try {
                ctx.assertTrue(accepted && opened[0] - start >= BriefVoidRules.STARTUP_TICKS, "brief cast did not spend 110 CE or had no tell");
                ctx.assertTrue(geometry[0] && observed.equals(List.of(4,3,2,1)) && !DomainManager.hasDomain(caster.getUuid()),
                    "wrong live duration, extent, membership or cleanup: " + observed);
                ctx.assertTrue(Math.abs(victimHp - victim.getHealth() - BriefVoidRules.PULSE_DAMAGE) < .001 && geometry[1],
                    "actual one-pulse health/debuff missing: " + (victimHp - victim.getHealth()));
                ctx.assertTrue(protectedInitially && protectedPlayer.getHealth() == protectedHp
                    && !protectedPlayer.hasStatusEffect(StatusEffects.SLOWNESS) && !DomainManager.movementLocked(protectedPlayer),
                    "Simple Domain did not block the short Void");
                var starts = witness.visuals.stream().filter(f -> f.type() == Fx.DOME).toList();
                ctx.assertTrue(starts.size() == 1 && starts.getFirst().duration() == 4 && starts.getFirst().scale() == 11,
                    "short DOME replay/dimensions");
                int id = starts.getFirst().id();
                ctx.assertTrue(witness.visuals.stream().filter(f -> f.id() == id && f.type() == Fx.DOMAIN_PULSE).count() == 1
                    && witness.visuals.stream().filter(f -> f.id() == id && f.type() == Fx.REMOVE).count() == 1,
                    "expected one authoritative pulse and one close packet");
                if (ModConfig.get().burnoutTicks > 0) ctx.assertTrue(state.lock > 0, "ended without configured burnout");
                // Remove other rejection reasons; the normal cast is still barred by the exact same slot cooldown.
                state.lock = state.castRecovery = 0;
                caster.setSneaking(false);
                state.energy = 220;
                PlayerStates.cast(caster, slot);
                ctx.assertTrue(state.cooldowns[slot] >= normalCooldown - 18 && state.energy == 220
                    && !DomainManager.hasDomain(caster.getUuid()), "normal Void bypassed common cooldown");
                System.out.printf("CT_VOID_BURST ticks=%s pulse=%.0f protected=true%n", observed, victimHp - victim.getHealth());
            } finally {
                server.setPvpEnabled(oldPvp);
                victim.discard();
                remove(protectedPlayer);
                remove(caster);
            }
            ctx.complete();
        });
    }

    /**
     * Test-only loopback identity, without joining a real client or the network tick list.
     * Match the typed UUID->player map instead of depending on a mapped field name.
     */
    @SuppressWarnings("unchecked")
    private static Runnable registerHoldSender(TestContext ctx, ServerPlayerEntity player) {
        var manager = player.getServer().getPlayerManager();
        try {
            var owner = net.minecraft.server.PlayerManager.class;
            for (var field : owner.getDeclaredFields()) {
                if (!(field.getGenericType() instanceof ParameterizedType type) || type.getRawType() != Map.class) continue;
                var parameters = type.getActualTypeArguments();
                if (parameters[0] != UUID.class || parameters[1] != ServerPlayerEntity.class) continue;
                field.setAccessible(true);
                var index = (Map<UUID, ServerPlayerEntity>) field.get(manager);
                UUID id = player.getUuid();
                ctx.assertTrue(index.putIfAbsent(id, player) == null, "duplicate synthetic player");
                ctx.assertTrue(manager.getPlayer(id) == player, "network hold sender not recognized");
                return () -> index.remove(id, player);
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Could not register test-only hold sender", e);
        }
        throw new IllegalStateException("PlayerManager UUID index unavailable");
    }

    private static void hold(ServerPlayerEntity p, int action, int request) {
        TechniqueEngine.handleHold(p, new TechniqueHoldPayload(action, 2, request, false));
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "ct_furnace_gate")
    public void furnaceRequiresActualContactsAndConsumesAtLaunch(TestContext ctx) {
        var w = ctx.getWorld();
        var c = site(ctx);
        var caster = player(ctx, c, "sukuna");
        var target = mob(ctx, EntityType.RAVAGER, c.add(0, 0, 4));
        var state = PlayerStates.get(caster);
        var unregister = registerHoldSender(ctx, caster);
        int firstContact = Characters.SUKUNA.abilities().get(0).recovery() + 2;
        int secondContact = firstContact + Characters.SUKUNA.abilities().get(1).recovery() + 2;
        float damageStart = target.getHealth();
        float cost = Characters.SUKUNA.abilities().get(2).cost();
        boolean[] facts = new boolean[9];
        float before = state.energy;
        hold(caster, TechniqueHoldPayload.START, 1);
        facts[0] = state.energy == before && state.cooldowns[2] == 0;
        PlayerStates.cast(caster, 0);
        ctx.waitAndRun(firstContact, () -> {
            facts[1] = target.getHealth() < damageStart;
            facts[2] = !state.furnace.ready(w.getTime());
            // Fake GameTest players are not in the server PlayerManager's cooldown loop.
            state.castRecovery = 0;
            float one = state.energy;
            hold(caster, TechniqueHoldPayload.START, 2);
            facts[3] = state.energy == one && state.cooldowns[2] == 0;
            target.setPosition(c.add(0, 0, 4));
            target.setVelocity(Vec3d.ZERO);
            target.timeUntilRegen = 0;
            PlayerStates.cast(caster, 1);
        });
        ctx.waitAndRun(secondContact, () -> {
            facts[4] = state.furnace.ready(w.getTime()) && state.cooldowns[1] > 0;
            state.castRecovery = 0;
            float empty = state.energy;
            hold(caster, TechniqueHoldPayload.START, 3);
            facts[5] = Math.abs(state.energy - (empty - cost)) < .001 && state.cooldowns[2] == 0;
            hold(caster, TechniqueHoldPayload.RELEASE, 3);
            facts[6] = Math.abs(state.energy - empty) < .001 && state.furnace.ready(w.getTime()) && state.cooldowns[2] == 0;
            hold(caster, TechniqueHoldPayload.START, 4);
            facts[7] = Math.abs(state.energy - (empty - cost)) < .001;
        });
        ctx.waitAndRun(secondContact + 13, () -> {
            try {
                var box = Box.of(c, 9, 6, 9);
                float reserved = state.energy;
                hold(caster, TechniqueHoldPayload.RELEASE, 4);
                var arrows = w.getEntitiesByClass(TechniqueProjectileEntity.class, box, e ->
                    e.getOwner() == caster && e.getKind() == TechniqueProjectileEntity.FIRE_ARROW);
                facts[8] = arrows.size() == 1 && !state.furnace.ready(w.getTime())
                    && Math.abs(state.energy - reserved) < .001 && state.cooldowns[2] > 0;
                for (Entity arrow : arrows) arrow.discard();
                for (int i = 0; i < facts.length; i++) ctx.assertTrue(facts[i],
                    "Furnace normal flow failed gate/contact/reservation stage " + i + " " + java.util.Arrays.toString(facts));
                System.out.printf("CT_FURNACE primers=2 launch=1 reserve=%.0f cancelledRefund=true%n", cost);
            } finally {
                unregister.run();
                target.discard();
                remove(caster);
            }
            ctx.complete();
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "ct_furnace_shrine_token")
    public void furnaceShrineTokenUsesCurrentOwnerAndExactRadius(TestContext ctx) {
        var w = ctx.getWorld();
        var c = site(ctx);
        var caster = player(ctx, c, "sukuna");
        var stranger = player(ctx, c.add(0, 0, 2), "sukuna");
        try {
            var domain = DomainManager.open(caster, Type.SHRINE, true);
            ctx.assertTrue(domain != null && !domain.type().hasBarrier && domain.radius() == 28, "open Shrine radius changed");
            int id = DomainManager.ownShrineAt(caster, c.add(28,0,0));
            ctx.assertTrue(id != 0 && DomainManager.ownShrineAt(caster, c.add(28.001,0,0)) == 0
                && DomainManager.ownShrineAt(stranger, c) == 0, "wrong boundary or inherited another player's Shrine");
            caster.setPosition(c.add(0, 0, 28.1));
            ctx.assertTrue(DomainManager.ownShrineAt(caster, c) == 0, "caster outside shrine still receives bonus");
            caster.setPosition(c);
            DomainManager.close(domain, false);
            ctx.assertTrue(DomainManager.ownShrineAt(caster, c) == 0, "closed Shrine kept bonus");
            var second = DomainManager.open(caster, Type.SHRINE, true);
            int next = DomainManager.ownShrineAt(caster, c);
            ctx.assertTrue(second != null && next != 0 && next != id, "old shot could use new Shrine");
        } finally { remove(stranger); remove(caster); }
        ctx.complete();
    }

    private static void relay(TestContext ctx, int slot, boolean max, int releaseTick, boolean damage, String name) {
        var world=ctx.getWorld(); var srv=world.getServer(); var pvp=srv.isPvpEnabled(); srv.setPvpEnabled(true);
        var c=site(ctx); var caster=player(ctx,c,"gojo");
        var target=player(ctx,c.add(0,0,6),"sukuna");
        var hp=target.getHealth();
        var state=PlayerStates.get(caster);
        var energy=state.energy;
        var unreg=registerHoldSender(ctx,caster);
        TechniqueEngine.handleHold(caster,new TechniqueHoldPayload(TechniqueHoldPayload.START,slot,1,max));
        float afterStart=state.energy;
        if (releaseTick>0) ctx.waitAndRun(releaseTick,()->TechniqueEngine.handleHold(caster,new TechniqueHoldPayload(TechniqueHoldPayload.RELEASE,slot,1,max)));
        ctx.waitAndRun(42,()->{
            try {
                System.out.printf("CT_DAMAGE_RELAY %s HP %.2f->%.2f CE %.2f -> %.2f -> %.2f CD %d%n",name,hp,target.getHealth(),energy,afterStart,state.energy,state.cooldowns[slot]);
                ctx.assertTrue(afterStart<energy,"start denied "+name);
                ctx.assertTrue((hp>target.getHealth())==damage,"wrong damage "+name);
                ctx.assertTrue((state.cooldowns[slot]>0)==damage,"invalid cooldown "+name);
                if(!damage) ctx.assertTrue(Math.abs(energy-state.energy)<.001f, "cost not refunded "+name);
            } finally {unreg.run();srv.setPvpEnabled(pvp);remove(target);remove(caster);}
            ctx.complete();
        });
    }
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "ct_gojo_redShort")
    public void redShort(TestContext ctx) { relay(ctx, 1, false, 3, false, "redShort"); }
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "ct_gojo_redPartial")
    public void redPartial(TestContext ctx) { relay(ctx, 1, false, 8, true, "redPartial"); }
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "ct_gojo_redFull")
    public void redFull(TestContext ctx) { relay(ctx, 1, false, 0, true, "redFull"); }
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "ct_gojo_redMax")
    public void redMax(TestContext ctx) { relay(ctx, 1, true, 0, true, "redMax"); }
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "ct_gojo_purplePartial")
    public void purplePartial(TestContext ctx) { relay(ctx, 2, false, 18, true, "purplePartial"); }
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "ct_gojo_purpleMax")
    public void purpleMax(TestContext ctx) { relay(ctx, 2, true, 0, true, "purpleMax"); }
}
