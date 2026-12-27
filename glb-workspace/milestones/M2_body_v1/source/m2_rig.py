"""TEMPORARY test rig for Milestone 2 pose checks (plain linear skinning, max 4 weights, like the app). Not the final rig."""
import numpy as np, math
import m2_body as mb
from m2_body import A, unit, F
Z = lambda x, a, b: (lambda t: t * t * (3 - 2 * t))(np.clip((x - a) / (b - a), 0, 1))
TJ = [mb.TB + mb.TD * mb.TL * k / 5 for k in range(6)]
def skeleton():
    J = {'root': (None, A(0, 0, 0)), 'hips': ('root', A(0, .012, .362)), 'spine': ('hips', A(0, .010, .432)), 'chest': ('spine', A(0, .006, .500)), 'neck': ('chest', A(0, .004, .604)), 'head': ('neck', A(0, .002, .640))}
    for k in range(5): J[f'tail_0{k + 1}'] = ('hips' if k == 0 else f'tail_0{k}', TJ[k])
    L = {'shoulder': ('chest', A(.022, .008, .580)), 'upper_arm': ('shoulder', mb.S), 'forearm': ('upper_arm', mb.EL), 'paw_hand': ('forearm', mb.WR), 'thigh': ('hips', mb.HIP), 'shin': ('thigh', mb.KNEE), 'paw_foot': ('shin', mb.ANK), 'toe': ('paw_foot', A(mb.ANK[0] + .003, -.032, .016))}
    for i, n in enumerate(('index', 'middle', 'little')): b, m, t = mb.finger(i); L[n + '_01'] = ('paw_hand', b + unit(m - b) * .007); L[n + '_02'] = (n + '_01', m)
    b, m, t = mb.thumb(); L['thumb_01'] = ('paw_hand', b + unit(m - b) * .008); L['thumb_02'] = ('thumb_01', m)
    for s, g in (('L', 1), ('R', -1)):
        for k, (p, c) in L.items(): J[f'{k}.{s}'] = (f'{p}.{s}' if p in L else p, c * A(g, 1, 1))
    return J
