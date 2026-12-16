"""Post-assemble JAR, class, translation and shader integrity audit."""
from pathlib import Path
import hashlib
import json
import zipfile

project = Path(__file__).resolve().parents[2]
jar_path = project / "build/libs/cursedtech-1.0.0.jar"
assert jar_path.is_file(), jar_path

def reject_duplicate_keys(pairs):
    result = {}
    for key, value in pairs:
        assert key not in result, f"duplicate JSON key: {key}"
        result[key] = value
    return result

with zipfile.ZipFile(jar_path) as jar:
    assert jar.testzip() is None, "JAR CRC failure"
    names = set(jar.namelist())
    assert len(names) == len(jar.namelist()), "duplicate JAR entries"
    required = {
        "com/cursedtech/ability/Ability.class",
        "com/cursedtech/ability/Characters.class",
        "com/cursedtech/ability/MaximumOutputSpec.class",
        "com/cursedtech/ability/MaximumOutputBlueProfile.class",
        "com/cursedtech/ability/MaximumCompanionProfiles.class",
        "com/cursedtech/ability/MaximumOutputInputRules.class",
        "com/cursedtech/ability/MaximumOutputInputRules$Mode.class",
        "com/cursedtech/ability/TechniqueEngine$HoldSession.class",
        "com/cursedtech/net/TechniqueHoldPayload.class",
        "com/cursedtech/client/CursedTechClient.class",
        "com/cursedtech/client/HotkeyCasting.class",
        "com/cursedtech/client/EnglishKeyLabels.class",
        "com/cursedtech/ability/ProjectileChargeProfile.class",
        "com/cursedtech/ability/PurpleChargeProfile.class",
        "com/cursedtech/client/CursedHud.class",
        "com/cursedtech/client/screen/RadialMenuScreen.class",
        "com/cursedtech/client/screen/KeyHelpScreen.class",
        "assets/cursedtech/lang/en_us.json",
        "assets/cursedtech/lang/ru_ru.json",
    }
    missing = required - names
    assert not missing, f"missing JAR entries: {sorted(missing)}"
    assert any(n.startswith("com/cursedtech/ability/GojoTechniques$") for n in names), "missing Gojo charged caster"
    assert b"GOJO_MAXIMUM_PURPLE_OUTPUT" in jar.read("com/cursedtech/ability/Characters.class")
    assert b"MAXIMUM_PURPLE_CHARGER" in jar.read("com/cursedtech/ability/GojoTechniques.class")

    json_entries = [n for n in names if n.startswith("assets/cursedtech/") and n.endswith(".json")]
    for entry in json_entries:
        json.loads(jar.read(entry), object_pairs_hook=reject_duplicate_keys)

    for locale in ("en_us", "ru_ru"):
        data = json.loads(jar.read(f"assets/cursedtech/lang/{locale}.json"),
                          object_pairs_hook=reject_duplicate_keys)
        for key in ("key.cursedtech.maximum_output", "msg.cursedtech.maximum_output_blue",
                    "msg.cursedtech.maximum_output_unavailable", "gui.cursedtech.maximum_output_key",
                    "msg.cursedtech.maximum_output_fuga", "msg.cursedtech.maximum_output_red",
                    "msg.cursedtech.maximum_output_purple"):
            assert key in data and data[key], (locale, key)

    shader_root = project / "src/client/resources/assets/cursedtech/shaders/core"
    shaders = [f for f in shader_root.rglob("*") if f.is_file()]
    for source in shaders:
        entry = "assets/cursedtech/shaders/core/" + source.relative_to(shader_root).as_posix()
        assert entry in names and jar.read(entry) == source.read_bytes(), entry

print("JAR_OK", jar_path.stat().st_size, hashlib.sha256(jar_path.read_bytes()).hexdigest())
print("CLASSES_OK", len(required), "JSON_OK", len(json_entries), "SHADERS_IDENTICAL", len(shaders))
