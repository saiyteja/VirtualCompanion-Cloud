"""Blue monkey, stage B2: writes the GLB for the app.   b2_glb.py OUT.glb [COLOURS.json]
One skinned mesh (soft fur, glossy eyes, see-through shadow), no textures: every colour sits in the vertices. Skeleton and clips come from b1_monkey and b2_clips.
COLOURS.json holds one gain per colour channel and family, so that the app's strong lights show the approved colours."""
import sys, os, json, math, struct
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import numpy as np, b1_monkey as M, b1_moves as V, b2_clips as K
from b1_monkey import A, unit, lin
from scipy.spatial.transform import Rotation
SC = 1.73; CENTRE, HALF = A(0, .975, 0), 1.08           # one monkey height in the app's units; the box that the app's camera looks at (as in M6)
C = np.array([[1, 0, 0], [0, 0, 1], [0, -1, 0]], float)  # Blender axes > glTF axes
MIDDLE = A(0, 0, .56); FXN = list(K.FX); ALL = ['root'] + [n for n in M.NAMES if n != 'root'] + FXN

def effects():
    """stars, dust, fall lines and the shadow: small meshes around their own bone"""
    v, n, c, f, mat, bone = [], [], [], [], [], []; k = 0
    def add(P, N, col, F, m, b):
        nonlocal k; P = np.asarray(P, float); F = np.asarray(F, int); N = unit(np.broadcast_to(N, P.shape)); t = P[F]; flip = (np.cross(t[:, 1] - t[:, 0], t[:, 2] - t[:, 0]) * N[F].sum(1)).sum(1) < 0; F = np.where(flip[:, None], F[:, ::-1], F); col = np.broadcast_to(col, (len(P), len(np.atleast_2d(col)[0])))
        v.append(P); n.append(N); c.append(col if col.shape[1] == 4 else np.c_[col, np.ones(len(P))]); f.append(F + k); mat.append(np.full(len(F), m)); bone.append(np.full(len(P), ALL.index(b))); k += len(P)
    for i in range(K.STARS):
        a = np.arange(10) * math.pi / 5 + math.pi / 2; r = np.where(np.arange(10) % 2 == 0, .056, .027); rim = np.stack([r * np.cos(a), 0 * a, r * np.sin(a)], 1)
        for s in (-1, 1): P = np.vstack([[0, s * .020, 0], rim]); add(P, unit(P * .4 + A(0, s, 0)), lin('ffd23c'), [(0, 1 + j, 1 + (j + 1) % 10) for j in range(10)], 0, f'star_{i}')
    for i in range(K.DUST): p, q, t = M.egg(A(0, 0, 0), A(.1, .1, .088), 12, 18); add(p, q, np.c_[np.tile(lin('fffaf0'), (len(p), 1)), .62 * np.clip(-q[:, 1], 0, 1) ** 1.4], t, 2, f'dust_{i}')      # soft edge toward the viewer
    for i in range(K.LINES): L = .17 + .05 * (i % 2); p, q, t = M.tube(np.stack([0 * np.zeros(4), np.zeros(4), np.array([-1, -.4, .4, 1]) * L], 1), np.array([.0005, .006, .006, .0005]), 6); add(p, q, lin('ffffff'), t, 0, f'line_{i}')
    r = np.linspace(0, 1, 7); m = 28; a = np.arange(m) * 2 * math.pi / m; P = np.vstack([[0, 0, 0]] + [np.stack([.30 * x * np.cos(a), -.085 * x * -np.sin(a), .062 * x * np.sin(a)], 1) for x in r[1:]]); al = np.r_[1, np.repeat(np.cos(r[1:] * math.pi / 2) ** 1.5, m)] * .34
    add(P, A(0, -.6, .8), np.c_[np.tile(lin('0c2030') * .4, (len(P), 1)), al], [(0, 1 + j, 1 + (j + 1) % m) for j in range(m)] + (M.lattice(6, m) + 1).tolist(), 2, 'shadow'); return [np.concatenate(x) for x in (v, n, c, f, mat, bone)]

