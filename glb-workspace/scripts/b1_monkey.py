"""Blue monkey, stage B1: body, fur tufts, face parts and skeleton, all made from formulas (no downloaded model).
Height about 1, faces -Y, its left is +X, up is +Z.
  build() -> dict(v, n, c, f, mat, J, W)      BONES: name -> (parent, rest position)"""
import numpy as np, math
A = lambda *a: np.array(a, float)
def unit(v): v = np.asarray(v, float); return v / np.maximum(np.linalg.norm(v, axis=-1, keepdims=True), 1e-12)
def lin(h): c = np.array([int(h[i:i + 2], 16) / 255 for i in (0, 2, 4)]); return np.where(c <= .04045, c / 12.92, ((c + .055) / 1.055) ** 2.4)
def smooth(a, b, x): t = np.clip((np.asarray(x, float) - a) / (b - a), 0, 1); return t * t * (3 - 2 * t)

DEEP, BLUE, TIP = lin('2f72c6'), lin('559fec'), lin('aedbff')
PAW, WHITE, CREAM, PINK = lin('b4dcf7'), lin('f3f1f2'), lin('fff3e6'), lin('ff98a6')
NAVY, BLACK, IRIS, RED, TONGUE = lin('23326e'), lin('090b18'), lin('2f7df0'), lin('8e1f33'), lin('ff8a93')

HC, HR = A(0, 0, .765), A(.232, .205, .212)                       # head
MC, MR = A(0, -.160, .670), A(.104, .088, .066)                   # muzzle
SH, ELB, WRI = .128, .135, .125                                   # shoulder half width, upper arm, forearm
ARMD = unit(A(.50, 0, -.866)); SHO = A(.108, .0, .525)
HIP, THI, SHI = A(.076, 0, .300), .128, .127
TAILR = A(0, .085, .345); TAILD = unit(A(0, 1, .10)); TAILN, TAILL = 9, .078
EAR = A(.236, .030, .795)
EYE = (.083, .790); EYEW, EYEH = .049, .066

BONES = {'root': (None, A(0, 0, 0)), 'hips': ('root', A(0, 0, .345)), 'chest': ('hips', A(0, 0, .44)), 'head': ('chest', A(0, .012, .590)), 'hair': ('head', A(0, -.01, .960))}
for s, g in (('L', 1), ('R', -1)):
    m = A(g, 1, 1)
    BONES |= {f'armU_{s}': ('chest', SHO * m), f'armL_{s}': (f'armU_{s}', (SHO + ARMD * ELB) * m), f'hand_{s}': (f'armL_{s}', (SHO + ARMD * (ELB + WRI)) * m), f'fing_{s}': (f'hand_{s}', (SHO + ARMD * (ELB + WRI + .044)) * m),
              f'legU_{s}': ('hips', HIP * m), f'legL_{s}': (f'legU_{s}', (HIP - A(0, 0, THI)) * m), f'foot_{s}': (f'legL_{s}', (HIP - A(0, 0, THI + SHI)) * m), f'ear_{s}': ('head', A(.200, .03, .79) * m)}
for i in range(TAILN): BONES[f'tail_{i}'] = ('hips' if i == 0 else f'tail_{i - 1}', TAILR + TAILD * TAILL * i)
def front(C, R, x, z, off=0.):
    """point of an egg shape seen from the front, pushed out by off"""
    x, z = np.asarray(x, float), np.asarray(z, float); q = np.clip(1 - ((x - C[0]) / R[0]) ** 2 - ((z - C[2]) / R[2]) ** 2, .02, 1)
    p = np.stack([x, C[1] - R[1] * np.sqrt(q), z], -1); n = unit((p - C) / R ** 2); return p + n * np.asarray(off)[..., None], n
for s, g in (('L', 1), ('R', -1)):
    for k in ('eyeO', 'eyeH', 'eyeS'): BONES[f'{k}_{s}'] = ('head', front(HC, HR, g * EYE[0], EYE[1], 0.)[0])
    BONES[f'brow_{s}'] = ('head', front(HC, HR, g * .078, .905, 0.)[0])
for k in ('mouthS', 'mouthO'): BONES[k] = ('head', front(MC, MR, 0, .652, 0.)[0])
NAMES = list(BONES); IX = {n: i for i, n in enumerate(NAMES)}

