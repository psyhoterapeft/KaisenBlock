package com.cursedtech.domain;

import com.cursedtech.combat.CombatActions;

import com.cursedtech.CursedTech;
import com.cursedtech.Fx;
import com.cursedtech.Scheduler;
import com.cursedtech.Tech;
import com.cursedtech.ability.MegumiTechniques;
import com.cursedtech.ability.SukunaTechniques;
import com.cursedtech.ability.YutaBalance;
import com.cursedtech.audio.AudioEngine;
import com.cursedtech.config.ModConfig;
import com.cursedtech.entity.DivineDogEntity;
import com.cursedtech.entity.JogoEntity;
import com.cursedtech.combat.CombatRhythm;
import com.cursedtech.item.InvertedSpearItem;
import com.cursedtech.net.DomainStatePayload;
import com.cursedtech.registry.ModParticles;
import com.cursedtech.registry.ModSounds;
import com.cursedtech.state.PlayerState;
import com.cursedtech.state.PlayerStates;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.damage.DamageType;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Owns closed barrier membership and open field lifetimes. Sure-hit eligibility is resolved by DomainEngine. */
public final class DomainManager {
    public enum Form {
        CLOSED(true, true), OPEN(false, true), INCOMPLETE(false, false);
        public final boolean barrier, sureHit;
        Form(boolean barrier, boolean sureHit) {
            this.barrier = barrier;
            this.sureHit = sureHit;
        }
    }

    public enum Type {
        VOID("void", 0x8FD8FF, 19, DomainBalance.VOID_DURATION, Formatting.AQUA, Form.CLOSED),
        SHRINE("shrine", 0xC0101E, 28, 240, Formatting.DARK_RED, Form.OPEN),
        GARDEN("garden", 0x3A2A7A, 18, 220, Formatting.DARK_PURPLE, Form.INCOMPLETE),
        SWORDS("swords", 0xE5AFE9, 22, 280, Formatting.LIGHT_PURPLE, Form.CLOSED),
        COFFIN("coffin", CoffinRules.COLOR, CoffinRules.RADIUS, CoffinRules.DURATION, Formatting.GOLD, Form.CLOSED);

        public final String key;
        public final int color;
        public final double radius;
        public final int duration;
        public final Formatting format;
        public final boolean hasBarrier;
        public final Form form;

        Type(String key, int color, double radius, int duration, Formatting format, Form form) {
            this.key = key;
            this.color = color;
            this.radius = radius;
            this.duration = duration;
            this.format = format;
            this.form = form;
            this.hasBarrier = form.barrier;
        }
    }

    public static final RegistryKey<DamageType> ESCAPE_DAMAGE =
        RegistryKey.of(RegistryKeys.DAMAGE_TYPE, CursedTech.id("domain_escape"));

    private static final double REACH = 4.5;
    private static final int SWING_INTERVAL = 10;
    public static final int SHRINE_PULSE_INTERVAL = 10;
    private static final int FIELD_PULSE_INTERVAL = 20;

    public static final class Domain {
        final UUID owner;
        final LivingEntity ownerRef;
        final ServerWorld world;
        final Vec3d center;
        final Type type;
        final int fxId;
        final boolean effects;
        final SwordCopy swords;
        final float maxHp;
        final double radius;
        final int duration;
        final boolean brief;
        final long openedAt;
        final Set<UUID> trapped = new HashSet<>();
        final float castYaw;
        List<DivineDogEntity> gardenDogs = List.of();
        float hp;
        int age;

        Domain(LivingEntity owner, ServerWorld world, Vec3d center, Type type, boolean effects, boolean brief) {
            this.owner = owner.getUuid();
            this.ownerRef = owner;
            this.world = world;
            this.center = center;
            this.openedAt = world.getTime();
            this.castYaw = owner.getYaw();
            this.type = type;
            this.fxId = Fx.newId();
            this.effects = effects;
            this.brief = brief;
            this.radius = brief ? BriefVoidRules.RADIUS : type.radius;
            this.duration = brief ? BriefVoidRules.ACTIVE_TICKS : type.duration;
            this.swords = type == Type.SWORDS && effects && owner instanceof ServerPlayerEntity player ? new SwordCopy(player) : null;
            this.maxHp = type.hasBarrier
                ? Math.max(1f, ModConfig.get().barrierHp * DomainBalance.barrierMultiplier(type.key)) : 1f;
            this.hp = maxHp;
        }

        public Vec3d center() { return center; }
        public double radius() { return radius; }
        public int duration() { return duration; }
        boolean ownerValid() { return ownerRef.isAlive() && !ownerRef.isRemoved() && ownerRef.getWorld() == world; }
        boolean reaches(Vec3d at) { return at != null && at.squaredDistanceTo(center) <= radius * radius; }
        public Type type() { return type; }
        public float hp() { return hp; }
        public float hpFraction() { return type.hasBarrier ? Math.max(0f, hp / maxHp) : 1f; }
        public boolean isTrapped(Entity e) { return trapped.contains(e.getUuid()); }
        /** Closed domains require membership in the captured trapped set; open domains use their live radius. */
        public boolean contains(Entity e) {
            return e != null && e.isAlive() && e.getWorld() == world
                && reaches(e.getPos())
                && switch (type.form) {
                    case CLOSED -> trapped.contains(e.getUuid());
                    case OPEN -> true;
                    case INCOMPLETE -> ShadowFloor.covers(this, e);
                };
        }
        public boolean isActive() { return ACTIVE.contains(this); }
        public int remaining() { return Math.max(0, duration - age); }
    }

    private static final List<Domain> ACTIVE = new ArrayList<>();
    private static final List<Domain> VIEW = Collections.unmodifiableList(ACTIVE);
    private static final Map<UUID, Integer> LAST_SWING = new HashMap<>();
    private static boolean stopping;

    private DomainManager() {}

