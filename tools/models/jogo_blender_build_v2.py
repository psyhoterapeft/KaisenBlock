"""Original Jogo V2 character. Run Blender in background with -- --preview or --deliver.
All image content is generated here. The .blend and GLB use only original geometry and paint.
Y- is forward, Z up, 1 Blender unit = 1 Minecraft block at the reference display scale.
"""
import bpy
import json
import math
import os
import sys
from pathlib import Path
from mathutils import Vector
import numpy as np

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / "art" / "jogo-blender-v2"
TEXTURES = OUT / "textures"
OUT.mkdir(exist_ok=True)
TEXTURES.mkdir(exist_ok=True)
ARGS = sys.argv[sys.argv.index("--") + 1:] if "--" in sys.argv else []
PREVIEW = "--preview" in ARGS
TAU = math.tau
bpy.ops.wm.read_factory_settings(use_empty=True)
SCENE = bpy.context.scene
SCENE.name = "JOGO V2 | Character Stage"
SCENE.unit_settings.system = "METRIC"
SCENE.render.fps = 30
SCENE.frame_start, SCENE.frame_end = 1, 84
SCENE.render.image_settings.file_format = "PNG"
SCENE.render.image_settings.color_mode = "RGBA"
try:
    SCENE.render.engine = "BLENDER_EEVEE"
except TypeError:
    SCENE.render.engine = "BLENDER_EEVEE_NEXT"
SCENE.eevee.taa_render_samples = 32 if PREVIEW else 64
SCENE.view_settings.view_transform = "AgX"
SCENE.view_settings.look = "AgX - Medium High Contrast"
SCENE.view_settings.exposure = 0.18
SCENE.render.film_transparent = False
bpy.context.preferences.filepaths.save_version = 0

def collection(name):
    c = bpy.data.collections.new(name)
    SCENE.collection.children.link(c)
    return c

BODY = collection("01 · Body and costume")
FACE = collection("02 · Face and volcanic anatomy")
RIG = collection("03 · Deform rig")
STAGE = collection("10 · Studio (not exported)")
POSEFX = collection("11 · Ember FX for action render (not exported)")
SCALE = collection("12 · 1.80-block scale figure")

def register(obj, coll):
    for old in list(obj.users_collection):
        old.objects.unlink(obj)
    coll.objects.link(obj)
    return obj

def clamp(x, lo=0.0, hi=1.0):
    return min(hi, max(lo, x))

def lerp(a, b, f):
    return a + (b-a)*f

def fract(x):
    return x - np.floor(x)

def periodic(u, v, freq, seed=0):
    # Filterable, original procedural paint, no sampled imagery.
    return (np.sin(freq*TAU*u + 1.3*np.sin(TAU*v*(freq*.47)+seed))
            + .62*np.sin(TAU*(u*(freq*.39) + v*(freq*.73))+seed*1.83))/1.62

def paint(name, kind, size):
    x = (np.arange(size, dtype=np.float32) + .5)/size
    u, v = np.meshgrid(x, x)
    grain = fract(np.sin(u*1981.33 + v*6568.636)*45758.545) - .5
    broad = periodic(u,v,6.0,2.1)
    fine = periodic(u,v,29.3,1.3)
    if kind == "cape":
        fold = np.sin(TAU*(u*12+v*.16))*.025 + np.sin(TAU*(u*22 - v*.27))*.013
        shade = 0.87 + .11*v + .021*broad + .006*grain + fold
        base = np.stack((.80*shade,.679*shade,.252*shade),axis=-1)
        # Obsidian spots painted into the textile (wrapped angle, never floating decals).
        spots = [
            (.050,.40,.044,.086,-.33),(.115,.72,.034,.064,.23),(.173,.20,.053,.105,.15),
            (.236,.54,.040,.082,.39),(.294,.86,.036,.057,-.19),(.350,.32,.052,.095,-.21),
            (.415,.64,.047,.073,.18),(.488,.20,.048,.095,.35),(.537,.48,.054,.084,-.15),
            (.607,.77,.038,.080,.15),(.656,.25,.049,.097,-.26),(.714,.54,.057,.091,.18),
            (.781,.83,.041,.067,.25),(.828,.35,.052,.089,-.11),(.902,.63,.050,.096,-.47),
            (.948,.18,.044,.080,.21)
        ]
        for n,(cx,cy,rx,ry,angle) in enumerate(spots):
            dx = (u-cx+.5)%1-.5
            dy = v-cy
            sx = (dx*math.cos(angle)-dy*math.sin(angle))/rx
            sy = (dx*math.sin(angle)+dy*math.cos(angle))/ry
            shape = np.sqrt(sx*sx + sy*sy) + .085*np.sin(4*np.arctan2(sy,sx)+n*.73) + .035*fine
            w = np.clip((1.05-shape)*13,0,1)[...,None]
            spotshade = (.14+.022*broad+.006*grain)[...,None]
            spot_base = spotshade*np.array([.78,.74,.58],dtype=np.float32)
            base = base*(1-w) + spot_base*w
        # A darker folded lower edge and faint golden embroidered inner stitch.
        hem = np.clip((.063-v)*25,0,1)[...,None]
        base = base*(1-.44*hem)
        stitch = (np.exp(-((v-.063)/.0038)**2) * (.58+.42*(np.cos(u*TAU*104)>0)))[...,None]
        base = base*(1-.26*stitch)+ np.array([.77,.61,.29])*.26*stitch
    elif kind == "stone":
        # Layered iron-brown basalt with broken volcanic veins.
        phase = 13*v + 1.05*np.sin(TAU*(u*3.1+v*.7)) + .2*broad
        strata = np.sin(TAU*phase)*.018
        luma = .91 + .23*broad + .085*fine + .075*grain + strata
        base = np.stack((.261*luma,.185*luma,.159*luma),axis=-1)
        veins = np.exp(-((fract(7*u + .63*np.sin(v*TAU*3.8)+.20*broad)-.48)*21)**2)
        veins *= np.clip((broad+.39)*.55,0,.4)
        base += veins[...,None]*np.array([.13,.052,.031])
    elif kind == "skin" or kind == "head":
        mottling = (.98 + .035*broad + .019*fine + .008*grain)
        base = np.stack((.475*mottling,.620*mottling,.660*mottling),axis=-1)
        if kind == "head":
            a = u*TAU
            transition = (10.4 + 1.18*np.cos(3*a+.25) + .85*np.sin(7*a+.9))/24.0
            transition += (.005*broad + .004*fine)
            soot = np.clip((v-transition)/.051 + .5,0,1)
            soot = (soot*soot*(3-2*soot))[...,None]
            luma = .91+.19*broad+.069*fine+.048*grain
            basalt = np.stack((.261*luma,.185*luma,.159*luma),axis=-1)
            base = base*(1-soot)+basalt*soot
            # Recessed fracture lines in the painted rock; no detached splinters in profile.
            for j in range(13):
                uv0=.041+j/13 + .009*math.sin(j*5.7)
                fall=.575 + .043*math.sin(j*2.7)
                top=.686 + .019*math.sin(j*4.01)
                t=np.clip((v-fall)/(top-fall),0,1)
                route=uv0+.010*np.sin(10*t+j*.21)+.004*np.sin(22*t+j)
                width=.0032*(.64+.42*np.sin(math.pi*t))
                d=np.abs((u-route+.5)%1-.5)
                line_mask=np.clip((width-d)*1100,0,1)*np.maximum(0,np.sin(math.pi*t))**.66
                base *= (1-.61*line_mask[...,None])
                if j%4==0:
                    core=np.clip((width*.29-d)*1400,0,1)*np.exp(-((t-.57)/.118)**2)
                    base += core[...,None]*np.array([.48,.065,.016])
    elif kind == "eye":
        xx=(u-.5)*.488; zz=2.408+.111*v
        px=(xx-.011)/.055; pz=(zz-2.461)/.039
        r=np.sqrt(px*px+pz*pz)
        shade=.905+.094*v+.012*broad
        base=np.stack((.92*shade,.917*shade,.857*shade),axis=-1)
        ring=np.clip((1.07-r)*165,0,1)[...,None]
        base=base*(1-ring)+np.array([.13,.089,.059])*ring
        inner=np.clip((.91-r)*165,0,1)[...,None]
        theta=np.arctan2(pz,px)
        striae=.73+.18*np.sin(theta*52+r*8)+.08*np.sin(theta*31-r*4)
        iris=np.stack((.630*striae,.320*striae,.108*striae),axis=-1)
        base=base*(1-inner)+iris*inner
        pup=np.clip((1-np.sqrt(((xx-.013)/.017)**2+((zz-2.461)/.033)**2))*55,0,1)[...,None]
        base=base*(1-pup)+np.array([.082,.071,.065])*pup
        glint=np.clip((1-np.sqrt(((xx-.001)/.013)**2+((zz-2.478)/.008)**2))*47,0,1)[...,None]
        base=base*(1-glint)+np.array([.97,.966,.896])*glint
    elif kind == "mouth":
        xx=(u-.5)*.362; zz=2.231+.089*v
        bend=(.009+.008*(xx/.165)**2)+.012*xx
        tooth_limit=1-(np.abs(xx)/.167)**8
        upper=(np.clip((zz-2.258-bend)*550,0,1)*np.clip((2.289+bend-zz)*540,0,1)*np.clip(tooth_limit,0,1))
        lower=(np.clip((zz-2.241-bend)*600,0,1)*np.clip((2.248+bend-zz)*610,0,1)*np.clip(tooth_limit,0,1))
        gaps=np.exp(-((fract((xx+.181+.0009*np.sin(v*TAU))/.040)-.16)*24)**2)
        d=np.clip((upper+lower)*(1-gaps*.49),0,1)
        dark=np.stack((.109+.015*broad,.067+.009*broad,.075+.011*broad),axis=-1)
        base=dark*(1-d[...,None])+np.array([.904,.855,.758])*d[...,None]
    elif kind == "linen":
        weave = np.sin(TAU*u*151)*np.sin(TAU*v*133) * .028
        tint = .91 + .074*broad + .016*fine + weave + .024*grain
        base = np.stack((.904*tint,.850*tint,.722*tint),axis=-1)
    elif kind == "pants":
        folds = np.sin(TAU*(u*8+v*.13))*.10 + np.sin(TAU*(u*17-v*.27))*.033
        tint = .91 + .074*broad + .019*fine + .022*grain + folds
        base = np.stack((.207*tint,.218*tint,.263*tint),axis=-1)
    elif kind == "leather":
        tint = .91 + .086*broad + .028*fine + .040*grain
        base = np.stack((.264*tint,.173*tint,.152*tint),axis=-1)
    else:
        streams = np.clip(.45 + .40*broad + .14*fine,0,1)
        veins = np.exp(-((fract(4.0*v + 1.3*np.sin(TAU*(u+v*.71)) + .28*broad)-.5)*13)**2)
        hot = np.clip(streams*.70 + veins*.65 + grain*.045,0,1)
        base = np.stack((.91 + .09*hot,.09 + .65*hot,.020+.14*hot*hot),axis=-1)
    pixels = np.concatenate((np.clip(base,0,1),np.ones(u.shape+(1,),dtype=np.float32)),axis=-1)
    if not np.isfinite(pixels).all():
        raise ValueError(f"{name} produced non-finite paint")
    im = bpy.data.images.new(name, size, size, alpha=True)
    im.pixels.foreach_set(np.asarray(pixels, dtype=np.float32).reshape(-1))
    im.filepath_raw = str(TEXTURES/(name+".png"))
    im.file_format = "PNG"
    im.save()
    im.pack()
    im.filepath = "//textures/"+name+".png"
    return im

