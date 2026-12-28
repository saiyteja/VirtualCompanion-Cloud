"""Milestone 7 movements as numbers: idle, walk, climb up, climb down. Used by m7_glb.py (writes the clips) and m7_check.py.
Units as in m4_rig.py: Blender axes, height about 1, facing -Y, left side +X. Feet and hands are placed by solving the limbs for a contact point,
so they stay where they touch the floor or the wall while the app moves the window."""
import math, numpy as np
from scipy.interpolate import CubicSpline, PchipInterpolator
import m2_body as mb, m4_rig as rg
from m2_rig import rot, unit
V = lambda *a: np.array(a, float); S_ = dict(L=1, R=-1); PI2 = 2 * math.pi
FPS = 30; DP_PER_UNIT = 164.; APP_SPEED = 55 / DP_PER_UNIT      # the app moves the window 55 dp per second; at its normal size (220 dp) one unit is 164 dp
WALK_YAW, CLIMB_YAW = 65, 80      # how far the character is turned from the viewer; the climb value belongs to the proposed app change
EDGE = .3487                      # distance of the screen edge from the turning axis when the window is at its side limit (window 220 dp, 24 % outside)
WALL = .238                       # distance between wall and body axis while climbing
def wave(t, k, T, ph=0.): return math.sin(PI2 * (k * t / T + ph))
def loop(T, keys): t = sorted(keys); c = CubicSpline(np.array(t + [t[0] + T]), np.array([keys[k] for k in t] + [keys[t[0]]], float), bc_type='periodic'); return lambda x: c((x - t[0]) % T + t[0])
def bump(t, at, up, hold, down):      # 0 > 1 > 0 with soft ends
    x = t - at; s = lambda u: (lambda u: u * u * (3 - 2 * u))(min(max(u, 0), 1)); return s(x / up) * (1 - s((x - up - hold) / down))
class Body:
    """joints, plus the skin points of hands and feet for the contacts"""
    def __init__(s, J, X, W):
        s.J = J; ix = {b: i for i, b in enumerate(J)}; s.pt = {}
        for sd in 'LR':
            for n, bs in (('foot', ('paw_foot', 'toe')), ('hand', ('paw_hand', 'index_01', 'index_02', 'middle_01', 'middle_02', 'little_01', 'little_02', 'thumb_01', 'thumb_02'))):
                m = W[:, [ix[f'{b}.{sd}'] for b in bs]].sum(1) > .7; s.pt[n + sd] = (X[m], W[m])
    def skin(s, what, G, O): X, W = s.pt[what]; return rg.skin(X, s.J, W, G, O)
def limb(a, target, l1, l2, pole):
    """directions of the two halves of a limb from a to target, bending toward pole"""
    d = target - a; D = float(np.linalg.norm(d)); D2 = min(D, (l1 + l2) * .997); u = d / D; x = (l1 * l1 - l2 * l2 + D2 * D2) / (2 * D2); h = math.sqrt(max(l1 * l1 - x * x, 0)); n = unit(pole - u * float(pole @ u)); k = u * x + n * h; return unit(k), unit(u * D2 - k), D / (l1 + l2)
