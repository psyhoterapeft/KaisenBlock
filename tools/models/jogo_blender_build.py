import bpy, math, random, os, json
from mathutils import Vector

random.seed(27)
ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
OUT = os.path.join(ROOT, "art", "jogo-blender")
os.makedirs(OUT, exist_ok=True)

# Clean scene
bpy.ops.object.select_all(action="SELECT")
bpy.ops.object.delete(use_global=False)
for datablocks in (bpy.data.meshes, bpy.data.curves, bpy.data.materials, bpy.data.cameras, bpy.data.lights, bpy.data.armatures):
    for block in list(datablocks):
        if block.users == 0:
            datablocks.remove(block)

def collection(name):
    c = bpy.data.collections.new(name)
    bpy.context.scene.collection.children.link(c)
    return c

MODEL = collection("JOGO_MODEL")
RIG = collection("JOGO_RIG")
STAGE = collection("RENDER_STAGE")

def move_to(obj, coll):
    for c in list(obj.users_collection):
        c.objects.unlink(obj)
    coll.objects.link(obj)
    return obj

def material(name, color, rough=0.72, metallic=0.0, emission=None, strength=0.0):
    m = bpy.data.materials.new(name)
    m.diffuse_color = (*color, 1)
    m.use_nodes = True
    p = m.node_tree.nodes.get("Principled BSDF")
    p.inputs["Base Color"].default_value = (*color, 1)
    p.inputs["Roughness"].default_value = rough
    p.inputs["Metallic"].default_value = metallic
    if emission:
        p.inputs["Emission Color"].default_value = (*emission, 1)
        p.inputs["Emission Strength"].default_value = strength
    return m

MAT = {
 "skin": material("Jogo | ash blue skin", (0.36,0.47,0.51), .82),
 "skin_light": material("Jogo | skin highlights", (0.52,0.62,0.64), .78),
 "skin_shadow": material("Jogo | facial shadows", (0.16,0.23,0.27), .9),
 "lava_rock": material("Jogo | volcanic basalt", (0.115,0.052,0.029), .92),
 "lava_rock_light": material("Jogo | warm basalt facets", (0.22,0.095,0.047), .94),
 "crater_dark": material("Jogo | crater interior", (0.018,0.012,0.009), .98),
 "lava": material("Jogo | molten core", (0.95,0.17,0.018), .42, emission=(1.0,.10,.005), strength=2.2),
 "lava_hot": material("Jogo | hot lava", (1.0,.55,.055), .32, emission=(1.0,.23,.015), strength=3.0),
 "collar": material("Jogo | ivory scarf", (0.72,0.71,0.59), .98),
 "collar_light": material("Jogo | scarf highlights", (0.84,0.82,0.69), .98),
 "collar_shadow": material("Jogo | scarf folds", (0.38,0.38,0.31), .99),
 "cloak": material("Jogo | yellow olive cloak", (0.46,0.52,0.065), .96),
 "cloak_light": material("Jogo | cloak lit folds", (0.59,0.62,0.12), .95),
 "cloak_shadow": material("Jogo | cloak shadow", (0.27,0.31,0.035), .98),
 "spot": material("Jogo | dark cloak markings", (0.012,0.014,0.010), .99),
 "pants": material("Jogo | charcoal trousers", (0.035,0.040,0.052), .97),
 "pants_light": material("Jogo | trouser folds", (0.085,0.095,0.115), .96),
 "boot": material("Jogo | dark brown boots", (0.12,0.052,0.030), .9),
 "boot_light": material("Jogo | leather highlights", (0.19,0.082,0.045), .88),
 "sole": material("Jogo | red boot soles", (0.31,0.025,0.035), .74),
 "black": material("Jogo | deep black", (0.012,0.014,0.016), .96),
 "eye_white": material("Jogo | eye sclera", (0.91,0.92,0.86), .34),
 "iris": material("Jogo | iris", (0.29,0.12,0.075), .34),
 "pupil": material("Jogo | pupil", (0.015,0.012,0.01), .25),
 "tooth": material("Jogo | teeth", (0.82,0.82,0.70), .62),
}

def finish_mesh(obj, mat=None, bone=None, smooth=True):
    if mat:
        obj.data.materials.append(mat)
    if obj.type == "MESH":
        for p in obj.data.polygons:
            p.use_smooth = smooth
    move_to(obj, MODEL)
    if bone:
        obj["jogo_bone"] = bone
    return obj

def sphere(name, loc, scale, mat, bone, seg=16, rings=10, rot=None):
    bpy.ops.mesh.primitive_uv_sphere_add(segments=seg, ring_count=rings, location=loc)
    o = bpy.context.object
    o.name = name
    o.scale = scale
    if rot:
        o.rotation_euler = rot
    bpy.ops.object.transform_apply(location=False, rotation=False, scale=True)
    return finish_mesh(o, mat, bone, True)