    public static void init() {
        ServerTickEvents.END_SERVER_TICK.register(DomainManager::tick);
        ServerLifecycleEvents.SERVER_STARTING.register(s -> {
            stopping = false;
            IMMOBILIZED.clear();MOVEMENT_SENT.clear();
            ACTIVE.clear();
            LAST_SWING.clear();
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(s -> stopping = true);
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> {
            IMMOBILIZED.clear();MOVEMENT_SENT.clear();
            ACTIVE.clear();
            LAST_SWING.clear();
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayerEntity p = handler.getPlayer();
            Scheduler.later(20, () -> {
                if (!p.isRemoved()) syncTo(p, true);
            });
        });
        ServerEntityEvents.ENTITY_LOAD.register(DomainManager::captureNewArrival);
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player, origin, destination) -> {
            boolean released = false;
            for (Domain d : List.copyOf(ACTIVE)) {
                if (d.world != origin) continue;
                Fx.removeFor(player, d.fxId);
                if (d.ownerRef == player) {
                    close(d, true);
                } else {
                    released |= d.trapped.remove(player.getUuid());
                    var anchors = IMMOBILIZED.get(d);
                    if (anchors != null) anchors.remove(player.getUuid());
                }
            }
            if (released) broadcast(origin);
            syncTo(player, true);
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> release(entity));
        UseItemCallback.EVENT.register((player, world, hand) -> {
            ItemStack stack = player.getStackInHand(hand);
            if (!world.isClient && (stack.isOf(Items.ENDER_PEARL) || stack.isOf(Items.CHORUS_FRUIT)) && isTrapped(player)) {
                player.sendMessage(Text.translatable("msg.cursedtech.barrier_blocks").formatted(Formatting.DARK_RED), true);
                return TypedActionResult.fail(stack);
            }
            return TypedActionResult.pass(stack);
        });
    }

    /** Capture mobs and summons at their world-entry position, not when a young outsider later walks in. */
    private static void captureNewArrival(Entity entity, ServerWorld world) {
        if (!(entity instanceof LivingEntity) || entity instanceof PlayerEntity || entity.age != 0
            || !entity.isAlive() || exempt(entity)) return;
        for (Domain d : ACTIVE) {
            if (d.world == world && d.type.hasBarrier
                && entity.squaredDistanceTo(d.center) <= d.radius() * d.radius()) {
                d.trapped.add(entity.getUuid());
            }
        }
    }

    // ---------------------------------------------------------------- queries

    public static boolean hasDomain(UUID owner) {
        for (Domain d : ACTIVE) if (d.owner.equals(owner)) return true;
        return false;
    }

    public static boolean owns(LivingEntity owner, Type type) {
        for (Domain d : ACTIVE) {
            if (d.ownerRef == owner && d.type == type && d.ownerValid() && d.contains(owner)) return true;
        }
        return false;
    }

    /** Stable token for optional Fuga synergy; another owner's or a reopened Shrine never matches it. */
    public static int ownShrineAt(ServerPlayerEntity owner, Vec3d at) {
        for (Domain d : ACTIVE) if (d.type == Type.SHRINE && d.effects && d.ownerRef == owner
            && d.ownerValid() && d.contains(owner) && d.reaches(at)) return d.fxId;
        return 0;
    }

    /** Target and boss must still share the active Coffin; overlapping fields do not stack a fire buff. */
    public static boolean coffinEmpowers(JogoEntity owner, Vec3d at) {
        for (Domain d : ACTIVE) if (d.type == Type.COFFIN && d.effects && d.ownerRef == owner
            && d.ownerValid() && d.contains(owner) && CoffinRules.armed(d.age) && d.reaches(at)) return true;
        return false;
    }

    public static List<Domain> active() {
        return VIEW;
    }

    public static boolean isTrapped(Entity e) {
        for (Domain d : ACTIVE) if (d.world == e.getWorld() && d.trapped.contains(e.getUuid())) return true;
        return false;
    }

    /** Owns a domain or is locked inside one. */
    public static boolean isInvolved(PlayerEntity p) {
        if (hasDomain(p.getUuid())) return true;
        for (Domain d : ACTIVE) {
            if (d.world == p.getWorld() && (d.type.hasBarrier ? d.isTrapped(p) : d.contains(p))) return true;
        }
        return false;
    }

    /** Player game mode and operator permissions never bypass a domain barrier. */
    public static boolean exempt(Entity e) { return DomainPlayerRules.exempt(e instanceof PlayerEntity,e.isSpectator()); }

    private static final Set<UUID> MOVEMENT_SENT=new HashSet<>();
    private static final Map<Domain,Map<UUID,Vec3d>> IMMOBILIZED=new java.util.WeakHashMap<>();
    private static boolean freeze(Domain d, LivingEntity e) {
        return e instanceof ServerPlayerEntity && d.effects && d.type.hasBarrier && d.type == Type.VOID
            && DomainEngine.sureHitApplies(d, e);
    }
    public static boolean movementLocked(Entity e){
        if(!(e instanceof ServerPlayerEntity player))return false;
        for(Domain d:ACTIVE)if(d.world==player.getWorld()&&freeze(d,player))return true;
        return false;
    }
    public static boolean allowTeleport(ServerPlayerEntity player,ServerWorld world,Vec3d to){
        boolean sameWorld=player.getWorld()==world;
        if(!DomainPlayerRules.permitsTeleport(sameWorld,isTrapped(player),movementLocked(player)))return false;
        if(sameWorld)return canMoveTo(player,to);
        for(Domain d:ACTIVE)if(d.type.hasBarrier&&d.world==world&&to.distanceTo(d.center)<d.radius()+1)return false;
        return true;
    }

