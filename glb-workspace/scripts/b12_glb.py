"""Blue monkey, stage B12: writes the GLB for the app. The same monkey as b11_glb, plus the mouths of b12_model and the clips of b12_clips.
  b12_glb.py OUT.glb COLOURS.json        B3_ONLY=Clip,Clip writes only these clips"""
import sys, os
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import b12_model as P12                   # first: more bones
import b12_clips
import numpy as np, b1_monkey as M, b3_model as L
import b11_glb as W11
W = W11.W; _light = L.light
def light(*a, **k):
    D = _light(*a, **k); X = P12.add(M.Mesh()).done(); n = len(D['v'])
    return {**D, **{q: np.concatenate([D[q], X[q] + n if q == 'f' else X[q]]) for q in ('v', 'n', 'c', 'f', 'mat', 'J', 'W')}}
L.light = light
if __name__ == '__main__': W.main(*sys.argv[1:])
