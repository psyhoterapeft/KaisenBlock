package com.cursedtech.domain;

import com.cursedtech.Fx;
import com.cursedtech.Tech;
import com.cursedtech.ability.Ability;
import com.cursedtech.ability.CharacterDef;
import com.cursedtech.ability.Characters;
import com.cursedtech.state.PlayerStates;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

import java.util.List;

/**
 * One server-owned hand per real sword domain; neither packets nor saved items carry ability IDs.
 * Draw without replacement: a second sword can never bypass the first technique's cooldown.
 * Only the ordinary caster is used, never a charge/Maximum handler, domain, summon or passive.
 */
public final class SwordCopy {
    private static final List<Ability> ALLOWED = List.of(
        ordinary(Characters.SUKUNA, "dismantle"),
        ordinary(Characters.SUKUNA, "cleave"),
        ordinary(Characters.YUJI, "divergent_fist")
    );
    private static Ability ordinary(CharacterDef owner, String id) {
        return owner.abilities().stream()
            .filter(a -> a.id().equals(id) && a.chargeSpec() == null && a.caster() != null)
            .findFirst().orElseThrow(() -> new IllegalStateException("Invalid Copy registry entry: " + id));
    }

    private final long epoch;
    private final Ability[] swords = ALLOWED.toArray(Ability[]::new);
    private int spentMask;
    private Ability held;

    SwordCopy(ServerPlayerEntity owner) {
        if (swords.length != SwordLayout.OFFSETS.size()) throw new IllegalStateException("Sword layout/registry mismatch");
        epoch = PlayerStates.get(owner).castEpoch;
        for (int end = swords.length - 1; end > 0; --end) {
            int pick = owner.getRandom().nextInt(end + 1);
            Ability tmp = swords[pick];
            swords[pick] = swords[end];
            swords[end] = tmp;
        }
    }

    public int spentMask() { return spentMask; }

    private static DomainManager.Domain field(ServerPlayerEntity p) {
        if (!p.isAlive() || p.isRemoved() || p.isSpectator() || !PlayerStates.is(p, "yuta")) return null;
        for (DomainManager.Domain d : DomainManager.active()) {
            if (d.ownerRef == p && d.swords != null && d.contains(p) && d.remaining() > 0
                && d.swords.epoch == PlayerStates.get(p).castEpoch) return d;
        }
        return null;
    }

    public static SwordCopy active(ServerPlayerEntity p) {
        DomainManager.Domain d = field(p);
        return d == null ? null : d.swords;
    }

    public static void hint(ServerPlayerEntity p) {
        p.sendMessage(Text.translatable("msg.cursedtech.copy_hint",
            Text.translatable("ability.cursedtech.yuta_slash")).formatted(Formatting.GOLD), true);
    }

    /** Null means the input was handled here (draw, too far, blocked, or already spent). */
    public Ability drawOrReady(ServerPlayerEntity p) {
        DomainManager.Domain d = field(p);
        if (d == null || d.swords != this) return null;
        if (held != null) return held;
        for (int i = 0; i < swords.length; ++i) {
            Vec3d base = d.center.add(SwordLayout.OFFSETS.get(i));
            if (p.squaredDistanceTo(base) > 1.8 * 1.8) continue;
            if (SwordLayout.drawn(spentMask, i)) {
                p.sendMessage(Text.translatable("msg.cursedtech.copy_spent").formatted(Formatting.GRAY), true);
                return null;
            }
            Vec3d hilt = base.add(0, 1.65, 0);
            if (d.world.raycast(new RaycastContext(p.getEyePos(), hilt, RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE, p)).getType() != HitResult.Type.MISS) break;
            held = swords[i];
            spentMask |= 1 << i;
            PlayerStates.get(p).castRecovery = 4;
            // Same id + current age updates this field in-place, including the late-join snapshot.
            Fx.sendAll(d.world, Fx.DOME, d.center, DomainManager.domeMetadata(d), d.type.color,
                (float) d.radius(), d.remaining(), d.fxId);
            Fx.send(d.world, Fx.YUTA_TRACE, base, p.getEyePos().subtract(base), 0xFFD579, .65f, 9, 0);
            Tech.sound(d.world, hilt, SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, .85f, 1.35f);
            p.sendMessage(Text.translatable("msg.cursedtech.copy_ready",
                Text.translatable("ability.cursedtech." + held.id()), held.cost(),
                Text.translatable("ability.cursedtech.yuta_slash")).formatted(Formatting.GOLD), true);
            return null;
        }
        hint(p);
        return null;
    }

    /** Called only by TechniqueEngine after its ordinary cast transaction accepts this exact ability. */
    public void consume(Ability accepted) {
        if (accepted == held) held = null;
    }
}

