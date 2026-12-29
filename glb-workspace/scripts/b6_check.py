"""Measures the clips of b6_clips in the app's own camera: room in the window (cap and blanket included), seams, stillness, sudden changes, seams to Asleep.
  b6_check.py OUT.json        the clips are shared between the processor cores"""
import sys, os, json
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from concurrent.futures import ProcessPoolExecutor
import numpy as np, b6_model as P, b6_clips as N, b1_monkey as M, b1_moves as V, b3_model as L
from b5_check import screen
CLIPS = {**N.PLAIN, **N.SIDED, 'Asleep': N.asleep}
def one(n):
    D = L.light(.12, .5); c = CLIPS[n](); v0, _, _, _, b = P.cap(); cap = np.zeros(len(D['v']) + len(v0), bool); cap[len(D['v']):] = True; J = np.vstack([D['J'][:, :2], np.stack([b, b], 1)]); W = np.vstack([D['W'][:, :2], np.tile([1., 0], (len(b), 1))]); v0 = np.vstack([D['v'], v0 + P.MIDDLE]); hair = J[:, 0] == M.IX['hair']; tl = np.isin(J[:, 0], [M.IX[f'tail_{i}'] for i in range(9)]); room = np.full((3, 3), 9.); low = 9; worn = n in N.WORN
    for q in c['frames'][::2]:
        out = 0; q_ = 0
        for k in range(2): j = J[:, k]; out = out + W[:, k:k + 1] * (np.einsum('nij,nj->ni', q['R'][j], (v0 - V.REST[j]) * q['S'][j]) + q['H'][j])
        sx, sz = q['p']['sq']; out = q['piv'] + (out - q['piv']) * np.array([sx, sx, sz]); x, y = screen(out)
        for i, m in enumerate((~(hair | tl | cap), cap, tl)):
            if i == 1 and q['S'][M.IX['cap']][0] < .3: continue
            room[i] = np.minimum(room[i], [1 - y[m].max(), 1 + y[m].min(), 1 - np.abs(x[m]).max()])
        low = min(low, out[~(hair | cap)][:, 2].min())
    ix = [i for b, i in M.IX.items() if b not in ('phones', 'blanket', 'blanket_on', 'hair_on') and b[:3] not in ('cap', 'eye') and b[:5] != 'mouth']; H = np.array([q['H'] for q in c['frames']])[:, ix]; sp = np.linalg.norm(np.diff(H, axis=0), axis=2).max(1) * 60; run = best = 0
    for s in sp: run = run + 1 if s < .008 else 0; best = max(best, run)
    acc = np.abs(np.diff(H, 2, axis=0)).max(2); a = np.unravel_index(acc.argmax(), acc.shape); names = [M.NAMES[i] for i in ix]; r = dict(seconds=round(c['times'][-1], 2)); r.update({k: [round(float(u) * 50, 1) for u in room[i]] for i, k in enumerate(('room body top/bottom/sides %', 'room cap', 'room tail')) if worn or i != 1}); r.update(lowest_point=round(float(low), 3), longest_still_ms=round(best / 60 * 1000), sharpest_change_per_frame=[round(float(acc.max()), 3), names[a[1]], round(c['times'][a[0] + 1], 2)])
    if c['loop']: d = np.abs(np.diff(H, axis=0)).max((1, 2)); r['seam_vs_largest_step'] = [round(float(d[-1]), 4), round(float(d[:-1].max()), 4)]
    r['ends'] = [c['frames'][0]['H'][ix].round(4).tolist(), c['frames'][-1]['H'][ix].round(4).tolist()]; return n, r
if __name__ == '__main__':
    with ProcessPoolExecutor(3) as ex: r = dict(ex.map(one, CLIPS))
    e = {n: np.array(x.pop('ends')) for n, x in r.items()}; z = e['Asleep'][0]; r['gap to Asleep'] = {k: round(float(np.abs(a - z).max()), 3) for k, a in (('Night_Down end', e['Night_Down'][1]), ('Night_Rise start', e['Night_Rise'][0]), ('Sleep_Eye start', e['Sleep_Eye'][0]), ('Sleep_Eye end', e['Sleep_Eye'][1]), ('Sleep_Turn start', e['Sleep_Turn'][0]), ('Sleep_Turn end', e['Sleep_Turn'][1]))}
    for k, v in r.items(): print(k, json.dumps(v))
    json.dump(r, open(sys.argv[1], 'w'), indent=1)
