"""Blue monkey, stage B11: writes the GLB for the app. The same monkey as b10_glb, plus the toys and the clips of b11_clips.
  b11_glb.py OUT.glb COLOURS.json        B3_ONLY=Clip,Clip writes only these clips"""
import sys, os
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import b11_clips, b11_model as P11        # first: more moving parts, and its clips added to those of b10_clips
import b10_glb as W10
W = W10.W; _shapes = W.food_mesh
W.food_mesh = lambda: _shapes() + P11.pieces()
if __name__ == '__main__': W.main(*sys.argv[1:])