class Mesh:
    def __init__(s): s.v, s.n, s.c, s.f, s.m, s.J, s.W, s.k = [], [], [], [], [], [], [], 0
    def add(s, v, n, c, f, w, mat=0):
        """w: list of (bone, weight array or number)"""
        v = np.asarray(v, float).reshape(-1, 3); k = len(v); f = np.asarray(f, int)
        J = np.zeros((k, 4), int); W = np.zeros((k, 4))
        for i, (b, x) in enumerate(w): J[:, i] = IX[b] if isinstance(b, str) else b; W[:, i] = x
        s.v.append(v); s.n.append(unit(np.broadcast_to(n, v.shape))); s.c.append(np.broadcast_to(c, v.shape)); v0 = v[f]; nn_ = np.broadcast_to(n, v.shape); flip = (np.cross(v0[:, 1] - v0[:, 0], v0[:, 2] - v0[:, 0]) * nn_[f].sum(1)).sum(1) < 0; f = np.where(flip[:, None], f[:, ::-1], f); s.f.append(f + s.k); s.m.append(np.full(len(f), mat)); s.J.append(J); s.W.append(W); s.k += k
    def done(s): return dict(v=np.concatenate(s.v), n=np.concatenate(s.n), c=np.concatenate(s.c), f=np.concatenate(s.f), mat=np.concatenate(s.m), J=np.concatenate(s.J), W=np.concatenate(s.W))

def lattice(nu, nv, wrap=True):
    f = []
    for i in range(nu - 1):
        for j in range(nv if wrap else nv - 1): a, b = i * nv + j, i * nv + (j + 1) % nv; f += [(a, b, b + nv), (a, b + nv, a + nv)]
    return np.array(f)
def shape_normals(v, nu, nv, out):
    g = v.reshape(nu, nv, 3); du = np.gradient(g, axis=0); dv = np.roll(g, -1, 1) - np.roll(g, 1, 1); n = np.cross(du, dv).reshape(-1, 3); bad = np.linalg.norm(n, axis=1) < 1e-10; n[bad] = out[bad]; n = unit(n); return n * np.sign((n * out).sum(1, keepdims=True) + 1e-9)
def tube(cs, rs, nv=20, side=A(1, 0, 0), flat=1.):
    """rounded tube through points cs with radii rs -> v, n, faces, position along it 0..1 (sample points given already dense)"""
    cs, rs = np.asarray(cs, float), np.asarray(rs, float); t = unit(np.gradient(cs, axis=0)); a = unit(side - t * (t @ side)[:, None]); b = np.cross(t, a); th = np.arange(nv) * 2 * math.pi / nv
    d = a[:, None] * np.cos(th)[None, :, None] + b[:, None] * np.sin(th)[None, :, None] * flat; v = (cs[:, None] + d * rs[:, None, None]).reshape(-1, 3); return v, shape_normals(v, len(cs), nv, d.reshape(-1, 3) + np.repeat(t * np.where(np.arange(len(cs)) == 0, -1, np.where(np.arange(len(cs)) == len(cs) - 1, 1, 0))[:, None], nv, 0) * 9), lattice(len(cs), nv)
def capsule(a, b, ra, rb, n=14, bulge=0.):
    """line with round ends -> centres, radii, distance from a"""
    L = np.linalg.norm(b - a); u = (b - a) / L; e = np.cos(np.linspace(math.pi, math.pi / 2, 6)); x = np.concatenate([e * ra, np.linspace(0, L, n)[1:-1], L + -e[::-1] * rb]); r = np.interp(x, [0, L], [ra, rb]) + bulge * np.sin(np.clip(x / L, 0, 1) * math.pi)
    r = np.where(x < 0, np.sqrt(np.maximum(ra * ra - x * x, 0)), np.where(x > L, np.sqrt(np.maximum(rb * rb - (x - L) ** 2, 0)), r)); r = np.maximum(r, 1e-4); return a + u * x[:, None], r, x
def egg(C, R, nu=22, nv=32):
    th = np.linspace(1e-3, math.pi - 1e-3, nu)[:, None]; ph = np.arange(nv)[None] * 2 * math.pi / nv; d = np.stack([np.sin(th) * np.cos(ph), np.sin(th) * np.sin(ph), np.cos(th) + 0 * ph], -1).reshape(-1, 3); return C + d * R, unit(d / R), lattice(nu, nv)