    /** Recheck player packets on the server thread; tick enforcement remains the fallback. */
    public static void enforcePlayerPosition(ServerPlayerEntity p){
        if(!p.isAlive()||ACTIVE.isEmpty())return;
        for(Domain d:ACTIVE){
            if(d.world!=p.getWorld()||!d.type.hasBarrier)continue;
            Vec3d off=p.getPos().subtract(d.center);
            double distance=off.length(),half=p.getWidth()*.5,r=d.radius();
            boolean trapped=d.trapped.contains(p.getUuid());
            if((trapped&&distance>r-.35-half)||(!trapped&&distance<r+.3+half)){
                Vec3d n=distance<1e-4?new Vec3d(1,0,0):off.multiply(1/distance);
                double radius=trapped?Math.max(.5,r-1.2-half):r+.9+half;
                place(p,safeSpot(d.world,p,d.center.add(n.multiply(radius)),trapped?n.negate():n));
                p.setVelocity(Vec3d.ZERO);p.velocityModified=true;
            }
            if(trapped&&freeze(d,p)){
                var anchors=IMMOBILIZED.computeIfAbsent(d,key->new HashMap<>());
                Vec3d anchor=anchors.computeIfAbsent(p.getUuid(),key->p.getPos());
                if(p.squaredDistanceTo(anchor)>.0025||p.hasVehicle())place(p,anchor);
                p.setVelocity(Vec3d.ZERO);p.velocityModified=true;p.fallDistance=0;
            }
        }
    }

    /** Whether a technique may move the entity to the given point without crossing a barrier. */
    public static boolean canMoveTo(Entity e, Vec3d to) {
        if (exempt(e)) return true;
        for (Domain d : ACTIVE) {
            if (d.world != e.getWorld() || !d.type.hasBarrier) continue;
            double dist = to.distanceTo(d.center);
            if(!DomainPlayerRules.permitsDestination(d.trapped.contains(e.getUuid()),dist,d.radius()))return false;
        }
        return true;
    }

    // ---------------------------------------------------------------- open / close

    public static boolean open(ServerPlayerEntity p, Type type) {
        return open(p, type, true) != null;
    }

    /** Opens a player domain. effects = false only builds the barrier (used by tests). */
    public static Domain open(ServerPlayerEntity p, Type type, boolean effects) {
        return openPlayer(p, type, effects, false);
    }

    public static Domain openBriefVoid(ServerPlayerEntity p) {
        return openPlayer(p, Type.VOID, true, true);
    }

    private static Domain openPlayer(ServerPlayerEntity p, Type type, boolean effects, boolean brief) {
        if (type == Type.COFFIN || !p.isAlive() || p.isRemoved()) return null;
        if (hasDomain(p.getUuid())) {
            p.sendMessage(Text.translatable("msg.cursedtech.domain_active").formatted(Formatting.GRAY), true);
            return null;
        }
        return activate(new Domain(p, p.getServerWorld(), p.getPos(), type, effects, brief));
    }

    public static boolean canOpenCoffin(JogoEntity owner) {
        if (!(owner.getWorld() instanceof ServerWorld w) || owner.phase() != 3 || !owner.isAlive()
            || owner.isRemoved() || hasDomain(owner.getUuid())) return false;
        int n = 0;
        for (Domain d : ACTIVE) if (d.world == w && d.type == Type.COFFIN && ++n >= CoffinRules.WORLD_CAP) return false;
        return true;
    }

    /** The caller already reserved a fixed warning at this exact center. No force-loading. */
    public static Domain openCoffin(JogoEntity owner, Vec3d center) {
        if (!canOpenCoffin(owner) || center == null || !CoffinRules.sealable(owner.squaredDistanceTo(center))) return null;
        return activate(new Domain(owner, (ServerWorld)owner.getWorld(), center, Type.COFFIN, true, false));
    }

    private static Domain activate(Domain d) {
        LivingEntity owner = d.ownerRef;
        ServerWorld w = d.world;
        Type type = d.type;
        double r = d.radius;
        if (type.hasBarrier) {
            for (LivingEntity e : w.getEntitiesByClass(LivingEntity.class, box(d.center, r),
                e -> e.isAlive() && !exempt(e) && d.reaches(e.getPos()))) {
                d.trapped.add(e.getUuid());
            }
            // Some entity queries omit spectators; include world players explicitly to retain barrier policy.
            for(ServerPlayerEntity player:w.getPlayers())
                if(player.isAlive()&&d.reaches(player.getPos()))d.trapped.add(player.getUuid());
            d.trapped.add(owner.getUuid());
        }
        ACTIVE.add(d);
        if (d.effects && type == Type.VOID) {
            Map<UUID,Vec3d> anchors=IMMOBILIZED.computeIfAbsent(d,key->new HashMap<>());
            for(UUID id:d.trapped)if(w.getEntity(id) instanceof LivingEntity living&&freeze(d,living)
                &&living.squaredDistanceTo(d.center)<(r-1)*(r-1))anchors.put(id,living.getPos());
        }

        Fx.sendAll(w, Fx.DOME, d.center, domeMetadata(d), type.color, (float) r, d.duration, d.fxId);
        Fx.send(w, Fx.RING, d.center.add(0, 0.1, 0), type.color, (float) r, d.brief ? 6 : 24);
        Fx.flashArea(w, d.center, r * 1.4, type == Type.VOID ? 0xFFFFFF : type.color, d.brief ? 0.12f : 0.18f);
        Fx.shake(w, d.center, d.brief ? .55f : 1.15f, d.brief ? 4 : 16, r * 1.8);
        if (type == Type.COFFIN) {
            AudioEngine.impact(w, d.center, "jogo");
        } else if (!d.brief) {
            AudioEngine.impact(w, d.center, "domain");
            Tech.sound(w, d.center, SoundEvents.ENTITY_ELDER_GUARDIAN_CURSE, 2f, 0.6f);
            Tech.sound(w, d.center, SoundEvents.BLOCK_BEACON_ACTIVATE, 3f, 0.5f);
            Tech.sound(w, d.center, SoundEvents.BLOCK_END_PORTAL_SPAWN, 1f, 1.2f);
        }

        if (type.hasBarrier && !d.brief) {
            for (ServerPlayerEntity sp : w.getPlayers()) {
                if (sp == owner || !d.isTrapped(sp)) continue;
                boolean quitPenalty = penalizeDisconnect(sp, Text.translatable("disconnect.quitting"), false);
                String key = quitPenalty ? "msg.cursedtech.trapped_competitive" : "msg.cursedtech.trapped";
                sp.sendMessage(Text.translatable(key).formatted(Formatting.RED), false);
            }
        }
        if (type == Type.GARDEN && d.effects && owner instanceof ServerPlayerEntity player)
            d.gardenDogs = MegumiTechniques.spawnDogs(player, 4, d.duration, true);
        broadcast(w);
        return d;
    }

