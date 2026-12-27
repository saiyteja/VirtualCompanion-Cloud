"""Milestone 4: puts the skeleton and skin weights on the approved Milestone 3 v2 model.
  m4_make.py OUTDIR            solve weights, check, save the rigged .blend and report.json
  m4_make.py OUTDIR --render before|poses|app|face|rig      pictures, from the saved .blend (groups can run side by side)
Reads milestones/M3_face_v2/M3_face_v2.blend and never writes there."""
import sys, os, json, math, time
import numpy as np
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import bpy
from mathutils import Vector, Matrix
import m2_rig as mr, m3_face as mf, m4_rig as rg, m4_weights as mw, m4_check as ck
OUT = os.path.abspath(sys.argv[1]); ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__))); BASE = f'{ROOT}/milestones/M3_face_v2/M3_face_v2.blend'; BLEND = f'{OUT}/{os.path.basename(OUT)}.blend'; WF = f'{OUT}/source/skin_weights.npz'; US = 1.0195 / 1.9075; F = np.float32
TRAIN = 'overhead elbows knees crouch climb descend fall land tail_side tail_s grip nod_down look_far chin_up chin_down run kick hang_one_arm climb_high_reach fall_flail curl_up stretch_back twist side_bend sit hands_to_cheeks foot_down'.split()
t0 = time.time(); say = lambda *a: print(f'[{time.time() - t0:.0f}s]', *a, flush=True)
def co(d): a = np.empty(len(d) * 3, F); d.foreach_get('co', a); return a.reshape(-1, 3)
def joints(Fc):
    L = Fc.v[Fc.ring['L4']]; return rg.skeleton(Fc.H, Fc.ec, Fc.ef, Fc.H + mf.HINGE, dict(up=L[0], low=L[-1], corner=L[mf.IC], ear0=(.098, -.002, .880), ear1=(.150, -.002, 1.008)))
def set_pose(rig, J, p, expr=None, body=None, twist=True):
    """pose bones straight from the numbers, and the face sliders"""
    G, O = rg.solve(J, p); Wm = {}
    for b, j in J.items():
        P = np.eye(4); P[:3, :3] = G[b] @ j['M']; P[:3, 3] = O[b]; R0 = np.eye(4); R0[:3, :3] = j['M']; R0[:3, 3] = j['head']; Wm[b] = (P, R0); q = j['parent']; a = np.linalg.inv(R0) @ P if q is None else np.linalg.inv(np.linalg.inv(Wm[q][1]) @ R0) @ np.linalg.inv(Wm[q][0]) @ P
        if twist or 'twist' not in b: rig.pose.bones[b].matrix_basis = Matrix(a.tolist())
    if body is not None:
        for k in body.data.shape_keys.key_blocks[1:]: k.value = (expr or {}).get(k.name, 0)
    return G, O
