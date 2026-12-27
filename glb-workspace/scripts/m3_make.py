"""Build, check and render the Milestone 3 face.   m3_make.py OUTDIR [--only name,...] [--no-render] [--no-blend]
Writes only inside OUTDIR. Milestone 2 and the approved A+B design are read, never changed."""
import sys, os, json, math, time
import numpy as np
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import bpy
from mathutils import Vector
import m2_body as mb, m2_rig as mr, m3_face as mf, m3_check as mc, creature_design as cd
from m2_body import A, unit, F
OUT = os.path.abspath(sys.argv[1]); ONLY = sys.argv[sys.argv.index('--only') + 1].split(',') if '--only' in sys.argv else None; ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
for d in ('views', 'expressions', 'poses', 'topology'): os.makedirs(f'{OUT}/{d}', exist_ok=True)
t0 = time.time(); Fc = mf.Face(); P = mf.parts(Fc); K = {k: Fc.shape(k) for k in mf.KEYS}; R = dict(v=Fc.v, f=Fc.f, tag=Fc.tag, E=Fc.E, deg=Fc.deg, mirror=Fc.mirror, B=Fc.B); J, BN, W = mr.weights(R); H = Fc.H; V = Fc.B.V; C = V['col']; print('built %.0fs' % (time.time() - t0), flush=True)
def expr(w):   # skin and parts for a mix of facial shapes
    if isinstance(w, str): w = mf.FULL.get(w, {w: 1} if w in K else {})
    return mf.blend(Fc.v, K, w), {n: mf.blend(p['v'], p['shapes'], w) for n, p in P.items()}
def posed(w, pose):
    v, pv = expr(w)
    if pose is None: return v, pv
    Y, G, O = mr.skin(dict(R, v=v), J, BN, W, pose); return Y, {n: (a - J['head'][1]) @ G['head'].T + O['head'] for n, a in pv.items()}
T_ = lambda p: p.tail((14, 12, 10, 8, 6)); hd = lambda yaw=0, nod=0, tilt=0: T_(mr.Pose().r('neck', (1, 0, 0), nod * .35).r('neck', (0, 0, 1), yaw * .3).r('neck', (0, 1, 0), tilt * .35).r('head', (1, 0, 0), nod * .65).r('head', (0, 0, 1), yaw * .7).r('head', (0, 1, 0), tilt * .65))
POSES = dict(mr.poses(), stand=T_(mr.Pose()), turn_left=hd(45), turn_right=hd(-45), nod_down=hd(0, 24), nod_up=hd(0, -24), tilt=hd(0, 0, 18))
if '--no-check' not in sys.argv: rep = mc.report(Fc, P, K, expr, posed, POSES); json.dump(rep, open(f'{OUT}/report.json', 'w'), indent=1); print('checks %.0fs' % (time.time() - t0), flush=True)
# ------------------------------------------------------------------ Blender scene: flat preview colours only (textures are Milestone 5)
bpy.ops.wm.read_factory_settings(use_empty=True); sc = bpy.context.scene
x, y, z = Fc.v.T; T = np.array([t.strip('J-') for t in Fc.tag]); b, m = V['belly'], V['mask']; sm = lambda *a: np.min(np.stack(a), 0); n0 = cd.normals(Fc.v, np.vstack([Fc.f[:, :3], Fc.f[:, [0, 2, 3]]]))
def ringmask(val): a = np.zeros(Fc.nh); [a.__setitem__(Fc.ring[k], q) for k, q in val.items()]; return np.r_[a, a[Fc.add]]
up = np.sin(np.radians(-123.75 + 11.25 * np.arange(32))) >= -1e-9; mouthin = ringmask(dict(L3=.42, L4=1, L5=1, C1=1, C2=1, C3=1, C4=1, cap=1)); lash = ringmask(dict(lid1=np.where(up, .62, .30), rim=1, rimb=1, sock1=1, sock2=1))
mask = dict(belly=np.where(np.isin(T, ['torso', 'leg']), sm(1 - np.sqrt((x / b[0]) ** 2 + ((z - b[1] - .006) / (b[2] - .012)) ** 2), (.03 - y) * 12, (H[2] - .098 - z) * 30), -1),
    face=np.where(T == 'head', sm(1 - np.sqrt((x / m[0]) ** 2 + ((z - H[2] - m[1] + .006) / (m[2] + .001)) ** 2), (-y - .06) * 12), -1), tail=np.where(T == 'tail', ((Fc.v - mb.TB) @ mb.TD / mb.TL - .74) * 5, -1),
    ear=np.where(np.isin(T, ['ear', 'head']) & (n0[:, 1] < -.1) & (z > H[2] + .07), .25 - np.minimum(*[p.d(Fc.v.astype(F)) for p in Fc.B.C.ear_in]) * 60, -1), lash=lash * 2 - 1, mouth=mouthin * 2 - 1)
