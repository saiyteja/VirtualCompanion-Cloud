"""Blue monkey, stage B5: writes the GLB for the app. Same monkey as b4_glb, plus headphones, sparks and the clips of b5_clips.
  b5_glb.py OUT.glb COLOURS.json        B3_ONLY=Clip,Clip writes only these clips"""
import sys, os
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import numpy as np, b5_model as P, b5_clips as N5
import b2_glb as G, b3_glb as W
W.N3 = N5; W.PIECE.append('phones_on'); W.ALL.append('phones_on'); W.PAR['phones_on'] = 'phones'
_food, _fx = W.food_mesh, G.effects
def shapes(): v, n, c, f = P.phones(); return _food() + [('phones_on', v, n, c, f)] + [(f'spark_{i}', *s) for i, s in enumerate(P.sparks())]
W.food_mesh = shapes
if __name__ == '__main__': W.main(*sys.argv[1:])
