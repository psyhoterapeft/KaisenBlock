"""Offline geometry, atlas, action onset & packaging checks. No Minecraft runtime."""
import argparse
import json
import math
import struct
import zipfile
import zlib
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
BASE = 'assets/cursedtech/'
# Independently specified server contact ticks; the on-screen pose holds three ticks from there.
TARGETS = {
    'toad': (5, 'tongue', 'scale', 13.6),
    'rabbit_escape': (5, 'ear_l', 'rotation', 9.6),
    'max_elephant': (12, 'trunk', 'rotation', 36),
    'great_serpent': (5, 'jaw', 'rotation', 24.8),
    'round_deer': (12, 'antler_l', 'rotation', 32.8),
    'piercing_ox': (14, 'head', 'rotation', 24.8),
    'mahoraga': (9, 'arm_r', 'rotation', 53.6),
}

def vector(v):
    assert len(v) == 3 and all(math.isfinite(x) for x in v), v


def validate_png(data, wh):
    assert data[:8] == b'\x89PNG\r\n\x1a\n'
    assert struct.unpack('>II', data[16:24]) == wh
    i, pixels = 8, bytearray()
    while i < len(data):
        size, kind = struct.unpack_from('>I4s', data, i)
        offset = i + 8
        assert zlib.crc32(data[i + 4:offset + size]) == struct.unpack_from('>I', data, offset + size)[0]
        if kind == b'IDAT':
            pixels.extend(data[offset:offset + size])
        i += size + 12
    assert len(zlib.decompress(pixels)) >= wh[0] * wh[1] * 3 and kind == b'IEND'


def validate(variant, asset):
    hit, contact, channel, height = TARGETS[variant]
    model = json.loads(asset('geo/entity/' + variant + '.geo.json'))['minecraft:geometry'][0]
    desc = model['description']
    wh = desc['texture_width'], desc['texture_height']
    assert desc['identifier'] == 'geometry.' + variant
    image = asset('textures/entity/' + variant + '.png')
    validate_png(image, wh)
    bones = {}
    boxes = []
    for bone in model['bones']:
        name = bone['name']
        assert name not in bones and (name == 'root' or bone.get('parent') in bones), name
        vector(bone['pivot'])
        bones[name] = bone
        for box in bone.get('cubes', []):
            boxes.append(box)
            for key in ('origin', 'size', 'rotation', 'pivot'):
                if key in box:
                    vector(box[key])
            assert min(box['size']) > 0
            assert set(box['uv']) == {'north', 'south', 'west', 'east', 'up', 'down'}
            for face in box['uv'].values():
                for offset, extent, limit in zip(face['uv'], face['uv_size'], wh):
                    assert 0 <= offset < offset + extent <= limit, (variant, face, wh)
    assert 'root' in bones and 'head' in bones and any(n.startswith('lit_') for n in bones)
    assert min(box['origin'][1] for box in boxes) >= -.35, variant
    top = max(box['origin'][1] + box['size'][1] for box in boxes)
    assert .8 * height < top < 1.22 * height, (variant, top, height)
    if variant == 'mahoraga':
        assert 'wheel' in bones
        assert all(bones[f'lit_rune_{i}']['cubes'] for i in range(8))
    # Never key the replicated dial itself: its absolute angle is the tracked server step.
    clips = json.loads(asset('animations/entity/' + variant + '.animation.json'))['animations']
    assert set(clips) == {f'animation.{variant}.{n}' for n in ('idle','walk','attack','turn','appear','vanish')}
    frames = 0
    for name, clip in clips.items():
        duration = clip['animation_length']
        assert duration > 0 and clip['bones'] and clip['bones'].keys() <= bones.keys()
        assert 'wheel' not in clip['bones']
        loops = name.split('.')[-1] in ('idle','walk')
        assert (clip['loop'] is True) == loops, name
        for tracks in clip['bones'].values():
            assert tracks and tracks.keys() <= {'scale','rotation','position'}
            for kind, keys in tracks.items():
                ts = [float(t) for t in keys]
                assert ts == sorted(set(ts)) and ts[0] == 0 and ts[-1] <= duration, (name, ts)
                frames += len(keys)
                values = list(keys.values())
                if loops:
                    assert values[0] == values[-1] and ts[-1] == duration, name
                for vec in values:
                    vector(vec)
                    if kind == 'scale':
                        assert min(vec) > 0
    attack = clips[f'animation.{variant}.attack']
    points = {round(float(t) * 20, 3): vec for t, vec in attack['bones'][contact][channel].items()}
    assert points[0] != points[hit] == points[hit + 3], (variant, points)
    dissipate = clips[f'animation.{variant}.vanish']
    assert dissipate['animation_length'] == .4 and dissipate['loop'] == 'hold_on_last_frame'
    assert list(dissipate['bones']['root']['scale'].values())[-1][1] < .05
    print(f'{variant}: {len(boxes)} cubes, {len(bones)} bones, {frames} keys, pose +{hit}t')
    return len(boxes), len(bones), frames, image


def check(jar=None):
    def asset(name):
        path = ROOT / 'src/main/resources' / BASE / name
        assert path.is_file(), f'missing: {name}'
        data = path.read_bytes()
        if jar:
            assert jar.read(BASE + name) == data, 'stale packaged asset: ' + name
        return data
    validate_png(asset('textures/gui/ability/ten_shadows.png'), (32,32))
    cubes, bones, keys, images = zip(*(validate(v, asset) for v in TARGETS))
    assert len(set(images)) == len(TARGETS)
    if jar:
        for cls in ('ShadowSpiritRenderer', 'ShadowDial'):
            assert 'com/cursedtech/client/render/' + cls + '.class' in jar.namelist()
    print(f'SHADOW_ART_PASS: {len(images)} distinct atlases; {sum(cubes)} cubes; {sum(bones)} bones; '
          f'42 clips; {sum(keys)} keyframes' + ('; JAR exact' if jar else ''))


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--jar', type=Path)
    opt = parser.parse_args()
    if opt.jar:
        with zipfile.ZipFile(opt.jar) as packaged:
            check(packaged)
    else:
        check()
