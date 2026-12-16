#!/usr/bin/env python3
"""Check the exact user Jogo attachment against source resources and an optional packaged JAR."""
import argparse
import hashlib
import json
import re
import struct
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
BASE = "assets/cursedtech/"
ORIGINAL = "assets/modid/"
ARCHIVE_SHA256 = "27053a2e912772f0944ed1736710644d48d68784f44574dae0c8cd10af972d1c"
PATHS = {
    "geometry": "geo/entity/jogo.geo.json",
    "texture": "textures/entity/jogo.png",
    "clip": "animations/entity/jogo.animation.json",
}
READY = {"idle", "walk", "attack", "volley", "eruption", "summon", "spawn", "death"}
PREFIX = "animation.jogo."


def frames(clip, name, channel="rotation"):
    return {float(t): value for t, value in clip["bones"][name][channel].items()}


def png_size(contents):
    assert contents[:8] == b"\x89PNG\r\n\x1a\n", "not a PNG"
    return struct.unpack(">II", contents[16:24])


def verify(archive, jar=None):
    assert hashlib.sha256(archive.read_bytes()).hexdigest() == ARCHIVE_SHA256, "not the approved upload"
    with zipfile.ZipFile(archive) as source:
        assert source.testzip() is None
        original_geo = source.read(ORIGINAL + "geo/jogo.geo.json")
        original_png = source.read(ORIGINAL + "textures/entity/jogo.png")
        authored = json.loads(source.read(ORIGINAL + "animations/jogo.animation.json"))["animations"]
    root = ROOT / "src/main/resources" / BASE
    geo, texture, animation = [(root / PATHS[key]).read_bytes() for key in ("geometry", "texture", "clip")]
    assert geo == original_geo, "game geometry is not the uploaded model"
    assert texture == original_png, "game texture is not the uploaded atlas"
    model = json.loads(geo)["minecraft:geometry"][0]
    assert model["description"]["identifier"] == "geometry.jogo"
    wh = png_size(texture)
    assert wh == (model["description"]["texture_width"], model["description"]["texture_height"]) == (1024, 1024)
    names = {bone["name"] for bone in model["bones"]}
    assert len(names) == 12 and sum(len(b.get("cubes", [])) for b in model["bones"]) == 104
    assert all(not b.get("parent") or b["parent"] in names for b in model["bones"])
    for bone in model["bones"]:
        for cube in bone.get("cubes", []):
            for face in cube["uv"].values():
                for offset,length,limit in zip(face["uv"], face["uv_size"], wh):
                    assert 0 <= min(offset, offset + length) <= max(offset, offset + length) <= limit, "UV outside user atlas"

    clips = json.loads(animation)["animations"]
    for unsullied in ("idle", "walk", "casting"):
        assert clips[PREFIX + unsullied] == authored[PREFIX + unsullied], f"{unsullied}: author's clip changed"
    entity = (ROOT / "src/main/java/com/cursedtech/entity/JogoEntity.java").read_text(encoding="utf-8")
    ids = set(re.findall(r'"animation\.jogo\.(\w+)"', entity))
    assert ids == READY and ids <= {n.removeprefix(PREFIX) for n in clips}
    for name in ids:
        clip = clips[PREFIX + name]
        assert clip["bones"] and clip["bones"].keys() <= names, f"{name}: unknown bones"
        for tracks in clip["bones"].values():
            for track in tracks.values():
                for time in track:
                    assert 0 <= float(time) <= clip["animation_length"], (name,time)
    assert clips[PREFIX + "idle"]["loop"] is True and clips[PREFIX + "walk"]["loop"] is True
    assert clips[PREFIX + "death"]["loop"] == "hold_on_last_frame"

    attack = clips[PREFIX+"attack"]
    volley = clips[PREFIX+"volley"]
    eruption = clips[PREFIX+"eruption"]
    for name in authored[PREFIX+"attack"]["bones"]:
        assert frames(attack,name)[0] == frames(authored[PREFIX+"attack"],name)[0.3], "mis-timed contact"
    for name in authored[PREFIX+"casting"]["bones"]:
        assert frames(volley,name)[0] == frames(authored[PREFIX+"casting"],name)[1.0], "mis-timed shot"
        assert frames(eruption,name)[1.5] == frames(authored[PREFIX+"casting"],name)[1.0], "eruption release not at 30 ticks"
    assert abs(frames(clips[PREFIX+"summon"],"right_arm")[0][2]) >= 50, "summon arms not opening at spawn"
    assert frames(clips[PREFIX+"spawn"],"root","position")[0][1] < -32
    assert frames(clips[PREFIX+"spawn"],"root","position")[1.85][1] == 0, "spawn roar while hidden"
    assert frames(clips[PREFIX+"death"],"root")[0.9][0] >= 70 and clips[PREFIX+"death"]["animation_length"] <= 0.95
    windup = re.search(r"static\s+final\s+int\s+WINDUP\s*=\s*(\d+)\s*;", entity)
    assert windup and int(windup[1]) / 20 == 1.5, "server windup differs from authored release"
    assert "Scheduler.later(WINDUP," in entity and "introRoar = 38" in entity
    assert '"action", 0,' in entity, "an animation transition delays same-tick contact"

    renderer = (ROOT / "src/client/java/com/cursedtech/client/render/JogoRenderer.java").read_text(encoding="utf-8")
    assert "withScale(1.61f)" in renderer and "PulsingGlowLayer" not in renderer
    assert "isPlayingTriggeredAnimation()" in renderer and '"head"' in renderer
    for stale in ("textures/entity/jogo_glowmask.png", "textures/entity/jogo_eyes.png"):
        assert not (root / stale).exists(), "old incompatible glow texture still ships"

    if jar:
        with zipfile.ZipFile(jar) as packaged:
            for name,data in zip(("geometry","texture","clip"),(geo,texture,animation)):
                assert packaged.read(BASE + PATHS[name]) == data, f"jar has stale {name}"
            assert BASE + "textures/entity/jogo_glowmask.png" not in packaged.namelist()
            assert BASE + "textures/entity/jogo_eyes.png" not in packaged.namelist()
            assert "com/cursedtech/client/render/JogoRenderer.class" in packaged.namelist()
    print("JOGO_USER_IMPORT_PASS: exact ZIP geometry/atlas, 104 cubes and their UVs, all 8 controller clips, "
          "release timeline, head tracking, old glow removed" + (", packaged JAR" if jar else ""))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("archive", type=Path)
    parser.add_argument("--jar", type=Path)
    args = parser.parse_args()
    verify(args.archive, args.jar)
