"""Measures every B3 clip in the app's own camera.   b3_check.py OUT.json"""
import sys, os, json, math
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import numpy as np, b1_monkey as M, b1_moves as V, b2_clips as K, b2_glb as G, b3_clips as N, b3_model as L
D = L.light(.12, .5); C = N.make(); r = {}; cy, h = G.CENTRE[1], G.HALF; eye = np.array([0, cy + .15 * h, h * 2.8 * .92]); fw = np.array([0, cy, 0]) - eye; fw /= np.linalg.norm(fw); rt = np.cross(fw, [0, 1, 0]); rt /= np.linalg.norm(rt); up = np.cross(rt, fw); f = 1 / math.tan(math.radians(22.5)); asp = 1 / .92; hair = np.isin(D['J'][:, 0], [M.IX['hair']] + [M.IX[f'tail_{i}'] for i in range(9)])
def skin(q):
    out = 0
    for k in range(2): j = D['J'][:, k]; w = D['W'][:, k:k + 1]; out = out + w * (np.einsum('nij,nj->ni', q['R'][j], (D['v'] - V.REST[j]) * q['S'][j]) + q['H'][j])
    sx, sz = q['p']['sq']; return q['piv'] + (out - q['piv']) * np.array([sx, sx, sz])
def screen(v): p = v @ G.C.T * G.SC - eye; d = p @ fw; return p @ rt / d * f / asp, p @ up / d * f
bad = []
for n, c in C.items():
    if n.endswith('_L') or c.get('face'): continue
    fr = c['frames'][::3]; room = np.full((3,), 9.); low = 9; w0 = w1 = 0
    for q in fr: v = skin(q); x, y = screen(v); b = ~hair; room = np.minimum(room, [1 - y[b].max(), 1 + y[b].min(), 1 - np.abs(x[b]).max()]); low = min(low, v[b][:, 2].min()); w0, w1 = min(w0, x.min()), max(w1, x.max())
    H = np.array([q['H'] for q in c['frames']]); P = c.get('path'); W = H + (np.c_[P[:, 0], 0 * P[:, 0], P[:, 1]][:, None] if P is not None else 0); sp = np.linalg.norm(np.diff(W[:, [M.IX[b] for b in ('head', 'hand_L', 'hand_R', 'hips', 'tail_8')]], axis=0), axis=2).max(1) * 60; run = best = 0
    for s in sp: run = run + 1 if s < .012 else 0; best = max(best, run)
    acc = np.abs(np.diff(W, 2, axis=0)).max((1, 2)); r[n] = dict(room_top=round(room[0] * 50, 1), room_bottom=round(room[1] * 50, 1), room_sides=round(room[2] * 50, 1), lowest_point=round(float(low), 3), longest_still_ms=round(best / 60 * 1000), sharpest_change_per_frame=round(float(acc.max()), 3), seconds=round(c['times'][-1], 2))
    if c['loop']: d = np.abs(np.diff(H, axis=0)).max((1, 2)); r[n]['seam_vs_largest_step'] = [round(float(d[-1]), 4), round(float(d[:-1].max()), 4)]
    if P is not None: r[n]['travel'] = [round(float(P[-1, 0]), 3), round(float(P[:, 1].max()), 3)]; r[n]['window_jump_dp_per_frame'] = round(float(np.abs(np.diff(P, 2, axis=0)).max() * 150), 2)
    if min(room) < -.004: bad.append((n, r[n]))
def planted(n, b, t0, t1): q = [i for i, t in enumerate(C[n]['times']) if t0 <= t <= t1]; P = C[n].get('path'); H = np.array([C[n]['frames'][i]['H'][M.IX[b]] for i in q]); H = H + (np.c_[P[q, 0], 0 * P[q, 0], P[q, 1]] if P is not None else 0); return round(float(np.linalg.norm(H - H[0], axis=1).max()), 4)
r['planted, largest drift'] = {'Eat feet': max(planted('Eat', b, 1.5, 4.7) for b in ('foot_L', 'foot_R')), 'Handstand hands': [planted('Handstand_R', b, .72, 2.2) for b in ('hand_L', 'hand_R')], 'Bedtime feet standing': max(planted('Bedtime_R', b, 0, 3) for b in ('foot_L', 'foot_R')), 'Flip feet before': max(planted('Flip_R', b, 0, .5) for b in ('foot_L', 'foot_R')), 'Flip feet after': max(planted('Flip_R', b, 1.22, 1.7) for b in ('foot_L', 'foot_R'))}
for k, v in r.items(): print(k, json.dumps(v))
print('OUTSIDE THE WINDOW:', [b[0] for b in bad]); json.dump(r, open(sys.argv[1], 'w'), indent=1)
