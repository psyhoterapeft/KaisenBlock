import com.cursedtech.audio.AudioCue;
import com.cursedtech.audio.AudioCue.Phase;
import com.cursedtech.audio.AudioCue.Profile;
import com.cursedtech.audio.AudioMixer;
import com.cursedtech.audio.AudioPayload;
import io.netty.buffer.Unpooled;
import it.unimi.dsi.fastutil.floats.FloatArrayList;
import net.minecraft.client.sound.OggAudioStream;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Synthetic co-located mixes, using live mixer policy and the Minecraft Vorbis decoder but no game bootstrap. */
public final class AudioMixBalanceCheck implements AudioMixer.Output {
    private static final int RATE = 24000;
    private static final Path BANK = Path.of("src/main/resources/assets/cursedtech/sounds/cursed");
    private static final Map<String, float[]> PCM = new HashMap<>();
    private static int checks;
    private record Edge(Profile profile, Phase phase, int tick, double x) {}
    private record Peaks(double oldPeak, double mixedPeak, int oldClip, int mixedClip) {}
    private final List<AudioMixer.Voice> emitted = new ArrayList<>();
    private final AudioMixer mixer = new AudioMixer(this);

    @Override public boolean alive(int id) { return true; }
    @Override public void play(AudioMixer.Voice voice) { emitted.add(voice); }
    @Override public boolean playing(AudioMixer.Voice voice) { return true; }
    @Override public void stop(AudioMixer.Voice voice) {}

    private static void check(boolean yes, String detail) {
        if (!yes) throw new AssertionError(detail);
        checks++;
    }

    private static float[] decode(String key, boolean alternate) throws Exception {
        String stem = key.substring("cue_".length()) + (alternate ? "_alt" : "");
        if (!PCM.containsKey(stem)) {
            var samples = new FloatArrayList();
            try (var decoder = new OggAudioStream(Files.newInputStream(BANK.resolve(stem + ".ogg")))) {
                check(decoder.getFormat().getChannels() == 1 && decoder.getFormat().getSampleRate() == RATE, stem);
                while (decoder.read(s -> { samples.add(s); })) { /* Drain same Vorbis path as the client. */ }
            }
            PCM.put(stem, samples.toFloatArray());
        }
        return PCM.get(stem);
    }

    private static double windowRms(AudioCue cue, boolean alt) throws Exception {
        float[] data = decode(cue.key(), alt);
        double loudest = 0;
        int window = 1200;
        for (int i = 0; i + window <= data.length; i += 600) {
            double power = 0;
            for (int j = i; j < i + window; j++) power += data[j] * data[j];
            loudest = Math.max(loudest, power / window);
        }
        return Math.sqrt(loudest) * cue.playbackGain();
    }

    private static double db(double peak) { return 20 * Math.log10(peak); }
    private static Edge hit(Profile p, int tick) { return new Edge(p, Phase.IMPACT, tick, 0); }
    private static Edge release(Profile p, int tick) { return new Edge(p, Phase.RELEASE, tick, 0); }

    private static Peaks mix(Edge[] edges, int variants) throws Exception {
        var test = new AudioMixBalanceCheck();
        int t = 0, id = 1;
        for (var edge : edges) {
            while (edge.tick() > t) { test.mixer.tick(); t++; }
            test.mixer.edge(new AudioCue(edge.profile(), edge.phase()), id++, edge.x(), 0, 0, 100);
        }
        check(test.emitted.size() == edges.length, "heard every distinct event");
        double[] original = new double[RATE * 4], gained = new double[RATE * 4];
        int i = 0;
        for (var voice : test.emitted) {
            boolean alt = voice.cue().phase() == Phase.IMPACT && (variants & (1 << i++)) != 0;
            var pcm = decode(voice.cue().key(), alt);
            int start = (int) voice.born() * (RATE / 20);
            for (int j = 0; j < pcm.length; j++) {
                original[start + j] += pcm[j] * voice.cue().phase().volume;
                gained[start + j] += pcm[j] * voice.gain();
            }
        }
        double raw = 0, mixed = 0;
        int oldClip = 0, mixClip = 0;
        for (int j = 0; j < original.length; j++) {
            raw = Math.max(raw, Math.abs(original[j]));
            mixed = Math.max(mixed, Math.abs(gained[j]));
            if (Math.abs(original[j]) > 1) oldClip++;
            if (Math.abs(gained[j]) > 1) mixClip++;
        }
        return new Peaks(raw, mixed, oldClip, mixClip);
    }