def mat(name, base, rough, masks=False, attr=False, coat=0, emit=0):
    k = bpy.data.materials.new(name); k.use_nodes = True; nt = k.node_tree; p = nt.nodes['Principled BSDF']; p.inputs['Roughness'].default_value = rough; p.inputs['Base Color'].default_value = (*base, 1); p.inputs['Coat Weight'].default_value = coat; p.inputs['Coat Roughness'].default_value = .04; col = None
    if emit: p.inputs['Emission Color'].default_value = (1, 1, 1, 1); p.inputs['Emission Strength'].default_value = emit
    if attr: a = nt.nodes.new('ShaderNodeAttribute'); a.attribute_name = 'Col'; nt.links.new(a.outputs['Color'], p.inputs['Base Color'])
    if masks:
        p.inputs['Sheen Weight'].default_value = .15
        for n, c in (('belly', C['cream']), ('face', C['cream']), ('tail', C['cream']), ('ear', C['ear']), ('lash', (.030, .010, .006)), ('mouth', (.115, .010, .012))):
            a = nt.nodes.new('ShaderNodeAttribute'); a.attribute_name = n; r = nt.nodes.new('ShaderNodeMapRange'); r.interpolation_type = 'SMOOTHSTEP'; w = .03 if n not in ('lash', 'mouth') else .12; r.inputs['From Min'].default_value = -w; r.inputs['From Max'].default_value = w; mx = nt.nodes.new('ShaderNodeMix'); mx.data_type = 'RGBA'; mx.inputs[7].default_value = (*c, 1)
            nt.links.new(a.outputs['Fac'], r.inputs['Value']); nt.links.new(r.outputs[0], mx.inputs[0])
            if col: nt.links.new(col, mx.inputs[6])
            else: mx.inputs[6].default_value = (*base, 1)
            col = mx.outputs[2]
        nt.links.new(col, p.inputs['Base Color'])
    return k
M = dict(body=mat('Body_flat_preview', C['base'], .7, True), clay=mat('Clay', (.62, .60, .57), .6), wire=mat('Wire', (.01, .02, .10), .8), Eye=mat('Eye', (1, 1, 1), .30, attr=True, coat=.35), Highlight=mat('Eye_Highlight', (1, 1, 1), .6, emit=2.), Nose=mat('Nose', C['nose'], .22, coat=.5), Teeth=mat('Teeth', (.93, .89, .80), .25, coat=.3), Tongue=mat('Tongue', C['tongue'], .35, coat=.2), Brows=mat('Brow', C['brow'], .8), Tuft=mat('Tuft', C['base'], .72))
MP = lambda n: M['Highlight' if 'Highlight' in n else 'Eye' if n.startswith('Eye') else 'Teeth' if n.startswith('Teeth') else 'Tuft' if 'Tuft' in n else n]
def coll(n): c = bpy.data.collections.new(n); sc.collection.children.link(c); return c
def obj(n, v, f, mt, cl):
    me = bpy.data.meshes.new(n); me.from_pydata(np.asarray(v, float).tolist(), [], [tuple(int(i) for i in q) for q in f]); me.update(); me.shade_smooth(); me.materials.append(mt);
    if n in ('Eye_L', 'Eye_R'): q = np.asarray(v, float) - Fc.ec * np.array([1 if n[-1] == 'L' else -1, 1, 1.]); me.normals_split_custom_set_from_vertices((q / np.linalg.norm(q, axis=1, keepdims=True)).tolist())      # exact sphere normals: clean reflections
    o = bpy.data.objects.new(n, me); cl.objects.link(o)
    if n.split('.')[0].startswith('Character'): [me.attributes.new(k, 'FLOAT', 'POINT').data.foreach_set('value', a.astype(F)) for k, a in mask.items()]
    if n in P and 'vcol' in P[n]: me.color_attributes.new('Col', 'FLOAT_COLOR', 'POINT').data.foreach_set('color', np.hstack([P[n]['vcol'], np.ones((len(v), 1))]).astype(F).ravel())
    return o