def material(name, color, rough=.78, texture=None, emit=0.0, metal=0.0):
    m = bpy.data.materials.new(name)
    m.diffuse_color = (*color,1)
    m.use_nodes = True
    p = m.node_tree.nodes.get("Principled BSDF")
    p.inputs["Base Color"].default_value = (*color,1)
    p.inputs["Roughness"].default_value = rough
    p.inputs["Metallic"].default_value = metal
    if texture:
        tex = m.node_tree.nodes.new("ShaderNodeTexImage")
        tex.image = texture
        tex.interpolation = 'Linear'
        m.node_tree.links.new(tex.outputs["Color"],p.inputs["Base Color"])
        if emit:
            m.node_tree.links.new(tex.outputs["Color"],p.inputs["Emission Color"])
    if emit:
        p.inputs["Emission Color"].default_value = (*color,1)
        p.inputs["Emission Strength"].default_value = emit
    return m

SKIN = material("01 • Powder-blue ash skin", (.40,.57,.64), .74, paint("Ash_Skin","skin",512))
SKIN_SHADE = material("01a • Temple and lid shadow", (.097,.172,.208))
SKIN_LIGHT = material("01b • Angled skin planes", (.29,.415,.470))
HEAD_SKIN = material("01c • Ash washed into basalt", (.31,.35,.37), .76, paint("Ash_To_Basalt","head",1024))
ROCK = material("02 • Layered volcanic rock", (.24,.14,.12), .90, paint("Basalt","stone",512))
ROCK_LITE = material("02a • Fresh basalt cut", (.20,.12,.103), .86)
ROCK_DARK = material("02b • Cooled rock", (.038,.026,.025), .9)
LAVA = material("03 • Molten crater", (1.0,.22,.034), .56, paint("Molten_Crater","lava",512), .57)
EMBER = material("03a • Narrow hot seams", (1.0,.16,.024), .49, emit=1.8)
LINEN = material("04 • Woven ivory scarf", (.80,.74,.60), .88, paint("Ivory_Weave","linen",512))
LINEN_SHADE = material("04a • Warm cloth occlusion", (.38,.306,.210), .95)
CAPE = material("05 • Gold-olive spotted mantle", (.65,.51,.18), .89, paint("Spotted_Mantle","cape",1024))
TRIM = material("05a • Mantle face binding", (.188,.129,.054), .95)
GOLD = material("05b • Worn thread", (.40,.274,.087), .83)
PANTS = material("06 • Ink pleated trousers", (.15,.145,.18), .92, paint("Ink_Trousers","pants",512))
PANTS_SHADE = material("06a • Trousers deep pleat", (.025,.025,.038), .94)
LEATHER = material("07 • Brown leather", (.20,.112,.094), .86, paint("Warm_Leather","leather",512))
WINE = material("07a • Oxblood boot wraps", (.103,.031,.042), .92)
SOLE = material("07b • Light leather welt", (.367,.205,.135), .88)
EYE_PAINT = material("08 • One cyclops eye on a continuous surface", (.87,.865,.75), .54, paint("Cyclops_Eye","eye",512))
DARK = material("08c • Soft near-black contour", (.024,.022,.028), .76)
MOUTH_PAINT = material("08e • Painted occlusion and enamel", (.60,.29,.26), .81, paint("Clenched_Mouth","mouth",512))
MOUTH = material("08f • Lip and jaw shade", (.077,.080,.092), .86)

def weights(obj, groups):
    if not groups:
        return
    if isinstance(groups, str):
        obj.vertex_groups.new(name=groups).add(list(range(len(obj.data.vertices))),1.0,"REPLACE")
    else:
        vg = {}
        for i, group in enumerate(groups):
            for name, value in group.items():
                if value < .00001:
                    continue
                if name not in vg:
                    vg[name] = obj.vertex_groups.new(name=name)
                vg[name].add([i],value,"REPLACE")

def mesh(name, verts, faces, mats, coll=BODY, group=None, uv=None, materials=None, smoothing=True):
    data = bpy.data.meshes.new(name)
    data.from_pydata(verts, [], faces)
    data.update()
    obj = bpy.data.objects.new(name, data)
    coll.objects.link(obj)
    if not isinstance(mats,list):
        mats = [mats]
    for m in mats:
        data.materials.append(m)
    dest = data.uv_layers.new(name="UV")
    for j,p in enumerate(data.polygons):
        p.use_smooth = (smoothing[j] if isinstance(smoothing,list) else smoothing)
        p.material_index = materials[j] if materials else 0
        if uv:
            for k, loop in enumerate(p.loop_indices):
                dest.data[loop].uv=uv[j][k]
        else:
            for loop in p.loop_indices:
                a=data.vertices[data.loops[loop].vertex_index].co
                dest.data[loop].uv=(a.x%1.0, a.z%1.0)
    weights(obj,group)
    return obj

