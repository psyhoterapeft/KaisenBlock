package com.cursedtech.ability;

import com.cursedtech.Fx;
import com.cursedtech.Tech;
import com.cursedtech.combat.ShadowRules;
import com.cursedtech.domain.DomainEngine;
import com.cursedtech.domain.DomainManager;
import com.cursedtech.domain.ShadowFloor;
import com.cursedtech.entity.ShadowSpiritEntity;
import com.cursedtech.registry.ModAttachments;
import com.cursedtech.registry.ModEntities;
import com.cursedtech.registry.ModSounds;
import com.cursedtech.state.PlayerState;
import com.cursedtech.state.PlayerStates;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.entity.LivingEntity;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.ClickEvent;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Server chooses a registered form and pays through TechniqueEngine's normal cast transaction. */
public final class TenShadows {
    public static final String SLOT_ID = "ten_shadows";
    public static final int SLOT = 4;
    private static final Map<ShadowKind, Ability> FORMS = new EnumMap<>(ShadowKind.class);
    private static final Map<UUID, ShadowSpiritEntity> ACTIVE = new java.util.HashMap<>();

    static {
        for (ShadowKind form : ShadowKind.values()) {
            FORMS.put(form, new Ability(form.id, form.cost, form.cooldown, form.recovery,
                (player, state) -> prepare(player, form)));
        }
    }

    private TenShadows() {}

    // UI placeholder; server resolves only the persisted, unlocked form before accepting this slot.
    static Ability slot() { return new Ability(SLOT_ID, ShadowKind.RABBIT_ESCAPE.cost, ShadowKind.MAX_COOLDOWN, 17, (p, st) -> false); }
    static Ability resolve(ServerPlayerEntity p) { return FORMS.get(selected(p)); }

    private static long now(ServerPlayerEntity p) { return p.getServerWorld().getServer().getOverworld().getTime(); }
    private static int mastery(ServerPlayerEntity p) { return p.getAttachedOrElse(ModAttachments.SHADOW_MASTERY, 0); }

    private static ShadowKind selected(ServerPlayerEntity p) {
        return ShadowRules.selected(p.getAttachedOrElse(ModAttachments.SHADOW_SELECTION, 0), mastery(p));
    }

    public static void restoreCooldown(ServerPlayerEntity p, PlayerState st) {
        st.cooldowns[SLOT] = Math.max(st.cooldowns[SLOT],
            ShadowRules.remaining(p.getAttachedOrElse(ModAttachments.SHADOW_READY_AT, 0L), now(p)));
    }

    static void persistCooldown(ServerPlayerEntity p, int cooldown) { p.setAttached(ModAttachments.SHADOW_READY_AT, now(p) + cooldown); }
    public static void clearCooldown(ServerPlayerEntity p) { p.removeAttached(ModAttachments.SHADOW_READY_AT); }

    private static Text name(ShadowKind form) { return Text.translatable("ability.cursedtech." + form.id); }

