"""Export test for Milestone 5: size, load on the phone, and whether the app's own code still drives the character correctly.   m5_glb_test.py MILESTONE_DIR SIZE(1024|2048) [--keep FILE.glb]
The GLB is thrown away afterwards; the real test GLB for the phone is Milestone 6."""
import sys, os, json, math, struct, tempfile, shutil
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import numpy as np
D = os.path.abspath(sys.argv[1]); SIZE = int(sys.argv[2]); HERE = os.path.dirname(os.path.abspath(__file__)); ROOT = os.path.dirname(HERE); V12H = 1.9075
exec('class Glb:' + open(f'{HERE}/m4_glb_test.py').read().split('\nclass Glb:')[1].split('\ndef bend(')[0])      # the small glTF reader and the copy of the app's bone code from Milestone 4
import bpy, m4_rig as rg, m3_face as mf, m5_make as mk
bpy.ops.wm.open_mainfile(filepath=f'{D}/{os.path.basename(D)}.blend'); body, rig = bpy.data.objects['Character'], bpy.data.objects['CreatureRig']; parts = list(bpy.data.collections['M3_Character'].objects) + [bpy.data.objects['Fur_Tufts']]; fixed = ('Eye_L', 'Eye_R', 'Eye_Highlight_L', 'Eye_Highlight_R'); rig.animation_data_clear()
for o in parts:
    if o is not body and o.data.shape_keys: o.data.shape_keys.animation_data_clear()
if SIZE == 1024:
    for k in ('base', 'normal', 'orm'): i = bpy.data.images['creature_' + k]; i.unpack(method='REMOVE') if i.packed_file else None; i.filepath = f'{D}/textures/creature_{k}_{512 if k == "orm" else 1024}.jpg'; i.reload()
J = mk.bones(); co = mk.co; X = co(body.data.vertices); K = {k.name: co(k.data) for k in body.data.shape_keys.key_blocks[1:]}; W = mk.weights(body); t = bpy.data.objects['Fur_Tufts']; TX = co(t.data.vertices); TW = np.zeros((len(TX), len(J))); w_ = mk.weights(t); [TW.__setitem__((slice(None), list(J).index(g.name)), w_[:, g.index]) for g in t.vertex_groups]; TK = {k.name: co(k.data) for k in t.data.shape_keys.key_blocks[1:]}; TK = {k: TK.get(k, TX) for k in K}; SC = V12H / X[:, 2].max()
bpy.ops.object.select_all(action='DESELECT'); [o.select_set(True) for o in parts if o.name not in fixed]; bpy.context.view_layer.objects.active = body; bpy.ops.object.join(); eyes = [bpy.data.objects[n] for n in fixed]
for o in [body] + eyes: o.parent = None
for o in [rig, body] + eyes: o.scale = (SC,) * 3
bpy.ops.object.select_all(action='DESELECT'); [o.select_set(True) for o in [rig, body] + eyes]; bpy.context.view_layer.objects.active = rig; bpy.ops.object.transform_apply(location=False, rotation=False, scale=True)
for o in [body] + eyes: o.parent = rig
tmp = tempfile.mkdtemp(); path = f'{tmp}/t.glb'; bpy.ops.export_scene.gltf(filepath=path, use_selection=True, export_format='GLB', export_image_format='AUTO', export_morph=True, export_morph_normal=True, export_skins=True, export_def_bones=False, export_influence_nb=4, export_animations=False, export_yup=True, export_try_sparse_sk=True); g = Glb(path)
if '--keep' in sys.argv: shutil.copy(path, sys.argv[sys.argv.index('--keep') + 1])
shutil.rmtree(tmp); m = g.g['meshes'][g.N[g.mesh]['mesh']]; names = m['extras']['targetNames']; jn = [g.N[i]['name'] for i in g.g['skins'][0]['joints']]; prim = [p for i in g.all for p in g.g['meshes'][g.N[i]['mesh']]['primitives']]; acc = g.g['accessors']; bv = g.g['bufferViews']
from scipy.spatial import cKDTree
y2 = lambda v: np.stack([v[:, 0], v[:, 2], -v[:, 1]], 1); rest = g.verts(g.mesh); A = np.vstack([X, TX]); kd = cKDTree(y2(A * SC)); d0, _ = kd.query(rest); sk = d0 < 1e-5; near = kd.query_ball_point(rest[sk], 2e-5); err = {}
for mode in ('walk', 'climb'):
    for i, e in zip((0, 1, 2, 3, 5, 6), ('viseme_A', 'viseme_E', 'viseme_I', 'viseme_O', 'viseme_U', 'angry') if mode == 'walk' else ('happy', 'sad', 'eyes_closed', 'surprised', 'viseme_A', 'neutral')):
        ph = 2 * math.pi * i / 8; GG, O = rg.solve(J, rg.app_pose(mode, ph, 1 / SC)); w = dict(mf.FULL[e], Ear_Twitch_L=.7); mix = lambda B, KK: B + sum(a * (KK[k] - B) for k, a in w.items()); Y = y2(np.vstack([rg.skin(mix(X, K), J, W, GG, O), rg.skin(mix(TX, TK), J, TW, GG, O)]) * SC); v = g.verts(g.mesh, app(g, mode, ph), [w.get(k, 0) for k in names])[sk]; err[f'{mode}_{i}+{e}'] = max(min(float(np.linalg.norm(v[i_] - Y[j])) for j in near[i_]) for i_ in range(0, len(v), 2)) / V12H
nv = sum(acc[p['attributes']['POSITION']]['count'] for p in prim); mv = sum(acc[p['attributes']['POSITION']]['count'] * len(p.get('targets', [])) for p in prim); img = {}
from PIL import Image; import io
for i in g.g['images']: b = bv[i['bufferView']]; raw = g.bin[b.get('byteOffset', 0):b.get('byteOffset', 0) + b['byteLength']]; s = Image.open(io.BytesIO(raw)).size; img[i['name']] = dict(pixels=list(s), file_kb=round(len(raw) / 1000), phone_memory_mb=round(s[0] * s[1] * 4 * 4 / 3 / 1e6, 1))
out = dict(texture_size=SIZE, glb_mb=round(g.size / 1e6, 2), of_which_textures_mb=round(sum(v['file_kb'] for v in img.values()) / 1000, 2), textures=img, texture_memory_on_phone_mb=round(sum(v['phone_memory_mb'] for v in img.values()), 1), triangles=sum(acc[p['indices']]['count'] // 3 for p in prim), vertices=nv, geometry_memory_on_phone_mb_estimate=round((nv * 60 + mv * 24) / 1e6, 1), draw_calls=len(prim), materials=[x['name'] for x in g.g['materials']], transparent_materials=sum(x.get('alphaMode', 'OPAQUE') != 'OPAQUE' for x in g.g['materials']), bones=len(jn), all_v12_bones_found=all(b in jn for b in rg.V12), morph_mesh_node=g.N[g.mesh]['name'], sliders=len(names), slider_order_unchanged=names == mf.KEYS, max_bones_per_vertex=4 if all('JOINTS_1' not in p['attributes'] for p in prim) else 8, app_code_on_glb=dict(points_compared=int(sk.sum()), largest_error=max(err.values()), combinations=list(err)), extensions=g.g.get('extensionsUsed', []))
json.dump(out, open(f'{D}/source/glb_{SIZE}.json', 'w'), indent=1); print(json.dumps(out))