def loft(name, rows, mat, n=48, group=None, coll=BODY, shape=None, selector=None, smooth=True, caps=True):
    # rows=(z, x-radius, depth radius, x, y), travelled bottom to top unless cavity folds back.
    verts, faces, coords, mats, sm = [],[],[],[],[]
    for k,(z,rx,ry,x,y) in enumerate(rows):
        for i in range(n):
            angle=TAU*i/n
            q=(x+math.sin(angle)*rx,y-math.cos(angle)*ry,z)
            verts.append(shape(k,angle,q) if shape else q)
    m=len(rows)
    def face(f, u, ix, aid, default=True):
        faces.append(f); coords.append(u)
        mi,si=selector(ix,aid) if selector else (0,smooth)
        mats.append(mi); sm.append(si and default)
    for k in range(m-1):
        for i in range(n):
            a=k*n+i; b=k*n+(i+1)%n
            face((a,b,b+n,a+n),[(i/n,k/(m-1)),((i+1)/n,k/(m-1)),((i+1)/n,(k+1)/(m-1)),(i/n,(k+1)/(m-1))],k,i)
    if caps:
        for k, invert in [(0,True),(m-1,False)]:
            indices = list(range(n))[::-1] if invert else list(range(n))
            face([k*n+i for i in indices],[(.5+.48*math.sin(TAU*i/n),.5+.48*math.cos(TAU*i/n)) for i in indices],max(0,k-1),0,False)
    if isinstance(group,list):
        group = [g for g in group for _ in range(n)]
    return mesh(name,verts,faces,mat,coll,group,coords,mats,sm)

def tube(name, rings, mat, n=12, group=None, coll=BODY, shade=None, caps=True):
    # rings = (center, horizontal thickness, perpendicular thickness).
    verts, faces, uv, inds = [],[],[],[]
    points=[Vector(c) for c,_,_ in rings]
    for k,(_,rx,ry) in enumerate(rings):
        closed=not caps and (points[0]-points[-1]).length_squared<1e-10
        t=((points[1]-points[-2]) if closed and k in (0,len(points)-1)
           else (points[min(k+1,len(points)-1)]-points[max(0,k-1)])).normalized()
        a=t.cross(Vector((0,1,0)))
        if a.length<.05: a=t.cross(Vector((1,0,0)))
        a.normalize()
        b=t.cross(a).normalized()
        for i in range(n):
            q=TAU*i/n
            verts.append(points[k]+a*(math.cos(q)*rx)+b*(math.sin(q)*ry))
    for k in range(len(rings)-1):
        for i in range(n):
            a=k*n+i; b=k*n+(i+1)%n
            faces.append((a,b,b+n,a+n))
            uv.append(((i/n,k/(len(rings)-1)),((i+1)/n,k/(len(rings)-1)),((i+1)/n,(k+1)/(len(rings)-1)),(i/n,(k+1)/(len(rings)-1))))
            inds.append(shade(k,i) if shade else 0)
    if caps:
        for k in (0,len(rings)-1):
            order=list(range(n))[::-1] if k==0 else list(range(n))
            faces.append([k*n+i for i in order])
            uv.append([(.5+.47*math.cos(TAU*i/n),.5+.47*math.sin(TAU*i/n)) for i in order]); inds.append(0)
    if isinstance(group,list):
        group = [g for g in group for _ in range(n)]
    return mesh(name,verts,faces,mat,coll,group,uv,inds)

def line(name, pts, radius, mat, group=None, coll=BODY, n=8):
    # Soft tool-made curves with tapered ends, exported as native editable mesh.
    if isinstance(radius,list):
        sizes=radius
    else:
        sizes=[radius]*len(pts)
    return tube(name,[(p,r,r) for p,r in zip(pts,sizes)],mat,n,group,coll)


# MODEL • Anatomical proportions and garment folds. Front -Y, feet on the floor.
head_rows=[
 (2.095,.071,.085,0,-.013),(2.123,.164,.139,0,-.030),(2.164,.238,.172,0,-.051),
 (2.216,.284,.213,0,-.037),(2.273,.322,.232,-.006,-.030),(2.330,.348,.240,-.006,-.020),
 (2.402,.351,.246,0,-.012),(2.478,.344,.237,0,-.007),(2.543,.336,.228,.002,.001),
 (2.603,.324,.223,.007,.006),(2.664,.315,.225,.011,.009),(2.719,.303,.227,.015,.013),
 (2.775,.282,.223,.016,.018),(2.825,.272,.211,.018,.023),(2.892,.272,.208,.016,.024),
 (2.951,.289,.218,.017,.024),(2.994,.317,.231,.017,.024),(3.026,.304,.220,.017,.024),
 (3.037,.275,.190,.017,.024),(3.024,.242,.160,.017,.024),(2.982,.211,.138,.016,.025),
 (2.909,.192,.125,.014,.025),(2.839,.172,.115,.013,.024),(2.807,.143,.090,.010,.025),
 (2.804,.053,.035,.010,.025)
]

def volcanic_head(row, angle, q):
    x,y,z=q
    if row < 12:
        return x, y, z
    ridge = math.sin(7*angle+.3)*.51 + math.cos(11*angle+1.6)*.23 + math.sin(3*angle-1.1)*.26
    fringe = (1-abs(row-17)/10)*.9
    scale = 1+ridge*.11*fringe
    if 15 <= row <= 20:
        z += (.038*math.sin(3*angle+.61)+.024*math.sin(7*angle-1)+.010*math.sin(13*angle))*fringe
    elif 10 < row < 15:
        z += .012*ridge
    return .017+(x-.017)*scale, .024+(y-.024)*scale, z

def rock_skin(row, seg):
    if row>=22: return 4,True
    if row>=19: return (3 if seg%9!=0 else 1),True
    return 0,True

loft("Head • continuous ash-to-basalt crater",head_rows,[HEAD_SKIN,ROCK,ROCK_LITE,ROCK_DARK,LAVA],
     64,"head",FACE,volcanic_head,rock_skin)
loft("Neck • recessed ash",[(1.935,.122,.099,0,0),(2.01,.176,.129,0,0),(2.138,.147,.115,0,-.010)],
     SKIN,32,"head",FACE)

def face_depth(x,z,offset=.0):
    for k in range(1,12):
        if z <= head_rows[k][0]:
            r0,r1=head_rows[k-1],head_rows[k]
            break
    else:
        for k in range(12,17):
            if z<=head_rows[k][0]:
                r0,r1=head_rows[k-1],head_rows[k]
                break
        else: r0,r1=head_rows[15],head_rows[16]
    ratio=clamp((z-r0[0])/(r1[0]-r0[0]))
    _,rx,ry,cx,cy=[lerp(a,b,ratio) for a,b in zip(r0,r1)]
    cos=math.sqrt(max(.0,1-((x-cx)/rx)**2))
    return cy-ry*cos-offset

def face_strip(name, shape, mat, offset=.013, relief=.005, bone="head", texture_bounds=None):
    # Layered low-relief patches follow the custom head surface instead of floating.
    if name.startswith("Mouth"):
        shape=[(.93*x, 2.273+.90*(z-2.273)-.021*(max(0,x)/.2)**2) for x,z in shape]
    if sum(a[0]*b[1]-b[0]*a[1] for a,b in zip(shape,shape[1:]+shape[:1]))<0:
        shape=shape[::-1]
    cx=sum(x for x,z in shape)/len(shape); cz=sum(z for x,z in shape)/len(shape)
    verts=[(x,face_depth(x,z,offset),z) for x,z in shape]
    verts += [(lerp(cx,x,.56),face_depth(lerp(cx,x,.56),lerp(cz,z,.56),offset+relief*.75),lerp(cz,z,.56)) for x,z in shape]
    verts += [(cx,face_depth(cx,cz,offset+relief),cz)]
    n=len(shape)
    fs=[]
    for i in range(n):
        j=(i+1)%n
        fs.extend([(i,j,j+n,i+n),(i+n,j+n,2*n)])
    if texture_bounds:
        x0,z0,width,height=texture_bounds
        uv=[[(clamp((verts[i][0]-x0)/width),clamp((verts[i][2]-z0)/height)) for i in f] for f in fs]
    else:
        uv=None
    return mesh(name,verts,fs,mat,FACE,bone,uv)

