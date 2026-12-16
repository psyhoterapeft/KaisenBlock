"""Export the editable Blender shrine for the domain renderer.

Run blender -b -P tools/models/malevolent_shrine.py from the project root.
Only the export copy is simplified. Mandible vertices retain pavilion-local coordinates.
"""
import json
import struct
from pathlib import Path

import bpy
import numpy as np
from mathutils import Vector
from mathutils.bvhtree import BVHTree

ROOT = Path(__file__).resolve().parents[2]
SOURCE = ROOT / "art/malevolent-shrine/Malevolent-Shrine.blend"
RES = ROOT / "src/client/resources/assets/cursedtech"
ASSET = RES / "models/domain/malevolent_shrine.glb"
ATLAS = RES / "textures/effect/shrine_surfaces.png"
# Atlas cells in reading order. The material prefix is stable across finish variants.
CELLS = {"Kawara":0, "Hashira":1, "Hinoki":1, "Kanagu":2, "Bone":3, "Enamel":3,
         "Horn":4, "Maw":5, "Basalt":6, "Hollows":7, "Shimenawa":1, "Shide":3}


def read_geometry(obj, graph):
    mod = obj.modifiers.new("Domain distance mesh", 'DECIMATE')
    mod.ratio = .075 if "cranium" in obj.name or "bank |" in obj.name else .19
    graph.update()
    evaluated = obj.evaluated_get(graph)
    mesh = evaluated.to_mesh()
    mesh.calc_loop_triangles()
    positions = np.array([tuple(obj.matrix_world @ v.co) for v in mesh.vertices])
    normals = np.array([tuple(t.normal) for t in mesh.loop_triangles])
    triangles = np.array([tuple(t.vertices) for t in mesh.loop_triangles])
    material = [mesh.materials[t.material_index] for t in mesh.loop_triangles]
    evaluated.to_mesh_clear()
    return positions, triangles, normals, material


