"""Build, test and render the Milestone 2 body.   m2_make.py OUTDIR [--only name,name] [--no-blend]
Writes only inside OUTDIR. The approved A+B Blender file is read (eyes and nose, as stand-ins) and never changed."""
import sys, os, json, math, time
import numpy as np
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import bpy
from mathutils import Vector
import m2_body as mb, m2_rig as mr, creature_design as cd
from m2_body import A, unit, F
OUT = os.path.abspath(sys.argv[1]); ONLY = sys.argv[sys.argv.index('--only') + 1].split(',') if '--only' in sys.argv else None; ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
for d in ('previews', 'poses', 'topology'): os.makedirs(f'{OUT}/{d}', exist_ok=True)
t0 = time.time(); R = mb.build(); B = R['B']; V = B.V; X, Q = R['v'], R['f']; J, BN, W = mr.weights(R); H = B.C.H; print('body %.0fs' % (time.time() - t0), flush=True)
bpy.ops.wm.read_factory_settings(use_empty=True); sc = bpy.context.scene
C = V['col']; N0 = cd.normals(X, np.vstack([Q[:, :3], Q[:, [0, 2, 3]]]))
# colour regions as smooth signed values per vertex, so borders stay clean on the real mesh
x, y, z = X.T; T = np.array([t.strip('J-') for t in R['tag']]); b = V['belly']; m = V['mask']; sm = lambda *a: np.min(np.stack(a), 0)
mask = dict(belly=np.where(np.isin(T, ['torso', 'leg']), sm(1 - np.sqrt((x / b[0]) ** 2 + ((z - b[1] - .006) / (b[2] - .012)) ** 2), (.03 - y) * 12, (H[2] - .098 - z) * 30), -1),
    face=np.where(T == 'head', sm(1 - np.sqrt((x / m[0]) ** 2 + ((z - H[2] - m[1]) / m[2]) ** 2), (-y - .06) * 12), -1), tail=np.where(T == 'tail', ((X - mb.TB) @ mb.TD / mb.TL - .74) * 5, -1),
    ear=np.where(np.isin(T, ['ear', 'head']) & (N0[:, 1] < -.1), .25 - np.minimum(*[p.d(X) for p in B.C.ear_in]) * 60, -1))
def mat(name, base, rough, masks=False, wire=False):
    k = bpy.data.materials.new(name); k.use_nodes = True; nt = k.node_tree; p = nt.nodes['Principled BSDF']; p.inputs['Roughness'].default_value = rough; p.inputs['Base Color'].default_value = (*base, 1); p.inputs['Sheen Weight'].default_value = .15 if masks else 0; col = None
    if masks:
        for n, c in (('belly', C['cream']), ('face', C['cream']), ('tail', C['cream']), ('ear', C['ear'])):
            a = nt.nodes.new('ShaderNodeAttribute'); a.attribute_name = n; r = nt.nodes.new('ShaderNodeMapRange'); r.interpolation_type = 'SMOOTHSTEP'; r.inputs['From Min'].default_value = -.03; r.inputs['From Max'].default_value = .03; mx = nt.nodes.new('ShaderNodeMix'); mx.data_type = 'RGBA'; mx.inputs[7].default_value = (*c, 1)
            nt.links.new(a.outputs['Fac'], r.inputs['Value']); nt.links.new(r.outputs[0], mx.inputs[0])
            if col: nt.links.new(col, mx.inputs[6])
            else: mx.inputs[6].default_value = (*base, 1)
            col = mx.outputs[2]
        nt.links.new(col, p.inputs['Base Color'])
    return k
M = dict(body=mat('Body_flat_preview', C['base'], .7, True), clay=mat('Clay', (.62, .60, .57), .6), wire=mat('Wire', (.01, .02, .10), .8), hot=mat('JointRing', (.9, .08, .02), .6), tuft=mat('Tuft', C['base'], .75), brow=mat('Brow', C['brow'], .8))
def coll(n): c = bpy.data.collections.new(n); sc.collection.children.link(c); return c
def obj(n, v, f, mt, cl):
    me = bpy.data.meshes.new(n); me.from_pydata(np.asarray(v, float).tolist(), [], np.asarray(f).tolist()); me.update(); me.shade_smooth(); me.materials.append(mt); o = bpy.data.objects.new(n, me); cl.objects.link(o); return o
