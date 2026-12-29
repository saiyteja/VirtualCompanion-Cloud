"""Blue monkey, stage B6: greetings, and sleeping at night with cap and blanket (milestone 5 of the app).
  Hello, Hello_Hop      short greetings            Peek, Peek_Boo   looks in from behind the edge of the screen (edge at PEEK_EDGE of the clip)
  Run (loop), Joy       runs in, jumps and holds its arms out
  Night_Down            yawns, puts the cap on, lies down, the blanket floats down on it; goes on with Asleep of stage B3
  Sleep_Eye, Sleep_Turn opens one eye, turns away and back; with or without cap and blanket
  Night_Rise            throws the blanket off, rubs its eyes, stretches, shakes the cap off
The "_R" clips of peeking and running look and run to the right, those of sleeping have the head on the left.
  make() -> every B5 clip plus the new ones"""
import math
import numpy as np
import b6_model as P6                     # first: adds the bones of cap, blanket and hair
import b1_monkey as M, b1_moves as V, b2_clips as K
import b5_clips as N5, b3_clips as N, b4_clips as N4
from b1_monkey import A, unit, smooth
from b1_moves import key, rad, Rx, Ry, Rz, PI
from b3_clips import B, mix, squash, osc, ring, look, track, tail, once, ground, FPS, STAND, SITY, SITZ, O, Zz, lie_pose, sit_pose, yawn_pose, bed_pose
from b4_clips import take, win, like, at_head, stand, relaxed, ARMS
from b5_clips import foot, sparks, LEGS
CRUMBS = N.CRUMBS; _b5 = N5.make; IX, REST, SG = M.IX, V.REST, V.SG; I3 = np.eye(3)
FOOT_END = .560                           # the foot end of the blanket while it sleeps
PEEK_EDGE, HIDDEN = .08, -.40             # place of the screen edge in the peeking clips, and of the monkey when nothing of it can be seen
RUN_T, RUN_STRIDE = .46, .66; RUN_SPEED = RUN_STRIDE / RUN_T
CAP_ON, CAP_OFF = 4.74, 4.98              # seconds in Night_Down and Night_Rise at which the hair goes and comes back

# ---------------------------------------------------------------- one eye that is only half open
_face = V.apply_face
def apply_face(R, H, S, f, t):
    _face(R, H, S, f, t)
    if 'wopen' in f and f.get('wink', 0) >= .5: S[IX['eyeO_L']] = np.broadcast_to(S[IX['eyeO_L']], 3) * A(1.04, 1, f['wopen'])
V.apply_face = apply_face

# ---------------------------------------------------------------- cap and blanket are put on a finished clip
AWAY = (A(0, 0, 0), I3, 1.); COVER = (A(0, 0, 0), I3, A(1, 1, 1))
def dress(clip, cap=None, cover=None, still=False):
    """cap(t) -> offset, turn, size in the head; cover(t) -> offset, turn, size on the floor. The tip of the cap swings with weight"""
    cap, cover = cap or (lambda t: AWAY), cover or (lambda t: COVER); fr = clip['frames']; n = len(fr); L = P6.STEP; soft = np.array([.02, .10, .30, .52, .68, .78, .84]); p = v = None; dt = 1 / FPS
    def place(q):
        c, r, k = cap(q['t']); Rh = q['R'][IX['head']]; Rc = Rh @ r; h = q['H'][IX['head']] + Rh @ (P6.BASE + c - REST[IX['head']]); return Rc, h, max(float(k), 1e-3)
    def wish(Rc, h, k):
        u = Rc @ P6.UPD; side = Rc @ A(-1, 0, 0); down = unit(A(-.22, -.30, -.86) + .42 * side); out = [h]
        for j in range(P6.LINKS): d = unit(u * (1 - soft[j]) + down * soft[j] * 1.05); out.append(out[-1] + d * L[j] * k)
        z = np.array(out); z[1:, 2] = np.maximum(z[1:, 2], .055); return z
    for turn in range(3 if clip['loop'] else 1):
        for i, q in enumerate(fr if turn == 0 else fr[1:]):
            R, H, S = q['R'], q['H'], q['S']; Rc, h, k = place(q); w = wish(Rc, h, k)
            if still:      # the app never shows the cap in this clip: keep it where it needs no steps
                pts = np.array([h + Rc @ P6.UPD * s * k for s in np.r_[0, np.cumsum(L)]])
            else:
                if p is None: p, v = w.copy(), 0 * w
                kk = np.linspace(420, 120, P6.LINKS + 1)[:, None]
                for _ in range(8): a = kk * (w - p) - 2 * .34 * np.sqrt(kk) * v; v = v + a * dt / 8; p = p + v * dt / 8
                p[0] = h; pts = [h]
                for j in range(P6.LINKS): pts.append(pts[-1] + unit(p[j + 1] - pts[-1]) * L[j] * k)
                pts = np.array(pts); p[1:] = pts[1:]
            for b in ('cap', 'cap_on'): R[IX[b]], H[IX[b]], S[IX[b]] = Rc, h, k
            prev = Rc
            for j in range(P6.LINKS):
                d = unit(pts[j + 1] - pts[j]); prev = turned(prev, prev @ P6.UPD, d); R[IX[f'cap_{j + 1}']] = prev; H[IX[f'cap_{j + 1}']] = pts[j]; S[IX[f'cap_{j + 1}']] = k
            c, r, s = cover(q['t']); x0 = A(FOOT_END, SITY * .75 - .06, 0)
            for b in ('blanket', 'blanket_on'): R[IX[b]], H[IX[b]], S[IX[b]] = r, x0 + c, np.maximum(np.broadcast_to(np.asarray(s, float), 3), 1e-3)
            S[IX['blanket_on']] = S[IX['blanket']][0]
            for x, y in (('hair_on', 'hair'),): R[IX[x]], H[IX[x]], S[IX[x]] = R[IX[y]], H[IX[y]], S[IX[y]]
    if clip['loop']:
        for k in ('R', 'H', 'S'): fr[-1][k] = fr[0][k]
    return clip