L1, L2, K1, K2 = (float(np.linalg.norm(np.asarray(b, float) - a)) for a, b in ((mb.S, mb.EL), (mb.EL, mb.WR), (mb.HIP, mb.KNEE), (mb.KNEE, mb.ANK)))
def solve(B, p, feet, hands=None, stretch=None):
    """p: turns of the trunk.  feet[side] = dict(at=ankle or contact, foot=3x3 direction, toe=3x3, pole, touch=(axis, value) or None);  hands likewise with hd, back"""
    J = B.J; stretch = {} if stretch is None else stretch
    for it in range(4):
        G, O = rg.solve(J, p)
        for sd, f in feet.items():
            d1, d2, r = limb(O['thigh.' + sd], f['at'], K1, K2, f['pole']); p.aim['leg.' + sd] = (d1, d2, None); stretch['leg.' + sd] = r
        G, O = rg.solve(J, p)
        for sd, f in feet.items(): p.rot['paw_foot.' + sd] = G['shin.' + sd].T @ f['foot']; p.rot['toe.' + sd] = f['foot'].T @ f['toe']
        for sd, h in (hands or {}).items():
            d1, d2, r = limb(O['upper_arm.' + sd], h['at'], L1, L2, h['pole']); p.aim['arm.' + sd] = (d1, d2, h['hd'], h['back'], None); stretch['arm.' + sd] = r
        G, O = rg.solve(J, p); off = 0
        for d, w in ((feet, 'foot'), (hands or {}, 'hand')):
            for sd, f in d.items():
                if f.get('touch'):      # move the joint until the skin just touches the floor or the wall
                    ax, val = f['touch']; e = val - float(B.skin(w + sd, G, O)[:, ax].min()); f['at'] = f['at'] + np.eye(3)[ax] * e; off = max(off, abs(e))
        if off < 1e-5: break
    return G, O
X_, Y_, Z_ = np.eye(3)
def relaxed(p, sd, fwd=0., out=0., bend=0., curl=16):      # arm hanging beside the body
    p.arm(sd, (.39 + out, -.02 - fwd, -.92), (.06 + out * .6, -.20 - fwd * 1.15 - bend, -.97), curl=curl); return p
def idle(t, T=8.):
    """calm standing: breathing, weight from leg to leg, small looks, ear flicks"""
    br = .5 - .5 * math.cos(PI2 * 3 * t / T); sw = wave(t, 1, T); look = bump(t, 2.3, .45, .9, .55) - bump(t, 5.3, .5, .8, .6); up = bump(t, 5.3, .5, .8, .6); p = rg.Pose()
    p.shift = V(.011 * sw, 0, -.0035 + .0016 * br - .0015 * abs(sw)); r = p.r
    r('hips', Y_, 1.3 * sw).r('hips', X_, 1); r('spine', Y_, -1.0 * sw).r('spine', X_, .8 - 1.3 * br); r('chest', Y_, -.6 * sw).r('chest', X_, 1.2 - 2.2 * br); r('neck', X_, 1. + 1.2 * br).r('neck', Z_, 5 * look).r('head', X_, -2.4 + 1.6 * br - 4 * up).r('head', Z_, 11 * look).r('head', Y_, 2.2 * wave(t, 1, T, .1) + 3 * look)
    for sd, g in S_.items():
        relaxed(p, sd, .035 * wave(t, 1, T, .12 if g > 0 else .3) + .02, .012 * br, .03 * br, 15 + 4 * wave(t, 1, T, .4 if g > 0 else .05)); r('shoulder.' + sd, V(0, -g, 0), 2.0 * br - 1); e = bump(t, 1.9, .07, .02, .14) + bump(t, 2.16, .07, 0, .16) if g > 0 else bump(t, 5.9, .07, .02, .16) + .7 * bump(t, 6.2, .07, 0, .16); r('ear.' + sd, Y_, -g * 9 * e).r('ear.' + sd, X_, 8 * e + 1.5 * wave(t, 2, T, .2))
        r('eye.' + sd, Z_, 6 * (bump(t, 2.15, .12, 1.3, .3) - bump(t, 5.15, .12, 1.2, .3)))
    p.tail([12 + 1.5 * wave(t, 2, T), 10 + 2 * wave(t, 2, T, -.08), 8 + 2.5 * wave(t, 2, T, -.16), 6 + 3 * wave(t, 2, T, -.24), 4 + 3 * wave(t, 2, T, -.32)], [5 * wave(t, 2, T, -.1 * k) for k in range(5)])
    I = np.eye(3); feet = {sd: dict(at=V(.076 * g, .023, .051), foot=rot(Z_, 6 * g), toe=rot(Z_, 6 * g), pole=V(.25 * g, -1, 0), touch=(2, 0.)) for sd, g in S_.items()}
    bl = max(bump(t, a, .07, .03, .12) for a in (1.2, 3.75, 4.05, 6.9)); return p, feet, None, blink(bl)