def body(n, v, mt, cl):
    o = obj(n, v, Q, mt, cl); [o.data.attributes.new(k, 'FLOAT', 'POINT').data.foreach_set('value', a.astype(F)) for k, a in mask.items()]; return o
main = coll('M2_Body'); base = body('Character', X, M['body'], main); base.data['note'] = 'Milestone 2 production body, neutral pose, unrigged'
stand = coll('Standins_NOT_FINAL')   # eyes, nose, brows and tufts copied from the approved concept so the look can be judged
with bpy.data.libraries.load(f'{ROOT}/designs/AB_selected/AB_concept.blend') as (src, dst): dst.objects = ['AB_Eye_L', 'AB_Eye_R', 'AB_Nose']
parts = []
for o in dst.objects:
    stand.objects.link(o); v = np.array([p.co[:] for p in o.data.vertices]); v[:, 2] += mb.HEAD_UP
    if 'Eye' in o.name: v = (v - v.mean(0)) * .97 + v.mean(0) + np.array([0, -.0095, 0])
    parts.append((o, v))
from skimage.measure import marching_cubes
for nm, want in (('Tufts', lambda g: g == 'head'), ('Brows', lambda g: g == 'brow')):
    P = [p for g, p in B.tufts if want(g)]; h = .0028 if nm == 'Tufts' else .0016; vs, fs, k = [], [], 0
    for p in P:
        lo = p.lo - .01; n = np.ceil((p.hi + .01 - lo) / h).astype(int); g = np.stack(np.meshgrid(*[lo[i] + h * np.arange(n[i] + 1) for i in range(3)], indexing='ij'), -1).astype(F); v, f, *_ = marching_cubes(p.d(g.reshape(-1, 3)).reshape(g.shape[:3]), 0, spacing=(h,) * 3); vs.append(v + lo); fs.append(f[:, ::-1] + k); k += len(v)
    v = np.vstack(vs); v[:, 1] -= .004 * (nm == 'Brows'); parts.append((obj('Standin_' + nm, v, np.vstack(fs), M['tuft' if nm == 'Tufts' else 'brow'], stand), v))
def head_parts(G=None, O=None, dz=0):
    for o, v in parts:
        w = v if G is None else (v - J['head'][1]) @ G['head'].T + O['head']; o.data.vertices.foreach_set('co', np.asarray(w, F).ravel()); o.data.update()
head_parts()
posed = coll('Pose_tests'); report = dict(mesh=mb.checks(R), poses={}); PO = mr.poses(); PV = {'neutral': (X, None, None)}
top = H[2] + V['head_r'][2]; Hh = report['mesh']['height']
for n, p in PO.items():
    Y, G, O = mr.skin(R, J, BN, W, p); PV[n] = (Y, G, O); d = mr.measure(R, Y, BN, W); d['fingertip_above_skull_percent'] = None
    if n == 'overhead': d['fingertip_above_skull_percent'] = round(100 * float(Y[T == 'f1'][:, 2].max() - top) / Hh, 1); d['hand_forearm_to_head_gap_percent'] = round(100 * d['arm_to_head_gap'] / Hh, 1)
    report['poses'][n] = {k: v for k, v in d.items() if v is not None}