def turned(Q, a, b):
    """turns Q the short way so that a becomes b"""
    v = np.cross(a, b); c = max(float(a @ b), -.98); X = np.array([[0, -v[2], v[1]], [v[2], 0, -v[0]], [-v[1], v[0], 0]]); return (I3 + X + X @ X / (1 + c)) @ Q
def mirror(c):
    """the other side; the blanket is the same in front and behind, so there it is turned around instead"""
    m = K.mirror(c); T = Rz(PI)
    for q in m['frames']:
        for b in ('blanket', 'blanket_on'): q['R'][IX[b]] = q['R'][IX[b]] @ T
    return m

# ---------------------------------------------------------------- short greetings
def both(p, i, q, w):
    for n in ARMS: p[n][i] = p[n][i] * (1 - w) + q[n][i] * w
def hello():         # a look, a tilt of the head and a little wave next to the cheek
    T = 2.15
    def pose(t):
        g = win(t, .14, .46, 1.62, 1.98); s = win(t, .42, .56, 1.42, 1.62); c = 2 * PI * 2.6 * (t - .42); dip = math.exp(-((t - .13) / .075) ** 2); p = B((.012 * g, 0, STAND - .020 * dip + .006 * g + .004 * osc(t, .7)), (-4 * g, 1 + 3 * dip, 3 * g), (-3 * g, -2 - 2 * g, 4 * g)); p['head'][:] = (4 * g, 7 * dip - 5 * g, 15 * g + 2.0 * math.sin(c / 2) * s); N.feet(p); relaxed(p, t); h = like(p); h['shrug'][1] = .035; a = rad(14 + 24 * math.sin(c) * s)
        V.arm(h, 1, (.150 + .030 * math.sin(a), -.120, .070), (math.sin(a), -.12, math.cos(a)), (0, -1, .05), (.85, .25, -.7)); both(p, 1, h, g); p['hand'][1] += A(-.03, -.05, 0) * math.sin(PI * g); p['curl'][:] = (.2, .2 - .45 * g); squash(p, .035 * dip - .020 * ring(t, .22) - .012 * ring(t, 1.95)); return p
    return once(T, pose, lambda t: track(t, [(-1, O), (.12, look(mouth='O', mo=.38, brow=1.0, wide=1.05)), (.50, look('H', mouth='S', brow=.9)), (1.50, look(mouth='S', brow=.7, wide=1.02)), (1.95, O)], ()), tail([(0, 'stand'), (.5, 'party'), (1.8, 'party'), (T, 'stand')], 1.5, 7, 15), fx=lambda t, q: ground(q, 0.))
def hello_hop():     # a small hop with both hands up
    T = 2.2; U0, U1 = .34, .64; hy = lambda t: 4 * .055 * (lambda s: s * (1 - s))(float(np.clip((t - U0) / (U1 - U0), 0, 1)))
    def pose(t):
        crouch = win(t, .06, .25, U0 - .03, U0 + .04); air = win(t, U0 - .02, U0 + .08, U1 - .06, U1 + .02); land = math.exp(-((t - U1 - .07) / .065) ** 2); g = win(t, .20, .54, 1.52, 1.98); c = 2 * PI * 2.4 * (t - U1); s = win(t, U1 - .1, U1 + .05, 1.45, 1.62); b = math.sin(c / 2) * s
        p = B((.010 * b, 0, STAND - .045 * crouch + .016 * air - .040 * land + hy(t)), (3 * b, 1 + 9 * crouch + 6 * land, 4 * b), (-2 * b, -2 + 4 * crouch - 6 * g + 4 * land, 3 * b)); p['head'][:] = (0, 5 * crouch - 6 * g + 5 * land, 8 * b); N.feet(p); p['foot'][:, 2] += hy(t); relaxed(p, t); h = like(p); h['shrug'][:] = .055; p['reach'][0] = 1.38
        for i in (0, 1): a = rad(20 + 22 * math.sin(c + (0 if i else PI)) * s); V.arm(h, i, (.165 + .04 * math.sin(a), -.085, .165), (math.sin(a), -.1, math.cos(a)), (0, -1, .05), (.85, .25, -.6)); lo = like(p); V.swingarm(lo, i, -44 * crouch + 5, 21, 24); both(p, i, lo, crouch); both(p, i, h, g); p['hand'][i] += A(SG[i] * .04, -.05, 0) * math.sin(PI * g)
        p['curl'][:] = .2 - .45 * g; squash(p, .06 * crouch - .06 * air + .08 * land - .03 * ring(t, U1 + .10) - .012 * ring(t, 1.95)); return p
    return once(T, pose, lambda t: track(t, [(-1, O), (.20, look(mouth='O', mo=.6, brow=1.1, wide=1.06)), (.40, look('H', mouth='O', mo=.95 + .10 * osc(t, 2.4), brow=1.0)), (1.60, look('H', mouth='S', brow=.8)), (1.98, O)], ()), tail([(0, 'stand'), (.5, 'party'), (1.8, 'party'), (T, 'stand')], 1.9, 8, 18), fx=lambda t, q: {**ground(q, 0., 1 - 1.5 * hy(t)), **N.puff((t - U1) / .5, 0., .45)})

