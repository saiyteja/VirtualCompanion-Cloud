"""Does the Milestone 4 rig work the way the Android app drives it?   m4_glb_test.py MILESTONE_DIR [--keep FILE.glb]
Writes a throw-away GLB outside the project, reads it back with a small stand-alone glTF reader, and replays the app's own bone code
(applyBoneOffsetFromRest, applyProceduralMotion, applyClimbingSpineLayer, morph weights) on it and on the v12 GLB the app uses now."""
import sys, os, json, struct, tempfile, math
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import numpy as np
D = os.path.abspath(sys.argv[1]); ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__))); V12H = 1.9075
class Glb:
    def __init__(s, path):
        b = open(path, 'rb').read(); n = struct.unpack('<I', b[12:16])[0]; s.size = len(b); s.g = json.loads(b[20:20 + n]); s.bin = b[28 + n:]; s.N = s.g['nodes']; s.par = {c: i for i, x in enumerate(s.N) for c in x.get('children', [])}; s.ix = {x.get('name', str(i)): i for i, x in enumerate(s.N)}
        s.mesh = next(i for i, x in enumerate(s.N) if 'mesh' in x and s.g['meshes'][x['mesh']]['primitives'][0].get('targets')); s.all = [i for i, x in enumerate(s.N) if 'mesh' in x]
    def acc(s, i):
        a = s.g['accessors'][i]; dt = {5120: 'i1', 5121: 'u1', 5122: '<i2', 5123: '<u2', 5125: '<u4', 5126: '<f4'}; k = {'SCALAR': 1, 'VEC2': 2, 'VEC3': 3, 'VEC4': 4, 'MAT4': 16}[a['type']]
        def rd(bv, off, ct, n, k): v = s.g['bufferViews'][bv]; t = np.dtype(dt[ct]); o = v.get('byteOffset', 0) + off; st = v.get('byteStride', t.itemsize * k); return np.stack([np.frombuffer(s.bin, t, n, o + j * t.itemsize) if n == 0 else np.ndarray((n,), t, s.bin, o + j * t.itemsize, (st,)) for j in range(k)], 1).copy()
        r = rd(a['bufferView'], a.get('byteOffset', 0), a['componentType'], a['count'], k).astype('f8') if 'bufferView' in a else np.zeros((a['count'], k))
        if 'sparse' in a: q = a['sparse']; i_ = rd(q['indices']['bufferView'], q['indices'].get('byteOffset', 0), q['indices']['componentType'], q['count'], 1)[:, 0]; r[i_] = rd(q['values']['bufferView'], q['values'].get('byteOffset', 0), a['componentType'], q['count'], k)
        return r / {5121: 255., 5123: 65535.}[a['componentType']] if a.get('normalized') else r
    def local(s, i):
        x = s.N[i]; m = np.eye(4); q = x.get('rotation', [0, 0, 0, 1]); a, b, c, w = q; m[:3, :3] = np.array([[1 - 2 * (b * b + c * c), 2 * (a * b - c * w), 2 * (a * c + b * w)], [2 * (a * b + c * w), 1 - 2 * (a * a + c * c), 2 * (b * c - a * w)], [2 * (a * c - b * w), 2 * (b * c + a * w), 1 - 2 * (a * a + b * b)]]) * np.array(x.get('scale', [1, 1, 1])); m[:3, 3] = x.get('translation', [0, 0, 0]); return m
    def world(s, i, L): m = L.get(i); m = s.local(i) if m is None else m; return s.world(s.par[i], L) @ m if i in s.par else m
    def verts(s, node, L={}, w=None):      # morph, then skin, as Filament does
        x = s.N[node]; out = []; sk = s.g['skins'][x['skin']]; ibm = s.acc(sk['inverseBindMatrices']).reshape(-1, 4, 4).transpose(0, 2, 1); JM = np.stack([s.world(j, L) @ ibm[k] for k, j in enumerate(sk['joints'])])
        for p in s.g['meshes'][x['mesh']]['primitives']:
            v = s.acc(p['attributes']['POSITION'])
            if w is not None:
                for k, t in zip(w, p.get('targets', [])): v = v + k * s.acc(t['POSITION']) if k else v
            j, q = s.acc(p['attributes']['JOINTS_0']).astype(int), s.acc(p['attributes']['WEIGHTS_0']); out.append(np.einsum('vk,vkij,vj->vi', q, JM[j], np.c_[v, np.ones(len(v))])[:, :3])
        return np.vstack(out)
