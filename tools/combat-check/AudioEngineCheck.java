import com.cursedtech.audio.AudioCue;
import com.cursedtech.audio.AudioCue.Phase;
import com.cursedtech.audio.AudioCue.Profile;
import com.cursedtech.audio.AudioMixer;
import com.cursedtech.audio.AudioMixer.Voice;
import java.util.HashSet;
import java.util.Set;

public final class AudioEngineCheck implements AudioMixer.Output {
    private int checks;
    private final Set<Voice> live = new HashSet<>();
    private final Set<Integer> missing = new HashSet<>();
    private final AudioMixer mixer = new AudioMixer(this);

    public static void main(String[] args) { new AudioEngineCheck().run(); }

    private void check(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
        checks++;
    }

    @Override public boolean alive(int id) { return !missing.contains(id); }
    @Override public boolean playing(Voice v) { return live.contains(v); }
    @Override public void play(Voice v) {
        if (!live.add(v)) throw new AssertionError("duplicate " + v);
    }
    @Override public void stop(Voice v) {
        if (!live.remove(v)) throw new AssertionError("stopping stale " + v);
    }

    private void edge(Profile p, Phase phase, int id) {
        mixer.edge(new AudioCue(p, phase), id, 1, 2, 3, 5);
    }
    private long count(Phase phase) {
        return live.stream().filter(v -> v.cue().phase() == phase).count();
    }
    private void advance(int ticks) { for (int i = 0; i < ticks; i++) mixer.tick(); }

    private float gain(Profile p) {
        return live.stream().filter(v -> v.cue().profile() == p).findFirst().orElseThrow().gain();
    }

