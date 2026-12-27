"""Measure overhead reach against the head: finds the highest arm pose that keeps a clear gap to skull, cheeks and ears.
Tested: outer 3/8 of the upper arm, elbow, forearm, hand, against skull, cheeks, muzzle, ears and horns.
Not tested: soft fur tufts, and the inner upper arm, which tucks under the cheek.
reach_check.py KEY [KEY...]   lengths are % of total height. Uses the design shapes directly; no Blender needed."""
import sys, os, math, itertools, numpy as np
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import creature_design as cd
from scipy.spatial import cKDTree
from skimage.measure import marching_cubes
from creature_variants import VARIANTS
A, unit = cd.A, cd.unit
def solve(key, gap=.012, lift=(.010, 0, .036)):
    V = dict(VARIANTS[key]); V.pop('reach', None); C = cd.Creature(V); H = V['head_z'] + max(p[2] for p in V['ear']['pts']) + V['ear']['rad'][-1]
    leg = cd.measure(C)['leg_to_ground']; a = V['arm']; L = a['len']; S = A(*a['shoulder']) + A(*lift); r = cd.PchipInterpolator(np.linspace(0, 1, 5), a['rad'])
    C.prims = [q for q in C.prims if q[0] in ('muzzle', 'ear', 'horn') or (q[0] == 'head' and isinstance(q[1], cd.Ell))] # real head surface as a point cloud
    g = np.stack(np.meshgrid(np.arange(-.3, .3, .006), np.arange(-.3, .3, .006), np.arange(.5, 1.06, .006), indexing='ij'), -1).astype(np.float32); vol = C.raw(g.reshape(-1, 3)).reshape(g.shape[:3])
    v = marching_cubes(vol, 0, spacing=(.006,) * 3)[0] + g[0, 0, 0]; T = cKDTree(v)
    def D(P): d = T.query(P)[0]; return np.where(C.raw(P.astype(np.float32)) < 0, -d, d)
    best = None; far = -1; dirs = [unit((math.tan(math.radians(o)), -math.tan(math.radians(f)), 1)) for o in range(0, 77, 4) for f in range(0, 57, 8)]
    d2s = [unit((math.tan(math.radians(o)), -math.tan(math.radians(f)), 1)) for o in range(-24, 41, 4) for f in range(-8, 33, 8)]; t = np.linspace(0, 1, 9)[:, None]
    for d1 in dirs:
        el = S + d1 * L[0]; U = S + d1 * L[0] * t[5:]
        if (D(U) - r(t[5:, 0] * .5)).min() < gap: continue
        W = []; [W.append(np.vstack([el + d2 * L[1] * t, el + d2 * L[1] + unit(d2 * .4 + A(0, 0, 1)) * L[2] * t])) for d2 in d2s]
        d = D(np.vstack(W)).reshape(len(d2s), -1); rad = np.r_[r(.5 + t[:, 0] * .5), np.full(9, a['palm'][0] * 1.15)]
        for d2, w, x in zip(d2s, W, d):
            c = float((x - rad).min()); z = float(w[-1, 2]); far = max(far, c)
            if c >= gap and math.degrees(math.acos(np.clip(d1 @ d2, -1, 1))) < 110 and (best is None or z > best[0]): best = (z, c, d1, d2)
    if best is None: return print(key, 'NO CLEAR POSE; largest gap found', round(far, 4))
    top, ear = V['head_z'] + V['head_r'][2], H; z, c, d1, d2 = best
    print(f"{key}: arm {100*sum(L)/H:.1f}%  leg {100*leg:.1f}%  fingertip above skull {100*(z-top)/H:+.1f}%  vs ear tip {100*(z-ear)/H:+.1f}%  gap to head {100*c/H:.1f}%  d1={np.round(d1,3).tolist()} d2={np.round(d2,3).tolist()}  elbow bend {math.degrees(math.acos(np.clip(d1@d2,-1,1))):.0f} deg", flush=True)
for k in sys.argv[1:]: solve(k)