FAM = dict(blue=[lin(h) for h in ('2f72c6', '559fec', 'aedbff')], paw=[lin('b4dcf7'), lin('8fc3ee'), lin('d6edfc')], white=[lin('f3f1f2'), lin('fff3e6'), lin('ffffff')], pink=[lin('ff98a6')], yellow=[lin('ffd23c')], dark=[lin('23326e'), lin('090b18')], red=[lin('8e1f33'), lin('ff8a93')], iris=[lin('2f7df0')])
def recolour(c, gains):
    """each vertex colour gets the gain of the family it is closest to in hue"""
    if not gains: return c
    P = [p for k in FAM for p in FAM[k]]; G = np.log(np.array([gains.get(k, [1, 1, 1]) for k in FAM for _ in FAM[k]])); h = lambda x: x / (x.sum(-1, keepdims=True) + 1e-6); d = ((h(c)[:, None] - h(np.array(P))[None]) ** 2).sum(-1) + .02 * (np.log(c.sum(-1) + .02)[:, None] - np.log(np.array(P).sum(-1) + .02)[None]) ** 2; w = np.exp(-(d - d.min(1, keepdims=True)) / (2 * .03 ** 2)); return np.clip(c * np.exp(w / w.sum(1, keepdims=True) @ G), 0, 1)

