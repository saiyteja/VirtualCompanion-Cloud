"""Measures the clips of b8_clips in the app's own camera: room in the window, seams, stillness, sudden changes.
  b8_check.py OUT.json"""
import sys, os, json
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from concurrent.futures import ProcessPoolExecutor
import b8_clips as N, b6_clips as N6, b6_check as C
C.CLIPS = {n: (lambda f=f, n=n: N6.dress(f(), None, N6.breath_cover()) if n == 'Pet_Sleep' else N6.rest(f())) for n, f in {**N.PLAIN, **N.SIDED}.items()}
C.N.WORN = (*C.N.WORN, 'Pet_Sleep')
if __name__ == '__main__':
    with ProcessPoolExecutor(3) as ex: r = dict(ex.map(C.one, C.CLIPS))
    [x.pop('ends') for x in r.values()]
    for k, v in r.items(): print(k, json.dumps(v))
    json.dump(r, open(sys.argv[1], 'w'), indent=1)
