"""Rig suitability test. Reads a GLB, never writes one; poses exist only in memory.
Usage: xvfb-run -a .venv/bin/python scripts/rig_suitability.py source/X.glb previews/OUTDIR
Limb poses aim bones at world directions, so results are comparable between rigs whose bone axes differ.
Character must face -Y in Blender (glTF +Z). Character left = +X."""
import sys, os, re, json, math, bpy, numpy as np
from mathutils import Matrix, Vector
from mathutils.bvhtree import BVHTree
src, out = sys.argv[1], os.path.abspath(sys.argv[2]); os.makedirs(out, exist_ok=True)
bpy.ops.wm.read_factory_settings(use_empty=True)
sc = bpy.context.scene; sc.render.fps = 30
bpy.ops.import_scene.gltf(filepath=src)
arm = next((o for o in bpy.data.objects if o.type == 'ARMATURE'), None)
if not arm: sys.exit('NO ARMATURE: model is not rigged')
for o in bpy.data.objects:
    if o.animation_data: o.animation_data_clear()
    if o.type == 'MESH' and o.data.shape_keys: o.data.shape_keys.animation_data_clear() # else idle overrides test morphs
meshes = [o for o in bpy.data.objects if o.type == 'MESH' and any(m.type == 'ARMATURE' for m in o.modifiers)]
for o in bpy.data.objects:
    if o.type == 'MESH' and o not in meshes: o.hide_render = True
PB = arm.pose.bones; rep = {'file': os.path.basename(src)}

# --- bone role mapping (v12 names, Meshy / Mixamo names) ---
PAT = {'hips': r'^(hips|pelvis)$', 'spine': r'^spine$', 'chest': r'^(spine0?2|spine0?1|chest)$', 'neck': r'^neck$', 'head': r'^head$',
       'tail': r'tail', 'jaw': r'jaw'}
SIDE = {'shoulder': r'shoulder|clavicle', 'uarm': r'^(upper_?arm|arm)$', 'farm': r'^(fore_?arm|lower_?arm)$', 'hand': r'^(paw_)?hand$',
        'thigh': r'^(thigh|up_?leg|upper_?leg)$', 'shin': r'^(shin|leg|calf|lower_?leg)$', 'foot': r'^(paw_)?foot$', 'toe': r'^toe'}
R = {}
for b in PB:
    n = re.sub(r'^mixamorig[:_]?', '', b.name).lower(); s = ''
    m = re.match(r'^(left|right)_?(.*)$', n) or re.match(r'^(.*?)[._](l|r)$', n)
    if m:
        a, c = m.groups(); s, n = (a[0].upper(), c) if a in ('left', 'right') else (c.upper(), a)
    for k, p in (SIDE if s else PAT).items():
        if re.search(p, n): R.setdefault(k + ('.' + s if s else ''), b.name); break
need = [f'{k}.{s}' for k in ('uarm', 'farm', 'hand', 'thigh', 'shin', 'foot') for s in 'LR'] + ['hips', 'spine', 'head']
rep['roles'] = R; rep['missing_roles'] = [k for k in need + ['chest', 'neck', 'tail', 'jaw', 'shoulder.L', 'shoulder.R', 'toe.L'] if k not in R]
if any(k not in R for k in need): print(json.dumps(rep, indent=1)); print('ALL BONES', [b.name for b in PB]); sys.exit('Extend the role map')

# --- mesh and weights ---
deps = bpy.context.evaluated_depsgraph_get
def coords():
    dg = deps(); P = []
    for o in meshes:
        e = o.evaluated_get(dg); m = e.to_mesh(); a = np.empty(len(m.vertices) * 3); m.vertices.foreach_get('co', a)
        M = np.array(o.matrix_world); P.append(a.reshape(-1, 3) @ M[:3, :3].T + M[:3, 3]); e.to_mesh_clear()
    return np.concatenate(P)
names = [b.name for b in PB]; ix = {n: i for i, n in enumerate(names)}
nv = sum(len(o.data.vertices) for o in meshes); W = np.zeros((nv, len(names))); E = []; T = []; k = 0
for o in meshes:
    g = {v.index: ix.get(v.name) for v in o.vertex_groups}
    for v in o.data.vertices:
        for q in v.groups:
            if g.get(q.group) is not None: W[k + v.index, g[q.group]] = q.weight
    o.data.calc_loop_triangles(); E += [(a + k, b + k) for a, b in (e.vertices for e in o.data.edges)]
    T += [tuple(i + k for i in t.vertices) for t in o.data.loop_triangles]; k += len(o.data.vertices)
E, T = np.array(E), np.array(T); dom = W.argmax(1)
rest = coords(); H = np.ptp(rest[:, 2]); top = rest[:, 2].max(); L0 = np.linalg.norm(rest[E[:, 0]] - rest[E[:, 1]], axis=1)
def sub(role):
    r = PB[R[role]]; return {ix[b.name] for b in [r, *r.children_recursive]}