def evaluated(o): m = o.evaluated_get(bpy.context.evaluated_depsgraph_get()).to_mesh(); return co(m.vertices)
if '--render' not in sys.argv:
    os.makedirs(f'{OUT}/source', exist_ok=True); Fc = mf.Face(); P = mf.parts(Fc); K = {k: Fc.shape(k) for k in mf.KEYS}; X = Fc.v; T = np.array([t.strip('J-') for t in Fc.tag]); R = dict(v=X, f=Fc.f, tag=Fc.tag, E=Fc.E, deg=Fc.deg, mirror=Fc.mirror, B=Fc.B); J = joints(Fc); N = list(J); PO = rg.poses(US); say('approved face rebuilt')
    bpy.ops.wm.open_mainfile(filepath=BASE); body = bpy.data.objects['Character']; col = bpy.data.collections['M3_Character']; M3 = {(o.name, k): v.copy() for o in col.objects for k, v in ([(b.name, co(b.data)) for b in o.data.shape_keys.key_blocks] if o.data.shape_keys else [('Basis', co(o.data.vertices))])}
    assert np.abs(M3['Character', 'Basis'] - X).max() < 1e-6 and [k.name for k in body.data.shape_keys.key_blocks][1:] == mf.KEYS, 'the approved M3 v2 file must match the scripts'
    if '--weights' in sys.argv: z = np.load(WF); W = np.zeros((len(X), len(N))); np.put_along_axis(W, z['bone'].astype(int), z['weight'].astype(float), 1); assert list(z['names']) == N
    else:
        rigid = (np.max([np.abs(k - X).max(1) for k in K.values()], 0) > 1e-6) | (T == 'ear'); W0 = mw.start(R, J); W = mw.solve(R, J, W0.copy(), [PO[n] for n in TRAIN], rigid, steps=120, smooth=.4, squash=10, thick=1, bend=10, log=lambda *a, **k: say(*a))
        from scipy.spatial import cKDTree
        full = lambda a: np.r_[a, a[Fc.add]]; mw.knuckles(X, T, W, W0); near = 1 - mf.Z(cKDTree(X[Fc.rings('L2', 'L3', 'L4')]).query(X[:Fc.nh])[0], .004, .034); mw.ears(X, T, J, W); mw.mouth(X, full(Fc.wj), J, W, full(near)); W = mw.even(X, mw.limit4(W), np.asarray(Fc.mirror), mw.flips(J)); o = np.argsort(-W, 1, kind='stable')[:, :4]; np.savez_compressed(WF, bone=o.astype('u1'), weight=np.take_along_axis(W, o, 1), names=np.array(N))
    say('weights ready')
    # ---- armature
    arm = bpy.data.armatures.new('CreatureRig'); rig = bpy.data.objects.new('CreatureRig', arm); c = bpy.data.collections.new('M4_Rig'); bpy.context.scene.collection.children.link(c); c.objects.link(rig); bpy.context.view_layer.objects.active = rig; bpy.ops.object.mode_set(mode='EDIT')
    for b, j in J.items(): e = arm.edit_bones.new(b); e.head, e.tail = j['head'].tolist(), j['tail'].tolist(); e.align_roll(Vector(j['M'][:, 2])); e.parent = arm.edit_bones[j['parent']] if j['parent'] else None; e.use_connect = False
    bpy.ops.object.mode_set(mode='OBJECT'); axis_err = max(float(np.abs(np.array(arm.bones[b].matrix_local.to_3x3()) - j['M']).max()) for b, j in J.items())
    for n, test, colr in (('Body', lambda b: b.split('.')[0] in ('root', 'hips', 'spine', 'chest', 'neck', 'head') or b.startswith('tail'), 'THEME09'), ('Arms and legs', lambda b: b.split('.')[0] in ('shoulder', 'upper_arm', 'forearm', 'paw_hand', 'thigh', 'shin', 'paw_foot', 'toe'), 'THEME04'), ('Fingers', lambda b: b.startswith(rg.FINGERS + ('thumb',)), 'THEME03'), ('Face (eyes, ears, mouth)', lambda b: b.startswith(('eye', 'ear', 'Mouth')), 'THEME01'), ('Helpers (automatic)', lambda b: 'twist' in b, 'THEME10')):
        q = arm.collections.new(n); [(q.assign(arm.bones[b]), setattr(arm.bones[b].color, 'palette', colr)) for b in N if test(b)]
    arm.display_type = 'STICK'; rig.show_in_front = True
    for o in col.objects:
        if o is body:
            for i, b in enumerate(N):
                g = o.vertex_groups.new(name=b); k = np.nonzero(W[:, i] > 0)[0]
                for v in k: g.add([int(v)], float(W[v, i]), 'REPLACE')
        else: o.vertex_groups.new(name=ck.PART_BONE[o.name]).add(list(range(len(o.data.vertices))), 1, 'REPLACE')
        m = o.modifiers.new('CreatureRig', 'ARMATURE'); m.object = rig; o.parent = rig
    say('rig built,', len(N), 'bones')
    # ---- Blender itself must agree with the numbers used in the checks
    err = {}; W4 = W
    for n, e in (('neutral', 'neutral'), ('overhead', 'happy'), ('climb', 'viseme_A'), ('land', 'sad'), ('curl_up', 'eyes_closed'), ('look_far', 'angry'), ('grip_full', 'neutral'), ('tail_s', 'viseme_U'), ('fall_flail', 'surprised'), ('app_walk_2', 'viseme_E'), ('app_climb_6', 'viseme_I'), ('run', 'viseme_O')):
        G, O = set_pose(rig, J, PO[n], mf.FULL.get(n and e, {}), body); Y = rg.skin(mf.blend(X, K, mf.FULL[e]), J, W, G, O); q = 0
        for k, b in ck.PART_BONE.items(): v = mf.blend(P[k]['v'], P[k]['shapes'], mf.FULL[e]); q = max(q, float(np.abs(evaluated(bpy.data.objects[k]) - ((v - J[b]['head']) @ G[b].T + O[b])).max()))
        err[f'{n}+{e}'] = round(max(q, float(np.abs(evaluated(body) - Y).max())), 7)
    set_pose(rig, J, rg.Pose(), {}, body); assert max(err.values()) < 2e-5, err; say('Blender agrees with the checks, largest difference', max(err.values()))
    # ---- forearm twist follows half of the hand's roll by itself
    for s in 'LR':
        pb = rig.pose.bones['forearm_twist.' + s]; pb.rotation_mode = 'XYZ'; d = pb.driver_add('rotation_euler', 1).driver; d.type = 'SCRIPTED'; v = d.variables.new(); v.name = 'roll'; v.type = 'TRANSFORMS'; q = v.targets[0]; q.id = rig; q.bone_target = 'paw_hand.' + s; q.transform_type = 'ROT_Y'; q.rotation_mode = 'SWING_TWIST_Y'; q.transform_space = 'LOCAL_SPACE'; d.expression = 'roll * 0.5'
    tw = {}
    for n in ('overhead', 'climb', 'hang_one_arm', 'descend', 'grip'):
        set_pose(rig, J, PO[n], twist=False); bpy.context.view_layer.update(); G, O = rg.solve(J, PO[n]); e = rig.evaluated_get(bpy.context.evaluated_depsgraph_get()); tw[n] = round(max(math.degrees(Matrix((G['forearm_twist.' + s] @ J['forearm_twist.' + s]['M']).tolist()).to_quaternion().rotation_difference(e.pose.bones['forearm_twist.' + s].matrix.to_quaternion()).angle) for s in 'LR'), 1)
    set_pose(rig, J, rg.Pose(), {}, body, twist=False)
    rig['joint_limits'] = json.dumps(rg.LIMITS); rig['note'] = 'Milestone 4 rig on the approved M3_face_v2. Bone names of the app character v12 are kept.'; body.data['note'] = 'M3_face_v2 mesh and sliders, unchanged; skin weights added in Milestone 4'; bpy.context.scene.objects['Backdrop'].location.z = 0; bpy.context.view_layer.objects.active = rig; bpy.ops.wm.save_as_mainfile(filepath=BLEND, compress=True); bak = BLEND + '1'; os.path.exists(bak) and os.remove(bak)
    # ---- read the saved file back: nothing of the approved face may have changed
    bpy.ops.wm.open_mainfile(filepath=BLEND); body = bpy.data.objects['Character']; col = bpy.data.collections['M3_Character']; now = {(o.name, k): v for o in col.objects for k, v in ([(b.name, co(b.data)) for b in o.data.shape_keys.key_blocks] if o.data.shape_keys else [('Basis', co(o.data.vertices))])}; diff = max(float(np.abs(now[k] - M3[k]).max()) for k in M3); say('saved', BLEND)
    kept = dict(base_file='milestones/M3_face_v2/M3_face_v2.blend', same_parts_and_sliders=set(now) == set(M3), largest_difference_in_any_stored_position=diff, sliders=len(body.data.shape_keys.key_blocks) - 1, slider_order_unchanged=[k.name for k in body.data.shape_keys.key_blocks][1:] == mf.KEYS, opens_neutral=all(k.value == 0 for k in body.data.shape_keys.key_blocks[1:]) and float(np.abs(evaluated(body) - M3['Character', 'Basis']).max()) < 1e-6)
    C = ck.Check(Fc, P, K, J, W, mr.weights(R)); inf = (W > 0).sum(1); par = {b: j['parent'] for b, j in J.items()}; mir = np.abs(W - W[Fc.mirror][:, mw.flips(J)]).max()
    rep = dict(approved_face_kept=kept, skeleton=dict(bones=len(N), v12_bones_present=[b for b in rg.V12 if b in N] == rg.V12, new_bones=[b for b in N if b not in rg.V12], parents=par, bone_axis_error_in_blender=axis_err), weights=dict(max_bones_per_vertex=int(inf.max()), largest_sum_error=float(np.abs(W.sum(1) - 1).max()), left_right_difference=float(mir), vertices_without_weight=int((inf == 0).sum())), blender_vs_check_numbers=err, automatic_forearm_twist_off_by_degrees=tw, joint_limits=rg.LIMITS)
    say('checking'); rep['face_on_moving_body'] = C.face(PO, mf.FULL, mf.KEYS); rep['mouth_bones'] = C.mouth_bones(None); rep['arm_raise_limit'] = C.arm_limit(); rep['poses'] = C.poses(PO)
    b, a = ([v[k] for v in rep['poses'].values() if k in v] for k in ('before', 'after')); both = [v for v in rep['poses'].values() if 'before' in v]; s_ = lambda L, k: sum(e[k] for e in L); rep['summary'] = dict(poses_compared=len(both), poses_total=len(rep['poses']), **{w: dict(worst_stretch=max(v[w]['max_stretch'] for v in both), worst_neck_stretch=max(v[w]['neck_max_stretch'] for v in both), edges_stretched_over_1_8=sum(v[w]['edges_stretched_over_1_8'] for v in both), folded_faces=sum(v[w]['folded_faces'] for v in both), poses_with_folds=sum(v[w]['folded_faces'] > 0 for v in both), head_or_cheek_contacts=sum(v[w]['head_through_arm'] + v[w]['cheek_tufts_through_arm'] + v[w]['head_or_tufts_through_chest'] for v in both)) for w in ('before', 'after')}, app_poses=dict(worst_stretch=max(e['after']['max_stretch'] for n, e in rep['poses'].items() if n.startswith('app_')), folded_faces={n: e['after']['folded_faces'] for n, e in rep['poses'].items() if n.startswith('app_') and e['after']['folded_faces']}, head_or_cheek_contacts=sum(e['after']['head_through_arm'] + e['after']['cheek_tufts_through_arm'] + e['after']['head_or_tufts_through_chest'] for n, e in rep['poses'].items() if n.startswith('app_'))))
    old = json.load(open(f'{OUT}/report.json')) if os.path.exists(f'{OUT}/report.json') else {}; rep.update({k: v for k, v in old.items() if k not in rep}); json.dump(rep, open(f'{OUT}/report.json', 'w'), indent=1); say('done', json.dumps(rep['summary'])); print(json.dumps({k: rep[k] for k in ('approved_face_kept', 'weights', 'automatic_forearm_twist_off_by_degrees', 'face_on_moving_body')}))
else: exec(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'm4_render.py')).read())