def patch(out, surf, off, rings=5, rim=0.):
    """filled outline laid on a surface; the edge sinks by rim"""
    out = np.asarray(out, float); c = out.mean(0); n = len(out); r = np.linspace(0, 1, rings + 1)[1:]; p = np.concatenate([[c]] + [c + (out - c) * k for k in r]); o = np.concatenate([[off]] + [np.full(n, off - rim * k ** 6) for k in r]); v, nn = surf(p[:, 0], p[:, 1], o)
    f = [(0, 1 + i, 1 + (i + 1) % n) for i in range(n)] + [t for t in (lattice(rings, n) + 1).tolist()]; return v, nn, np.array(f), np.concatenate([[0]] + [np.full(n, k) for k in r]), p
def oval(cx, cz, w, h, n=36): t = np.arange(n) * 2 * math.pi / n; return np.stack([cx + w * np.cos(t), cz + h * np.sin(t)], 1)

def face_outline(n=96):
    t = np.arange(n) * 2 * math.pi / n; x = .183 * np.sin(t) * (1 - .06 * np.cos(t) ** 2); z = .772 + np.where(np.cos(t) > 0, .112, .150) * np.cos(t)
    z -= .046 * np.exp(-(x / .034) ** 2) * (np.cos(t) > 0); return np.stack([x, z], 1)      # heart notch between the eyes
def in_face(x, z, grow=0.): o = face_outline(); a = np.arctan2(x, z - .772); r = np.hypot(x, z - .772); oa = np.arctan2(o[:, 0], o[:, 1] - .772); k = np.argsort(oa); return r < np.interp(a, oa[k], np.hypot(o[:, 0], o[:, 1] - .772)[k], period=2 * math.pi) + grow

def near(p): o = face_outline(); d = np.where((p[:, 1] < -.03) & (p[:, 2] > .58), np.min(np.hypot(p[:, None, 0] - o[None, :, 0], p[:, None, 2] - o[None, :, 1]), axis=1), 1); return .50 + .50 * smooth(.0, .07, d)