heads = {b.name: arm.matrix_world @ b.head for b in PB}
def hd(role): return heads[R[role]].copy()
tot = W.sum(1)
rep['mesh'] = {'verts': nv, 'tris': len(T), 'height': round(float(H), 3), 'max_influences': int((W > 1e-4).sum(1).max()),
    'unweighted': int((tot < 1e-4).sum()), 'not_normalised': int((abs(tot - 1) > .02).sum()),
    'morphs': [b.name for o in meshes if o.data.shape_keys for b in o.data.shape_keys.key_blocks[1:]]}
rep['skeleton'] = [{'bone': b.name, 'parent': b.parent.name if b.parent else None, 'head': [round(x, 3) for x in heads[b.name]],
    'dominant_verts': int((dom == ix[b.name]).sum())} for b in PB]
def chain(*r): return sum((hd(b) - hd(a)).length for a, b in zip(r, r[1:]))
def tip(role): # farthest dominated vertex from the joint
    m = np.isin(dom, list(sub(role))); return float(np.linalg.norm(rest[m] - np.array(hd(role)), axis=1).max()) if m.any() else 0
for s in 'LR':
    rep[f'proportions.{s}'] = {'arm_len/H': round((chain(f'uarm.{s}', f'farm.{s}', f'hand.{s}') + tip(f'hand.{s}')) / H, 3),
      'shoulder_to_headtop/H': round((top - hd(f'uarm.{s}').z) / H, 3), 'leg_len/H': round((chain(f'thigh.{s}', f'shin.{s}', f'foot.{s}') + hd(f'foot.{s}').z - rest[:, 2].min()) / H, 3)}
hm = np.isin(dom, list(sub('head'))); rep['head_width/H'] = round(float(np.ptp(rest[hm][:, 0]) / H), 3)

# --- posing ---
def reset():
    for b in PB: b.matrix_basis = Matrix()
    bpy.context.view_layer.update()
Ai = arm.matrix_world.inverted
def apply(b, q): # world-space rotation about the bone head
    A = arm.matrix_world.to_3x3().normalized(); q = (A.inverted() @ q.to_matrix() @ A).to_4x4(); h = b.head.copy()
    b.matrix = Matrix.Translation(h) @ q @ Matrix.Translation(-h) @ b.matrix; bpy.context.view_layer.update()
def turn(role, deg, axis):
    if role in R: apply(PB[R[role]], Matrix.Rotation(math.radians(deg), 3, axis).to_quaternion())
NEXT = {'uarm': 'farm', 'farm': 'hand', 'thigh': 'shin', 'shin': 'foot'}
def aim(role, d): # point the segment at a world direction
    k, s = role.split('.'); b, c = PB[R[role]], PB[R[f'{NEXT[k]}.{s}']]
    v = arm.matrix_world @ c.head - arm.matrix_world @ b.head; apply(b, v.rotation_difference(Vector(d)))
def drop(z): PB[R['hips']].matrix = Matrix.Translation(Ai().to_3x3() @ Vector((0, 0, z * H))) @ PB[R['hips']].matrix; bpy.context.view_layer.update()
def p_over():
    for s, g in (('L', 1), ('R', -1)): aim(f'uarm.{s}', (g * .25, -.1, 1)); aim(f'farm.{s}', (g * .05, -.1, 1))
def p_climb():
    turn('spine', 8, 'X'); aim('uarm.L', (.3, -.35, 1)); aim('farm.L', (.05, -.35, 1)); aim('uarm.R', (-.6, -.8, -.1)); aim('farm.R', (-.1, -.7, .7))
    aim('thigh.R', (-.35, -1, -.15)); aim('shin.R', (0, .15, -1))
def p_crouch():
    drop(-.07); turn('spine', 18, 'X')
    for s, g in (('L', 1), ('R', -1)): aim(f'thigh.{s}', (g * .5, -1, -.35)); aim(f'shin.{s}', (0, .5, -1)); aim(f'uarm.{s}', (g * .7, -.8, -.3)); aim(f'farm.{s}', (g * .2, -1, -.1))
def p_joint(role, deg, ax): return lambda: turn(role, deg, ax)
def p_elbow(): aim('uarm.L', (1, -.1, 0)); aim('farm.L', (.1, -1, .2))
def p_wrist(): aim('uarm.L', (1, -.1, 0)); aim('farm.L', (1, -.1, 0)); turn('hand.L', 50, 'Y')
def p_spine(): turn('spine', 25, 'X'); turn('chest', 15, 'X')
def p_twist(): turn('spine', 25, 'Z')
def p_tail():
    b = PB[R['tail']] if 'tail' in R else None
    while b: apply(b, Matrix.Rotation(math.radians(20), 3, 'Z').to_quaternion()); b = b.children[0] if b.children else None
def key(sub_, v):
    for o in meshes:
        if o.data.shape_keys:
            for n in sub_:
                if n in o.data.shape_keys.key_blocks: o.data.shape_keys.key_blocks[n].value = v
