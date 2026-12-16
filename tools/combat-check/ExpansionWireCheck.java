import com.cursedtech.audio.AudioCue;
import com.cursedtech.audio.AudioPayload;
import com.cursedtech.net.AnimationRules;
import com.cursedtech.net.DomainStatePayload;
import com.cursedtech.net.FxPayload;
import com.cursedtech.net.PoseAnimPayload;
import com.cursedtech.net.SyncPayload;
import io.netty.buffer.Unpooled;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.registry.DynamicRegistryManager;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/** Golden-wire and append-only tests. Minecraft classes are used as libraries; no game bootstrap. */
public final class ExpansionWireCheck {
    private static int checked;
    private static void require(boolean valid, String label) {
        if (!valid) throw new AssertionError(label);
        checked++;
    }

    private static RegistryByteBuf buf() {
        return new RegistryByteBuf(Unpooled.buffer(), DynamicRegistryManager.EMPTY);
    }

    private static void sameBytes(RegistryByteBuf actual, RegistryByteBuf expected) {
        require(actual.equals(expected), "encoded payload differs from the original layout");
    }

    private static void sync() {
        for (int[] cooldowns : new int[][]{{12, 0, 0, 2400}, {12, 0, 0, 2400, 1900}}) {
            var a = buf();
            var b = buf();
            try {
                var old = new SyncPayload("megumi", 88.5f, 175, 0, cooldowns);
                SyncPayload.CODEC.encode(a, old);
                b.writeString("megumi").writeFloat(88.5f).writeVarInt(175).writeVarInt(0)
                    .writeVarInt(cooldowns.length);
                for (int value : cooldowns) b.writeVarInt(value);
                sameBytes(a, b);
                var decoded = SyncPayload.CODEC.decode(a);
                require("megumi".equals(decoded.character()) && decoded.energy() == 88.5f && decoded.lock() == 0
                    && decoded.maxEnergy() == 175 && Arrays.equals(cooldowns, decoded.cooldowns())
                    && !a.isReadable(), "sync legacy length and appended index");
            } finally { a.release(); b.release(); }
        }
        require("cursedtech:sync".equals(SyncPayload.ID.id().toString()), "sync id");
    }

    private static void domain() {
        for (int kind = 0; kind <= 4; kind++) {
            var a = buf();
            var b = buf();
            try {
                var entry = new DomainStatePayload.Entry(123, 10.25, 70, -9.5, 18, kind, true, .5f,
                    kind != 1 && kind != 2, 87, 220);
                var snapshot = new DomainStatePayload(List.of(entry), false, false);
                DomainStatePayload.CODEC.encode(a, snapshot);
                b.writeVarInt(1).writeVarInt(123).writeDouble(10.25).writeDouble(70).writeDouble(-9.5)
                    .writeFloat(18).writeVarInt(kind).writeBoolean(true).writeFloat(.5f);
                int tail = b.writerIndex();
                b.writeBoolean(false).writeBoolean(false);
                int legacy = b.writerIndex();
                b.writeVarInt(1).writeBoolean(entry.barrier()).writeVarInt(87).writeVarInt(220);
                sameBytes(a, b);
                require(snapshot.equals(DomainStatePayload.CODEC.decode(a)) && !a.isReadable(), "DOME snapshot");
                b.writerIndex(legacy);
                var old = DomainStatePayload.CODEC.decode(b);
                var oldEntry = old.domains().getFirst();
                require(oldEntry.type() == kind && oldEntry.barrier() && oldEntry.duration() == 1
                    && !b.isReadable(), "tail-free historical snapshot");
                b.readerIndex(0);
                b.writerIndex(tail + 1);
                require(!DomainStatePayload.CODEC.decode(b).movementLocked() && !b.isReadable(), "older movement tail");
            } finally { a.release(); b.release(); }
        }
        require("cursedtech:domains".equals(DomainStatePayload.ID.id().toString()), "domain id");
    }

    private static void domeFx() {
        for (int kind = 0; kind <= 4; kind++) {
            var a = buf();
            var b = buf();
            try {
                var dome = new FxPayload(2, 10, 70, -9.5, kind, 2, 0, 0xFFA300, 18, 220, 123);
                FxPayload.CODEC.encode(a, dome);
                b.writeVarInt(2).writeDouble(10).writeDouble(70).writeDouble(-9.5)
                    .writeFloat(kind).writeFloat(2).writeFloat(0).writeInt(0xFFA300).writeFloat(18)
                    .writeVarInt(220).writeVarInt(123);
                sameBytes(a, b);
                require(dome.equals(FxPayload.CODEC.decode(a)) && !a.isReadable(), "DOME fx entrance");
            } finally { a.release(); b.release(); }
        }
        require("cursedtech:fx".equals(FxPayload.ID.id().toString()), "legacy fx id");
    }

