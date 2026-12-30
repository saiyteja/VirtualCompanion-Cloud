"""Blue monkey, stage B8: a nose that can move by itself and cheeks that can turn pinker.
Must be imported before b1_moves, because it gives the skeleton more bones:
  nose       carries the nose that was part of the head before
  blush_L/R  a see-through pink spot on each cheek, soft at its rim; size 0 = not to be seen"""
import math
import numpy as np
import b6_model as P6                    # first: the bones of cap, blanket and hair
import b1_monkey as M
from b1_monkey import A, unit, lin
NOSE = A(0, -.240, .716); NOSE_R = A(.025, .018, .017)
CHEEK = (.114, .707); SIZE = (.049, .042); RINGS, STEPS = 7, 28
spot = lambda g, u=0., v=0.: M.front(M.HC, M.HR, np.atleast_1d(g * CHEEK[0] + u), np.atleast_1d(CHEEK[1] + v), np.full(np.size(u), .0245))
if 'nose' not in M.BONES:
    P6.bone('nose', 'head', NOSE)
    for s, g in (('L', 1), ('R', -1)): P6.bone(f'blush_{s}', 'head', spot(g)[0][0])
def blush():
    """-> list of (bone, v around the middle of the model, n, colour with opacity, faces)"""
    out = []; r = np.linspace(0, 1, RINGS + 1)[1:]; a = np.arange(STEPS) * 2 * math.pi / STEPS
    for s, g in (('L', 1), ('R', -1)):
        u = np.r_[0, (r[:, None] * np.cos(a)).reshape(-1)] * SIZE[0]; v = np.r_[0, (r[:, None] * np.sin(a)).reshape(-1)] * SIZE[1]; k = np.r_[0, np.repeat(r, STEPS)]; p, n = spot(g, u, v)
        al = .66 * (1 - M.smooth(.05, 1, k))      # Filament wants the colour already multiplied by the opacity
        f = np.array([(0, 1 + i, 1 + (i + 1) % STEPS) for i in range(STEPS)] + (M.lattice(RINGS, STEPS) + 1).tolist()); out.append((f'blush_{s}', p - P6.MIDDLE, n, np.c_[lin('ff3f68') * al[:, None], al], P6.turned(f, p, n)))
    return out
def is_nose(v, c): return ((((v - NOSE) / NOSE_R) ** 2).sum(1) < 1.1) & (c[:, 0] < .1)      # the dark points only, not the skin behind them