def ico(name, loc, scale, mat, bone, subdivisions=2, rot=None):
    bpy.ops.mesh.primitive_ico_sphere_add(subdivisions=subdivisions, radius=1, location=loc)
    o = bpy.context.object
    o.name = name
    o.scale = scale
    if rot:
        o.rotation_euler = rot
    bpy.ops.object.transform_apply(location=False, rotation=False, scale=True)
    return finish_mesh(o, mat, bone, False)

def cube(name, loc, scale, mat, bone, bevel=.04, rot=None):
    bpy.ops.mesh.primitive_cube_add(size=1, location=loc)
    o = bpy.context.object
    o.name = name
    o.scale = scale
    if rot:
        o.rotation_euler = rot
    bpy.ops.object.transform_apply(location=False, rotation=False, scale=True)
    if bevel > 0:
        mod = o.modifiers.new("Soft anime edges", "BEVEL")
        mod.width = bevel
        mod.segments = 3
        mod.profile = .5
        bpy.context.view_layer.objects.active = o
        bpy.ops.object.modifier_apply(modifier=mod.name)
        mod2 = o.modifiers.new("Weighted corner normals", "WEIGHTED_NORMAL")
        bpy.ops.object.modifier_apply(modifier=mod2.name)
    return finish_mesh(o, mat, bone, False)

def between(name, a, b, r1, r2, mat, bone, vertices=16):
    a, b = Vector(a), Vector(b)
    direction = b-a
    mid = (a+b)*.5
    bpy.ops.mesh.primitive_cone_add(vertices=vertices, radius1=r1, radius2=r2, depth=direction.length, location=mid)
    o = bpy.context.object
    o.name = name
    o.rotation_mode = "QUATERNION"
    o.rotation_quaternion = Vector((0,0,1)).rotation_difference(direction.normalized())
    bpy.ops.object.transform_apply(location=False, rotation=True, scale=True)
    return finish_mesh(o, mat, bone, True)

def curve(name, points, radius, mat, bone, resolution=8):
    c = bpy.data.curves.new(name, "CURVE")
    c.dimensions = "3D"
    c.resolution_u = 8
    c.bevel_depth = radius
    c.bevel_resolution = 2
    sp = c.splines.new("BEZIER")
    sp.bezier_points.add(len(points)-1)
    for bp, co in zip(sp.bezier_points, points):
        bp.co = co
        bp.handle_left_type = "AUTO"
        bp.handle_right_type = "AUTO"
    o = bpy.data.objects.new(name, c)
    MODEL.objects.link(o)
    o.data.materials.append(mat)
    o["jogo_bone"] = bone
    bpy.context.view_layer.objects.active = o
    o.select_set(True)
    bpy.ops.object.convert(target="MESH")
    o = bpy.context.object
    o.select_set(False)
    return o

def torus(name, loc, major, minor, mat, bone, rot=None):
    bpy.ops.mesh.primitive_torus_add(major_segments=32, minor_segments=8, major_radius=major, minor_radius=minor, location=loc)
    o = bpy.context.object
    o.name = name
    if rot:
        o.rotation_euler = rot
    return finish_mesh(o, mat, bone, True)

def ring_mesh(name, profiles, mat, bone, segments=32, material_by_band=None, noise=.012):
    verts, faces = [], []
    for ri, (z, rx, ry, cy) in enumerate(profiles):
        for i in range(segments):
            a = 2*math.pi*i/segments
            n = 1 + noise*(math.sin(a*5+ri*1.7)+.45*math.sin(a*9-ri*.8))
            verts.append((rx*math.cos(a)*n, cy+ry*math.sin(a)*n, z + noise*.22*math.sin(a*7+ri)))
    for r in range(len(profiles)-1):
        for i in range(segments):
            a=r*segments+i; b=r*segments+(i+1)%segments
            c=(r+1)*segments+(i+1)%segments; d=(r+1)*segments+i
            faces.append((a,b,c,d))
    mesh=bpy.data.meshes.new(name+"Mesh")
    mesh.from_pydata(verts, [], faces); mesh.update()
    o=bpy.data.objects.new(name, mesh); MODEL.objects.link(o)
    o.data.materials.append(mat)
    if material_by_band:
        material_indices={}
        for band, band_mat in material_by_band.items():
            if band_mat.name not in [m.name for m in o.data.materials]:
                o.data.materials.append(band_mat)
            material_indices[band]=[m.name for m in o.data.materials].index(band_mat.name)
        for poly in o.data.polygons:
            band=poly.index//segments
            poly.material_index=material_indices.get(band,0)
    o["jogo_bone"]=bone
    for p in o.data.polygons: p.use_smooth=True
    return o

