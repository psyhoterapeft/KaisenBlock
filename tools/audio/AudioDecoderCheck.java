import net.minecraft.client.sound.OggAudioStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import it.unimi.dsi.fastutil.floats.FloatConsumer;

/**
 * Headless playback-path smoke test. Classpath: mapped Minecraft client, jorbis and fastutil.
 * Uses the same Minecraft decoder as actual gameplay; no launcher, audio device or world needed.
 */
public final class AudioDecoderCheck {
    private static final class Meter implements FloatConsumer {
        int count;
        float peak;
        @Override public void accept(float sample) {
            if (!Float.isFinite(sample)) throw new AssertionError("nonfinite audio");
            count++;
            peak = Math.max(peak, Math.abs(sample));
        }
    }

    public static void main(String[] args) throws Exception {
        Path path = Path.of("src/main/resources/assets/cursedtech/sounds/cursed");
        float max = 0;
        int checked = 0;
        try (var files = Files.list(path)) {
            for (Path ogg : files.filter(p -> p.toString().endsWith(".ogg")).sorted().toList()) {
                try (var stream = new OggAudioStream(Files.newInputStream(ogg))) {
                    var format = stream.getFormat();
                    if (format.getChannels() != 1 || format.getSampleRate() != 24_000f)
                        throw new AssertionError(ogg + " " + format);
                    var meter = new Meter();
                    while (stream.read(meter)) { /* Drain the actual Minecraft decoder. */ }
                    if (meter.count < 2400 || meter.count > 48000 || meter.peak < .08f || meter.peak >= .99f)
                        throw new AssertionError(ogg + " samples=" + meter.count + " peak=" + meter.peak);
                    max = Math.max(max, meter.peak);
                    checked++;
                }
            }
        }
        if (checked != 84) throw new AssertionError("expected 84 audio clips, got " + checked);
        System.out.printf(Locale.ROOT, "AudioDecoderCheck PASS %d Minecraft OggAudioStream clips; peak %.3f%n", checked, max);
    }
}