# ---------------------------------------------------------------- looking in from behind the edge of the screen
def lean(t, x, k, low=0., grip=1., wave=0., tilt=0., nod=0.):
    """body at x behind the edge, k = how far it leans in (0..1), low = crouched, grip = left hand holds the edge, wave = right hand is seen waving"""
    p = B((x, 0, STAND + .012 * k - .085 * low), (3 * k, 2 + 16 * low, 13 * k), (4 * k, 2 - 5 * k + 5 * low, 15 * k)); p['head'][:] = (4 * k, -3 * k + nod - 6 * low, 7 * k + tilt); lift = k * (1 - low)
    foot(p, 0, x + .062, 14); foot(p, 1, x - .085 - .055 * lift, 14, -30 * lift, .055 * lift); relaxed(p, t); h = like(p); V.arm(h, 1, (.100, -.080, -.120), (.2, -.4, -.85), (-.9, .1, 0), (.7, .7, -.4)); both(p, 1, h, .6 * k); e = like(p); p['reach'][0] = 1.42; e['shrug'][0] = .02
    N.hand(e, 0, (PEEK_EDGE + .012, -.120, .365 - .10 * low), (.62, -.20, .75), (-.55, .80, .1), (.35, .25, -.9)); both(p, 0, e, grip); p['curl'][0] = .2 + .35 * grip
    if wave > 0: w = like(p); a = rad(10 + 26 * math.sin(2 * PI * 2.6 * t)); w['shrug'][1] = .05; N.hand(w, 1, (PEEK_EDGE + .060 + .035 * math.sin(a), -.225, .415), (math.sin(a) * .8, -.15, 1), (0, -1, .05), (-.2, -.4, -.9)); p['reach'][0] = 1.55; both(p, 1, w, wave); p['curl'][1] = .2 - .4 * wave
    return p
def peek():
    T = 3.5
    def pose(t):
        k = key(t, [(0, 0), (.12, 0), (.62, 1.05), (.80, .98), (1.30, 1.0), (1.55, 1.12), (2.62, 1.12), (3.05, 0), (T, 0)]); x = key(t, [(0, HIDDEN), (.10, HIDDEN), (.60, -.045), (.78, -.055), (2.62, -.050), (2.78, -.060), (3.22, HIDDEN), (T, HIDDEN)]); see = win(t, 1.18, 1.34, 2.55, 2.8); p = lean(t, x, k, 0., win(t, .20, .42, 2.70, 2.92), 0., 7 * see + 3 * osc(t, 1.3) * see, 0); y = key(t, [(0, 0), (.62, 0), (.85, 17), (1.02, 17), (1.26, -5), (2.6, -5), (3, 0), (T, 0)]); p['head'][0] += y; p['head'][1] -= 6 * math.exp(-((t - 1.30) / .10) ** 2); squash(p, -.03 * win(t, .3, .5, .62, .8) - .03 * math.exp(-((t - 1.30) / .08) ** 2) + .025 * ring(t, 1.32)); return p
    f = lambda t: track(t, [(-1, look(mouth='S', brow=.8)), (.45, look(mouth='S', brow=1.0, wide=1.02)), (1.22, look(mouth='O', mo=.80, brow=1.5, wide=1.10)), (1.62, look('H', mouth='O', mo=.85 + .1 * osc(t, 2.6), brow=1.0)), (2.75, look(mouth='S', brow=.8))], (.92,))
    return once(T, pose, f, tail([(0, 'party')], 1.6, 6, 12), fx=lambda t, q: ground(q, None))
