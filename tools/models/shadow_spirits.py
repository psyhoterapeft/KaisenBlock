#!/usr/bin/env python3
"""Build the seven original shadow rigs, pixel atlases & GeckoLib 4 clips.

Run from any directory: python3 tools/models/shadow_spirits.py
Coordinates in 1/16 block units, +Y up, -Z forward. All clip times below are server ticks.
Only the seven named output sets are written; no source images or existing models are read.
"""
import json
import math
import struct
import zlib
from pathlib import Path

OUT = Path(__file__).resolve().parents[2] / 'src/main/resources/assets/cursedtech'
SIDES = ((-1, 'l'), (1, 'r'))
ZERO, ONE = (0, 0, 0), (1, 1, 1)
FACES = ('north', 'south', 'west', 'east', 'up', 'down')
# Marked accents are their own bones. The renderer lights them in the existing pass.
INK, SHADE, COAT, EDGE, PALE, TRIM, GOLD, EYE, LIGHT, ROSE, DARK, GLINT = range(12)
BASE = ('151426', '272339', '554969', 'ab92bb', 'ede4da', '8d512e',
        'efa646', 'ff9a34', 'ffefaf', 'd65571', '381d3a', 'fff8db')


def png(size, channels, raw):
    def chunk(tag, b):
        return struct.pack('>I', len(b)) + tag + b + struct.pack('>I', zlib.crc32(tag + b))
    return (b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', size,size,8,2 if channels == 3 else 6,0,0,0))
            + chunk(b'IDAT', zlib.compress(raw, 9)) + chunk(b'IEND', b''))


def crest():
    """Ten (十) in a twin-ring seal with a gold north point. Transparent outside the seal."""
    def sample(x, y):
        d = math.hypot(x, y)
        if d > 16:
            return (0,0,0,0)
        if (abs(x) < 1.65 and abs(y) <= 9.65) or (abs(y+1) <= 1.44 and abs(x) <= 9.33):
            return (250,243,255,255)
        if abs(x)+abs(y+14.2) <= 2.45:
            return (255,209,111,255)
        if d >= 14.15:
            return (154,133,236,255)
        if 12.35 <= d < 12.85 or (d > 11.6 and abs(math.sin(4*math.atan2(x,y))) < .21):
            return (99,87,174,255)
        light = round(31 * max(0,1 - d/13))
        return (21+light,20+light,46+light*2,255)
    raw = bytearray()
    for y in range(32):
        raw.append(0)
        for x in range(32):
            values = [sample(x-16+(u+.5)/4, y-16+(v+.5)/4) for u in range(4) for v in range(4)]
            raw.extend(round(sum(c)/16) for c in zip(*values))
    return png(32, 4, raw)