def surface_panel(name, x0, x1, ztop, zbottom, ybase, mat, bone, side=0, cols=10, rows=10):
    verts=[]; faces=[]
    for j in range(rows+1):
        t=j/rows
        z=ztop+(zbottom-ztop)*t
        flare=1.0 + .07*t
        for i in range(cols+1):
            u=i/cols
            x=x0+(x1-x0)*u
            x*=flare
            fold=(math.sin(u*math.pi*5 + side*1.1 + t*1.4)*.018 +
                  math.sin(u*math.pi*2.7 - t*3.0)*.014)
            y=ybase+fold + .025*math.sin(t*math.pi)*math.sin(u*math.pi)
            zz=z + .018*math.sin(u*math.pi*3+t*4)*t
            verts.append((x,y,zz))
    for j in range(rows):
        for i in range(cols):
            a=j*(cols+1)+i; b=a+1; c=b+(cols+1); d=a+(cols+1)
            faces.append((a,b,c,d))
    me=bpy.data.meshes.new(name+"Mesh"); me.from_pydata(verts,[],faces); me.update()
    o=bpy.data.objects.new(name,me); MODEL.objects.link(o)
    o.data.materials.append(mat); o["jogo_bone"]=bone
    for p in me.polygons: p.use_smooth=True
    solid=o.modifiers.new("Cloth thickness","SOLIDIFY"); solid.thickness=.025; solid.offset=0
    sub=o.modifiers.new("Cloth smoothing","SUBSURF"); sub.levels=1
    bpy.context.view_layer.objects.active=o
    bpy.ops.object.modifier_apply(modifier=solid.name)
    bpy.ops.object.modifier_apply(modifier=sub.name)
    return o

def make_armature():
    data=bpy.data.armatures.new("Jogo_Rig")
    arm=bpy.data.objects.new("Jogo_Rig",data); RIG.objects.link(arm)
    bpy.context.view_layer.objects.active=arm
    arm.select_set(True); bpy.ops.object.mode_set(mode="EDIT")
    bones={}
    def eb(name, head, tail, parent=None):
        b=data.edit_bones.new(name); b.head=head; b.tail=tail
        if parent: b.parent=data.edit_bones[parent]
        bones[name]=b
    eb("root",(0,0,0),(0,0,.45))
    eb("body",(0,0,1.25),(0,0,2.05),"root")
    eb("skirt",(0,0,1.48),(0,0,.82),"root")
    eb("head",(0,0,2.15),(0,0,2.82),"body")
    eb("rim",(0,0,2.78),(0,0,3.08),"head")
    eb("lava",(0,0,2.91),(0,0,3.00),"rim")
    eb("scarf",(0,0,1.98),(0,0,2.34),"body")
    eb("cloak_l",(-.1,0,2.12),(-.28,0,1.48),"body")
    eb("cloak_r",(.1,0,2.12),(.28,0,1.48),"body")
    eb("arm_l",(-.43,0,2.0),(-.58,0,1.55),"body")
    eb("forearm_l",(-.58,0,1.55),(-.70,-.01,1.04),"arm_l")
    eb("hand_l",(-.70,-.01,1.04),(-.72,-.03,.82),"forearm_l")
    eb("arm_r",(.43,0,2.0),(.58,0,1.55),"body")
    eb("forearm_r",(.58,0,1.55),(.70,-.01,1.04),"arm_r")
    eb("hand_r",(.70,-.01,1.04),(.72,-.03,.82),"forearm_r")
    eb("leg_l",(-.22,0,1.45),(-.28,0,.62),"root")
    eb("lower_leg_l",(-.28,0,.62),(-.29,-.02,.22),"leg_l")
    eb("foot_l",(-.29,-.02,.22),(-.29,-.28,.08),"lower_leg_l")
    eb("leg_r",(.22,0,1.45),(.28,0,.62),"root")
    eb("lower_leg_r",(.28,0,.62),(.29,-.02,.22),"leg_r")
    eb("foot_r",(.29,-.02,.22),(.29,-.28,.08),"lower_leg_r")
    bpy.ops.object.mode_set(mode="OBJECT")
    arm.select_set(False)
    return arm

# Torso and pelvis under the clothes
sphere("Torso_Base",(0,.015,1.83),(.43,.29,.48),MAT["skin"],"body")
sphere("Pelvis_Base",(0,.015,1.42),(.40,.29,.25),MAT["black"],"body")

# Face: soft tapered head, facing -Y
sphere("Head_Skull",(0,-.015,2.55),(.35,.295,.415),MAT["skin"],"head",32,20)
sphere("Jaw_Muzzle",(0,-.095,2.355),(.285,.24,.21),MAT["skin"],"head",24,16)
sphere("Cheek_Left",(-.19,-.205,2.43),(.105,.075,.105),MAT["skin_light"],"head")
sphere("Cheek_Right",(.19,-.205,2.43),(.105,.075,.105),MAT["skin_light"],"head")