main = coll('M3_Character'); body = obj('Character', Fc.v, Fc.f, M['body'], main); obs = {n: obj(n, p['v'], p['f'], MP(n), main) for n, p in P.items()}
def put(o, v): o.data.vertices.foreach_set('co', np.asarray(v, F).ravel()); o.data.update()
# ------------------------------------------------------------------ same studio, camera and lights as the approved renders
studio = coll('Studio'); prof = [(-14, 0)] + [(3.2 + 2.2 * math.sin(t), 2.2 - 2.2 * math.cos(t)) for t in np.linspace(0, math.pi / 2, 24)] + [(5.4, 12)]
bd = mat('Backdrop', (.30, .42, .50), .95); bd.node_tree.nodes['Principled BSDF'].inputs['Specular IOR Level'].default_value = .05; g = obj('Backdrop', [(a, b_, c - .002) for b_, c in prof for a in (-16, 16)], [(2 * i, 2 * i + 1, 2 * i + 3, 2 * i + 2) for i in range(len(prof) - 1)], bd, studio)
w = bpy.data.worlds.new('Studio'); sc.world = w; w.use_nodes = True; bg = w.node_tree.nodes['Background']; bg.inputs[0].default_value = (.62, .74, .82, 1); bg.inputs[1].default_value = .55; rig = bpy.data.objects.new('LightRig', None); studio.objects.link(rig); g.parent = rig
for n, loc, size, e, c in (('Key', (-1.5, -2.2, 2.2), 1.1, 66, (1, .95, .88)), ('Fill', (2.2, -1.7, 1.0), 2.0, 13, (.86, .93, 1)), ('RimL', (1.5, 1.7, 1.9), .9, 55, (1, .93, .82)), ('RimR', (-1.7, 1.5, 1.4), .9, 32, (.85, .93, 1))):
    l = bpy.data.lights.new(n, 'AREA'); l.size = size; l.energy = e; l.color = c; o = bpy.data.objects.new(n, l); o.location = loc; o.rotation_euler = (Vector((0, 0, .5)) - Vector(loc)).to_track_quat('-Z', 'Y').to_euler(); o.parent = rig; studio.objects.link(o)
cam = bpy.data.objects.new('Cam', bpy.data.cameras.new('Cam')); studio.objects.link(cam); sc.camera = cam; cam.data.lens = 85
sc.render.engine = 'CYCLES'; sc.cycles.device = 'CPU'; sc.cycles.samples = 20; sc.cycles.max_bounces = 4; sc.cycles.use_denoising = True; sc.view_settings.view_transform = 'Khronos PBR Neutral'; sc.render.use_persistent_data = True
def shot(path, w, pose, tgt, dist, az, el=6, res=(900, 1080), wire=0):
    if '--no-render' in sys.argv or ONLY and os.path.basename(path) not in ONLY: return
    t = time.time(); v, pv = posed(w, None if pose is None else POSES[pose]); put(body, v); [put(obs[n], a) for n, a in pv.items()]; body.data.materials[0] = M['clay' if wire else 'body']; wo = None
    if wire: wo = obj('w', v, Fc.f, M['wire'], studio); q = wo.modifiers.new('w', 'WIREFRAME'); q.thickness = wire; q.offset = 0; q.use_even_offset = False
    g.location.z = float(v[:, 2].min()) - (.07 if pose in ('climb', 'fall') else 0); a, e = math.radians(az), math.radians(el); d = Vector((math.sin(a) * math.cos(e), -math.cos(a) * math.cos(e), math.sin(e))); cam.location = Vector(tgt) + d * dist; cam.rotation_euler = d.to_track_quat('Z', 'Y').to_euler(); rig.rotation_euler = (0, 0, a); sc.render.resolution_x, sc.render.resolution_y = res; sc.render.filepath = f'{OUT}/{path}.png'; bpy.ops.render.render(write_still=True); print(path, '%.0fs' % (time.time() - t), flush=True)
    if wo: bpy.data.objects.remove(wo)
    body.data.materials[0] = M['body']