def peek_boo():      # only the eyes, low and careful; gone; then out it comes, high up
    T = 3.9
    def pose(t):
        a = win(t, .10, .52, 1.12, 1.36); b = win(t, 1.66, 1.92, 3.05, 3.42); k = .86 * a + 1.14 * b; x = HIDDEN + (-.075 - HIDDEN) * max(win(t, .08, .48, 1.16, 1.44), 0) + (-.045 - HIDDEN) * win(t, 1.62, 1.90, 3.08, 3.50); low = win(t, -1, 0, 1.40, 1.62); s = win(t, 1.9, 2.1, 2.9, 3.05); p = lean(t, x, k, low, max(a, b), 0., 6 * osc(t, 1.9) * s - 3 * low, 0); p['head'][0] += 13 * win(t, .60, .74, .90, 1.04); p['pos'][2] += .016 * abs(osc(t, 1.9)) * s
        squash(p, .02 * low * a - .07 * math.exp(-((t - 1.86) / .09) ** 2) + .05 * ring(t, 1.92)); return p
    f = lambda t: track(t, [(-1, look(mouth='S', brow=.9)), (.50, look(mouth='S', brow=1.1, wide=1.04)), (1.62, look('H', mouth='O', mo=1.10, brow=1.2)), (2.30, look('H', mouth='O', mo=.80 + .15 * osc(t, 1.9), brow=1.0)), (3.10, look(mouth='S', brow=.8))], (.82, 1.0))
    return once(T, pose, f, tail([(0, 'party')], 1.8, 6, 12), fx=lambda t, q: ground(q, None))

# ---------------------------------------------------------------- running
def run():
    v = RUN_SPEED; D = .36
    def pose(t):
        c = (t / RUN_T) % 1; b = (2 * c) % 1; up = math.sin(PI * float(np.clip((b - .30) / .70, 0, 1))); low = math.sin(PI * float(np.clip(b / .42, 0, 1))); s1 = math.cos(2 * PI * c); p = B((0, 0, STAND - .020 * low + .036 * up), (58 + 12 * s1, 13 + 4 * low, 4 * math.sin(2 * PI * c)), (-24 * s1, 3 + 3 * low, -5 * math.sin(2 * PI * c))); p['head'][:] = (-40 + 11 * s1, -14 + 6 * math.sin(2 * PI * b - .9), -5 * math.sin(2 * PI * c - .4)); half_ = v * RUN_T * D / 2
        for i in (0, 1):
            u = (c + .5 * i) % 1
            if u < D: x, h, pit = half_ - v * RUN_T * u, 0., 14 * (1 - float(smooth(0, .10, u))) - 42 * float(smooth(.55, 1, u / D))
            else: q = (u - D) / (1 - D); x = -half_ + 2 * half_ * float(smooth(.12, 1, q)) - .040 * math.sin(PI * q); h = .105 * math.sin(PI * q ** .8); pit = -72 * float(1 - smooth(.35, .85, q)) * float(smooth(-.45, .15, q)) + 14 * float(smooth(.7, 1, q))
            V.stand_foot(p, i, .050 + x, 74, .055, pit, h + max(0., -math.sin(rad(pit))) * .095 + max(0., math.sin(rad(pit))) * .03)
            w = math.sin(2 * PI * c + PI * i); a = rad(18 + 16 * math.sin(4 * PI * c + i)); p['shrug'][i] = .05; V.arm(p, i, (.165 + .03 * math.sin(a), -.090 - .03 * w, .150 + .030 * w), (math.sin(a), -.25, math.cos(a)), (0, -1, .1), (.85, .3, -.55)) if i == 0 else V.swingarm(p, i, 8 + 46 * w, 26, 62)
        p['reach'][0] = 1.40; p['curl'][:] = (-.2, .5); squash(p, .045 * low - .030 * up); return p
    def fx(t, q):
        out = ground(q, 0., 1.)
        for s in range(2):
            u = ((t - s * RUN_T / 2) % RUN_T) / (RUN_T * .85)
            if u < 1:
                for j in range(2): k = math.sin(PI * min(1, u * 1.02)) ** .7; out[f'dust_{s * 2 + j}'] = (A(-.02 - v * u * RUN_T * .5 - .06 * j, -.02 + .05 * j, .025 + .06 * u * (1 + j)), I3, .70 * k * (1 - .25 * j))
        return out
    return K.loop(RUN_T * 2, FPS, pose, lambda t: track(t, [(-1, look('H', mouth='O', mo=.95 + .15 * math.sin(4 * PI * t / RUN_T), brow=1.1))]), tail([(0, 'party')], 1 / RUN_T, 7, 12), fx=fx)

