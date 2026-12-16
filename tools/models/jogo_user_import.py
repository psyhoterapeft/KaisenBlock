#!/usr/bin/env python3
"""Integrate the single approved Jogo GeckoLib asset. All archive entries are data, never executed."""
import argparse
from copy import deepcopy
import hashlib
import json
from pathlib import Path
import zipfile

ROOT = Path(__file__).resolve().parents[2]
ARCHIVE_SHA256 = "27053a2e912772f0944ed1736710644d48d68784f44574dae0c8cd10af972d1c"
POLISH_SHA256 = "28a9534397ba5081e8504d326d03849bba0a5f049eb61f6f33257b3cad44f356"
BASE = "assets/cursedtech/"
IDS = "animation.jogo."
IMPORTS = {
    "assets/modid/geo/jogo.geo.json": "geo/entity/jogo.geo.json",
    "assets/modid/animations/jogo.animation.json": "animations/entity/jogo.animation.json",
    "assets/modid/textures/entity/jogo.png": "textures/entity/jogo.png",
}
OLD_GLOW = ("textures/entity/jogo_glowmask.png", "textures/entity/jogo_eyes.png")


def number(seconds):
    return f"{seconds:.6f}".rstrip("0").rstrip(".") or "0"


def retime(clip, duration, remap, first=0):
    """Preserve author poses/interpolation while moving their timeline to a server event."""
    result = deepcopy(clip)
    result["animation_length"] = duration
    for target in result["bones"].values():
        for key, curve in target.items():
            target[key] = {number(remap(float(t))): values for t, values in curve.items() if float(t) >= first}
    return result


def line(*keys):
    return {number(t): key for t, key in keys}


def symmetric(timeline):
    """One paired arm movement with independent forearm hinges and mirrored inward/outward roll."""
    arm = line(*( (t, [ax, ay, az]) for t, ax, ay, az, _ in timeline ))
    left = {t: [x, -y, -z] for t, (x, y, z) in arm.items()}
    elbows = line(*( (t, [b, 0, 0]) for t, _, _, _, b in timeline ))
    return {
        "right_arm": {"rotation": arm},
        "left_arm": {"rotation": left},
        "right_forearm": {"rotation": elbows},
        "left_forearm": {"rotation": deepcopy(elbows)}
    }


def create_clips(original):
    out = deepcopy(original)
    clips = out["animations"]
    attack = deepcopy(clips[IDS + "attack"])
    casting = clips[IDS + "casting"] # Keep the actual original authoring reference unchanged.
    # Attack and volley are immediate in JogoEntity; a second staged wind-up would lie about the hit.
    clips[IDS + "attack"] = retime(attack, .45, lambda t: t - .30, .30)
    clips[IDS + "volley"] = retime(casting, .65, lambda t: t - 1.0, 1.0)
    # 30 ticks from cast to the server's target explosion, followed by the same recovery poses.
    clips[IDS + "eruption"] = retime(casting, 2.0, lambda t: t * 1.5 if t <= 1 else 1.5 + (t - 1) * (.5/.65))

    # Additional animations are authored on the supplied 12-bone rig, with the same pose language.
    # Summon creates both spirits before the network animation can arrive: start in open-hands pose.
    clips[IDS + "summon"] = {
        "animation_length": 1.18, "loop": False, "bones": {
            **symmetric(((0,-29,7,69,-32),(.13,-23,10,78,-22),(.40,-22,5,71,-20),
                         (.67,-34,3,44,-34),(.94,-14,0,15,-17),(1.18,0,0,0,0))),
            "body": {"rotation": line((0,[-9,0,0]),(.16,[-12,0,0]),(.4,[-9,0,0]),(.76,[2,0,0]),(1.18,[0,0,0]))},
            "head": {"rotation": line((0,[-8,0,0]),(.16,[-12,0,0]),(.46,[-4,0,0]),(.76,[3,0,0]),(1.18,[0,0,0]))}
        }
    }
    # The roar occurs on the 38th mobTick call including the triggering one: 37 elapsed ticks.
    clips[IDS + "spawn"] = {
        "animation_length": 2.4, "loop": False, "bones": {
            "root": {
                "position": line((0,[0,-46,0]),(.28,[0,-41,0]),(.62,[0,-26,0]),(.92,[0,-10,0]),
                    (1.22,[0,-1.3,0]),(1.4,[0,.8,0]),(1.68,[0,0,0]),(1.85,[0,0,0]),(2.4,[0,0,0])),
                "rotation": line((0,[0,-105,0]),(.62,[0,-64,0]),(1.08,[0,-15,0]),(1.4,[0,0,0]),(2.4,[0,0,0])),
                "scale": line((0,[.78,.78,.78]),(.72,[.92,.94,.92]),(1.2,[1,1,1]),(2.4,[1,1,1])),
            },
            **symmetric(((0,-144,11,14,-37),(.62,-133,8,22,-42),(1.22,-99,9,27,-32),
                        (1.46,-51,7,22,-24),(1.85,-23,6,71,-18),(2.05,-19,4,58,-16),(2.4,0,0,0,0))),
            "body": {"rotation": line((0,[13,0,0]),(.8,[9,0,0]),(1.4,[6,0,0]),(1.85,[-15,0,0]),(2.4,[0,0,0]))},
            "head": {"rotation": line((0,[3,0,0]),(.8,[8,0,0]),(1.4,[-2,0,0]),(1.85,[-17,0,0]),(2.4,[0,0,0]))}
        }
    }
    # Collapse before vanilla removes the corpse; no server death lifetime or loot changes.
    clips[IDS + "death"] = {
        "animation_length": .9, "loop": "hold_on_last_frame", "bones": {
            "root": {
                "rotation": line((0,[0,0,0]),(.18,[-9,0,1]),(.34,[19,0,2]),(.58,[79,0,5]),
                                 (.68,[72,0,5]),(.83,[81,0,5]),(.9,[81,0,5])),
                "position": line((0,[0,0,0]),(.34,[0,.30,0]),(.58,[0,3.8,0]),(.9,[0,3.5,0])),
            },
            **symmetric(((0,0,0,0,0),(.18,-31,5,14,-36),(.34,-58,7,26,-41),
                         (.58,-141,1,14,-19),(.9,-151,0,15,-10))),
            "head": {"rotation": line((0,[0,0,0]),(.18,[-11,-3,3]),(.42,[12,3,5]),(.9,[8,3,7]))},
        }
    }
    return out


