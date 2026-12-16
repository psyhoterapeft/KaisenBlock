package com.cursedtech.entity;

import com.cursedtech.Fx;
import com.cursedtech.registry.ModEntities;
import com.cursedtech.registry.ModAttachments;
import com.cursedtech.state.PlayerStates;
import com.cursedtech.test.DomainBarrierTests;
import com.cursedtech.vfx.VfxEngine;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;

public class JogoTests implements FabricGameTest {
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "ct_infinity")
    public void infinityContacts(TestContext ctx) {
        var w = ctx.getWorld();
        var boss = boss(ctx);
        var p = DomainBarrierTests.testSurvivalPlayer(ctx,boss.getPos().add(0,0,-2));
        try {
            p.setAttached(ModAttachments.CHARACTER, "gojo");
            var st=PlayerStates.get(p);
            st.reset(200);
            p.setInvulnerable(false);
            for (int i=0; i<65; i++) p.tick();
            p.timeUntilRegen=0;
            float hp=p.getHealth();
            var arrow=EntityType.ARROW.create(w);
            arrow.setOwner(boss);
            p.damage(w.getDamageSources().arrow(arrow,boss),4);
            ctx.assertTrue(st.energy==195 && p.getHealth()==hp, "arrow interception energy="+st.energy+" hp="+p.getHealth()+" creative="+p.isCreative());
            for(int kind=0;kind<=4;kind++) {
                float before=st.energy;
                var shot=TechniqueProjectileEntity.shoot(boss,kind,p.getPos(),new Vec3d(0,0,-1),1,1,10,20);
                if(kind==TechniqueProjectileEntity.RED || kind==TechniqueProjectileEntity.FIRE_ARROW)
                    shot.impact(w,p.getPos(),p);
                else shot.damageTarget(p,5);
                shot.discard();
                ctx.assertTrue(st.energy==before-5 && p.getHealth()==hp && !p.isOnFire(),
                    "interception kind="+kind+" energy="+st.energy+" hp="+p.getHealth());
            }
            float remaining=st.energy;
            ctx.assertTrue(com.cursedtech.Tech.hurtDomain(p,boss,1,false) && st.energy==remaining, "domain blocked");
            st.lock=5;
            p.timeUntilRegen=0;
            ctx.assertTrue(p.damage(w.getDamageSources().arrow(arrow,boss),2) && st.energy==remaining, "burnout ignored");
            st.lock=0;
            p.timeUntilRegen=0;
            st.energy=4;
            ctx.assertTrue(p.damage(w.getDamageSources().arrow(arrow,boss),2) && st.energy==4, "insufficient energy");
        } finally { w.removePlayer(p, Entity.RemovalReason.DISCARDED); }
        ctx.complete();
    }

    private static JogoEntity boss(TestContext ctx) {
        var boss = ctx.spawnEntity(ModEntities.JOGO, new BlockPos(4, 1, 6));
        boss.setAiDisabled(true);
        boss.setNoGravity(true);
        return boss;
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "ct_priority")
    public void warningSurvivesSlashFlood(TestContext ctx) {
        var world = ctx.getWorld();
        Vec3d site = ctx.getAbsolute(new Vec3d(4, 1, 4));
        for (int i = 0; i < 128; i++) {
            ctx.assertTrue(VfxEngine.admit(world, Fx.SLASH, 0), "slash flood did not reach the limit");
        }
        ctx.assertTrue(!VfxEngine.admit(world, Fx.SLASH, 0), "transient limit not reached");
        ctx.assertTrue(!VfxEngine.admit(world, Fx.ERUPTION_WARNING, 0), "server accepted a warning the client rejects: id=0");
        int[] ids = new int[VfxEngine.MAX_WARNINGS];
        try {
            for (int i = 0; i < ids.length; i++) {
                ids[i] = Fx.warning(world, Fx.ERUPTION_WARNING, site, 3.5f, 30);
                ctx.assertTrue(ids[i] != 0 && Fx.isWarningActive(world, ids[i]), "warning lost after slash flood");
            }
            ctx.assertTrue(Fx.warning(world, Fx.ERUPTION_WARNING, site, 3.5f, 30) == 0, "active warning cap exceeded");
        } finally {
            for (int id : ids) Fx.cancelWarning(world, id);
        }
        ctx.assertTrue(Fx.warning(world, Fx.ERUPTION_WARNING, site, 3.5f, 30) == 0, "cancel bypassed per-tick cap");
        ctx.assertTrue(VfxEngine.canReplace(Fx.INFINITY_IMPACT, Fx.SLASH, false), "critical contact lost");
        ctx.assertTrue(!VfxEngine.canReplace(Fx.SLASH, Fx.ERUPTION_WARNING, true), "warning evicted");
        ctx.assertTrue(!VfxEngine.canReplace(Fx.BOLTS, Fx.SLASH, true), "decoration evicted hit");
        ctx.assertTrue(VfxEngine.admit(ctx.getWorld(), Fx.REMOVE, 1), "cancellation dropped");
        ctx.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "ct_jogo_defenses")
    public void defensesAndSingleHit(TestContext ctx) {
        var boss = boss(ctx);
        var w = ctx.getWorld();
        var p = DomainBarrierTests.testSurvivalPlayer(ctx, boss.getPos().add(0,0,-2));
        try {
            p.setAttached(ModAttachments.CHARACTER, "yuji");
            var st = PlayerStates.get(p);
            st.reset(145);
            float hp = p.getHealth();
            st.parryWindow = 3;
            boss.strike(p);
            ctx.assertTrue(st.parryWindow==0 && !p.isOnFire() && p.getHealth()==hp, "parry failed");
            st.guardTicks = 5;
            boss.strike(p);
            ctx.assertTrue(st.energy<145 && !p.isOnFire() && p.getHealth()==hp, "guard failed");
            st.guardTicks = 0;
            p.setInvulnerable(true);
            boss.strike(p);
            ctx.assertTrue(!p.isOnFire() && p.getHealth()==hp, "invulnerability failed");
        } finally { w.removePlayer(p, Entity.RemovalReason.DISCARDED); }
        var cow = ctx.spawnEntity(EntityType.RAVAGER, new BlockPos(4,1,4));
        cow.setAiDisabled(true);
        cow.setNoGravity(true);
        var escaped = ctx.spawnEntity(EntityType.PIG, new BlockPos(3,1,4));
        escaped.setAiDisabled(true);
        escaped.setNoGravity(true);
        boss.eruption(w, cow);
        escaped.setPosition(cow.getPos().add(-2.7,0,-2.7));
        ctx.waitAndRun(31, () -> {
            ctx.assertTrue(cow.getHealth() == cow.getMaxHealth()-14 && cow.isOnFire(), "unexpected eruption damage: "+cow.getHealth());
            ctx.assertTrue(escaped.getHealth()==escaped.getMaxHealth() && !escaped.isOnFire(), "escaped hp="+escaped.getHealth()+" pos="+escaped.getPos()+" distance="+escaped.distanceTo(cow));
            ctx.complete();
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "ct_summons")
    public void summonsAreOwnedAndCapped(TestContext ctx) {
        var w = ctx.getWorld();
        var boss = boss(ctx);
        var outsider = ctx.spawnEntity(ModEntities.CURSED_SPIRIT, new BlockPos(5,1,5));
        boss.summon(w);
        boss.summon(w);
        var area = boss.getBoundingBox().expand(20);
        var own = w.getEntitiesByClass(CursedSpiritEntity.class, area, e -> e != outsider);
        ctx.assertTrue(own.size()==4, "wild mob consumed a slot");
        own.getFirst().discard();
        outsider.discard();
        boss.summon(w);
        ctx.assertTrue(w.getEntitiesByClass(CursedSpiritEntity.class, area, Entity::isAlive).size()==4, "three plus two exceeds cap");
        ctx.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "ct_dodge")
    public void eruptionDodge(TestContext ctx) {
        var boss = boss(ctx);
        var w = ctx.getWorld();
        var p = DomainBarrierTests.testSurvivalPlayer(ctx, boss.getPos().add(0,0,-2));
        p.setAttached(ModAttachments.CHARACTER, "yuji");
        PlayerStates.get(p).dodgeWindow = 40;
        float hp = p.getHealth();
        boss.eruption(w,p);
        ctx.waitAndRun(31, () -> {
            try {
                ctx.assertTrue(PlayerStates.get(p).dodgeWindow == 0, "dodge not consumed");
                ctx.assertTrue(!p.isOnFire() && p.getHealth()==hp && p.getVelocity().y<.1, "dodged eruption still landed");
            } finally { w.removePlayer(p, Entity.RemovalReason.DISCARDED); }
            ctx.complete();
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "ct_cancel")
    public void deathDuringWindup(TestContext ctx) {
        var boss = boss(ctx);
        var pig = ctx.spawnEntity(EntityType.PIG, new BlockPos(4,1,4));
        pig.setAiDisabled(true);
        pig.setNoGravity(true);
        boss.eruption(ctx.getWorld(),pig);
        ctx.waitAndRun(25, boss::kill);
        ctx.waitAndRun(31, () -> {
            ctx.assertTrue(pig.isAlive() && pig.getHealth()==pig.getMaxHealth() && !pig.isOnFire(), "dead boss struck");
            ctx.complete();
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "ct_jogo_actions")
    public void windupAndDeathExcludeSummonsAndFallback(TestContext ctx) {
        var world = ctx.getWorld();
        var boss = boss(ctx);
        var target = ctx.spawnEntity(EntityType.RAVAGER, new BlockPos(4,1,4));
        target.setAiDisabled(true);
        boss.setTarget(target);
        var area = boss.getBoundingBox().expand(12);
        boss.eruption(world, target);
        boss.summon(world);
        ctx.assertTrue(world.getEntitiesByClass(CursedSpiritEntity.class, area,
            e -> boss.getUuid().equals(e.summoner())).isEmpty(), "summons interrupted a committed windup");
        ctx.assertTrue(!boss.tryAttack(target), "melee interrupted a committed windup");
        boss.kill();
        boss.summon(world);
        ctx.assertTrue(world.getEntitiesByClass(CursedSpiritEntity.class, area,
            e -> boss.getUuid().equals(e.summoner())).isEmpty(), "dead boss created a summon");
        ctx.assertTrue(world.getEntitiesByClass(TechniqueProjectileEntity.class, area,
            e -> e.getOwner() == boss).isEmpty(), "invalid action fell back to a volley");
        ctx.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "ct_jogo_stale")
    public void discardedTargetCannotArmEruption(TestContext ctx) {
        var boss = boss(ctx);
        var target = ctx.spawnEntity(EntityType.PIG, new BlockPos(4,1,4));
        var witness = ctx.spawnEntity(EntityType.PIG, new BlockPos(3,1,4));
        witness.setAiDisabled(true);
        witness.setNoGravity(true);
        target.discard();
        boss.eruption(ctx.getWorld(), target);
        ctx.waitAndRun(31, () -> {
            ctx.assertTrue(witness.getHealth() == witness.getMaxHealth() && !witness.isOnFire(),
                "a stale target armed an eruption beside an unrelated mob");
            ctx.complete();
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "ct_jogo_barrier")
    public void closedBarrierBetweenCastAndImpact(TestContext ctx) {
        var world = ctx.getWorld();
        var boss = boss(ctx);
        var target = ctx.spawnEntity(EntityType.RAVAGER, new BlockPos(4,1,4));
        target.setAiDisabled(true);
        target.setNoGravity(true);
        var caster = net.fabricmc.fabric.api.entity.FakePlayer.get(world);
        var c = target.getPos().add(0, 0, -18);
        caster.refreshPositionAndAngles(c.x, c.y, c.z, 0, 0);
        boss.eruption(world, target);
        var domain = com.cursedtech.domain.DomainManager.open(caster,
            com.cursedtech.domain.DomainManager.Type.VOID, false);
        ctx.waitAndRun(31, () -> {
            try {
                ctx.assertTrue(domain != null && domain.isActive() && domain.isTrapped(target)
                    && !domain.isTrapped(boss), "barrier did not separate the fighters");
                ctx.assertTrue(target.getHealth() == target.getMaxHealth() && !target.isOnFire(),
                    "eruption travelled through a new barrier");
                ctx.assertTrue(!boss.tryAttack(target) && target.getHealth() == target.getMaxHealth(),
                    "melee reached through the barrier");
            } finally {
                if (domain != null) com.cursedtech.domain.DomainManager.close(domain, false);
            }
            ctx.complete();
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "ct_jogo_ownership")
    public void twoBossesKeepIndependentSlotsAcrossNbt(TestContext ctx) {
        var w = ctx.getWorld();
        var first = boss(ctx);
        var second = boss(ctx);
        second.setPosition(first.getPos().add(1, 0, 0));
        var target = ctx.spawnEntity(EntityType.RAVAGER, new BlockPos(4,1,4));
        target.setAiDisabled(true);
        target.setNoGravity(true);
        first.setTarget(target);
        var area = first.getBoundingBox().expand(12);
        var wild = ctx.spawnEntity(ModEntities.CURSED_SPIRIT, new BlockPos(5,1,4));
        wild.setAiDisabled(true);
        wild.setNoGravity(true);
        for (int i = 0; i < 2; i++) {
            first.summon(w);
            second.summon(w);
        }
        var state = new net.minecraft.nbt.NbtCompound();
        first.writeCustomDataToNbt(state);
        first.readCustomDataFromNbt(state);
        first.summon(w);
        var own = w.getEntitiesByClass(CursedSpiritEntity.class, area,
            e -> first.getUuid().equals(e.summoner()));
        var other = w.getEntitiesByClass(CursedSpiritEntity.class, area, e -> second.getUuid().equals(e.summoner()));
        for (var group : java.util.List.of(own, other)) for (var spirit : group) {
            spirit.setAiDisabled(true);
            spirit.setNoGravity(true);
        }
        ctx.assertTrue(own.size() == 4 && other.size() == 4 && wild.summoner() == null,
            "NBT roundtrip shared or lost a summon slot");
        ctx.assertTrue(w.getEntitiesByClass(TechniqueProjectileEntity.class, area,
            e -> e.getOwner() == first).size() == 3, "full roster should yield one, not two, fallback volleys");
        // A loaded neighbour across a chunk boundary may not receive another entity tick.
        // Discard must not leave the original UUIDs active until then.
        first.discard();
        ctx.assertTrue(own.stream().noneMatch(Entity::isAlive), "owner discard waited for a future spirit tick");
        ctx.waitAndRun(3, () -> {
            ctx.assertTrue(own.stream().noneMatch(Entity::isAlive), "an orphaned spirit became active again");
            ctx.assertTrue(wild.isAlive() && wild.summoner() == null, "unrelated wild spirit was removed");
            ctx.assertTrue(other.stream().allMatch(e -> e.isAlive() && w.getEntity(e.getUuid()) == e
                && second.getUuid().equals(e.summoner())), "second owner's original four spirits were lost");
            second.kill();
            ctx.assertTrue(other.stream().noneMatch(Entity::isAlive) && wild.isAlive(),
                "owner death did not immediately clear exactly its own loaded slots");
            ctx.complete();
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "ct_jogo_selection")
    public void phasesNeverRepeatOrSkipPrerequisites(TestContext ctx) {
        var boss = boss(ctx);
        ctx.assertTrue(boss.phase() == 1, "wrong initial phase");
        for (int phase = 1; phase <= 3; phase++) {
            boss.setHealth(phase == 1 ? 250 : phase == 2 ? 160 : 90);
            ctx.assertTrue(boss.phase() == phase, "wrong health threshold " + phase);
            for (var previous : JogoBattle.Move.values()) {
                for (int roll = 0; roll < 10; roll++) {
                    var attack = JogoBattle.choose(phase, previous, roll, false, false);
                    ctx.assertTrue(attack != previous && attack != JogoBattle.Move.SUMMON
                        && attack != JogoBattle.Move.METEOR, "repeat, unavailable summon, or meteor on cooldown");
                    ctx.assertTrue(phase > 1 || attack != JogoBattle.Move.SWARM, "swarm during first phase");
                }
            }
        }
        ctx.assertTrue(JogoBattle.choose(3, JogoBattle.Move.VOLLEY, 0, true, true) == JogoBattle.Move.METEOR,
            "meteor never selected with open sky");
        ctx.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "ct_jogo_meteor", tickLimit = 85)
    public void meteorHasOneImpactOnItsMarkedSite(TestContext ctx) {
        var world = ctx.getWorld();
        var boss = boss(ctx);
        boss.setHealth(90);
        var target = ctx.spawnEntity(EntityType.RAVAGER, new BlockPos(4,1,4));
        target.setAiDisabled(true);
        target.setNoGravity(true);
        var evader = ctx.spawnEntity(EntityType.PIG, new BlockPos(2,1,4));
        evader.setAiDisabled(true);
        evader.setNoGravity(true);
        boss.meteor(world, target);
        ctx.assertTrue(!boss.tryAttack(target), "melee overlapped meteor");
        ctx.waitAndRun(35, () -> evader.setPosition(target.getPos().add(9,0,0)));
        ctx.waitAndRun(49, () -> ctx.assertTrue(target.getHealth() == target.getMaxHealth() && !target.isOnFire(),
            "meteor landed before telegraph finished"));
        ctx.waitAndRun(51, () -> {
            ctx.assertTrue(target.getHealth() == target.getMaxHealth() - 24 && target.isOnFire(),
                "meteor expected one impact, got health " + target.getHealth());
            ctx.assertTrue(evader.getHealth() == evader.getMaxHealth() && !evader.isOnFire(), "meteor followed an evader");
            ctx.complete();
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "ct_jogo_meteor_cancel", tickLimit = 85)
    public void meteorOverBudgetAndOwnerDeathAreHarmless(TestContext ctx) {
        var world = ctx.getWorld();
        var target = ctx.spawnEntity(EntityType.PIG, new BlockPos(4,1,4));
        target.setAiDisabled(true);
        target.setNoGravity(true);
        var first = boss(ctx);
        var second = boss(ctx);
        var third = boss(ctx);
        for (var caster : new JogoEntity[]{first, second, third}) {
            caster.setHealth(80);
            caster.meteor(world, target);
        }
        ctx.waitAndRun(25, () -> {
            first.kill();
            second.discard();
        });
        ctx.waitAndRun(51, () -> {
            ctx.assertTrue(target.isAlive() && target.getHealth() == target.getMaxHealth() && !target.isOnFire(),
                "a cancelled or unmarked meteor landed");
            ctx.complete();
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "ct_jogo_swarm", tickLimit = 85)
    public void swarmHoversCanBeStruckAndExpires(TestContext ctx) {
        var world = ctx.getWorld();
        var boss = boss(ctx);
        boss.setHealth(140);
        var target = ctx.spawnEntity(EntityType.RAVAGER, new BlockPos(4,1,1));
        target.setNoGravity(true);
        target.setAiDisabled(true);
        boss.swarm(world, target);
        var insects = world.getEntitiesByClass(EmberInsectEntity.class, boss.getBoundingBox().expand(8),
            insect -> insect.getOwner() == boss);
        ctx.assertTrue(insects.size() == 3 && insects.stream().noneMatch(Entity::shouldSave), "wrong swarm size or persistent entity");
        ctx.waitAndRun(8, () -> {
            ctx.assertTrue(insects.stream().allMatch(e -> e.isAlive() && e.squaredDistanceTo(boss) < 15)
                && target.getHealth() == target.getMaxHealth(), "insects skipped formation");
            var intercepted = insects.getFirst();
            ctx.assertTrue(intercepted.canHit() && intercepted.damage(world.getDamageSources().mobAttack(target), 1)
                && !intercepted.isAlive(), "swatting an insect had no effect");
        });
        ctx.waitAndRun(30, () -> {
            ctx.assertTrue(target.getHealth() < target.getMaxHealth(), "remaining insects did not attack");
            ctx.assertTrue(insects.stream().noneMatch(Entity::isAlive), "contact left stale insects");
            ctx.complete();
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "ct_jogo_swarm_death")
    public void lostCasterCancelsHover(TestContext ctx) {
        var world = ctx.getWorld();
        var boss = boss(ctx);
        boss.setHealth(140);
        var target = ctx.spawnEntity(EntityType.PIG, new BlockPos(4,1,1));
        boss.swarm(world, target);
        var insects = world.getEntitiesByClass(EmberInsectEntity.class, boss.getBoundingBox().expand(8),
            insect -> insect.getOwner() == boss);
        ctx.assertTrue(insects.size() == 3, "missing insects");
        ctx.waitAndRun(4, boss::kill);
        ctx.waitAndRun(20, () -> {
            ctx.assertTrue(insects.stream().noneMatch(Entity::isAlive) && target.isAlive() && !target.isOnFire(),
                "orphan swarm survived");
            ctx.complete();
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "ct_jogo_pair", tickLimit = 95)
    public void secondEruptionHasAFreshWarning(TestContext ctx) {
        var world = ctx.getWorld();
        var boss = boss(ctx);
        boss.setHealth(140);
        var target = ctx.spawnEntity(EntityType.RAVAGER, new BlockPos(4,1,1));
        target.setNoGravity(true);
        target.setAiDisabled(true);
        boss.eruption(world, target);
        ctx.waitAndRun(10, () -> target.setPosition(target.getPos().add(0,0,4)));
        ctx.waitAndRun(69, () -> ctx.assertTrue(target.getHealth() == target.getMaxHealth() && !target.isOnFire(),
            "first site chased target or second warning was too brief"));
        ctx.waitAndRun(74, () -> {
            ctx.assertTrue(target.getHealth() == target.getMaxHealth()-14 && target.isOnFire(),
                "follow-up did not use a new site and single contact, hp=" + target.getHealth());
            ctx.complete();
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "ct_coffin_barrier", tickLimit = 85)
    public void coffinHeatRespectsSimpleDomainAndDeath(TestContext ctx) {
        var world = ctx.getWorld();
        var boss = boss(ctx);
        boss.setHealth(80);
        // Keep both probes in the already tickable structure column; no chunk edge offset.
        Vec3d anchor = boss.getPos();
        var victim = ctx.spawnEntity(EntityType.PIG, new BlockPos(4,1,6));
        victim.setAiDisabled(true);
        victim.setNoGravity(true);
        victim.setPosition(anchor.add(.15, 2, .15));
        var player = DomainBarrierTests.testSurvivalPlayer(ctx, anchor.add(.15, 3.8, .15));
        player.setNoGravity(true);
        var protection = PlayerStates.get(player);
        protection.simpleDomainCenter = player.getPos();
        protection.simpleDomainTicks = 80;
        var d = com.cursedtech.domain.DomainManager.openCoffin(boss, anchor);
        ctx.assertTrue(d != null && d.type().ordinal() == com.cursedtech.domain.CoffinRules.TYPE_ID
            && d.contains(victim) && d.isTrapped(player), "boss-owned closed barrier failed to capture occupants");
        try {
            ctx.assertTrue(com.cursedtech.domain.DomainManager.blockProjectile(world, anchor, anchor.add(28,0,0), boss, 0)
                && !com.cursedtech.domain.DomainManager.canMoveTo(player, anchor.add(22,0,0)),
                "Simple Domain incorrectly bypassed the closed shell");
            ctx.assertTrue(!com.cursedtech.domain.DomainEngine.sureHitApplies(d, victim),
                "Coffin hurt targets during ignition");
        } catch (RuntimeException | AssertionError failure) {
            com.cursedtech.domain.DomainManager.close(d, false);
            world.removePlayer(player, Entity.RemovalReason.DISCARDED);
            throw failure;
        }
        ctx.waitAndRun(30, () -> ctx.assertTrue(victim.getHealth() == victim.getMaxHealth(), "early heat pulse"));
        ctx.waitAndRun(35, () -> {
            try {
                ctx.assertTrue(victim.getHealth() == victim.getMaxHealth() - 2.5f,
                    "first heat pulse did not use one shared hit");
                ctx.assertTrue(player.getHealth() == player.getMaxHealth() && protection.simpleDomainRippleCooldown > 0,
                    "Simple Domain did not counter the heat");
                boss.discard();
                ctx.assertTrue(!d.isActive() && !com.cursedtech.domain.DomainManager.isTrapped(player),
                    "discarded owner left a phantom domain");
            } finally {
                com.cursedtech.domain.DomainManager.close(d, false);
                world.removePlayer(player, Entity.RemovalReason.DISCARDED);
            }
            ctx.complete();
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "ct_coffin_clash", tickLimit = 85)
    public void coffinContestsShrineAndSupportsBreakableBarrier(TestContext ctx) {
        var world = ctx.getWorld();
        var boss = boss(ctx);
        boss.setHealth(80);
        Vec3d anchor = boss.getPos().add(0,35,0);
        boss.setPosition(anchor);
        var caster = net.fabricmc.fabric.api.entity.FakePlayer.get(world,
            new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "coffin-rival"));
        caster.setPosition(anchor.add(0, 0, 5));
        var victim = ctx.spawnEntity(EntityType.PIG, new BlockPos(4, 1, 6));
        victim.setAiDisabled(true);
        victim.setNoGravity(true);
        victim.setPosition(anchor.add(0, 2.7, 0));
        var coffin = com.cursedtech.domain.DomainManager.openCoffin(boss, anchor);
        var shrine = com.cursedtech.domain.DomainManager.open(caster, com.cursedtech.domain.DomainManager.Type.SHRINE, true);
        ctx.waitAndRun(35, () -> {
            try {
                ctx.assertTrue(coffin != null && shrine != null && coffin.isActive() && coffin.isTrapped(victim) && coffin.hpFraction() < 1f
                    && !com.cursedtech.domain.DomainEngine.sureHitApplies(coffin, victim)
                    && !com.cursedtech.domain.DomainEngine.sureHitApplies(shrine, victim)
                    && victim.getHealth() == victim.getMaxHealth(), "closed/open clash damaged both sides of the overlap");
                Vec3d cut = anchor.add(coffin.radius(), 0, 0);
                ctx.assertTrue(com.cursedtech.domain.DomainManager.hitBarrier(coffin, cut, 0f, caster, true)
                    && !coffin.isActive() && shrine.isActive()
                    && com.cursedtech.domain.DomainEngine.sureHitApplies(shrine, victim),
                    "piercing the Coffin failed to release only its own barrier");
            } finally {
                com.cursedtech.domain.DomainManager.close(coffin, false);
                com.cursedtech.domain.DomainManager.close(shrine, false);
                victim.discard();
            }
            ctx.complete();
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "ct_coffin_cast_cancel", tickLimit = 75)
    public void coffinRetainsWarningSiteAndCancelsAfterEscape(TestContext ctx) {
        var world = ctx.getWorld();
        var boss = boss(ctx);
        boss.setHealth(80);
        var target = ctx.spawnEntity(EntityType.PIG, new BlockPos(4,1,4));
        target.setAiDisabled(true);
        target.setNoGravity(true);
        Vec3d anchor = boss.getPos();
        boss.coffin(world, target);
        ctx.assertTrue(!boss.tryAttack(target)
            && !com.cursedtech.domain.DomainManager.hasDomain(boss.getUuid()), "Coffin appeared before its warning");
        ctx.waitAndRun(15, () -> target.setPosition(anchor.add(0, 22, 0)));
        ctx.waitAndRun(40, () -> {
            ctx.assertTrue(!com.cursedtech.domain.DomainManager.hasDomain(boss.getUuid()),
                "cast followed the fleeing target or closed an empty ring");
            boss.discard();
            target.discard();
            ctx.complete();
        });
    }
}
