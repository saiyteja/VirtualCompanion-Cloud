"""Blue monkey, stage B8: writes the GLB for the app. The same monkey as b7_glb, plus a movable nose, cheeks that can turn pinker, and the clips of b8_clips.
  b8_glb.py OUT.glb COLOURS.json        B3_ONLY=Clip,Clip writes only these clips"""
import sys, os
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import b8_clips as N8, b8_model as P8     # first: more bones, and its clips added to those of b7_clips
import numpy as np, b1_monkey as M, b3_model as L
import b2_glb as G, b6_glb as W6
W = W6.W; _light, _fx = L.light, G.effects
def light(*a, **k):
    D = _light(*a, **k); own = P8.is_nose(D['v'], D['c']) & (D['J'][:, 0] == M.IX['head']); D['J'][own, 0] = M.IX['nose']; return D
def effects():
    v, n, c, f, mat, bone = (list([x]) for x in _fx()); k = len(v[0])
    for name, a, b, col, t in P8.blush(): v.append(a); n.append(b); c.append(col); f.append(t + k); mat.append(np.full(len(t), 2)); bone.append(np.full(len(a), W.ALL.index(name))); k += len(a)
    return [np.concatenate(x) for x in (v, n, c, f, mat, bone)]
L.light = light; G.effects = effects
if __name__ == '__main__': W.main(*sys.argv[1:])
