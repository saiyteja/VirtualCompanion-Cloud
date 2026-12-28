"""Milestone 4 skeleton, skin weights and poses. Pure numbers (numpy); m4_make.py turns them into a Blender armature.
Bone names and parents of the app's current v12 character are all kept; the local axes follow v12 as well (see AXES below).
Units: Blender, character height about 1, facing -Y, its left side is +X, up is +Z."""
import numpy as np, math
import m2_body as mb, m2_rig as mr
from m2_rig import rot, frame, unit, Z
V = lambda *a: np.array(a, float)
MIR = V(-1, 1, 1); FINGERS = ('index', 'middle', 'little')
V12 = ('root hips spine neck head Mouth_Jaw Mouth_LowerLip Mouth_UpperLip Mouth_Corner_L Mouth_Corner_R upper_arm.L forearm.L paw_hand.L upper_arm.R forearm.R paw_hand.R '
       'tail_01 tail_02 tail_03 thigh.L shin.L paw_foot.L thigh.R shin.R paw_foot.R').split()
perp = lambda v, y: unit(np.asarray(v, float) - y * float(np.asarray(v, float) @ y))
# ---------------------------------------------------------------- skeleton
def skeleton(H, ec, ef, jaw, lips):
    """name -> dict(parent, head, tail, M) ; columns of M are the bone's local X, Y, Z axes in the resting model"""
    H, ec, ef = (np.asarray(a, float) for a in (H, ec, ef)); S, EL, WR, HIP, KN, AN, D1, D2, HD, BACK = (np.asarray(a, float) for a in (mb.S, mb.EL, mb.WR, mb.HIP, mb.KNEE, mb.ANK, mb.D1, mb.D2, mb.HD, mb.BACK)); J = {}
    def add(n, par, a, b, x=None, z=None):
        a, b = np.asarray(a, float), np.asarray(b, float); y = unit(b - a)
        if z is not None: z = perp(z, y); x = np.cross(y, z)
        else: x = perp(x, y); z = np.cross(x, y)
        J[n] = dict(parent=par, head=a, tail=b, M=np.stack([x, y, z], 1).astype(float))
    def pair(n, par, a, b, x=None, z=None):     # the right side is the mirror image, with Blender's usual mirrored axes
        for s, m in (('L', V(1, 1, 1)), ('R', MIR)): p = par if '.' not in par else par[:-1] + s; add(f'{n}.{s}', p, a * m, b * m, None if x is None else -x * m * (1 if s == 'R' else -1), None if z is None else z * m)
    up = lambda a, h: V(a[0], a[1], a[2] + h); X = V(1, 0, 0)
    for n, p, a, h in (('root', None, V(0, 0, 0), .10), ('hips', 'root', V(0, .012, .362), .070), ('spine', 'hips', V(0, .010, .432), .068), ('chest', 'spine', V(0, .006, .500), .104), ('neck', 'chest', V(0, .006, .604), .040), ('head', 'neck', V(0, .010, .644), .180)): add(n, p, a, up(a, h), X)
    TJ = [np.asarray(mb.TB, float) + np.asarray(mb.TD, float) * mb.TL * k / 5 for k in range(6)]
    for k in range(5): add(f'tail_0{k + 1}', 'hips' if k == 0 else f'tail_0{k}', TJ[k], TJ[k + 1], z=V(0, 0, 1))
    # AXES. v12: thigh and foot turn about X, arm about Z (pointing up). Same here. Knee and elbow: signs chosen so the app's angles bend them the natural way.
    pair('shoulder', 'chest', V(.022, .008, .580), S, z=V(0, 0, 1))
    pair('upper_arm', 'shoulder.L', S, EL, x=V(.05, -.92, .40)); flex = unit(np.cross(D1, D2)); pair('forearm', 'upper_arm.L', EL, WR, z=flex); mid = EL + (WR - EL) * .5; pair('forearm_twist', 'forearm.L', mid, WR, z=flex); pair('paw_hand', 'forearm.L', WR, WR + HD * .045, z=BACK)
    for i, n in enumerate(FINGERS): b, m, t = (np.asarray(q, float) for q in mb.finger(i)); r = b + unit(m - b) * .007; pair(n + '_01', 'paw_hand.L', r, m, z=BACK); pair(n + '_02', n + '_01.L', m, t, z=BACK)
    b, m, t = (np.asarray(q, float) for q in mb.thumb()); r = b + unit(m - b) * .008; tz = np.cross(np.cross(unit(m - b), -BACK * .75 - np.asarray(mb.SIDE, float) * .65), unit(m - b)); pair('thumb_01', 'paw_hand.L', r, m, z=-tz); pair('thumb_02', 'thumb_01.L', m, t, z=-tz)
    dT, dN = unit(KN - HIP), unit(AN - KN); pair('thigh', 'hips', HIP, KN, x=X); pair('shin', 'thigh.L', KN, AN, x=-unit(np.cross(dT, dN))); toe = V(AN[0] + .003, -.032, .016); pair('paw_foot', 'shin.L', AN, toe, x=X); pair('toe', 'paw_foot.L', toe, toe + V(0, -.040, 0), x=X)
    # head: eyes turn about their centres, ears from the root; mouth bones as on v12 (their local axes are the head's)
    pair('eye', 'head', ec, ec + ef * .072, z=V(0, 0, 1)); add('Mouth_Jaw', 'head', jaw, up(jaw, .03), X); L = lips
    for n, p, a in (('Mouth_LowerLip', 'Mouth_Jaw', L['low']), ('Mouth_UpperLip', 'head', L['up']), ('Mouth_Corner_L', 'head', L['corner']), ('Mouth_Corner_R', 'head', L['corner'] * MIR)): add(n, p, a, up(a, .02), X)
    pair('ear', 'head', L['ear0'], L['ear1'], x=X)
    return J
