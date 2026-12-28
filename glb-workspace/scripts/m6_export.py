"""Plain export of the approved M5 character for Milestone 6 (reads M5_fur_v1, never writes there).   m6_export.py OUT.glb
Same steps as the M5 export test, but with full slider tables and with the surface directions (tangents) the fur relief was baked for."""
import sys, os
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import bpy
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__))); D = f'{ROOT}/milestones/M5_fur_v1'; V12H = 1.9075; FIXED = ('Eye_L', 'Eye_R', 'Eye_Highlight_L', 'Eye_Highlight_R')
bpy.ops.wm.open_mainfile(filepath=f'{D}/M5_fur_v1.blend'); body, rig = bpy.data.objects['Character'], bpy.data.objects['CreatureRig']; parts = list(bpy.data.collections['M3_Character'].objects) + [bpy.data.objects['Fur_Tufts']]; rig.animation_data_clear()
for o in parts:
    if o is not body and o.data.shape_keys: o.data.shape_keys.animation_data_clear()
for k in ('base', 'normal', 'orm'):
    i = bpy.data.images['creature_' + k]; i.unpack(method='REMOVE') if i.packed_file else None; i.filepath = f'{D}/textures/creature_{k}_{512 if k == "orm" else 1024}.jpg'; i.reload()
SC = V12H / max(v.co.z for v in body.data.vertices); sel = lambda os_, act: (bpy.ops.object.select_all(action='DESELECT'), [o.select_set(True) for o in os_], setattr(bpy.context.view_layer.objects, 'active', act))
sel([o for o in parts if o.name not in FIXED], body); bpy.ops.object.join(); eyes = [bpy.data.objects[n] for n in FIXED]
for o in [body] + eyes: o.parent = None
for o in [rig, body] + eyes: o.scale = (SC,) * 3
sel([rig, body] + eyes, rig); bpy.ops.object.transform_apply(location=False, rotation=False, scale=True)
for o in [body] + eyes: o.parent = rig
bpy.ops.export_scene.gltf(filepath=os.path.abspath(sys.argv[1]), use_selection=True, export_format='GLB', export_image_format='AUTO', export_tangents=True, export_morph=True, export_morph_normal=True, export_morph_tangent=False, export_skins=True, export_def_bones=False, export_influence_nb=4, export_animations=False, export_yup=True, export_try_sparse_sk=False)