eye_shape=[
 (-.230,2.458),(-.201,2.473),(-.144,2.494),(-.066,2.502),(.009,2.493),
 (.081,2.506),(.162,2.514),(.218,2.500),(.238,2.483),(.198,2.451),
 (.142,2.430),(.059,2.417),(-.022,2.414),(-.109,2.421),(-.179,2.438)
]
face_strip("Eye • socket cut",[(x*1.081,(z-2.461)*1.21+2.461) for x,z in eye_shape],DARK,.010,.008)
face_strip("Eye • one continuous eyelit surface",eye_shape,EYE_PAINT,.013,.024,"eye",(-.244,2.408,.488,.111))
def face_disc(name,cx,cz,a,b,material,depth,bone="eye", detail=40):
    poly=[(cx+a*math.cos(TAU*i/detail),cz+b*math.sin(TAU*i/detail)) for i in range(detail)]
    return face_strip(name,poly,material,depth,.002,bone)
face_strip("Eye • slanted upper lid",[
 (-.244,2.453),(-.192,2.497),(-.117,2.524),(-.040,2.517),(.007,2.508),(.097,2.536),
 (.179,2.538),(.231,2.514),(.244,2.485),(.190,2.499),(.152,2.500),(.083,2.489),(.008,2.478),
 (-.064,2.486),(-.136,2.483),(-.197,2.465)
],SKIN_SHADE,.025,.009,"lid")
face_strip("Eye • lower lid bevel",[
 (-.249,2.453),(-.190,2.429),(-.111,2.410),(-.010,2.404),(.062,2.406),(.145,2.420),
 (.222,2.453),(.244,2.482),(.225,2.429),(.158,2.392),(.066,2.376),(-.021,2.374),
 (-.111,2.388),(-.194,2.414)
],SKIN_LIGHT,.014,.017)
face_strip("Brow • heavy asymmetrical scowl",[
 (-.249,2.523),(-.205,2.551),(-.143,2.563),(-.082,2.547),(-.012,2.527),
 (.047,2.547),(.127,2.578),(.180,2.574),(.238,2.546),(.250,2.527),
 (.175,2.545),(.108,2.539),(.048,2.516),(-.013,2.498),(-.081,2.513),(-.159,2.527)
],SKIN_SHADE,.020,.019)
face_strip("Face • broad nose plane",[
 (-.048,2.389),(.010,2.404),(.050,2.387),(.089,2.334),(.038,2.319),
 (-.011,2.322),(-.051,2.314),(-.087,2.334)
],SKIN_LIGHT,.010,.027)
face_disc("Left nostril",-.057,2.331,.012,.007,SKIN_SHADE,.023,"head",18)
face_disc("Right nostril",.057,2.336,.011,.007,SKIN_SHADE,.023,"head",18)
mouth=[
 (-.183,2.279),(-.146,2.300),(-.071,2.301),(-.012,2.292),(.063,2.301),(.127,2.316),
 (.168,2.310),(.194,2.295),(.171,2.266),(.122,2.251),(.032,2.245),(-.060,2.249),
 (-.133,2.259),(-.165,2.267)
]
face_strip("Mouth • angular tight frown",[(x*1.042,(z-2.276)*1.35+2.276) for x,z in mouth],MOUTH,.008,.008)
face_strip("Mouth • continuous modeled enamel and interior",mouth,MOUTH_PAINT,.012,.011,"head",(-.181,2.231,.362,.089))
face_strip("Mouth • movable lower crease",[(-.119,2.254),(-.043,2.234),(.051,2.235),(.142,2.264),
    (.129,2.239),(.057,2.219),(-.043,2.222)],SKIN_SHADE,.006,.006,"jaw")
face_strip("Chin • lower break",[
 (-.104,2.231),(-.047,2.224),(.022,2.223),(.091,2.233),(.063,2.216),
 (.003,2.209),(-.061,2.214)
],SKIN_SHADE,.009,.001,"jaw")
# Angular cheeks, folds around the eye, and the flat ear caps anchored into the temple.
for side,key in ((-1,"R"),(1,"L")):
    def mirror(coords): return [(side*x,z) for x,z in coords]
    face_strip("Cheek • high side plane "+key,mirror([
        (.232,2.438),(.285,2.429),(.311,2.383),(.294,2.322),(.247,2.301),
        (.217,2.316),(.244,2.352)
    ]),SKIN_LIGHT,.011,.011)
    face_strip("Cheek • side crease "+key,mirror([
        (.206,2.391),(.227,2.355),(.220,2.327),(.205,2.316),(.209,2.350)
    ]),SKIN_SHADE,.014,.005)
    face_strip("Temple • thin seam "+key,mirror([
        (.244,2.522),(.282,2.554),(.304,2.549),(.282,2.525),(.267,2.493),(.260,2.515)
    ]),SKIN_SHADE,.009,.004)
    # Oblique basalt plugs are sculpted into a collar on the temple.
    tube("Temple "+key+" • inset volcanic plug",[
       ((side*.280,.020,2.489),.108,.084),
       ((side*.322,.017,2.488),.145,.100),
       ((side*.354,.008,2.481),.141,.112),
       ((side*.387,-.005,2.475),.127,.106),
       ((side*.405,-.016,2.469),.101,.081),
       ((side*.413,-.019,2.467),.094,.073)
    ],[ROCK,ROCK_LITE,ROCK_DARK],9,"head",FACE,lambda k,i: 2 if k==0 else 1 if k==3 and i%3!=0 else 0)
    tube("Temple "+key+" • cut dark face",[
       ((side*.402,-.026,2.473),.086,.059),
       ((side*.418,-.033,2.472),.080,.055),
       ((side*.421,-.035,2.470),.067,.049)
    ],ROCK,8,"head",FACE)

for index, (shape,depth) in enumerate((
   ([(.168,2.725),(.204,2.753),(.215,2.780),(.198,2.766),(.169,2.749),(.157,2.733)],.018),
   ([(-.224,2.633),(-.240,2.654),(-.234,2.669),(-.221,2.655),(-.215,2.637)],.022),
   ([(.246,2.619),(.258,2.643),(.253,2.663),(.240,2.650),(.235,2.632)],.016),
)):
    face_strip("Basalt • folded side vent "+str(index+1),shape,ROCK_DARK,depth,0.001)
loft("Crater • molten recessed pool",[(2.795,.137,.092,.012,.026),(2.806,.151,.099,.012,.025),
    (2.820,.139,.091,.012,.025),(2.825,.067,.042,.012,.025)],LAVA,48,"lava",FACE,
    lambda k,a,q:(q[0],q[1],q[2]+.0037*math.sin(8*a)+.002*math.cos(5*a)),caps=True)

# Torso sits beneath the patterned mantle; covered surfaces remain modeled.
loft("Torso • ash-grey base",[
 (1.238,.268,.181,0,.002),(1.332,.323,.196,0,.003),(1.488,.342,.223,0,.009),
 (1.644,.362,.240,0,.012),(1.836,.404,.239,0,.013),(1.971,.335,.207,0,.018),
 (2.041,.229,.152,0,.013),(2.073,.148,.115,0,.005)
],PANTS,48,"body")
loft("Waist • tied charcoal sash",[
 (1.309,.323,.183,0,.005),(1.352,.391,.219,0,.006),(1.401,.400,.226,0,.009),
 (1.443,.383,.226,-.012,.011),(1.465,.347,.207,-.009,.013)
],[PANTS,TRIM],42,"belt",shape=lambda k,a,q:(q[0],q[1],q[2]+.017*math.sin(3*a+.9)),
    selector=lambda k,i:(0 if k!=1 else 1,True))
tube("Waist • knotted fold",[
 ((-.124,-.183,1.411),.046,.029),((-.059,-.232,1.400),.062,.034),
 ((.023,-.235,1.398),.054,.028),((.105,-.188,1.390),.019,.011)
],PANTS,14,"belt")
loft("Pelvis • upper trousers inside the waist",[(1.242,.266,.144,0,.037),(1.287,.325,.159,0,.036),
    (1.367,.372,.184,0,.023),(1.411,.326,.190,0,.022)],PANTS,44,"skirt")