LIMITS = dict(upper_arm='at most 30 degrees above horizontal (measured against the chest) and not further forward than the cheek; raise the shoulder bone by about 1 degree per degree of lift, up to 34',
    head_tilt='at most 5 degrees toward a raised arm, 18 away from it', head_and_neck='turn 60, nod forward 34, back 36 (neck takes about a third)', elbow='bend up to 125', knee='bend up to 130', fingers='curl 72 per joint, thumb 15', eye='turn 12', ear='15 any way', mouth_bones='see report: mouth_bones')
# ---------------------------------------------------------------- poses
class Pose(mr.Pose):
    """as in Milestone 2 (turns about the resting world axes, or aims for whole limbs), plus turns about a bone's own axes and a hip shift"""
    def __init__(s, **k): super().__init__(**k); s.loc = {}; s.shift = np.zeros(3)
    def own(s, b, axis, deg): s.loc.setdefault(b, []).append((axis, deg)); return s
def solve(J, p):
    G, O = {}, {}; tw = {}
    for b, j in J.items():
        par = j['parent']; Rp, Tp = (np.eye(3), np.zeros(3)) if par is None else (G[par], O[par]); L = p.rot.get(b, np.eye(3))
        for ax, dg in p.loc.get(b, ()): m = rot(np.eye(3)[ax], dg); L = L @ j['M'] @ m @ j['M'].T
        n, _, sd = b.partition('.'); g = 1 if sd == 'L' else -1; m = V(g, 1, 1); Rg = Rp @ L; a = p.aim.get('arm.' + sd) if n in ('upper_arm', 'forearm', 'forearm_twist', 'paw_hand') else p.aim.get('leg.' + sd) if n in ('thigh', 'shin', 'paw_foot') else None
        if a is not None and n in ('upper_arm', 'forearm', 'forearm_twist', 'paw_hand'):
            D1, D2, HD, BK = mb.D1 * m, mb.D2 * m, mb.HD * m, mb.BACK * m; h0 = unit(np.cross(mb.D1, mb.D2)) * V(1, g, g); d1, d2, hd, bk, hg = a; h1 = np.cross(d1, d2) if hg is None else hg
            if n == 'upper_arm': Rg = frame(d1, h1) @ frame(D1, h0).T
            elif n == 'forearm': Rg = frame(d2, h1) @ frame(D2, h0).T
            elif n == 'forearm_twist':
                Rg = Rp
                if bk is not None: u = unit(np.asarray(d2, float)); q = lambda v: unit(v - u * float(v @ u)); c0, c1 = q(Rp @ BK), q(np.asarray(bk, float)); ang = math.degrees(math.atan2(float(np.cross(c0, c1) @ u), float(c0 @ c1))); tw[sd] = ang; Rg = rot(u, ang * .5) @ Rp
            elif hd is not None: Rg = frame(hd, bk if bk is not None else Rp @ BK) @ frame(HD, BK).T
        elif a is not None:
            d1, d2, ft = a; T0, N0 = unit(mb.KNEE - mb.HIP) * m, unit(mb.ANK - mb.KNEE) * m; h0 = np.cross(T0, N0); h1 = np.cross(d1, d2)
            if n == 'thigh': Rg = frame(d1, h1) @ frame(T0, h0).T
            elif n == 'shin': Rg = frame(d2, h1) @ frame(N0, h0).T
            elif ft is not None: Rg = frame(ft, (0, 0, 1) if abs(unit(ft)[2]) < .8 else (0, -1, 0)) @ frame((0, -1, 0), (0, 0, 1)).T
        G[b] = Rg; O[b] = Tp + Rp @ (j['head'] - (J[par]['head'] if par else 0)) + (Rp @ p.shift if b == 'hips' else 0) if par else j['head'].copy()
    p.twist = tw; return G, O
