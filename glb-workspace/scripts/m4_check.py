"""Measurements for the Milestone 4 rig. 'before' is the temporary Milestone 2 test rig on the same face and the same poses."""
import numpy as np, math
import bpy
from mathutils import Vector
from mathutils.bvhtree import BVHTree
from collections import Counter
import m2_rig as mr, m3_face as mf, m4_rig as rg
tree = lambda v, f: BVHTree.FromPolygons(np.asarray(v, float).tolist(), [tuple(int(i) for i in q) for q in f])
ARM = ('upper_arm', 'forearm', 'paw_hand', 'index', 'middle', 'little', 'thumb')
class Check:
    def __init__(s, Fc, P, K, J, W, old):
        s.X = np.asarray(Fc.v, float); s.Q, s.E, s.P, s.K, s.J, s.W, s.Fc = Fc.f, Fc.E, P, K, J, W, Fc; s.oJ, s.oB, s.oW = old; s.R = dict(v=s.X, f=s.Q); X, Q, E = s.X, s.Q, s.E; s.H = float(X[:, 2].max())
        s.g = np.array(s.oB)[s.oW.argmax(1)]; s.l0 = np.linalg.norm(X[E[:, 0]] - X[E[:, 1]], axis=1); s.fc = X[Q].mean(1); s.n0 = s.nrm(X); own = lambda m: Q[m[Q].all(1)]; s.arm = np.array([a.startswith(ARM) for a in s.g]); s.fa, s.fh = own(s.arm), own(s.g == 'head'); s.fb = own(np.isin(s.g, ['chest', 'spine', 'shoulder.L', 'shoulder.R'])); s.short = np.array([a.split('.')[0].rsplit('_0', 1)[0] for a in s.g])
        s.moved = np.max([np.abs(k - X).max(1) for k in K.values()], 0) > 1e-6
    def nrm(s, Y): Q = s.Q; return np.cross(Y[Q[:, 2]] - Y[Q[:, 0]], Y[Q[:, 3]] - Y[Q[:, 1]])
    def vol(s, Y): return float((Y[s.Q].mean(1) * s.nrm(Y)).sum() / 6)
    def new(s, p, X=None): G, O = rg.solve(s.J, p); return rg.skin(s.X if X is None else X, s.J, s.W, G, O), G, O
    def before(s, p, X=None): Y, G, O = mr.skin(dict(s.R, v=s.X if X is None else X), s.oJ, s.oB, s.oW, mr_pose(p)); return Y, G, O
    def one(s, Y, G, O, W, names, head0):
        Q, E, X = s.Q, s.E, s.X; Rv = np.einsum('vb,bij->vij', W, np.stack([G[b] for b in names])); ex = np.einsum('fij,fj->fi', Rv[Q].mean(1), s.n0); inv = (s.nrm(Y) * ex).sum(1) < 0; r = np.linalg.norm(Y[E[:, 0]] - Y[E[:, 1]], axis=1) / s.l0; big = s.l0 > .003; t = tree(Y, Q); C = Counter()
        for a, b in t.overlap(t):
            if a < b and not set(Q[a]) & set(Q[b]) and np.linalg.norm(s.fc[a] - s.fc[b]) > .045: C['/'.join(sorted((s.short[Q[a][0]], s.short[Q[b][0]])))] += 1
        ct = (s.P['Cheek_Tufts']['v'] - head0) @ G['head'].T + O['head']; tf = s.P['Cheek_Tufts']['f']; ta, th, tb, tt = tree(Y, s.fa), tree(Y, s.fh), tree(Y, s.fb), tree(ct, tf); nk = np.isin(s.g[E], ['neck', 'head', 'chest']).any(1)
        return dict(max_stretch=round(float(r[big].max()), 2), edges_stretched_over_1_8=int((r[big] > 1.8).sum()), neck_max_stretch=round(float(r[nk & big].max()), 2), folded_faces=int(inv.sum()), folded_where=dict(Counter(str(a) for a in s.short[Q[inv][:, 0]]).most_common(3)), volume_percent=round(100 * s.vol(Y) / s.vol(X), 1), head_through_arm=len(ta.overlap(th)), cheek_tufts_through_arm=len(ta.overlap(tt)), head_or_tufts_through_chest=len(tb.overlap(th)) + len(tb.overlap(tt)), body_parts_pressed_together=dict(C), cheek_gap_percent=round(100 * min(min(ta.find_nearest(Vector(q))[3] for q in ct), min(ta.find_nearest(Vector(q))[3] for q in Y[np.unique(s.fh)][::4])) / s.H, 2))
    def poses(s, PO):
        out = {}
        for n, p in PO.items():
            a = s.one(*s.new(p), s.W, list(s.J), s.J['head']['head']); app = n.startswith('app_'); out[n] = dict(after=a) if app else dict(before=s.one(*s.before(p), s.oW, s.oB, np.asarray(s.oJ['head'][1], float)), after=a)
        return out
    def face(s, PO, full, keys):
        """every face shape on every pose: the face must move with the head as one solid piece, i.e. look exactly as approved in M3"""
        h0 = s.J['head']['head']; worst = {}; hit = {}; act = {}; ni = list(s.J); solid = {'head', 'ear.L', 'ear.R', 'Mouth_Jaw', 'Mouth_LowerLip', 'Mouth_UpperLip', 'Mouth_Corner_L', 'Mouth_Corner_R'}; lone = 1 - s.W[:, [ni.index(b) for b in solid]].sum(1); W = s.W
        shapes = {**{k: {k: 1} for k in keys}, **full}; Xs = {k: mf.blend(s.X, s.K, w) for k, w in shapes.items()}
        for n, p in PO.items():
            G, O = rg.solve(s.J, p); A = np.einsum('vb,bij->vij', W, np.stack([G[b] for b in s.J])); T_ = np.einsum('vb,bi->vi', W, np.stack([O[b] - G[b] @ s.J[b]['head'] for b in s.J])); e = 0
            for k, Xk in Xs.items():
                m = np.abs(Xk - s.X).max(1) > 1e-6; m |= s.moved; Y = np.einsum('vij,vj->vi', A[m], Xk[m]) + T_[m]; e = max(e, float(np.linalg.norm(Y - ((Xk[m] - h0) @ G['head'].T + O['head']), axis=1).max()))
            worst[n] = e
        for n in ('nod_down', 'chin_down', 'land', 'climb', 'curl_up', 'look_far', 'walk_contact', 'fall', 'app_climb_2'):      # open mouths can reach the neck or chest
            for k in ('mouth_open', 'viseme_A', 'happy', 'surprised'):
                w = full.get(k); Y, G, O = s.new(PO[n], mf.blend(s.X, s.K, w)); c = len(tree(Y, s.fb).overlap(tree(Y, s.fh)));
                if c: hit[f'{n}+{k}'] = c
        return dict(face_shapes_tested=len(shapes), poses_tested=len(PO), combinations=len(shapes) * len(PO), vertices_moved_by_sliders=int(s.moved.sum()), slider_vertices_not_solid_with_head=int((lone[s.moved] > 1e-6).sum()), largest_face_distortion_in_any_combination=max(worst.values()), open_mouth_touching_chest=hit)
    def mouth_bones(s, near):
        """the five v12 mouth bones on their own, without sliders"""
        r = {}; pa = s.P; J = s.J; Q = s.Q; base = {(a, b) for a, b in tree(s.X, Q).overlap(tree(s.X, Q)) if a < b}
        for n, d in MOUTH_TESTS.items():
            p = rg.Pose(); [p.own(b, 0, a) for b, a in d.get('turn', {}).items()]; G, O = rg.solve(J, p)
            for b, v in d.get('move', {}).items(): O[b] = O[b] + np.asarray(v)
            Y = rg.skin(s.X, J, s.W, G, O); f0 = s.nrm(s.X); inv = int(((s.nrm(Y) * f0).sum(1) < 0).sum()); m = np.linalg.norm(Y - s.X, axis=1); t = tree(Y, Q); cav = np.zeros(s.Fc.nh, bool); cav[s.Fc.rings('L5', 'C1', 'C2', 'C3', 'C4', 'cap')] = True; cav = np.r_[cav, cav[s.Fc.add]]; lin = cav[Q].any(1); bad = 0
            for k in ('Teeth_Upper', 'Teeth_Lower', 'Tongue'): b = PART_BONE[k]; v = (pa[k]['v'] - J[b]['head']) @ G[b].T + O[b]; bad += len({a for a, _ in t.overlap(tree(v, pa[k]['f'])) if not lin[a]})
            L = Y[s.Fc.ring['L4']]; r[n] = dict(largest_move_percent=round(100 * float(m.max()) / s.H, 2), folded_faces=inv, teeth_or_tongue_through_lips=bad, mouth_width_percent=round(200 * float(L[mf.IC, 0]) / s.H, 2), opening_percent=round(100 * float(L[0, 2] - L[-1, 2]) / s.H, 2))
        return r
    def arm_limit(s):
        """how far the arm can be raised before cheek or cheek fur touch it"""
        r = {}
        for tl in (0, 5, 10):
            for el in (20, 25, 30, 35, 40):
                c = math.cos(math.radians(el)); p = rg.Pose().arm('L', (c, .06, math.sin(math.radians(el))), (.07, -.12, 1), (0, -.06, 1), (.15, 1, .1), lift=min(34, 8 + el * .8)).r('neck', (0, 1, 0), tl * .35).r('head', (0, 1, 0), tl * .65); a = s.one(*s.new(p), s.W, list(s.J), s.J['head']['head']); r[f'arm {el} up, head tilted {tl} toward it'] = dict(contacts=a['head_through_arm'] + a['cheek_tufts_through_arm'], gap_percent=a['cheek_gap_percent'])
        return r
MOUTH_TESTS = dict(open_8=dict(turn=dict(Mouth_Jaw=8)), open_14=dict(turn=dict(Mouth_Jaw=14)), smile=dict(move=dict(Mouth_Corner_L=(.004, 0, .006), Mouth_Corner_R=(-.004, 0, .006))), corners_down=dict(move=dict(Mouth_Corner_L=(-.001, 0, -.005), Mouth_Corner_R=(.001, 0, -.005))), open_smile=dict(turn=dict(Mouth_Jaw=10), move=dict(Mouth_Corner_L=(.004, 0, .005), Mouth_Corner_R=(-.004, 0, .005))))
PART_BONE = dict(Eye_L='eye.L', Eye_R='eye.R', Teeth_Lower='Mouth_Jaw', Tongue='Mouth_Jaw'); PART_BONE.update({k: 'head' for k in ('Eye_Highlight_L', 'Eye_Highlight_R', 'Nose', 'Teeth_Upper', 'Brows', 'Cheek_Tufts', 'Hair_Tuft')})
def mr_pose(p): q = mr.Pose(ground=p.ground); q.rot, q.aim = dict(p.rot), dict(p.aim); return q
