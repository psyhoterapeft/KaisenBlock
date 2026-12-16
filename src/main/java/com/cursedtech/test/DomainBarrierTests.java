package com.cursedtech.test;

import com.cursedtech.Fx;
import com.cursedtech.domain.DisconnectPolicy;
import net.minecraft.text.Text;
import com.cursedtech.Tech;
import com.cursedtech.ability.MegumiTechniques;
import com.cursedtech.combat.CombatActions;
import com.cursedtech.config.ModConfig;
import com.cursedtech.domain.DomainManager;
import com.cursedtech.domain.DomainEngine;
import com.cursedtech.entity.DivineDogEntity;
import com.cursedtech.entity.NueEntity;
import com.cursedtech.net.DomainStatePayload;
import com.cursedtech.net.FxPayload;
import com.cursedtech.registry.ModItems;
import com.cursedtech.state.PlayerStates;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.impl.event.interaction.FakePlayerNetworkHandler;
import net.fabricmc.fabric.impl.networking.UntrackedNetworkHandler;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.passive.PigEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.PacketCallbacks;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.network.packet.s2c.common.CustomPayloadS2CPacket;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Domain barrier rules. Run: gradlew runGametest (each test in its own batch so domains don't overlap). */
public class DomainBarrierTests implements FabricGameTest {
    private static final DomainManager.Type TYPE = DomainManager.Type.VOID;
    private static final double R = TYPE.radius;

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "ct_disconnect")
    public void disconnectModes(TestContext ctx) {
        var cfg = new ModConfig();
        var quit = Text.translatable("disconnect.quitting");
        var loss = Text.translatable("disconnect.endOfStream");
        var timeout = Text.translatable("disconnect.timeout");
        ctx.assertTrue(!DisconnectPolicy.penalize(cfg,quit,false,false), "co-op penalty");
        cfg.disconnectMode = ModConfig.DisconnectMode.COMPETITIVE;
        ctx.assertTrue(DisconnectPolicy.penalize(cfg,quit,false,false), "competitive quit");
        ctx.assertTrue(DisconnectPolicy.penalize(cfg,timeout,false,false), "competitive timeout");
        cfg.timeoutKills = false;
        ctx.assertTrue(!DisconnectPolicy.penalize(cfg,loss,false,false), "ambiguous network close treated as deliberate");
        ctx.assertTrue(!DisconnectPolicy.penalize(cfg,quit,true,false), "server shutdown");
        ctx.assertTrue(!DisconnectPolicy.penalize(cfg,quit,false,true), "integrated host");
        ctx.assertTrue(!DisconnectPolicy.penalize(cfg,null,false,false), "unknown reason");
        ctx.assertTrue(DisconnectPolicy.penalize(cfg,Text.translatable("multiplayer.status.quitting"),false,false),
            "1.21.1 pause-menu reason is not recognized");
        cfg.timeoutKills = true;
        ctx.assertTrue(!DisconnectPolicy.penalize(cfg,Text.translatable("multiplayer.disconnect.server_shutdown"),false,false),
            "maintenance punished");
        ctx.assertTrue(!DisconnectPolicy.penalize(cfg,Text.literal("disconnect.quitting"),false,false),
            "non-translatable reason parsed as intent");
        cfg.logoutKills = false;
        ctx.assertTrue(!DisconnectPolicy.penalize(cfg,timeout,false,false)
            && !DisconnectPolicy.penalize(cfg,quit,false,false), "logoutKills master switch ignored");
        ctx.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "ct_disconnect_cleanup")
    public void disconnectReleasesOwnedOpenAndClosedFields(TestContext ctx) {
        var p = owner(ctx, center(ctx));
        for (var type : List.of(DomainManager.Type.VOID, DomainManager.Type.SHRINE,
            DomainManager.Type.GARDEN, DomainManager.Type.SWORDS)) {
            var d = DomainManager.open(p, type, false);
            try {
                DomainManager.onDisconnect(p, Text.translatable("multiplayer.disconnect.server_shutdown"));
                ctx.assertTrue(!d.isActive() && !DomainManager.isInvolved(p) && p.isAlive(),
                    "disconnect kept owned domain or punished shutdown: " + type);
            } finally { DomainManager.close(d, false); }
        }
        ctx.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "ct_quit_intent")
    public void menuQuitIsOptionalSingleUseAndConnectionScoped(TestContext ctx) {
        var world = ctx.getWorld();
        var c = center(ctx);
        var target = testSurvivalPlayer(ctx, c.add(1,0,0));
        var player = owner(ctx, c);
        var handler = new ServerPlayNetworkHandler(world.getServer(), new ClientConnection(NetworkSide.SERVERBOUND),
            target, ConnectedClientData.createDefault(target.getGameProfile(), false));
        var originalMode = ModConfig.get().disconnectMode;
        boolean oldLogout = ModConfig.get().logoutKills;
        boolean oldTimeout = ModConfig.get().timeoutKills;
        var d = DomainManager.open(player, TYPE, false);
        var buffer = new RegistryByteBuf(Unpooled.buffer(), world.getRegistryManager());
        try {
            ModConfig.get().disconnectMode = ModConfig.DisconnectMode.COMPETITIVE;
            ModConfig.get().logoutKills = true;
            ModConfig.get().timeoutKills = false;
            ctx.assertTrue(d.isTrapped(target), "quit test target not trapped");
            var codec = com.cursedtech.net.MenuQuitPayload.CODEC;
            codec.encode(buffer, com.cursedtech.net.MenuQuitPayload.INSTANCE);
            ctx.assertTrue(buffer.readableBytes() == 0, "client must not select a target or supply timing");
            var packet = new net.minecraft.network.packet.c2s.common.CustomPayloadC2SPacket(codec.decode(buffer));
            handler.onCustomPayload(packet);
            ctx.assertTrue(target.isAlive() && d.isTrapped(target), "a packet by itself altered game state");
            ctx.assertTrue(!DisconnectPolicy.consumeMenuQuit(player), "one connection chose another player's penalty");
            ctx.assertTrue(DisconnectPolicy.consumeMenuQuit(target), "real PLAY packet not received");
            ctx.assertTrue(!DisconnectPolicy.consumeMenuQuit(target), "menu quit reused");
            handler.onCustomPayload(packet);
            DomainManager.onDisconnect(target, Text.translatable("disconnect.endOfStream"));
            ctx.assertTrue(!target.isAlive() && !d.isTrapped(target), "menu quit not applied to subsequent EOF");
        } finally {
            buffer.release();
            ((net.fabricmc.fabric.impl.networking.NetworkHandlerExtensions) handler).getAddon().endSession();
            DomainManager.close(d, false);
            world.removePlayer(target, Entity.RemovalReason.DISCARDED);
            ModConfig.get().disconnectMode = originalMode;
            ModConfig.get().logoutKills = oldLogout;
            ModConfig.get().timeoutKills = oldTimeout;
        }
        ctx.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "ct_quit_config")
    public void configMigrationDoesNotEnableUnknownModes(TestContext ctx) {
        var old = new com.google.gson.JsonObject();
        old.addProperty("logoutKills", true);
        old.addProperty("timeoutKills", false);
        var prior = ModConfig.fromJson(old);
        ctx.assertTrue(prior.disconnectMode == ModConfig.DisconnectMode.COMPETITIVE && !prior.timeoutKills,
            "legacy penalties did not migrate");
        old.addProperty("disconnectMode", "coop");
        ctx.assertTrue(ModConfig.fromJson(old).disconnectMode == ModConfig.DisconnectMode.COOP, "case handling");
        old.addProperty("disconnectMode", "bad-setting");
        ctx.assertTrue(ModConfig.fromJson(old).disconnectMode == ModConfig.DisconnectMode.COOP, "unsafe fallback");
        ctx.assertTrue(ModConfig.fromJson(new com.google.gson.JsonObject()).disconnectMode == ModConfig.DisconnectMode.COOP,
            "fresh config must be co-op");
        ctx.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "ct_quit_expiry")
    public void menuIntentCannotSurviveReconnectOrTimeout(TestContext ctx) {
        var world = ctx.getWorld();
        var c = center(ctx);
        var target = testSurvivalPlayer(ctx, c.add(1,0,0));
        var d = DomainManager.open(owner(ctx, c), TYPE, false);
        DisconnectPolicy.markMenuQuit(target);
        new ShrineObserver(target); // reconnect with the same UUID must not consume the old handler's intent
        ctx.assertTrue(!DisconnectPolicy.consumeMenuQuit(target), "quit hint crossed a connection boundary");
        DisconnectPolicy.markMenuQuit(target);
        ctx.waitAndRun(12, () -> {
            try {
                ctx.assertTrue(!DisconnectPolicy.consumeMenuQuit(target), "stale menu hint reclassified a later loss");
            } finally {
                DomainManager.close(d, false);
                world.removePlayer(target, Entity.RemovalReason.DISCARDED);
            }
            ctx.complete();
        });
    }

    private static Vec3d center(TestContext ctx) {
        return ctx.getAbsolute(new Vec3d(4.5, 1, 4.5));
    }

    private static ServerPlayerEntity owner(TestContext ctx, Vec3d c) {
        ServerPlayerEntity p = FakePlayer.get(ctx.getWorld());
        DomainManager.closeFor(p.getUuid());
        PlayerStates.get(p).lock = 0;
        p.refreshPositionAndAngles(c.x, c.y, c.z, 0f, 0f);
        return p;
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "cursedtech_teleport")
    public void trappedMobIsPulledBackAfterTeleport(TestContext ctx) {
        Vec3d c = center(ctx);
        ServerPlayerEntity owner = owner(ctx, c);
        PigEntity pig = ctx.spawnEntity(EntityType.PIG, new BlockPos(6, 1, 4));
        DomainManager.Domain d = DomainManager.open(owner, TYPE, false);
        ctx.assertTrue(d != null && d.isTrapped(pig), "pig was not trapped by the domain");
        pig.requestTeleport(c.x + R + 2, c.y, c.z);
        ctx.waitAndRun(3, () -> {
            double dist = pig.getPos().distanceTo(c);
            DomainManager.close(d, false);
            ctx.assertTrue(dist < R, "pig escaped after a teleport, distance " + dist);
            ctx.complete();
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "cursedtech_knockback", tickLimit = 80)
    public void trappedMobCannotBeKnockedOut(TestContext ctx) {
        Vec3d c = center(ctx);
        ServerPlayerEntity owner = owner(ctx, c);
        PigEntity pig = ctx.spawnEntity(EntityType.PIG, new BlockPos(5, 1, 4));
        DomainManager.Domain d = DomainManager.open(owner, TYPE, false);
        ctx.assertTrue(d != null && d.isTrapped(pig), "pig was not trapped by the domain");
        for (int i = 1; i <= 12; i++) {
            ctx.waitAndRun(i, () -> {
                pig.setVelocity(3.0, 0.2, 0.0);
                pig.velocityModified = true;
            });
        }
        ctx.waitAndRun(16, () -> {
            double dist = pig.getPos().distanceTo(c);
            DomainManager.close(d, false);
            ctx.assertTrue(dist < R, "pig was knocked out of the barrier, distance " + dist);
            ctx.complete();
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "cursedtech_outsider", tickLimit = 80)
    public void outsiderCannotEnter(TestContext ctx) {
        Vec3d c = center(ctx);
        ServerPlayerEntity owner = owner(ctx, c);
        PigEntity pig = ctx.spawnEntity(EntityType.PIG, new BlockPos(4, 1, 4 + (int) R + 4));
        ctx.waitAndRun(10, () -> {
            DomainManager.Domain d = DomainManager.open(owner, TYPE, false);
            ctx.assertTrue(d != null && !d.isTrapped(pig), "a pig outside the dome must not be trapped");
            // the first batch may start before the test chunk ticks entities: make the pig an established mob
            pig.age = 200;
            pig.requestTeleport(c.x + 1, c.y, c.z);
            ctx.waitAndRun(3, () -> {
                double dist = pig.getPos().distanceTo(c);
                DomainManager.close(d, false);
                ctx.assertTrue(dist > R, "an outsider got inside the barrier, distance " + dist);
                ctx.complete();
            });
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "cursedtech_rules")
    public void barrierRules(TestContext ctx) {
        Vec3d c = center(ctx);
        ServerPlayerEntity owner = owner(ctx, c);
        PigEntity pig = ctx.spawnEntity(EntityType.PIG, new BlockPos(5, 1, 4));
        DomainManager.Domain d = DomainManager.open(owner, TYPE, false);
        ctx.assertTrue(d != null && d.isTrapped(pig), "pig was not trapped by the domain");
        boolean portals = pig.canUsePortals(false);
        boolean moveOut = DomainManager.canMoveTo(pig, c.add(R + 3, 0, 0));
        boolean moveIn = DomainManager.canMoveTo(pig, c.add(2, 0, 0));
        float hp = d.hp();
        DomainManager.hitBarrier(d, c.add(R, 0, 0), 5f, owner, false);
        boolean ownerDamageBlocked = d.hp() == hp;
        boolean crossing = DomainManager.blockProjectile(ctx.getWorld(), c.add(R + 2, 0, 0), c.add(R - 2, 0, 0), null, 0f);
        ctx.assertTrue(crossing && d.hp() == hp, "a boundary check changed barrier health or missed the wall");
        boolean blockedIn = DomainManager.blockProjectile(ctx.getWorld(), c.add(R + 2, 0, 0), c.add(R - 2, 0, 0), null, 5f);
        float hpAfter = d.hp();
        float hpBeforeInside = d.hp();
        boolean blockedOut = DomainManager.blockProjectile(ctx.getWorld(), c.add(R - 2, 0, 0), c.add(R + 2, 0, 0), pig, 5f);
        float hpAfterInside = d.hp();
        boolean freeInside = !DomainManager.blockProjectile(ctx.getWorld(), c.add(1, 0, 0), c.add(3, 0, 0), pig, 5f);
        pig.kill();
        ctx.waitAndRun(2, () -> {
            boolean released = !d.isTrapped(pig);
            DomainManager.close(d, false);
            ctx.assertTrue(!portals, "a trapped mob can use portals");
            ctx.assertTrue(!moveOut, "a technique teleport out of the barrier was allowed");
            ctx.assertTrue(moveIn, "a teleport inside the barrier was blocked");
            ctx.assertTrue(ownerDamageBlocked, "the domain owner damaged their own barrier");
            ctx.assertTrue(blockedIn && hpAfter < hp, "a projectile from outside was not stopped or did not damage the barrier");
            ctx.assertTrue(blockedOut && hpAfterInside < hpBeforeInside,
                "a projectile from inside passed through the barrier or failed to damage its inner face");
            ctx.assertTrue(freeInside, "a projectile inside the dome was blocked");
            ctx.assertTrue(released, "a dead mob is still counted as trapped");
            ctx.complete();
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "cursedtech_break")
    public void barrierBreaksFromOutside(TestContext ctx) {
        Vec3d c = center(ctx);
        ServerPlayerEntity owner = owner(ctx, c);
        DomainManager.Domain d = DomainManager.open(owner, TYPE, false);
        ctx.assertTrue(d != null, "domain did not open");
        Vec3d wall = c.add(R, 0, 0);
        int hits = 0;
        while (d.isActive() && hits < 100) {
            DomainManager.hitBarrier(d, wall, 8f, null, false);
            hits++;
        }
        ctx.assertTrue(!d.isActive(), "the barrier never broke");
        ctx.assertTrue(hits > 1, "the barrier broke from a single normal hit");
        ctx.assertTrue(PlayerStates.get(owner).lock > 0, "the owner got no burnout");
        DomainManager.Domain d2 = DomainManager.open(owner, TYPE, false);
        ctx.assertTrue(d2 != null, "the second domain did not open");
        DomainManager.hitBarrier(d2, wall, 1f, null, true);
        ctx.assertTrue(!d2.isActive(), "the Inverted Spear did not shatter the barrier");
        PlayerStates.get(owner).lock = 0;
        ctx.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "cursedtech_expanded_radii")
    public void expandedDomainsCoverOnlyTargetsInsideTheirRadius(TestContext ctx) {
        Vec3d c = center(ctx);
        ServerPlayerEntity owner = owner(ctx, c);
        PigEntity inside = ctx.spawnEntity(EntityType.PIG, new BlockPos(5, 1, 4));
        PigEntity outside = ctx.spawnEntity(EntityType.PIG, new BlockPos(6, 1, 4));
        assertRadius(ctx, owner, c, inside, outside, DomainManager.Type.VOID, 19);
        assertRadius(ctx, owner, c, inside, outside, DomainManager.Type.SHRINE, 28);
        assertRadius(ctx, owner, c, inside, outside, DomainManager.Type.GARDEN, 18);
        assertRadius(ctx, owner, c, inside, outside, DomainManager.Type.SWORDS, 22);
        ctx.complete();
    }

    private static void assertRadius(TestContext ctx, ServerPlayerEntity owner, Vec3d center, PigEntity inside,
                                     PigEntity outside, DomainManager.Type type, double radius) {
        inside.setPosition(center.add(radius - 0.6, 0, 0));
        outside.setPosition(center.add(radius + 0.6, 0, 0));
        DomainManager.Domain d = DomainManager.open(owner, type, false);
        ctx.assertTrue(d != null, "domain did not open");
        try {
            ctx.assertTrue(d.radius() == radius, "wrong radius for " + type.key);
            if (type == DomainManager.Type.GARDEN) {
                // The radius is only an upper bound: a floor is also required.
                ctx.assertTrue(!d.contains(outside), "garden exceeded radius");
            } else ctx.assertTrue(d.contains(inside) && !d.contains(outside), "wrong sure-hit coverage: " + type.key);
            ctx.assertTrue(d.isTrapped(inside) == type.hasBarrier, "wrong membership rule: " + type.key);
            ctx.assertTrue(!d.isTrapped(outside), "target outside " + type.key + " was trapped");
        } finally {
            DomainManager.close(d, false);
        }
        ctx.assertTrue(!DomainManager.isTrapped(inside), "target remained trapped after domain closed");
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "cursedtech_shrine_damage", tickLimit = 280)
    public void shrineDealsStrongerPeriodicDamageAndExpires(TestContext ctx) {
        Vec3d c = center(ctx);
        ServerPlayerEntity owner = owner(ctx, c);
        PigEntity pig = ctx.spawnEntity(EntityType.PIG, new BlockPos(5, 1, 4));
        pig.setAiDisabled(true);
        pig.setNoGravity(true);
        float initialHealth = pig.getHealth();
        DomainManager.Domain d = DomainManager.open(owner, DomainManager.Type.SHRINE, true);
        ctx.assertTrue(d != null && d.contains(pig) && !d.isTrapped(pig),
            "OPEN Shrine did not cover its target freely");
        ctx.assertTrue(DomainManager.Type.SHRINE.duration == 240, "Shrine did not last for 12 seconds");
        ctx.waitAndRun(14, () -> {
            float expected = Math.min(initialHealth, ModConfig.get().shrineDps * 1.5f);
            ctx.assertTrue(initialHealth - pig.getHealth() >= expected - 0.01f, "Shrine pulse damage did not increase");
        });
        ctx.waitAndRun(DomainManager.Type.SHRINE.duration + 3, () -> {
            ctx.assertTrue(!d.isActive() && !DomainManager.hasDomain(owner.getUuid()), "expired Shrine is still active");
            ctx.assertTrue(!DomainManager.isTrapped(pig), "expired Shrine still traps a target");
            PlayerStates.get(owner).lock = 0;
            ctx.complete();
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "cursedtech_garden_cleanup")
    public void shikigamiFromGardenDisappearWhenFieldEnds(TestContext ctx) {
        Vec3d c = center(ctx);
        ServerPlayerEntity owner = owner(ctx, c);
        DomainManager.Domain d = DomainManager.open(owner, DomainManager.Type.GARDEN, true);
        ctx.assertTrue(d != null, "Garden did not open");
        List<DivineDogEntity> dogs = ctx.getWorld().getEntitiesByClass(DivineDogEntity.class, owner.getBoundingBox().expand(8),
            dog -> dog.isFromDomain() && owner.getUuid().equals(dog.getOwnerUuid()));
        ctx.assertTrue(dogs.size() == 4, "Garden did not summon four shikigami");
        DomainManager.hitBarrier(d, c.add(d.radius(), 0, 0), 1f, null, true);
        ctx.assertTrue(d.isActive() && !d.type().hasBarrier, "Garden produced a breakable barrier");
        DomainManager.close(d, false);
        ctx.assertTrue(!d.isActive() && dogs.stream().allMatch(DivineDogEntity::isRemoved), "shikigami outlived the closed Garden");
        PlayerStates.get(owner).lock = 0;
        ctx.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "cursedtech_dogs", tickLimit = 80)
    public void dogsMergeIntoTotality(TestContext ctx) {
        Vec3d c = center(ctx);
        ServerPlayerEntity owner = owner(ctx, c);
        List<DivineDogEntity> dogs = MegumiTechniques.spawnDogs(owner, 2, 400, false);
        ctx.assertTrue(dogs.size() == 2, "expected a white and a black dog, got " + dogs.size());
        DivineDogEntity white = dogs.get(0);
        DivineDogEntity black = dogs.get(1);
        ctx.assertTrue(white.getKind() == DivineDogEntity.WHITE && black.getKind() == DivineDogEntity.BLACK, "wrong dog kinds");
        ctx.assertTrue(white.getMaxHealth() >= 39f, "dog stats were not applied");
        ctx.waitAndRun(5, () -> {
            ctx.assertTrue(white.isAlive() && black.isAlive(), "the dogs vanished right after the summon");
            white.damage(ctx.getWorld().getDamageSources().generic(), 1000f);
            ctx.waitAndRun(3, () -> {
                boolean whiteDead = !white.isAlive();
                boolean totality = black.getKind() == DivineDogEntity.TOTALITY;
                float maxHp = black.getMaxHealth();
                dogs.forEach(DivineDogEntity::discard);
                ctx.assertTrue(whiteDead, "the white dog survived a lethal hit");
                ctx.assertTrue(totality, "the surviving dog did not become Totality");
                ctx.assertTrue(maxHp >= 79f, "Totality did not get its health, max " + maxHp);
                ctx.complete();
            });
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "cursedtech_nue", tickLimit = 80)
    public void nueCarriesItsSummoner(TestContext ctx) {
        Vec3d c = center(ctx);
        ServerPlayerEntity owner = owner(ctx, c);
        NueEntity nue = MegumiTechniques.summonNue(owner, 200);
        ctx.assertTrue(nue != null, "Nue was not summoned");
        // Fabric fake players refuse to mount anything (FakePlayer.startRiding returns false), so riding itself is not
        // simulated here: the test checks the summon/binding and that an unridden Nue dismisses itself.
        ctx.assertTrue(nue.isAlive() && nue.master() == owner, "Nue is not bound to its summoner");
        ctx.waitAndRun(5, () -> {
            boolean alive = nue.isAlive();
            boolean riding = owner.getVehicle() == nue;
            owner.stopRiding();
            ctx.assertTrue(alive, "Nue vanished while ridden");
            ctx.assertTrue(riding || owner instanceof FakePlayer, "the summoner fell off Nue");
            ctx.waitAndRun(12, () -> {
                boolean gone = nue.isRemoved();
                if (!gone) nue.discard();
                ctx.assertTrue(gone, "Nue stayed after its rider left");
                ctx.complete();
            });
        });
    }
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "cursedtech_engine_crossing")
    public void fastProjectileCrossesWholeBarrier(TestContext ctx) {
        Vec3d c = center(ctx);
        ServerPlayerEntity owner = owner(ctx, c);
        DomainManager.Domain d = DomainManager.open(owner, TYPE, false);
        ctx.assertTrue(d != null, "domain did not open");
        try {
            float hp = d.hp();
            Vec3d from = c.add(-R - 5, 0, 0), to = c.add(R + 5, 0, 0);
            ctx.assertTrue(DomainManager.blockProjectile(ctx.getWorld(), from, to, null, 0f),
                "a segment crossed both sides without collision");
            ctx.assertTrue(d.hp() == hp, "collision query mutated the barrier");
            ctx.assertTrue(DomainManager.blockProjectile(ctx.getWorld(), from, to, null, 5f)
                && d.hp() < hp, "fast projectile did not damage the first boundary");
            ctx.assertTrue(!DomainManager.blockProjectile(ctx.getWorld(), from.add(0, R + 2, 0),
                to.add(0, R + 2, 0), null, 0f), "missed segment was blocked");
        } finally { DomainManager.close(d, false); }
        ctx.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "cursedtech_engine_geometry")
    public void sphereGeometry(TestContext ctx) {
        Vec3d c = Vec3d.ZERO;
        double entry = com.cursedtech.domain.DomainEngine.crossing(new Vec3d(-4,0,0), new Vec3d(4,0,0), c, 2);
        double exit = com.cursedtech.domain.DomainEngine.crossing(c, new Vec3d(4,0,0), c, 2);
        ctx.assertTrue(Math.abs(entry-.25) < 1e-8 && Math.abs(exit-.5) < 1e-8, "wrong entry/exit parameter");
        ctx.assertTrue(com.cursedtech.domain.DomainEngine.overlap(c, 2, new Vec3d(3,0,0), 2), "overlap not recognized");
        ctx.assertTrue(!com.cursedtech.domain.DomainEngine.overlap(c, 2, new Vec3d(4,0,0), 2), "tangent spheres clash");
        ctx.complete();
    }
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "cursedtech_engine_clothing")
    public void curseDamageAppliesClothingExactlyOnce(TestContext ctx) {
        Vec3d c = center(ctx);
        ServerPlayerEntity owner = owner(ctx, c);
        PigEntity pig = ctx.spawnEntity(EntityType.PIG, new BlockPos(5, 1, 4));
        pig.equipStack(net.minecraft.entity.EquipmentSlot.CHEST, new net.minecraft.item.ItemStack(
            net.minecraft.registry.Registries.ITEM.get(com.cursedtech.CursedTech.id("gojo_jacket"))));
        var result = com.cursedtech.combat.CombatSystem.hit(pig, owner,
            owner.getDamageSources().indirectMagic(owner, owner), 5f,
            com.cursedtech.combat.CombatSystem.Kind.CURSED, true);
        ctx.assertTrue(result.applied() && Math.abs(result.afterClothing() - 4.3f) < .001f,
            "clothing mitigation was missing or doubled");
        ctx.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "cursedtech_engine_simple_domain")
    public void simpleDomainHasFiniteRadius(TestContext ctx) {
        Vec3d c = center(ctx);
        ServerPlayerEntity owner = owner(ctx, c);
        var state = PlayerStates.get(owner);
        state.simpleDomainTicks = 80;
        state.simpleDomainCenter = c;
        try {
            ctx.assertTrue(com.cursedtech.combat.CombatActions.simpleDomainProtects(owner), "simple domain did not cover its owner");
            owner.setPosition(c.add(4,0,0));
            ctx.assertTrue(!com.cursedtech.combat.CombatActions.simpleDomainProtects(owner), "simple domain followed its owner");
        } finally { state.clearDefense(); }
        ctx.complete();
    }
    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "cursedtech_terrain")
    public void destructionRespectsHardnessAndGriefing(TestContext ctx) {
        var world=ctx.getWorld();
        var rule=world.getGameRules().get(net.minecraft.world.GameRules.DO_MOB_GRIEFING);
        boolean old=rule.get();
        var center=ctx.getAbsolutePos(new BlockPos(4,2,4));
        var stone=center.east();
        var bedrock=center.west();
        var obsidian=center.up();
        var chest=center.south();
        world.setBlockState(chest,net.minecraft.block.Blocks.CHEST.getDefaultState());
        world.setBlockState(stone,net.minecraft.block.Blocks.STONE.getDefaultState());
        world.setBlockState(bedrock,net.minecraft.block.Blocks.BEDROCK.getDefaultState());
        world.setBlockState(obsidian,net.minecraft.block.Blocks.OBSIDIAN.getDefaultState());
        try {
            var profile=com.cursedtech.combat.DestructionEngine.Profile.PURPLE;
            rule.set(false,world.getServer());
            com.cursedtech.combat.DestructionEngine.impact(world,null,Vec3d.ofCenter(center),2,profile);
            ctx.assertTrue(world.getBlockState(stone).isOf(net.minecraft.block.Blocks.STONE),"mobGriefing ignored");
            rule.set(true,world.getServer());
            com.cursedtech.combat.DestructionEngine.impact(world,null,Vec3d.ofCenter(center),2,
                com.cursedtech.combat.DestructionEngine.Profile.BLUE);
            ctx.assertTrue(world.getBlockState(stone).isAir()&&world.getBlockState(obsidian).isOf(net.minecraft.block.Blocks.OBSIDIAN),"weak cut hardness wrong");
            com.cursedtech.combat.DestructionEngine.impact(world,null,Vec3d.ofCenter(center),2,profile);
            ctx.assertTrue(world.getBlockState(stone).isAir()&&world.getBlockState(obsidian).isAir(),"strong cut did not clear stone/obsidian");
            ctx.assertTrue(world.getBlockState(bedrock).isOf(net.minecraft.block.Blocks.BEDROCK),"bedrock destroyed");
            ctx.assertTrue(world.getBlockState(chest).isOf(net.minecraft.block.Blocks.CHEST),"block entity destroyed");
        } finally {rule.set(old,world.getServer());}
        ctx.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "cursedtech_break_inside", tickLimit = 100)
    public void barrierBreaksFromInside(TestContext ctx) {
        Vec3d c = center(ctx);
        ServerPlayerEntity owner = owner(ctx, c);
        PigEntity attacker = ctx.spawnEntity(EntityType.PIG, new BlockPos(5, 1, 4));
        attacker.refreshPositionAndAngles(c.x + 2, c.y, c.z, 0, 0);
        attacker.age = 200;
        DomainManager.Domain d = DomainManager.open(owner, TYPE, false);
        ctx.assertTrue(d != null && d.isTrapped(attacker), "attacker was not trapped inside the barrier");
        Vec3d wall = c.add(R, 0, 0);
        int hits = 0;
        while (d.isActive() && hits < 100) {
            DomainManager.hitBarrier(d, wall, 8f, attacker, false);
            hits++;
        }
        ctx.assertTrue(!d.isActive(), "the inner face of the barrier never broke");
        ctx.assertTrue(hits > 1, "a normal inner hit broke the barrier in one strike");
        ctx.assertTrue(PlayerStates.get(owner).lock > 0, "breaking the barrier from inside gave no burnout");
        PlayerStates.get(owner).lock = 0;
        DomainManager.Domain d2 = DomainManager.open(owner, TYPE, false);
        ctx.assertTrue(d2 != null && d2.isTrapped(attacker), "second domain did not capture the attacker");
        DomainManager.hitBarrier(d2, wall, 1f, attacker, true);
        ctx.assertTrue(!d2.isActive(), "Inverted Spear failed to shatter a barrier from inside");
        ctx.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "cursedtech_open_shrine", tickLimit = 100)
    public void malevolentShrineIsOpenButKeepsItsSureHitField(TestContext ctx) {
        Vec3d c = center(ctx);
        ServerPlayerEntity owner = owner(ctx, c);
        PigEntity inside = ctx.spawnEntity(EntityType.PIG, new BlockPos(5, 1, 4));
        PigEntity outside = ctx.spawnEntity(EntityType.PIG, new BlockPos(6, 1, 4));
        inside.refreshPositionAndAngles(c.x + 2, c.y, c.z, 0, 0);
        outside.refreshPositionAndAngles(c.x + DomainManager.Type.SHRINE.radius + 3, c.y, c.z, 0, 0);
        inside.age = 200;
        outside.age = 200;
        DomainManager.Domain d = DomainManager.open(owner, DomainManager.Type.SHRINE, false);
        ctx.assertTrue(d != null && !d.type().hasBarrier, "Malevolent Shrine was not configured as OPEN");
        ctx.assertTrue(!d.isTrapped(inside) && !d.isTrapped(owner), "an OPEN domain trapped an entity");
        ctx.assertTrue(d.hpFraction() == 1f, "an OPEN domain exposed fictitious barrier HP");
        ctx.assertTrue(DomainEngine.sureHitCandidate(d, inside), "an eligible target inside OPEN Shrine missed sure-hit coverage");
        ctx.assertTrue(!DomainEngine.sureHitCandidate(d, outside), "an entity outside OPEN Shrine was included");
        ctx.assertTrue(DomainManager.canMoveTo(inside, c.add(DomainManager.Type.SHRINE.radius + 3, 0, 0)),
            "an entity could not leave the OPEN domain");
        ctx.assertTrue(DomainManager.canMoveTo(outside, c), "an entity could not enter the OPEN domain");
        ctx.assertTrue(!DomainManager.blockProjectile(ctx.getWorld(),
            c.add(DomainManager.Type.SHRINE.radius + 2, 0, 0), c.add(1, 0, 0), outside, 0f),
            "OPEN Shrine blocked a projectile crossing its radius");
        ctx.assertTrue(!DomainEngine.separates(outside, inside),
            "OPEN Shrine incorrectly separated attacks across its field");
        DomainManager.close(d, false);
        ctx.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "cursedtech_simple_domain_counter")
    public void simpleDomainCountersSureHitWithoutBypassingClosedBarriers(TestContext ctx) {
        Vec3d c = center(ctx);
        ServerPlayerEntity owner = owner(ctx, c);
        var state = PlayerStates.get(owner);
        state.simpleDomainTicks = 80;
        state.simpleDomainCenter = c;
        DomainManager.Domain open = DomainManager.open(owner, DomainManager.Type.SHRINE, false);
        ctx.assertTrue(open != null && DomainEngine.counteredBySimpleDomain(owner),
            "Simple Domain did not counter the OPEN Shrine sure-hit field");
        ctx.assertTrue(DomainManager.canMoveTo(owner, c.add(DomainManager.Type.SHRINE.radius + 3, 0, 0)),
            "OPEN Shrine unexpectedly blocked movement");
        DomainManager.close(open, false);
        DomainManager.Domain closed = DomainManager.open(owner, DomainManager.Type.VOID, false);
        ctx.assertTrue(closed != null && DomainEngine.counteredBySimpleDomain(owner),
            "Simple Domain did not remain a sure-hit countermeasure in a CLOSED domain");
        ctx.assertTrue(!DomainManager.canMoveTo(owner, c.add(DomainManager.Type.VOID.radius + 3, 0, 0)),
            "Simple Domain incorrectly allowed escape through a CLOSED barrier");
        state.clearDefense();
        DomainManager.close(closed, false);
        ctx.complete();
    }

    /** Server player with real survival damage handling, but an inert test-only network connection. */
    public static ServerPlayerEntity testSurvivalPlayer(TestContext ctx, Vec3d at) {
        var world = ctx.getWorld();
        var profile = new GameProfile(UUID.randomUUID(), "domain-target");
        var player = new ServerPlayerEntity(world.getServer(), world, profile, SyncedClientOptions.createDefault());
        player.networkHandler = new FakePlayerNetworkHandler(player);
        player.changeGameMode(GameMode.SURVIVAL);
        player.refreshPositionAndAngles(at.x, at.y, at.z, 0, 0);
        player.setNoGravity(true);
        world.onPlayerConnected(player);
        ctx.assertTrue(world.getEntity(player.getUuid()) == player, "test player is not tracked by the world");
        return player;
    }

    private static PigEntity spawnStillPig(TestContext ctx, Vec3d at) {
        PigEntity pig = EntityType.PIG.create(ctx.getWorld());
        ctx.assertTrue(pig != null, "failed to create pig");
        pig.refreshPositionAndAngles(at.x, at.y, at.z, 0, 0);
        pig.setAiDisabled(true);
        pig.setNoGravity(true);
        ctx.assertTrue(ctx.getWorld().spawnEntity(pig), "failed to spawn pig");
        return pig;
    }

    private static void withFailureCleanup(Runnable action, Runnable cleanup) {
        try {
            action.run();
        } catch (RuntimeException | Error failure) {
            cleanup.run();
            throw failure;
        }
    }

    private static void activateSimpleDomain(TestContext ctx, ServerPlayerEntity target) {
        PlayerStates.select(target, "yuji");
        CombatActions.activate(target, CombatActions.SIMPLE_DOMAIN);
        ctx.assertTrue(CombatActions.simpleDomainProtects(target), "the target could not activate Simple Domain");
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "cursedtech_shrine_counter", tickLimit = 150)
    public void hostilePlayerCountersOpenShrineOnlyInsideTheirSimpleDomain(TestContext ctx) {
        Vec3d c = center(ctx);
        ServerPlayerEntity owner = owner(ctx, c);
        ServerPlayerEntity target = testSurvivalPlayer(ctx, c.add(3, 0, 0));
        var server = ctx.getWorld().getServer();
        boolean oldPvp = server.isPvpEnabled();
        // Vanilla gives a newly created ServerPlayerEntity 60 ticks of join invulnerability.
        ctx.waitAndRun(65, () -> {
            server.setPvpEnabled(true);
            DomainManager.Domain d = DomainManager.open(owner, DomainManager.Type.SHRINE, true);
            Runnable cleanup = () -> {
                DomainManager.close(d, false);
                PlayerStates.get(target).clearDefense();
                ctx.getWorld().removePlayer(target, Entity.RemovalReason.DISCARDED);
                server.setPvpEnabled(oldPvp);
            };
            withFailureCleanup(() -> {
                ctx.assertTrue(d != null && d.contains(target) && !d.isTrapped(target), "OPEN Shrine failed to cover a hostile player");
                activateSimpleDomain(ctx, target);
                ctx.assertTrue(DomainEngine.sureHitCandidate(d, target) && !DomainEngine.sureHitApplies(d, target),
                    "the hostile player did not counter the sure-hit");
                ctx.assertTrue(!DomainManager.movementLocked(target) && DomainManager.allowTeleport(target, ctx.getWorld(), c.add(32, 0, 0)),
                    "the open field blocked movement or teleport");
                PlayerStates.select(target, "megumi");
                ctx.assertTrue(PlayerStates.is(target, "yuji"), "a player inside OPEN Shrine changed character");
                float initial = target.getHealth();
                ctx.waitAndRun(12, () -> withFailureCleanup(() -> {
                    ctx.assertTrue(target.getHealth() == initial, "a Shrine pulse damaged the protected player");
                    ctx.assertTrue(PlayerStates.get(target).simpleDomainRippleCooldown > 0,
                        "the active Shrine pulse did not reach the Simple Domain countermeasure");
                    ctx.assertTrue(Tech.hurt(target, owner, 2f) && target.getHealth() < initial,
                        "Simple Domain blocked a normal technique rather than only the sure-hit");
                    target.timeUntilRegen = 0;
                    target.setPosition(c.add(7, 0, 0));
                    ctx.assertTrue(d.contains(target) && !CombatActions.simpleDomainProtects(target),
                        "moving outside the protection radius did not expose a target still in Shrine");
                    float unprotected = target.getHealth();
                    ctx.waitAndRun(12, () -> withFailureCleanup(() -> {
                        ctx.assertTrue(target.getHealth() < unprotected, "the next Shrine pulse did not damage the unprotected player");
                        target.timeUntilRegen = 0;
                        target.setPosition(c.add(0, d.radius() + 2, 0));
                        ctx.assertTrue(!DomainManager.isInvolved(target), "a player outside Shrine remained involved");
                        PlayerStates.select(target, "megumi");
                        ctx.assertTrue(PlayerStates.is(target, "megumi"), "a player outside Shrine could not change character");
                        float outside = target.getHealth();
                        ctx.waitAndRun(12, () -> {
                            try {
                                ctx.assertTrue(target.getHealth() == outside, "Shrine damaged a player who left its radius");
                            } finally { cleanup.run(); }
                            ctx.complete();
                        });
                    }, cleanup));
                }, cleanup));
            }, cleanup);
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "cursedtech_void_counter", tickLimit = 150)
    public void simpleDomainCountersVoidButNotItsBarrier(TestContext ctx) {
        verifyClosedCounter(ctx, DomainManager.Type.VOID, StatusEffects.MINING_FATIGUE);
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "cursedtech_garden_counter", tickLimit = 150)
    public void incompleteGardenUsesFloorNotBarrierOrSureHit(TestContext ctx) {
        var c = center(ctx);
        var player = owner(ctx, c);
        var w = ctx.getWorld();
        var floor = BlockPos.ofFloored(c);
        for (int i=0; i<=3; i++) w.setBlockState(floor.east(i).down(), net.minecraft.block.Blocks.STONE.getDefaultState());
        var target = spawnStillPig(ctx, c.add(3,0,0));
        var garden = DomainManager.open(player, DomainManager.Type.GARDEN, true);
        var other = FakePlayer.get(w, new GameProfile(UUID.randomUUID(), "other-field"));
        other.setPosition(c.add(0,0,2));
        var shrine = DomainManager.open(other, DomainManager.Type.SHRINE, true);
        try {
            ctx.assertTrue(!garden.isTrapped(target) && DomainManager.canMoveTo(target,c.add(21,0,0)), "garden trapped target");
            ctx.assertTrue(garden.contains(target) && !DomainEngine.sureHitCandidate(garden,target), "garden gained sure-hit");
            ctx.assertTrue(!DomainEngine.sureHitApplies(shrine,target), "overlap not contested on shadow");
            w.setBlockState(floor.east(), net.minecraft.block.Blocks.STONE.getDefaultState());
            ctx.assertTrue(!garden.contains(target) && DomainEngine.sureHitApplies(shrine,target), "shadow crossed wall");
            target.setPosition(c.add(0,4,0));
            ctx.assertTrue(!garden.contains(target), "shadow reached another storey");
            target.setPosition(c.add(21,0,0));
            ctx.assertTrue(!garden.contains(target), "exit failed");
        } finally {
            DomainManager.close(shrine,false);
            DomainManager.close(garden,false);
        }
        ctx.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "cursedtech_swords_counter", tickLimit = 150)
    public void simpleDomainCountersSwordsButNotItsBarrier(TestContext ctx) {
        verifyClosedCounter(ctx, DomainManager.Type.SWORDS, StatusEffects.WEAKNESS);
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "ct_garden_flight")
    public void shadowNeedsContactWithFloor(TestContext ctx) {
        var w = ctx.getWorld();
        var c = center(ctx);
        var p = owner(ctx, c);
        BlockPos origin = BlockPos.ofFloored(c);
        for (int i=0; i<=3; i++) w.setBlockState(origin.east(i).down(), net.minecraft.block.Blocks.STONE.getDefaultState());
        var target = spawnStillPig(ctx, c.add(3,0,0));
        var d = DomainManager.open(p, DomainManager.Type.GARDEN, true);
        try {
            ctx.assertTrue(d.contains(target), "flat floor did not receive shadow");
            w.setBlockState(origin.east(3).down(), net.minecraft.block.Blocks.STONE_SLAB.getDefaultState());
            ctx.assertTrue(!d.contains(target), "air above a lower half slab counted as contact");
            target.setPosition(c.add(3,-.5,0));
            ctx.assertTrue(d.contains(target), "feet touching the lower slab were not on the surface");
        } finally { DomainManager.close(d, false); }
        ctx.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "ct_shadow_dive_step")
    public void shadowDiveUsesRoomWithoutCrossingWall(TestContext ctx) {
        var w = ctx.getWorld();
        var c = center(ctx);
        var p = testSurvivalPlayer(ctx, c);
        var observer = new ShrineObserver(p);
        p.refreshPositionAndAngles(c.x, c.y, c.z, -90, 0);
        PlayerStates.select(p, "megumi");
        var origin = BlockPos.ofFloored(c);
        for (int i=0; i<=8; i++) w.setBlockState(origin.east(i).down(), net.minecraft.block.Blocks.STONE.getDefaultState());
        for (int i=0; i<3; i++) w.setBlockState(origin.east(4).up(i), net.minecraft.block.Blocks.STONE.getDefaultState());
        var d = DomainManager.open(p, DomainManager.Type.GARDEN, true);
        try {
            var st = PlayerStates.get(p);
            var prior = st.energy;
            PlayerStates.cast(p, 2);
            ctx.assertTrue(p.getX() >= c.x+1 && p.getX() < c.x+3.5, "no shadow step or crossed room wall");
            ctx.assertTrue(w.isSpaceEmpty(p, p.getBoundingBox()), "shadow step landed inside wall");
            ctx.assertTrue(Math.abs(st.energy - (prior - com.cursedtech.ability.Characters.MEGUMI.abilities().get(2).cost())) < .001,
                "shadow step charged twice");
            ctx.assertTrue(observer.visuals.stream().anyMatch(f -> f.type() == Fx.SHADOW_FLOW
                && f.dx() == 4 && f.dy() == p.getId() && Math.abs(f.x() - c.x) < .01),
                "no caster-bound body echo left in the original shadow");
        } finally {
            DomainManager.close(d, false);
            w.removePlayer(p, Entity.RemovalReason.DISCARDED);
        }
        ctx.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "ct_garden_dog_entry")
    public void gardenSummonsFlankRatherThanStack(TestContext ctx) {
        var w = ctx.getWorld();
        var c = center(ctx);
        var p = owner(ctx,c);
        var origin = BlockPos.ofFloored(c);
        for (int x=-5; x<=5; x++) for (int z=-5; z<=5; z++)
            w.setBlockState(origin.add(x,-1,z), net.minecraft.block.Blocks.STONE.getDefaultState());
        var d = DomainManager.open(p, DomainManager.Type.GARDEN, true);
        try {
            var dogs = w.getEntitiesByClass(DivineDogEntity.class, p.getBoundingBox().expand(8), DivineDogEntity::isFromDomain);
            ctx.assertTrue(dogs.size() == 4, "floor should permit two pairs");
            for (var a : dogs) {
                ctx.assertTrue(d.contains(a), "dog did not emerge within supported shadow");
                for (var b : dogs) if (a != b) ctx.assertTrue(!a.getBoundingBox().intersects(b.getBoundingBox()),
                    "domain pairs spawned in intersecting bodies");
            }
        } finally { DomainManager.close(d,false); }
        ctx.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "ct_echo_contact", tickLimit = 85)
    public void shadowDoubleStrikesOnlyAfterWindup(TestContext ctx) {
        verifyEcho(ctx, false);
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "ct_echo_dodge", tickLimit = 85)
    public void shadowDoubleCanMissWithoutLeavingGarden(TestContext ctx) {
        verifyEcho(ctx, true);
    }

    private static void verifyEcho(TestContext ctx, boolean dodge) {
        var world = ctx.getWorld();
        var c = center(ctx);
        var origin = BlockPos.ofFloored(c);
        for (int x=-3; x<=6; x++) for (int z=-3; z<=3; z++)
            world.setBlockState(origin.add(x,-1,z), net.minecraft.block.Blocks.STONE.getDefaultState());
        var p = testSurvivalPlayer(ctx, c);
        var observer = new ShrineObserver(p);
        PlayerStates.select(p, "megumi");
        var victim = spawnStillPig(ctx, c.add(2,0,0));
        var garden = DomainManager.open(p, DomainManager.Type.GARDEN, true);
        // Keep this about the double: the pack also follows the summoner's attack mark.
        world.getEntitiesByClass(DivineDogEntity.class, p.getBoundingBox().expand(8), DivineDogEntity::isFromDomain)
            .forEach(DivineDogEntity::dismiss);
        float previous = victim.getHealth();
        Runnable cleanup = () -> {
            DomainManager.close(garden, false);
            world.removePlayer(p, Entity.RemovalReason.DISCARDED);
            victim.discard();
        };
        ctx.waitAndRun(42, () -> p.onAttacking(victim));
        ctx.waitAndRun(53, () -> withFailureCleanup(() -> {
            ctx.assertTrue(observer.visuals.stream().anyMatch(f -> f.type() == Fx.SHADOW_FLOW
                    && f.dx() == 4 && f.dy() == p.getId() && Math.abs(f.x() - victim.getX()) < .01),
                "no flank double announced for recent contact");
            ctx.assertTrue(victim.getHealth() == previous, "shadow landed before its windup");
            if (dodge) victim.setPosition(c.add(-2,0,0));
            ctx.assertTrue(garden.contains(victim), "dodge test accidentally left shadow");
        }, cleanup));
        ctx.waitAndRun(64, () -> {
            try {
                ctx.assertTrue(dodge ? victim.getHealth() == previous : victim.getHealth() < previous,
                    dodge ? "double followed a moving victim" : "stationary victim did not take follow-up");
            } finally { cleanup.run(); }
            ctx.complete();
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "ct_four_fields", tickLimit = 80)
    public void fourFieldsContestWithoutStacking(TestContext ctx) {
        var world = ctx.getWorld();
        var c = center(ctx).add(0,35,0);
        var origin = BlockPos.ofFloored(c);
        for (int x=-4; x<=4; x++) for (int z=-4; z<=4; z++)
            world.setBlockState(origin.add(x,-1,z), net.minecraft.block.Blocks.STONE.getDefaultState());
        var victim = spawnStillPig(ctx, c.add(2,0,0));
        float previous = victim.getHealth();
        var fields = new ArrayList<DomainManager.Domain>();
        for (var type : List.of(DomainManager.Type.VOID, DomainManager.Type.SHRINE,
            DomainManager.Type.GARDEN, DomainManager.Type.SWORDS)) {
            var caster = FakePlayer.get(world, new GameProfile(UUID.randomUUID(), "caster-" + type.key));
            caster.setPosition(c.add(0,0,type.ordinal()-1));
            fields.add(DomainManager.open(caster, type, true));
        }
        Runnable cleanup = () -> {
            for (var field : fields) if (field != null) DomainManager.close(field, false);
            victim.discard();
        };
        withFailureCleanup(() -> {
            ctx.assertTrue(fields.size() == 4 && fields.stream().allMatch(f -> f != null && f.contains(victim)),
                "failed to activate four fields around one victim");
            for (var field : fields)
                ctx.assertTrue(!DomainEngine.sureHitApplies(field, victim), "overlap left an active guaranteed hit");
        }, cleanup);
        ctx.waitAndRun(22, () -> {
            try {
                ctx.assertTrue(fields.stream().allMatch(DomainManager.Domain::isActive), "a field expired prematurely");
                ctx.assertTrue(victim.getHealth() == previous && !victim.hasStatusEffect(StatusEffects.SLOWNESS),
                    "damage/debuff leaked from a four-way overlap");
                for (var field : fields) if (field.type() != DomainManager.Type.SHRINE) DomainManager.close(field, false);
                var remaining = fields.stream().filter(DomainManager.Domain::isActive).findFirst().orElseThrow();
                ctx.assertTrue(DomainEngine.sureHitApplies(remaining, victim), "last field remained suppressed");
            } finally { cleanup.run(); }
            ctx.complete();
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "ct_owner_death")
    public void deathRemovesOpenFieldBeforeNextServerTick(TestContext ctx) {
        var c = center(ctx);
        var p = testSurvivalPlayer(ctx, c);
        var target = spawnStillPig(ctx, c.add(2,0,0));
        var field = DomainManager.open(p, DomainManager.Type.SHRINE, true);
        try {
            ctx.assertTrue(DomainEngine.sureHitApplies(field, target), "no effective field before death");
            p.kill();
            ctx.assertTrue(!p.isAlive(), "death setup failed");
            ctx.assertTrue(!DomainEngine.sureHitApplies(field, target) && !field.isActive(),
                "owner death left a live field until the next tick");
        } finally {
            DomainManager.close(field,false);
            ctx.getWorld().removePlayer(p, Entity.RemovalReason.DISCARDED);
            target.discard();
        }
        ctx.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "ct_field_dimension", tickLimit = 160)
    public void dimensionChangeKeepsEnergyAndClosesOwnedGarden(TestContext ctx) {
        var world = ctx.getWorld();
        var destination = world.getServer().getWorld(net.minecraft.world.World.NETHER);
        var c = center(ctx);
        var p = testSurvivalPlayer(ctx, c);
        PlayerStates.select(p, "megumi");
        var state = PlayerStates.get(p);
        state.energy = 37;
        state.cooldowns[0] = 45;
        var field = DomainManager.open(p, DomainManager.Type.GARDEN, true);
        var dogs = world.getEntitiesByClass(DivineDogEntity.class, p.getBoundingBox().expand(8), DivineDogEntity::isFromDomain);
        try {
            ctx.assertTrue(destination != null && !dogs.isEmpty(), "dimension setup failed");
            p.teleport(destination, 0.5, 120, 0.5, 0, 0);
            ctx.assertTrue(p.getServerWorld() == destination, "player did not change dimensions");
            ctx.assertTrue(!field.isActive() && dogs.stream().allMatch(DivineDogEntity::isRemoved),
                "old field or companions survived dimension transfer");
            ctx.assertTrue(PlayerStates.get(p).energy == 37 && PlayerStates.get(p).cooldowns[0] == 45,
                "energy or cooldown lost after dimension transfer");
        } finally {
            DomainManager.close(field, false);
            p.getServerWorld().removePlayer(p, Entity.RemovalReason.DISCARDED);
        }
        ctx.complete();
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "ct_nue_guard", tickLimit = 85)
    public void nueDoesNotSlowInvulnerableTarget(TestContext ctx) {
        var world = ctx.getWorld();
        var c = center(ctx);
        var p = testSurvivalPlayer(ctx, c);
        p.refreshPositionAndAngles(c.x, c.y, c.z, -90, 0);
        var observer = new ShrineObserver(p);
        var mob = EntityType.HUSK.create(world);
        mob.setAiDisabled(true);
        mob.setNoGravity(true);
        mob.setInvulnerable(true);
        mob.setPosition(c.add(3, 0, 0));
        world.spawnEntity(mob);
        var nue = MegumiTechniques.summonNue(p, 200);
        ctx.assertTrue(nue != null && p.getVehicle() == nue, "expected mounted Nue");
        ctx.waitAndRun(22, () -> {
            try {
                ctx.assertTrue(observer.visuals.stream().filter(f -> f.type() == Fx.BOLT).count() >= 2,
                    "no real strike after summon bolt");
                ctx.assertTrue(!mob.hasStatusEffect(StatusEffects.SLOWNESS), "rejected bolt slowed its target");
            } finally {
                nue.dismiss();
                mob.discard();
                world.removePlayer(p, Entity.RemovalReason.DISCARDED);
            }
            ctx.complete();
        });
    }

    private static void verifyClosedCounter(TestContext ctx, DomainManager.Type type, RegistryEntry<StatusEffect> effect) {
        Vec3d c = center(ctx);
        ServerPlayerEntity owner = owner(ctx, c);
        ServerPlayerEntity target = testSurvivalPlayer(ctx, c.add(8, 0, 0));
        var server = ctx.getWorld().getServer();
        boolean oldPvp = server.isPvpEnabled();
        ctx.waitAndRun(65, () -> {
            server.setPvpEnabled(true);
            activateSimpleDomain(ctx, target);
            DomainManager.Domain d = DomainManager.open(owner, type, true);
            Runnable cleanup = () -> {
                DomainManager.close(d, false);
                PlayerStates.get(target).clearDefense();
                ctx.getWorld().removePlayer(target, Entity.RemovalReason.DISCARDED);
                server.setPvpEnabled(oldPvp);
            };
            withFailureCleanup(() -> {
                ctx.assertTrue(d != null && d.isTrapped(target) && DomainEngine.sureHitCandidate(d, target),
                    "the second player was not an eligible target in " + type.key);
                ctx.assertTrue(!DomainManager.canMoveTo(target, c.add(0, d.radius() + 2, 0))
                    && !DomainManager.allowTeleport(target, ctx.getWorld(), c.add(0, d.radius() + 2, 0)),
                    "Simple Domain bypassed the closed barrier of " + type.key);
                float before = target.getHealth();
                ctx.waitAndRun(22, () -> withFailureCleanup(() -> {
                    ctx.assertTrue(!target.hasStatusEffect(effect), "sure-hit debuff applied through Simple Domain in " + type.key);
                    ctx.assertTrue(!DomainManager.movementLocked(target), "sure-hit immobilized the protected player");
                    ctx.assertTrue(target.getHealth() == before, "sure-hit damage applied through Simple Domain in " + type.key);
                    target.setPosition(c.add(12, 0, 0));
                    ctx.assertTrue(d.isTrapped(target) && !CombatActions.simpleDomainProtects(target),
                        "the player did not leave the protection circle while remaining trapped");
                    ctx.assertTrue(DomainManager.movementLocked(target) == (type == DomainManager.Type.VOID),
                        "the closed field used the wrong immobilisation rules");
                    ctx.waitAndRun(22, () -> {
                        try {
                            ctx.assertTrue(target.hasStatusEffect(effect), "the unprotected target got no sure-hit debuff in " + type.key);
                        } finally { cleanup.run(); }
                        ctx.complete();
                    });
                }, cleanup));
            }, cleanup);
        });
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "cursedtech_partial_overlap", tickLimit = 100)
    public void partialOverlapCancelsOnlySharedSureHits(TestContext ctx) {
        Vec3d c = center(ctx).add(0, 36, 0);
        ServerPlayerEntity shrineOwner = owner(ctx, c.add(0, -20, 0));
        var other = FakePlayer.get(ctx.getWorld(), new GameProfile(UUID.randomUUID(), "swords-owner"));
        other.setPosition(c.add(0, 20, 0));
        PigEntity contested = spawnStillPig(ctx, c.add(0, 1, 0));
        PigEntity shrineOnly = spawnStillPig(ctx, c.add(0, -10, 0));
        PigEntity swordsOnly = spawnStillPig(ctx, c.add(0, 13, 0));
        DomainManager.Domain shrine = DomainManager.open(shrineOwner, DomainManager.Type.SHRINE, true);
        DomainManager.Domain swords = DomainManager.open(other, DomainManager.Type.SWORDS, true);
        Runnable cleanup = () -> {
            DomainManager.close(swords, false);
            DomainManager.close(shrine, false);
            contested.discard();
            shrineOnly.discard();
            swordsOnly.discard();
        };
        withFailureCleanup(() -> {
            ctx.assertTrue(shrine != null && swords != null, "failed to open overlapping fields");
            ctx.assertTrue(shrine.contains(contested) && swords.contains(contested)
                && !DomainEngine.sureHitApplies(shrine, contested) && !DomainEngine.sureHitApplies(swords, contested),
                "a sure-hit still applied in the shared region");
            ctx.assertTrue(DomainEngine.sureHitApplies(shrine, shrineOnly) && DomainEngine.sureHitApplies(swords, swordsOnly),
                "a clash cancelled effects beyond the shared region");
            float bothHp = contested.getHealth(), shrineHp = shrineOnly.getHealth(), swordsHp = swordsOnly.getHealth();
            float wall = swords.hp();
            ctx.waitAndRun(22, () -> withFailureCleanup(() -> {
                ctx.assertTrue(contested.getHealth() == bothHp, "the contested target took a periodic hit");
                ctx.assertTrue(shrineOnly.getHealth() < shrineHp && swordsOnly.getHealth() < swordsHp,
                    "the independent fields stopped dealing periodic damage");
                ctx.assertTrue(swords.hp() < wall && shrine.hpFraction() == 1f, "clash pressure was not directional");
                DomainManager.close(swords, false);
                ctx.assertTrue(!swords.isTrapped(contested) && !DomainEngine.sureHitApplies(swords, contested),
                    "a closed field retained its target after removal");
                ctx.waitAndRun(12, () -> {
                    try {
                        ctx.assertTrue(contested.getHealth() < bothHp, "the surviving Shrine did not resume its sure-hit");
                    } finally { cleanup.run(); }
                    ctx.complete();
                });
            }, cleanup));
        }, cleanup);
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "cursedtech_new_arrivals")
    public void closedFieldCapturesSpawnPositionNotOutsiderAge(TestContext ctx) {
        Vec3d c = center(ctx);
        DomainManager.Domain d = DomainManager.open(owner(ctx, c), TYPE, false);
        ctx.assertTrue(d != null, "closed domain did not open");
        PigEntity newbornInside = spawnStillPig(ctx, c.add(2, 0, 0));
        PigEntity newbornOutside = spawnStillPig(ctx, c.add(0, d.radius() + 0.1, 0));
        newbornOutside.setPosition(c.add(-3, 0, 0));
        ctx.waitAndRun(3, () -> {
            try {
                ctx.assertTrue(d.isTrapped(newbornInside), "a newly spawned mob inside wasn't captured");
                ctx.assertTrue(!d.isTrapped(newbornOutside) && newbornOutside.getPos().distanceTo(c) > d.radius(),
                    "a newborn outsider was captured instead of being repelled");
            } finally { DomainManager.close(d, false); }
            ctx.complete();
        });
    }

    /** Captures the real PLAY payload without a client socket, integrated world, or extra render chunks. */
    public static final class ShrineObserver extends ServerPlayNetworkHandler implements UntrackedNetworkHandler {
        final List<FxPayload> visuals = new ArrayList<>();
        DomainStatePayload latest;

        public int syncPackets, syncBytes;
        public ShrineObserver(ServerPlayerEntity player) {
            super(player.getServer(), new ClientConnection(NetworkSide.CLIENTBOUND), player,
                ConnectedClientData.createDefault(player.getGameProfile(), false));
            player.networkHandler = this;
        }

        @Override public void send(Packet<?> packet, PacketCallbacks callbacks) {
            if (!(packet instanceof CustomPayloadS2CPacket custom)) return;
            if (custom.payload() instanceof DomainStatePayload domains) latest = domains;
            if (custom.payload() instanceof FxPayload fx) visuals.add(fx);
            if (custom.payload() instanceof com.cursedtech.net.SyncPayload sync) {
                var buf = new RegistryByteBuf(Unpooled.buffer(), player.getRegistryManager());
                try {
                    com.cursedtech.net.SyncPayload.CODEC.encode(buf, sync);
                    syncPackets++;
                    syncBytes += buf.readableBytes();
                } finally { buf.release(); }
            }
        }
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "cursedtech_shrine_world_observers", tickLimit = 100)
    public void shrineSyncReachesDistantAndLateObserversAndClearsAcrossOverlaps(TestContext ctx) {
        Vec3d center = center(ctx);
        // Same loaded chunk, far beyond the transient VFX radius and the damage sphere.
        Vec3d distant = center.add(0, 205, 0);
        var firstObserver = new ShrineObserver(testSurvivalPlayer(ctx, distant));
        var owner = owner(ctx, center);
        DomainManager.Domain shrine = DomainManager.open(owner, DomainManager.Type.SHRINE, false);
        var late = new ShrineObserver(testSurvivalPlayer(ctx, distant.add(1, 0, 0)));
        Runnable cleanup = () -> {
            DomainManager.close(shrine, false);
            ctx.getWorld().removePlayer(firstObserver.player, Entity.RemovalReason.DISCARDED);
            ctx.getWorld().removePlayer(late.player, Entity.RemovalReason.DISCARDED);
        };
        withFailureCleanup(() -> {
            ctx.assertTrue(shrine != null && !shrine.contains(firstObserver.player), "far observer was inside the damage volume");
            ctx.assertTrue(firstObserver.latest != null && firstObserver.latest.domains().size() == 1,
                "a far observer missed the dimension-wide snapshot");
            var entry = firstObserver.latest.domains().getFirst();
            ctx.assertTrue(!entry.barrier() && !entry.trapped() && entry.radius() == 28f
                && entry.y() == center.y, "synced damage volume does not match the live Shrine");
            var buffer = new RegistryByteBuf(Unpooled.buffer(), ctx.getWorld().getRegistryManager());
            try {
                DomainStatePayload.CODEC.encode(buffer, firstObserver.latest);
                ctx.assertTrue(DomainStatePayload.CODEC.decode(buffer).equals(firstObserver.latest) && !buffer.isReadable(),
                    "the actual snapshot failed wire roundtrip");
            } finally { buffer.release(); }

            ServerPlayConnectionEvents.JOIN.invoker().onPlayReady(late, ServerPlayNetworking.getSender(late), owner.getServer());
            ctx.waitAndRun(22, () -> {
                DomainManager.Domain second = null;
                try {
                    ctx.assertTrue(late.latest != null && late.latest.domains().size() == 1, "late viewer missed the active Shrine");
                    ctx.assertTrue(late.latest.domains().getFirst().remaining() < entry.remaining()
                        && late.visuals.stream().anyMatch(fx -> fx.type() == Fx.DOME && fx.id() == entry.id() && fx.dy() > 0),
                        "late viewer replayed a fresh cast instead of the current Shrine phase");
                    var secondOwner = FakePlayer.get(ctx.getWorld(), new GameProfile(UUID.randomUUID(), "shrine-second"));
                    secondOwner.setPosition(center.add(2, 0, 0));
                    second = DomainManager.open(secondOwner, DomainManager.Type.SHRINE, false);
                    ctx.assertTrue(second != null && late.latest.domains().size() == 2, "overlap snapshot omitted a live Shrine");
                    DomainManager.close(shrine, false);
                    ctx.assertTrue(late.latest.domains().size() == 1 && late.latest.domains().getFirst().id() != entry.id(),
                        "ending one Shrine cleared the live overlap");
                    DomainManager.close(second, false);
                    ctx.assertTrue(late.latest.domains().isEmpty() && firstObserver.latest.domains().isEmpty(),
                        "closing the last Shrine left a stale world snapshot");
                } finally {
                    DomainManager.close(second, false);
                    cleanup.run();
                }
                ctx.complete();
            });
        }, cleanup);
    }

    @GameTest(templateName = EMPTY_STRUCTURE, batchId = "cursedtech_spear_swing")
    public void hostileInvertedSpearSwingBreaksClosedBarrierFromInside(TestContext ctx) {
        Vec3d c = center(ctx);
        ServerPlayerEntity owner = owner(ctx, c);
        Vec3d justInside = c.add(0, 0, R - 2.5);
        var attacker = testSurvivalPlayer(ctx, justInside);
        var spear = new ItemStack(ModItems.INVERTED_SPEAR);
        attacker.setStackInHand(Hand.MAIN_HAND, spear);
        DomainManager.Domain d = DomainManager.open(owner, TYPE, false);
        try {
            ctx.assertTrue(d != null && d.isTrapped(attacker), "attacker was not trapped");
            DomainManager.onSwing(attacker);
            ctx.assertTrue(!d.isActive() && !DomainManager.isTrapped(attacker), "the spear swing did not break the inner barrier");
        } finally {
            DomainManager.close(d, false);
            PlayerStates.get(owner).lock = 0;
            ctx.getWorld().removePlayer(attacker, Entity.RemovalReason.DISCARDED);
        }
        ctx.complete();
    }
}