def turn(ax, d): c, s = math.cos(math.radians(d)), math.sin(math.radians(d)); m = np.eye(4); i, j = [(1, 2), (2, 0), (0, 1)][ax]; m[i, i] = m[j, j] = c; m[i, j] = -s; m[j, i] = s; return m
def app(G, mode, ph):
    """line by line as in filamentRenderer.kt at full blend; returns the changed local matrices"""
    L = {}; wb, cb = (1., 0.) if mode == 'walk' else (0., 1.); ws = cs = math.sin(ph); wc = cc = math.sin(ph + math.pi * .5); lL, lR = max(0., -ws), max(0., ws)
    def off(name, tx=0, ty=0, tz=0, rx=0, ry=0, rz=0): m = G.local(G.ix[name]); t = np.eye(4); t[:3, 3] = tx, ty, tz; L[G.ix[name]] = m @ t @ turn(0, rx) @ turn(1, ry) @ turn(2, rz)
    if cb: L[G.ix['spine']] = G.local(G.ix['spine']) @ turn(0, 12 * cb) @ turn(1, cs * 8 * cb) @ turn(2, cs * 4 * cb)
    off('hips', tx=cs * .042 * cb, ty=abs(ws) * .045 * wb + abs(cs) * .048 * cb, rx=3 * wb + 6 * cb, rz=ws * 3.5 * wb + cs * 5.5 * cb)
    off('thigh.L', rx=ws * 26 * wb + (16 + lL * 30) * cb); off('shin.L', rx=-lL * 28 * wb - lL * 50 * cb); off('paw_foot.L', rx=(lL * 14 - max(0., ws) * 14 * .4) * wb + lL * 22 * cb)
    off('thigh.R', rx=-ws * 26 * wb + (16 + lR * 30) * cb); off('shin.R', rx=-lR * 28 * wb - lR * 50 * cb); off('paw_foot.R', rx=(lR * 14 - max(0., -ws) * 14 * .4) * wb + lR * 22 * cb)
    off('upper_arm.L', rz=-ws * 22 * wb + (-28 - cs * 36) * cb); off('forearm.L', rz=max(0., -ws) * 16 * wb + lL * 36 * cb); off('upper_arm.R', rz=-ws * 22 * wb + (28 - cs * 36) * cb); off('forearm.R', rz=-max(0., ws) * 16 * wb - lR * 36 * cb)
    off('tail_01', ry=ws * 12 * wb + cs * 10 * cb); off('tail_02', ry=wc * 12 * .7 * wb + cc * 10 * .6 * cb); return L
def bend(G, a, b, c, L):      # joint angle a-b-c in degrees, 0 = straight; sign: + when the lower part folds the natural way (knee: heel back, elbow: hand forward/up)
    p = [G.world(G.ix[k], L)[:3, 3] for k in (a, b, c)]; u, v = p[1] - p[0], p[2] - p[1]; u, v = u / np.linalg.norm(u), v / np.linalg.norm(v); H = G.world(G.ix['hips'], L)[:3, :3]; k = H.T @ (v - u * (u @ v)); natural = -k[2] if a.startswith('thigh') else k[2] + k[1] * .5; return round(math.degrees(math.acos(np.clip(u @ v, -1, 1))) * (1 if natural >= 0 else -1), 1)
import bpy, m4_rig as rg, m3_face as mf
bpy.ops.wm.open_mainfile(filepath=f'{D}/{os.path.basename(D)}.blend'); body, rig = bpy.data.objects['Character'], bpy.data.objects['CreatureRig']; parts = [o for o in bpy.data.collections['M3_Character'].objects]; fixed = ('Eye_L', 'Eye_R', 'Eye_Highlight_L', 'Eye_Highlight_R'); rig.animation_data_clear()
for o in parts:
    if o is not body and o.data.shape_keys: o.data.shape_keys.animation_data_clear()
J = {b.name: dict(parent=b.parent.name if b.parent else None, head=np.array(b.head_local), M=np.array(b.matrix_local.to_3x3())) for b in rig.data.bones}; keys = [k.name for k in body.data.shape_keys.key_blocks][1:]; h = max(v.co.z for v in body.data.vertices); SC = V12H / h
W = np.zeros((len(body.data.vertices), len(J))); nm = {g.index: list(J).index(g.name) for g in body.vertex_groups}
for v in body.data.vertices:
    for q in v.groups: W[v.index, nm[q.group]] = q.weight