    private void run() {
        Profile ten = Profile.forTechnique("ten_shadows");
        check(ten != null && ten.supports(Phase.WINDUP) && ten.supports(Phase.RELEASE)
              && ten.supports(Phase.CANCEL) && ten.supports(Phase.IMPACT) && !ten.supports(Phase.CHARGE),
              "a finite summoning sign with contact, no extra loop");
        for (String id : new String[]{"toad", "rabbit_escape", "max_elephant", "great_serpent",
                                  "round_deer", "piercing_ox", "mahoraga"}) {
            check(Profile.forTechnique(id) == ten, "alias " + id);
        }
        check(Profile.forTechnique("void_fast").supports(Phase.RELEASE)
              && !Profile.forTechnique("void_fast").supports(Phase.IMPACT), "brief Void must not stack an extra long impact");
        var quiet = new AudioCue(Profile.INFINITY, Phase.IMPACT);
        var flash = new AudioCue(Profile.BLACK_FLASH, Phase.IMPACT);
        check(quiet.playbackGain() < .72f * flash.playbackGain(), "Infinity should not compete with Black Flash");
        edge(Profile.BLACK_FLASH, Phase.IMPACT, -1);
        edge(Profile.JOGO, Phase.IMPACT, -1);
        mixer.edge(new AudioCue(Profile.FUGA, Phase.IMPACT), -1, 16, 2, 3, 0);
        check(gain(Profile.JOGO) > 0 && gain(Profile.JOGO) < .6f * gain(Profile.BLACK_FLASH),
            "near-simultaneous impacts preserve a dominant transient without muting later contacts");
        check(gain(Profile.FUGA) == new AudioCue(Profile.FUGA, Phase.IMPACT).playbackGain(),
            "a remote impact does not steal local headroom");
        advance(3);
        edge(Profile.CLASH, Phase.IMPACT, -1);
        check(gain(Profile.CLASH) == new AudioCue(Profile.CLASH, Phase.IMPACT).playbackGain(),
            "subsequent windup or impact returns to nominal gain outside collision window");
        mixer.clear();
        var ambient = new AudioMixer.Ambience();
        check(!ambient.step(false) && ambient.gain() == 1, "silent outside domains");
        check(AudioMixer.Ambience.inside(28 * 28, 28, 1), "edge of open domain");
        check(!AudioMixer.Ambience.inside(28 * 28 + .01, 28, 1), "no remote Shrine duck");
        check(!AudioMixer.Ambience.inside(0, 28, 0), "expired domain");
        for (int i = 0; i < 6; i++) {
            float before = ambient.gain();
            check(ambient.step(true) && ambient.gain() < before, "smooth duck");
        }
        check(!ambient.step(true) && ambient.gain() > .5f && ambient.gain() < .7f, "bounded in overlaps");
        for (int i = 0; i < 12; i++) {
            float before = ambient.gain();
            check(ambient.step(false) && ambient.gain() > before, "smooth release");
        }
        check(ambient.gain() == 1f && !ambient.step(false), "no work at rest");
        ambient.step(true);
        ambient.step(true);
        ambient.step(false);
        check(ambient.reset() && ambient.gain() == 1f && !ambient.reset(), "clean world reset");
        var keys = new HashSet<String>();
        for (Profile profile : Profile.values()) {
            for (Phase phase : Phase.values()) {
                if (!profile.supports(phase)) continue;
                String key = new AudioCue(profile, phase).key();
                check(key.matches("cue_[a-z_]+") && keys.add(key), "unique event " + key);
                if (phase == Phase.WINDUP) {
                    edge(profile, phase, 4);
                    advance(3);
                    check(count(Phase.CHARGE) == (profile.supports(Phase.CHARGE) ? 1 : 0), "appropriate charge " + profile);
                    edge(profile, Phase.CANCEL, 4);
                    check(count(Phase.CHARGE) == 0 && count(Phase.CANCEL) == 1, "interrupted " + profile);
                    mixer.clear();
                }
            }
        }
        // Preserve ordinal compatibility; new banks must not be sent over the legacy channel.
        String[] old = {"BLUE","RED","PURPLE","FUGA","WCS","BLACK_FLASH","RIKA","SHIKIGAMI","DOMAIN","CLASH","FIST","INFINITY","DISMANTLE","CLEAVE","JOGO","JOGO_RUMBLE"};
        for (int i=0; i<old.length; i++) check(Profile.values()[i].name().equals(old[i]), "legacy ordinal " + i);
        for (String id : new String[]{"infinity", "dismantle", "cleave", "jogo", "jogo_rumble", "divergent_fist"}) {
            Profile profile = Profile.forTechnique(id);
            check(profile != null && profile.supports(Phase.IMPACT), "confirmed contact missing: " + id);
            edge(profile, Phase.IMPACT, -1);
            edge(profile, Phase.IMPACT, -1);
            check(count(Phase.IMPACT) == 1, "same-position duplicate " + id);
            mixer.clear();
        }
        Profile cuts = Profile.forTechnique("dismantle");
        edge(cuts, Phase.WINDUP, 7);
        advance(3);
        check(live.isEmpty(), "short fixed slash must not start a hold loop");
        edge(cuts, Phase.RELEASE, 7);
        advance(5);
        check(live.size()==1 && count(Phase.RELEASE)==1, "short release needs no false recovery");
        mixer.clear();
        check(keys.size() == 68, "registry size");
        int legacy = 0;
        for (Profile p : Profile.values()) for (Phase phase : Phase.values()) {
            if (p.supports(phase) && !new AudioCue(p, phase).extended()) legacy++;
        }
        check(legacy == 54, "all original events stay on the original channel");
        check(Profile.forTechnique("divine_dogs") == Profile.forTechnique("nue"), "summons");
        check(Profile.forTechnique("rika_beam") == Profile.RIKA, "Rika");
        check(Profile.forTechnique("world_slash") == Profile.WCS, "WCS");
        check(Profile.forTechnique("unknown") == null, "unmapped stays silent");

        edge(Profile.RED, Phase.WINDUP, 7);
        edge(Profile.RED, Phase.WINDUP, 7);
        advance(2);
        check(live.size() == 1 && count(Phase.CHARGE) == 0, "no double or premature play");
        edge(Profile.RED, Phase.CANCEL, 7);
        advance(5);
        check(count(Phase.CHARGE) == 0 && count(Phase.CANCEL) == 1, "cancel pending start");
        mixer.clear();

        edge(Profile.PURPLE, Phase.WINDUP, 2);
        edge(Profile.FUGA, Phase.WINDUP, 3);
        advance(4);
        edge(Profile.RED, Phase.CANCEL, 2);
        check(count(Phase.CHARGE) == 2, "stale cancellation ignored");
        edge(Profile.PURPLE, Phase.RELEASE, 2);
        edge(Profile.PURPLE, Phase.RELEASE, 2);
        check(count(Phase.CHARGE) == 1 && count(Phase.RELEASE) == 1, "one release, other caster survives");
        advance(4);
        check(count(Phase.RECOVERY) == 0, "actual cast recovery delay");
        advance(1);
        check(count(Phase.RECOVERY) == 1, "recovery at requested tick");
        missing.add(3);
        advance(1);
        check(count(Phase.CHARGE) == 0, "death");
        missing.clear();
        mixer.clear();

        edge(Profile.RIKA, Phase.WINDUP, 8);
        advance(4);
        edge(Profile.BLUE, Phase.WINDUP, 8);
        advance(4);
        check(count(Phase.CHARGE) == 1 && live.stream().allMatch(v -> v.cue().profile() == Profile.BLUE),
            "replacement retires old loop");
        advance(101);
        check(live.isEmpty(), "lost release failsafe");
        mixer.travel(Profile.WCS, 12);
        check(live.isEmpty(), "no travel for a hitscan");
        mixer.travel(Profile.RED, 12);
        mixer.travel(Profile.RED, 12);
        check(count(Phase.TRAVEL) == 1, "no duplicate after tracking");
        mixer.unload(12);
        check(live.isEmpty(), "projectile removed");

        for (int i = 0; i < 50; i++) mixer.travel(Profile.PURPLE, i);
        check(count(Phase.TRAVEL) == AudioMixer.MAX_LOOPS, "loop cap");
        for (int i = 0; i < 50; i++) {
            mixer.edge(new AudioCue(Profile.CLASH, Phase.IMPACT), -1, i, 0, 0, 0);
        }
        check(live.size() == AudioMixer.MAX_VOICES && count(Phase.TRAVEL) == 0, "strong hits preempt loops");
        mixer.travel(Profile.RED, 60);
        check(count(Phase.TRAVEL) == 0, "low priority cannot steal impacts");
        mixer.clear();
        edge(Profile.DOMAIN, Phase.IMPACT, -1);
        edge(Profile.DOMAIN, Phase.IMPACT, -1);
        check(live.size() == 1, "same impact not doubled");
        edge(Profile.RED, Phase.WINDUP, 1);
        edge(Profile.BLUE, Phase.RELEASE, 2);
        mixer.travel(Profile.FUGA, 3);
        mixer.clear();
        advance(120);
        check(live.isEmpty(), "world change clears active and pending");
        edge(Profile.RED, Phase.CHARGE, 1);
        mixer.edge(new AudioCue(Profile.RED, Phase.IMPACT), -1, Double.NaN, 0, 0, 0);
        check(live.isEmpty(), "reject client-only network phases / nonfinite position");
        System.out.println("AudioEngineCheck PASS " + checks);
    }
}