# Continuous fabric cape with real folded geometry and the angular closing seams.
CAPE_N=80
CAPE_ROWS=15
def cape_point(t,u,shell=0.0):
    a=.065 + (TAU-.13)*u
    shoulder=math.sin(math.pi*min(t, .98))**.81
    flank=abs(math.sin(a))**4
    rx=.234 + .255*t + .180*shoulder + .115*shoulder*flank
    ry=.167 + .082*t + .099*shoulder + .021*shoulder
    amp=(.007+.039*t*t)
    drape=amp*(math.sin(10*a+.7*t)+.47*math.sin(17*a-.25*t+1.1))
    back=(.5-.5*math.cos(a))
    z=2.131 - .691*t + .247*flank*(t**1.5) + .043*back*t
    z+= (.020*math.sin(4*a+.1)+.016*math.sin(7*a+1.6))*(t**1.8)
    x=math.sin(a)*(rx+drape+shell)+t*.017*math.sin(a+.7)
    y=-math.cos(a)*(ry+drape*.82+shell)+.011+.023*t*back
    return x,y,z
cv=[]; cf=[]; cuv=[]; cm=[]
for k in range(CAPE_ROWS+1):
    for i in range(CAPE_N+1):
        cv.append(cape_point(k/CAPE_ROWS,i/CAPE_N))
for k in range(CAPE_ROWS):
    for i in range(CAPE_N):
        row=CAPE_N+1
        a=k*row+i
        # The cape runs downward; walk bottom-to-top for outward normals.
        cf.append((a,a+row,a+row+1,a+1))
        cuv.append(((i/CAPE_N,1-k/CAPE_ROWS),(i/CAPE_N,1-(k+1)/CAPE_ROWS),
                    ((i+1)/CAPE_N,1-(k+1)/CAPE_ROWS),((i+1)/CAPE_N,1-k/CAPE_ROWS)))
        cm.append(0)
cape_groups=[]
for k in range(CAPE_ROWS+1):
    t=k/CAPE_ROWS
    for i in range(CAPE_N+1):
        u=i/CAPE_N
        x,_,_=cape_point(t,u)
        w=.73*clamp((t-.24)*2.1)*clamp(abs(x)*3.2)
        cape_groups.append({"body":1-w,"cloak_l" if x>=0 else "cloak_r":w})
cape=mesh("Mantle • one continuous painted garment",cv,cf,[CAPE,TRIM],BODY,cape_groups,cuv,cm)
solid=cape.modifiers.new("Millimetre fabric lining","SOLIDIFY")
solid.thickness=.013
solid.offset=-.65
solid.material_offset=1
solid.material_offset_rim=1
# Each long bound seam follows the cloth. Matching weights move it with sleeves.
for k,u in enumerate((.0,1.0)):
    pts=[cape_point(i/16,u,.003) for i in range(17)]
    line("Mantle • front woven binding "+str(k+1),pts,[.009+.006*i/16 for i in range(17)],TRIM,"body")
for side,name in ((-.008,"inside"),(.004,"outside")):
    pts=[cape_point(1,i/96,side) for i in range(97)]
    colors=[]
    for i,(x,_,_) in enumerate(pts):
        w=.73*clamp(abs(x)*3.2)
        colors.append({"body":1-w,"cloak_l" if x>=0 else "cloak_r":w})
    tube("Mantle • rolled lower edge "+name,[(p,.012,.016) for p in pts],TRIM,7,colors)
pts = [cape_point(.994,i/96,.009) for i in range(97)]
tube("Mantle • warm hem stitch",[(p,.005,.006) for p in pts],GOLD,6,[
    {"body":1-.73*clamp(abs(x)*3.2),"cloak_l" if x>=0 else "cloak_r":.73*clamp(abs(x)*3.2)}
    for x,_,_ in pts
])
# Tied neckline. Fold coils share scarf control, with one seam following the drape.
def scarf_coil(name,z0,rx,ry,dx,width,thickness,offset=0):
    rings=[]
    for i in range(65):
        a=TAU*i/64
        p=(dx+rx*math.sin(a),.002-ry*math.cos(a),z0+.026*math.cos(2*a+.55)+.028*math.sin(a+.6)+offset*math.cos(a))
        rings.append((p,width*(.89+.10*math.sin(a-1)+.06*math.cos(4*a)),thickness*(.91+.13*math.sin(3*a-.7))))
    return tube(name,rings,LINEN,14,"scarf",BODY,caps=False)
scarf_coil("Scarf • lower draped fold",2.040,.282,.215,-.004,.071,.049,-.021)
scarf_coil("Scarf • broad ivory wrap",2.103,.274,.193,.007,.071,.044,-.039)
scarf_coil("Scarf • overlapping diagonal upper wrap",2.150,.260,.167,-.001,.053,.044,-.034)
tube("Scarf • tucked trailing corner",[
 ((-.180,.160,2.151),.076,.042),((-.183,.218,2.143),.072,.048),((-.143,.263,2.099),.086,.053),
 ((-.119,.267,2.045),.069,.043),((-.095,.258,1.998),.041,.019)
],LINEN,15,"scarf")

# Arms taper to articulated hands. Ring weights interpolate through each elbow flex.
DIGITS=[]
for side,tag in ((1,"l"),(-1,"r")):
    shoulder="arm_"+tag; elbow="forearm_"+tag; hand="hand_"+tag
    rings=[
       ((side*.341,.018,1.963),.072,.069),((side*.421,.008,1.917),.091,.081),
       ((side*.459,.011,1.856),.091,.083),((side*.521,.008,1.753),.085,.073),
       ((side*.572,-.012,1.613),.073,.065),((side*.602,-.032,1.498),.064,.063),
       ((side*.618,-.039,1.441),.072,.064),((side*.642,-.033,1.381),.077,.065),
       ((side*.661,-.049,1.309),.069,.059),((side*.683,-.044,1.240),.056,.053),
       ((side*.704,-.060,1.132),.046,.043),((side*.707,-.059,1.071),.044,.039)
    ]
    elbowW=[0,0,0,0,0,.22,.52,.79,1,1,1,.84]
    ag=[]
    for i,w in enumerate(elbowW):
        h=.16 if i==len(rings)-1 else 0
        ag.append({shoulder:1-w-h,elbow:w,hand:h})
    tube("Arm "+tag.upper()+" • continuous skin and elbow",rings,SKIN,24,ag)
    # Long stylized ash hands, tapered palms, each digit rotates independently.
    tube("Hand "+tag.upper()+" • palm",[
       ((side*.708,-.062,1.095),.043,.040),
       ((side*.713,-.075,1.059),.056,.036),
       ((side*.723,-.086,1.012),.065,.033),
       ((side*.734,-.092,.965),.058,.026),
       ((side*.732,-.097,.938),.042,.022)
    ],SKIN,20,hand)
    # The fingers splay only mildly, reflecting both the neutral and combat silhouettes.
    for j,(off,length) in enumerate([(-.045,.102),(-.016,.138),(.017,.144),(.045,.109)]):
        top=(side*(.721+off),-.091+(j%2)*.009,.975-(.014 if j in (0,3) else 0))
        mid=(top[0]+side*(.012+off*.18),top[1]-.020,top[2]-length*.54)
        end=(mid[0]+side*(off*.08),mid[1]-.024,top[2]-length)
        bn=f"digit_{tag}_{j+1}"
        DIGITS.append((bn,top,end,hand))
        tube("Hand "+tag.upper()+" • finger "+str(j+1),[
           (top,.020,.018),(Vector(top).lerp(Vector(mid),.72),.018,.016),(mid,.017,.015),
           (Vector(mid).lerp(Vector(end),.74),.014,.013),(end,.007,.008)
        ],SKIN,10,bn)
        line("Hand "+tag.upper()+" • small nail "+str(j+1),[Vector(mid).lerp(Vector(end),.60)+(Vector((0,-.012,0))),
             Vector(mid).lerp(Vector(end),.87)+(Vector((0,-.008,0)))],[.008,.005],SKIN_LIGHT,bn,n=7)
    top=(side*.680,-.092,1.038); mid=(side*.655,-.112,.992); end=(side*.658,-.139,.920)
    bn="thumb_"+tag; DIGITS.append((bn,top,end,hand))
    tube("Hand "+tag.upper()+" • thumb",[(top,.025,.024),(mid,.022,.021),
         (Vector(mid).lerp(Vector(end),.72),.017,.015),(end,.009,.009)],SKIN,12,bn)
    line("Forearm "+tag.upper()+" • tendon ridge",[
        (side*.653,-.098,1.437),(side*.658,-.102,1.383),
        (side*.686,-.100,1.276),(side*.702,-.106,1.189)
    ],[.001,.007,.005,.001],SKIN_LIGHT,elbow,n=7)

