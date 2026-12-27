"""Milestone 4 skin weights: start from the Milestone 2 weights, then solve for the weights that stretch and squash the skin least over all training poses.
Rules kept while solving: everything a face slider moves stays rigid on the head, left = right, at most 4 bones per vertex, smooth from vertex to vertex."""
import numpy as np, math
import scipy.sparse as sp
import m2_body as mb, m2_rig as mr, m4_rig as rg
from m2_rig import Z, unit
def simplex(W, ok):      # nearest weights that are >= 0 and sum to 1, only on the allowed bones
    U = np.where(ok, W, -1e9); s = -np.sort(-U, 1); c = np.cumsum(np.where(s > -1e8, s, 0), 1) - 1; k = np.arange(1, W.shape[1] + 1); r = ((s - c / k > 0) & (s > -1e8)).sum(1); th = c[np.arange(len(W)), r - 1] / r; return np.where(ok, np.maximum(W - th[:, None], 0), 0)
def start(R, J):
    """Milestone 2 weights carried over to the new bones"""
    _, B, W0 = mr.weights(R); N = list(J); X = np.asarray(R['v'], float); W = np.zeros((len(X), len(N)))
    for i, b in enumerate(B): W[:, N.index(b)] = W0[:, i]
    P = X * np.where(X[:, :1] >= 0, 1, 1); P[:, 0] = np.abs(X[:, 0]); ax = (P - mb.EL) @ unit(mb.WR - mb.EL) / np.linalg.norm(mb.WR - mb.EL); t = Z(ax, .20, .90)
    for s in 'LR': f, k = N.index('forearm.' + s), N.index('forearm_twist.' + s); W[:, k] = W[:, f] * t; W[:, f] *= 1 - t
    return W
def ears(X, T, J, W):    # after solving: ear tips follow the ear bones, faded in above the root
    N = list(J); h = N.index('head')
    for s, g in (('L', 1), ('R', -1)): j = J['ear.' + s]; a = (X - j['head']) @ j['M'][:, 1]; w = (T == 'ear') * (X[:, 0] * g > 0) * Z(a, .004, .070); W[:, N.index('ear.' + s)] = W[:, h] * w; W[:, h] *= 1 - w
def mouth(X, wj, J, W, near):
    """v12's five mouth bones: jaw from the sliders' own jaw field, lips and corners as soft spots around the mouth. wj, near: jaw weight and 'close to the lips' per vertex"""
    N = list(J); h = N.index('head'); W0 = W[:, h].copy(); g = lambda c, sx, sz: np.exp(-((X[:, 0] - c[0]) / sx) ** 2 - ((X[:, 2] - c[2]) / sz) ** 2) * near
    cn = [g(J['Mouth_Corner_' + s]['head'], .017, .020) for s in 'LR']; lo = np.clip(wj, 0, 1) * g(J['Mouth_LowerLip']['head'] - np.array([0, 0, .004]), .026, .016) * .8; up = np.clip(1 - 2.5 * wj, 0, 1) * g(J['Mouth_UpperLip']['head'] + np.array([0, 0, .004]), .024, .014) * .9
    cs = np.maximum(cn[0] + cn[1], 1e-9); m = np.clip(cs, 0, .95) / cs; cn = [c * m for c in cn]; rest = 1 - cn[0] - cn[1]; jaw = np.clip(wj, 0, 1) * rest; lo = lo * rest; up = up * rest * (1 - np.clip(wj, 0, 1)); L = {'Mouth_Corner_L': cn[0], 'Mouth_Corner_R': cn[1], 'Mouth_Jaw': jaw - np.minimum(lo, jaw), 'Mouth_LowerLip': np.minimum(lo, jaw), 'Mouth_UpperLip': up}
    for n, w in L.items(): W[:, N.index(n)] = w * W0; W[:, h] -= w * W0