def weights(R):
    X, tag, E = R['v'], R['tag'], R['E']; J = skeleton(); B = list(J); ix = {b: i for i, b in enumerate(B)}; n = len(X); W = np.zeros((n, len(B))); T = np.array([t.strip('J-') for t in tag])
    x = np.abs(X[:, 0]); P = X * A(1, 1, 1); P[:, 0] = x; side = np.where(X[:, 0] >= 0, 'L', 'R'); z = X[:, 2]
    arm = np.isin(T, ['arm', 'palm', 'f0', 'f1', 'f2', 'thumb']); leg = np.isin(T, ['leg', 'foot', 't0', 't1', 't2']); head = np.isin(T, ['head', 'ear']); tail = T == 'tail'; core = ~(arm | leg)
    # membership of the limbs, blended across the shoulder, hip and tail root
    ma = Z((P - mb.S) @ unit(A(.90, 0, -.43)), -.042, .044) * np.where(arm, 1, Z(z, .490, .565)) * ~head * ~leg; ma = np.maximum(ma, arm * Z((P - mb.S) @ mb.D1, .02, .06))
    dT = unit(mb.KNEE - mb.HIP); ml = Z((P - mb.HIP) @ unit(dT + A(.25, 0, 0)), -.006, .066) * Z(x, .004, .040) * ~arm * ~tail * ~head
    ml = np.where(leg, np.maximum(ml, Z((P - mb.HIP) @ dT, .05, .09)), ml); q = X - mb.TB; ax = q @ mb.TD; rad = np.linalg.norm(q - ax[:, None] * mb.TD, axis=1); mt = Z(ax, -.004, .034) * np.where(tail, 1, Z(rad, .050, .032)) * (X[:, 1] > .03)
    trunk = np.clip(1 - ma - ml - mt, 0, 1)
    s1, s2, s3, s4 = Z(z, .395, .465), Z(z, .465, .540), np.where(head, 1, Z(z, .592, .622)), np.where(head, 1, Z(z, .618, .650)); cl = Z(x, .022, .085) * Z(z, .480, .570) * ~head * .9
    def put(b, w): W[:, ix[b]] += w
    put('hips', trunk * (1 - s1)); put('spine', trunk * s1 * (1 - s2)); put('neck', trunk * s3 * (1 - s4)); put('head', trunk * s4); c = trunk * s1 * s2 * (1 - s3); put('chest', c * (1 - cl)) 
    for s in 'LR': W[side == s, ix['shoulder.' + s]] += (c * cl)[side == s]
    t = [mt] + [Z(ax - mb.TL * k / 5, -.036, .036) for k in range(1, 5)] + [np.zeros(n)]
    for k in range(5): put(f'tail_0{k + 1}', mt * (np.prod([t[j] for j in range(1, k + 1)], 0) if k else 1) * (1 - t[k + 1]))
    bis = lambda a, b: unit(a + b); fo = Z((P - mb.EL) @ bis(mb.D1, mb.D2), -.021, .021); ha = Z((P - mb.WR) @ mb.HD, -.016, .012); dN = unit(mb.ANK - mb.KNEE); sh = Z((P - mb.KNEE) @ bis(dT, dN), -.024, .024); ft = np.where(np.isin(T, ['t0', 't1', 't2']) | (P[:, 1] < -.02) & leg & (z < .06), 1, Z((P - mb.ANK) @ unit(dN * .5 + A(0, -.25, -.5)), -.026, .012)); to = Z(-P[:, 1], .020, .044) * np.isin(T, ['foot', 't0', 't1', 't2'])
    fing = np.zeros(n); FW = {}
    for i, nm in enumerate(('index', 'middle', 'little', 'thumb')):
        b, m, tip = mb.finger(i) if i < 3 else mb.thumb(); d0, d1 = unit(m - b), unit(tip - m); r = T == (f'f{i}' if i < 3 else 'thumb'); a = r * Z((P - b) @ d0, -.002, .015); c_ = r * Z((P - m) @ bis(d0, d1), -.0075, .0075); FW[nm] = (a, c_); fing += a
    for s in 'LR':
        k = side == s; g = lambda b, w: W.__setitem__((k, ix[f'{b}.{s}']), W[k, ix[f'{b}.{s}']] + w[k])
        g('upper_arm', ma * (1 - fo)); g('forearm', ma * fo * (1 - ha)); g('paw_hand', ma * fo * ha * (1 - fing)); g('thigh', ml * (1 - sh)); g('shin', ml * sh * (1 - ft)); g('paw_foot', ml * sh * ft * (1 - to)); g('toe', ml * sh * ft * to)
        for nm, (a, c_) in FW.items(): g(nm + '_01', ma * fo * ha * a * (1 - c_)); g(nm + '_02', ma * fo * ha * a * c_)
    deg = R['deg'][:, None]; big = np.linalg.norm(P - (mb.S + A(.004, 0, -.01)), axis=1) < .098; hipz = np.linalg.norm(P - (mb.HIP + A(0, 0, -.04)), axis=1) < .085
    for it in range(26):
        N = np.zeros_like(W); np.add.at(N, E[:, 0], W[E[:, 1]]); np.add.at(N, E[:, 1], W[E[:, 0]]); a = np.where(big | hipz & (it < 9), .5, .5 if it < 2 else 0)[:, None]; W = W * (1 - a) + a * N / deg
    o = np.argsort(-W, 1)[:, 4:]; np.put_along_axis(W, o, 0, 1); W /= W.sum(1, keepdims=True); return J, B, W