# Trousers gather high around the shin, with planted heavy dark boots.
for side,tag in ((1,"l"),(-1,"r")):
    upper="leg_"+tag; lower="lower_leg_"+tag; boot="foot_"+tag
    trousers=[
     (.510,.141,.136,side*.226,.027),(.554,.179,.153,side*.227,.038),
     (.633,.223,.178,side*.231,.036),(.738,.243,.212,side*.230,.035),
     (.872,.252,.237,side*.230,.037),(.998,.253,.232,side*.228,.041),
     (1.110,.239,.226,side*.213,.043),(1.224,.225,.209,side*.196,.045),
     (1.336,.184,.174,side*.177,.033),(1.397,.151,.150,side*.155,.012)
    ]
    def pleats(k,a,q):
        phase=(.2 if tag=="r" else 1.4)
        drape=(.011+.015*math.sin(math.pi*k/9))*(math.sin(a*8+phase+k*.113)+.42*math.cos(a*13+k*.28+phase))
        return q[0]+math.sin(a)*drape,q[1]-math.cos(a)*drape,q[2]+.021*math.sin(a*3+phase)*(1-k/11)
    gw=[.93,.75,.49,.28,.08,0,0,0,0,0]
    loft("Trousers "+tag.upper()+" • shaped pleats",trousers,PANTS,56,[{upper:1-w,lower:w} for w in gw],BODY,pleats)
    loft("Trousers "+tag.upper()+" • ankle closure",[
        (.499,.137,.129,side*.227,.031),(.521,.160,.148,side*.227,.031),(.559,.170,.153,side*.227,.037)
    ],PANTS_SHADE,36,lower,shape=lambda k,a,q:(q[0],q[1],q[2]+.008*math.sin(7*a)))
    loft("Boot "+tag.upper()+" • tall wrapped shaft",[
        (.132,.102,.107,side*.248,.050),(.208,.108,.103,side*.247,.047),
        (.326,.112,.100,side*.238,.042),(.452,.124,.110,side*.232,.032),
        (.497,.129,.125,side*.227,.028),(.534,.140,.126,side*.226,.028)
    ],[LEATHER,WINE],38,lower,selector=lambda k,i:(1 if k in (3,4) else 0,True))
    for j in range(4):
        pts=[]
        for i in range(27):
            a=TAU*i/26
            z=.309+.049*j+.013*math.sin(a-.45)+.012*a/TAU
            r=.111+.008*j
            pts.append((side*(.240-.003*j)+r*math.sin(a),.041-(r-.009)*math.cos(a),z))
        line("Boot "+tag.upper()+" • oxblood spiral "+str(j+1),pts,.0056 if j<3 else .008,WINE,lower,n=7)
    loft("Boot "+tag.upper()+" • compact foot and toe",[
        (.032,.141,.218,side*.244,-.073),(.055,.151,.222,side*.244,-.074),
        (.081,.151,.222,side*.245,-.069),(.103,.144,.207,side*.245,-.067),
        (.144,.132,.188,side*.248,-.062),(.182,.111,.160,side*.250,-.038),
        (.224,.103,.119,side*.250,.025),(.251,.102,.104,side*.249,.042)
    ],[LEATHER,WINE,SOLE],52,boot,shape=lambda k,a,q:(q[0]+side*.016*math.cos(a),q[1],q[2]),
      selector=lambda k,i:(2 if k==1 else 1 if k==0 else 0,True))
    line("Boot "+tag.upper()+" • toe bridge seam",[
        (side*.125,-.149,.128),(side*.164,-.222,.155),(side*.226,-.253,.166),
        (side*.290,-.246,.164),(side*.345,-.197,.141)
    ],[.001,.004,.005,.004,.001],SOLE,boot,n=7)


# RIG • Complete anatomy, retaining the eleven GeckoLib names for a later retarget.
arm = bpy.data.objects.new("Jogo_V2 | Deform Rig", bpy.data.armatures.new("Jogo_V2_Skeleton"))
RIG.objects.link(arm)
bpy.context.view_layer.objects.active=arm
arm.select_set(True)
arm.show_in_front=False
arm.data.display_type="STICK"
bpy.ops.object.mode_set(mode="EDIT")
def bone(name,start,end,parent=None):
    b=arm.data.edit_bones.new(name); b.head=start; b.tail=end
    if parent: b.parent=arm.data.edit_bones[parent]
    return b
bone("root",(0,0,.03),(0,0,.38))
bone("body",(0,.013,1.318),(0,.018,1.972),"root")
bone("belt",(0,.015,1.359),(0,.021,1.50),"body")
bone("skirt",(0,.029,1.298),(0,.024,1.050),"root")
bone("head",(0,.004,2.088),(.012,.009,2.566),"body")
bone("rim",(.011,.013,2.681),(.017,.024,2.978),"head")
bone("lava",(.012,.025,2.812),(.012,.025,2.904),"rim")
bone("scarf",(0,0,2.061),(0,.005,2.248),"body")
bone("eye",(.011,-.244,2.468),(.011,-.359,2.468),"head")
bone("lid",(0,-.192,2.529),(0,-.296,2.505),"head")
bone("jaw",(0,-.042,2.274),(0,-.235,2.234),"head")
for side,t in ((1,"l"),(-1,"r")):
    bone("cloak_"+t,(side*.297,.012,2.081),(side*.504,.024,1.621),"body")
    bone("arm_"+t,(side*.454,.008,1.901),(side*.615,-.038,1.441),"body")
    bone("forearm_"+t,(side*.615,-.038,1.441),(side*.708,-.062,1.090),"arm_"+t)
    bone("hand_"+t,(side*.708,-.062,1.090),(side*.730,-.090,.953),"forearm_"+t)
    bone("leg_"+t,(side*.178,.027,1.337),(side*.230,.035,.758),"root")
    bone("lower_leg_"+t,(side*.230,.035,.758),(side*.247,.047,.208),"leg_"+t)
    bone("foot_"+t,(side*.247,.047,.208),(side*.250,-.224,.073),"lower_leg_"+t)
for name,head,tail,parent in DIGITS:
    bone(name,head,tail,parent)
bpy.ops.object.mode_set(mode="OBJECT")
for name,list_names in (
    ("01 Spine and face",("root","body","belt","skirt","head","rim","lava","scarf","eye","lid","jaw")),
    ("02 Arms",tuple(n+s for s in ("l","r") for n in ("cloak_","arm_","forearm_","hand_"))),
    ("03 Legs",tuple(n+s for s in ("l","r") for n in ("leg_","lower_leg_","foot_"))),
    ("04 Digits",tuple(d[0] for d in DIGITS))):
    coll=arm.data.collections.new(name)
    for bn in list_names: coll.assign(arm.data.bones[bn])

MODEL = [o for coll in (BODY,FACE) for o in coll.objects if o.type=="MESH"]
for obj in MODEL:
    m=obj.modifiers.new("Jogo V2 • deform","ARMATURE")
    m.object=arm
    m.use_deform_preserve_volume=True
    obj.parent=arm
for pb in arm.pose.bones:
    pb.rotation_mode='XYZ'

from mathutils import Euler
def pose(rotation=None, offset=None):
    rotation=rotation or {}
    offset=offset or {}
    for pb in arm.pose.bones:
        rest=pb.bone.matrix_local.to_3x3()
        inv=rest.inverted()
        e=Euler(tuple(math.radians(x) for x in rotation.get(pb.name,(0,0,0))),"XYZ").to_matrix()
        pb.rotation_euler=(inv @ e @ rest).to_euler("XYZ")
        pb.location=inv @ Vector(offset.get(pb.name,(0,0,0)))
        pb.scale=(1,1,1)

IDLE = {
    "body": (2,1,-1.8),"head":(-1.5,2,-1),"arm_l":(-3,-8,2),"arm_r":(1,9,-2),
    "forearm_l":(-4,-2,0),"forearm_r":(-7,1,0),"cloak_l":(0,0,1.8),"cloak_r":(0,0,-2.4)
}
ACTION = {
    "root":(0,-2,-12),"body":(12,5,-12),"head":(-2,-5,10),"jaw":(13,0,0),
    "arm_r":(-70,35,-14),"forearm_r":(-33,-5,16),"hand_r":(18,9,-10),
    "arm_l":(-24,-35,32),"forearm_l":(-60,-9,-7),"hand_l":(16,-9,6),
    "leg_r":(-32,13,-13),"lower_leg_r":(36,-8,2),"foot_r":(-6,0,5),
    "leg_l":(18,-16,10),"lower_leg_l":(26,3,-4),"foot_l":(-39,11,0),
    "cloak_r":(10,16,-22),"cloak_l":(9,-15,14),"scarf":(3,5,8),
    "lid":(2,0,0)
}
ACTION_POS={"root":(-.018,.010,-.129)}
for bn,parent_head,parent_end,ph in DIGITS:
    ACTION[bn]=(-9 if bn.endswith(("1","4")) else -21,0,0) if "_r_" in bn else (-28,0,0)
