"""Blue monkey, stage B10: a small toy battery to hold, made from formulas.
  cell       case with a dark window and a cap on top; bar_0..2 green bars, bar_r one red bar, bolt a yellow lightning flash
All of them are moved by the clips like stars and sparks; size 0 = not to be seen. cell_at() puts the pieces together."""
import math
import numpy as np
import b1_monkey as M
from b1_monkey import A, unit, lin
from b6_model import turned
PIECES = ('cell', 'bar_0', 'bar_1', 'bar_2', 'bar_r', 'bolt'); HALF = A(.063, .038, .086); BARZ = (-.040, 0., .040); FRONT = -.0425
def block(half, e=.36, nu=16, nv=28):
    """a box with round edges and corners"""
    v, n, f = M.egg(A(0, 0, 0), A(1, 1, 1), nu, nv); s, a = np.sign(v), np.abs(v); return s * a ** e * half, unit(s * a ** (2 - e) / half), f
def pieces():
    """-> list of (name, v around its own middle, n, colour, faces)"""
    V, N, C, F = [], [], [], []; k = 0
    def add(v, n, c, f): nonlocal k; V.append(v); N.append(n); C.append(np.tile(lin(c), (len(v), 1))); F.append(turned(f, v, n) + k); k += len(v)
    v, n, f = block(HALF); add(v, n, 'eef3f7', f); v, n, f = block(A(.027, .024, .016), .5, 10, 18); add(v + A(0, 0, HALF[2] + .010), n, 'c3ced8', f); v, n, f = block(A(.047, .006, .068), .28, 12, 24); add(v + A(0, -HALF[1] + .001, 0), n, '27355f', f)
    out = [('cell', np.vstack(V), np.vstack(N), np.vstack(C) * .86, np.vstack(F))]; v, n, f = block(A(.038, .006, .0165), .34, 10, 20); f = turned(f, v, n)
    for i in range(3): out.append((f'bar_{i}', v, n, np.tile(lin('45e06a'), (len(v), 1)), f))
    out.append(('bar_r', v, n, np.tile(lin('ff3b3b'), (len(v), 1)), f))
    P = np.array([(.10, 1), (-.62, -.12), (-.08, -.12), (-.22, -1), (.62, .20), (.06, .20), (.34, 1)]) * .050; m = len(P); mid = np.array([(-.02, .05)]) * .050; q = np.vstack([mid, P]); T = []; W, Q = [], []
    for s in (-1, 1): W.append(np.c_[q[:, 0], np.full(m + 1, s * .008), q[:, 1]]); Q.append(np.tile(A(0, s, 0), (m + 1, 1))); T += [tuple(a + (m + 1) * (s > 0) for a in (0, 1 + i, 1 + (i + 1) % m)) for i in range(m)]
    w0 = 2 * (m + 1)
    for i in range(m):
        a, b = P[i], P[(i + 1) % m]; o = unit(A(b[1] - a[1], 0, a[0] - b[0])); o = o if o @ A((a + b)[0] / 2 - mid[0, 0], 0, (a + b)[1] / 2 - mid[0, 1]) > 0 else -o; W.append(np.array([(a[0], -.008, a[1]), (b[0], -.008, b[1]), (b[0], .008, b[1]), (a[0], .008, a[1])])); Q.append(np.tile(o, (4, 1))); T += [(w0, w0 + 1, w0 + 2), (w0, w0 + 2, w0 + 3)]; w0 += 4
    v, n = np.vstack(W), np.vstack(Q); out.append(('bolt', v, n, np.tile(lin('ffd21e'), (len(v), 1)), turned(np.array(T), v, n))); return out
def cell_at(c, R, size=1., bars=(0, 0, 0), red=0., bolt=0., at=A(0, FRONT - .012, 0)):
    """-> place, turn and size of every piece, for the battery with its middle at c"""
    if size < .02: return {}
    out = {'cell': (c, R, size)}
    for n, z, k in (*((f'bar_{i}', z, k) for i, (z, k) in enumerate(zip(BARZ, bars))), ('bar_r', BARZ[0], red)):
        if k > .02: out[n] = (c + R @ A(0, FRONT, z) * size, R, size * k)
    if bolt > .02: out['bolt'] = (c + R @ at * size, R, size * bolt)
    return out