def knuckles(X, T, W, W0, k=.6):    # fingers: part of the firmer start weights back, so no gaps open between the fingers of a fist
    a = np.isin(T, ['f0', 'f1', 'f2', 'thumb', 'palm']) * k * Z(np.linalg.norm(np.c_[np.abs(X[:, 0]), X[:, 1:]] - np.asarray(mb.WR, float), axis=1), .02, .045); W[:] = W * (1 - a[:, None]) + W0 * a[:, None]
def even(X, W, mir, fl): r = X[:, 0] < -1e-6; W = W.copy(); W[r] = W[mir[r]][:, fl]; return W      # right side = exact mirror of the left
def limit4(W): o = np.argsort(-W, 1)[:, 4:]; W = W.copy(); np.put_along_axis(W, o, 0, 1); W[W < 1e-3] = 0; return W / W.sum(1, keepdims=True)
def flips(J): N = list(J); return np.array([N.index(b[:-1] + {'L': 'R', 'R': 'L'}[b[-1]]) if b.endswith(('.L', '.R', '_L', '_R')) else i for i, b in enumerate(N)])
def struts(X, Q, reach=.17):
    """inner struts: each vertex joined to the skin straight across from it, so limbs keep their thickness"""
    from mathutils.bvhtree import BVHTree; from mathutils import Vector
    from scipy.spatial import cKDTree
    t = BVHTree.FromPolygons(X.tolist(), Q.tolist()); fn = np.cross(X[Q[:, 2]] - X[Q[:, 0]], X[Q[:, 3]] - X[Q[:, 1]]); n = np.zeros_like(X); [np.add.at(n, Q[:, i], fn) for i in range(4)]; n /= np.maximum(np.linalg.norm(n, axis=1, keepdims=True), 1e-12); k = cKDTree(X); r = []
    for i in range(len(X)):
        for d in (-n[i],):
            h = t.ray_cast(Vector(X[i] + d * 2e-3), Vector(d), reach)[0]
            if h is not None: j = int(k.query(h[:])[1]); r += [(i, j)] if j != i and np.linalg.norm(X[i] - X[j]) > .008 else []
    return np.array(sorted({(min(a), max(a)) for a in r}))
