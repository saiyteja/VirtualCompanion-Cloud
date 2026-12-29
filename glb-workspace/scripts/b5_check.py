"""Measures the clips of b5_clips in the app's own camera: room in the window (headphones and tail included), seams, stillness, sudden changes.
  b5_check.py OUT.json        the clips are shared between the processor cores"""
import sys, os, json, math
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from concurrent.futures import ProcessPoolExecutor
import numpy as np, b5_model as P, b5_clips as N, b1_monkey as M, b1_moves as V, b2_glb as G, b3_model as L
cy, h = G.CENTRE[1], G.HALF; eye = np.array([0, cy + .15 * h, h * 2.8 * .92]); fw = np.array([0, cy, 0]) - eye; fw /= np.linalg.norm(fw); rt = np.cross(fw, [0, 1, 0]); rt /= np.linalg.norm(rt); up = np.cross(rt, fw); f = 1 / math.tan(math.radians(22.5)); asp = 1 / .92
def screen(v): p = v @ G.C.T * G.SC - eye; d = p @ fw; return p @ rt / d * f / asp, p @ up / d * f
def one(n):
    D = L.light(.12, .5); pv = P.phones()[0][::3] + P.MIDDLE; J = np.vstack([D['J'][:, :2], np.full((len(pv), 2), M.IX['phones'])]); v0 = np.vstack([D['v'], pv]); W = np.vstack([D['W'][:, :2], np.tile([1., 0], (len(pv), 1))]); hair = J[:, 0] == M.IX['hair']; tl = np.isin(J[:, 0], [M.IX[f'tail_{i}'] for i in range(9)]); ph = J[:, 0] == M.IX['phones']; c = N.NEW[n](); room = np.full((3, 3), 9.); low = 9
    def skin(q):
        out = 0
        for k in range(2): j = J[:, k]; out = out + W[:, k:k + 1] * (np.einsum('nij,nj->ni', q['R'][j], (v0 - V.REST[j]) * q['S'][j]) + q['H'][j])
        sx, sz = q['p']['sq']; return q['piv'] + (out - q['piv']) * np.array([sx, sx, sz])
    for q in c['frames'][::2]:
        v = skin(q); x, y = screen(v)
        for i, b in enumerate((~(hair | tl | ph), ph, tl)): room[i] = np.minimum(room[i], [1 - y[b].max(), 1 + y[b].min(), 1 - np.abs(x[b]).max()])
        low = min(low, v[~(hair | ph)][:, 2].min())
    ix = [i for b, i in M.IX.items() if b != 'phones' and b[:3] != 'eye' and b[:5] != 'mouth']; H = np.array([q['H'] for q in c['frames']])[:, ix]; sp = np.linalg.norm(np.diff(H, axis=0), axis=2).max(1) * 60; run = best = 0
    for s in sp: run = run + 1 if s < .012 else 0; best = max(best, run)
    acc = np.abs(np.diff(H, 2, axis=0)).max(2); a = np.unravel_index(acc.argmax(), acc.shape); names = [M.NAMES[i] for i in ix]; r = dict(seconds=round(c['times'][-1], 2)); r.update({k: [round(float(u) * 50, 1) for u in room[i]] for i, k in enumerate(('room body top/bottom/sides %', 'room headphones', 'room tail'))}); r.update(lowest_point=round(float(low), 3), longest_still_ms=round(best / 60 * 1000), sharpest_change_per_frame=[round(float(acc.max()), 3), names[a[1]], round(c['times'][a[0] + 1], 2)])
    if c['loop']: d = np.abs(np.diff(H, axis=0)).max((1, 2)); r['seam_vs_largest_step'] = [round(float(d[-1]), 4), round(float(d[:-1].max()), 4)]
    return n, r
if __name__ == '__main__':
    with ProcessPoolExecutor(3) as ex: r = dict(ex.map(one, N.NEW))
    # the pieces of the dance must fit together in any order
    e = {n: (q := N.NEW[n]()['frames'], q)[1] for n in ('Music_Groove', 'Music_Step', 'Music_Hop', 'Music_Spin')}; hd = [M.IX[b] for b in ('head', 'hand_L', 'hand_R', 'foot_L', 'foot_R', 'hips')]; r['largest gap between pieces'] = round(max(float(np.abs(a[-1]['H'][hd] - b[0]['H'][hd]).max()) for a in e.values() for b in e.values()), 4)
    for k, v in r.items(): print(k, json.dumps(v))
    json.dump(r, open(sys.argv[1], 'w'), indent=1)