    public static void init() {
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> dismiss(handler.player));
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((p, old, destination) -> dismiss(p));
        ServerLivingEntityEvents.AFTER_DEATH.register((target, source) -> {
            if (target instanceof ServerPlayerEntity p) dismiss(p);
            if (target instanceof ShadowSpiritEntity spirit) forget(spirit);
        });
        ServerLivingEntityEvents.AFTER_DAMAGE.register((target, source, base, taken, blocked) -> {
            if (blocked || !(taken > 0) || source.getSource() instanceof ShadowSpiritEntity
                || !(source.getAttacker() instanceof LivingEntity attacker)) return;
            if (attacker instanceof ServerPlayerEntity p) {
                var spirit = ACTIVE.get(p.getUuid());
                if (spirit != null) spirit.mark(p, target);
            }
            if (target instanceof ServerPlayerEntity p) {
                var spirit = ACTIVE.get(p.getUuid());
                if (spirit != null) spirit.mark(p, attacker);
            }
        });
        ServerEntityEvents.ENTITY_UNLOAD.register((entity, world) -> {
            if (entity instanceof ShadowSpiritEntity spirit) forget(spirit);
        });
        // Use the owning world clock, even when the summon itself isn't in a ticking chunk.
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            List<ShadowSpiritEntity> stale = null;
            for (ShadowSpiritEntity spirit : ACTIVE.values()) {
                if (!spirit.stale()) continue;
                if (stale == null) stale = new ArrayList<>();
                stale.add(spirit);
            }
            if (stale != null) for (ShadowSpiritEntity spirit : stale) {
                forget(spirit);
                if (!spirit.isRemoved() && spirit.isAlive()) spirit.discard();
            }
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            var spirits = List.copyOf(ACTIVE.values());
            ACTIVE.clear();
            for (var spirit : spirits) spirit.discard();
        });
    }

    public static void forget(ShadowSpiritEntity spirit) {
        var owner = spirit.summoner();
        if (owner != null) ACTIVE.remove(owner.getUuid(), spirit);
    }

    public static void dismiss(ServerPlayerEntity owner) {
        ShadowSpiritEntity spirit = ACTIVE.get(owner.getUuid());
        if (spirit != null && spirit.isBoundTo(owner)) {
            ACTIVE.remove(owner.getUuid());
            spirit.discard();
        }
    }

    static void cycle(ServerPlayerEntity p) {
        if (!canSelect(p) || !selectReady(p)) return;
        select(p, ShadowRules.next(selected(p), mastery(p)));
    }

    private static boolean canSelect(ServerPlayerEntity p) {
        return Tech.alive(p) && !p.isRemoved() && !p.isSpectator() && PlayerStates.is(p, "megumi");
    }

    private static boolean selectReady(ServerPlayerEntity p) {
        PlayerState st = PlayerStates.get(p);
        long now = now(p);
        if (now < st.shadowChoiceAfter) return false;
        st.shadowChoiceAfter = now + 5;
        return true;
    }

    private static void select(ServerPlayerEntity p, ShadowKind form) {
        p.setAttached(ModAttachments.SHADOW_SELECTION, form.ordinal());
        p.sendMessage(Text.translatable("msg.cursedtech.shadow_selected", name(form), form.cost,
            form.cooldown / 20f).formatted(Formatting.LIGHT_PURPLE), true);
    }

    public static LiteralArgumentBuilder<ServerCommandSource> command() {
        var branch = CommandManager.literal("shadows").executes(ctx -> show(ctx.getSource().getPlayerOrThrow()));
        for (ShadowKind form : ShadowKind.values()) branch.then(CommandManager.literal(form.id).executes(ctx -> {
            var p = ctx.getSource().getPlayerOrThrow();
            if (!canSelect(p)) return notMegumi(p);
            if (!selectReady(p)) return 0;
            if (!ShadowRules.unlocked(form, mastery(p))) {
                p.sendMessage(Text.translatable("msg.cursedtech.shadow_locked", requirements(form)).formatted(Formatting.GRAY), false);
                return 0;
            }
            select(p, form);
            return 1;
        }));
        branch.then(CommandManager.literal("dismiss").executes(ctx -> {
            var p = ctx.getSource().getPlayerOrThrow();
            if (!canSelect(p)) return notMegumi(p);
            dismiss(p);
            return 1;
        }));
        return branch;
    }

    private static int notMegumi(ServerPlayerEntity p) {
        p.sendMessage(Text.translatable("msg.cursedtech.shadow_megumi_only"), true);
        return 0;
    }

    private static int show(ServerPlayerEntity p) {
        if (!canSelect(p)) return notMegumi(p);
        if (!selectReady(p)) return 0;
        int mastery = mastery(p);
        p.sendMessage(Text.translatable("msg.cursedtech.shadow_roster",
            Text.translatable("ability.cursedtech." + SLOT_ID)).formatted(Formatting.LIGHT_PURPLE), false);
        for (ShadowKind form : ShadowKind.values()) {
            boolean unlocked = ShadowRules.unlocked(form, mastery);
            MutableText title = name(form).copy().formatted(unlocked ? Formatting.WHITE : Formatting.DARK_GRAY);
            if (form == selected(p)) title.formatted(Formatting.GOLD);
            var row = Text.translatable("msg.cursedtech.shadow_row", title,
                Text.translatable("ability.cursedtech." + form.id + ".desc"), form.cost).formatted(Formatting.GRAY);
            if (unlocked) row.styled(style -> style.withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/cursed shadows " + form.id)));
            else row.append(Text.literal("  ")).append(Text.translatable("msg.cursedtech.shadow_locked", requirements(form)));
            p.sendMessage(row, false);
        }
        return 1;
    }

    private static Text requirements(ShadowKind form) {
        return form == ShadowKind.MAX_ELEPHANT
            ? Text.translatable("msg.cursedtech.shadow_both", name(ShadowKind.TOAD), name(ShadowKind.RABBIT_ESCAPE))
            : name(ShadowKind.at(Math.max(0, form.ordinal() - 1)));
    }

    private static boolean withinBudget(ServerPlayerEntity p) {
        var old = ACTIVE.get(p.getUuid());
        boolean replacement = old != null && old.isBoundTo(p) && old.getWorld() == p.getWorld()
            && old.isAlive() && !old.isRemoved();
        int inWorld = 0;
        for (var spirit : ACTIVE.values()) if (spirit.getWorld() == p.getWorld()) ++inWorld;
        return ShadowRules.admit(replacement, inWorld, ACTIVE.size());
    }

    private static boolean prepare(ServerPlayerEntity p, ShadowKind form) {
        if (!canSelect(p) || !ShadowRules.unlocked(form, mastery(p))) return false;
        var world = p.getServerWorld();
        var spirit = ModEntities.SHADOW_SPIRIT.create(world);
        if (spirit == null) return false;
        LivingEntity aimed = switch (form) {
            case TOAD, GREAT_SERPENT, MAHORAGA -> Tech.meleeTarget(p, 10);
            default -> null;
        };
        Vec3d facing = Vec3d.fromPolar(0, p.getYaw());
        spirit.bind(p, form, facing, aimed);
        if (!canManifest(p, spirit, form, facing, aimed)) return false;
        return TechniqueEngine.prepare(p, FixedWindup.TEN_SHADOWS, 0, () -> manifest(p, spirit, form),
            null, () -> canSelect(p) && p.getWorld() == world && canManifest(p, spirit, form, facing, aimed));
    }

    private static boolean canManifest(ServerPlayerEntity p, ShadowSpiritEntity spirit, ShadowKind form,
                                       Vec3d facing, LivingEntity aimed) {
        boolean budget = withinBudget(p);
        if (budget && findSpace(p, spirit, form, facing, aimed)) return true;
        p.sendMessage(Text.translatable(budget ? "msg.cursedtech.shadow_space"
            : "msg.cursedtech.shadow_budget").formatted(Formatting.GRAY), true);
        return false;
    }

    private static boolean findSpace(ServerPlayerEntity p, ShadowSpiritEntity spirit, ShadowKind form,
                                     Vec3d facing, LivingEntity aimed) {
        Vec3d at = p.getPos();
        double gap = 1.25 + form.width * .55;
        Vec3d flank = new Vec3d(-facing.z, 0, facing.x);
        if (form == ShadowKind.GREAT_SERPENT && Tech.alive(aimed) && !DomainEngine.separates(p, aimed)
            && p.squaredDistanceTo(aimed) <= 8 * 8 && p.canSee(aimed) && ShadowFloor.coversTarget(p, aimed)
            && place(p, spirit, aimed.getPos().add(flank.multiply(gap)))) return true;
        return place(p, spirit, at.add(facing.multiply(gap)))
            || place(p, spirit, at.add(flank.multiply(gap)))
            || place(p, spirit, at.subtract(flank.multiply(gap)))
            || place(p, spirit, at.subtract(facing.multiply(gap)));
    }

    private static boolean place(ServerPlayerEntity p, ShadowSpiritEntity spirit, Vec3d suggested) {
        ServerWorld world = p.getServerWorld();
        Box prospective = spirit.getBoundingBox().offset(suggested.subtract(spirit.getPos()));
        if (!loaded(world, prospective) || !world.getWorldBorder().contains(prospective)) return false;
        // Settle onto a loaded surface up to 1 block below/above the summoner; no airborne giant spawn.
        var floor = world.raycast(new RaycastContext(suggested.add(0, 1.05, 0), suggested.add(0, -1.05, 0),
            RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, p));
        if (floor.getType() != HitResult.Type.BLOCK) return false;
        Vec3d feet = floor.getPos().add(0, .002, 0);
        if (!world.isInBuildLimit(BlockPos.ofFloored(feet)) || !DomainManager.canMoveTo(p, feet)) return false;
        Box box = spirit.getBoundingBox().offset(feet.subtract(spirit.getPos()));
        Vec3d center = feet.add(0, .65, 0);
        if (!world.getWorldBorder().contains(box) || !world.isSpaceEmpty(spirit, box) || world.containsFluid(box)
            || world.raycast(new RaycastContext(p.getEyePos(), center, RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE, p)).getType() != HitResult.Type.MISS
            || !world.getOtherEntities(spirit, box, e -> e.isAlive() && e.isCollidable()).isEmpty()) return false;
        spirit.refreshPositionAndAngles(feet.x, feet.y, feet.z, p.getYaw(), 0);
        return true;
    }

    public static boolean loaded(ServerWorld world, Box box) {
        int minX = MathHelper.floor(box.minX) >> 4, minZ = MathHelper.floor(box.minZ) >> 4;
        int maxX = MathHelper.floor(box.maxX) >> 4, maxZ = MathHelper.floor(box.maxZ) >> 4;
        for (int x = minX; x <= maxX; ++x) for (int z = minZ; z <= maxZ; ++z)
            if (!world.getChunkManager().isChunkLoaded(x, z)) return false;
        return true;
    }

    private static void manifest(ServerPlayerEntity p, ShadowSpiritEntity spirit, ShadowKind form) {
        ServerWorld world = p.getServerWorld();
        spirit.setComboContact(TechniqueEngine.captureCombo(p, form.id, Math.min(200, form.life)));
        if (!world.spawnEntity(spirit)) return;
        com.cursedtech.vfx.TechniqueVisuals.releaseShadow(p, form.id);
        var old = ACTIVE.put(p.getUuid(), spirit);
        if (old != null && old != spirit) old.discard();
        int before = mastery(p), after = ShadowRules.master(before, form);
        if (after != before) {
            p.setAttached(ModAttachments.SHADOW_MASTERY, after);
            for (ShadowKind next : ShadowKind.values()) {
                if (ShadowRules.unlocked(next, after) && !ShadowRules.unlocked(next, before))
                    p.sendMessage(Text.translatable("msg.cursedtech.shadow_unlocked", name(next)).formatted(Formatting.GOLD), false);
            }
        }
        Fx.shadow(world, spirit.getPos(), form.color, form.width + 1.4f, 19, 0);
        Tech.sound(world, spirit.getPos(), ModSounds.SHADOW, 1f, form == ShadowKind.MAHORAGA ? .55f : .89f);
    }
}