def blend(a,b,t):
    return {k:tuple(lerp(x,y,t) for x,y in zip(a.get(k,(0,0,0)),b.get(k,(0,0,0)))) for k in set(a)|set(b)}
def motion(name, stages):
    arm.animation_data_clear()
    active=sorted({b for _,r,o in stages for b in set(r)|set(o)})
    for frame, r, o in stages:
        SCENE.frame_set(frame)
        pose(r,o)
        for k in active:
            p=arm.pose.bones[k]
            p.keyframe_insert(data_path="rotation_euler",frame=frame,group=k)
            p.keyframe_insert(data_path="location",frame=frame,group=k)
    action=arm.animation_data.action
    action.name="animation.jogo."+name
    action.use_fake_user=True
    return action
still=motion("idle",[(1,IDLE,{}),(24,blend(IDLE,{"body":(3.9,1,-2),"scarf":(3,0,1),"head":(-2,3.5,-1),
    "arm_l":(-3,-9,4),"arm_r":(1,11,-4),"cloak_l":(3,-1,4),"cloak_r":(0,0,-3)},.62),{}),
    (50,blend(IDLE,{"body":(2,-1,-1),"lid":(9,0,0),"head":(-1.5,-3,.5)},.62),{}),
    (85,IDLE,{})])
anticipate=blend(IDLE,ACTION,.47)
eruption=motion("eruption",[(1,IDLE,{}),(13,anticipate,{"root":(0,.01,-.06)}),
    (34,blend(ACTION,{"head":(-4,-6,9),"arm_r":(-81,23,-8),"forearm_r":(-43,-9,15),
        "body":(19,5,-13),"leg_r":(-36,13,-13),"leg_l":(20,-16,9),"lower_leg_l":(28,3,-4),"lower_leg_r":(43,-8,2),
        "foot_l":(-42,11,0),"foot_r":(-10,0,5),"jaw":(15,0,0)},.17),ACTION_POS),
    (45,ACTION,ACTION_POS),(56,blend(IDLE,ACTION,.54),{"root":(0,0,-.05)}),(67,IDLE,{})])
walk_a=blend(IDLE,{"root":(0,0,-4),"leg_l":(-33,-4,4),"leg_r":(30,4,-4),"lower_leg_l":(8,0,0),
    "lower_leg_r":(30,0,0),"arm_l":(23,-10,5),"arm_r":(-29,10,-8),"head":(-5,-1,5)},.8)
walk_b=blend(IDLE,{"root":(0,0,4),"leg_l":(31,-4,4),"leg_r":(-32,4,-4),"lower_leg_l":(31,0,0),
    "lower_leg_r":(6,0,0),"arm_l":(-29,-10,8),"arm_r":(23,10,-5),"head":(-4,1,-5)},.8)
motion("walk",[(1,walk_a,{"root":(0,0,-.040)}),(8,IDLE,{"root":(0,0,.016)}),
               (16,walk_b,{"root":(0,0,-.040)}),(23,IDLE,{"root":(0,0,.016)}),(31,walk_a,{"root":(0,0,-.040)})])
motion("attack",[(1,blend(IDLE,ACTION,.38),{"root":(0,0,-.035)}),(5,blend(ACTION,{"arm_r":(-90,38,-27),
    "forearm_r":(10,12,22),"hand_r":(5,2,-6),"body":(12,4,14),"head":(-4,0,0)},.55),ACTION_POS),
    (12,ACTION,ACTION_POS),(21,IDLE,{})])
motion("volley",[(1,blend(ACTION,{"arm_l":(-61,-21,-21),"forearm_l":(-32,0,-12),"jaw":(24,0,0),"body":(3,0,-8)},.32),ACTION_POS),
    (6,blend(IDLE,ACTION,.6),{"root":(0,.09,-.06)}),(15,blend(IDLE,ACTION,.38),{}),(28,IDLE,{})])
motion("summon",[(1,blend(IDLE,ACTION,.49),{"root":(0,0,-.077)}),(16,blend(ACTION,{"arm_r":(-46,49,12),
    "arm_l":(-44,-46,-22),"forearm_l":(-13,0,6),"forearm_r":(-23,0,-6),"head":(12,3,7),"jaw":(22,0,0)},.52),ACTION_POS),
    (25,blend(IDLE,ACTION,.55),{}),(43,IDLE,{})])
motion("spawn",[(1,blend(IDLE,ACTION,.45),{"root":(0,0,-2.4)}),(18,anticipate,{"root":(0,0,-.38)}),
    (30,blend(IDLE,ACTION,.56),{"root":(0,0,-.09)}),(58,blend(ACTION,{"head":(19,0,-4),"arm_l":(-24,-48,20),
    "arm_r":(-32,49,-17),"jaw":(24,0,0)},.43),{}),(75,IDLE,{})])
motion("death",[(1,IDLE,{}),(14,blend(ACTION,{"root":(40,0,-18),"arm_r":(22,16,-17),"arm_l":(25,-25,19),
    "jaw":(18,0,0),"head":(-18,10,9)},.55),{"root":(0,0,-.29)}),
    (34,{"root":(84,4,-11),"body":(4,4,0),"head":(7,4,-11),"arm_l":(-4,-22,-9),"arm_r":(13,21,5),
    "forearm_l":(-17,5,3),"forearm_r":(-15,0,7),"jaw":(10,0,0)},{"root":(0,0,-.03)})])

def set_action(action=None,frame=1):
    arm.animation_data_create()
    arm.animation_data.action=action
    if action and hasattr(action,"slots") and len(action.slots):
        arm.animation_data.action_slot=action.slots[0]
    SCENE.frame_set(frame)
    if action is None: pose()
    bpy.context.view_layer.update()

# PRESENTATION • Reference-sized model on a slate floor; nothing here is exported.
world=bpy.data.worlds.new("Jogo | studio world")
world.use_nodes=True
world.node_tree.nodes["Background"].inputs[0].default_value=(.101,.113,.155,1)
world.node_tree.nodes["Background"].inputs[1].default_value=.31
SCENE.world=world
FLOOR=material("Studio | matte charcoal",(.057,.063,.078),.87)
INK=material("Studio | scale charcoal",(.079,.097,.126),.88)
TICK=material("Studio | measured ruler",(.47,.54,.67),.86)
FIRE=material("Studio | ember",(.95,.12,.028),.53,emit=4.0)
def cube(name,position,scale,mat,coll):
    x,y,z=scale
    bpy.ops.mesh.primitive_cube_add(size=1, location=position)
    o=bpy.context.object; o.name=name; o.scale=(x,y,z)
    bpy.ops.object.transform_apply(location=False,rotation=False,scale=True)
    o.data.materials.append(mat)
    return register(o,coll)
cube("Studio • floor",(0,0,-.042),(200,200,.078),FLOOR,STAGE)
def point_at(o,target):
    o.rotation_euler=(Vector(target)-o.location).to_track_quat('-Z','Y').to_euler()
def area(name,loc, watts, color, size, target=(0,0,1.6)):
    l=bpy.data.lights.new(name,"AREA"); l.energy=watts; l.color=color; l.shape="DISK"; l.size=size
    o=bpy.data.objects.new(name,l); STAGE.objects.link(o); o.location=loc
    point_at(o,target)
    return o
key=area("Studio • warm porcelain key",(-3.25,-4.40,6.17),680,(1,.86,.72),4.3)
fill=area("Studio • cool readable fill",(3.15,-3.72,3.66),330,(.62,.76,1),3.7)
rim=area("Studio • hot right rim",(1.55,3.57,5.6),760,(1,.39,.19),3.0)
back=area("Studio • low rim",(-3.00,2.10,3.8),440,(.32,.49,1),3.5)
camera_data=bpy.data.cameras.new("Portrait Camera")
camera=bpy.data.objects.new("Portrait Camera",camera_data)
STAGE.objects.link(camera)
SCENE.camera=camera
camera_data.type="ORTHO"
def camera_at(position, target=(0,0,1.55), span=3.55):
    camera.location=position
    point_at(camera,target)
    camera_data.ortho_scale=span