def blink(a): return {} if a <= 0 else {f'Blink_{s}_{k}': v for s in ('Left', 'Right') for k, v in (('Mid', 2 * a if a < .5 else 2 - 2 * a), ('Full', 0 if a < .5 else 2 * a - 1))}
def swing(u, a, b, va, vb): h = lambda *c: sum(k * u ** i for i, k in enumerate(c)); return a * h(1, 0, -3, 2) + va * h(0, 1, -2, 1) + b * h(0, 0, 3, -2) + vb * h(0, 0, -1, 1)
ROLL = PchipInterpolator([-.16, -.05, 0, .10, .33, .47, .60, .70, .84, .95, 1, 1.1], [2, -13, -16, 0, 0, 11, 34, 38, 2, -13, -16, 0])      # foot pitch over one step, heel up is positive
def walk(t, T=.96, D=.60):
    v = APP_SPEED / math.sin(math.radians(WALK_YAW)); st = v * T * D; f = t / T; p = rg.Pose(); r = p.r; s = math.sin(PI2 * f); c = math.cos(PI2 * f); b2 = lambda ph=0: math.cos(2 * PI2 * (f + ph))      # left foot lands at 0
    p.shift = V(.010 * math.sin(PI2 * (f - .05)), -.004, -.009 - .0085 * b2(-.06)); r('hips', X_, 4).r('hips', Y_, 2.2 * math.sin(PI2 * (f - .02))).r('hips', Z_, -5 * c); r('spine', X_, 2 - .8 * b2()).r('spine', Z_, 5 * c).r('spine', Y_, -1.4 * s); r('chest', Z_, 6 * c).r('chest', Y_, -1.2 * s).r('chest', X_, 1)
    r('neck', Z_, -3.5 * c).r('head', Z_, -2.5 * c).r('head', X_, -6 + 1.6 * b2(-.12)).r('head', Y_, 1.8 * math.sin(PI2 * (f - .12))); feet = {}
    for sd, g in S_.items():
        q = (f + (0 if g > 0 else .5)) % 1; k = math.cos(PI2 * (f + (0 if g > 0 else .5) - .03)); relaxed(p, sd, -.40 * k + .06, .02, .10 + .10 * max(-k, 0), 18); r('ear.' + sd, X_, 5 + 3.5 * b2(-.18))
        y0 = -st * .52 + .010; ang = lambda q: float(ROLL(q % 1)); F_ = lambda a: rot(Z_, 4 * g) @ rot(X_, a); rest = V(.073 * g, .023, .051)
        def ankle(q):      # standing foot: rolls over the heel first and over the ball of the foot at the end; that point moves exactly with the floor
            a = ang(q); piv = V(.073 * g, .058, .002) if a < 0 else V(.076 * g, -.034, .002); return V(.060 * g, y0 + v * T * q, .051) + (piv - rest) + F_(a) @ (rest - piv)
        a = ang(q); F = F_(a)
        if q < D: at = ankle(q); toe = F_(min(a, 0)); touch = (2, 0.)
        else:
            u = (q - D) / (1 - D); h = 1e-4; va, vb = ((ankle(D) - ankle(D - h)) / h * (1 - D), (ankle(h) - ankle(0)) / h * (1 - D)); at = swing(u, ankle(D), ankle(0), va, vb) + V(0, 0, .030 * math.sin(math.pi * u) ** 2); k = u * u * (3 - 2 * u); toe = F_(min(a, 0) + max(a, 0) * k); touch = None
        feet[sd] = dict(at=at, foot=F, toe=toe, pole=V(.12 * g, -1, .1), touch=touch)
    p.tail([13 + 1.5 * b2(-.1), 10 + 2 * b2(-.18), 8 + 2.5 * b2(-.26), 6 + 3 * b2(-.34), 4 + 3 * b2(-.42)], [6 * math.sin(PI2 * (f - .08 * k)) for k in range(5)]); return p, feet, None, {}
