"""Measures Slip of b7_clips in the app's own camera, together with the clips before and after it.
  b7_check.py OUT.json"""
import sys, os, json
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import numpy as np, b7_clips as N, b6_clips as N6, b6_check as C, b2_clips as K
C.CLIPS = dict(Slip=lambda: N6.rest(N.slip()), Climb_Up=lambda: N6.rest(K.climb_loop()), Fall=lambda: N6.rest(K.fall()))
if __name__ == '__main__':
    r = dict(C.one(n) for n in C.CLIPS); e = {n: np.array(x.pop('ends')) for n, x in r.items()}
    gap = lambda a, b: round(float(np.abs(a - b)[1:].max()), 3)      # the first bone is the root, which moves nothing that can be seen
    r['gaps'] = {'Climb_Up to Slip': gap(e['Climb_Up'][0], e['Slip'][0]), 'Slip to Fall': gap(e['Slip'][1], e['Fall'][0])}
    for k, v in r.items(): print(k, json.dumps(v))
    json.dump(r, open(sys.argv[1], 'w'), indent=1)