# One wide, expressive eye
sphere("Eye_Socket",(0,-.286,2.555),(.215,.042,.083),MAT["skin_shadow"],"head",24,14)
sphere("Eye_White",(0,-.319,2.558),(.178,.028,.056),MAT["eye_white"],"head",24,14)
sphere("Iris",(0,-.345,2.557),(.052,.018,.045),MAT["iris"],"head",16,10)
sphere("Pupil",(0,-.359,2.557),(.018,.012,.034),MAT["pupil"],"head",12,8)
sphere("Eye_Glint",(-.023,-.372,2.574),(.012,.008,.010),MAT["eye_white"],"head",16,8)
curve("Upper_Eyelid",[(-.205,-.31,2.57),(-.12,-.342,2.602),(0,-.35,2.608),(.12,-.342,2.602),(.205,-.31,2.57)],.022,MAT["skin_shadow"],"head")
curve("Lower_Eyelid",[(-.19,-.314,2.545),(-.10,-.34,2.522),(0,-.345,2.518),(.10,-.34,2.522),(.19,-.314,2.545)],.012,MAT["skin_light"],"head")
curve("Heavy_Brow",[(-.22,-.27,2.65),(-.12,-.31,2.68),(0,-.32,2.665),(.12,-.31,2.68),(.22,-.27,2.65)],.035,MAT["skin_shadow"],"head")

# Mouth, teeth and chin folds
sphere("Mouth_Opening",(0,-.294,2.365),(.17,.027,.052),MAT["black"],"head",32,16)
curve("Upper_Mouth_Line",[(-.18,-.286,2.40),(-.09,-.315,2.416),(0,-.32,2.414),(.09,-.315,2.416),(.18,-.286,2.40)],.018,MAT["skin_shadow"],"head")
for i in range(7):
    x=-.12+i*.04
    cube("Tooth_%02d"%i,(x,-.325,2.382),(.027,.018,.027),MAT["tooth"],"head",.006)
curve("Lower_Lip",[(-.14,-.30,2.333),(0,-.326,2.322),(.14,-.30,2.333)],.018,MAT["skin_shadow"],"head")
for i in range(3):
    curve("Chin_Fold_%d"%i,[(-.12+i*.04,-.285,2.29),(-.06+i*.04,-.304,2.275),(0+i*.04,-.285,2.29)],.008,MAT["skin_shadow"],"head")

# Brown lava freckles above the eye and small cheek scars
for i,(x,z,s) in enumerate([(-.22,2.70,.035),(-.15,2.72,.026),(-.06,2.70,.030),(.08,2.71,.034),(.18,2.69,.028),(.25,2.66,.024)]):
    sphere("Lava_Freckle_%02d"%i,(x,-.246,z),(s,.012,s*.75),MAT["lava_rock"],"head",16,10)
for i,x in enumerate([-.16,-.08,.09,.17]):
    curve("Face_Scar_%d"%i,[(x,-.255,2.47),(x+.018,-.278,2.445),(x+.03,-.27,2.425)],.006,MAT["skin_shadow"],"head")

# Ears and characteristic plugs
for sign, side in [(-1,"L"),(1,"R")]:
    sphere("Ear_"+side,(sign*.324,-.015,2.54),(.105,.105,.15),MAT["skin_shadow"],"head",16,10)
    cube("Ear_Plug_"+side,(sign*.385,-.035,2.55),(.12,.17,.22),MAT["lava_rock"],"head",.025,rot=(0,0,sign*-.10))
    cube("Plug_Face_"+side,(sign*.405,-.125,2.55),(.045,.018,.16),MAT["lava_rock_light"],"head",.012)

# Volcano cap: open hollow crater, rough outer rim and glowing core
profiles=[
 (2.745,.205,.185,.005),(2.79,.265,.225,.005),(2.86,.305,.25,.006),
 (2.94,.292,.245,.008),(3.015,.275,.232,.012),(3.075,.305,.255,.014),
 (3.105,.325,.272,.016),(3.105,.235,.194,.016),(3.035,.205,.168,.014),
 (2.965,.155,.132,.012),(2.925,.075,.066,.01),(2.918,.018,.016,.01)
]
cap=ring_mesh("Volcanic_Crater_Crown",profiles,MAT["lava_rock"],"rim",40,{6:MAT["lava_rock_light"],7:MAT["crater_dark"],8:MAT["crater_dark"],9:MAT["crater_dark"],10:MAT["crater_dark"]},.026)
sphere("Crater_Lava_Core",(0,.01,2.938),(.105,.09,.025),MAT["lava"],"lava",20,12)
sphere("Crater_Hotspot",(0,-.025,2.95),(.045,.035,.012),MAT["lava_hot"],"lava",16,10)
# irregular basalt facets on the cap
for i in range(18):
    a=2*math.pi*i/18
    z=random.uniform(2.82,3.015)
    r=random.uniform(.27,.30)
    x=math.cos(a)*r; y=math.sin(a)*r*.82
    sphere("Basalt_Facet_%02d"%i,(x,y,z),(.045,.025,.05),MAT["lava_rock_light"] if i%4==0 else MAT["lava_rock"],"rim",12,8,rot=(random.uniform(-.3,.3),random.uniform(-.3,.3),a))