def climb(t, down=False, T=.80, D=.62):
    """opposite hand and foot move together; the other two hold the wall and slide past the body at exactly the app's speed"""
    f = -t / T if down else t / T; st = APP_SPEED * T * D; p = rg.Pose(); r = p.r; s = math.sin(PI2 * f); c = math.cos(PI2 * f); b2 = lambda ph=0: math.cos(2 * PI2 * (f + ph)); wy = -EDGE / math.sin(math.radians(CLIMB_YAW)) + .012; lean = 6
    p.shift = V(-.012 * s, wy + WALL + .05, .006 * b2(-.1)); r('hips', X_, lean - 4).r('hips', Y_, 4 * s).r('hips', Z_, 5 * c); r('spine', X_, -3).r('spine', Y_, -3 * s).r('spine', Z_, -4 * c); r('chest', X_, -4).r('chest', Y_, -5 * s).r('chest', Z_, -3 * c)
    nod = 5 if down else -13; r('neck', X_, nod * .35).r('neck', Y_, 2.0 * s).r('head', X_, nod * .65 + 1.5 * b2(-.15)).r('head', Y_, 3.5 * s).r('head', Z_, (8 if down else 5) * math.sin(PI2 * (f - .1))); feet, hands = {}, {}
    def reach(q, z0):      # height and distance from the wall
        if q < D: return z0 - st * q / D, 0.
        u = (q - D) / (1 - D); return swing(u, z0 - st, z0, -st / D * (1 - D), -st / D * (1 - D)), math.sin(math.pi * u) ** 1.2
    for sd, g in S_.items():
        o = 0 if g > 0 else .5; zh, lh = reach((f + o) % 1, .765 if down else .800); zf, lf = reach((f + o + .5) % 1, .322); up = (zh - .62) / .18
        r('eye.' + sd, X_, 10 if down else -5); r('shoulder.' + sd, V(0, -g, 0), 6 + 15 * min(max(up, 0), 1)); p.fing(sd, 14 + 18 * lh, 6)
        hands[sd] = dict(at=V(.212 * g, wy + .025, zh), hd=unit(V(.10 * g, -.02 + .22 * lh, 1)), back=unit(V(.12 * g, 1, .05 - .25 * lh)), pole=V(.75 * g, .45, -.75), touch=(1, wy + .045 * lh))
        F = rot(Z_, 24 * g) @ rot(X_, -42 + 22 * lf); toe = rot(Z_, 14 * g) @ rot(X_, -78 + 40 * lf); feet[sd] = dict(at=V(.140 * g, wy + .075, zf - .02), foot=F, toe=toe, pole=V(1.0 * g, -.35, .45), touch=(1, wy + .045 * lf)); r('ear.' + sd, X_, (4 if down else 8) + 3 * b2(-.2))
    p.tail([-16 + 3 * b2(-.1), -6 + 3 * b2(-.2), 6, 14, 18], [9 * math.sin(PI2 * (f - .1 * k)) for k in range(5)]); return p, feet, hands, {}
CLIPS = dict(Gentle_Idle=(8., idle), Walk=(.96, walk), Climb_Up=(.80, climb), Climb_Down=(.80, lambda t: climb(t, True)))
def moment(B, fn, t):
    """one moment of a clip: world turns, joint positions, sliders, limb stretch"""
    p, feet, hands, w = fn(t); st = {}; G, O = solve(B, p, feet, hands, st); return G, O, w, st
MOUTH = dict(Mouth_Smile=(dict(Mouth_Jaw=9), dict(Mouth_Corner_L=(.004, 0, .005), Mouth_Corner_R=(-.004, 0, .005))), Mouth_CornersDown=({}, dict(Mouth_Corner_L=(-.001, 0, -.007), Mouth_Corner_R=(.001, 0, -.007))))