def skin(X, J, W, G, O):
    out = np.zeros((len(X), 3)); X = np.asarray(X, float)
    for i, b in enumerate(J):
        k = W[:, i] > 0
        if k.any(): out[k] += W[k, i:i + 1] * ((X[k] - J[b]['head']) @ G[b].T + O[b])
    return out
# the app's own procedural walk and climb (constants and formulas copied from filamentRenderer.kt, applyProceduralMotion and applyClimbingSpineLayer, full blend)
def app_pose(mode, phase, unit_scale):
    """phase in radians; unit_scale = height of this model / height of v12, because the app shifts the hips by fixed v12 units"""
    p = Pose(ground=mode == 'walk'); s, c = math.sin(phase), math.sin(phase + math.pi / 2); w, k = (1, 0) if mode == 'walk' else (0, 1); mx = max; r = lambda b, x=0, y=0, z=0: [p.own(b, i, d) for i, d in enumerate((x, y, z)) if d]
    if k: r('spine', 12, s * 8, s * 4)
    tx, ty = s * .042 * k, abs(s) * .045 * w + abs(s) * .048 * k; p.shift = V(tx, 0, ty) * unit_scale; r('hips', 3 * w + 6 * k, 0, s * 3.5 * w + s * 5.5 * k); LL, LR = mx(0, -s), mx(0, s)
    for sd, q, l in (('L', s, LL), ('R', -s, LR)): r('thigh.' + sd, q * 26 * w + (16 + l * 30) * k); r('shin.' + sd, -l * 28 * w - l * 50 * k); r('paw_foot.' + sd, (l * 14 - mx(0, q) * 14 * .4) * w + l * 22 * k)
    r('upper_arm.L', z=-s * 22 * w + (-28 - s * 36) * k); r('forearm.L', z=mx(0, -s) * 16 * w + LL * 36 * k); r('upper_arm.R', z=-s * 22 * w + (28 - s * 36) * k); r('forearm.R', z=-mx(0, s) * 16 * w - LR * 36 * k)
    r('tail_01', y=s * 12 * w + s * 10 * k); r('tail_02', y=c * 12 * .7 * w + c * 10 * .6 * k); return p
def adopt(q):      # a Milestone 2 pose in the new class
    p = Pose(ground=q.ground); p.rot, p.aim = dict(q.rot), dict(q.aim); return p