# tiny lava fissures, restrained
for i in range(5):
    a=2*math.pi*i/5+.3
    x=math.cos(a)*.292; y=math.sin(a)*.244
    curve("Crater_Fissure_%d"%i,[(x,y,2.86),(x*1.03,y*1.03,2.90),(x*.98,y*.98,2.94)],.006,MAT["lava"],"lava")

# White scarf: padded shoulder ring plus raised side/back wrap
torus("Scarf_Main_Roll",(0,.055,2.045),.435,.125,MAT["collar"],"scarf")
torus("Scarf_Upper_Fold",(0,.075,2.115),.405,.085,MAT["collar_light"],"scarf")
# Puffy irregular segments concentrated on the sides and back; keep the face open
for i in range(16):
    a=2*math.pi*i/16
    x=.435*math.cos(a); y=.055+.435*math.sin(a)
    if y < -.16 and abs(x) < .34:
        continue
    z=2.055+.035*math.sin(a*3)
    sphere("Scarf_Puff_%02d"%i,(x,y,z),(.105,.12,.12),MAT["collar_light"] if i%3==0 else MAT["collar"],"scarf",20,12,rot=(0,.18*math.sin(a),a))
# High scarf rises behind the head, leaving the face clear
curve("Scarf_Back_Rise",[(-.37,-.02,2.14),(-.46,.04,2.34),(-.34,.16,2.51),(0,.20,2.57),(.34,.16,2.51),(.46,.04,2.34),(.37,-.02,2.14)],.13,MAT["collar"],"scarf")
curve("Scarf_Lower_Fold",[(-.30,-.27,2.04),(-.16,-.39,2.00),(0,-.42,2.00),(.16,-.39,2.00),(.30,-.27,2.04)],.045,MAT["collar_light"],"scarf")
cube("Scarf_Dark_Clasp",(0,-.435,1.98),(.095,.045,.13),MAT["black"],"scarf",.014)
for i in range(4):
    curve("Clasp_Rib_%d"%i,[(-.032+i*.021,-.462,2.04),(-.032+i*.021,-.462,1.92)],.005,MAT["pants_light"],"scarf")

# Yellow-green poncho: front split panels, side and back cloth
surface_panel("Poncho_Front_Left",-.56,-.018,2.15,1.49,-.315,MAT["cloak"],"cloak_l",-1)
surface_panel("Poncho_Front_Right",.018,.56,2.15,1.49,-.315,MAT["cloak"],"cloak_r",1)
surface_panel("Poncho_Back",-.55,.55,2.15,1.53,.245,MAT["cloak_shadow"],"body",2)
# Shoulder cap over upper arms
sphere("Poncho_Shoulder_L",(-.38,0,2.12),(.25,.32,.18),MAT["cloak"],"cloak_l")
sphere("Poncho_Shoulder_R",(.38,0,2.12),(.25,.32,.18),MAT["cloak"],"cloak_r")
# Black hem trim and central split seam
curve("Poncho_Hem_Left",[(-.57,-.32,1.51),(-.40,-.35,1.48),(-.20,-.35,1.49),(-.018,-.34,1.52)],.035,MAT["black"],"cloak_l")
curve("Poncho_Hem_Right",[(.018,-.34,1.52),(.20,-.35,1.49),(.40,-.35,1.48),(.57,-.32,1.51)],.035,MAT["black"],"cloak_r")
curve("Poncho_Center_Seam",[(0,-.36,2.08),(0,-.36,1.82),(0,-.36,1.50)],.018,MAT["black"],"body")
# Cloth fold lines
for s in [-1,1]:
    for j in range(3):
        x0=s*(.10+j*.12)
        curve("Poncho_Fold_%s_%d"%(s,j),[(x0,-.352,2.08),(x0+s*.035,-.37,1.82),(x0+s*.045,-.36,1.56)],.008,MAT["cloak_shadow"],"cloak_l" if s<0 else "cloak_r")
# Black irregular markings on front and back, placed as flattened decals
front_spots=[
 (-.43,1.98,.065,.09),(-.29,1.83,.045,.06),(-.48,1.68,.04,.055),
 (-.19,1.72,.065,.08),(-.34,1.55,.055,.07),(-.08,1.92,.035,.05),
 (.42,1.99,.07,.08),(.28,1.82,.05,.07),(.48,1.67,.04,.06),
 (.18,1.72,.07,.09),(.36,1.55,.06,.08),(.08,1.96,.035,.05),
 (-.52,2.13,.035,.05),(.52,2.12,.04,.055)
]
for i,(x,z,sx,sz) in enumerate(front_spots):
    y=-.362 + .012*math.sin(i*2)
    ico("Cloak_Soot_Spot_%02d"%i,(x,y,z),(sx,.012,sz),MAT["spot"],"cloak_l" if x<0 else "cloak_r",1,rot=(0,random.uniform(-.18,.18),random.uniform(-.4,.4)))
