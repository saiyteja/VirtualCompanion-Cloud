"""Measurements for the Milestone 3 face. Every number in report.json comes from here."""
import numpy as np, math
import bpy
from mathutils import Vector
from mathutils.bvhtree import BVHTree
from scipy.spatial import cKDTree
import m2_body as mb, m2_rig as mr, m3_face as mf
from m2_body import A
tree = lambda v, f: BVHTree.FromPolygons(np.asarray(v, float).tolist(), [tuple(int(i) for i in q) for q in f])
def report(Fc, P, K, expr, posed, POSES):
    X, Q, E = Fc.v, Fc.f, Fc.E; Hh = float(X[:, 2].max()); T = np.array([t.strip('J-') for t in Fc.tag]); rep = {}
    # ---- Milestone 2 kept
    old = Fc.oldf; fr = np.r_[Fc.free, Fc.free[Fc.add]]; mv = np.where(old >= 0, np.linalg.norm(X - Fc.R2['v'][np.maximum(old, 0)], axis=1), 1); keep = mv < 1e-9; hz = X[:, 2] > Fc.H[2] + .08; body = ~np.isin(T, ['head', 'ear']); hd2 = np.isin([t.strip('J-') for t in Fc.R2['tag']], ['head', 'ear'])
    rep['milestone_2_preserved'] = dict(vertices_in_m2=len(Fc.R2['v']), kept_exactly=int(keep.sum()), moved_at_ears=int((~keep & (old >= 0) & hz & ~fr).sum()), moved_on_face=int((~keep & (old >= 0) & fr).sum()), moved_elsewhere=int((~keep & (old >= 0) & ~fr & ~hz).sum()), body_vertices_below_head=int((~hd2).sum()), body_vertices_moved=int((np.linalg.norm(X[body & (old >= 0)] - Fc.R2['v'][old[body & (old >= 0)]], axis=1) > 1e-6).sum()))
    hw = lambda v, m: float(v[m][:, 0].max() - v[m][:, 0].min()); hm = T == 'head'; h2 = np.array([t.strip('J-') for t in Fc.R2['tag']]) == 'head'; rep['proportions'] = dict(height=round(Hh, 4), height_m2=round(float(Fc.R2['v'][:, 2].max()), 4), head_width_percent=round(100 * hw(X, hm) / Hh, 1), head_width_percent_m2=round(100 * hw(Fc.R2['v'], h2) / float(Fc.R2['v'][:, 2].max()), 1), approved_concept_head_width_percent=32.4)
    # ---- mesh
    ek = {}; bad = 0
    for q in Q:
        for i in range(4): k = (int(q[i]), int(q[(i + 1) % 4])); bad += k in ek; ek[k] = 1
    tri = {n: int(sum(len(q) - 2 for q in p['f'])) for n, p in P.items()}
    def folds(Y): p = Y[Q]; a = np.cross(p[:, 1] - p[:, 0], p[:, 2] - p[:, 0]); b = np.cross(p[:, 2] - p[:, 0], p[:, 3] - p[:, 0]); return (a * b).sum(1) <= 0
    rep['mesh'] = dict(skin_vertices=len(X), skin_quads=len(Q), skin_triangles=2 * len(Q), quads_percent=100.0, regular_vertices_percent=round(float(100 * np.mean(Fc.deg == 4)), 2), open_edges_at_eye_sockets=int(sum((b, a) not in ek for a, b in ek)), inconsistent_edges=int(bad), folded_faces=int(folds(X).sum()), symmetry_error=float(np.abs(X - X[Fc.mirror] * mf.FLIP).max()), parts_triangles=tri, total_triangles=2 * len(Q) + sum(tri.values()))
    def wrong(v, f):      # triangles of an added part that face against their neighbours
        c = {}
        for q in f:
            for e in zip(q, tuple(q[1:]) + tuple(q[:1])): k = (int(e[0]), int(e[1])); c[k] = c.get(k, 0) + 1
        return sum(k > 1 for k in c.values())
    rep['mesh']['parts_edges_with_wrong_facing'] = {n: wrong(p['v'], p['f']) for n, p in P.items()}
    rep['mesh']['parts_open_edges'] = {n: (lambda e: sum((b, a) not in e for a, b in e))({(int(a), int(b)) for q in p['f'] for a, b in zip(q, tuple(q[1:]) + tuple(q[:1]))}) for n, p in P.items()}
    rep['mesh']['parts_volume_positive'] = {n: bool(sum(np.dot(p['v'][q[0]], np.cross(p['v'][q[i]], p['v'][q[i + 1]])) for q in p['f'] for i in range(1, len(q) - 1)) > 0) for n, p in P.items() if 'Highlight' not in n}
    # ---- every facial shape and every full expression
    T0 = tree(X, Q); pr0 = {(a, b) for a, b in T0.overlap(T0) if a < b and not set(Q[a]) & set(Q[b])}; rn = {}; [rn.setdefault(int(i), k) for k, v in Fc.ring.items() for i in v]; lid = np.zeros(Fc.nh, bool); lid[Fc.rings('crease', 'lid3', 'lid2', 'lid1', 'rim', 'rimb', 'sock1', 'sock2')] = True; lid = np.r_[lid, lid[Fc.add]]; l0 = np.linalg.norm(X[E[:, 0]] - X[E[:, 1]], axis=1); skin = ~(lid[E].all(1)); n0 = np.cross(X[Q[:, 2]] - X[Q[:, 0]], X[Q[:, 3]] - X[Q[:, 1]])
    cav = np.zeros(Fc.nh, bool); cav[Fc.rings('L5', 'C1', 'C2', 'C3', 'C4', 'cap')] = True; cav = np.r_[cav, cav[Fc.add]]; lining = cav[Q].any(1); SHUT = ('neutral', 'eyes_closed', 'smile', 'half_blink')     # roots sit in the mouth lining on purpose
    nr = np.zeros(Fc.nh, bool); nr[Fc.rings('lid1', 'rim', 'rimb', 'sock1', 'sock2', 'L2', 'L3', 'L4', 'L5')] = True; nr = np.r_[nr, nr[Fc.add]]; near = nr[Q].all(1)
    vis = []   # points on the front of the eyeballs, seen from five directions
    for s, g in (('Eye_L', 1), ('Eye_R', -1)): v = P[s]['v']; r = v - P[s]['c']; vis.append(v[(r @ (Fc.ef * np.array([g, 1, 1]))) > .45 * mf.EYE_R])
    vis = np.vstack(vis + [P['Eye_Highlight_L']['v'], P['Eye_Highlight_R']['v']]); dirs = [np.array([math.sin(a) * math.cos(e), -math.cos(a) * math.cos(e), math.sin(e)]) for a, e in np.radians([(0, 0), (35, 0), (-35, 0), (0, 25), (0, -25)])]
    def seen(t): return int(sum(t.ray_cast(Vector(p + d * 1e-4), Vector(d))[0] is None for d in dirs for p in vis))
    rep['shapes'] = {}
    for n in list(mf.FULL) + [k for k in mf.KEYS if k not in ('Mouth_Close', 'Mouth_Seal_Corrective')]:
        Y, pv = expr(n); t = tree(Y, Q); pr = {(a, b) for a, b in t.overlap(t) if a < b and not set(Q[a]) & set(Q[b])}; r = np.linalg.norm(Y[E[:, 0]] - Y[E[:, 1]], axis=1) / l0; r = r[skin & (l0 > .002)]; e = dict(largest_move_percent=round(100 * float(np.linalg.norm(Y - X, axis=1).max()) / Hh, 2), folded_faces=int(folds(Y).sum()), max_skin_stretch=round(float(r.max()), 2), min_skin_stretch=round(float(r.min()), 2), lips_or_lids_touching=sum(1 for a, b in pr if near[a] and near[b]), other_skin_overlaps=sum(1 for a, b in pr if not (near[a] and near[b])))
        for k in ('Teeth_Upper', 'Teeth_Lower', 'Tongue'): e[k.lower() + '_through_lips'] = len({a for a, b in t.overlap(tree(pv[k], P[k]['f'])) if not lining[a]}); mt = np.vstack([pv[k] for k in ('Teeth_Upper', 'Teeth_Lower', 'Tongue')])
        if n in SHUT: e['teeth_or_tongue_visible'] = int(sum(t.ray_cast(Vector(p_ + d_ * 1e-4), Vector(d_))[0] is None for d_ in dirs for p_ in mt))
        e['teeth_touching_teeth'] = len(tree(pv['Teeth_Upper'], P['Teeth_Upper']['f']).overlap(tree(pv['Teeth_Lower'], P['Teeth_Lower']['f']))); e['eyeball_through_lids'] = len({a for k in ('Eye_L', 'Eye_R') for a, b in t.overlap(tree(P[k]['v'], P[k]['f']))}); up, lo = Y[Fc.ring['L4'][:mf.IC + 1]], Y[Fc.ring['L4'][mf.IC:]][::-1]; e['mouth_opening_percent'] = round(100 * float(max(0, max(np.interp(q, up[:, 0], up[:, 2]) - np.interp(q, lo[:, 0], lo[:, 2]) for q in np.linspace(0, up[-1, 0] * .95, 9)))) / Hh, 2); e['mouth_width_percent'] = round(200 * float(Y[Fc.ring['L4'][mf.IC], 0]) / Hh, 2)
        if n in ('eyes_closed', 'neutral', 'half_blink'): e['eye_points_visible_of'] = [seen(t), len(vis) * 5]
        rep['shapes'][n] = e
    # ---- speech: how far apart the five shapes are, and every blend a lip-sync would pass through
    V5 = ['Viseme_' + k for k in 'AEIOU']; lipr = Fc.rings('L2', 'L3', 'L4'); lp = {k: K[k][lipr] - X[lipr] for k in V5}; sp = {}
    for k in V5: L = K[k][Fc.ring['L4']]; sp[k] = dict(mouth_width_percent=round(200 * float(L[mf.IC, 0]) / Hh, 2), opening_percent=round(100 * float(L[0, 2] - L[-1, 2]) / Hh, 2), lips_forward_percent=round(-100 * float((K[k][Fc.ring['L3']][[0, -1], 1] - X[Fc.ring['L3']][[0, -1], 1]).mean()) / Hh, 2))
    dist = {f'{a[-1]}-{b[-1]}': round(100 * float(np.sqrt(((lp[a] - lp[b]) ** 2).sum(1).mean())) / Hh, 2) for i, a in enumerate(V5) for b in V5[i + 1:]}; mix = {}
    MIX = {f'{a[-1]}{b[-1]}_half': {a: .5, b: .5} for i, a in enumerate(V5) for b in V5[i + 1:]}; MIX.update({f'{a[-1]}_half': {a: .5} for a in V5}); mood = dict(happy=dict(Brow_Happy=1, Lid_Happy=1), sad=dict(Brow_Sad=1, Lid_Sad=1), angry=dict(Brow_Angry=1, Lid_Angry=1), surprised=dict(Eye_Wide=1), blink=dict(Blink_Left_Full=1, Blink_Right_Full=1), half_blink=dict(Blink_Left_Mid=1, Blink_Right_Mid=1))
    MIX.update({f'{a[-1]}+{m}': {a: 1, **w} for a in V5 for m, w in mood.items()}); MIX.update({f'smiling_{a[-1]}': {a: .8, 'Mouth_Smile': .5} for a in V5})
    for m in ('Happy', 'Sad', 'Angry'):      # blinking during a mood: the Lid slider fades out while the blink closes, or both are simply added
        MIX[f'blink_{m}_half_faded'] = {'Brow_' + m: 1, 'Lid_' + m: .5, 'Blink_Left_Mid': 1, 'Blink_Right_Mid': 1}; MIX[f'blink_{m}_half_added'] = {'Brow_' + m: 1, 'Lid_' + m: 1, 'Blink_Left_Mid': 1, 'Blink_Right_Mid': 1}; MIX[f'blink_{m}_full_added'] = {'Brow_' + m: 1, 'Lid_' + m: 1, 'Blink_Left_Full': 1, 'Blink_Right_Full': 1}
    for n, w in MIX.items():
        Y = mf.blend(X, K, w); t = tree(Y, Q); pv = {k: mf.blend(P[k]['v'], P[k]['shapes'], w) for k in ('Teeth_Upper', 'Teeth_Lower', 'Tongue')}; pr = [(a, b) for a, b in t.overlap(t) if a < b and not set(Q[a]) & set(Q[b])]
        mix[n] = dict(folded_faces=int(folds(Y).sum()), other_skin_overlaps=sum(1 for a, b in pr if not (near[a] and near[b])), teeth_or_tongue_through_lips=sum(len({a for a, b in t.overlap(tree(v, P[k]['f'])) if not lining[a]}) for k, v in pv.items()), eyeball_through_lids=len({a for k in ('Eye_L', 'Eye_R') for a, b in t.overlap(tree(P[k]['v'], P[k]['f']))}) , teeth_touching_teeth=len(tree(pv['Teeth_Upper'], P['Teeth_Upper']['f']).overlap(tree(pv['Teeth_Lower'], P['Teeth_Lower']['f']))))
    rep['speech'] = dict(shapes=sp, lip_difference_percent_of_height=dist, closest_pair=min(dist, key=dist.get), blends_checked=sum('_added' not in n for n in mix), blends_with_problems={n: {a: b for a, b in e.items() if b} for n, e in mix.items() if any(e.values()) and '_added' not in n}, blink_added_to_mood_without_fading_the_lid_slider={n: e for n, e in mix.items() if '_added' in n})
    # ---- blink path: Mid then Full, as cross-faded weights
    out = np.nonzero(np.isin([rn.get(int(q), '') for q in range(Fc.nh)], ['lid3', 'lid2', 'lid1', 'rim']))[0]; fq = np.array([q for q in Fc.Qh if np.isin(q, out).all()]); path = {}; g_ = lambda k: mf.blend(Fc.v, K, k)[:Fc.nh]; w_ = lambda t: dict(Blink_Left_Mid=t * 2 if t <= .5 else 2 - 2 * t, Blink_Left_Full=0 if t <= .5 else 2 * t - 1)
    for t in np.linspace(0, 1, 11): Y = g_(w_(t)); s = np.vstack([Y[fq].mean(1), (Y[fq] + Y[np.roll(fq, 1, 1)]).reshape(-1, 3) / 2, Y[out]]); path[f'{t:.1f}'] = round(1000 * float((np.linalg.norm(s - Fc.ec, axis=1) - mf.EYE_R).min()) / Hh, 2)
    Y = g_(dict(Blink_Left_Full=.65)); one = round(1000 * float((np.linalg.norm(Y[fq].mean(1) - Fc.ec, axis=1) - mf.EYE_R).min()) / Hh, 2); rep['blink'] = dict(lid_clearance_over_eyeball_permille_by_step=path, full_key_alone_at_65_percent=one, note='positive = lid surface stays outside the eyeball')
    # ---- head turns, nods and raised arms
    grp = np.array(list(mr.skeleton())); J, BN, W = mr.weights(dict(v=X, f=Q, tag=Fc.tag, E=E, deg=Fc.deg, mirror=Fc.mirror, B=Fc.B)); G = np.array(BN)[W.argmax(1)]; arm = np.array([g.startswith(('upper_arm', 'forearm', 'paw_hand', 'index', 'middle', 'little', 'thumb')) for g in G]); chest = np.isin(G, ['chest', 'spine', 'shoulder.L', 'shoulder.R']); head = (G == 'head'); fa, fh, fc = (Q[m[Q].all(1)] for m in (arm, head, arm | chest)); rep['poses'] = {}; old_t = [(p.p, p.r) for g, p in Fc.B.tufts if g == 'head' and abs(p.p[0][0]) > .06]; from m2_rig import Pose
    def spikes(ts): return [mf.spike(p, r, None, 8, 7) for p, r in ts]
    ov, of = mf.join(spikes(old_t)); X2, Q2 = Fc.R2['v'], Fc.R2['f']; J2, B2, W2 = mr.weights(Fc.R2); G2 = np.array(B2)[W2.argmax(1)]; m2f = lambda m: Q2[m[Q2].all(1)]; a2 = np.array([g.startswith(('upper_arm', 'forearm', 'paw_hand', 'index', 'middle', 'little', 'thumb')) for g in G2]); f2 = (m2f(a2), m2f(G2 == 'head'), m2f(np.isin(G2, ['chest', 'spine', 'shoulder.L', 'shoulder.R'])))
    for n, p in POSES.items():
        for ex in (('neutral',) if n not in ('overhead', 'nod_down', 'climb') else ('neutral', 'mouth_open')):
            Y, pv = posed(ex, p); _, GG, OO = mr.skin(dict(v=X), J, BN, W, p); tv = pv['Cheek_Tufts']; ta = tree(Y, fa); e = dict(cheek_tufts_through_arm=len(ta.overlap(tree(tv, P['Cheek_Tufts']['f']))), head_through_arm=len(ta.overlap(tree(Y, fh))), head_or_parts_through_chest=len(tree(Y, Q[(chest)[Q].all(1)]).overlap(tree(Y, fh))) + len(tree(Y, fc).overlap(tree(tv, P['Cheek_Tufts']['f']))))
            e['cheek_tuft_gap_percent'] = round(100 * min(ta.find_nearest(Vector(q))[3] for q in tv) / Hh, 2)
            if n == 'overhead': o2 = (ov - J['head'][1]) @ GG['head'].T + OO['head']; e['old_concept_tufts_through_arm'] = len(ta.overlap(tree(o2, of))); e['fingertip_above_skull_percent'] = round(100 * float(Y[T == 'f1'][:, 2].max() - (Fc.H[2] + .1425)) / Hh, 1)
            Y2 = mr.skin(Fc.R2, J2, B2, W2, p)[0]; h2_ = tree(Y2, f2[1]); e['same_in_m2'] = [len(tree(Y2, f2[0]).overlap(h2_)), len(tree(Y2, f2[2]).overlap(h2_))]
            r = np.linalg.norm(Y[E[:, 0]] - Y[E[:, 1]], axis=1) / l0; nk = np.isin(G[E], ['neck', 'head', 'chest']).any(1); e['max_neck_stretch'] = round(float(r[nk & (l0 > .003)].max()), 2); rep['poses'][n + ('' if ex == 'neutral' else '+' + ex)] = e
    return rep