c_ = (0, 0, .49); fc = (0, -.05, H[2] + .015); sq = (900, 900); s7 = (640, 640)
for n, a in (('front', 0), ('three_quarter', -38), ('side', -90), ('back', 180)): shot('views/' + n, 'neutral', 'stand', c_, 3.15 if n != 'side' else 3.4, a)
for n, a in (('face_front', 0), ('face_three_quarter', -35), ('face_side', -90)): shot('views/' + n, 'neutral', None, fc, 1.45, a, 3, sq); 
for n, a in (('happy_front', 0), ('happy_three_quarter', -35)): shot('views/' + n, 'happy', 'concept', fc, 1.45, a, 3, sq)
shot('views/happy_body', 'happy', 'concept', c_, 3.15, 0); fz = (0, -.05, H[2] - .005)
for n in mf.FULL: shot('expressions/' + n, n, None, fz, 1.18, -12, 2, s7)
shot('expressions/mouth_open_side', 'mouth_open', None, fz, 1.18, -90, 2, s7); shot('expressions/mouth_closed_side', 'neutral', None, fz, 1.18, -90, 2, s7)
for n in ('turn_left', 'turn_right', 'nod_down', 'nod_up', 'tilt'): shot('poses/' + n, 'smile', n, (0, 0, .70), 1.95, -15 if 'nod' not in n else -50, 4, s7)
for n, e, p, tg, ds, a in (('overhead_front', 'happy', 'overhead', (0, 0, .55), 3.2, 0), ('overhead_three_quarter', 'happy', 'overhead', (0, 0, .55), 3.2, -40), ('climb', 'smile', 'climb', (0, 0, .5), 3.4, -20), ('fall', 'surprised', 'fall', (0, 0, .52), 3.5, -30)): shot('poses/' + n, e, p, tg, ds, a, res=(720, 864))
shot('poses/overhead_cheek_front', 'neutral', 'overhead', (.10, 0, .69), 1.0, 0, 0, s7); shot('poses/overhead_cheek_back', 'neutral', 'overhead', (.10, 0, .69), 1.0, 150, 5, s7)
for n in ['neutral'] + ['viseme_' + k for k in 'AEIOU']: shot(f'speech/{n}_front', n, None, (0, -.12, H[2] - .055), .62, 0, 1, s7); shot(f'speech/{n}_side', n, None, (0, -.12, H[2] - .055), .62, -62, 1, s7)
for a, m_ in (('A', 'happy'), ('O', 'sad'), ('E', 'angry'), ('I', 'happy')): mf.FULL[f'say_{a}_{m_}'] = {'Viseme_' + a: 1, 'Brow_' + m_.title(): 1, 'Lid_' + m_.title(): 1}; shot(f'speech/say_{a}_{m_}', f'say_{a}_{m_}', None, fz, 1.18, -12, 2, s7)
ey = tuple(Fc.ec + Fc.ef * .06); mo = tuple(H + A(0, -.15, -.072))
for n, e, tg, ds, a, l in (('face_front', 'neutral', fz, 1.0, 0, 2), ('face_three_quarter', 'neutral', fz, 1.0, -38, 2), ('face_happy', 'happy', fz, 1.0, -20, 2), ('eye_open', 'neutral', ey, .42, 13, 2), ('eye_closed', 'eyes_closed', ey, .42, 13, 2), ('mouth_closed', 'neutral', mo, .42, -15, 0), ('mouth_open', 'mouth_open', mo, .42, -15, 0), ('mouth_side', 'mouth_open', mo, .5, -70, 0)): shot('topology/' + n, e, None, tg, ds, a, l, sq, .0006 if ds > .8 else .0003)
# ------------------------------------------------------------------ save: neutral mesh with every facial shape stored as a shape key
if '--no-blend' not in sys.argv:
    put(body, Fc.v); [put(o, P[n]['v']) for n, o in obs.items()]
    for n, o in [('Character', body)] + list(obs.items()):
        S = K if n == 'Character' else P[n]['shapes']
        if not S: continue
        o.shape_key_add(name='Basis')
        for k in mf.KEYS: o.shape_key_add(name=k).data.foreach_set('co', np.asarray(S.get(k, Fc.v if n == 'Character' else P[n]['v']), F).ravel()); o.data.shape_keys.key_blocks[k].slider_max = 1; o.data.shape_keys.key_blocks[k].value = 0      # new keys start switched on in this Blender version
        if n != 'Character':     # teeth, tongue and brows follow the sliders of the main mesh
            for k in S: d = o.data.shape_keys.key_blocks[k].driver_add('value').driver; d.type = 'SUM'; q = d.variables.new(); q.targets[0].id_type = 'KEY'; q.targets[0].id = body.data.shape_keys; q.targets[0].data_path = f'key_blocks["{k}"].value'
    body.data['note'] = 'Milestone 3 face on the Milestone 2 body, neutral pose, unrigged. Drag the shape keys of Character to test the face.'; g.location.z = 0; bpy.context.view_layer.objects.active = body; bpy.ops.wm.save_as_mainfile(filepath=f'{OUT}/{os.path.basename(os.path.abspath(OUT))}.blend', compress=True)
print('done %.0fs' % (time.time() - t0))