def rot(ax, deg): a = math.radians(deg); x, y, z = unit(ax); K = np.array([[0, -z, y], [z, 0, -x], [-y, x, 0]], float); return np.eye(3) + math.sin(a) * K + (1 - math.cos(a)) * K @ K
def frame(d, n): d = unit(d); n = unit(np.asarray(n, F) - d * float(np.asarray(n, F) @ d)); return np.stack([d, n, np.cross(d, n)], 1).astype(float)
class Pose:
    """local rotations (about rest world axes) or world aims (limb direction + hinge) per bone"""
    def __init__(s, **k): s.rot = {}; s.aim = {}; s.ground = k.get('ground', False)
    def r(s, b, ax, d): s.rot[b] = rot(ax, d) @ s.rot.get(b, np.eye(3)); return s
    def tail(s, up=(0,) * 5, sidew=(0,) * 5):
        for k in range(5): s.r(f'tail_0{k + 1}', (1, 0, 0), up[k]); s.r(f'tail_0{k + 1}', (0, 0, 1), sidew[k])
        return s
    def arm(s, sd, d1, d2, hd=None, back=None, lift=0, curl=0, fwd=0, hinge=None):
        g = 1 if sd == 'L' else -1; m = A(g, 1, 1); r = lambda v: None if v is None else A(*v) * m
        s.r(f'shoulder.{sd}', (0, -g, 0), lift); s.r(f'shoulder.{sd}', (0, 0, -g), fwd); s.aim['arm.' + sd] = (r(d1), r(d2), r(hd), r(back), r(hinge)); s.fing(sd, curl); return s
    def fing(s, sd, c, th=None):
        g = 1 if sd == 'L' else -1; ax = mb.SIDE * A(g, 1, 1); sgn = -g   # curl toward the palm
        for n in ('index', 'middle', 'little'): s.r(f'{n}_01.{sd}', ax, sgn * c); s.r(f'{n}_02.{sd}', ax, sgn * c * 1.05)
        ta = unit(np.cross(unit(mb.thumb()[1] - mb.thumb()[0]), -mb.BACK * .75 - mb.SIDE * .65)) * A(1, g, g) * 1; th = c * .45 if th is None else th
        s.r(f'thumb_01.{sd}', ta, th); s.r(f'thumb_02.{sd}', ta, th * 1.1); return s
    def leg(s, sd, d1, d2, foot=None, toe=0): g = 1 if sd == 'L' else -1; m = A(g, 1, 1); s.aim['leg.' + sd] = (A(*d1) * m, A(*d2) * m, None if foot is None else A(*foot) * m); s.r(f'toe.{sd}', (1, 0, 0), -toe); return s
def solve(J, p):
    G, O = {}, {}
    for b, (par, c) in J.items():
        Rp, Tp = (np.eye(3), np.zeros(3)) if par is None else (G[par], O[par]); L = p.rot.get(b, np.eye(3)); n, _, sd = b.partition('.'); g = 1 if sd == 'L' else -1; m = A(g, 1, 1); Rg = Rp @ L
        a = p.aim.get('arm.' + sd) if n in ('upper_arm', 'forearm', 'paw_hand') else p.aim.get('leg.' + sd) if n in ('thigh', 'shin', 'paw_foot') else None
        if a is not None and n in ('upper_arm', 'forearm', 'paw_hand'):
            D1, D2, HD, BK = mb.D1 * m, mb.D2 * m, mb.HD * m, mb.BACK * m; h0 = unit(np.cross(mb.D1, mb.D2)) * A(1, g, g); d1, d2, hd, bk, hg = a; h1 = np.cross(d1, d2) if hg is None else hg
            if n == 'upper_arm': Rg = frame(d1, h1) @ frame(D1, h0).T
            else:
                Rf = frame(d2, h1) @ frame(D2, h0).T
                if n == 'forearm':
                    if bk is not None: # share half of the hand's roll with the forearm, as a real twist setup will
                        cur = Rf @ BK; u = unit(d2); pr = lambda v: unit(v - u * float(v @ u)); c0, c1 = pr(cur), pr(bk); ang = math.degrees(math.atan2(float(np.cross(c0, c1) @ u), float(c0 @ c1))); p.twist = max(getattr(p, 'twist', 0), abs(ang)); Rf = rot(u, ang * .5) @ Rf
                    Rg = Rf
                elif hd is not None: Rg = frame(hd, bk if bk is not None else Rf @ BK) @ frame(HD, BK).T
        elif a is not None:
            d1, d2, ft = a; T0, N0 = unit(mb.KNEE - mb.HIP) * m, unit(mb.ANK - mb.KNEE) * m; h0 = np.cross(T0, N0); h1 = np.cross(d1, d2)
            if n == 'thigh': Rg = frame(d1, h1) @ frame(T0, h0).T
            elif n == 'shin': Rg = frame(d2, h1) @ frame(N0, h0).T
            elif ft is not None: Rg = frame(ft, (0, 0, 1) if abs(unit(ft)[2]) < .8 else (0, -1, 0)) @ frame((0, -1, 0), (0, 0, 1)).T
        G[b] = Rg; O[b] = (Tp + Rp @ (np.asarray(c, float) - (np.asarray(J[par][1], float) if par else 0))) if par else np.asarray(c, float)
    return G, O