# ---------------------------------------------------------------- joy: stops, jumps, holds its arms out to the user, hugs
JU0, JU1 = .62, .98
def joy():
    T = 4.2; hy = lambda t: 4 * .105 * (lambda s: s * (1 - s))(float(np.clip((t - JU0) / (JU1 - JU0), 0, 1))) + sum(4 * h * (lambda s: s * (1 - s))(float(np.clip((t - a) / .26, 0, 1))) for a, h in ((1.62, .030), (2.02, .030)))
    def pose(t):
        skid = 1 - float(smooth(.02, .42, t)); slide = math.exp(-((t - .15) / .12) ** 2); crouch = win(t, .30, .50, JU0 - .03, JU0 + .05); air = win(t, JU0 - .02, JU0 + .09, JU1 - .08, JU1 + .01); land = math.exp(-((t - JU1 - .07) / .065) ** 2); o = win(t, JU0 - .12, JU0 + .12, 2.72, 3.05); hug = win(t, 2.78, 3.10, 3.62, 4.05); s = win(t, 1.2, 1.5, 2.6, 2.8); w = 2 * PI * (t - 1.62) / .80; b = math.sin(w) * s; sw = math.sin(2 * PI * (t - 2.9) / .95) * hug
        p = B((.018 * b + .012 * sw, 0, STAND - .025 * slide - .062 * crouch + .020 * air - .045 * land + hy(t)), (58 * skid, 2 - 13 * slide + 13 * crouch - 4 * air + 7 * land + 6 * s, 5 * b + 4 * sw), (-4 * skid, -3 + 5 * crouch - 9 * air + 4 * land - 3 * s + 3 * hug, 4 * b + 5 * sw)); p['head'][:] = (-42 * skid, 5 * crouch - 13 * air + 6 * land - 7 * s + 5 * hug, 9 * b + 8 * hug + 6 * sw)
        for i in (0, 1): foot(p, i, SG[i] * (.086 + .012 * o), 13 + 45 * skid, 22 * slide - 28 * air); f = like(p); V.leg(f, i, (.085, -.05, -.200), (.40, -.65, -.5), (0, -.5, -.9), (.6, -1, .1)); [p[n].__setitem__(i, p[n][i] * (1 - air) + f[n][i] * air) for n in LEGS if n != 'foot']; p['foot'][i] = (p['foot'][i] + A(0, 0, hy(t))) * (1 - .8 * air) + f['foot'][i] * .8 * air
        relaxed(p, t); lo, op, hg = like(p), like(p), like(p); op['shrug'][:] = .055; hg['shrug'][:] = .040; p['reach'][0] = 1.50; beat = .012 * math.sin(2 * w)
        for i in (0, 1):
            V.swingarm(lo, i, -56 * crouch + 5, 22, 26); up = win(t, JU0 - .12, JU0 + .08, 1.10, 1.45); V.arm(op, i, (.215 - .03 * up, -.150 + .09 * up, .050 + .215 * up + beat), (.62 - .15 * up, -.62 + .5 * up, .42 + .5 * up), (0 - .25 * (1 - up), -.75, .65 - .5 * up), (.80, .35, -.6)); V.arm(hg, i, (-.075, -.165 - .012 * i, -.055 + .045 * i), (-.93, -.15, .25), (-.1, .98, 0), (.95, -.05, -.35))
        a = float(smooth(.20, .40, t)); q = like(p); V.arm(q, 0, (.165, -.075, .120), (.45, -.25, .85), (0, -1, .1), (.85, .3, -.55)); V.swingarm(q, 1, 8, 26, 62); q['shrug'][0] = .05
        take(p, mix(mix(mix(q, lo, a), op, o), hg, hug) if t < 3.3 else mix(p, hg, hug)); p['curl'][:] = .2 - .45 * o + .25 * hug; squash(p, .05 * slide + .065 * crouch - .070 * air + .10 * land - .04 * ring(t, JU1 + .11) + .012 * math.cos(2 * w) * s - .015 * ring(t, 4.0)); return p
    f = lambda t: track(t, [(-1, look('H', mouth='O', mo=1.0, brow=1.1)), (.30, look(mouth='O', mo=.7, brow=1.3, wide=1.08)), (JU0, look('H', mouth='O', mo=1.15, brow=1.3)), (1.45, look('H', mouth='O', mo=.95 + .15 * osc(t, 2.5), brow=1.0)), (2.95, look('H', mouth='S', brow=.9)), (3.90, O)], ())
    def fx(t, q): return {**ground(q, None, 1 - 2.0 * hy(t)), **(N.puff((t - .06) / .5, .10, .6) if t < .7 else N.puff((t - JU1) / .55, 0., .7)), **sparks(A(0, .02, .62), (t - JU0 - .10) / .95, .46, .12)}
    return once(T, pose, f, tail([(0, 'party'), (3.4, 'party'), (T, 'stand')], 2.0, 9, 20), fx=fx)

# ---------------------------------------------------------------- the night
def cap_comes(t):      # pops up over the head and is pulled down with both hands
    u = float(np.clip((t - CAP_ON + .40) / .40, 0, 1)); g = float(smooth(CAP_ON - .86, CAP_ON - .68, t)) * (1 + .20 * math.exp(-max(0, t - CAP_ON + .70) * 9) * math.sin(max(0, t - CAP_ON + .70) * 26)); return A(0, 0, .175 * (1 - u * u * (3 - 2 * u)) - .012 * math.exp(-((t - CAP_ON - .05) / .05) ** 2)), Ry(rad(5 * math.sin(15 * t) * (1 - u))), g
B0, B1 = 6.98, 8.06
def cover_comes(t):      # unfolds in the air, sinks down and settles
    if t < B0: return A(0, 0, .30), I3, A(1e-3, 1e-3, 1e-3)
    g = float(smooth(B0, B0 + .34, t)); u = float(np.clip((t - B0 - .16) / (B1 - B0 - .16), 0, 1)); d = u * u * (3 - 2 * u); z = .235 * (1 - d) * (1 - .15 * math.sin(PI * u)); a = 1 - d; r = ring(t, B1 - .10, 2.6, 6.); return A(.05 * a, 0, z), Ry(rad(5 * math.sin(7 * (t - B0)) * a)), A((.30 + .70 * g) * (1 + .03 * r), (.40 + .60 * g) * (1 + .10 * a + .05 * r), (.25 + .42 * g + .33 * float(smooth(.35, 1, u))) * (1 - .10 * r))