def integrate(archive):
    contents = archive.read_bytes()
    if hashlib.sha256(contents).hexdigest() != ARCHIVE_SHA256:
        raise ValueError("the supplied ZIP is not the previously approved upload")
    with zipfile.ZipFile(archive) as source:
        expected = {*IMPORTS, "README.txt"}
        if set(source.namelist()) != expected or len(source.infolist()) != len(expected) or source.testzip() is not None:
            raise ValueError("unexpected archive members or archive CRC")
        assets = {target: source.read(entry) for entry, target in IMPORTS.items()}
    model = json.loads(assets[IMPORTS["assets/modid/geo/jogo.geo.json"]])
    original = json.loads(assets[IMPORTS["assets/modid/animations/jogo.animation.json"]])
    if model["minecraft:geometry"][0]["description"]["identifier"] != "geometry.jogo":
        raise ValueError("incorrect model identifier")
    animations = create_clips(original)
    bones = {b["name"] for b in model["minecraft:geometry"][0]["bones"]}
    if any(not c["bones"].keys() <= bones for c in animations["animations"].values()):
        raise ValueError("animation references unknown bones")
    assets["animations/entity/jogo.animation.json"] = (json.dumps(animations, ensure_ascii=False, indent=2) + "\n").encode()
    fallback = ROOT / "build/polish-2026-12-15/cursedtech-1.0.0.jar"
    if hashlib.sha256(fallback.read_bytes()).hexdigest() != POLISH_SHA256:
        raise ValueError("known rollback JAR is absent or modified")
    root = ROOT / "src/main/resources" / BASE
    with zipfile.ZipFile(fallback) as previous:
        for path, replacement in assets.items():
            if (root/path).read_bytes() not in (previous.read(BASE+path), replacement):
                raise ValueError(f"{path} changed outside this integration")
        for path in OLD_GLOW:
            if (root/path).exists() and (root/path).read_bytes() != previous.read(BASE+path):
                raise ValueError(f"{path} changed outside this integration")
    record = ROOT / "art/jogo-user-import-2026-12-15"
    record.mkdir(exist_ok=True)
    (record / "Jogo-GeckoLib-4.zip").write_bytes(contents)
    for path, data in assets.items():
        (root / path).write_bytes(data)
        print(path, hashlib.sha256(data).hexdigest())
    # No matching mask from the author. The old masks are still in the byte-verified rollback JAR.
    for path in OLD_GLOW:
        (root / path).unlink(missing_ok=True)
    print("Original upload preserved, retired stale old glow textures, rollback JAR untouched")


if __name__ == "__main__":
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("archive", type=Path)
    integrate(p.parse_args().archive)