def skin(R, J, B, W, p):
    G, O = solve(J, p); X = R['v'].astype(float); out = np.zeros_like(X)
    for i, b in enumerate(B): k = W[:, i] > 0; out[k] += W[k, i:i + 1] * ((X[k] - J[b][1]) @ G[b].T + O[b])
    off = -out[:, 2].min() if p.ground else 0; out[:, 2] += off; return out, G, {b: o + np.array([0, 0, off]) for b, o in O.items()}
def poses():
    P = {}; up = dict(d1=(.855, .12, .504), d2=(.07, -.12, 1), hd=(0, -.06, 1), back=(.15, 1, .1), lift=31, curl=0)
    P['neutral'] = Pose()
    P['overhead'] = Pose().arm('L', **up).arm('R', **up).r('head', (1, 0, 0), -4).tail((14, 12, 10, 8, 6))
    P['elbows'] = Pose().arm('L', (.62, .10, -.78), (.30, -.72, .62), (.22, -.60, .77), curl=15).arm('R', (.70, -.35, -.62), (-.45, -.70, .55), (-.45, -.60, .66), curl=15).tail((14, 12, 10, 8, 6))
    P['knees'] = Pose().leg('L', (.16, -.97, -.16), (.02, .22, -.97), (0, -.92, -.38)).leg('R', (.10, .10, -.99), (.0, .97, -.24), (0, -.10, -1)).arm('L', (.70, .30, -.65), (.55, -.30, -.78)).arm('R', (.75, .10, -.65), (.62, -.30, -.72)).tail((14, 12, 10, 8, 6))
    c = Pose(ground=True).r('hips', (1, 0, 0), 14).r('spine', (1, 0, 0), 12).r('chest', (1, 0, 0), 10).r('neck', (1, 0, 0), -14).r('head', (1, 0, 0), -16)
    for s in 'LR': c.leg(s, (.36, -.92, -.10), (-.06, .62, -.78), (.12, -1, 0)).arm(s, (.52, -.45, -.72), (.10, -.72, -.68), (.05, -.80, -.60), curl=12)
    P['crouch'] = c.tail((22, 14, 10, 6, 4))
    P['climb'] = Pose().r('hips', (0, 1, 0), -4).r('spine', (0, 1, 0), 5).r('chest', (0, 1, 0), 5).r('head', (1, 0, 0), -14).arm('L', (.91, .06, .41), (.06, -.20, .98), (0, -.12, 1), (.1, 1, 0), lift=30, curl=34).arm('R', (.88, -.42, -.10), (.05, -.42, .90), (0, -.12, 1), (.1, 1, 0), lift=8, curl=34).leg('R', (.52, -.84, .10), (.05, .10, -1), (.1, -.80, -.55), 10).leg('L', (.20, -.42, -.88), (.0, .42, -.91), (.05, -.75, -.66), 10).tail((-6, 10, 18, 18, 14), (8, 10, 10, 6, 4))
    P['descend'] = Pose().r('spine', (0, 1, 0), -5).r('chest', (0, 1, 0), -4).r('head', (0, 0, 1), 24).r('head', (1, 0, 0), 10).arm('R', (.88, .06, .47), (.10, -.20, .97), (0, -.12, 1), (.1, 1, 0), lift=28, curl=34).arm('L', (.93, -.36, .02), (.22, -.40, .89), (0, -.12, 1), (.1, 1, 0), lift=12, curl=34).leg('L', (.42, -.72, -.55), (.02, .30, -.95), (.1, -.8, -.55), 10).leg('R', (.16, -.16, -.97), (.0, .20, -.98), (.05, -.60, -.80), 10).tail((-14, 6, 14, 16, 12), (-8, -8, -8, -6, -4))
    P['fall'] = Pose().r('spine', (1, 0, 0), -8).r('chest', (1, 0, 0), -8).r('head', (1, 0, 0), 14).arm('L', (.86, -.10, .46), (.62, -.40, .68), lift=20).arm('R', (.90, -.10, .30), (.70, -.45, .55), lift=16).leg('L', (.40, -.66, -.64), (.10, .55, -.83), (.1, -.7, -.7)).leg('R', (.30, .05, -.95), (.05, .80, -.60), (.05, -.35, -.94)).tail((26, 20, 14, 8, 4), (6, 8, 6, 4, 2))
    l = Pose(ground=True).r('hips', (1, 0, 0), 26).r('spine', (1, 0, 0), 16).r('chest', (1, 0, 0), 12).r('neck', (1, 0, 0), -20).r('head', (1, 0, 0), -24)
    for s in 'LR': l.leg(s, (.46, -.88, .08), (-.04, .74, -.67), (.18, -1, 0)).arm(s, (.50, -.52, -.69), (.16, -.42, -.89), (.06, -.85, -.52), curl=4)
    P['land'] = l.tail((30, 8, 4, 2, 0))
    P['tail_up'] = Pose().tail((24, 22, 20, 18, 16)); P['tail_side'] = Pose().tail((6, 4, 0, 0, 0), (26, 30, 30, 30, 28)); P['tail_s'] = Pose().tail((-22, 8, 26, 26, -14), (24, 20, -26, -34, -24))
    P['grip'] = Pose().fing('L', 50, 3).fing('R', 50, 3); P['foot_down'] = Pose().leg('L', *[unit(mb.KNEE - mb.HIP), unit(mb.ANK - mb.KNEE)], (0, -.72, -.70), 28).leg('R', *[unit(mb.KNEE - mb.HIP), unit(mb.ANK - mb.KNEE)], (0, -.90, .44), 0)
    k = Pose()
    for s in 'LR': k.arm(s, (.62, .06, -.80), (.34, -.30, -.90), (.22, -.22, -.95), lift=-2)
    P['concept'] = k.tail((-10, 14, 52, 28, 12), (-9, -9, -8, 0, 0)); return P
