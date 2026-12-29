"""Measures every clip of b4_clips in the app's own camera, with the same rules as b3_check.   b4_check.py OUT.json"""
import sys, os, runpy
here = os.path.dirname(os.path.abspath(__file__)); sys.path.insert(0, here)
import b3_clips, b4_clips
b3_clips.make = b4_clips.make
runpy.run_path(os.path.join(here, 'b3_check.py'), run_name='__main__')