    private static void fixture(String name, Edge[] edges, boolean burst) throws Exception {
        int variants = 1 << (int) java.util.Arrays.stream(edges).filter(e -> e.phase() == Phase.IMPACT).count();
        double oldMax = 0, newMax = 0;
        int oldClip = 0, mixClip = 0;
        for (int i = 0; i < variants; i++) {
            var p = mix(edges, i);
            oldMax = Math.max(oldMax, p.oldPeak);
            newMax = Math.max(newMax, p.mixedPeak);
            oldClip += p.oldClip;
            mixClip += p.mixedClip;
        }
        System.out.printf(Locale.ROOT, "%s: %d variations, %.2f -> %.2f dBFS, samples over full scale %d -> %d%n",
            name, variants, db(oldMax), db(newMax), oldClip, mixClip);
        if (burst) check(oldMax > 1 && newMax < oldMax * .75, name + " meaningful additional unscaled headroom");
        check(newMax < 1 && mixClip == 0, name + " decoded reference overlap remains under full scale");
    }

    private static void wireCodecs() {
        var world = Identifier.ofVanilla("overworld");
        var pos = new Vec3d(.35, 83, -42.125);
        int legacy = 0, accent = 0;
        var bytes = new RegistryByteBuf(Unpooled.buffer(), null); // codec is independent of registries
        try {
            for (Profile p : Profile.values()) for (Phase phase : Phase.values()) {
                if (!p.supports(phase) || !phase.fromServer()) continue;
                var cue = new AudioCue(p, phase);
                var edge = new AudioPayload(world, 12, cue, pos, 6);
                if (cue.extended()) {
                    check(edge.wire() instanceof AudioPayload.Accent, "new event stays on negotiated channel: " + cue.key());
                    AudioPayload.Accent.CODEC.encode(bytes, (AudioPayload.Accent)edge.wire());
                    check(AudioPayload.Accent.CODEC.decode(bytes).edge().equals(edge), "accent roundtrip");
                    accent++;
                } else {
                    check(edge.wire() == edge, "original channel for " + cue.key());
                    AudioPayload.CODEC.encode(bytes, edge);
                    check(AudioPayload.CODEC.decode(bytes).equals(edge), "legacy roundtrip");
                    legacy++;
                }
                check(!bytes.isReadable(), "packet did not end at buffer boundary");
                bytes.clear();
            }
        } finally { bytes.release(); }
        check(legacy > 20 && accent == 14, "both deployed channels covered");
    }

    public static void main(String[] args) throws Exception {
        wireCodecs();
        var infinity = new AudioCue(Profile.INFINITY, Phase.IMPACT);
        var flash = new AudioCue(Profile.BLACK_FLASH, Phase.IMPACT);
        var rumble = new AudioCue(Profile.JOGO_RUMBLE, Phase.IMPACT);
        var volcano = new AudioCue(Profile.JOGO, Phase.IMPACT);
        double spatialRatio = 0, magmaRatio = 0;
        for (boolean alt : new boolean[]{false, true}) {
            spatialRatio = Math.max(spatialRatio, windowRms(infinity, alt) / windowRms(flash, alt));
            magmaRatio = Math.max(magmaRatio, windowRms(rumble, alt) / windowRms(volcano, alt));
        }
        check(spatialRatio < .72 && magmaRatio < .66, "fainter defense and windup");
        System.out.printf(Locale.ROOT, "Peak 50 ms RMS ratios: Infinity/Black Flash %.3f, rumble/eruption %.3f%n", spatialRatio, magmaRatio);
        fixture("clash+Fuga+Black Flash", new Edge[]{hit(Profile.CLASH,0), hit(Profile.FUGA,0), hit(Profile.BLACK_FLASH,0)}, true);
        fixture("four-way burst", new Edge[]{hit(Profile.FUGA,0), hit(Profile.BLACK_FLASH,0), hit(Profile.CLASH,0), release(Profile.RED,0)}, true);
        fixture("Shrine+Infinity+Purple", new Edge[]{hit(Profile.DOMAIN,0), hit(Profile.INFINITY,0), hit(Profile.PURPLE,0)}, true);
        fixture("dismantle+Infinity+eruption", new Edge[]{release(Profile.DISMANTLE,0), hit(Profile.DISMANTLE,2), hit(Profile.INFINITY,2),
            hit(Profile.JOGO,2)}, true);
        fixture("four Cleave contacts", new Edge[]{hit(Profile.CLEAVE,0), hit(Profile.CLEAVE,2), hit(Profile.CLEAVE,4),
            hit(Profile.CLEAVE,6)}, false);
        fixture("brief Void+Ten Shadows", new Edge[]{release(Profile.VOID_FAST,0), release(Profile.TEN_SHADOWS,0),
            hit(Profile.TEN_SHADOWS,2)}, false);
        System.out.printf(Locale.ROOT, "AudioMixBalanceCheck PASS %d PCM, loudness, budgeting and codec checks%n", checks);
    }
}