def measure(R, Y, B, W, faces=None):
    import bpy; from mathutils.bvhtree import BVHTree
    X, E, Q = R['v'], R['E'], R['f']; r = np.linalg.norm(Y[E[:, 0]] - Y[E[:, 1]], axis=1) / np.linalg.norm(X[E[:, 0]] - X[E[:, 1]], axis=1)
    tree = BVHTree.FromPolygons(Y.tolist(), Q.tolist()); pr = [(a, b) for a, b in tree.overlap(tree) if a < b and not set(Q[a]) & set(Q[b])]; grp = np.array(B)[W.argmax(1)]; from collections import Counter; k = lambda f: grp[Q[f][0]].rsplit('_0', 1)[0]
    touch = Counter(tuple(sorted((k(a), k(b)))) for a, b in pr); vol = lambda V: float((V[Q].mean(1) * np.cross(V[Q[:, 2]] - V[Q[:, 0]], V[Q[:, 3]] - V[Q[:, 1]])).sum() / 6)
    big = r * np.linalg.norm(X[E[:, 0]] - X[E[:, 1]], axis=1) > .02 * X[:, 2].max(); d = dict(torn_edges=int(((r > 2) & big).sum()), stretched_over_2x=int((r > 2).sum()), squashed_under_0_25=int((r < .25).sum()), max_stretch=round(float(r.max()), 2), self_intersections=len(pr), where={'/'.join(a): c for a, c in touch.most_common(4)}, volume_percent=round(100 * vol(Y) / vol(X), 1))
    hd = np.isin(grp, ['head']); am = np.array([g.startswith(('forearm', 'paw_hand', 'index', 'middle', 'little', 'thumb')) for g in grp]); from scipy.spatial import cKDTree; d['arm_to_head_gap'] = round(float(cKDTree(Y[hd]).query(Y[am])[0].min()), 4); return d
