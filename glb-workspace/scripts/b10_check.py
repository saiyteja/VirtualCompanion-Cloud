"""Measures the clips of b10_clips in the app's own camera: room in the window, seams, sudden changes.
  b10_check.py OUT.json"""
import sys, os, json
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from concurrent.futures import ProcessPoolExecutor
import b10_clips as N, b6_clips as N6, b6_check as C
C.CLIPS = {n: (lambda f=f: N6.rest(f())) for n, f in N.PLAIN.items()}
if __name__ == '__main__':
    with ProcessPoolExecutor(2) as ex: r = dict(ex.map(C.one, C.CLIPS))
    [x.pop('ends') for x in r.values()]
    for k, v in r.items(): print(k, json.dumps(v))
    json.dump(r, open(sys.argv[1], 'w'), indent=1)