def rings(c, ax, sel, r, around): t = np.abs((X[sel] - A(*c)) @ unit(ax)); return int(round((t < r).sum() / around))
L_ = X[:, 0] > 0; dT, dN = unit(mb.KNEE - mb.HIP), unit(mb.ANK - mb.KNEE)
report['edge_rings_at_joints'] = dict(elbow=rings(mb.EL, mb.D1 + mb.D2, L_ & (T == 'arm'), .022, 28), knee=rings(mb.KNEE, dT + dN, L_ & (T == 'leg'), .024, 28), wrist=rings(mb.WR, mb.HD, L_ & np.isin(T, ['arm', 'palm']), .016, 28), finger_middle_joint=rings(mb.finger(1)[1], mb.HD, L_ & (T == 'f1'), .009, 12), tail_per_segment=rings(mb.TB + mb.TD * mb.TL * .5, mb.TD, T == 'tail', mb.TL / 10, 20))
# ------------------------------------------------------------------ same studio, camera and lights as the approved renders
prof = [(-14, 0)] + [(3.2 + 2.2 * math.sin(t), 2.2 - 2.2 * math.cos(t)) for t in np.linspace(0, math.pi / 2, 24)] + [(5.4, 12)]; studio = coll('Studio')
bd = mat('Backdrop', (.30, .42, .50), .95); bd.node_tree.nodes['Principled BSDF'].inputs['Specular IOR Level'].default_value = .05; g = obj('Backdrop', [(a, b_, c - .002) for b_, c in prof for a in (-16, 16)], [(2 * i, 2 * i + 1, 2 * i + 3, 2 * i + 2) for i in range(len(prof) - 1)], bd, studio)
w = bpy.data.worlds.new('Studio'); sc.world = w; w.use_nodes = True; bg = w.node_tree.nodes['Background']; bg.inputs[0].default_value = (.62, .74, .82, 1); bg.inputs[1].default_value = .55
rig = bpy.data.objects.new('LightRig', None); studio.objects.link(rig); g.parent = rig
for n, loc, size, e, c in (('Key', (-1.5, -2.2, 2.2), 1.1, 66, (1, .95, .88)), ('Fill', (2.2, -1.7, 1.0), 2.0, 13, (.86, .93, 1)), ('RimL', (1.5, 1.7, 1.9), .9, 55, (1, .93, .82)), ('RimR', (-1.7, 1.5, 1.4), .9, 32, (.85, .93, 1))):
    l = bpy.data.lights.new(n, 'AREA'); l.size = size; l.energy = e; l.color = c; o = bpy.data.objects.new(n, l); o.location = loc; o.rotation_euler = (Vector((0, 0, .5)) - Vector(loc)).to_track_quat('-Z', 'Y').to_euler(); o.parent = rig; studio.objects.link(o)
cam = bpy.data.objects.new('Cam', bpy.data.cameras.new('Cam')); studio.objects.link(cam); sc.camera = cam
sc.render.engine = 'CYCLES'; sc.cycles.device = 'CPU'; sc.cycles.samples = 20; sc.cycles.max_bounces = 4; sc.cycles.use_denoising = True; sc.view_settings.view_transform = 'Khronos PBR Neutral'; sc.render.use_persistent_data = True
allposed = {n: body('Pose_' + n, Y, M['body'], posed) for n, (Y, *_) in PV.items() if n != 'neutral'}
def shot(path, pose, tgt, dist, az, el=6, lens=85, res=(900, 1080), clay=False, wire=False, faces=True):
    if ONLY and os.path.basename(path) not in ONLY: return
    for n, o in allposed.items(): o.hide_render = n != pose
    base.hide_render = pose != 'neutral'; o = base if pose == 'neutral' else allposed[pose]; o.data.materials[0] = M['clay' if clay else 'body']; head_parts(*PV[pose][1:]); stand.hide_render = not faces; wo = None
    if wire: wo = body('w', PV[pose][0] + 0, M['wire'], studio); q = wo.modifiers.new('w', 'WIREFRAME'); q.thickness = wire; q.offset = 0; q.use_even_offset = False
    low = float(PV[pose][0][:, 2].min()); g.location.z = low - (.07 if pose in ('climb', 'descend', 'fall') else .01 if low < -.002 else 0)   # never let the floor cut a foot
    a, e = math.radians(az), math.radians(el); d = Vector((math.sin(a) * math.cos(e), -math.cos(a) * math.cos(e), math.sin(e))); cam.data.lens = lens; cam.location = Vector(tgt) + d * dist; cam.rotation_euler = d.to_track_quat('Z', 'Y').to_euler(); rig.rotation_euler = (0, 0, a)
    sc.render.resolution_x, sc.render.resolution_y = res; sc.render.filepath = f'{OUT}/{path}.png'; t = time.time(); bpy.ops.render.render(write_still=True); print(path, '%.0fs' % (time.time() - t), flush=True)
    if wo: bpy.data.objects.remove(wo)
    o.data.materials[0] = M['body']
