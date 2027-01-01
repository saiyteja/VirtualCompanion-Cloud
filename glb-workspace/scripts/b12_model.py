"""Blue monkey, stage B12: five more mouths and full cheeks. Each has its own bone; size 0 = not to be seen.
Must be imported before b1_moves, because it gives the skeleton more bones:
  mouthG  a big grin with teeth        mouthF  sad: the corners hang, the lower lip trembles under them
  mouthP  a pout                       mouthW  a small round mouth for blowing and whistling
  mouthT  a smile with the tongue out  puff_L/R  a full cheek, while it eats or takes a deep breath"""
import numpy as np
import b8_model as P8                    # first: the bones of all stages before
import b6_model as P6, b1_monkey as M
from b1_monkey import A, lin
NEW = ('mouthG', 'mouthF', 'mouthP', 'mouthW', 'mouthT'); PUFF = ('puff_L', 'puff_R'); AT = (.101, .699); SIZE = (.056, .046); BULGE = .027
hs = lambda x, z, o: M.front(M.HC, M.HR, x, z, o); ms = lambda x, z, o: M.front(M.MC, M.MR, x, z, o)
if 'mouthG' not in M.BONES:
    for n in NEW: P6.bone(n, 'head', M.BONES['mouthS'][1])
    for n, g in zip(PUFF, (1, -1)): P6.bone(n, 'head', hs(g * AT[0], AT[1], 0.)[0])
LIP = lin('f79a9c'); DARK = lin('d9465a'); TOOTH = lin('ffffff')
def add(s):
    """puts all of it into the mesh s"""
    def flat(pts, col, bone, off, rings=4, rim=.0015): v, n, f, r, p = M.patch(np.asarray(pts), ms, off, rings, rim); s.add(v, n, col, f, [(bone, 1)], 1)
    def line(x, z, r, col, bone, off=.002): q = ms(x, z, np.full(len(x), off))[0]; v, n, f = M.tube(q, np.r_[r * .35, np.full(len(q) - 2, r), r * .35], 8, A(0, 1, .01)); s.add(v, n, col, f, [(bone, 1)], 1)
    t = np.linspace(-1, 1, 21)
    # the grin: open, its upper edge follows the smile; teeth above, tongue below
    def bowl(w, top, deep, lift, n=24): a = np.linspace(1, -1, n); b = np.linspace(-1, 1, n)[1:-1]; return np.r_[np.c_[w * a, top + lift * a * a], np.c_[w * b, top + lift * b * b - (deep + lift * b * b * .0) * np.sqrt(1 - b * b) ** .9]]
    flat(bowl(.063, .663, .058, .016), M.BLACK, 'mouthG', .0022); flat(bowl(.0575, .6605, .0515, .0155), M.RED, 'mouthG', .0036); a = np.linspace(1, -1, 24); flat(np.r_[np.c_[.0505 * a, .6605 + .0135 * a * a], np.c_[-.047 * a, .6490 + .0145 * a * a]], TOOTH, 'mouthG', .0052); line(.0605 * t, .6635 + .0160 * t * t, .0042, M.BLACK, 'mouthG', .0050); flat(M.oval(0, .6235, .026, .0135, 28), M.TONGUE, 'mouthG', .0050)
    # sad
    line(.035 * t, .657 - .020 * t * t, .0052, M.BLACK, 'mouthF'); line(.012 * t, .6275 - .004 * t * t, .0034, M.BLACK, 'mouthF')
    # the pout: a short line above a lower lip that is pushed out
    flat(M.oval(0, .6385, .0200, .0105, 28), LIP, 'mouthP', .0085, 5, .006); line(.027 * t, .6535 - .0085 * t * t, .0050, M.BLACK, 'mouthP', .0045)
    # small and round, the lips pushed forward
    flat(M.oval(0, .648, .0195, .0205, 30), LIP, 'mouthW', .0090, 5, .006); flat(M.oval(0, .648, .0120, .0128, 24), M.BLACK, 'mouthW', .0102, 3, .0006)
    # the tongue hangs out of a smile
    b = np.linspace(0, 2 * np.pi, 33)[:-1]; flat(np.c_[.0205 * np.cos(b) * (1 - .10 * np.sin(b)), .6325 + np.where(np.sin(b) > 0, .0135, .0235) * np.sin(b)], M.TONGUE, 'mouthT', .0072, 5, .004); line(0 * t, .6355 + .0085 * t, .0016, DARK, 'mouthT', .0078); line(.042 * t, .640 + .024 * t * t, .0052, M.BLACK, 'mouthT', .0052)
    for n, g in zip(PUFF, (1, -1)):
        # a soft hill on the face that has no edge; the colours are those of the face under it
        def hill(x, z): q = np.clip(((x - g * AT[0]) / SIZE[0]) ** 2 + ((z - AT[1]) / SIZE[1]) ** 2, 0, 1); return hs(x, z, .0188 + BULGE * (1 - q) ** 1.6)[0]
        r = np.linspace(0, 1, 10)[1:]; a = np.arange(32) * np.pi / 16; x = np.r_[0, np.outer(r, np.cos(a)).ravel()] * SIZE[0] + g * AT[0]; z = np.r_[0, np.outer(r, np.sin(a)).ravel()] * SIZE[1] + AT[1]; v = hill(x, z); e = 1e-3; n_ = M.unit(np.cross(hill(x + e, z) - v, hill(x, z + e) - v)); n_ *= np.sign((n_ * hs(x, z, 0 * x)[1]).sum(1, keepdims=True))
        k = sum(np.exp(-(((x - h * .126) / .034) ** 2 + ((z - .705) / .028) ** 2)) for h in (1, -1))[:, None] * .75; f = np.array([(0, 1 + i, 1 + (i + 1) % 32) for i in range(32)] + (M.lattice(9, 32) + 1).tolist()); s.add(v, n_, M.WHITE * (1 - k) + M.PINK * k, f, [(n, 1)])
    return s