def main(dst, colours=None):
    gains = json.load(open(colours)) if colours else None; D = M.build(); remap = np.array([ALL.index(n) for n in M.NAMES]); ev, en, ec, ef, em, eb = effects(); ev = ev + MIDDLE
    # the tail is stored curled up, not straight: otherwise it would stretch the box that the app's camera looks at
    bind = {b: (np.eye(3), M.BONES[b][1]) for b in M.NAMES}; Q, pt = np.eye(3), M.TAILR
    for i in range(M.TAILN): Q = Q @ V.Rx(math.radians(K.CURL['stand'][i])); bind[f'tail_{i}'] = (Q, pt); pt = pt + Q @ M.TAILD * M.TAILL
    BR, BH = np.array([bind[b][0] for b in M.NAMES]), np.array([bind[b][1] for b in M.NAMES]); pv_ = sum(D['W'][:, i:i + 1] * (np.einsum('nij,nj->ni', BR[D['J'][:, i]], D['v'] - V.REST[D['J'][:, i]]) + BH[D['J'][:, i]]) for i in range(2)); nv_ = unit(sum(D['W'][:, i:i + 1] * np.einsum('nij,nj->ni', BR[D['J'][:, i]], D['n']) for i in range(2)))
    v = np.vstack([pv_, ev]) @ C.T * SC; n = np.vstack([nv_, en]) @ C.T; assert (np.abs(v - CENTRE) < HALF).all(), 'outside the camera box'; col = np.vstack([np.c_[recolour(D['c'], gains), np.ones(len(D['v']))], np.c_[recolour(ec[:, :3], gains), ec[:, 3]]]); f = np.vstack([D['f'], ef + len(D['v'])]); mat = np.r_[D['mat'], em]
    J = np.vstack([remap[D['J']], np.c_[eb, 0 * eb, 0 * eb, 0 * eb]]); W = np.vstack([D['W'], np.c_[np.ones(len(eb)), np.zeros((len(eb), 3))]]); J = np.where(W > 1e-6, J, 0); assert J.max() < 255
    q = np.floor(W / W.sum(1, keepdims=True) * 65535); q[np.arange(len(q)), W.argmax(1)] += 65535 - q.sum(1)
    blob, views, accs = bytearray(), [], []; TY = {np.dtype('u1'): 5121, np.dtype('<u2'): 5123, np.dtype('<f4'): 5126}
    def put(x, ty, target=None, bounds=False, norm=False):
        x = np.ascontiguousarray(x); k = dict(SCALAR=1, VEC3=3, VEC4=4, MAT4=16)[ty]; blob.extend(b'\0' * (-len(blob) % 4)); views.append(dict(buffer=0, byteOffset=len(blob), byteLength=x.nbytes, **({'target': target} if target else {}))); blob.extend(x.tobytes()); a = dict(bufferView=len(views) - 1, componentType=TY[x.dtype], count=x.size // k, type=ty); y = x.reshape(-1, k)
        if bounds: a.update(min=[float(u) for u in y.min(0)], max=[float(u) for u in y.max(0)])
        if norm: a['normalized'] = True
        accs.append(a); return len(accs) - 1
    at = lambda s: dict(POSITION=put(v[s].astype('<f4'), 'VEC3', 34962, True), NORMAL=put(unit(n[s]).astype('<f4'), 'VEC3', 34962), COLOR_0=put((np.clip(col[s], 0, 1) * 65535 + .5).astype('<u2'), 'VEC4', 34962, norm=True), JOINTS_0=put(J[s].astype('u1'), 'VEC4', 34962), WEIGHTS_0=put(q[s].astype('<u2'), 'VEC4', 34962, norm=True))
    J = np.where(q > 0, J, 0); prims = []
    for m in range(3): used, new = np.unique(f[mat == m], return_inverse=True); assert len(used) < 65535; prims.append(dict(attributes=at(used), indices=put(new.reshape(-1).astype('<u2'), 'SCALAR', 34963), material=m))
    # ---- skeleton: every bone rests upright at its own place
    rest = {**{b: M.BONES[b][1] for b in M.NAMES}, **{b: MIDDLE for b in FXN}}; par = {**{b: M.BONES[b][0] for b in M.NAMES}, **{b: None for b in FXN}}; at_ = {b: C @ rest[b] * SC for b in ALL}
    N = [dict(name=b) for b in ALL]; [x.update(translation=[float(u) for u in at_[b] - (at_[par[b]] if par[b] else 0)]) for x, b in zip(N, ALL)]
    for i, b in enumerate(ALL): kids = [ALL.index(c) for c in ALL if par[c] == b]; kids and N[i].update(children=kids)
    ibm = np.tile(np.eye(4), (len(ALL), 1, 1))
    for i, b in enumerate(ALL): r_, h_ = bind.get(b, (np.eye(3), rest[b])); r_ = C @ r_ @ C.T; ibm[i, :3, :3] = r_.T; ibm[i, :3, 3] = -r_.T @ (C @ h_ * SC)
    lo, hi = (CENTRE - HALF).astype('<f4'), (CENTRE + HALF).astype('<f4'); frm = dict(attributes=dict(POSITION=put(np.stack([lo, lo, lo, hi, hi, hi]), 'VEC3', 34962, True), NORMAL=put(np.tile(np.array([0, 1, 0], '<f4'), (6, 1)), 'VEC3', 34962)), indices=put(np.arange(6, dtype='<u2'), 'SCALAR', 34963), material=1)
    g = dict(asset=dict(version='2.0', generator='b2_glb.py'), scene=0, scenes=[dict(nodes=[len(ALL)])], meshes=[dict(name='Character', primitives=prims), dict(name='Framing', primitives=[frm])], skins=[dict(joints=list(range(len(ALL))), inverseBindMatrices=put(ibm.transpose(0, 2, 1).astype('<f4'), 'MAT4'))])
    N.append(dict(name='BlueMonkey', children=[i for i, b in enumerate(ALL) if par[b] is None] + [len(ALL) + 1, len(ALL) + 2])); N += [dict(name='Character', mesh=0, skin=0), dict(name='Framing', mesh=1)]; g['nodes'] = N
    pb = lambda r, **k: dict(pbrMetallicRoughness=dict(baseColorFactor=[1, 1, 1, 1], metallicFactor=0., roughnessFactor=r), **k); g['materials'] = [pb(.9, name='Soft'), pb(.2, name='Gloss'), pb(1., name='Shadow', alphaMode='BLEND')]
    # ---- clips: turn world poses into each bone's own turn, place and size
    clips = K.make(); raw = {}
    for name, c in clips.items():
        P = {b: ([], [], []) for b in ALL}
        for fr in c['frames']:
            R = {b: C @ fr['R'][M.IX[b]] @ C.T for b in M.NAMES}; H = {b: C @ fr['H'][M.IX[b]] * SC for b in M.NAMES}; sx, sz = fr['p']['sq']; pv = C @ fr['piv'] * SC; S = A(sx, sz, sx)
            for b in ALL:
                if b == 'root': r, t, s = np.eye(3), pv - S * pv, S
                elif b in K.FX: x, r, k = fr['fx'].get(b, (rest[b], np.eye(3), 0.)); r, t, s = C @ r @ C.T, C @ np.asarray(x) * SC, np.full(3, max(float(k), 1e-4))
                else: p = par[b]; s = fr['S'][M.IX[b]][[0, 2, 1]]; r, t = (R[b], H[b]) if p == 'root' else (R[p].T @ R[b], R[p].T @ (H[b] - H[p]))
                P[b][0].append(r); P[b][1].append(t); P[b][2].append(s)
        raw[name] = {b: (Rotation.from_matrix(np.array(x[0])).as_quat(), np.array(x[1]), np.array(x[2])) for b, x in P.items()}
    body = [k for k, c in clips.items() if not c.get('face')]; still = lambda b, i, ref: all(np.abs(raw[k][b][i] - ref).max() < 1e-5 for k in body); use = {b: [i for i in range(3) if not (still(b, i, (A(0, 0, 0, 1), np.array(N[ALL.index(b)]['translation']), A(1, 1, 1))[i]) or (i == 0 and all(np.abs(np.abs(raw[k][b][0] @ A(0, 0, 0, 1)) - 1).max() < 1e-9 for k in body)))] for b in ALL}
    g['animations'] = []; info = {}
    for name, c in clips.items():
        ts = np.array(c['times'], '<f4'); a = dict(name=name, samplers=[], channels=[]); T = put(ts, 'SCALAR', bounds=True); T2 = put(ts[[0, -1]], 'SCALAR', bounds=True)
        for b in (K.FACE_BONES if c.get('face') else ALL):
            for i in use[b]:
                y = raw[name][b][i].copy()
                if i == 0:
                    for j in range(1, len(y)): y[j] *= 1 if y[j] @ y[j - 1] >= 0 else -1
                flat = np.abs(y - y[0]).max() < 2e-5; a['samplers'].append(dict(input=T2 if flat else T, output=put((y[[0, -1]] if flat else y).astype('<f4'), 'VEC4' if i == 0 else 'VEC3'), interpolation='LINEAR')); a['channels'].append(dict(sampler=len(a['samplers']) - 1, target=dict(node=ALL.index(b), path=('rotation', 'translation', 'scale')[i])))
        g['animations'].append(a); info[name] = round(float(ts[-1]), 3)
    # rest stance = first moment of Idle, so that the monkey never shows as a stiff figure
    for i, b in enumerate(ALL): r, t, s = (x[0] for x in raw['Idle'][b]); N[i].update(rotation=[float(u) for u in r], translation=[float(u) for u in t], scale=[float(u) for u in s])
    g.update(accessors=accs, bufferViews=views, buffers=[dict(byteLength=len(blob))]); blob.extend(b'\0' * (-len(blob) % 4)); js = json.dumps(g, separators=(',', ':')).encode(); js += b' ' * (-len(js) % 4); size = 28 + len(js) + len(blob)
    open(dst, 'wb').write(struct.pack('<4sII', b'glTF', 2, size) + struct.pack('<I4s', len(js), b'JSON') + js + struct.pack('<I4s', len(blob), b'BIN\0') + blob); print(json.dumps(dict(bytes=size, vertices=len(v), triangles=len(f), bones=len(ALL), clips=info)))
if __name__ == '__main__': main(*sys.argv[1:])
