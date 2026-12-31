"""Blue monkey, stage B10: writes the GLB for the app. The same monkey as b8_glb, plus a toy battery and the clips of b10_clips.
  b10_glb.py OUT.glb COLOURS.json        B3_ONLY=Clip,Clip writes only these clips"""
import sys, os
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import b10_clips, b10_model as P10        # first: more moving parts, and its clips added to those of b8_clips
import b8_glb as W8
W = W8.W; _shapes = W.food_mesh
W.food_mesh = lambda: _shapes() + P10.pieces()
if __name__ == '__main__': W.main(*sys.argv[1:])
