"""Blue monkey, stage B6: writes the GLB for the app. Same monkey as b5_glb, plus cap, blanket and the clips of b6_clips.
  b6_glb.py OUT.glb COLOURS.json        B3_ONLY=Clip,Clip writes only these clips"""
import sys, os
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import numpy as np, b6_model as P6, b6_clips as N6, b1_monkey as M, b3_model as L
import b2_glb as G, b3_glb as W, b5_glb as W5
W.N3 = N6; _food, _light = W.food_mesh, L.light

def sleeping():
    """points of the body that the blanket has to cover, in every sleeping clip, seen from the foot end of the blanket"""
    D = _light(.12, .5); names = [n for n in M.NAMES if n[:3] in ('hip', 'che', 'leg', 'foo')]; use = np.isin(D['J'][:, 0], [M.IX[n] for n in names]); v, J, X = D['v'][use], D['J'][use][:, :2], D['W'][use][:, :2]; out = []
    for c in (N6.asleep(), N6.sleep_eye(), N6.sleep_turn()):
        for q in c['frames'][::6]:
            p = sum(X[:, k:k + 1] * (np.einsum('nij,nj->ni', q['R'][J[:, k]], (v - N6.REST[J[:, k]]) * q['S'][J[:, k]]) + q['H'][J[:, k]]) for k in range(2)); b = M.IX['blanket']; out.append((p - q['H'][b]) / q['S'][b])
    p = np.vstack(out); return p[p[:, 0] > -P6.LONG - .01]
def shapes():
    v, n, c, f, b = P6.cap(); bone = np.array([W.ALL.index(M.NAMES[i]) for i in b]); return _food() + [(bone, v, n, c, f), ('blanket_on', *P6.blanket(sleeping()))]
def light(*a, **k): D = _light(*a, **k); D['J'] = np.where((D['J'] == M.IX['hair']) & (D['W'] > 0), M.IX['hair_on'], D['J']); return D      # the tuft hangs on its own switch
W.food_mesh = shapes; L.light = light
if __name__ == '__main__': W.main(*sys.argv[1:])
