"""Pictures for the Milestone 5 review (Cycles, same studio as before).   m5_render.py MILESTONE_DIR GROUP[,GROUP]
GROUP = before | after | poses | faces | details | phone.  Groups can run side by side; pictures that already exist are kept unless --again is given."""
import sys, os, json, math, time
import numpy as np
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import bpy
from mathutils import Vector, Matrix
import m4_rig as rg, m3_face as mf, m5_make as mk
D = os.path.abspath(sys.argv[1]); GROUPS = sys.argv[2].split(','); ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__))); PO = rg.poses(mk.US); co = mk.co
AIR = ('climb', 'fall', 'fall_flail', 'hang_one_arm', 'climb_high_reach', 'descend')
def load(path, tex=None):
    global sc, body, rig, J, ground, light, cam
    bpy.ops.wm.open_mainfile(filepath=path); sc = bpy.context.scene; body, rig = bpy.data.objects['Character'], bpy.data.objects['CreatureRig']; ground, light, cam = (bpy.data.objects[n] for n in ('Backdrop', 'LightRig', 'Cam')); J = mk.bones(); rig.hide_render = True
    for s in 'LR': b = rig.pose.bones['forearm_twist.' + s]; b.driver_remove('rotation_euler'); b.rotation_mode = 'QUATERNION'
    if tex == 1024:
        for k in ('base', 'normal', 'orm'): i = bpy.data.images['creature_' + k]; i.unpack(method='REMOVE'); i.filepath = f'{D}/textures/creature_{k}_{512 if k == "orm" else 1024}.jpg'; i.reload()
    sc.render.engine = 'CYCLES'; sc.cycles.samples = 16; sc.cycles.max_bounces = 3; sc.cycles.use_denoising = True; sc.render.use_persistent_data = True
def pose(p, w):
    G, O = rg.solve(J, p); m = {}
    for b, j in J.items():
        P = np.eye(4); P[:3, :3] = G[b] @ j['M']; P[:3, 3] = O[b]; R = np.eye(4); R[:3, :3] = j['M']; R[:3, 3] = j['head']; m[b] = (P, R); q = j['parent']; a = np.linalg.inv(R) @ P if q is None else np.linalg.inv(np.linalg.inv(m[q][1]) @ R) @ np.linalg.inv(m[q][0]) @ P; rig.pose.bones[b].matrix_basis = Matrix(a.tolist())
    for k in body.data.shape_keys.key_blocks[1:]: k.value = w.get(k.name, 0)
    body.data.update_tag(); bpy.context.view_layer.update(); e = body.evaluated_get(bpy.context.evaluated_depsgraph_get()).to_mesh(); return G, O, float(co(e.vertices)[:, 2].min())
def shot(path, p='neutral', tgt=(0, 0, .5), dist=3.1, az=0, el=4, res=(640, 640), expr=None, free=True):
    f = f'{D}/{path}.png'
    if os.path.exists(f) and '--again' not in sys.argv: return
    t = time.time(); q = PO[p]; G, O, low = pose(q, mf.FULL[expr] if expr else {}); ground.location.z = low - (.07 if p in AIR else 0); a, e = math.radians(az), math.radians(el); d = Vector((math.sin(a) * math.cos(e), -math.cos(a) * math.cos(e), math.sin(e))); tgt = O['head'] + np.array([0, -.03, .13]) if tgt == 'head' else np.array(tgt) + [0, 0, low if q.ground and free else 0]
    cam.location = Vector(tgt) + d * dist; cam.rotation_euler = d.to_track_quat('Z', 'Y').to_euler(); light.rotation_euler = (0, 0, a); sc.render.resolution_x, sc.render.resolution_y = res; os.makedirs(os.path.dirname(f), exist_ok=True); sc.render.filepath = f; bpy.ops.render.render(write_still=True); print(path, f'{time.time() - t:.0f}s', flush=True)
VIEWS = [('front', 'neutral', (0, 0, .52), 2.9, 0, 3), ('three_quarter', 'neutral', (0, 0, .52), 2.9, -32, 5), ('side', 'neutral', (0, .12, .5), 3.0, -90, 3), ('back', 'neutral', (0, 0, .54), 2.7, 160, 8), ('face', 'neutral', 'head', 1.25, -22, 3), ('cheek', 'neutral', (.10, 0, .78), .85, 62, 4), ('tail', 'tail_s', (0, .30, .44), 1.35, -110, 8), ('climb', 'climb', (0, 0, .55), 2.9, -20, 5)]
if 'before' in GROUPS: load(f'{ROOT}/milestones/M4_rig_v1/M4_rig_v1.blend'); [shot(f'before_after/{n}_before', *v) for n, *v in VIEWS]
if set(GROUPS) - {'before', 'phone'}: load(f'{D}/{os.path.basename(D)}.blend')
if 'after' in GROUPS: [shot(f'before_after/{n}_after', *v) for n, *v in VIEWS]
if 'poses' in GROUPS:
    for n, tg, ds, az in (('walk_contact', (0, 0, .5), 2.8, -55), ('walk_passing', (0, 0, .5), 2.8, -55), ('run', (0, 0, .5), 3.0, -60), ('climb_high_reach', (0, 0, .58), 3.2, -25), ('hang_one_arm', (0, 0, .58), 3.0, 12), ('fall_flail', (0, 0, .52), 3.2, -30), ('land', (0, 0, .36), 2.7, -45), ('crouch', (0, 0, .40), 2.6, -45), ('sit', (0, 0, .40), 2.7, -50), ('curl_up', (0, -.10, .38), 2.9, -62), ('hands_to_cheeks', (0, 0, .56), 2.4, -15), ('elbows', (0, 0, .54), 2.5, -20)): shot(f'poses/{n}', n, tg, ds, az, 5, (600, 660), 'surprised' if 'fall' in n else 'smile')
    for n, p, tg, ds, az in (('climb_back', 'climb', (0, 0, .5), 3.0, 150), ('sit_back', 'sit', (0, 0, .40), 2.7, 145), ('curl_up_back', 'curl_up', (0, .04, .40), 2.7, 140), ('app_walk_2', 'app_walk_2', (0, .05, .5), 3.0, -65)): shot(f'poses/{n}', p, tg, ds, az, 7, (600, 660))
if 'faces' in GROUPS:
    for e in ('happy', 'sad', 'angry', 'surprised', 'eyes_closed', 'smile', 'viseme_A', 'viseme_E', 'viseme_I', 'viseme_O', 'viseme_U'): shot(f'faces/{e}', 'neutral', 'head', 1.12, -14, 2, expr=e)
    shot('faces/happy+climb', 'climb', 'head', 1.25, -12, 4, expr='happy', free=False)
if 'details' in GROUPS:
    for n, p, tg, ds, az, el in (('ear', 'neutral', (.115, 0, .93), .62, -5, 4), ('muzzle', 'neutral', (0, -.12, .735), .55, -28, 2), ('chest', 'neutral', (0, -.05, .50), .85, -18, 3), ('arm_and_hand', 'neutral', (.30, 0, .38), .85, 25, 6), ('legs', 'neutral', (0, 0, .20), 1.15, -40, 6), ('tail_tip', 'neutral', (0, .42, .38), .62, -115, 8)): shot(f'details/{n}', p, tg, ds, az, el)
if 'phone' in GROUPS:
    for t in (2048, 1024): load(f'{D}/{os.path.basename(D)}.blend', t); [shot(f'phone_size/{n}_{t}', 'neutral', (0, .03, .52), 2.75, -22, 4, (r, r)) for n, r in (('largest', 1080), ('normal', 660))]