def night_down():
    T = 8.9; SHIFT = 1.40; C0 = CAP_ON - .92      # yawns, sits down, puts the cap on, lies down
    def pose(t):
        p = bed_pose(t - SHIFT * float(smooth(3.80, 5.55, t)))
        g = win(t, C0, C0 + .34, CAP_ON + .08, CAP_ON + .44)
        if g > 0:
            c, _, _ = cap_comes(t); pull = math.exp(-((t - CAP_ON - .06) / .07) ** 2); up = win(t, C0 + .08, C0 + .30, C0 + .50, CAP_ON); p['head'] = p['head'] * (1 - g) + A(0, 3, 2 * osc(t, 1.2)) * g; p['head'][1] += -7 * up + 11 * pull; p['chest'][1] -= 5 * g; h = like(p); h['shrug'][:] = .070; p['reach'][0] = 1.52
            for i in (0, 1): at_head(h, i, (.225, -.045, .345 + min(c[2], .14)), (-.35, .05, .93), (-.85, .45, 0), (.95, .10, -.40))
            take(p, h, w=g); p['hand'] += A(0, -.05, 0) * math.sin(PI * g); p['curl'][:] = .35 * g; squash(p, -.02 * up + .06 * pull - .03 * ring(t, CAP_ON + .08))
        lift = win(t, B0 - .17, B0 + .08, B0 + .43, B0 + .93)
        if lift > 0: h = like(p); h['shrug'][0] = .04; p['reach'][0] = 1.45; N.hand(h, 0, (.10, -.12, .46 - .30 * float(smooth(B0 + .23, B0 + .93, t))), (.45, -.25, .85), (0, -1, 0), (.6, -.2, .7)); both(p, 0, h, lift)
        snug = win(t, B0 + .95, B0 + 1.15, B0 + 1.30, T - .10); p['head'][2] += 4 * snug; p['head'][1] += 4 * snug; p['shrug'] += .03 * snug; return p
    f = lambda t: track(t, [(-1, O), (.10, look(open=.74, brow=1.2)), (.62, look('Z', mouth='O', mo=1.28 + .04 * osc(t, 7), brow=1.4)), (1.90, look('Z', mouth='O', mo=.45, brow=.6)), (2.12, look('Z', brow=.8)), (C0 + .02, look(open=.72, brow=1.1)), (CAP_ON, look('H', mouth='S', brow=.6)), (CAP_ON + .62, look('Z', brow=.7)), (6.1, Zz), (B0 - .12, look('Z', mouth='S', brow=.5)), (T - .55, Zz)], ())
    c = once(T, pose, f, tail([(0, 'stand'), (3.4, 'sit'), (6.2, 'lie')], .45, 4, 6), fx=lambda t, q: {**ground(q, None, 1 + .55 * float(smooth(N.LIE0 + SHIFT, N.LIE1 + SHIFT, t))), **sparks(q['H'][IX['head']] + q['R'][IX['head']] @ A(0, -.05, .52), (t - CAP_ON + .86) / .75, .24, .10, .8), **sparks(A(.30, -.05, .42), (t - B0) / .85, .40, .16, .9)}); return dress(c, cap_comes, cover_comes)
def breath_cover(T=4.4): return lambda t: (A(0, 0, 0), I3, A(1, 1 + .008 * math.sin(2 * PI * t / T), 1 + .020 * -math.sin(2 * PI * t / T + .25)))
_asleep = N.asleep
def asleep(): return dress(_asleep(), None, breath_cover())
def sleep_eye():     # opens one eye, sees who it is, smiles and sleeps on
    T = 3.4
    def pose(t): g = win(t, .30, .70, 2.25, 2.85); p = lie_pose(t, -math.sin(2 * PI * t / T)); p['head'] += A(3 * g, -5 * g, -7 * g + 1.6 * osc(t, 1.1) * g); p['shrug'][1] += .015 * g; p['pos'][2] += .003 * g; return p
    f = lambda t: dict(track(t, [(-1, Zz), (.55, look('Z', mouth='S', brow=.9)), (2.45, Zz)]), **(dict(wink=win(t, .42, .72, 2.20, 2.52), wkind='HO', wopen=.62 + .10 * win(t, .9, 1.15, 1.7, 2.0)) if .42 < t < 2.52 else {}))
    return dress(once(T, pose, f, tail([(0, 'lie')], 1 / T, 5, 5), fx=lambda t, q: ground(q, None, 1.55)), None, lambda t: breath_cover(T)(t))
