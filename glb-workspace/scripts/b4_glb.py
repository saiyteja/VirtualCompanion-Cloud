"""Blue monkey, stage B4: writes the GLB for the app. Same model as b3_glb, with the clips of b4_clips.
  b4_glb.py OUT.glb COLOURS.json [FOOD_DIR]        B3_ONLY=Clip,Clip writes only these clips"""
import sys, os
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import b3_glb, b4_clips
b3_glb.N3 = b4_clips
if __name__ == '__main__': b3_glb.main(*sys.argv[1:])