    /** Closes the owner's domain (e.g. Inverted Spear hit). The owner burns out. */
    public static void closeFor(UUID owner) {
        for (Domain d : new ArrayList<>(ACTIVE)) if (d.owner.equals(owner)) close(d, true);
    }

    /** Explicit entity invalidation must release this exact owner, even during chunk unload. */
    public static void closeOwned(Entity owner, boolean burnout) {
        if (ACTIVE.isEmpty()) return;
        for (Domain d : new ArrayList<>(ACTIVE)) if (d.ownerRef == owner) close(d, burnout);
    }

    public static void close(Domain d, boolean burnout) {
        IMMOBILIZED.remove(d);
        if (!ACTIVE.remove(d)) return;
        ServerWorld w = d.world;
        d.trapped.clear();
        for (DivineDogEntity dog : d.gardenDogs) {
            if (!dog.isRemoved()) dog.dismiss();
        }
        Fx.remove(w, d.fxId);
        Fx.send(w, Fx.RING, d.center.add(0, 0.2, 0), d.type.color, (float) d.radius, 18);
        if (d.type.hasBarrier) {
            Tech.sound(w, d.center, SoundEvents.BLOCK_GLASS_BREAK, 2f, 0.5f);
            Tech.sound(w, d.center, ModSounds.BARRIER_BREAK, 2.5f, 1f);
        }
        Tech.particle(w, d.type == Type.COFFIN || !d.type.hasBarrier ? ParticleTypes.ASH : ParticleTypes.END_ROD,
            d.center.add(0, 2, 0), 24, d.radius * 0.5, 0.05);
        int ticks = ModConfig.get().burnoutTicks;
        if (burnout && d.ownerValid() && d.ownerRef instanceof JogoEntity jogo) jogo.onCoffinCollapsed(w);
        if (burnout && ticks > 0 && d.ownerRef instanceof ServerPlayerEntity o && o.isAlive() && !o.isRemoved()) {
            PlayerState st = PlayerStates.get(o);
            st.lock = Math.max(st.lock, ticks);
            if (!(o instanceof FakePlayer)) {
                o.sendMessage(Text.translatable("msg.cursedtech.burnout", ticks / 20).formatted(Formatting.DARK_GRAY), true);
                PlayerStates.sync(o);
            }
        }
        broadcast(w);
    }

    // ---------------------------------------------------------------- barrier damage

    /** Damages a CLOSED barrier from either side. The Inverted Spear can shatter it immediately. */
    public static boolean hitBarrier(Domain d, Vec3d at, float amount, Entity attacker, boolean pierce) {
        boolean fromInside = d != null && attacker != null && d.isTrapped(attacker);
        return hitBarrier(d, at, amount, attacker, pierce, fromInside);
    }

    private static boolean hitBarrier(Domain d, Vec3d at, float amount, Entity attacker,
                                      boolean pierce, boolean fromInside) {
        if (d == null || at == null || !ACTIVE.contains(d) || !d.type.hasBarrier
            || (attacker != null && attacker.getWorld() != d.world)) return false;
        boolean allied = attacker != null && (attacker == d.ownerRef
            || Tech.isAlly(d.ownerRef, attacker) || Tech.isAlly(attacker, d.ownerRef));
        if (!DomainBarrierRules.canDamage(d.type.hasBarrier, allied, amount, pierce)) return false;
        ServerWorld w = d.world;
        if (!pierce) {
            d.hp -= Math.max(0.5f, amount);
            Fx.send(w, Fx.RING, at, d.type.color, 1.6f, 8);
            Vec3d rippleN = at.subtract(d.center);
            if (fromInside) rippleN = rippleN.negate();
            Fx.send(w, Fx.RIPPLE, d.center, rippleN.lengthSquared() > 1.0E-6 ? rippleN.normalize() : new Vec3d(0, 1, 0),
                d.type.color, (float) d.radius, 16, d.fxId);
            Tech.particle(w, ModParticles.SPARK, at, 10, 0.3, 0.25);
            Tech.sound(w, at, ModSounds.BARRIER_HIT, 1.6f, 0.85f + w.getRandom().nextFloat() * 0.3f);
            Tech.particle(w, ParticleTypes.ENCHANTED_HIT, at, 12, 0.3, 0.2);
            Tech.sound(w, at, SoundEvents.BLOCK_AMETHYST_BLOCK_HIT, 1.4f, 0.5f + w.getRandom().nextFloat() * 0.3f);
            if (attacker instanceof ServerPlayerEntity sp && !(sp instanceof FakePlayer)) {
                sp.sendMessage(Text.translatable("msg.cursedtech.barrier_hp", Math.max(0, Math.round(d.hpFraction() * 100)))
                    .formatted(d.type.format), true);
            }
            if (d.hp > 0) {
                broadcast(w);
                return false;
            }
        }
        Tech.sound(w, at, SoundEvents.BLOCK_GLASS_BREAK, 3f, 0.4f);
        Tech.sound(w, d.center, SoundEvents.ENTITY_GENERIC_EXPLODE, 1.5f, 0.6f);
        Tech.particle(w, ParticleTypes.END_ROD, at, 40, 1.0, 0.15);
        Fx.shake(w, d.center, 1.2f, 12, d.radius * 2);
        Text msg = Text.translatable("msg.cursedtech.barrier_broken").formatted(Formatting.GOLD, Formatting.BOLD);
        for (ServerPlayerEntity sp : w.getPlayers()) {
            if (sp.squaredDistanceTo(d.center) < d.radius * d.radius * 9) sp.sendMessage(msg, true);
        }
        close(d, true);
        return true;
    }