def solve(R, J, W, train, rigid, steps=170, smooth=.25, squash=30., thick=.6, bend=1., log=print, spread=30, K=8, workers=3):
    """W: start weights; train: poses; rigid: vertices that must follow the head only"""
    from concurrent.futures import ThreadPoolExecutor
    X = np.asarray(R['v'], 'f8'); Q, E, mir = R['f'], R['E'], np.asarray(R['mirror']); n, m = W.shape; fl = flips(J); D2 = np.vstack([Q[:, [0, 2]], Q[:, [1, 3]]]); sr = struts(X, Q); e = np.vstack([E, D2, sr]); l0 = np.linalg.norm(X[e[:, 0]] - X[e[:, 1]], axis=1); ew = np.minimum(l0, .012) / .012; ew[len(E):] *= .5; ew[len(E) + len(D2):] = thick
    inc = lambda e: sp.csr_matrix((np.r_[np.ones(len(e)), -np.ones(len(e))].astype('f4'), (np.tile(np.arange(len(e)), 2), np.r_[e[:, 0], e[:, 1]])), shape=(len(e), n)); A, S = inc(e), inc(E); At, St = A.T.tocsr(), S.T.tocsr(); head = list(J).index('head')
    # bones each vertex may use: where the start weights reach after some spreading
    adj = (abs(S).T @ abs(S)).tolil(); adj.setdiag(0); adj = adj.tocsr(); adj = sp.diags(1 / np.asarray(adj.sum(1)).ravel()) @ adj; W = .5 * (W + W[mir][:, fl]); s = W.copy()
    for _ in range(spread): s = .5 * s + .5 * (adj @ s)
    s = np.maximum(s, s[mir][:, fl]); idx = np.argsort(-s, 1)[:, :K]; ok = np.take_along_axis(s, idx, 1) > 2e-3; Hs = np.stack([J[b]['head'] for b in J]); np_ = len(train)
    def load(p): G, O = rg.solve(J, p); G, O = np.stack([G[b] for b in J]), np.stack([O[b] for b in J]); return (np.einsum('nkij,nkj->nki', G[idx], X[:, None] - Hs[idx]) + O[idx]).astype('f4')
    # surface bending: each vertex's offset from the average of its neighbours should only turn with the bones, not grow or flip (dents, bulges)
    Lp = (sp.identity(n) - adj).tocsr().astype('f4'); Lt = Lp.T.tocsr(); dX = np.asarray(Lp @ X, 'f8'); kb = bend / float(np.median(l0[:len(E)])) ** 2
    def turn(p): G, _ = rg.solve(J, p); G = np.stack([G[b] for b in J]); return np.einsum('nkij,nj->nki', G[idx], dX).astype('f4')
    TX = np.stack([load(p) for p in train]); TD = np.stack([turn(p) for p in train]); parts = [(TX[i::workers], TD[i::workers]) for i in range(workers)]; inv = (1 / l0).astype('f4')[:, None]; ee = ew.astype('f4')[:, None]; big = l0 > .003; big[len(E):] = False
    def part(TT, w):      # energy and slope of one group of poses
        T, Dk = TT; Y = np.einsum('nk,pnkc->npc', w, T); q_ = Y.shape[1]; d = (A @ Y.reshape(n, -1)).reshape(len(e), q_, 3); L = np.sqrt((d ** 2).sum(2)) + 1e-9; q = L * inv - 1; lo = np.minimum(q + .45, 0); en = q ** 2 + .6 * q ** 4 + squash * lo ** 2; dq = 2 * q + 2.4 * q ** 3 + 2 * squash * lo      # squashing below 55 % costs extra, it is what makes folds
        gY = (At @ (d * (dq * ee * inv / L)[:, :, None]).reshape(len(e), -1)).reshape(n, q_, 3)
        rD = np.einsum('nk,pnkc->npc', w, Dk); rs = (Lp @ Y.reshape(n, -1)).reshape(n, q_, 3) - rD; gY = gY + 2 * kb * (Lt @ rs.reshape(n, -1)).reshape(n, q_, 3); gR = -2 * kb * rs
        a = np.einsum('npc,pnkc->nk', gY, T) - np.einsum('npc,npc->n', gY, Y)[:, None] + np.einsum('npc,pnkc->nk', gR, Dk) - np.einsum('npc,npc->n', gR, rD)[:, None]; return a, float((en * ee).sum()) + kb * float((rs ** 2).sum()), float(q[big].max())     # slope relative to the present position: only differences between bones matter
    def full(w): F = np.zeros((n, m)); np.put_along_axis(F, idx, w, 1); return F
    def proj(w): F = full(w); F = .5 * (F + F[mir][:, fl]); F[rigid] = 0; F[rigid, head] = 1; return simplex(np.take_along_axis(F, idx, 1), ok)
    ok[rigid] |= idx[rigid] == head; w = proj(np.take_along_axis(W, idx, 1)); mo = np.zeros_like(w); ve = np.zeros_like(w)
    with ThreadPoolExecutor(workers) as ex:
        for it in range(steps):
            if it == int(steps * .6): r = np.argsort(np.argsort(-w, 1), 1); ok = ok & (r < 4) & (w > 0); w = proj(w)      # settle on 4 bones, then keep improving those
            o = list(ex.map(part, parts, [w.astype('f4')] * workers)); gw = sum(a for a, _, _ in o) / np_; F = full(w); gs = np.take_along_axis(2 * smooth * (St @ (S @ F)), idx, 1); gw = gw + gs - (gs * w).sum(1, keepdims=True)
            if it % 30 == 0 or it == steps - 1: log(f'  solve {it}: skin energy {sum(b for _, b, _ in o) / np_:.1f}  worst stretch {max(c for _, _, c in o) + 1:.2f}', flush=True)
            mo = .9 * mo + .1 * gw; ve = .98 * ve + .02 * gw ** 2; lr = .02 * (1 - .95 * it / steps); w = proj(w - lr * mo / (1 - .9 ** (it + 1)) / (np.sqrt(ve / (1 - .98 ** (it + 1))) + 3e-3))
    return limit4(full(w))