    private static void audio() {
        String[] old = ("BLUE RED PURPLE FUGA WCS BLACK_FLASH RIKA SHIKIGAMI DOMAIN CLASH FIST "
            + "INFINITY DISMANTLE CLEAVE JOGO JOGO_RUMBLE").split(" ");
        var profiles = AudioCue.Profile.values();
        require(profiles.length == old.length + 2, "audio adds only two profiles");
        for (int i = 0; i < old.length; i++) require(profiles[i].name().equals(old[i]), "audio order " + i);
        require(profiles[16] == AudioCue.Profile.TEN_SHADOWS && profiles[17] == AudioCue.Profile.VOID_FAST,
            "append-only accents");
        String[] phaseNames = "WINDUP CHARGE RELEASE TRAVEL IMPACT CANCEL RECOVERY".split(" ");
        var phases = AudioCue.Phase.values();
        require(phases.length == phaseNames.length, "phase count");
        for (int i = 0; i < phases.length; i++) require(phases[i].name().equals(phaseNames[i]), "audio phase " + i);
        for (var profile : profiles) for (var phase : phases) {
            if (!profile.supports(phase)) continue;
            var a = buf();
            var b = buf();
            try {
                var dim = Identifier.ofVanilla("overworld");
                var cue = new AudioCue(profile, phase);
                var packet = new AudioPayload(dim, 9, cue, new Vec3d(4.5, 70.0, -8.0), 22);
                var encoded = packet.wire();
                boolean extended = (profile.ordinal() >= 11) ||
                    (profile == AudioCue.Profile.FIST && phase == AudioCue.Phase.IMPACT);
                if (extended) {
                    require(encoded instanceof AudioPayload.Accent
                        && "cursedtech:audio_accents_v1".equals(encoded.getId().id().toString()), "optional audio channel");
                    AudioPayload.Accent.CODEC.encode(a, (AudioPayload.Accent) encoded);
                } else {
                    require(encoded instanceof AudioPayload
                        && "cursedtech:audio_v1".equals(encoded.getId().id().toString()), "original audio channel");
                    AudioPayload.CODEC.encode(a, (AudioPayload) encoded);
                }
                b.writeIdentifier(dim).writeVarInt(9).writeVarInt(profile.ordinal()).writeVarInt(phase.ordinal())
                    .writeDouble(4.5).writeDouble(70).writeDouble(-8).writeVarInt(22);
                sameBytes(a, b);
                AudioPayload decoded = extended ? AudioPayload.Accent.CODEC.decode(a).edge() : AudioPayload.CODEC.decode(a);
                require(packet.equals(decoded) && !a.isReadable(), "audio codec");
            } finally { a.release(); b.release(); }
        }
    }

    private static void motion() {
        var old = buf();
        var optional = buf();
        var expected = buf();
        try {
            var player = new UUID(0x1234, 0x5678);
            var held = new PoseAnimPayload(22, player, 13, "purple", AnimationRules.Phase.WINDUP, 7, 48, 24);
            PoseAnimPayload.CODEC.encode(old, held);
            expected.writeVarInt(22).writeUuid(player).writeVarLong(13).writeString("purple", 40)
                .writeByte(1).writeVarInt(7).writeVarInt(48).writeVarInt(24);
            sameBytes(old, expected);
            require(held.equals(PoseAnimPayload.CODEC.decode(old)) && !old.isReadable(), "old pose record");
            for (String id : List.of("ten_shadows", "toad", "void_fast", "divergent_fist_max", "dismantle")) {
                require(AnimationRules.usesChoreography(id, AnimationRules.Phase.WINDUP), "new windup negotiated");
                require(AnimationRules.usesChoreography(id, AnimationRules.Phase.RELEASE), "new release negotiated");
            }
            require(!AnimationRules.usesChoreography("purple", AnimationRules.Phase.WINDUP), "old charged animation preserved");
            require("divine_dogs".equals(AnimationRules.legacyClip("mahoraga")), "usable old-client fallback");
            var newer = new PoseAnimPayload(22, player, 17, "void_fast", AnimationRules.Phase.RELEASE, 0, 11, 0);
            PoseAnimPayload.Choreography.CODEC.encode(optional, new PoseAnimPayload.Choreography(newer));
            require(newer.equals(PoseAnimPayload.Choreography.CODEC.decode(optional).pose()) && !optional.isReadable(), "accent pose");
        } finally { old.release(); optional.release(); expected.release(); }
        require("cursedtech:anim_pose_v2".equals(PoseAnimPayload.ID.id().toString()), "old pose id");
        require("cursedtech:anim_choreography_v1".equals(PoseAnimPayload.Choreography.ID.id().toString()), "new pose id");
    }

    public static void main(String[] args) {
        sync();
        domain();
        domeFx();
        audio();
        motion();
        System.out.println("EXPANSION_WIRE_OK " + checked + " direct assertions with real RegistryByteBuf codecs");
    }
}