def atlas(palette):
    """16px material chips. Baked edge light, broken highlights and graded undersides."""
    raw = bytearray()
    for y in range(64):
        raw.append(0)
        for x in range(64):
            i, u, v = (y // 16 * 4 + x // 16), x % 16, y % 16
            rgb = bytes.fromhex(palette[i % len(palette)])
            # Darker creases at the base, broken rim at the top. No random-seed dependency.
            grain = ((u // 2 * 37 + v // 2 * 19 + u * v // 5 + i) % 13 - 6)
            shade = 9 - v * 1.24 + grain * .85
            if u in (1,14) or v == 14:
                shade -= 11
            if v == 1 or (u == 2 and v < 9 and v not in (4,7)):
                shade += 19
            if i in (COAT, SHADE) and (u + v // 2) % 8 <= 1 and v in (4,5,10,11):
                shade += 9
            if i in (GOLD, TRIM) and (u + v) % 12 in (4,5):
                shade += 23
            raw.extend(max(0, min(255, round(c + shade))) for c in rgb)
    return png(64, 3, raw)


def vector(xyz):
    return [round(x, 4) for x in xyz]


class Clip:
    def __init__(self, ticks, loop):
        self.ticks = ticks
        self.channels = {}
        self.data = {'animation_length': ticks / 20, 'loop': loop, 'bones': self.channels}

    def keys(self, bone, channel, *poses):
        track = {str(t / 20): vector(v) for t, v in poses}
        assert channel not in self.channels.setdefault(bone, {}), (bone, channel)
        self.channels[bone][channel] = track

    def rot(self, bone, *poses):
        self.keys(bone, 'rotation', *poses)

    def pos(self, bone, *poses):
        self.keys(bone, 'position', *poses)

    def scale(self, bone, *poses):
        self.keys(bone, 'scale', *poses)

    def sway(self, bone, amplitude, phase=0, channel='rotation', bias=ZERO):
        def sample(i):
            wave = math.sin(math.tau * ((i % 8) / 8 + phase))
            return tuple(b + a * wave for b, a in zip(bias, amplitude))
        self.keys(bone, channel, *((self.ticks * i / 8, sample(i)) for i in range(9)))


class Rig:
    def __init__(self, kind, palette, height, idle, walk, hit, recover):
        self.kind, self.height, self.hit = kind, height, hit
        self.bones, self.clips = {}, {}
        self.palette = [palette.get(i, colour) for i, colour in enumerate(BASE)]
        self.bone('root', None, ZERO)
        self.idle = self.clip('idle', idle, True)
        self.walk = self.clip('walk', walk, True)
        self.attack = self.clip('attack', hit + 3 + recover)
        self.turn = self.clip('turn', 8)
        # Shared emergence/fade. No zero scale: avoid singular normal matrices.
        appear = self.clip('appear', 7)
        appear.scale('root', (0,(.72,.035,.72)), (2,(1.08,.42,1.08)), (5,(.97,1.06,.97)), (7,ONE))
        appear.pos('root', (0,(0,-height*.08,0)), (3,ZERO), (5,(0,height*.025,0)), (7,ZERO))
        vanish = self.clip('vanish', 8, 'hold_on_last_frame')
        vanish.scale('root', (0,ONE), (2,(.94,1.025,.94)), (5,(1.12,.51,1.12)), (8,(.68,.02,.68)))
        vanish.pos('root', (0,ZERO), (3,ZERO), (8,(0,-height*.05,0)))
        self.turn.rot('body', (0,ZERO), (2,(-5,-8,0)), (5,(1,4,0)), (8,ZERO))

    def clip(self, name, ticks, loop=False):
        clip = Clip(ticks, loop)
        self.clips[f'animation.{self.kind}.{name}'] = clip.data
        return clip

    def bone(self, name, parent, pivot):
        assert name not in self.bones and (not parent or parent in self.bones), name
        b = {'name': name, 'pivot': vector(pivot)}
        if parent:
            b['parent'] = parent
        self.bones[name] = b
        return name

    def box(self, bone, mat, center, size, rotation=ZERO, *, pivot=None, faces=None):
        def tile(i):
            # One-texel guard band on all sides; fractional thin prisms never get zero box UVs.
            return {'uv':[i % 4 * 16 + 1, i // 4 * 16 + 1], 'uv_size':[14,14]}
        b = {'origin': vector(c - d / 2 for c, d in zip(center, size)), 'size': vector(size),
             'uv': {f:tile((faces or {}).get(f, mat)) for f in FACES}}
        if rotation != ZERO:
            b.update(pivot=vector(pivot or center), rotation=vector(rotation))
        self.bones[bone].setdefault('cubes', []).append(b)

    def contact(self, bone, draw, strike, recoil, *, channel='rotation', rest=ZERO, start=None):
        """Show the attack tell first; hold the committed pose on and after the authoritative hit."""
        end, hit = self.attack.ticks, self.hit
        self.attack.keys(bone, channel, (0,rest), (start or hit - 2,draw), (hit,strike),
                         (hit + 3,strike), (hit + 5,recoil), (end,rest))

    def breathe(self, amount, pitch):
        self.idle.sway('body', (.008, amount, .008), channel='scale', bias=ONE)
        self.idle.sway('head', (pitch, 2, .75), .18)

    def stride(self, angle, amplitude):
        self.walk.sway('body', (1.3,1,.8))
        t = self.walk.ticks
        self.walk.pos('body', (0,ZERO), (t/4,(0,amplitude,0)), (t/2,ZERO), (3*t/4,(0,amplitude,0)), (t,ZERO))
        self.walk.sway('head', (-2.4,1,1.8), .12)
        for s, side in SIDES:
            self.walk.sway('front_' + side, (s*angle, 0, 0))
            self.walk.sway('back_' + side, (-s*angle, 0, 0), -.06)

    def save(self):
        description = {'identifier': 'geometry.' + self.kind, 'texture_width':64, 'texture_height':64,
                       'visible_bounds_width':6, 'visible_bounds_height':6,
                       'visible_bounds_offset':[0,self.height/32,0]}
        model = {'format_version':'1.12.0', 'minecraft:geometry':[
            {'description':description, 'bones':list(self.bones.values())}]}
        anim = {'format_version':'1.8.0', 'animations':self.clips}
        for folder, ext, data in [('geo','.geo.json',model), ('animations','.animation.json',anim)]:
            (OUT / folder / 'entity' / (self.kind + ext)).write_text(json.dumps(data, separators=(',',':')) + '\n')
        (OUT / 'textures/entity' / (self.kind + '.png')).write_bytes(atlas(self.palette))


def toad():
    r = Rig('toad', {SHADE:'295451', COAT:'588656', EDGE:'9ccf6e', PALE:'d4db94',
                     EYE:'ff8d31', ROSE:'f56785', DARK:'803552'}, 13.6, 42, 13, 5, 6)
    b = r.box
    r.bone('body','root',(0,4,1))
    b('body',COAT,(0,6,2),(11,8,11),faces={'down':PALE})
    b('body',SHADE,(0,10.12,2),(7,1.8,8))
    b('body',EDGE,(0,11,2),(2,.6,7))
    r.bone('head','body',(0,7,-2))
    b('head',COAT,(0,8,-5),(13,5.8,8),faces={'up':EDGE})
    b('head',SHADE,(0,6.35,-8.9),(12.8,.55,.55))
    r.bone('throat','head',(0,5,-4))
    b('throat',PALE,(0,4.2,-4.75),(10,4.6,7.8))
    r.bone('jaw','head',(0,6.4,-3.3))
    b('jaw',EDGE,(0,5.55,-6),(12.71,1.25,6.7))
    r.bone('tongue','head',(0,6.32,-8.3))
    b('tongue',ROSE,(0,6.3,-8.62),(1.6,.47,.65))
    b('tongue',DARK,(0,6.3,-8.98),(2.3,.57,.18))
    r.bone('lit_eyes','head',(0,10,-7))
    for s, side in SIDES:
        b('head',EDGE,(s*4.8,11.3,-6),(3.1,3.8,3.8))
        b('head',INK,(s*4.8,11.4,-7.95),(2.9,2.8,.5))
        b('lit_eyes',EYE,(s*4.8,11.5,-8.28),(2.5,2,.25))
        b('head',INK,(s*4.8,11.5,-8.45),(1.8,.55,.18))
        b('lit_eyes',GLINT,(s*4.3,12,-8.51),(.5,.4,.15))
        b('head',INK,(s*1.74,9,-9.07),(1,.6,.24))
        for z, y in ((1.5,9.3),(4.5,8.35)):
            b('body',EDGE,(s*5.45,y,z),(1.2,1.55,1.8))
        arm = r.bone('front_'+side,'root',(s*5.2,6,-3))
        b(arm,SHADE,(s*6,3.6,-3),(2.9,5.8,2.9),(12,0,-12*s))
        b(arm,EDGE,(s*6.45,.65,-4.15),(3.15,1.3,4.3))
        back = r.bone('back_'+side,'root',(s*4,5,4))
        b(back,COAT,(s*5.9,4.3,4.4),(4.55,6.2,8.2),(21,0,0))
        b(back,EDGE,(s*6.2,1.15,4.9),(3.9,2.1,8.5))
    r.breathe(.025, 2.8)
    r.idle.sway('throat', (.095,.16,.12), -.15, 'scale', ONE)
    r.walk.pos('body', (0,ZERO),(2,(0,-.8,0)),(6,(0,2.5,-.4)),(11,(0,.2,0)),(13,ZERO))
    r.walk.sway('head', (6,0,0))
    for _, side in SIDES:
        r.walk.sway('front_'+side,(-19,0,0))
        r.walk.sway('back_'+side,(28,0,0))
    r.contact('tongue', ONE, (1.5,2.2,30), (1.35,1.5,7), channel='scale', rest=ONE)
    r.contact('jaw',(6,0,0),(26,0,0),(11,0,0))
    r.contact('head',(-9,0,0),(4,0,0),(-5,0,0))
    r.contact('throat',(1.2,1.35,1.25),(.95,.74,.85),(1.1,1.15,1.1),channel='scale',rest=ONE)
    return r


def rabbit():
    r = Rig('rabbit_escape', {SHADE:'8886b8', COAT:'ddd7e8', EDGE:'f7f5ff', PALE:'fff7e2',
                              EYE:'ff4771', ROSE:'f9a4be', DARK:'b64b73'}, 9.6, 32, 10, 5, 6)
    b = r.box
    r.bone('body','root',(0,2,.25))
    b('body',COAT,(0,2.45,.6),(4.2,3.65,5.3),faces={'down':PALE})
    b('body',EDGE,(0,3.3,3.6),(2.4,2.3,2.3),(28,0,0))
    r.bone('head','body',(0,3,-1.15))
    b('head',EDGE,(0,4,-2.5),(4.4,3.75,3.45),faces={'down':COAT})
    b('head',ROSE,(0,3.53,-4.4),(.85,.55,.42))
    b('head',SHADE,(0,5.15,-4.24),(.64,.64,.19),(0,0,45))
    r.bone('lit_eyes','head',(0,4,-4.2))
    for s, side in SIDES:
        b('head',INK,(s*1.55,4.25,-4.26),(.97,1.38,.2))
        b('lit_eyes',EYE,(s*1.55,4.31,-4.44),(.65,1.02,.16))
        b('head',PALE,(s*.64,3.08,-4.24),(1.1,.86,.75))
        ear = r.bone('ear_'+side,'head',(s*1,5.33,-2.12))
        b(ear,COAT,(s*1.2,7.36,-2),(1.28,4.45,1.1),(-7,0,s*7))
        b(ear,ROSE,(s*1.2,7.25,-2.54),(.68,3.45,.22),(-7,0,s*7))
        b(ear,SHADE,(s*1.48,9.46,-1.77),(1.29,.55,1.11),(-7,0,s*7))
        hip = r.bone('back_'+side,'root',(s*1.65,2.5,1.66))
        b(hip,COAT,(s*1.88,1.77,1.74),(1.84,2.95,3.1),(8,0,0))
        b(hip,EDGE,(s*1.88,.56,.75),(1.75,1,3.4))
        arm = r.bone('front_'+side,'root',(s*1,2.2,-1.1))
        b(arm,EDGE,(s*1,1.25,-1.48),(1.1,2.5,1.4))
        r.idle.sway(ear, (7,0,4*s), .2*s)
        r.walk.sway(ear, (19,3*s,4*s), .15)
        r.walk.sway(arm, (-32,0,0))
        r.walk.sway(hip, (30,0,0))
        r.contact(ear,(18,0,8*s),(-59,0,18*s),(17,0,-3*s))
    r.breathe(.037, 3.8)
    r.walk.pos('root',(0,ZERO),(2,(0,.3,0)),(5,(0,2.35,0)),(8,(0,.3,0)),(10,ZERO))
    r.walk.sway('body',(-13,2,0))
    r.contact('root',(0,-.45,0),(0,2.2,0),(0,.2,0),channel='position')
    r.contact('body',(8,0,0),(-22,0,-9),(13,0,3))
    return r


def hooves(r, pair, width, top, z, size, colour, *, rim=TRIM, foot=INK):
    for s, side in SIDES:
        x = s * width
        leg = r.bone(pair+'_'+side,'root',(x,top,z))
        r.box(leg,colour,(x,top*.57,z),(size,top*.92,size*1.03))
        r.box(leg,rim,(x,top*.27,z),(size*1.09,top*.1,size*1.12))
        r.box(leg,foot,(x,top*.1,z-size*.085),(size*1.1,top*.2,size*1.28))


def elephant():
    r = Rig('max_elephant', {SHADE:'35436b',COAT:'667e9f',EDGE:'a9c5e1',PALE:'f4e3ba',
                             TRIM:'b16742',GOLD:'f4ba61',EYE:'54edff',LIGHT:'cafaff',
                             DARK:'323254',ROSE:'99769a'},36,60,28,12,10)
    b = r.box
    r.bone('body','root',(0,17,1))
    b('body',COAT,(0,21,2.4),(23,19,25),faces={'up':EDGE,'down':SHADE})
    b('body',SHADE,(0,26,3.8),(23.55,11.3,15.2))
    b('body',DARK,(0,31.7,3.8),(20,2.1,15.4))
    for z in (-3.8,11.3):
        b('body',GOLD,(0,26.4,z),(23.8,11,1.15))
    b('body',TRIM,(0,20.75,3.6),(24.05,1.2,15.8))
    r.bone('lit_cloth','body',(0,25,4))
    for s, _ in SIDES:
        b('body',TRIM,(s*11.87,26,3.7),(.4,6,6),(45,0,0))
        b('lit_cloth',EYE,(s*12.18,26,3.7),(.42,3.4,3.4),(45,0,0))
    r.bone('tail','body',(0,24,14))
    b('tail',COAT,(0,17,15.8),(1.6,14,1.7),(12,0,0))
    b('tail',DARK,(0,9.5,17.4),(2.5,4,2.8))
    r.bone('head','body',(0,25,-7))
    b('head',COAT,(0,24,-11),(17,17,12))
    b('head',EDGE,(0,31,-12),(13,5.25,8.5))
    b('head',SHADE,(0,29,-17),(6,9,1.4))
    b('head',GOLD,(0,29.3,-17.85),(4.5,4.5,1.1),(0,0,45))
    r.bone('lit_eyes','head',(0,23,-17))
    b('lit_eyes',EYE,(0,29.3,-18.54),(2.7,2.7,.58),(0,0,45))
    for s, side in SIDES:
        ear = r.bone('ear_'+side,'head',(s*7,29,-10))
        b(ear,SHADE,(s*12.3,26,-9),(10.7,16.75,4.1),(0,s*16,-12*s))
        b(ear,ROSE,(s*12.5,26.7,-10.65),(8.2,12.7,1.5),(0,s*16,-12*s))
        b(ear,GOLD,(s*11.3,18.75,-10.9),(1.9,3.7,1.8))
        b('head',INK,(s*5.7,24,-17.23),(4.15,2.3,.8),(0,0,9*s))
        b('lit_eyes',EYE,(s*5.5,24,-17.8),(2.7,1,.6),(0,0,9*s))
        b('head',TRIM,(s*5.45,17.7,-15.6),(4.7,4.45,5.6))
        b('head',PALE,(s*6,16.7,-19.2),(3.1,3.1,7.2),(14,-s*12,0))
        b('head',GLINT,(s*6.9,17.1,-23.25),(2.3,2.35,4.9),(-30,-s*8,0))
        r.idle.sway(ear, (3,9*s,1.5*s), s*.08)
        r.walk.sway(ear, (11,7*s,3*s))
        r.contact(ear,(0,s*20,0),(0,-s*21,s*4),(0,s*14,0))
    r.bone('trunk','head',(0,22,-16.5))
    b('trunk',COAT,(0,17,-17.5),(5.8,12,6.1))
    b('trunk',SHADE,(0,16,-17.7),(6.1,1.1,6.28))
    r.bone('tip','trunk',(0,11.2,-17.6))
    b('tip',EDGE,(0,7.1,-18.5),(4.55,9.7,4.9),(-12,0,0))
    b('tip',SHADE,(0,3.4,-19.2),(4.8,2,5.24),(-12,0,0))
    r.bone('lit_spout','tip',(0,2.6,-19.5))
    b('lit_spout',EYE,(0,2.3,-19.65),(3,.8,3),(-12,0,0))
    hooves(r,'front',7.4,15,-5.7,6.25,COAT,rim=SHADE,foot=EDGE)
    hooves(r,'back',7.4,15,10.5,6.6,COAT,rim=SHADE,foot=EDGE)
    r.breathe(.019,1.4)
    r.idle.sway('tail',(3,5,20))
    r.idle.sway('trunk',(7,0,8))
    r.idle.sway('tip',(11,6,5),.17)
    r.stride(17,.75)
    r.walk.sway('trunk', (12,3,7), .14, bias=(-9,0,0))
    r.walk.sway('tip', (19,3,8))
    r.walk.sway('tail', (2,1,-17))
    r.contact('trunk',(8,0,-12),(-66,0,0),(-57,0,3),start=6)
    r.contact('tip',(-16,0,6),(-16,0,0),(-31,0,0),start=7)
    r.contact('head',(9,0,-1),(-9,0,0),(-12,0,1),start=6)
    r.contact('lit_spout',(.8,.9,.8),(1.4,1.5,1.4),(1.13,1.25,1.13),channel='scale',rest=ONE)
    return r


def serpent():
    r = Rig('great_serpent', {SHADE:'776597',COAT:'b8b2d8',EDGE:'ebe3fa',
                              PALE:'ffefda',DARK:'492047',ROSE:'d95377',EYE:'8af8be'},24.8,55,18,5,8)
    b = r.box
    r.bone('body','root',(0,3,0))
    # Coils leave a central negative space around the neck.
    for i in range(10):
        theta = math.tau*i/10
        x, z = math.sin(theta)*8, math.cos(theta)*7.5
        b('body',SHADE if i%3==0 else COAT,(x,2.7+(i % 2)*.17,z),(5.8,5.4,6),(0,-36*i,0),faces={'up':EDGE})
    r.bone('tail','body',(7,3,0))
    b('tail',COAT,(9,5.6,4),(4.5,4.4,9),(-20,0,0))
    b('tail',EDGE,(9,7,9),(3,3,5),(-15,0,0))
    r.bone('neck','body',(0,4,1))
    b('neck',COAT,(0,9,1.8),(7.7,11,7),(9,0,0),faces={'north':PALE})
    b('neck',SHADE,(0,9,1.8),(7.93,1.5,7.26),(9,0,0))
    r.bone('throat','neck',(0,13,1.3))
    b('throat',EDGE,(0,16.75,-.4),(7,10,7),(-22,0,0),faces={'north':PALE})
    for s, _ in SIDES:
        b('throat',SHADE,(s*3.2,16,-2.8),(1.45,1.8,3),(-22,0,s*29))
    r.bone('head','throat',(0,20,-2.6))
    b('head',EDGE,(0,21,-5.3),(10.35,6.1,8.4))
    b('head',COAT,(0,20.5,-10),(8.8,4,5.8))
    b('head',DARK,(0,18.3,-9.6),(8.7,.82,6.35))
    b('head',SHADE,(0,23.98,-6.8),(3,.55,3),(0,45,0))
    r.bone('lit_eyes','head',(0,22,-9.5))
    r.bone('jaw','head',(0,18.45,-4))
    b('jaw',PALE,(0,16.8,-8.2),(8.9,2.3,9.6))
    b('jaw',ROSE,(0,18.02,-8.65),(7,.5,8.35))
    r.bone('tongue','jaw',(0,18,-11))
    for s, _ in SIDES:
        b('head',INK,(s*4,22.35,-9.5),(2.15,2.1,1.8),(0,0,15*s))
        b('lit_eyes',EYE,(s*4,22.45,-10.46),(1.55,1.45,.4),(0,0,15*s))
        b('head',INK,(s*4,22.45,-10.74),(.37,1.37,.23))
        b('head',SHADE,(s*2.7,21,-13),(1,.6,.4))
        b('head',GLINT,(s*3.65,17.15,-12.91),(1.3,3.55,1.7),(-9,0,-s*8))
        b('tongue',ROSE,(s*.81,17.97,-13.75),(.55,.45,4.25),(0,-14*s,0))
    r.idle.sway('neck',(2,1.5,6))
    r.idle.sway('throat',(-1,-3,-5),.08)
    r.idle.sway('head',(3.5,6,1),.23)
    r.idle.sway('tail',(6,12,5))
    r.idle.sway('tongue',(4,17,0))
    r.walk.sway('neck',(7,2,12))
    r.walk.sway('throat',(-3,6,-14),-.13)
    r.walk.sway('head',(-3,-8,4))
    r.walk.sway('body',(0,5,0))
    r.walk.sway('tail',(5,26,0),-.18)
    r.contact('neck',(21,0,-6),(-39,0,0),(-14,0,5))
    r.contact('throat',(-5,0,0),(9,0,0),(11,0,2))
    r.contact('head',(-29,0,0),(47,0,0),(19,0,-5))
    r.contact('jaw',(42,0,0),(7,0,0),(17,0,0))
    r.contact('tongue',(1,1,1.3),(1,1,.2),(1,1,.68),channel='scale',rest=ONE)
    return r


def deer():
    r = Rig('round_deer', {SHADE:'38545a',COAT:'62867a',EDGE:'a6e5b8',
                           PALE:'e8f4cd',EYE:'70ffc3',LIGHT:'d2ffce',GOLD:'f7d192'},32.8,58,18,12,8)
    b = r.box
    r.bone('body','root',(0,14,0))
    b('body',COAT,(0,15,0),(9,9,16),faces={'down':PALE})
    b('body',PALE,(0,15,-6),(7.7,9.5,5.3))
    b('body',EDGE,(0,18.3,1),(8.2,3.8,13))
    r.bone('tail','body',(0,18,7.2))
    b('tail',PALE,(0,18.4,9.1),(2.9,3.7,5.4),(-26,0,0))
    r.bone('neck','body',(0,17,-6.5))
    b('neck',COAT,(0,20,-7.2),(5,9,5.15),(-20,0,0),faces={'north':PALE})
    b('neck',GOLD,(0,21,-7.8),(5.5,1.3,5.7),(-20,0,0))
    r.bone('lit_heart','neck',(0,18,-10))
    b('lit_heart',EYE,(0,18.8,-10.05),(2.15,2.4,1.45),(0,0,45))
    r.bone('head','neck',(0,23,-8.5))
    b('head',COAT,(0,24,-10),(6.2,5.5,6.6),faces={'down':PALE})
    b('head',PALE,(0,22.7,-13.6),(4.5,3.1,4.35),(10,0,0))
    b('head',SHADE,(0,23.2,-15.86),(2.85,1.16,.78))
    b('head',GOLD,(0,25.6,-13.22),(1.6,1.65,.45),(0,0,45))
    r.bone('lit_eyes','head',(0,24,-13.4))
    for s, side in SIDES:
        for i in range(3):
            b('body',PALE,(s*4.53,16.3+(i%2),i*2.7-.85),(.36,1.02,1.02),(45,0,0))
        b('head',EDGE,(s*4.1,25.2,-9.6),(4.1,1.9,2.05),(0,-15*s,-22*s))
        b('head',INK,(s*2.48,24.3,-13.2),(1.7,1.68,.7),(0,0,s*13))
        b('lit_eyes',EYE,(s*2.48,24.35,-13.65),(1.12,1,.46))
        # Open crescents with separate illuminated tines. The tips flare on the healing beat.
        ant = r.bone('antler_'+side,'head',(s*1.82,26,-9.6))
        b(ant,TRIM,(s*2.7,27.7,-9.45),(1.4,4.6,1.5),(0,0,29*s))
        b(ant,GOLD,(s*5.1,29.8,-9.45),(4.68,1.2,1.36),(0,0,-12*s))
        b(ant,GOLD,(s*7.42,31.8,-9.45),(1.14,4.2,1.28),(0,0,9*s))
        b(ant,GOLD,(s*4.2,31.35,-9.65),(1.1,3.65,1.16),(0,0,-9*s))
        tip = r.bone('lit_tip_'+side,ant,(s*6,33,-9.45))
        b(tip,LIGHT,(s*7.76,33.9,-9.45),(1.28,1.44,1.45))
        b(tip,EYE,(s*3.86,33.46,-9.55),(1.26,1.58,1.31))
        r.contact(ant,(4,0,-s*12),(-16,0,16*s),(3,0,-4*s),start=8)
        r.contact(tip,(.83,.77,.83),(1.3,1.6,1.3),(1.12,1.14,1.12),channel='scale',rest=ONE)
    hooves(r,'front',2.75,13.3,-5,2.06,PALE,rim=GOLD)
    hooves(r,'back',2.75,13.3,5.5,2.35,COAT,rim=GOLD)
    r.breathe(.024,3.2)
    r.idle.sway('tail',(-8,8,3),.15)
    r.idle.sway('neck',(2.75,3,1.6))
    r.idle.sway('lit_heart',(.095,.12,.1),.2,'scale',ONE)
    r.stride(26,.7)
    r.walk.sway('neck',(3,3,1))
    r.walk.sway('tail',(16,6,0))
    r.contact('neck',(18,0,0),(-11,0,0),(3,0,0),start=7)
    r.contact('head',(19,0,0),(-12,0,0),(6,0,0),start=8)
    r.contact('lit_heart',(.7,.7,.7),(1.8,1.8,1.8),(1.19,1.19,1.19),channel='scale',rest=ONE)
    return r


def ox():
    r = Rig('piercing_ox', {INK:'16162a',SHADE:'372a4b',COAT:'654d7c',EDGE:'a87c9b',
                            TRIM:'b46b40',GOLD:'f0b057',EYE:'da8aff',LIGHT:'f8d7ff'},24.8,44,12,14,9)
    b = r.box
    r.bone('body','root',(0,13,0))
    b('body',COAT,(0,14,1.5),(15,12,20),faces={'down':SHADE})
    b('body',SHADE,(0,16.2,-5),(17.3,14.4,11.4))
    b('body',COAT,(0,22,-4),(13.5,4.8,9.4),(-9,0,0))
    b('body',TRIM,(0,16.8,-8),(18,13.6,2.6))
    b('body',GOLD,(0,16.8,-8.8),(18.14,13.78,.7))
    r.bone('tail','body',(0,17.4,11.5))
    b('tail',COAT,(0,13.1,12.8),(1.55,9,1.62),(13,0,0))
    b('tail',INK,(0,7.75,14.25),(2.42,4.5,2.52),(13,0,0))
    r.bone('head','body',(0,17,-9.5))
    b('head',SHADE,(0,15.8,-12.1),(11,11.3,8.35))
    b('head',COAT,(0,19,-14.4),(11.3,4.1,5.12))
    b('head',EDGE,(0,12.3,-16),(9.5,5.7,5.6))
    b('head',INK,(0,12.4,-18.5),(8.85,3.5,1.5))
    b('head',GOLD,(0,10.8,-19.5),(2.5,1.28,1.18))
    b('head',GOLD,(0,19,-17.07),(2.4,2.4,.51),(0,0,45))
    r.bone('lit_eyes','head',(0,17,-16))
    for s, _ in SIDES:
        b('head',INK,(s*3.77,16.95,-16.31),(3.8,2.8,1.2),(0,0,-20*s))
        b('lit_eyes',EYE,(s*3.67,16.75,-17.14),(2.84,.91,.65),(0,0,-20*s))
        b('head',EDGE,(s*2.7,12.64,-19.31),(1.95,.75,.32))
        b('head',COAT,(s*6.53,16.5,-11),(4.4,2.65,2.72),(0,-s*31,12*s))
        # Broad bases, swept tips and a luminous charge line.
        b('head',TRIM,(s*6.5,20,-12.7),(4.4,4.5,4.7),(0,0,-17*s))
        b('head',GOLD,(s*9.15,21.3,-14.3),(5.25,3,4),(0,30*s,-21*s))
        b('head',PALE,(s*11.16,22.85,-17),(2.63,2.35,6.7),(-25,-14*s,0))
        b('lit_eyes',LIGHT,(s*11.99,24.46,-20.3),(1.66,1.65,2.65),(-25,-14*s,0))
    hooves(r,'front',5.96,12,-5.7,4.35,SHADE,rim=GOLD)
    hooves(r,'back',5.05,11,7.8,4,COAT,rim=TRIM)
    r.breathe(.03,3)
    r.idle.sway('tail',(4,1,16),.2)
    r.stride(31,1.2)
    r.walk.sway('tail',(15,2,7),.12,bias=(38,0,0))
    r.contact('head',(31,0,4),(18,0,0),(9,0,-2), start=10)
    r.contact('body',(8,0,0),(-3,0,0),(2,0,0),start=9)
    r.contact('body',(0,-1.3,1.5),(0,.3,-1),(0,.1,0),channel='position',start=10)
    r.attack.rot('front_l',(0,ZERO),(3,(-28,0,0)),(6,(18,0,0)),(9,(-23,0,0)),(12,(13,0,0)),(14,ZERO))
    r.attack.rot('tail',(0,ZERO),(9,(51,0,6)),(15,(70,0,-6)),(26,ZERO))
    return r


def sentinel():
    # An original shrine automaton: slate lacquer, split pennants, a suspended orrery.
    r = Rig('mahoraga', {INK:'151b2e',SHADE:'2a3756',COAT:'3f5880',EDGE:'6699aa',
                         PALE:'d4dbd9',TRIM:'ad6036',GOLD:'f4bb54',EYE:'6cfff8',LIGHT:'fff285',
                         DARK:'513257',ROSE:'bb5247'},53.6,58,22,9,10)
    b = r.box
    r.bone('body','root',(0,17,.4))
    b('body',INK,(0,21,0),(12,11,7))
    b('body',SHADE,(0,28,0),(15,11.3,9))
    b('body',COAT,(0,30,-1),(17,5.9,8.48))
    b('body',TRIM,(0,20,0),(13,3,7.8))
    b('body',GOLD,(0,20,-4),(4.1,4.1,1.1),(0,0,45))
    b('body',PALE,(0,33.8,-.25),(14,3,9.2))
    b('body',GOLD,(0,28.5,-5.58),(6,6,.86),(0,0,45))
    b('body',INK,(0,28.5,-6.2),(4.6,4.6,.68),(0,0,45))
    r.bone('lit_core','body',(0,28.5,-6.67))
    b('lit_core',EYE,(0,28.5,-6.67),(2.6,2.6,.55),(0,0,45))
    r.bone('head','body',(0,34.4,0))
    b('head',SHADE,(0,37.7,-.6),(8.4,7.9,7.45))
    b('head',INK,(0,37.7,-3.94),(7.7,5.31,2.4))
    b('head',PALE,(0,40.5,-1.05),(9.5,2.6,8.7))
    b('head',GOLD,(0,39.4,-5.3),(2.76,2.76,.94),(0,0,45))
    b('head',TRIM,(0,35.6,-5.25),(3.8,1.65,.67))
    r.bone('lit_eyes','head',(0,37.7,-5.4))
    b('lit_eyes',EYE,(0,37.65,-5.35),(6.93,1.1,.56))
    b('lit_eyes',GLINT,(0,37.75,-5.73),(1.6,1.81,.42),(0,0,45))
    for s, side in SIDES:
        b('head',PALE,(4.1*s,37.25,-3.64),(1.65,5.65,2.46),(0,0,12*s))
        b('body',GOLD,(s*5.7,30.5,-5.3),(5.73,1.08,.64),(0,0,-s*28))
        b('body',COAT,(s*4,24,-3.89),(3.1,5,1.7),(0,0,s*21))
        robe = r.bone('robe_'+side,'body',(s*4,19,1.1))
        b(robe,DARK,(s*5,13,2),(4.75,13.8,6.25),(9,0,-7*s))
        b(robe,ROSE,(s*5.78,7.05,3),(4.88,1.7,6.4),(9,0,-7*s))
        leg = r.bone('leg_'+side,'root',(s*3.9,17.2,0))
        b(leg,SHADE,(s*4.4,12.95,0),(5.25,8.8,6.5),(0,0,-s*6))
        shin = r.bone('shin_'+side,leg,(s*4.85,9.5,0))
        b(shin,COAT,(s*4.85,6.2,0),(4.35,8.2,5))
        b(shin,GOLD,(s*4.85,8.8,-2.16),(4.8,2.3,2.17))
        b(shin,INK,(s*4.85,1.85,-1.45),(5.15,3.7,8.35))
        b(shin,TRIM,(s*4.85,1.92,-5.71),(5.26,1.65,.74))
        arm = r.bone('arm_'+side,'body',(s*8.15,31,0))
        b(arm,SHADE,(s*9.7,26.8,0),(5.85,10.6,6.6),(0,0,-s*8))
        b(arm,TRIM,(s*10.4,31,0),(6,5.7,9.2),(0,0,-s*16))
        b(arm,PALE,(s*10.8,32.28,0),(6.5,4.4,9.8),(0,0,-s*16))
        b(arm,GOLD,(s*11.11,30,-4.77),(5.9,1.5,1.19),(0,0,-s*16))
        gauntlet = r.bone('forearm_'+side,arm,(s*10.55,22,0))
        b(gauntlet,COAT,(s*10.7,19,-1.3),(5.85,8.46,7.13),(-15,0,0))
        b(gauntlet,TRIM,(s*10.7,21,-.75),(6.67,2.8,7.66),(-15,0,0))
        b(gauntlet,GOLD,(s*10.7,16,-2.1),(6.3,1.83,7.43),(-15,0,0))
        b(gauntlet,INK,(s*10.7,13.42,-3.1),(5.1,4.66,5.98),(-15,0,0))
        b(gauntlet,PALE,(s*9,13.8,-5.65),(2.82,3.34,2.1),(-19,0,0))
        r.idle.sway(arm,(2*s,1,2.3*s),.16)
        r.idle.sway(gauntlet,(3.4,0,1.8*s),-.07)
        r.idle.sway(robe,(3,1.5*s,s*1.6),.2*s)
        r.walk.sway(leg,(24*s,0,0))
        r.walk.sway(shin,(-12*s,0,0),.21,bias=(12,0,0))
        r.walk.sway(arm,(-19*s,0,s*3))
        r.walk.sway(gauntlet,(6*s,0,1),-.2)
        r.walk.sway(robe,(11*s,2*s,4*s),-.14,bias=(17,0,0))
    # Eight lamps progress around a stationary rim; the central seal is the high bit.
    cy, cz, radius = 52.3, 0, 7.65
    anchor = (0,cy,cz)
    r.bone('dial','root',anchor)
    r.bone('wheel','dial',anchor)
    r.bone('lit_pointer','wheel',anchor)
    r.bone('lit_cycle','dial',anchor)
    r.bone('lit_flash','dial',anchor)
    for i in range(16):
        degrees = i * 22.5
        a = math.radians(degrees)
        x, y = math.sin(a), math.cos(a)
        b('dial',GOLD if i % 2 else TRIM,(x*radius,cy+y*radius,cz),
          (3.17,1.15,1.55 if i % 2 else 1.41),(0,0,degrees))
        if i % 2:
            continue
        b('wheel',TRIM,(x*4.17,cy+y*4.17,cz),(.68,6.19,.76),(0,0,degrees))
        b('dial',INK,(x*radius,cy+y*radius,cz),(2.32,2.25,1.87),(0,0,degrees+45))
        lamp = r.bone('lit_rune_'+str(i//2),'dial',anchor)
        b(lamp,LIGHT,(x*radius,cy+y*radius,cz),(1.57,1.54,2.11),(0,0,degrees+45))
    b('dial',GOLD,anchor,(3.35,3.35,2.6),(0,0,45))
    b('dial',SHADE,anchor,(2.75,2.75,2.83),(0,0,45))
    b('lit_cycle',EYE,anchor,(2.16,2.16,3.08),(0,0,45))
    b('lit_pointer',LIGHT,(0,cy+4.08,cz),(1.04,4.54,1.28))
    b('lit_pointer',EYE,(0,cy+5.73,cz),(1.6,1.6,1.36),(0,0,45))
    b('lit_flash',GLINT,anchor,(1.18,1.18,1.18),(0,0,45))
    r.breathe(.015,2.3)
    r.idle.sway('lit_core',(.08,.08,.08),.2,'scale',ONE)
    r.idle.sway('dial',(0,.66,0),.1,'position')
    r.walk.sway('dial',(0,.55,0),-.2,'position')
    r.walk.sway('body',(2.5,6.3,1.6))
    r.walk.sway('head',(-2,-4,-1.2),.04)
    r.walk.pos('body',(0,ZERO),(5.5,(0,.47,0)),(11,ZERO),(16.5,(0,.47,0)),(22,ZERO))
    r.contact('arm_r',(33,-15,-45),(-91,20,-6),(-70,24,-9),start=6)
    r.contact('forearm_r',(-46,0,15),(12,0,-2),(-14,0,2),start=5)
    r.contact('arm_l',(-52,12,16),(15,0,24),(-12,0,25),start=5)
    r.contact('forearm_l',(-36,8,0),(-35,0,0),(-9,0,0))
    r.contact('body',(-8,-31,-4),(12,32,8),(4,16,5),start=6)
    r.contact('head',(8,18,4),(-4,-24,-4),(2,-9,0),start=6)
    r.contact('leg_l',(-14,0,0),(-7,0,0),(-6,0,0))
    r.turn.scale('lit_flash',(0,ONE),(2,(2,2,2.94)),(4,(3.7,3.7,3.7)),(7,ONE),(8,ONE))
    r.turn.scale('dial',(0,ONE),(2,(.92,.92,.92)),(6,(1.09,1.09,1.09)),(8,ONE))
    return r


if __name__ == '__main__':
    for create in (toad, rabbit, elephant, serpent, deer, ox, sentinel):
        create().save()
    (OUT / 'textures/gui/ability/ten_shadows.png').write_bytes(crest())

