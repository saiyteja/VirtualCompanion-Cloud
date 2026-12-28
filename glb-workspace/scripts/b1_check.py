"""Checks of the performance: holding feet and hands, floor and screen edge, joints, jumps.  b1_check.py OUT.json"""
import sys, os, json
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import numpy as np, b1_monkey as M, b1_moves as V
D = M.build(); fps = 60; F = V.perform(fps); t = np.array([f['t'] for f in F]); H = np.array([f['H'] for f in F]); ix = M.IX; r = {}
def slip(b, a, e, axis, on): 
    j = ix[b]; k = [i for i in range(1, len(F)) if a < t[i] < e and on(i) and on(i - 1)]; return max((abs(H[i][j][axis] - H[i - 1][j][axis]) for i in k), default=0), len(k)
D_ = .60
foot = lambda i: lambda n: .13 < (((V.walk_x(t[n]) - V.XE) / V.STRIDE + 40.5 + .5 * i) % 1) < D_ * .7
hold = lambda i, off: lambda n: .02 < ((V.climb_c(t[n]) + off) % 1) < D_ - .02
r['walk, flat foot moves per frame (share of height)'] = round(max(slip('foot_' + s, .3, V.STOP - .4, 0, foot(i))[0] for i, s in enumerate('LR')), 4)
r['climb, holding hand moves per frame'] = round(max(slip('hand_' + s, 7.1, V.REST0, 2, hold(i, .5 * i))[0] for i, s in enumerate('LR')), 4)
r['climb, holding foot moves per frame'] = round(max(slip('foot_' + s, 7.1, V.REST0, 2, hold(i, .5 - .5 * i - .07))[0] for i, s in enumerate('LR')), 4)
low, right = [], []; skin = slice(0, D['skin'])
for f in F[::4]: v = V.skin(D, f)[skin]; low.append(v[:, 2].min()); right.append(v[:, 0].max())
tt = t[::4]; low, right = np.array(low), np.array(right); k = (tt > V.GRAB + .3) & (tt < V.FALL); g = (tt < 6.3) | (tt > V.LAND + .6)
r['on the floor: lowest skin point, min and max'] = [round(low[g].min(), 3), round(low[g].max(), 3)]; fr_ = V.perform(10); worst = {}
for f in fr_:
    if V.GRAB + .3 < f['t'] < V.FALL:
        v = V.skin(D, f)[skin]; j = v[:, 0].argmax(); n = M.NAMES[D['J'][j, 0]]; worst[n] = round(max(worst.get(n, 0), float(v[j, 0] - V.W)), 3)
r['parts that touch or pass the edge'] = worst; r['at the edge: furthest skin point beyond the screen edge'] = round(right[k].max() - V.W, 3)
sh = lambda a, b: np.linalg.norm(H[:, ix[a]] - H[:, ix[b]], axis=1); r['limb length change'] = round(max(np.ptp(sh(a, b)) for s in 'LR' for a, b in ((f'armU_{s}', f'armL_{s}'), (f'armL_{s}', f'hand_{s}'), (f'legU_{s}', f'legL_{s}'), (f'legL_{s}', f'foot_{s}'))), 5)
R = np.array([f['R'] for f in F]); a = np.degrees(np.arccos(np.clip((np.einsum('fbij,fbij->fb', R[1:], R[:-1]) - 1) / 2, -1, 1))); big = [n for n in M.NAMES if n[:3] in ('hip', 'che', 'hea', 'arm', 'leg', 'tai')]; a = a[:, [ix[n] for n in big]]; q = np.argsort(-a.max(1))[:6]; r['fastest turns at 60 pictures a second (time, bone, degrees)'] = [[round(float(t[i + 1]), 2), big[a[i].argmax()], round(float(a[i].max()), 1)] for i in q]
r['mesh'] = dict(triangles=len(D['f']), vertices=len(D['v']), fur_tufts=D['tufts'], bones=len(M.NAMES)); r['rotations are clean'] = bool(np.allclose(np.linalg.det(R), 1, atol=1e-6)); r['numbers finite'] = bool(np.isfinite(H).all()); r['pictures compared (walk, hand, foot)'] = [slip('foot_L', .3, V.STOP - .4, 0, foot(0))[1], slip('hand_L', 7.1, V.REST0, 2, hold(0, 0))[1], slip('foot_L', 7.1, V.REST0, 2, hold(0, .43))[1]]; print(json.dumps(r, indent=1)); json.dump(r, open(sys.argv[1], 'w'), indent=1)