for i in range(16):
    a=2*math.pi*i/16
    x=.49*math.cos(a); y=.26*math.sin(a)+.245
    z=random.uniform(1.62,2.10)
    ico("Back_Soot_Spot_%02d"%i,(x,y,z),(.05,.012,random.uniform(.045,.08)),MAT["spot"],"body",1,rot=(0,random.uniform(-.2,.2),random.uniform(-.5,.5)))

# Arms emerge below the poncho; thin ash-blue limbs and long fingers
for sign, side in [(-1,"L"),(1,"R")]:
    bone_up="arm_l" if sign<0 else "arm_r"
    bone_fore="forearm_l" if sign<0 else "forearm_r"
    bone_hand="hand_l" if sign<0 else "hand_r"
    shoulder=(sign*.48,-.005,1.99)
    elbow=(sign*.59,-.035,1.57)
    wrist=(sign*.69,-.075,1.12)
    sphere("Shoulder_Joint_"+side,shoulder,(.13,.13,.14),MAT["skin"],"body")
    between("Upper_Arm_"+side,shoulder,elbow,.095,.075,MAT["skin"],bone_up)
    sphere("Elbow_"+side,elbow,(.078,.075,.078),MAT["skin"],bone_up)
    between("Forearm_"+side,elbow,wrist,.073,.047,MAT["skin"],bone_fore)
    sphere("Wrist_"+side,wrist,(.052,.05,.06),MAT["skin_light"],bone_fore)
    palm=(sign*.705,-.10,1.00)
    sphere("Palm_"+side,palm,(.075,.045,.105),MAT["skin"],bone_hand,24,16,rot=(0,0,sign*.08))
    # Four long fingers, slightly spread; thumbs point outward
    for fi in range(4):
        fx=sign*.705 + (fi-1.5)*.043
        start=(fx,-.105,.96)
        mid=(fx+(fi-1.5)*.012,-.115,.86-random.uniform(0,.025))
        end=(mid[0]+(fi-1.5)*.008,-.12,.79-random.uniform(0,.035))
        between("Finger_%s_%d_A"%(side,fi),start,mid,.018,.014,MAT["skin"],bone_hand,10)
        between("Finger_%s_%d_B"%(side,fi),mid,end,.014,.009,MAT["skin_light"],bone_hand,10)
        sphere("FingerTip_%s_%d"%(side,fi),end,(.010,.010,.012),MAT["skin"],bone_hand,12,8)
    thumb_start=(sign*.64,-.10,1.02)
    thumb_mid=(sign*.59,-.12,.94)
    thumb_end=(sign*.57,-.13,.88)
    between("Thumb_%s_A"%side,thumb_start,thumb_mid,.022,.017,MAT["skin"],bone_hand,10)
    between("Thumb_%s_B"%side,thumb_mid,thumb_end,.017,.010,MAT["skin_light"],bone_hand,10)

# Baggy charcoal trousers: two broad, sagging legs with sculpted folds
for sign, side in [(-1,"L"),(1,"R")]:
    x=sign*.235
    prof=[
      (1.52,.265,.255,0.0),(1.40,.32,.29,.005),(1.18,.34,.31,.015),
      (.96,.31,.29,.018),(.76,.255,.245,.012),(.58,.17,.18,.0)
    ]
    legprof=[(z,rx,ry,cy) for z,rx,ry,cy in prof]
    leg=ring_mesh("Hakama_Leg_"+side,[(z,rx,ry,cy) for z,rx,ry,cy in legprof],MAT["pants"],"skirt",24,noise=.006)
    # shift all vertices toward side
    for v in leg.data.vertices: v.co.x += x
    # pleat channels on the front surface
    for j in range(4):
        px=x+(j-1.5)*.105
        curve("Trouser_Pleat_%s_%d"%(side,j),[(px,-.276,1.40),(px+(j-1.5)*.012,-.315,1.10),(px+(j-1.5)*.02,-.26,.78)],.009,MAT["pants_light"],"skirt")
    sphere("Knee_Fold_"+side,(x,-.02,.67),(.19,.20,.14),MAT["pants"],"leg_l" if sign<0 else "leg_r")

# Waist wrap
torus("Dark_Waist_Wrap",(0,0,1.48),.31,.095,MAT["black"],"body")
curve("Waist_Fold_Front",[(-.34,-.24,1.44),(-.15,-.31,1.39),(0,-.32,1.41),(.18,-.31,1.39),(.34,-.24,1.44)],.025,MAT["pants_light"],"body")