def pack_mesh(parts, bvh, materials):
    coords, colors, texcoords, indices = [], [], [], []
    offset = 0
    for positions, triangles, normals, slots in parts:
        # Split at material and projection seams. Retain the surface normal for baked relief.
        face_mats = np.array([materials.index(m) for m in slots])
        axis = np.abs(normals).argmax(axis=1)
        keys = np.stack((triangles, np.repeat(face_mats[:,None],3,axis=1),
                         np.repeat(axis[:,None],3,axis=1)),axis=-1)
        keys, inverse = np.unique(keys.reshape(-1,3),axis=0,return_inverse=True)
        inverse = inverse.ravel()
        ids, mats, axis = keys.T
        p = positions[ids]
        n = np.zeros_like(p)
        np.add.at(n,inverse,np.repeat(normals,3,axis=0))
        n /= np.maximum(np.linalg.norm(n,axis=1)[:,None],1.e-8)
        # Two-sided shells (particularly the roof) receive light on the exposed side.
        center = np.array([0,0,3])
        outward = np.sum(n*(p-center),axis=1)
        n[outward<0] *= -1
        light = np.clip(n @ np.array([-.40,-.48,.78]),0,1)
        visibility = np.ones(len(p))
        for i,(point,normal) in enumerate(zip(p,n)):
            start = Vector(point+.025*normal)
            for direction in [(-.44,-.58,.68),(.54,.23,.81),(0,0,1)]:
                if bvh.ray_cast(start,Vector(direction),2.1)[0] is not None:
                    visibility[i] -= .105
        base, cells = [], []
        for material in materials:
            ramp = next(node.color_ramp for node in material.node_tree.nodes if node.type=='VALTORGB')
            base.append(ramp.evaluate(.54)[:3])
            cells.append(CELLS[material.name.split(" |")[0]])
        # Store linear paint, decoded to sRGB by ShrineGeometry.read.
        rgb = np.asarray(base)[mats]*((.65+.65*light)*visibility)[:,None]
        rgba = np.column_stack((np.clip(rgb,0,1),np.ones(len(p))))
        cell = np.asarray(cells)[mats]
        x,y,z = p.T
        u = np.where(axis==0,y,x)
        v = np.where(axis==2,y,-z)
        uv = np.column_stack(((cell%4+.03+.94*(u+7)/14)/4,
                              (cell//4+.03+.94*(v+10)/17)/2))
        coords.append(np.column_stack((x,z,-y)))
        colors.append(rgba)
        texcoords.append(uv)
        indices.append(inverse+offset)
        offset += len(p)
    return tuple(np.concatenate(a) for a in (coords,colors,texcoords,indices))


def export(parts):

    blob = bytearray()
    views, access, nodes, meshes = [], [], [], []
    def accessor(values,dtype,component,kind,**props):
        while len(blob)%4: blob.append(0)
        data=np.asarray(values,dtype=dtype)
        views.append(dict(buffer=0,byteOffset=len(blob),byteLength=data.nbytes))
        blob.extend(data.tobytes())
        access.append(dict(bufferView=len(views)-1,componentType=component,count=len(data),type=kind,**props))
        return len(access)-1
    for name,(xyz,rgba,uv,indices) in parts.items():
        p=accessor(xyz,'<f4',5126,'VEC3',min=xyz.min(0).tolist(),max=xyz.max(0).tolist())
        c=accessor(np.rint(rgba*65535),'<u2',5123,'VEC4',normalized=True)
        tex=accessor(uv,'<f4',5126,'VEC2')
        ix=accessor(indices,'<u4',5125,'SCALAR')
        nodes.append(dict(mesh=len(meshes),name=name))
        meshes.append(dict(name=name,primitives=[dict(attributes=dict(POSITION=p,COLOR_0=c,TEXCOORD_0=tex),indices=ix,material=0)]))
    png=ATLAS.read_bytes()
    views.append(dict(buffer=0,byteOffset=len(blob),byteLength=len(png)))
    blob.extend(png)
    blob.extend(b'\0'*(-len(blob)%4))
    doc=dict(asset=dict(version="2.0",generator="Cursed Techniques shrine workshop"),scene=0,
             scenes=[dict(nodes=list(range(len(nodes))))],nodes=nodes,meshes=meshes,
             materials=[dict(doubleSided=True,pbrMetallicRoughness=dict(baseColorTexture=dict(index=0),metallicFactor=0),
                             extensions=dict(KHR_materials_unlit={}))],
             textures=[dict(source=0)],images=[dict(bufferView=len(views)-1,mimeType="image/png")],
             extensionsUsed=["KHR_materials_unlit"],buffers=[dict(byteLength=len(blob))],bufferViews=views,accessors=access)
    js=json.dumps(doc,separators=(',',':')).encode()
    js+=b' '*(-len(js)%4)
    result=struct.pack('<4sII',b'glTF',2,28+len(js)+len(blob))+struct.pack('<I4s',len(js),b'JSON')+js
    ASSET.parent.mkdir(parents=True,exist_ok=True)
    ASSET.write_bytes(result+struct.pack('<I4s',len(blob),b'BIN\0')+blob)


if __name__ == "__main__":
    bpy.ops.wm.open_mainfile(filepath=str(SOURCE))
    graph = bpy.context.evaluated_depsgraph_get()
    geometry = {"Pavilion": [], "Mandible": []}
    vertices, faces = [], []
    for obj in bpy.context.scene.objects:
        if obj.type != 'MESH' or obj.name == 'Review ground':
            continue
        mesh = read_geometry(obj, graph)
        positions, triangles, normals, slots = mesh
        faces.extend((triangles+len(vertices)).tolist())
        vertices.extend(positions.tolist())
        geometry["Mandible" if obj.name == "Mandible" else "Pavilion"].append(mesh)
    assert len(geometry["Mandible"]) == 1 and geometry["Pavilion"]
    bvh = BVHTree.FromPolygons(vertices,faces,all_triangles=True)
    materials = list(dict.fromkeys(m for parts in geometry.values() for part in parts for m in part[3]))
    export({name: pack_mesh(parts,bvh,materials) for name,parts in geometry.items()})
    print("Exported", len(faces), "triangles to", ASSET)

