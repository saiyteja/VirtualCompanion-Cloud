"""Checks the Milestone 7 clips.   m7_check.py CLIP OUT.json   (one clip per call, so they can run side by side)
Folded skin, stretch, head or arms through the body: same method as Milestones 4 and 5, on every second moment of the clip.  Contacts: how far a holding hand or a standing foot slips against the wall or floor."""
import sys, os, json, math
import numpy as np
H = os.path.dirname(os.path.abspath(__file__)); sys.path.insert(0, H); ROOT = os.path.dirname(H)
import bpy
import m7_motion as mo, m4_rig as rg, m5_make as mk, m5_tufts as tf, m3_face as mf, m2_rig as mr, m4_check as ck
name = sys.argv[1]; T, fn = mo.CLIPS[name]; bpy.ops.wm.open_mainfile(filepath=f'{ROOT}/milestones/M5_fur_v1/M5_fur_v1.blend'); J = mk.bones(); o = bpy.data.objects['Character']; W = mk.weights(o); X = mk.co(o.data.vertices); B = mo.Body(J, X, W); Hh = float(X[:, 2].max())
Fc = mf.Face(); P = mf.parts(Fc); K = {k.name: mk.co(k.data) for k in o.data.shape_keys.key_blocks[1:]}; C = ck.Check(Fc, P, K, J, W, mr.weights(dict(v=Fc.v, f=Fc.f, tag=Fc.tag, E=Fc.E, deg=Fc.deg, mirror=Fc.mirror, B=Fc.B)))
n = 48 if T > 2 else 24; po = {}; worst = {}; folds = []; limits = {}; st_ = {}
rest = C.one(*C.new(rg.Pose()), W, list(J), J['head']['head'])
for i in range(n):
    p, feet, hands, w = fn(T * i / n); st = {}; mo.solve(B, p, feet, hands, st); po[f'{name} {i}/{n}'] = p; G, O = rg.solve(J, p); r = C.one(rg.skin(X, J, W, G, O), G, O, W, list(J), J['head']['head']); folds.append((r['folded_faces'], r['folded_where'])); [st_.setdefault(k, []).append(v) for k, v in st.items()]
    for k in ('max_stretch', 'head_through_arm', 'cheek_tufts_through_arm', 'head_or_tufts_through_chest'): worst[k] = max(worst.get(k, 0), r[k])
    for k, v in r['body_parts_pressed_together'].items(): worst.setdefault('pressed', {}); worst['pressed'][k] = max(worst['pressed'].get(k, 0), v)
o2 = bpy.data.objects['Fur_Tufts']; TV = mk.co(o2.data.vertices); g = [x.name for x in o2.vertex_groups]; W0 = mk.weights(o2); TW = np.zeros((len(TV), len(J))); [TW.__setitem__((slice(None), list(J).index(k)), W0[:, i]) for i, k in enumerate(g)]; ks = o2.data.shape_keys.key_blocks
h = tf.hits(dict(V=TV, W=TW, D={k.name: mk.co(k.data) - TV for k in ks[1:]}), dict(X=X, Q=np.array([q.vertices[:] for q in o.data.polygons]), W=W, K={k: v - X for k, v in K.items()}), J, po, None); deep = max([d for v in h.values() for d in v.values()] or [0])
# contacts, at 60 pictures per second between the stored keys
def pose(t): p, feet, hands, w = fn(t % T); G, O = mo.solve(B, p, feet, hands); return G, O
m = round(T * 60); fr = [pose(T * i / m) for i in range(m + 1)]; slip = {}; ax, v = dict(Walk=(1, mo.APP_SPEED / math.sin(math.radians(mo.WALK_YAW))), Climb_Up=(2, -mo.APP_SPEED), Climb_Down=(2, mo.APP_SPEED), Gentle_Idle=(1, 0.))[name]; wall = min(float(B.skin('hand' + s, *f)[:, 1].min()) for s in 'LR' for f in fr) if 'Climb' in name else 0
for sd in 'LR':
    for part in (('foot', 'hand') if 'Climb' in name else ('foot',)):
        Y = np.stack([B.skin(part + sd, *f) for f in fr]); c = Y[..., 1] - wall if 'Climb' in name else Y[..., 2]; on = (c[:-1] < .0015) & (c[1:] < .0015); d = Y[1:] - Y[:-1]; d[..., ax] -= v * T / m; e = np.linalg.norm(np.delete(d, 1 if 'Climb' in name else 2, 2), axis=2); q = [float(np.median(e[i][on[i]])) for i in range(m) if on[i].any()]; slip[part + '.' + sd] = dict(holding_percent_of_time=round(100 * len(q) / m), slip_percent_of_travel=round(100 * sum(q) / max(abs(v) * T * len(q) / m, .02), 1), deepest_through=round(100 * max(0, -float(c.min())), 3))
joint = np.stack([np.stack([f[1][b] for b in J]) for f in fr]); a = joint[1:] - joint[:-1]; acc = np.linalg.norm(np.diff(np.vstack([a, a[:1]]), axis=0), axis=2).max(1)
out = dict(moments_checked=n, folded_faces_rest=rest['folded_faces'], folded_faces_worst=max(f[0] for f in folds), folded_faces_average=round(float(np.mean([f[0] for f in folds])), 1), folded_where=max(folds, key=lambda f: f[0])[1], **worst, fur_tufts_touching_skin=len(h), deepest_tuft_percent=round(100 * deep / Hh, 2), contacts=slip, limb_reach={k: round(max(v), 3) for k, v in st_.items()}, loop_closes=float(np.abs(joint[0] - joint[-1]).max()) < 1e-6, jerk_at_loop_vs_worst_elsewhere=[round(float(acc[-1]) * 1000, 2), round(float(acc[:-1].max()) * 1000, 2)])
json.dump(out, open(sys.argv[2], 'w'), indent=1); print(name, json.dumps(out))