# Boxy, non-character mannequin at the scale of a standing 1.8-block player.
for name,p,d in [
    ("head",(.997,.086,1.635),(.29,.29,.29)),("torso",(.997,.086,1.12),(.42,.23,.69)),
    ("leg L",(1.113,.086,.36),(.19,.22,.71)),("leg R",(.883,.086,.36),(.19,.22,.71)),
    ("arm L",(1.278,.086,1.112),(.13,.21,.65)),("arm R",(.716,.086,1.112),(.13,.21,.65))
]:
    cube("1.80 block mannequin • "+name,p,d,INK,SCALE)
cube("Scale • ruler",(1.618,.099,1.529),(.025,.027,3.051),TICK,SCALE)
for i,z in enumerate((.042,.50,1.0,1.50,1.80,2.0,2.50,3.00)):
    cube("Scale • tick %.2f"%z,(1.555,.086,z),(.14 if z in (1.80,3.00) else .08,.035,.019),TICK,SCALE)
def label(value,x,z,size):
    data=bpy.data.curves.new("Scale label","FONT")
    data.body=value; data.size=size; data.align_x='LEFT'
    o=bpy.data.objects.new("Scale • "+value,data); SCALE.objects.link(o)
    o.location=(x,.083,z); o.rotation_euler=(math.pi/2,0,0); o.data.materials.append(TICK)
label("1.80",1.680,1.77,.117)
label("3.00",1.680,2.97,.117)
label("Minecraft player",.561,.03,.100)
label("Jogo V2",-.285,.03,.106)
SCALE.hide_render=True
SCALE.hide_viewport=True

# Original, optional presentation embers: a small arc around the action hand.
bpy.context.view_layer.update()
set_action(eruption,34)
h=arm.pose.bones["hand_r"].tail.copy()
ember_light_data=bpy.data.lights.new("Studio • warm action glow","POINT")
ember_light_data.energy=48; ember_light_data.color=(1,.21,.045); ember_light_data.shadow_soft_size=.52
ember_light=bpy.data.objects.new("Studio • warm action glow",ember_light_data)
POSEFX.objects.link(ember_light); ember_light.location=h+Vector((-.20,-.26,.17))
for j in range(35):
    a=j*2.39996323
    t=j/35
    rad=.08+.46*(.3+t)
    p=h+Vector((math.sin(a)*rad-.19*t,math.cos(a)*rad-.11*t,.065+.67*t))
    q=p+Vector((.009*math.cos(a),.018*math.sin(a),.036+.014*math.sin(j*3.1)))
    line("Presentation ember %02d"%j,[p,q],[.007+.005*math.sin(j*1.9)**2,.0014],FIRE,coll=POSEFX,n=5)
POSEFX.hide_render=True
POSEFX.hide_viewport=True
set_action(None,1)

# Default clean three-quarter inspection when the user opens the editable file.
bpy.ops.object.select_all(action="DESELECT")
arm.select_set(True)
bpy.context.view_layer.objects.active=arm
camera_at((4.15,-7.8,3.25),(0,0,1.55),3.60)
for screen in bpy.data.screens:
    for area_ in screen.areas:
        if area_.type=="VIEW_3D":
            space=area_.spaces.active
            space.region_3d.view_distance=5.1
            space.region_3d.view_location=(0,0,1.5)
            space.region_3d.view_rotation=camera.rotation_euler.to_quaternion()
            space.shading.type='MATERIAL'
            space.overlay.show_overlays=False

def picture(name,pos,target=(0,0,1.55),span=3.60,width=1152,height=1440):
    camera_at(pos,target, span)
    SCENE.render.resolution_x=width
    SCENE.render.resolution_y=height
    SCENE.render.resolution_percentage=100
    SCENE.render.filepath=str(OUT/(name+".png"))
    print("JOGO_V2 RENDER",name,flush=True)
    bpy.ops.render.render(write_still=True)

if PREVIEW:
    picture("Jogo_V2_Preview",(4.0,-7.9,3.34),width=720,height=900)
    set_action(eruption,34)
    picture("Jogo_V2_Action_Preview",(-3.33,-7.2,3.05),(-.035,0,1.51),3.60,720,900)
else:
    # Save the editable source first; export stages remain in this session only.
    SCENE.render.resolution_x,SCENE.render.resolution_y = 1152,1440
    bpy.ops.wm.save_as_mainfile(filepath=str(OUT/"Jogo_V2.blend"),compress=True)

    export_coll=collection("TEMP • export shell")
    dups=[]
    for src in MODEL:
        d=src.copy(); d.data=src.data.copy(); export_coll.objects.link(d); dups.append(d)
        bpy.ops.object.select_all(action='DESELECT')
        d.select_set(True); bpy.context.view_layer.objects.active=d
        for modifier in list(d.modifiers):
            if modifier.type!="ARMATURE":
                bpy.ops.object.modifier_apply(modifier=modifier.name)
    bpy.ops.object.select_all(action='DESELECT')
    for d in dups: d.select_set(True)
    bpy.context.view_layer.objects.active=dups[0]
    bpy.ops.object.join()
    export_obj=bpy.context.object
    export_obj.name="Jogo_V2 | full-body textured mesh"
    arm.select_set(True)

    # Export bind rest plus all eight authored actions, not the presentation camera or props.
    options=dict(filepath=str(OUT/"Jogo_V2.glb"),export_format='GLB',use_selection=True,
        export_cameras=False,export_lights=False,export_skins=True,export_animations=True,
        export_materials='EXPORT',export_texcoords=True,export_normals=True,
        export_animation_mode="ACTIONS",export_force_sampling=True)
    print("JOGO_V2 GLB export",flush=True)
    bpy.ops.export_scene.gltf(**options)
    merged_verts=len(export_obj.data.vertices)
    export_obj.data.calc_loop_triangles()
    merged_tris=len(export_obj.data.loop_triangles)
    bpy.data.objects.remove(export_obj,do_unlink=True)
    bpy.data.collections.remove(export_coll)

    set_action(None,1)
    picture("Jogo_V2_Front",(0,-8,2.18))
    picture("Jogo_V2_Side",(8,0,2.18))
    picture("Jogo_V2_Rear",(0,8,2.18))
    picture("Jogo_V2_ThreeQuarter",(4.0,-7.9,3.34))
    picture("Jogo_V2_Head",(2.3,-4.8,4.0),(0,0,2.55),1.43,1080,1080)
    SCALE.hide_render=False; SCALE.hide_viewport=False
    picture("Jogo_V2_Scale",(0.61,-8,1.62),(.61,0,1.56),3.58,1200,1200)
    SCALE.hide_render=True; SCALE.hide_viewport=True
    POSEFX.hide_render=False; POSEFX.hide_viewport=False
    set_action(eruption,34)
    picture("Jogo_V2_Action",(-3.33,-7.2,3.05),(-.035,0,1.51),3.60)
    set_action(None,1)
    report={
       "blender":bpy.app.version_string,
       "axis":"Z up / -Y forward in Blender; feet at floor and nominal size 3.0 blocks",
       "objects_in_editable_character":len(MODEL),
       "deform_bones":len(arm.data.bones),
       "legacy_bone_names":sorted(set(("root","body","belt","skirt","leg_l","leg_r","arm_l","arm_r","head","rim","lava"))),
       "actions":sorted(a.name for a in bpy.data.actions),
       "export_mesh_vertices":merged_verts,
       "export_mesh_triangles":merged_tris,
       "materials":sorted({m.name for o in MODEL for m in o.data.materials}),
       "texture_images":sorted(im.name for im in bpy.data.images if im.packed_file),
       "original_art":"Original mesh, rig, UV paint and movement reference; no extracted franchise media.",
       "integration":"Art deliverable only. Existing game renderer and assets are unchanged."
    }
    (OUT/"validation.json").write_text(json.dumps(report,indent=2,ensure_ascii=False)+"\n",encoding="utf-8")
    print("JOGO_V2_COMPLETE",json.dumps(report,ensure_ascii=False),flush=True)