    /** A melee swing can strike the nearest CLOSED barrier from either side. */
    public static void onSwing(ServerPlayerEntity p) {
        if (ACTIVE.isEmpty() || p.isSpectator() || p.getServer() == null) return;
        int now = p.getServer().getTicks();
        Integer last = LAST_SWING.get(p.getUuid());
        if (last != null && now - last < SWING_INTERVAL) return;
        Vec3d eye = p.getEyePos();
        Vec3d look = p.getRotationVec(1.0f);
        Vec3d end = eye.add(look.multiply(REACH));
        Domain nearest = null;
        Vec3d impact = null;
        boolean fromInside = false;
        double first = Double.POSITIVE_INFINITY;
        for (Domain d : new ArrayList<>(ACTIVE)) {
            if (d.world != p.getServerWorld() || !d.type.hasBarrier) continue;
            double t = DomainEngine.crossing(eye, end, d.center, d.radius());
            if (!DomainBarrierRules.blocksSegment(true, t) || t >= first) continue;
            first = t;
            nearest = d;
            impact = eye.add(end.subtract(eye).multiply(t));
            fromInside = eye.squaredDistanceTo(d.center) < d.radius() * d.radius();
        }
        if (nearest == null) return;
        LAST_SWING.put(p.getUuid(), now);
        boolean spear = p.getMainHandStack().getItem() instanceof InvertedSpearItem;
        float dmg = (float) p.getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE);
        hitBarrier(nearest, impact, dmg, p, spear, fromInside);
    }

    /** Stops technique projectiles at the barrier. Power zero checks the boundary without feedback or damage. */
    public static boolean blockProjectile(ServerWorld w, Vec3d from, Vec3d to, Entity shooter, float power) {
        if (ACTIVE.isEmpty() || (shooter != null && exempt(shooter))) return false;
        Domain nearest = null;
        double first = Double.POSITIVE_INFINITY;
        for (Domain d : ACTIVE) {
            if (d.world != w || !d.type.hasBarrier) continue;
            double t = DomainEngine.crossing(from, to, d.center, d.radius());
            if (DomainBarrierRules.blocksSegment(d.type.hasBarrier, t) && t < first) {
                first = t;
                nearest = d;
            }
        }
        if (nearest == null) return false;
        if (power <= 0) return true;
        Vec3d at = from.add(to.subtract(from).multiply(first));
        boolean fromInside = from.squaredDistanceTo(nearest.center) < nearest.radius() * nearest.radius();
        hitBarrier(nearest, at, power * 1.5f, shooter, false, fromInside);
        return true;
    }

    // ---------------------------------------------------------------- leaving the game

    /** Cleanup is independent of penalties: even an OPEN field must end before a reconnect. */
    public static void onDisconnect(ServerPlayerEntity p, Text reason) {
        if (p == null) return;
        UUID id = p.getUuid();
        boolean menuQuit = DisconnectPolicy.consumeMenuQuit(p);
        MOVEMENT_SENT.remove(id);
        LAST_SWING.remove(id);
        if (ACTIVE.isEmpty()) return;
        Domain d = null;
        Domain owned = null;
        for (Domain x : ACTIVE) {
            if (x.ownerRef == p) owned = x;
            if (x.trapped.remove(id) && d == null && x.world == p.getServerWorld()) d = x;
            var anchors = IMMOBILIZED.get(x);
            if (anchors != null) anchors.remove(id);
        }
        if (owned != null) close(owned, false);
        if (d == null || !p.isAlive()) return;
        if (!penalizeDisconnect(p, reason, menuQuit)) return;

        ServerWorld w = p.getServerWorld();
        Entity killer = d.ownerRef == p ? null : d.ownerRef;
        p.damage(escapeSource(w, killer), 1.0E6f);
        if (p.isAlive()) p.damage(escapeSource(w, null), 1.0E6f);
        if (p.isAlive()) p.kill();
        CursedTech.LOGGER.info("{} left the game while locked in a domain: counted as death", p.getName().getString());
    }

    /** The warning and actual disconnect use the same exemption and configuration decision. */
    private static boolean penalizeDisconnect(ServerPlayerEntity p, Text reason, boolean menuQuit) {
        MinecraftServer server = p.getServer();
        return server != null && DisconnectPolicy.penalize(ModConfig.get(), reason,
            stopping || server.isStopping() || !server.isRunning(), server.isHost(p.getGameProfile()), menuQuit);
    }

    public static DamageSource escapeSource(World w, Entity attacker) {
        return new DamageSource(w.getRegistryManager().get(RegistryKeys.DAMAGE_TYPE).entryOf(ESCAPE_DAMAGE), attacker);
    }

    public static void release(Entity e) {
        boolean changed = false;
        Domain owned = null;
        for (Domain d : ACTIVE) {
            if (d.ownerRef == e && !e.isAlive()) owned = d;
            changed |= d.trapped.remove(e.getUuid());
            var anchors=IMMOBILIZED.get(d);if(anchors!=null)anchors.remove(e.getUuid());
        }
        // AFTER_DEATH can run while a different field is applying its pulse. Close outside the
        // live iterator, before a later domain in the same tick can use a deceased caster.
        if (owned != null) close(owned, false);
        else if (changed && e.getWorld() instanceof ServerWorld sw) broadcast(sw);
    }

    // ---------------------------------------------------------------- ticking

    private static void tick(MinecraftServer server) {
        if (ACTIVE.isEmpty() && MOVEMENT_SENT.isEmpty()) return;
        if (ACTIVE.size()>1 && server.getTicks() % DomainBalance.CLASH_INTERVAL_TICKS == 0)
            DomainEngine.resolveClashes(new ArrayList<>(ACTIVE));
        Set<ServerWorld> refresh = null;
        for (Domain d : new ArrayList<>(ACTIVE)) {
            if (!d.isActive()) continue; // closed by a previous field during this tick
            if (!d.ownerValid()) {
                close(d, d.ownerRef instanceof ServerPlayerEntity && d.ownerRef.isAlive() && !d.ownerRef.isRemoved());
                continue;
            }
            // Scheduler opens brief Void earlier in END_SERVER_TICK. The opening tick has no lost beat.
            if (d.brief && d.world.getTime() == d.openedAt) continue;
            d.age++;
            if (d.age >= d.duration) {
                close(d, true);
                continue;
            }
            boolean changed = d.type.hasBarrier && enforce(d);
            if (d.effects) {
                if (d.type == Type.COFFIN) tickCoffin(d);
                else if (d.ownerRef instanceof ServerPlayerEntity owner) {
                    if (d.brief) tickBriefVoid(d, owner);
                    else tickDomain(d, owner);
                }
            }
            if (changed || d.age % 20 == 0) {
                if (refresh == null) refresh = new HashSet<>();
                refresh.add(d.world);
            }
        }
        if (refresh != null) for (ServerWorld world : refresh) broadcast(world);
        if(!ACTIVE.isEmpty()||!MOVEMENT_SENT.isEmpty())
            for(ServerPlayerEntity p:server.getPlayerManager().getPlayerList())
                if(movementLocked(p)!=MOVEMENT_SENT.contains(p.getUuid()))syncTo(p,false);
    }

    /** Keeps trapped entities inside and everyone else outside. Returns true if the trapped set changed. */
    private static boolean enforce(Domain d) {
        if (!d.type.hasBarrier) return false;
        ServerWorld w = d.world;
        Vec3d c = d.center;
        double r = d.radius;
        boolean changed = false;

        Map<UUID,Vec3d> anchors=IMMOBILIZED.computeIfAbsent(d,key->new HashMap<>());
        Iterator<UUID> it = d.trapped.iterator();
        while (it.hasNext()) {
            UUID trappedId=it.next();
            Entity ent = w.getEntity(trappedId);
            if (!(ent instanceof LivingEntity e) || !e.isAlive() || exempt(e)) {
                anchors.remove(trappedId);
                it.remove();
                changed = true;
                continue;
            }
            Vec3d off = e.getPos().subtract(c);
            double dist = off.length();
            double half = e.getWidth() * 0.5;
            if (dist <= r - 0.35 - half) {
                if(freeze(d,e)){
                    Vec3d anchor=anchors.computeIfAbsent(trappedId,key->e.getPos());
                    if(e.squaredDistanceTo(anchor)>.0025||e.hasVehicle())place(e,anchor);
                    e.setVelocity(Vec3d.ZERO);e.velocityModified=true;e.fallDistance=0;
                }else anchors.remove(trappedId);
                continue;
            }
            Vec3d n = dist < 1.0E-4 ? new Vec3d(1, 0, 0) : off.multiply(1.0 / dist);
            Vec3d target = safeSpot(w, e, c.add(n.multiply(Math.max(0.5, r - 1.2 - half))), n.negate());
            place(e, target);
            Vec3d v = e.getVelocity();
            double out = v.dotProduct(n);
            if (out > 0) {
                e.setVelocity(v.subtract(n.multiply(out)));
                e.velocityModified = true;
            }
            if (e instanceof ServerPlayerEntity sp && d.age % 10 == 0) {
                sp.sendMessage(Text.translatable("msg.cursedtech.barrier_blocks").formatted(Formatting.DARK_RED), true);
            }
            if (d.age % 4 == 0) Tech.particle(w, ParticleTypes.ENCHANTED_HIT, c.add(n.multiply(r)), 6, 0.3, 0.05);
        }

        for (LivingEntity e : w.getEntitiesByClass(LivingEntity.class, box(c, r + 1.5),
            e -> e.isAlive() && !d.trapped.contains(e.getUuid()) && !exempt(e))) {
            Vec3d off = e.getPos().subtract(c);
            double dist = off.length();
            double half = e.getWidth() * 0.5;
            if (dist >= r + 0.3 + half) continue;
            Vec3d n = dist < 1.0E-4 ? new Vec3d(1, 0, 0) : off.multiply(1.0 / dist);
            Vec3d target = safeSpot(w, e, c.add(n.multiply(r + 0.9 + half)), n);
            place(e, target);
            Vec3d v = e.getVelocity();
            double in = v.dotProduct(n);
            if (in < 0) {
                e.setVelocity(v.subtract(n.multiply(in)));
                e.velocityModified = true;
            }
            if (e instanceof ServerPlayerEntity sp && d.age % 10 == 0) {
                sp.sendMessage(Text.translatable("msg.cursedtech.barrier_outside").formatted(d.type.format), true);
            }
        }
        return changed;
    }

    private static void place(LivingEntity e, Vec3d t) {
        if (e.hasVehicle()) e.stopRiding();
        if (e.hasPassengers()) e.removeAllPassengers(); // a pulled-back mount (Nue) must not carry its rider out
        if (e instanceof ServerPlayerEntity sp) sp.networkHandler.requestTeleport(t.x, t.y, t.z, sp.getYaw(), sp.getPitch());
        else e.requestTeleport(t.x, t.y, t.z);
        e.fallDistance = 0;
    }

    /** Nearest free spot for the entity around target, stepping along step. */
    private static Vec3d safeSpot(ServerWorld w, Entity e, Vec3d target, Vec3d step) {
        for (int s = 0; s <= 6; s++) {
            Vec3d base = target.add(step.multiply(s * 0.5));
            for (int dy = 0; dy <= 3; dy++) {
                Vec3d cand = base.add(0, dy, 0);
                if (w.isSpaceEmpty(e, e.getBoundingBox().offset(cand.subtract(e.getPos())))) return cand;
            }
        }
        return target;
    }

    private static Vec3d intersect(Vec3d a, Vec3d b, Vec3d c, double r) {
        boolean aIn = a.squaredDistanceTo(c) < r * r;
        Vec3d lo = a;
        Vec3d hi = b;
        for (int i = 0; i < 16; i++) {
            Vec3d mid = lo.add(hi).multiply(0.5);
            if ((mid.squaredDistanceTo(c) < r * r) == aIn) lo = mid;
            else hi = mid;
        }
        return lo.add(hi).multiply(0.5);
    }

    private static Box box(Vec3d c, double r) {
        return new Box(c.x - r, c.y - r, c.z - r, c.x + r, c.y + r, c.z + r);
    }

    // ---------------------------------------------------------------- client sync

    static void syncWorld(ServerWorld w) { broadcast(w); }

    private static void broadcast(ServerWorld w) {
        for (ServerPlayerEntity p : w.getPlayers()) syncTo(p, false);
    }

    /** Keeps late-arriving clients on the same scene timeline as players who saw the expansion. */
    static Vec3d domeMetadata(Domain d) {
        double detail = switch (d.type) {
            case VOID, SHRINE -> d.castYaw;
            case SWORDS -> d.swords == null ? 0 : d.swords.spentMask();
            default -> 0;
        };
        return new Vec3d(d.type.ordinal(), d.age, detail);
    }

    private static void syncTo(ServerPlayerEntity p, boolean withFx) {
        if (p instanceof FakePlayer || p.isRemoved()) return;
        ServerWorld w = p.getServerWorld();
        List<DomainStatePayload.Entry> list = new ArrayList<>();
        for (Domain d : ACTIVE) {
            if (d.world != w) continue;
            list.add(new DomainStatePayload.Entry(d.fxId, d.center.x, d.center.y, d.center.z, (float) d.radius,
                d.type.ordinal(), d.trapped.contains(p.getUuid()), d.hpFraction(),
                d.type.hasBarrier, d.remaining(), d.duration));
            if (withFx) {
                Fx.sendTo(p, Fx.DOME, d.center, domeMetadata(d), d.type.color, (float) d.radius,
                    d.remaining(), d.fxId);
            }
        }
        boolean locked=movementLocked(p);
        if(locked)MOVEMENT_SENT.add(p.getUuid());else MOVEMENT_SENT.remove(p.getUuid());
        ServerPlayNetworking.send(p, new DomainStatePayload(list, exempt(p),locked));
    }

    // ---------------------------------------------------------------- sure-hit effects

    private static void considerTarget(Domain d, LivingEntity e, List<LivingEntity> targets) {
        switch (DomainEngine.sureHit(d, e)) {
            case APPLIES -> targets.add(e);
            case COUNTERED -> {
                if (d.type != Type.SHRINE || ModConfig.get().shrineDps > 0) {
                    CombatActions.simpleDomainRipple((ServerPlayerEntity) e);
                }
            }
            default -> { }
        }
    }

    private static List<LivingEntity> trappedTargets(Domain d) {
        List<LivingEntity> targets = new ArrayList<>();
        for (UUID id : d.trapped) if (d.world.getEntity(id) instanceof LivingEntity e) considerTarget(d, e, targets);
        return targets;
    }

    private static void tickBriefVoid(Domain d, ServerPlayerEntity owner) {
        // This 4-tick field cannot wait for the ordinary 20-tick pulse.
        if (d.age != BriefVoidRules.PULSE_TICK) return;
        Fx.send(d.world, Fx.DOMAIN_PULSE, d.center, new Vec3d(1,0,0), d.type.color, 0, 0, d.fxId);
        for (LivingEntity victim : trappedTargets(d)) {
            if (!d.isActive() || !d.ownerValid()) break;
            if (Tech.hurtDomain(victim, owner, BriefVoidRules.PULSE_DAMAGE, true) && victim.isAlive()) {
                CombatRhythm.stagger(victim, BriefVoidRules.STAGGER_TICKS);
                victim.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, BriefVoidRules.STAGGER_TICKS, 3, false, false, false));
            }
        }
    }

    private static void tickCoffin(Domain d) {
        if (!CoffinRules.pulses(d.age)) return;
        Fx.send(d.world, Fx.DOMAIN_PULSE, d.center, new Vec3d(CoffinRules.pulseIndex(d.age),0,0), d.type.color, 0, 0, d.fxId);
        float damage = CoffinRules.pulseDamage(d.age);
        for (LivingEntity victim : trappedTargets(d)) {
            if (!d.isActive() || !d.ownerValid()) break;
            // Pure heat contact, not fire blocks, debris collisions or a second vanilla burn DoT.
            Tech.hurtDomain(victim, d.ownerRef, damage, true);
        }
    }

    private static void tickDomain(Domain d, ServerPlayerEntity owner) {
        ServerWorld w = d.world;
        Random rnd = w.getRandom();
        double r = d.radius;
        if (d.age % 3 == 0) {
            for (int i = 0; i < 4; i++) {
                double th = rnd.nextDouble() * Math.PI * 2;
                double ph = rnd.nextDouble() * Math.PI * 0.5;
                double rr = r * (0.3 + rnd.nextDouble() * 0.7);
                Vec3d pos = d.center.add(Math.cos(th) * Math.cos(ph) * rr, Math.sin(ph) * rr, Math.sin(th) * Math.cos(ph) * rr);
                switch (d.type) {
                    case VOID -> Tech.particle(w, rnd.nextBoolean() ? ParticleTypes.END_ROD : ParticleTypes.ELECTRIC_SPARK, pos, 1, 0.1, 0.01);
                    case SHRINE -> Tech.dust(w, 0x8A0010, 1.5f, pos, 1, 0.1);
                    case GARDEN -> {
                        double floor = ShadowFloor.surface(w, d.center, pos.x, pos.z, owner);
                        if (Double.isFinite(floor))
                            Tech.particle(w, ModParticles.SHADOW, new Vec3d(pos.x, floor + .2, pos.z), 2, .4, .02);
                    }
                    case SWORDS -> Tech.dust(w, d.type.color, 0.8f, pos, 1, 0.1);
                }
            }
        }
        int interval = switch (d.type) {
            case SHRINE -> SHRINE_PULSE_INTERVAL;
            case SWORDS -> YutaBalance.SWORD_INTERVAL;
            default -> FIELD_PULSE_INTERVAL;
        };
        boolean pulse = d.age % interval == 0;
        if (d.type == Type.GARDEN) {
            ShadowFloor.empower(d, owner);
            if (pulse) Fx.send(w, Fx.DOMAIN_PULSE, d.center, new Vec3d(d.age / interval,0,0), d.type.color,0,0,d.fxId);
            return;
        }
        List<LivingEntity> targets = new ArrayList<>();
        // Shrine has no target effect between strikes. The other domains apply ongoing debuffs.
        if (d.type != Type.SHRINE || pulse) {
            if (d.type.hasBarrier) {
                for (UUID id : d.trapped) {
                    if (w.getEntity(id) instanceof LivingEntity e) considerTarget(d, e, targets);
                }
            } else {
                // OPEN Shrine applies sure-hit to every eligible hostile target in range; nobody is trapped.
                for (LivingEntity e : w.getEntitiesByClass(LivingEntity.class, box(d.center, r), LivingEntity::isAlive)) {
                    considerTarget(d, e, targets);
                }
            }
        }
        if (pulse) {
            Fx.send(w, Fx.DOMAIN_PULSE, d.center, new Vec3d(d.age / interval, 0, 0), d.type.color, 0, 0, d.fxId);
        }
        switch (d.type) {
            case VOID -> {
                for (LivingEntity e : targets) {
                    e.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 10, 10, false, false, false));
                    e.addStatusEffect(new StatusEffectInstance(StatusEffects.WEAKNESS, 10, 6, false, false, false));
                    e.addStatusEffect(new StatusEffectInstance(StatusEffects.MINING_FATIGUE, 10, 5, false, false, false));
                    if (e instanceof MobEntity m) {
                        m.setTarget(null);
                        m.getNavigation().stop();
                    }
                    e.setVelocity(0, Math.min(0, e.getVelocity().y), 0);
                    e.velocityModified = true;
                    if (pulse) Tech.hurtDomain(e, owner, DomainBalance.VOID_PULSE_DAMAGE, false);
                }
            }
            case SHRINE -> {
                owner.addStatusEffect(new StatusEffectInstance(StatusEffects.STRENGTH, 20, 1, false, false, false));
                if (pulse) {
                    // Respects invulnerability frames; armor softens the damage by up to 50%.
                    float base = ModConfig.get().shrineDps * 3f * (SHRINE_PULSE_INTERVAL / 20f);
                    int fx = 0;
                    for (LivingEntity e : targets) {
                        float k = 1f - Math.min(20, e.getArmor()) / 40f;
                        Tech.hurtDomain(e, owner, base * k, true);
                        if (fx++ < 4) {
                            Vec3d c = e.getPos().add(0, e.getHeight() * 0.5, 0);
                            Fx.send(w, Fx.SLASH, c, new Vec3d(rnd.nextDouble() - 0.5, rnd.nextDouble() - 0.5, rnd.nextDouble() - 0.5),
                                SukunaTechniques.CRIMSON, 1.2f + e.getWidth(), 6, 0);
                        }
                    }
                }
                if (d.age % 3 == 0) {
                    double angle = rnd.nextDouble() * Math.PI * 2;
                    double dist = Math.sqrt(rnd.nextDouble()) * r * 0.9;
                    Vec3d pos = d.center.add(Math.cos(angle) * dist, rnd.nextDouble() * 4, Math.sin(angle) * dist);
                    Fx.send(w, Fx.SLASH, pos, new Vec3d(rnd.nextDouble() - 0.5, rnd.nextDouble() - 0.5, rnd.nextDouble() - 0.5),
                        SukunaTechniques.CRIMSON, 1.5f + rnd.nextFloat() * 2, 6, 0);
                    if (d.age % 9 == 0) {
                        var terrain=com.cursedtech.combat.DestructionEngine.Profile.SHRINE;
                        for(int j=0;j<3;j++){
                            double a=rnd.nextDouble()*Math.PI*2;
                            double rr=Math.sqrt(rnd.nextDouble())*Math.max(1,r-3);
                            Vec3d cut=d.center.add(Math.cos(a)*rr,-1+rnd.nextDouble()*2.5,Math.sin(a)*rr);
                            com.cursedtech.combat.DestructionEngine.sphere(w,owner,cut,2.4,terrain);
                            Fx.send(w,Fx.SLASH,cut,new Vec3d(Math.cos(a),.2,Math.sin(a)),SukunaTechniques.CRIMSON,2.6f,6,0);
                        }
                        Tech.sound(w, pos, SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, 0.6f, 1.2f + rnd.nextFloat() * 0.5f);
                    }
                }
            }
            case SWORDS -> {
                owner.addStatusEffect(new StatusEffectInstance(StatusEffects.HASTE, 12, 0, false, false, false));
                int visual=0;
                for (LivingEntity e : targets) {
                    e.addStatusEffect(new StatusEffectInstance(StatusEffects.WEAKNESS, 12, 0, false, false, false));
                    if(pulse&&Tech.hurtDomain(e,owner,YutaBalance.SWORD_DAMAGE,true)&&visual++<8){
                        Vec3d at=e.getBoundingBox().getCenter();
                        double angle=rnd.nextDouble()*Math.PI*2;
                        Vec3d axis=new Vec3d(Math.cos(angle),.45,Math.sin(angle)).normalize();
                        Fx.send(w,Fx.YUTA_TRACE,at.subtract(axis.multiply(1.7)),axis.multiply(3.4),com.cursedtech.ability.YutaTechniques.COLOR,.8f,9,0);
                    }
                }
            }
        }
    }
}