c_ = (0, 0, .49)
for n, a in (('front', 0), ('three_quarter', -38), ('side', -90), ('back', 180)): shot('previews/' + n, 'neutral', c_, 3.15 if n != 'side' else 3.4, a)
for n, a in (('concept_pose_front', 0), ('concept_pose_three_quarter', -38), ('concept_pose_side', -90), ('concept_pose_back', 180)): shot('previews/' + n, 'concept', c_, 3.15, a)
S6 = (720, 864); m_ = (0, 0, .52)
for n, p, tg, ds, a in (('overhead_front', 'overhead', (0, 0, .55), 3.2, 0), ('overhead_back', 'overhead', (0, 0, .55), 3.2, 160), ('elbows', 'elbows', m_, 3.1, 25), ('knees', 'knees', (0, 0, .42), 3.4, -60), ('crouch', 'crouch', (0, -.05, .38), 2.9, -45), ('crouch_side', 'crouch', (0, -.05, .38), 2.9, -90), ('climb_front', 'climb', (0, 0, .50), 3.4, -20), ('climb_back', 'climb', (0, 0, .50), 3.4, 150),
    ('descend', 'descend', (0, 0, .50), 3.4, 30), ('fall', 'fall', m_, 3.5, -30), ('land', 'land', (0, -.06, .33), 2.9, -50), ('tail_up', 'tail_up', (0, .12, .50), 3.4, 70), ('tail_side', 'tail_side', (0, .12, .42), 3.2, 180), ('tail_s', 'tail_s', (0, .12, .42), 3.2, 180)): shot('poses/' + n, p, tg, ds, a, 48 if n in ('tail_side', 'tail_s') else 6, res=S6)
hc = tuple(mb.WR + mb.HD * .05); shot('poses/grip', 'grip', hc, .75, -50, -12, res=(720, 720)); shot('poses/hand_open', 'neutral', hc, .75, -50, -12, res=(720, 720)); shot('poses/foot_flex', 'foot_down', (0, 0, .07), 1.15, 55, 12, res=(720, 720))
f = dict(clay=True, faces=False); sq = (900, 900)
shot('topology/front', 'neutral', c_, 3.15, 0, wire=.0011, **f); shot('topology/three_quarter_back', 'neutral', c_, 3.3, 145, wire=.0011, **f); shot('topology/side', 'neutral', c_, 3.4, -90, wire=.0011, **f)
sh = tuple(mb.S + A(-.01, 0, -.03)); el = tuple(mb.EL); kn = tuple(mb.KNEE)
for n, p, tg, ds, a, e in (('shoulder_front', 'neutral', sh, .95, 25, 8), ('shoulder_overhead', 'overhead', (.10, 0, .58), .95, 20, -6), ('elbow', 'neutral', el, .60, 150, 12), ('knee', 'neutral', kn, .75, 60, 8), ('hand_back', 'neutral', hc, .62, 30, 48), ('hand_palm', 'neutral', hc, .62, -50, -25), ('foot', 'neutral', (.075, -.005, .035), .72, 40, 28), ('tail_root', 'neutral', (0, .06, .37), .95, 150, 18), ('crouch_hips', 'crouch', (0, -.02, .22), 1.3, -50, 8)):
    shot('topology/' + n, p, tg, ds, a, e, res=sq, wire=.0006, **f)
json.dump(report, open(f'{OUT}/report.json', 'w'), indent=1)
if '--no-blend' not in sys.argv:
    head_parts(); base.hide_render = False; stand.hide_render = False
    for o in posed.objects: o.hide_render = True; o.hide_viewport = True
    bpy.ops.wm.save_as_mainfile(filepath=f'{OUT}/M2_body_v1.blend', compress=True)
print('done %.0fs' % (time.time() - t0))