co = lambda d: np.array([p.co[:] for p in d]); X = co(body.data.vertices); K = {k: co(body.data.shape_keys.key_blocks[k].data) for k in keys}
bpy.ops.object.select_all(action='DESELECT'); [o.select_set(True) for o in parts if o.name not in fixed]; bpy.context.view_layer.objects.active = body; bpy.ops.object.join(); eyes = [bpy.data.objects[n] for n in fixed]
for o in [body] + eyes: o.parent = None
for o in [rig, body] + eyes: o.scale = (SC,) * 3       # the app moves the hips by fixed distances, so the export has v12's height
bpy.ops.object.select_all(action='DESELECT'); [o.select_set(True) for o in [rig, body] + eyes]; bpy.context.view_layer.objects.active = rig; bpy.ops.object.transform_apply(location=False, rotation=False, scale=True)
for o in [body] + eyes: o.parent = rig
size = {}; tmp = tempfile.mkdtemp()
for name, sp in (('full', False), ('sparse', True)): path = f'{tmp}/{name}.glb'; bpy.ops.export_scene.gltf(filepath=path, use_selection=True, export_format='GLB', export_morph=True, export_morph_normal=True, export_skins=True, export_def_bones=False, export_influence_nb=4, export_animations=False, export_yup=True, export_try_sparse_sk=sp); size[name] = round(os.path.getsize(path) / 1e6, 2)
if '--keep' in sys.argv: import shutil; shutil.copy(path, sys.argv[sys.argv.index('--keep') + 1])
g, old = Glb(path), Glb(f'{ROOT}/source/orange-creature-mobile-preview-v12.glb'); m = g.g['meshes'][g.N[g.mesh]['mesh']]; names = m['extras']['targetNames']; jn = [g.N[i]['name'] for i in g.g['skins'][0]['joints']]; tree = lambda G: {x['name']: (G.N[G.par[i]].get('name') if i in G.par else None) for i, x in enumerate(G.N) if x.get('name') in rg.V12}
def anc(G, a, b):      # is a still above b
    i = G.ix[b]
    while i in G.par:
        i = G.par[i]
        if G.N[i].get('name') == a: return True
    return False
y2 = lambda v: np.stack([v[:, 0], v[:, 2], -v[:, 1]], 1); from scipy.spatial import cKDTree
rest = g.verts(g.mesh); kd = cKDTree(y2(X * SC)); d0, _ = kd.query(rest); skinv = d0 < 1e-5; near = kd.query_ball_point(rest[skinv], 2e-5)
def agree(L, w, Y):     # GLB vertices against the numbers from Blender space
    v = g.verts(g.mesh, L, w)[skinv]; Y = y2(Y * SC); return max(min(float(np.linalg.norm(v[i] - Y[j])) for j in near[i]) for i in range(0, len(v), 3)) / V12H
from m4_rig import app_pose, solve, skin
err = {}; FULL = mf.FULL
for mode in ('walk', 'climb'):
    for i, e in zip((0, 1, 2, 3, 5, 6), ('viseme_A', 'viseme_E', 'viseme_I', 'viseme_O', 'viseme_U', 'angry') if mode == 'walk' else ('happy', 'sad', 'eyes_closed', 'surprised', 'viseme_A', 'neutral')):
        ph = 2 * math.pi * i / 8; p = app_pose(mode, ph, 1 / SC); GG, O = solve(J, p); w = FULL[e]; Y = skin(X + sum((a * (K[k] - X) for k, a in w.items()), np.zeros_like(X)), J, W, GG, O); err[f'{mode}_{i}+{e}'] = agree(app(g, mode, ph), [w.get(k, 0) for k in names], Y)