# Narrow lower legs and brown boots with red soles
for sign, side in [(-1,"L"),(1,"R")]:
    x=sign*.285
    between("Shin_"+side,(x,.005,.68),(x,-.01,.22),.075,.052,MAT["boot"],"lower_leg_l" if sign<0 else "lower_leg_r",16)
    sphere("Ankle_"+side,(x,-.015,.23),(.07,.08,.08),MAT["boot_light"],"lower_leg_l" if sign<0 else "lower_leg_r")
    # boot shaft and forward toe
    between("Boot_Shaft_"+side,(x,.0,.27),(x,-.02,.12),.095,.10,MAT["boot"],"foot_l" if sign<0 else "foot_r",16)
    sphere("Boot_Toe_"+side,(x,-.18,.095),(.13,.25,.085),MAT["boot_light"],"foot_l" if sign<0 else "foot_r",24,16,rot=(0,0,sign*.02))
    sphere("Boot_Sole_"+side,(x,-.13,.035),(.145,.29,.035),MAT["sole"],"foot_l" if sign<0 else "foot_r",24,12)
    cube("Boot_Heel_"+side,(x,.045,.075),(.13,.16,.08),MAT["boot"],"foot_l" if sign<0 else "foot_r",.025)
    curve("Boot_Stitch_"+side,[(x-.065,-.20,.14),(x,-.27,.15),(x+.065,-.20,.14)],.006,MAT["boot"],"foot_l" if sign<0 else "foot_r")

# One packed, embedded atlas: the Minecraft importer needs real image data,
# not only glTF material colour factors. Every face samples its material tile.
from array import array
def build_material_atlas():
    mats=list(MAT.values())
    size=512; cols=8; cell=size//cols; pad=5
    img=bpy.data.images.new("Jogo_Material_Atlas",width=size,height=size,alpha=True)
    img.colorspace_settings.name="sRGB"
    px=array("f",[0.0])*(size*size*4)
    for y in range(size):
        row=y//cell; ly=y%cell
        for x in range(size):
            col=x//cell; lx=x%cell
            idx=row*cols+col
            if idx>=len(mats):
                continue
            base=mats[idx].diffuse_color
            edge=min(lx,ly,cell-1-lx,cell-1-ly)
            shade=.78 if edge<pad else (.92+.10*(ly/(cell-1))+.025*math.sin(lx*.31+ly*.19))
            off=(y*size+x)*4
            px[off]=max(0,min(1,base[0]*shade))
            px[off+1]=max(0,min(1,base[1]*shade))
            px[off+2]=max(0,min(1,base[2]*shade))
            px[off+3]=1.0
    img.pixels.foreach_set(px)
    img.filepath_raw=os.path.join(OUT,"Jogo_Material_Atlas.png")
    img.file_format="PNG"
    img.save()
    index={m.name:i for i,m in enumerate(mats)}
    for m in mats:
        nodes=m.node_tree.nodes
        bsdf=nodes.get("Principled BSDF")
        tex=nodes.new("ShaderNodeTexImage")
        tex.name="Jogo packed atlas"
        tex.label="Jogo material atlas"
        tex.image=img
        tex.interpolation="Closest"
        tex.extension="EXTEND"
        tex.location=(-420,220)
        m.node_tree.links.new(tex.outputs["Color"],bsdf.inputs["Base Color"])
    for obj in [o for o in MODEL.objects if o.type=="MESH"]:
        mesh=obj.data
        uv=mesh.uv_layers.active or mesh.uv_layers.new(name="UVMap")
        for poly in mesh.polygons:
            mat=mesh.materials[poly.material_index] if poly.material_index<len(mesh.materials) else None
            mi=index.get(mat.name,0) if mat else 0
            col=mi%cols; row=mi//cols
            u0=(col*cell+pad)/size; v0=(row*cell+pad)/size
            span=(cell-2*pad)/size
            coords=[mesh.vertices[mesh.loops[li].vertex_index].co for li in poly.loop_indices]
            n=poly.normal
            if abs(n.z)>=abs(n.x) and abs(n.z)>=abs(n.y): axes=(0,1)
            elif abs(n.x)>=abs(n.y): axes=(1,2)
            else: axes=(0,2)
            aa=[co[axes[0]] for co in coords]; bb=[co[axes[1]] for co in coords]
            amin,amax=min(aa),max(aa); bmin,bmax=min(bb),max(bb)
            da=max(amax-amin,1e-6); db=max(bmax-bmin,1e-6)
            for li,co in zip(poly.loop_indices,coords):
                uu=(co[axes[0]]-amin)/da
                vv=(co[axes[1]]-bmin)/db
                uv.data[li].uv=(u0+uu*span,v0+vv*span)
    img.pack()
    return img
JOGO_ATLAS=build_material_atlas()

# Rig: weighted per-part groups preserve the existing GeckoLib bone names
ARM = make_armature()
for obj in list(MODEL.objects):
    if obj.type != "MESH":
        continue
    bone=obj.get("jogo_bone","body")
    if bone not in ARM.data.bones:
        bone="body"
    vg=obj.vertex_groups.new(name=bone)
    if len(obj.data.vertices):
        vg.add([v.index for v in obj.data.vertices],1.0,"REPLACE")
    mod=obj.modifiers.new("Jogo Armature","ARMATURE")
    mod.object=ARM
    obj.parent=ARM

