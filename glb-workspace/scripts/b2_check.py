"""Checks every app clip in the app's own camera (220 dp window).   b2_check.py OUT.json"""
import sys, os, json, math
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import numpy as np, b1_monkey as M, b1_moves as V, b2_clips as K, b2_glb as G
D = M.build(density=.12); C = K.make(); r = {}; cy, h = G.CENTRE[1], G.HALF; eye = np.array([0, cy + .15 * h, h * 2.8 * .92]); fw = np.array([0, cy, 0]) - eye; fw /= np.linalg.norm(fw); rt = np.cross(fw, [0, 1, 0]); rt /= np.linalg.norm(rt); up = np.cross(rt, fw); f = 1 / math.tan(math.radians(22.5)); asp = 1 / .92
def skin(q):
    out = 0
    for k in range(2): j = D['J'][:, k]; out = out + D['W'][:, k:k + 1] * (np.einsum('nij,nj->ni', q['R'][j], (D['v'] - V.REST[j]) * q['S'][j]) + q['H'][j])
    sx, sz = q['p']['sq']; return q['piv'] + (out - q['piv']) * np.array([sx, sx, sz])
def screen(v): p = v @ G.C.T * G.SC - eye; d = p @ fw; return p @ rt / d * f / asp, p @ up / d * f      # -1..1 inside the window
wall = screen(np.array([[K.EDGE, 0, .8]]))[0][0]; side = [n for n in M.NAMES if n[:5] in ('hand_', 'fing_', 'foot_', 'ear_L', 'ear_R')]
for n, c in C.items():
    if n.endswith('_L') or c.get('face'): continue
    fr = c['frames'][::2]; B = [math.inf, math.inf, math.inf]; low = []; over = 0; nose = -9
    for q in fr:
        v = skin(q); x, y = screen(v); B = [min(B[0], 1 - y.max()), min(B[1], 1 + y.min()), min(B[2], 1 - np.abs(x).max())]; low.append(v[:, 2].min()); nose = max(nose, (x[(v[:, 2] > 0) & (D['J'][:, 0] == M.IX['head'])].max() - wall))
    r[n] = dict(room_top=round(B[0] / 2 * 100, 1), room_bottom=round(B[1] / 2 * 100, 1), room_sides=round(B[2] / 2 * 100, 1), lowest_point=[round(min(low), 3), round(max(low), 3)])
    if n.split('_')[0] in ('Jump', 'Climb', 'Cling', 'Rest', 'Bonk'): r[n]['head_past_edge_percent_of_window'] = round(max(0, nose) / 2 * 100, 1)
    if c['loop']: a = c['frames']; H = np.array([q['H'] for q in a]); d = np.abs(np.diff(H, axis=0)).max((1, 2)); r[n]['loop_seam_vs_normal_step'] = [round(float(d[-1]), 4), round(float(np.median(d)), 4)]
def held(c, b, ax, speed):      # how far a planted hand or foot drifts from the moving screen, per frame
    H = np.array([q['H'][M.IX[b]] for q in c['frames']])[:, ax]; t = np.array(c['times']); w = H + speed * t; s = np.abs(np.diff(w)); return round(float(np.mean(np.sort(s)[:len(s) // 2])), 5)
r['planted'] = {b: held(C['Walk_R'], b, 0, V.STRIDE / V.T) for b in ('foot_L', 'foot_R')} | {b: held(C['Climb_Up_R'], b, 2, V.CS / V.CT) for b in ('hand_L', 'hand_R')}
m, w = C['Walk_R']['frames'][7], C['Walk_L']['frames'][7]; r['left copy is a mirror'] = bool(np.allclose(m['H'][M.IX['hand_L']] * [-1, 1, 1], w['H'][M.IX['hand_R']]))
for k, v in r.items(): print(k, json.dumps(v))
json.dump(r, open(sys.argv[1], 'w'), indent=1)
P = lambda x, z: screen(np.array([[x, 0, z]])); one = (P(0, 1)[1][0] - P(0, 0)[1][0]) / 2; k = dict(monkey_height_in_window=round(float(one), 4), side_padding_of_width=round(float((1 - P(K.EDGE, .8)[0][0]) / 2), 4), head_top_from_window_top=round(float((1 - P(0, K.PATHS['head_top'])[1][0]) / 2), 4), floor_from_window_bottom=round(float((1 + P(0, 0)[1][0]) / 2), 4), **{a: round(float(b), 4) for a, b in K.PATHS.items()}); print('for Kotlin', json.dumps(k)); r['for Kotlin'] = k; json.dump(r, open(sys.argv[1], 'w'), indent=1)
