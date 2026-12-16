"""Freeze the protocol/save IDs (and optional pre-change archive). No Minecraft runtime."""
import argparse
import re
import tarfile
import zipfile
from pathlib import Path

root = Path(__file__).resolve().parents[2]
common = "src/main/java/com/cursedtech/"
client = "src/client/java/com/cursedtech/client/"
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("--before", type=Path, help="Local pre-change tar.gz for byte comparisons")
parser.add_argument("--jar", type=Path, help="Exact remapped candidate for a packaging audit")
args = parser.parse_args()
read = lambda file: (root / file).read_text(encoding="utf-8-sig")

legacy = """SPHERE RING DOME BEAM SLASH BOLTS FLASH SHAKE REMOVE PILLAR SPIRAL RIPPLE BOLT DOMAIN_PULSE
    WIDE_BEAM PURPLE_CHARGE WORLD_SLASH_CHARGE CHARACTER_AWAKEN DISMANTLE_CUT CLEAVE_CUT SHADOW_FLOW
    PHYSICAL_IMPACT DASH_WAKE YUTA_TRACE YUTA_AURA HITSTOP SIMPLE_DOMAIN SIMPLE_DOMAIN_RIPPLE
    BLINK_TRACE INFINITY_IMPACT DOMAIN_CLASH CREATURE_HIT ERUPTION_WARNING METEOR_WARNING""".split()
fx = read(common + "Fx.java")
pairs = re.findall(r"public static final int (\w+)\s*=\s*(\d+);", fx)
assert len(pairs) == len(set(k for k, _ in pairs)) == len(set(v for _, v in pairs)), pairs
id_by_key = {k:int(v) for k,v in pairs}
assert all(id_by_key.get(k) == i for i,k in enumerate(legacy)), id_by_key
assert all(v > 33 for k,v in id_by_key.items() if k not in legacy)
assert "TECHNIQUE_PHASE" in id_by_key

def entities(source):
    return re.findall(r'Registry\.register\(Registries\.ENTITY_TYPE,\s*CursedTech\.id\("([a-z_]+)"\)', source)

registry = common + "registry/ModEntities.java"
old_entities = ["technique", "cursed_spirit", "jogo", "divine_dog", "nue", "rika", "ember_insect"]
assert entities(read(registry)) == old_entities + ["shadow_spirit"]
attach = read(common + "registry/ModAttachments.java")
assert 'persistent(Codec.STRING)' in attach and 'buildAndRegister(CursedTech.id("character"))' in attach
assert all('buildAndRegister(CursedTech.id("'+k+'"))' in attach for k in ('shadow_mastery', 'shadow_selection', 'shadow_ready_at'))
assert len(set(re.findall(r'buildAndRegister\(CursedTech\.id\("([^"]+)"\)', attach))) == 4

def domain_types(source):
    declaration = source.split("public enum Type {", 1)[1].split(";", 1)[0].splitlines()
    result = []
    for line in declaration:
        m = re.search(r'^\s*([A-Z_]+)\("([a-z_]+)",.*Form\.(\w+)\)', line)
        if m:
            result.append(m.groups())
    return result

server = common + "domain/DomainManager.java"
old_domains = [('VOID','void','CLOSED'), ('SHRINE','shrine','OPEN'), ('GARDEN','garden','INCOMPLETE'), ('SWORDS','swords','CLOSED')]
assert domain_types(read(server)) == old_domains + [('COFFIN','coffin','CLOSED')]

scene = read(client + "fx/DomainScenes.java")
render = read(client + "fx/FxManager.java")
assert re.search(r'\bVOID\s*=\s*0;', scene) and re.search(r'\bGARDEN\s*=\s*2;', scene) and re.search(r'\bSWORDS\s*=\s*3;', scene)
assert re.search(r'\bTYPE\s*=\s*1;', read(client + "fx/ShrineVisualRules.java"))
coffin = read(common + "domain/CoffinRules.java")
assert re.search(r'\bTYPE_ID\s*=\s*4;', coffin)
assert re.search(r'\bCOFFIN\s*=\s*(?:(?:com\.cursedtech\.domain\.)?CoffinRules\.TYPE_ID|4);', scene)
assert 'case COFFIN ->' in scene, "Coffin ordinal exists but no scene"
assert 'replacesTerrain(' in render and 'Math.round(e.dir.x)' in render
assert 'new Vec3d(d.type.ordinal(), d.age, detail)' in read(server)

net = [common + "net/" + k + "Payload.java" for k in
    ("DomainState","Fx","Sync","Cast","TechniqueHold","TimedAnim","Anim")]
original_assets = ["src/main/resources/assets/cursedtech/" + p for p in
    ("geo/entity/jogo.geo.json","textures/entity/jogo.png","animations/entity/jogo.animation.json")]
original_assets += ["src/client/resources/assets/cursedtech/models/domain/malevolent_shrine.glb"]
if args.before:
    with tarfile.open(args.before) as z:
        old = lambda path: z.extractfile(path).read()
        assert entities(old(registry).decode()) == old_entities
        assert domain_types(old(server).decode()) == old_domains
        for path in net + original_assets:
            assert old(path) == (root/path).read_bytes(), path
        # The two existing write/read bodies are preserved around optional channel wrappers.
        import difflib
        for path, wrapper_start in [
            (common + "audio/AudioPayload.java", "public record Accent("),
            (common + "net/PoseAnimPayload.java", "public record Choreography("),
        ]:
            before = old(path).decode().splitlines()
            after = read(path).splitlines()
            skipped = [line for line in difflib.ndiff(before,after) if line.startswith("- ") and line[2:].strip()]
            assert not skipped, (path, skipped)
            assert wrapper_start in read(path)

if args.jar:
    with zipfile.ZipFile(args.jar) as z:
        names = z.namelist()
        assert z.testzip() is None and len(names) == len(set(names))
        for p in original_assets:
            asset = p.split("/resources/", 1)[1]
            assert z.read(asset) == (root/p).read_bytes(), asset
        for p in (
            "entity/ShadowSpiritEntity", "client/render/ShadowSpiritRenderer", "domain/CoffinRules",
            "net/PoseAnimPayload$Choreography", "audio/AudioPayload$Accent",
        ):
            assert z.read("com/cursedtech/"+p+".class").startswith(b"\xca\xfe\xba\xbe"), p

print("EXPANSION_COMPAT_OK: 34 frozen effect IDs, 4 historic domain IDs + Coffin, 7 existing entity IDs + Shadow Spirit"
      + (" / original codec and approved model bytes verified" if args.before else "")
      + (" / JAR" if args.jar else ""))

