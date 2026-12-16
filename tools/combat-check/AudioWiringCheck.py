"""Check source wiring and all sound resources. --jar [PATH] adds compiled artifact checks."""
from array import array
import argparse
import json
from pathlib import Path
import subprocess
import sys
import zipfile

root = Path(__file__).resolve().parents[2]
common = root / "src/main/java/com/cursedtech"
client = root / "src/client/java/com/cursedtech/client"
assets = root / "src/main/resources/assets/cursedtech"
parser = argparse.ArgumentParser()
parser.add_argument("--jar", nargs="?", const=root / "build/libs/cursedtech-1.0.0.jar", type=Path)
parser.add_argument("--decode", action="store_true", help="decode each generated OGG using FFmpeg")
args = parser.parse_args()


def read(path):
    return path.read_text(encoding="utf-8")


def unique(pairs):
    result = {}
    for key, value in pairs:
        assert key not in result, f"duplicate key: {key}"
        result[key] = value
    return result


server = read(common / "audio/AudioEngine.java")
registry = read(common / "registry/ModSounds.java")
renderer = read(client / "audio/ClientAudioEngine.java")
engine = read(common / "ability/TechniqueEngine.java")
assert read(common / "CursedTech.java").count("ModSounds.init();") == 1
assert read(client / "CursedTechClient.java").count("ClientAudioEngine.init();") == 1
assert registry.count("AudioEngine.init();") == 1 and "register(cue.key())" in registry
assert server.count("playS2C().register(AudioPayload.ID") == 1 and "playC2S" not in server
assert "if (viewer != player) send(viewer, packet)" in server and "PlayerLookup.tracking(player)" in server
assert server.count("ServerPlayNetworking.send(") == 1 and "ServerPlayNetworking.canSend(" in server
assert renderer.count("registerGlobalReceiver(AudioPayload.ID") == 1
assert server.count("playS2C().register(AudioPayload.Accent.ID") == 1 and "packet.wire()" in server
assert renderer.count("registerGlobalReceiver(AudioPayload.Accent.ID") == 1
for token in ("DISCONNECT.register", "ENTITY_UNLOAD.register", "mixer.unload(", "mixer.clear()",
              "client.getSoundManager().stop(", "getRegistryKey().getValue().equals(packet.dimension())"):
    assert token in renderer, token
for token, minimum in (("windup", 2), ("release", 3), ("cancel", 2)):
    assert engine.count("AudioEngine." + token + "(") >= minimum, token
for source, ids in {
    "combat/TechniqueClashEngine": ("clash",), "domain/DomainManager": ("domain",),
    "ability/GojoTechniques": ("blue",), "ability/SukunaTechniques": ("world_slash", "cleave"),
    "state/PlayerStates": ("infinity",), "entity/JogoEntity": ("jogo", "jogo_rumble"),
    "entity/ShadowSpiritEntity": ("kind().id",),
    "ability/YujiTechniques": ("black_flash", "divergent_fist"), "ability/YutaTechniques": ("rika_beam",),
    "entity/TechniqueProjectileEntity": ("red", "purple", "fuga", "dismantle"),
}.items():
    hooks = [line for line in read(common / (source + ".java")).splitlines() if "AudioEngine.impact(" in line]
    for key in ids:
        assert any((key if key.endswith("().id") else '"' + key + '"') in line for line in hooks), (source, key)

events = json.loads(read(assets / "sounds.json"), object_pairs_hook=unique)
lang = [json.loads(read(assets / f"lang/{code}.json"), object_pairs_hook=unique) for code in ("en_us", "ru_ru")]
expected = set()
for profile in ("blue", "red", "purple", "fuga", "wcs", "rika", "shikigami", "black_flash", "domain", "clash", "fist"):
    phases = {"impact"}
    if profile not in ("domain", "clash"):
        phases.update(("release", "recovery"))
        if profile != "black_flash":
            phases.update(("windup", "charge", "cancel"))
    if profile in ("red", "purple", "fuga"):
        phases.add("travel")
    if profile == "shikigami":
        phases.remove("impact")
    expected.update("cue_" + profile + "_" + phase for phase in phases)
for name in ("infinity", "dismantle", "cleave", "jogo", "jogo_rumble"):
    expected.add("cue_" + name + "_impact")
expected.add("cue_dismantle_release")
for name, phases in {"ten_shadows": ("windup", "release", "impact", "cancel"),
                     "void_fast": ("windup", "release", "cancel")}.items():
    expected.update(f"cue_{name}_{phase}" for phase in phases)
assert set(events) == expected | {"shadow", "barrier_hit", "barrier_break", "domain_open"}
files = {"sounds.json", "lang/en_us.json", "lang/ru_ru.json", "sounds/cursed/origin.txt"}
clips = set()
peaks = []
for key, data in events.items():
    subtitle = data["subtitle"]
    assert subtitle == "subtitles.cursedtech." + key and all(loc[subtitle].strip() for loc in lang), key
    assert len(data["sounds"]) == (2 if key.endswith("_impact") else 1), key
    for value in data["sounds"]:
        if key in expected:
            assert 16 <= value["attenuation_distance"] <= 48
        name = value if isinstance(value, str) else value["name"]
        assert name.startswith("cursedtech:") and ".." not in name
        path = "sounds/" + name.split(":")[1] + ".ogg"
        files.add(path)
        raw = (assets / path).read_bytes()
        header = raw.index(b"\x01vorbis")
        assert raw.startswith(b"OggS") and raw[header + 11] == 1, path
        if key not in expected:
            continue
        assert int.from_bytes(raw[header + 12:header + 16], "little") == 24000, path
        assert len(raw) < 32768 and raw not in clips, path
        clips.add(raw)
        if args.decode:
            pcm = subprocess.run(["ffmpeg", "-v", "error", "-xerror", "-i", "pipe:0",
                                  "-f", "s16le", "pipe:1"], input=raw, stdout=subprocess.PIPE, check=True).stdout
            values = array("h", pcm)
            if sys.byteorder != "little":
                values.byteswap()
            peak = max(map(abs, values)) / 32768
            assert .08 < peak < .99, (path, peak)
            peaks.append(peak)
assert len(clips) == 84 and len(expected) == 68
assert {p.relative_to(assets).as_posix() for p in (assets / "sounds").rglob("*.ogg")} == {
    name for name in files if name.endswith(".ogg")}
if args.jar:
    with zipfile.ZipFile(args.jar) as jar:
        assert jar.testzip() is None
        for path in files:
            assert jar.read("assets/cursedtech/" + path) == (assets / path).read_bytes(), path
        for name in ("audio/AudioCue", "audio/AudioMixer", "audio/AudioEngine", "audio/AudioPayload",
                     "registry/ModSounds", "client/audio/ClientAudioEngine"):
            assert jar.read("com/cursedtech/" + name + ".class").startswith(b"\xca\xfe\xba\xbe"), name
        for name, marker in (("CursedTech", b"com/cursedtech/registry/ModSounds"),
                             ("client/CursedTechClient", b"com/cursedtech/client/audio/ClientAudioEngine"),
                             ("ability/TechniqueEngine", b"com/cursedtech/audio/AudioEngine")):
            assert marker in jar.read("com/cursedtech/" + name + ".class")
print(f"AudioWiringCheck PASS {len(expected)} new cues / {len(clips)} mono clips / 2 languages"
      + (" / JAR" if args.jar else "") + (f" / decoded max peak {max(peaks):.3f}" if peaks else ""))