def p_face(): turn('head', 20, 'Z'); turn('jaw', 15, 'X'); key(['Blink_Left_Full', 'Brow_Happy'], 1)
POSES = {'rest': lambda: None, 'overhead': p_over, 'climb': p_climb, 'crouch_land': p_crouch, 'elbow90': p_elbow, 'wrist50': p_wrist,
  'hip90': lambda: aim('thigh.L', (.2, -1, 0)), 'knee90': lambda: (aim('thigh.L', (.2, -1, 0)), aim('shin.L', (0, 0, -1))), 'ankle35': p_joint('foot.L', 35, 'X'),
  'spine_bend': p_spine, 'spine_twist': p_twist, 'head_nod': p_joint('head', 25, 'X'), 'face': p_face, 'tail': p_tail}

# --- metrics ---
part = np.zeros(nv, int) # 0 torso 1 head 2.. limbs
for i, r in enumerate(('head', 'uarm.L', 'uarm.R', 'thigh.L', 'thigh.R', 'tail'), 1):
    if r in R: part[np.isin(dom, list(sub(r)))] = i
HANDARM = {s: np.isin(dom, list(sub(f'farm.{s}'))) for s in 'LR'}
def inside(P, probe, pid): # fraction of probe verts deeper than 1% H behind the nearest surface of a body part
    t = T[(part[T] == pid).all(1)]
    if not len(t) or not probe.any(): return 0
    bv = BVHTree.FromPolygons([Vector(p) for p in P], t.tolist()); c = 0; q = P[probe]
    for p in q:
        co, n, _, d = bv.find_nearest(Vector(p))
        if d < .2 * H and (Vector(p) - co).dot(n) < -.01 * H and abs((Vector(p) - co).normalized().dot(n)) > .7: c += 1
    return round(100 * c / len(q), 1)
rep['poses'] = {}
sc.world = bpy.data.worlds.new('W'); sc.render.engine = 'BLENDER_WORKBENCH'; sh = sc.display.shading
sh.color_type = 'TEXTURE'; sh.light = 'STUDIO'; sh.show_specular_highlight = False; sh.studio_light = 'paint.sl'
sc.view_settings.view_transform = 'Standard'; sc.view_settings.exposure = .6
sc.render.resolution_x = sc.render.resolution_y = 440
cam = bpy.data.objects.new('C', bpy.data.cameras.new('C')); sc.collection.objects.link(cam); sc.camera = cam
cam.data.type = 'ORTHO'; cam.data.ortho_scale = 1.45 * H; mid = Vector((rest.min(0) + rest.max(0)) / 2) + Vector((0, 0, .1 * H))
VIEWS = {'front': (0, -1, .05), 'three_quarter': (-.75, -.75, .15), 'side': (-1, 0, .05)}
for n, f in POSES.items():
    reset(); f(); P = coords(); L = np.linalg.norm(P[E[:, 0]] - P[E[:, 1]], axis=1); r = L / np.maximum(L0, 1e-9); big = (L - L0) > .02 * H
    m = {'edges_torn(>2x & >2%H)': int(((r > 2) & big).sum()), 'max_edge_growth/H': round(float((L - L0).max() / H), 3)}
    if n in ('overhead', 'climb', 'crouch_land', 'elbow90'):
        for s in 'LR':
            m[f'hand.{s}_tip_vs_headtop/H'] = round(float((P[HANDARM[s]][:, 2].max() - P[hm][:, 2].max()) / H), 3)
            m[f'forearm+hand.{s}_in_head%'] = inside(P, HANDARM[s], 1); m[f'forearm+hand.{s}_in_torso%'] = inside(P, HANDARM[s], 0)
        for s, i in (('L', 4), ('R', 5)): m[f'leg.{s}_in_torso%'] = inside(P, part == i, 0)
    rep['poses'][n] = m
    for v, d in VIEWS.items():
        d = Vector(d).normalized(); cam.location = mid + d * 5 * H; cam.rotation_euler = d.to_track_quat('Z', 'Y').to_euler()
        cam.data.clip_end = 20 * H; sc.render.filepath = f'{out}/{n}__{v}.png'; bpy.ops.render.render(write_still=True)
    key(['Blink_Left_Full', 'Brow_Happy'], 0)
json.dump(rep, open(f'{out}/report.json', 'w'), indent=1); print(json.dumps(rep))

from PIL import Image, ImageDraw
def sheet(ps, fn):
    S = Image.new('RGB', (440 * 3, 460 * len(ps)), 'white'); d = ImageDraw.Draw(S)
    for y, p in enumerate(ps):
        for x, v in enumerate(VIEWS): S.paste(Image.open(f'{out}/{p}__{v}.png').convert('RGB'), (440 * x, 460 * y + 20)); d.text((440 * x + 6, 460 * y + 4), f'{p} / {v}', fill='black')
    S.save(f'{out}/{fn}')
sheet(['rest', 'overhead', 'climb', 'crouch_land'], 'sheet_main.png'); sheet(['elbow90', 'wrist50', 'hip90', 'knee90', 'ankle35'], 'sheet_joints.png')
sheet(['spine_bend', 'spine_twist', 'head_nod', 'face', 'tail'], 'sheet_body_face.png')
