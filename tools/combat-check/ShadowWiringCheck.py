"""Static and optional jar checks. Does not launch Minecraft, Fabric GameTest, or a rendered client."""
import argparse
import json
import re
from pathlib import Path
from zipfile import ZipFile

parser = argparse.ArgumentParser()
parser.add_argument("--jar", type=Path)
opts = parser.parse_args()
root = Path(__file__).resolve().parents[2]
src = root / "src"
main = src / "main/java/com/cursedtech"
client = src / "client/java/com/cursedtech/client"
assets = src / "main/resources/assets/cursedtech"
def read(path):
    return path.read_text(encoding="utf-8-sig")
def java(path):
    return read(main / (path + ".java"))

forms = ["toad", "rabbit_escape", "max_elephant", "great_serpent", "round_deer", "piercing_ox", "mahoraga"]
kind = java("ability/ShadowKind")
assert re.findall(r'^\s+[A-Z_]+\("([a-z_]+)",', kind, re.M) == forms
assert 'MegumiTechniques::domain),\n        TenShadows.slot()' in java("ability/Characters")
assert "TEN_SHADOWS(8,17)" in java("ability/FixedWindup")
engine = java("ability/TechniqueEngine")
cast = engine[engine.index("public static void cast("):engine.index("private static boolean castFixed(")]
assert cast.index("TenShadows.resolve(p)") < cast.index("st.cooldowns[index] > 0") < cast.rindex("castFixed(")
assert "TenShadows.cycle(p); return;" in cast
assert "if (def == Characters.MEGUMI && index == TenShadows.SLOT) TenShadows.persistCooldown" in engine
ten = java("ability/TenShadows")
assert 'new Ability(form.id, form.cost, form.cooldown, form.recovery,' in ten
assert ten.index("world.spawnEntity(spirit)") < ten.index("TechniqueVisuals.releaseShadow")
assert ten.index("world.spawnEntity(spirit)") < ten.index("ShadowRules.master(before, form)")
assert ten.count(".spawnEntity(") == 1
assert all(hook in ten for hook in ("AFTER_PLAYER_CHANGE_WORLD", "ENTITY_UNLOAD", "AFTER_DEATH", "DISCONNECT",
                                    "SERVER_STOPPING", "END_SERVER_TICK", "ACTIVE.remove(owner.getUuid(), spirit)"))
assert "getOverworld().getTime()" in ten and "ShadowRules.remaining(" in ten
assert "shadowChoiceAfter" in ten and "copyOnDeath" in java("registry/ModAttachments")
assert "TenShadows.restoreCooldown(p, st)" in java("state/PlayerStates")
assert 'TenShadows.clearCooldown(p)' in java("ModCommands")
assert "    TenShadows.dismiss(p)" in java("ModCommands") and java("state/PlayerStates").count("TenShadows.dismiss(p)") >= 2
assert "SHADOW_SPIRIT" in java("registry/ModEntities") and "TenShadows.init()" in java("CursedTech")

spirit = java("entity/ShadowSpiritEntity")
assert all(name in spirit for name in ("canMoveTo(this, destination)", "shouldSave() { return false;",
                                       "DomainEngine.separates(owner, target)", "owner.shouldDamagePlayer(player)",
                                       "expireAt",
                                       "if (applied && before > getHealth()", "adaptation.multiplier(category)"))
assert "kind().color, (float) length, ticks, 0" in spirit  # BEAM scale is range, not radius.
assert ".spawnEntity(" not in spirit and ".setBlockState(" not in spirit
assert 'dataTracker.set(WHEEL, adaptation.wheelStep())' in spirit
assert 'new AnimationController<>(this, "action", 0' in spirit
assert all(hook in spirit for hook in ("scatter(world)", "torrent(world)", "mend(world)", "charge(world)", "strike(world, target)"))
assert "ModEntities.SHADOW_SPIRIT, ShadowSpiritRenderer::new" in read(client / "CursedTechClient.java")
render = read(client / "render/ShadowSpiritRenderer.java")
assert "spirit.wheelStep()" in render and "getDeathMaxRotation" in render
assert all(('"' + form + '"') in render for form in forms)
assert all("gui.cursedtech.shadow_variable_cost" in read(client / "screen" / f)
           for f in ("TechniqueListWidget.java", "RadialMenuScreen.java"))
assert all(('"' + form + '"') in java("net/AnimationRules") for form in forms)
assert all(('"' + form + '"') in java("audio/AudioCue") for form in forms)

members = []
for locale in ("en_us", "ru_ru"):
    data = json.loads(read(assets / "lang" / (locale + ".json")))
    for name in forms + ["ten_shadows"]:
        assert data["ability.cursedtech." + name] and data["ability.cursedtech." + name + ".desc"]
    assert data["gui.cursedtech.shadow_variable_cost"] and data["msg.cursedtech.shadow_selected"]
    assert data["msg.cursedtech.shadow_adapt"].count("%s") == 2
    members.append("lang/" + locale + ".json")
for name in forms:
    model = f"geo/entity/{name}.geo.json"
    anim = f"animations/entity/{name}.animation.json"
    image = f"textures/entity/{name}.png"
    geo = json.loads(read(assets / model))["minecraft:geometry"][0]
    assert geo["bones"] and len(geo["bones"]) < 48
    clips = json.loads(read(assets / anim))["animations"]
    assert all(f"animation.{name}.{clip}" in clips for clip in ("idle", "walk", "appear", "attack", "turn", "vanish"))
    assert (assets / image).read_bytes().startswith(b"\x89PNG\r\n\x1a\n")
    members.extend((model, anim, image))
members.append("textures/gui/ability/ten_shadows.png")
assert (assets / members[-1]).is_file()

if opts.jar:
    with ZipFile(opts.jar) as jar:
        assert jar.testzip() is None
        for member in members:
            assert jar.read("assets/cursedtech/" + member) == (assets / member).read_bytes(), member
        for cls, symbols in {
            "ability/Characters": ("TenShadows",),
            "ability/TenShadows": ("findSpace", "withinBudget", "persistCooldown", "releaseShadow"),
            "combat/ShadowRules$Adaptation": ("multiplier", "observe", "wheelStep"),
            "entity/ShadowSpiritEntity": ("stale", "mark", "wheelStep", "guard", "torrent"),
            "client/render/ShadowSpiritRenderer": ("rabbit_escape", "piercing_ox", "mahoraga"),
        }.items():
            code = jar.read("com/cursedtech/" + cls + ".class")
            assert all(symbol.encode() in code for symbol in symbols), cls
print(f"SHADOW_WIRING_OK: {len(forms)} forms, {len(members)} assets, authoritative lifecycle, RU/EN"
      + (" + packaged byte audit" if opts.jar else ""))