def sleep_turn():    # one eye, a grumble, turns onto its back and snuggles in again
    T = 4.4
    def roll(t): return key(t, [(0, 0), (.95, 0), (1.12, -.08), (1.75, 1.05), (2.0, 1), (2.55, 1), (3.22, -.06), (3.45, 0), (T, 0)])
    def pose(t):
        r = roll(t); e = win(t, .22, .45, .85, 1.05); mv = math.sin(PI * float(np.clip(r, 0, 1))); p = lie_pose(t, -math.sin(2 * PI * t / T)); p['hip'] += A(34 * r, 0, 0); p['chest'] += A(8 * r, -4 * r, 2 * r); p['head'] += A(-16 * r + 3 * e, -5 * r - 4 * e, -10 * r - 6 * e); p['pos'][2] += .012 * mv; p['foot'][:, 2] += .015 * mv; a = like(p); a['shrug'][0] = .02
        V.arm(a, 0, (.02, -.150, -.120), (-.75, -.30, -.40), (-.4, .85, -.2), (.95, .1, -.2)); both(p, 0, a, float(np.clip(r, 0, 1))); snug = win(t, 3.30, 3.50, 3.70, 4.15); p['head'] += A(0, 5, 5) * snug; p['shrug'] += .03 * snug; squash(p, .015 * math.exp(-((t - 1.82) / .08) ** 2)); return p
    f = lambda t: dict(track(t, [(-1, Zz), (.40, look('Z', mouth='S', brow=.9)), (1.02, look('Z', mouth='O', mo=.42 + .10 * osc(t, 3), brow=.5)), (1.95, look('Z', mouth='S', brow=.4)), (3.35, look('Z', mouth='S', brow=.6)), (4.0, Zz)]), **(dict(wink=win(t, .24, .48, .78, 1.0), wkind='HO', wopen=.66) if .24 < t < 1.0 else {}))
    def cover(t): r = roll(t); d = win(t, 1.05, 1.5, 2.6, 3.3); s = math.exp(-((t - 1.80) / .12) ** 2) + math.exp(-((t - 3.28) / .12) ** 2); c, q, z = breath_cover(T)(t); return A(-.010 * r, 0, 0), Rx(rad(.8 * osc(t, 1.3) * d)), z * A(1 + .010 * s, 1 + .050 * d + .02 * s, 1 + .085 * d - .035 * s)
    return dress(once(T, pose, f, tail([(0, 'lie')], 1 / T, 5, 5), fx=lambda t, q: ground(q, None, 1.55)), None, cover)
def cover_goes(t):     # thrown off to the side of the feet, shrinks into stars
    u = float(np.clip((t - .58) / .62, 0, 1)); k = 1 - float(smooth(.45, 1, u)); return A(.02 * u, 0, .34 * math.sin(PI * .5 * u)), Ry(rad(-14 * u)), A(1, 1 + .06 * u, 1 - .25 * u) * max(k, 1e-3)
def cap_goes(t):
    u = float(np.clip((t - CAP_OFF + .06) / .42, 0, 1)); return A(0, 0, .30 * (1 - (1 - u) ** 2)), Ry(rad(-60 * u)), (1 + .12 * math.sin(PI * min(1, 2 * u))) * (1 - float(smooth(.40, 1, u)))