def build(seed=4, density=1.):
    M = Mesh(); rng = np.random.default_rng(seed); fur = []          # fur jobs: v, n, faces, flow function, colour function, length, weight function
    # ---- head
    v, n, f = egg(HC, HR, 26, 36); M.add(v, n, DEEP, f, [('head', 1)])
    def hflow(p): d = p - A(0, -.02, .97); d[:, 2] -= .02; return unit(d * A(1, 1, 1.3)) + A(0, .25, -.15)
    fur.append((v, n, f, hflow, None, .036, lambda p: [('head', 1)], lambda p: ~((p[:, 1] < -.03) & in_face(p[:, 0], p[:, 2], .007))))
    hs = lambda x, z, o: front(HC, HR, x, z, o); ms = lambda x, z, o: front(MC, MR, x, z, o)
    v, n, f, r, p = patch(face_outline(), hs, .019, 14, .022)
    blush = sum(np.exp(-(((p[:, 0] - g * .126) / .034) ** 2 + ((p[:, 1] - .705) / .028) ** 2)) for g in (1, -1))[:, None] * .75
    M.add(v, n, WHITE * (1 - blush) + PINK * blush, f, [('head', 1)])
    v, n, f = egg(MC, MR, 18, 28); M.add(v, n, CREAM, f, [('head', 1)])
    v, n, f = egg(A(0, -.240, .716), A(.025, .018, .017), 12, 18); M.add(v, n, NAVY, f, [('head', 1)], 1)
    # ---- eyes, brows, mouths: every state has its own bone, shown or hidden by scaling it
    line = lambda pts, r, col, bone, sf, off, mat=1: M.add(*(lambda q: (lambda t: (t[0], t[1], col, t[2]))(tube(q, np.r_[r * .35, np.full(len(q) - 2, r), r * .35], 8, A(0, 1, .01))))(sf(pts[:, 0], pts[:, 1], np.full(len(pts), off))[0]), [(bone, 1)], mat)
    for s, g in (('L', 1), ('R', -1)):
        ex, ez = g * EYE[0], EYE[1]; b = [(f'eyeO_{s}', 1)]
        for (dx, dz, w, h, col, off, rim) in ((0, 0, EYEW, EYEH, BLACK, .0225, .0085), (0, -.004, .0375, .0500, IRIS, .0245, .002), (0, -.002, .0295, .0405, BLACK, .0262, .002), (-.013, .028, .0165, .0190, lin('ffffff'), .0285, .002), (.015, -.028, .0085, .0095, lin('ffffff'), .0285, .002)):
            v, n, f, r, p = patch(oval(ex + dx, ez + dz, w, h), hs, off, 4, rim); M.add(v, n, col, f, b, 1)
        t = np.linspace(-1, 1, 17); line(np.stack([ex + .043 * t, ez - .014 + .030 * (1 - t * t)], 1), .0062, BLACK, f'eyeH_{s}', hs, .021)
        t = np.linspace(0, 1, 90); a = t * 2.3 * 2 * math.pi; fl = lambda x, z, o: (lambda c, n: (lambda e1: (c + n * .030 + e1 * (x - ex)[:, None] + np.cross(e1, n) * -(z - ez)[:, None], np.broadcast_to(n, (len(x), 3))))(unit(np.cross(A(0, 0, 1), n)) * -1))(*(q for q in hs(ex, ez, 0.))); line(np.stack([ex + .052 * t * np.cos(a), ez + .052 * t * np.sin(a)], 1), .0058, BLACK, f'eyeS_{s}', fl, 0)      # flat disc, so it can spin freely
        t = np.linspace(-1, 1, 11); line(np.stack([g * (.078 + .027 * t), .905 - .007 * t * t], 1), .0085, NAVY, f'brow_{s}', hs, .024, 0)
    t = np.linspace(-1, 1, 17); line(np.stack([.036 * t, .640 + .022 * t * t], 1), .0050, BLACK, 'mouthS', ms, .002)
    for (dz, w, h, col, off) in ((0, .034, .033, BLACK, .0022), (0, .030, .029, RED, .0036), (-.0115, .021, .015, TONGUE, .0050)):
        v, n, f, r, p = patch(oval(0, .652 + dz, w, h, 28), ms, off, 3, .0015); M.add(v, n, col, f, [('mouthO', 1)], 1)
    # ---- ears
    for s, g in (('L', 1), ('R', -1)):
        C = EAR * A(g, 1, 1); v, n, f = egg(C, A(.092, .034, .092), 16, 26); M.add(v, n, DEEP, f, [(f'ear_{s}', 1)])
        fur.append((v, n, f, lambda p, C=C: unit(p - C) * 1.4 + A(0, .1, -.1), None, .027, lambda p, s=s: [(f'ear_{s}', 1)], lambda p, C=C: (p[:, 1] > C[1] + .004) | (np.hypot(p[:, 0] - C[0], p[:, 2] - C[2]) > .064)))
        v, n, f = egg(C + A(-g * .004, -.018, 0), A(.060, .024, .062), 14, 22); M.add(v, n, PINK, f, [(f'ear_{s}', 1)])
    # ---- hair: one big curl to the side and two small ones
    for pts, r in (((A(.0, -.01, .955), A(-.012, -.03, 1.035), A(.040, -.045, 1.085), A(.098, -.045, 1.062)), .022), ((A(-.03, .0, .955), A(-.050, -.005, 1.01), A(-.045, -.02, 1.055)), .017), ((A(.035, .01, .95), A(.065, .01, .995), A(.110, .0, 1.010)), .016)):
        q = np.array(pts); u = np.linspace(0, len(q) - 1, 16); from_ = np.arange(len(q)); from scipy.interpolate import CubicSpline
        c = CubicSpline(from_, q)(u); k = u / u[-1]; v, n, f = tube(c, r * (1 - .72 * k ** 1.5) * np.r_[np.ones(15), .1], 12, A(0, 1, 0)); kk = np.repeat(k, 12)[:, None]; M.add(v, n, BLUE * (1 - kk) + TIP * kk, f, [('hair', 1)])
        d = c[-1] - c[0]; fur.append((v, n, f, lambda p, c=c: unit(np.gradient(c, axis=0))[np.linalg.norm(p[:, None] - c[None], axis=2).argmin(1)] * 1.6, None, .020, lambda p: [('hair', 1)], None))
    # ---- trunk
    z = np.array([.268, .272, .285, .305, .33, .36, .39, .42, .45, .48, .51, .54, .565, .585, .60, .606]); r = np.array([.004, .050, .088, .112, .128, .138, .141, .139, .134, .127, .118, .106, .092, .075, .045, .004])
    v, n, f = tube(np.stack([0 * z, .004 + 0 * z, z], 1), r, 32, A(1, 0, 0), .86)
    belly = lambda p, g=0.: (p[:, 1] < 0) & (((p[:, 0]) / (.079 + g)) ** 2 + ((p[:, 2] - .425) / (.118 + g)) ** 2 < 1)
    tw = lambda p: (lambda k: [('hips', 1 - k), ('chest', k)])(smooth(.35, .50, p[:, 2]))
    M.add(v, n, np.where(belly(v, .01)[:, None], WHITE, DEEP), f, tw(v))
    fur.append((v, n, f, lambda p: A(0, 0, -1) + 0 * p, lambda p: np.where(belly(p)[:, None], WHITE, np.nan), .034, tw, None))
    # ---- arms, legs, tail
    def limb(a, u, l1, l2, ra, rm, rb, bones, end, w=.032):
        c, r, x = capsule(a, a + u * (l1 + l2 + end), ra, rb, 20); r = np.where((x > 0) & (x < l1 + l2 + end), np.interp(x, [0, l1, l1 + l2 + end], [ra, rm, rb]), r)
        v, n, f = tube(c, r, 18, A(0, 1, .01)); wf = lambda p: (lambda k: [(bones[0], 1 - k), (bones[1], k)])(smooth(l1 - w, l1 + w, (p - a) @ u)); M.add(v, n, DEEP, f, wf(v)); fur.append((v, n, f, lambda p: u + 0 * p, None, .031, wf, None))
    for s, g in (('L', 1), ('R', -1)):
        m = A(g, 1, 1); u = ARMD * m; limb(SHO * m, u, ELB, WRI, .044, .039, .034, (f'armU_{s}', f'armL_{s}'), -.012); limb(HIP * m + A(0, 0, .0), A(0, 0, -1.), THI, SHI, .066, .058, .052, (f'legU_{s}', f'legL_{s}'), -.034)
        # paws: smooth light blue, round fingers and toes
        w0 = (SHO + ARMD * (ELB + WRI)) * m; fw = A(0, -1, 0); pn = np.cross(u, fw) * g; pn = pn if pn[0] * g < 0 else -pn        # palm faces the body
        def ball(C, R3, ax, bone, col=PAW): d, nn, f = egg(A(0, 0, 0), A(1, 1, 1), 14, 18); Q = np.stack(ax, 1); M.add(C + d * R3 @ Q.T, unit(d / R3) @ Q.T, col, f, [(bone, 1)])
        ball(w0 + u * .020, A(.040, .025, .039), (fw, pn, u), f'hand_{s}')
        for o, l in ((-.026, .040), (0, .046), (.026, .040)):
            a = w0 + u * .046 + fw * o; b = a + unit(u + fw * o * 7) * l; c, r, x = capsule(a, b, .0150, .0165, 6); v, n, f = tube(c, r, 12, fw); M.add(v, n, PAW, f, [(f'fing_{s}', 1)])
        a = w0 + u * .012 + fw * .026; c, r, x = capsule(a, a + unit(u * .6 + fw) * .038, .0150, .0160, 6); v, n, f = tube(c, r, 12, pn); M.add(v, n, PAW, f, [(f'hand_{s}', 1)])
        an = (HIP - A(0, 0, THI + SHI)) * m; X, Y, Z = np.eye(3)
        ball(an + A(0, -.022, -.018), A(.052, .078, .0285), (X, Y, Z), f'foot_{s}')
        for o, l in ((-.034, .088), (-.0118, .098), (.0118, .098), (.034, .088)): ball(an + A(o, -l, -.0245), A(.0142, .021, .0170), (X, Y, Z), f'foot_{s}')
        for o, y in ((0, -.018), (-.026, -.058), (0, -.064), (.026, -.058)): ball(an + A(o, y, -.0405 if y > -.03 else -.0370), A(.020, .017, .0065) if y > -.03 else A(.0095, .0095, .0055), (X, Y, Z), f'foot_{s}', lin('8fc3ee'))   # soft pads under the foot
    L = TAILN * TAILL; c, r, x = capsule(TAILR, TAILR + TAILD * L, .034, .031, 40); v, n, f = tube(c, r, 14, A(1, 0, 0))
    def tl(p):
        q = np.clip((p - TAILR) @ TAILD / TAILL - .5, 0, TAILN - 1.001); i = q.astype(int); k = smooth(0, 1, q - i); t0 = IX['tail_0']; return [(t0 + i, 1 - k), (t0 + np.minimum(i + 1, TAILN - 1), k)]
    tipc = lambda p: smooth(L - .10, L - .06, (p - TAILR) @ TAILD)[:, None]; M.add(v, n, DEEP * (1 - tipc(v)) + lin('d6edfc') * tipc(v), f, tl(v))
    fur.append((v, n, f, lambda p: TAILD + 0 * p, lambda p: np.where(tipc(p) > .5, lin('d6edfc'), np.nan), .031, tl, None))
    # ---- fur: every tuft is a small three-sided spike, dark at the root and light at the tip
    skin = M.k; total = 0
    for v, n, f, flow, colour, length, wf, keep in fur:
        t = v[f]; a = np.linalg.norm(np.cross(t[:, 1] - t[:, 0], t[:, 2] - t[:, 0]), axis=1) / 2; want = int(a.sum() / .0135 ** 2 * density * 1.25); pick = rng.choice(len(f), want * 5, p=a / a.sum()); b = rng.random((want * 5, 2)); b = np.where(b.sum(1, keepdims=True) > 1, 1 - b, b); w = np.c_[1 - b.sum(1), b]
        P = (t[pick] * w[..., None]).sum(1); N = unit((n[f][pick] * w[..., None]).sum(1)); cell = {}; sel = []; sp = .0135 / math.sqrt(density) * .82
        for i in range(len(P)):                                           # even spacing, no bald spots or clumps
            q = tuple((P[i] // sp).astype(int)); ok = True
            for dx in (-1, 0, 1):
                for dy in (-1, 0, 1):
                    for dz in (-1, 0, 1):
                        for j in cell.get((q[0] + dx, q[1] + dy, q[2] + dz), ()):
                            if ((P[i] - P[j]) ** 2).sum() < sp * sp: ok = False; break
                        if not ok: break
                    if not ok: break
                if not ok: break
            if ok: cell.setdefault(q, []).append(i); sel.append(i)
        P, N = P[sel], N[sel]
        if keep is not None: k = keep(P); P, N = P[k], N[k]
        K = len(P); F_ = flow(P.copy()); F_ = F_ - N * (F_ * N).sum(1, keepdims=True); D = unit(N * .62 + F_ * .85 + rng.normal(0, .17, (K, 3))); ln = length * rng.uniform(.78, 1.22, K)[:, None] * near(P)[:, None]; wd = .0098 * rng.uniform(.85, 1.15, K)[:, None]
        S1 = unit(np.cross(D, N + 1e-3)); S2 = np.cross(D, S1); base = P - N * .003; tone = rng.uniform(.88, 1.13, K)[:, None]; col = np.full((K, 3), np.nan) if colour is None else colour(P); white = ~np.isnan(col[:, :1])
        root = np.where(white, col * .90, DEEP * tone); mid = np.where(white, col * .98, BLUE * tone); tip = np.where(white, col, (BLUE * .45 + TIP * .55) * tone)
        ang = np.array([0, 2.094, 4.189]); V = [base + (S1 * math.cos(q) + S2 * math.sin(q)) * wd for q in ang]; bend = unit(D + F_ * .35 - N * .12); mm = P + D * ln * .5; V += [mm + (S1 * math.cos(q) + S2 * math.sin(q)) * wd * .72 for q in ang]; V += [mm + bend * ln * .55]
        nn = [unit(N * .8 + (S1 * math.cos(q) + S2 * math.sin(q)) * .55) for q in ang]; V = np.stack(V, 1).reshape(-1, 3); NN = np.stack(nn + nn + [unit(N + D * .4)], 1).reshape(-1, 3); C = np.stack([root] * 3 + [mid] * 3 + [tip], 1).reshape(-1, 3)
        T = []
        for q in range(3): r_ = (q + 1) % 3; T += [(q, r_, 3 + r_), (q, 3 + r_, 3 + q), (3 + q, 3 + r_, 6)]
        T = (np.array(T)[None] + np.arange(K)[:, None, None] * 7).reshape(-1, 3); W = [(b if isinstance(b, str) else np.repeat(b, 7), np.repeat(np.broadcast_to(np.asarray(x, float), K), 7)) for b, x in wf(P)]; M.add(V, NN, C, T, W); total += K
    D = M.done(); D['skin'], D['tufts'] = skin, total; return D
if __name__ == '__main__':
    D = build(); print({k: v.shape if hasattr(v, 'shape') else v for k, v in D.items()}, 'height', D['v'].max(0), D['v'].min(0), 'weights ok', np.allclose(D['W'].sum(1), 1), 'bones', len(NAMES))