# Simple studio stage (not exported)
def stage_mat():
    return material("Stage | charcoal",(.018,.022,.030),.92)
bpy.ops.mesh.primitive_plane_add(size=200, location=(0,0,-.012))
floor=bpy.context.object; floor.name="Stage_Floor"; move_to(floor,STAGE); floor.data.materials.append(stage_mat())
# World and lights
scene=bpy.context.scene
scene.render.engine="BLENDER_EEVEE_NEXT"
scene.eevee.taa_render_samples=64
scene.render.resolution_x=1400
scene.render.resolution_y=1700
scene.render.resolution_percentage=100
scene.render.image_settings.file_format="PNG"
scene.render.film_transparent=False
scene.view_settings.view_transform="AgX"
world=bpy.data.worlds.new("Jogo Studio World") if not bpy.data.worlds else bpy.data.worlds[0]
scene.world=world; world.use_nodes=True
world.node_tree.nodes["Background"].inputs["Color"].default_value=(.028,.034,.045,1)
world.node_tree.nodes["Background"].inputs["Strength"].default_value=.35

def area_light(name, loc, power, color, size, target=(0,0,1.55)):
    data=bpy.data.lights.new(name,"AREA"); data.energy=power; data.color=color; data.shape="DISK"; data.size=size
    o=bpy.data.objects.new(name,data); STAGE.objects.link(o); o.location=loc
    o.rotation_euler=(Vector(target)-o.location).to_track_quat("-Z","Y").to_euler()
    return o
area_light("Key_Light",(-4,-5,6),900,(1.0,.78,.58),4.0)
area_light("Fill_Light",(4,-3,3.3),620,(.55,.72,1.0),3.2)
area_light("Rim_Light",(1.5,3.2,5.2),1100,(1.0,.28,.08),3.0)
area_light("Top_Light",(-1,0,6.5),500,(1.0,.9,.72),2.5)

def look_at(obj, target):
    obj.rotation_euler=(Vector(target)-obj.location).to_track_quat("-Z","Y").to_euler()

def render_camera(name, loc, target, ortho=3.85):
    data=bpy.data.cameras.new(name); cam=bpy.data.objects.new(name,data); STAGE.objects.link(cam)
    cam.location=loc; look_at(cam,target); data.type="ORTHO"; data.ortho_scale=ortho
    scene.camera=cam
    scene.render.filepath=os.path.join(OUT,name+".png")
    bpy.ops.render.render(write_still=True)
    return cam

# Select model only for GLB export
bpy.ops.object.select_all(action="DESELECT")
for obj in MODEL.objects:
    obj.select_set(True)
ARM.select_set(True)
bpy.context.view_layer.objects.active=ARM

# Pack textures/material data and save the editable source
scene.frame_start=1; scene.frame_end=48
bpy.ops.wm.save_as_mainfile(filepath=os.path.join(OUT,"Jogo.blend"))
bpy.ops.export_scene.gltf(
    filepath=os.path.join(OUT,"Jogo.glb"),
    export_format="GLB",
    use_selection=True,
    export_apply=False,
    export_skins=True,
    export_animations=False,
    export_materials="EXPORT",
    export_texcoords=True,
    export_normals=True,
    export_cameras=False,
    export_lights=False
)

# Render references
bpy.ops.object.select_all(action="DESELECT")
for obj in list(MODEL.objects)+list(STAGE.objects):
    obj.hide_set(False)
render_camera("Jogo_Front",(0,-8,2.0),(0,0,1.55),3.65)
render_camera("Jogo_ThreeQuarter",(4.0,-7.0,3.0),(0,0,1.55),3.85)
render_camera("Jogo_Back",(0,8,2.0),(0,0,1.55),3.65)

# Report and scene stats
mesh_objects=[o for o in MODEL.objects if o.type=="MESH"]
report={
 "blender_version":bpy.app.version_string,
 "model":"Jogo",
 "height_blender_units":3.105,
 "mesh_objects":len(mesh_objects),
 "vertices":sum(len(o.data.vertices) for o in mesh_objects),
 "faces":sum(len(o.data.polygons) for o in mesh_objects),
 "bones":len(ARM.data.bones),
 "materials":len({m.name for o in mesh_objects for m in o.data.materials if m}),
 "source":"art/jogo-blender/Jogo.blend",
 "export":"art/jogo-blender/Jogo.glb",
 "texture_atlas":"art/jogo-blender/Jogo_Material_Atlas.png",
 "note":"Full-body stylized Jogo model with packed material atlas, volcanic crater, single eye, padded scarf, spotted poncho, baggy trousers and weighted rig. Existing game model remains untouched."
}
with open(os.path.join(OUT,"model_report.json"),"w",encoding="utf-8") as f: json.dump(report,f,indent=2)
bpy.ops.wm.save_as_mainfile(filepath=os.path.join(OUT,"Jogo.blend"))
print("JOGO_BLENDER_BUILD_OK")
print(json.dumps(report,indent=2))