def poses(unit_scale=.535):
    P = {k: adopt(q) for k, q in mr.poses().items()}; tl = lambda p: p.tail((14, 12, 10, 8, 6)); hd = lambda yaw=0, nod=0, tilt=0, p=None: tl(p or Pose()).r('neck', (1, 0, 0), nod * .35).r('neck', (0, 0, 1), yaw * .3).r('neck', (0, 1, 0), tilt * .35).r('head', (1, 0, 0), nod * .65).r('head', (0, 0, 1), yaw * .7).r('head', (0, 1, 0), tilt * .65)
    P.update(stand=tl(Pose()), turn_left=hd(45), turn_right=hd(-45), nod_down=hd(0, 24), nod_up=hd(0, -24), tilt=hd(0, 0, 18), look_far=hd(60, -10, 8), chin_up=hd(0, -36), chin_down=hd(0, 34))
    dn = lambda f: (.56, f, -.82)     # relaxed arm with forward swing f
    def step(a, b, lean=4, k=1.):     # a, b: (thigh, shin, foot) directions of the left and right leg
        p = Pose(ground=True).r('hips', (1, 0, 0), lean).r('hips', (0, 0, 1), 5 * k).r('spine', (0, 0, 1), -5 * k).r('chest', (0, 0, 1), -7 * k).r('neck', (0, 0, 1), 4 * k).r('head', (0, 0, 1), 3 * k).r('head', (1, 0, 0), -lean); p.leg('L', *a).leg('R', *b); return p
    P['walk_contact'] = step(((.09, -.46, -.88), (.02, -.14, -.99), (.05, -.97, .22)), ((.07, .34, -.94), (.02, .74, -.67), (.05, -.72, -.69), 24)).arm('L', dn(.42), (.46, .16, -.87)).arm('R', dn(-.42), (.34, -.74, -.58)).tail((12, 10, 8, 6, 4), (6, 8, 8, 6, 4))
    P['walk_passing'] = step(((.08, -.02, -1), (.02, .16, -.98), (.05, -1, 0)), ((.08, -.50, -.86), (.02, .66, -.75), (.05, -.80, -.60)), 4, 0).arm('L', dn(.02), (.42, -.24, -.87)).arm('R', dn(-.06), (.40, -.34, -.85)).tail((12, 10, 8, 6, 4))
    P['run'] = step(((.08, -.86, -.50), (.02, .30, -.95), (.05, -.98, .10)), ((.08, .60, -.80), (.02, .92, .38), (.05, -.10, -1), 20), 14, 2.).arm('L', (.52, .66, -.54), (.34, -.44, -.83)).arm('R', (.50, -.52, -.69), (.12, -.62, .77)).tail((20, 8, 4, 2, 0))
    P['kick'] = Pose().leg('L', (.12, -.99, .10), (.04, -.98, -.18), (.05, -.60, .80)).leg('R', (.06, .12, -.99), (.02, .26, -.96), (.05, -1, 0)).arm('L', (.86, .30, -.40), (.80, -.10, -.60)).arm('R', (.80, -.40, -.45), (.50, -.80, -.30)).tail((4, 8, 10, 8, 6))
    up = dict(d1=(.84, .06, .54), d2=(.10, -.16, .98), hd=(0, -.10, 1), back=(.12, 1, .05), lift=34, curl=44)
    P['hang_one_arm'] = Pose().r('hips', (0, 1, 0), -6).r('spine', (0, 1, 0), -6).r('chest', (0, 1, 0), -8).r('head', (0, 1, 0), 10).arm('L', **up).arm('R', (.66, -.06, -.75), (.40, -.30, -.87)).leg('L', (.14, -.30, -.94), (.02, .40, -.92), (.05, -.50, -.86)).leg('R', (.16, .06, -.98), (.02, .34, -.94), (.05, -.40, -.92)).tail((-20, 0, 8, 10, 8), (6, 8, 8, 6, 4))
    P['climb_high_reach'] = Pose().r('hips', (0, 1, 0), -7).r('spine', (0, 1, 0), -5).r('chest', (0, 1, 0), -6).r('head', (1, 0, 0), -20).arm('L', (.85, .04, .52), (.02, -.30, .95), (0, -.22, 1), (.1, 1, 0), lift=34, curl=40).arm('R', (.84, -.46, -.30), (.16, -.62, .77), (0, -.20, 1), (.1, 1, 0), lift=4, curl=40).leg('R', (.50, -.86, .16), (.05, .20, -.98), (.1, -.84, -.45), 10).leg('L', (.18, -.18, -.97), (0, .20, -.98), (.05, -.62, -.78), 14).tail((-18, 0, 12, 16, 14), (-6, -8, -8, -6, -4))
    P['fall_flail'] = Pose().r('hips', (1, 0, 0), -10).r('spine', (1, 0, 0), -10).r('chest', (1, 0, 0), -8).r('neck', (1, 0, 0), 8).r('head', (1, 0, 0), 16).arm('L', (.86, .06, .48), (.42, -.24, .88), lift=30).arm('R', (.94, .20, .28), (.62, -.30, .72), lift=18).leg('L', (.44, -.86, -.26), (.10, -.20, -.97), (.1, -.7, -.7)).leg('R', (.36, .34, -.87), (.05, .95, -.30), (.05, -.1, -1)).tail((34, 24, 14, 6, 0), (10, 10, 8, 4, 2))
    k = Pose().r('hips', (1, 0, 0), 24).r('spine', (1, 0, 0), 20).r('chest', (1, 0, 0), 16).r('neck', (1, 0, 0), 10).r('head', (1, 0, 0), 14)
    for s in 'LR': k.leg(s, (.30, -.95, .12), (-.02, .62, -.78), (.10, -.95, -.30)).arm(s, (.50, -.62, -.60), (-.20, -.70, -.69), (-.10, -.75, -.65), curl=20)
    P['curl_up'] = k.tail((16, 24, 28, 26, 22), (18, 24, 28, 28, 26)); b = Pose().r('hips', (1, 0, 0), -4).r('spine', (1, 0, 0), -14).r('chest', (1, 0, 0), -14).r('neck', (1, 0, 0), -10).r('head', (1, 0, 0), -16)
    for s in 'LR': b.arm(s, (.88, .42, .20), (.70, .10, .70), lift=16)
    P['stretch_back'] = tl(b); P['twist'] = tl(Pose().r('hips', (0, 0, 1), -14).r('spine', (0, 0, 1), 20).r('chest', (0, 0, 1), 20).r('neck', (0, 0, 1), 12).r('head', (0, 0, 1), 26).arm('L', (.64, -.40, -.66), (.20, -.86, -.47)).arm('R', (.66, .34, -.67), (.44, -.16, -.88)))
    P['side_bend'] = tl(Pose().r('spine', (0, 1, 0), 16).r('chest', (0, 1, 0), 14).r('neck', (0, 1, 0), 8).r('head', (0, 1, 0), 12).arm('L', (.66, .02, -.75), (.40, -.16, -.90)).arm('R', (.82, .06, .57), (.24, -.12, .96), lift=26)); q = Pose(ground=True).r('hips', (1, 0, 0), -10).r('spine', (1, 0, 0), 8).r('chest', (1, 0, 0), 6)
    for s in 'LR': q.leg(s, (.34, -.94, -.02), (.02, -.72, -.69), (.12, -.86, .50)).arm(s, (.52, -.16, -.84), (.16, -.46, -.87))
    P['sit'] = q.tail((4, 14, 10, 6, 2), (14, 18, 18, 14, 10)); h = Pose()
    for s in 'LR': h.arm(s, (.60, -.60, -.53), (-.10, -.18, .98), (-.10, .10, .99), curl=8, lift=6)
    P['hands_to_cheeks'] = tl(h); P['wave'] = tl(Pose().arm('L', (.86, -.10, .50), (.34, -.24, .91), (.20, -.10, .97), (0, 1, .1), lift=24).r('head', (0, 1, 0), 8)); P['grip_full'] = Pose().fing('L', 72, 12).fing('R', 72, 12)
    for m in ('walk', 'climb'):
        for i in range(8): P[f'app_{m}_{i}'] = app_pose(m, 2 * math.pi * i / 8, unit_scale)
    return P