def night_rise():
    T = 6.75; S1, UP = 1.62, 5.38; LEFT = .57
    def pose(t):
        if t < LEFT: g = float(smooth(.05, .5, t)); p = lie_pose(t, 0); p['head'] += A(3, -4, -5) * g; p['pos'][2] += .004 * g; return p
        if t < S1:      # sits up as in Wake
            k = (t - LEFT) / (S1 - LEFT); e = key(k, [(0, 0), (.18, .02), (.60, .62), (.88, 1.02), (1, 1)]); a, b = lie_pose(t, 0), sit_pose(t); a['head'] += A(3, -4, -5); a['pos'][2] += .004; p = mix(a, b, e); prop = float(smooth(.02, .36, k) * (1 - smooth(.75, .98, k))); N.hand(p, 1, (-.235, SITY - .06, .038), (-.8, -.45, -.2), (0, 0, -1), (-.6, .7, .5), prop); p['head'][2] -= 9 * math.sin(PI * k); return p
        if t < UP:
            p = sit_pose(t, 0); b = osc(t, .5); rub = win(t, 1.72, 2.02, 2.86, 3.08); st = win(t, 3.02, 3.34, 3.92, 4.20); see = win(t, 4.14, 4.28, 4.42, 4.60); sh = win(t, 4.46, 4.60, 5.02, 5.24); joy_ = win(t, 5.05, 5.2, 5.4, 5.8); p['chest'][1] += 4 * rub - 16 * st; p['chest'][2] += 5 * st - 2 * osc(t, 1.1) * rub; p['head'] += A(2 * osc(t, 1.1) * rub, 7 * rub - 22 * st - 14 * see + 7 * sh - 8 * joy_, 8 * osc(t, .9) * rub - 6 * st + 5 * see); p['head'][0] += 18 * math.sin(2 * PI * 4.4 * (t - 4.46)) * sh; p['chest'][0] += 5 * math.sin(2 * PI * 4.4 * (t - 4.46) - .6) * sh; r, h = like(p), like(p); r['shrug'][:] = .055; h['shrug'][:] = .065; p['reach'][0] = 1.46
            for i in (0, 1): c = 2 * PI * 2.4 * t + PI * i; at_head(r, i, (.088 + .016 * math.cos(c), -.235, .170 + .016 * math.sin(c)), (-.55, -.10, .80), (-.1, .98, .1), (.95, -.10, -.45)); V.arm(h, i, (.110 + .03 * i, -.03, .225 + .005 * osc(t, 7)), (.45, 0, .9), (0, -1, .1), (.8, .3, -.4))
            take(p, r, w=rub); p['hand'] += A(0, -.05, 0) * math.sin(PI * rub); take(p, h, w=st); p['curl'][:] = -.1 + .85 * rub - .3 * st; squash(p, .02 * rub - .045 * st - .02 * ring(t, 4.22)); return p
        k = float(np.clip((t - UP) / .70, 0, 1)); s0 = sit_pose(t); s0['head'] += A(0, -8, 0); p = mix(s0, yawn_pose(0), float(smooth(.05, .85, k))); p['pos'][2] = key(k, [(0, SITZ), (.14, SITZ - .012), (.60, .345), (.80, .318), (1, STAND)]); p['pos'][1] = SITY * (1 - float(smooth(.05, .55, k))); p['hip'][1] += 24 * math.sin(PI * min(1, k * 1.25)); squash(p, key(t, [(UP, 0), (UP + .10, .05), (UP + .42, -.07), (UP + .60, .04), (UP + .8, -.01), (T, 0)])); end = stand(t); j = float(smooth(T - .45, T - .03, t)); return mix(p, end, j) if j > 0 else p
    f = lambda t: track(t, [(-1, Zz), (.34, look(open=.45, brow=.9)), (1.05, look(open=.62, brow=1.0)), (1.86, look('Z', mouth='S', brow=.5)), (3.00, look('Z', mouth='O', mo=1.15 + .04 * osc(t, 7), brow=1.3)), (4.00, look(open=.80, mouth='S', brow=.8)), (4.20, look(mouth='O', mo=.62, brow=1.5, wide=1.08)), (4.48, look('H', mouth='S', brow=.6)), (CAP_OFF + .05, look(mouth='O', mo=.60, brow=1.4, wide=1.06)), (UP - .10, look('H', mouth='O', mo=.75, brow=.9)), (T - .35, O)], (.80, 1.30, 4.05))
    return dress(once(T, pose, f, tail([(0, 'lie'), (1.5, 'sit'), (UP + .7, 'stand')], .8, 5, 9), fx=lambda t, q: {**ground(q, None, 1.55 - .55 * float(smooth(LEFT, S1, t))), **sparks(A(.42, 0, .42), (t - 1.0) / .85, .36, .16), **sparks(q['H'][IX['cap']] + A(0, 0, .12), (t - CAP_OFF - .16) / .72, .30, .12, .85)}), cap_goes, cover_goes)

SIDED = dict(Peek=peek, Peek_Boo=peek_boo, Run=run, Joy=joy, Night_Down=night_down, Sleep_Eye=sleep_eye, Sleep_Turn=sleep_turn, Night_Rise=night_rise); PLAIN = dict(Hello=hello, Hello_Hop=hello_hop)
NEW = list(PLAIN) + [f'{n}_{s}' for n in SIDED for s in 'RL']; WORN = ('Night_Down', 'Night_Rise', 'Sleep_Eye', 'Sleep_Turn', 'Asleep')
def rest(c): return dress(c, still=True)
def make(only=None):
    out = _b5([n for n in only if n not in NEW] or ['-']) if only else _b5()
    for s in 'RL':
        if f'Asleep_{s}' in out: c = asleep(); out[f'Asleep_{s}'] = c if s == 'R' else mirror(c)
    for n, f in PLAIN.items():
        if not only or n in only: out[n] = f()
    for n, f in SIDED.items():
        if not only or f'{n}_R' in only or f'{n}_L' in only: c = f(); out[f'{n}_R'] = c; c = c if n in WORN else rest(c); out[f'{n}_L'] = mirror(c)
    for n, c in out.items():
        if not n.startswith(WORN) and not (n[-2:] == '_L' and n[:-2] in SIDED): out[n] = rest(c)
    return out
if __name__ == '__main__':
    import sys
    for n, c in make(sys.argv[1:] or [n for n in NEW if n[-2:] != '_L']).items():
        ix = [i for n_, i in IX.items() if n_ not in ('phones', 'blanket', 'blanket_on', 'cap', 'cap_on') and n_[:4] != 'cap_']; H = np.array([q['H'] for q in c['frames']]); m = np.array([q['miss'] for q in c['frames']]).max(0); j = np.abs(np.diff(H[:, ix], 2, axis=0)).max(2); q = np.argsort(-j.max(1))[:3]; cp = H[:, [IX[f'cap_{i}'] for i in range(1, 8)]]
        print(f"{n:13s} {c['times'][-1]:.2f} s  out of reach hand {m[:2].max():.3f} foot {m[2:].max():.3f}  cap x {cp[..., 0].min():.2f} z {cp[..., 2].min():.2f}..{cp[..., 2].max():.2f} sharpest", [(round(c['times'][i + 1], 2), M.NAMES[ix[j[i].argmax()]], round(float(j[i].max()), 3)) for i in q])