# movement of hands, feet and head per joint, compared with v12
def drive(G, b, ax, tip): i = G.ix[b]; r = G.world(G.ix[tip], {})[:3, 3]; return G.world(G.ix[tip], {i: G.local(i) @ turn(ax, 20)})[:3, 3] - r
rows = {}
for b, ax, tip in (('spine', 0, 'head'), ('hips', 0, 'head'), ('hips', 2, 'head'), ('thigh.L', 0, 'paw_foot.L'), ('thigh.R', 0, 'paw_foot.R'), ('shin.L', 0, 'paw_foot.L'), ('shin.R', 0, 'paw_foot.R'), ('upper_arm.L', 2, 'paw_hand.L'), ('upper_arm.R', 2, 'paw_hand.R'), ('forearm.L', 2, 'paw_hand.L'), ('forearm.R', 2, 'paw_hand.R')): a, c = drive(old, b, ax, tip), drive(g, b, ax, tip); rows[f'{b} {"XYZ"[ax]}'] = dict(v12=[round(float(x), 3) for x in a], new=[round(float(x), 3) for x in c], same_direction=round(float(a @ c / np.linalg.norm(a) / np.linalg.norm(c)), 2))
cyc = {}
for mode in ('walk', 'climb'):
    for who, G in (('v12', old), ('new', g)):
        L = [app(G, mode, 2 * math.pi * i / 16) for i in range(16)]; r = bend(G, 'thigh.L', 'shin.L', 'paw_foot.L', {}), bend(G, 'upper_arm.L', 'forearm.L', 'paw_hand.L', {}); q = lambda *a: [f(bend(G, *a, l) for l in L) for f in (min, max)]; f = np.array([[G.world(G.ix['paw_foot.' + s], l)[2, 3] for s in 'LR'] + [G.world(G.ix['paw_hand.' + s], l)[2, 3] for s in 'LR'] for l in L]); f -= f.mean(0); cor = lambda a, b: round(float((a * b).sum() / max(np.linalg.norm(a) * np.linalg.norm(b), 1e-9)), 2); cyc[f'{mode} {who}'] = dict(knee_bend_range=q('thigh.L', 'shin.L', 'paw_foot.L'), elbow_bend_range=q('upper_arm.L', 'forearm.L', 'paw_hand.L'), at_rest=r, left_arm_with_right_leg=cor(f[:, 2], f[:, 1]), left_arm_with_left_leg=cor(f[:, 2], f[:, 0]))
box = np.vstack([g.verts(i) for i in g.all]); lo, hi = box.min(0), box.max(0); ob = np.vstack([old.verts(i) for i in old.all]); q = lambda v: [round(float(x), 3) for x in v]
v = [q_ for q_ in g.g['accessors']]; tri = sum(g.g['accessors'][p['indices']]['count'] // 3 for i in g.all for p in g.g['meshes'][g.N[i]['mesh']]['primitives'])
out = dict(all_v12_bones_found=all(b in jn for b in rg.V12), v12_parent_chain_kept=all(anc(g, a, b) for b, a in tree(old).items() if a in rg.V12), morph_mesh_node=g.N[g.mesh]['name'], bones=len(jn), sliders=len(names), slider_order_unchanged=names == mf.KEYS, first_13_match_v12=names[:13] == ['Eye_Wide', 'Brow_Happy', 'Brow_Sad', 'Brow_Angry', 'Ear_Twitch_L', 'Ear_Twitch_R', 'Blink_Left_Mid', 'Blink_Right_Mid', 'Blink_Left_Full', 'Blink_Right_Full', 'Mouth_Close', 'Mouth_Seal_Corrective', 'Mouth_Open_Original'],
    max_bones_per_vertex=4 if all('JOINTS_1' not in p['attributes'] for i in g.all for p in g.g['meshes'][g.N[i]['mesh']]['primitives']) else 8, triangles=tri, draw_calls=sum(len(g.g['meshes'][g.N[i]['mesh']]['primitives']) for i in g.all), size_mb=size, export_scale=round(SC, 4), rest_pose_error=float(d0[skinv].max()), skin_vertices_compared=int(skinv.sum()), app_code_on_glb_vs_checks=dict(largest_error=max(err.values()), combinations=list(err)), joint_directions_vs_v12=rows, app_cycles=cyc,
    turning_centre=dict(note='the app turns the character around the centre of its box; x, y, z in v12 units, z + is forward; body = hips', v12_box_centre=q((ob.min(0) + ob.max(0)) / 2), v12_hips=q(old.world(old.ix['hips'], {})[:3, 3]), new_box_centre=q((lo + hi) / 2), new_hips=q(g.world(g.ix['hips'], {})[:3, 3])))
r = json.load(open(f'{D}/report.json')); r['app_compatibility'] = out; json.dump(r, open(f'{D}/report.json', 'w'), indent=1); print(json.dumps(out, indent=0))
