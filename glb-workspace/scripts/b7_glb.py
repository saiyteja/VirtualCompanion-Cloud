"""Blue monkey, stage B7: writes the GLB for the app. The same monkey as b6_glb, plus Slip of b7_clips.
  b7_glb.py OUT.glb COLOURS.json        B3_ONLY=Clip,Clip writes only these clips"""
import sys, os
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import b7_clips                           # adds its clips to those of b6_clips
import b6_glb as W6
if __name__ == '__main__': W6.W.main(*sys.argv[1:])
