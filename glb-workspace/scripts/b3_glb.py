"""Blue monkey, stage B3: writes the GLB for the app, and one small GLB per food for the pictures in the food bubble.
  b3_glb.py OUT.glb COLOURS.json [FOOD_DIR]
New against b2_glb: half the triangles, food pieces, arms that stretch, 60 steps a second with every step left out that a straight line between its neighbours already gives."""
import sys, os, json, math, struct
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import numpy as np, b1_monkey as M, b1_moves as V, b2_clips as K, b3_clips as N3, b3_model as L
import b2_glb as G
from b1_monkey import A, unit, lin
from scipy.spatial.transform import Rotation
C, SC, CENTRE, HALF, MIDDLE = G.C, G.SC, G.CENTRE, G.HALF, G.MIDDLE
MONKEY = [n for n in M.NAMES if n != 'root']; FXN = list(K.FX); FOODS = ['banana', 'apple', 'melon', 'cookie']; PIECE = [f'{f}_{k}' for f in FOODS for k in range(3)]
ALL = ['root'] + MONKEY + FXN + PIECE; G.ALL = ALL          # the app hides the foods that were not chosen by shrinking their three pieces
PAR = {**{b: M.BONES[b][0] for b in M.NAMES}, **{b: None for b in FXN}, **{p: f'bite_{p[-1]}' for p in PIECE}}

class Blob:
    TY = {np.dtype('u1'): 5121, np.dtype('<u2'): 5123, np.dtype('<i2'): 5122, np.dtype('<f4'): 5126}
    def __init__(s): s.b, s.views, s.accs, s.seen = bytearray(), [], [], {}
    def put(s, x, ty, target=None, bounds=False, norm=False):
        x = np.ascontiguousarray(x); raw = x.tobytes(); h = (raw, ty, norm, str(x.dtype), target)
        if h in s.seen: return s.seen[h]
        k = dict(SCALAR=1, VEC3=3, VEC4=4, MAT4=16)[ty]; s.b.extend(b'\0' * (-len(s.b) % 4)); s.views.append(dict(buffer=0, byteOffset=len(s.b), byteLength=x.nbytes, **({'target': target} if target else {}))); s.b.extend(raw); a = dict(bufferView=len(s.views) - 1, componentType=s.TY[x.dtype], count=x.size // k, type=ty); y = x.reshape(-1, k)
        if bounds: a.update(min=[float(u) for u in y.min(0)], max=[float(u) for u in y.max(0)])
        if norm: a['normalized'] = True
        s.accs.append(a); s.seen[h] = len(s.accs) - 1; return s.seen[h]
def write(dst, g, B):
    g.update(accessors=B.accs, bufferViews=B.views, buffers=[dict(byteLength=len(B.b))]); B.b.extend(b'\0' * (-len(B.b) % 4)); js = json.dumps(g, separators=(',', ':')).encode(); js += b' ' * (-len(js) % 4); size = 28 + len(js) + len(B.b)
    open(dst, 'wb').write(struct.pack('<4sII', b'glTF', 2, size) + struct.pack('<I4s', len(js), b'JSON') + js + struct.pack('<I4s', len(B.b), b'BIN\0') + B.b); return size
pbr = lambda r, **k: dict(pbrMetallicRoughness=dict(baseColorFactor=[1, 1, 1, 1], metallicFactor=0., roughnessFactor=r), **k)
MATS = [pbr(.9, name='Soft'), pbr(.2, name='Gloss'), pbr(1., name='Shadow', alphaMode='BLEND'), pbr(.42, name='Food')]
SEEN = dict(banana=[.95, .84, .55], apple=[1, .80, .80], melon=[1, .82, .80], cookie=[.80, .74, .68])      # food colours toned for the app's strong light
def food_mesh():
    """all pieces around their own middle -> v, n, c, f, piece name per vertex"""
    out = []
    for name, ps in L.foods().items():
        for k, (v, n, c, f, g) in enumerate(ps): t = v[f]; flip = (np.cross(t[:, 1] - t[:, 0], t[:, 2] - t[:, 0]) * n[f].sum(1)).sum(1) < 0; f = np.where(flip[:, None], f[:, ::-1], f); ok = np.linalg.norm(np.cross(t[:, 1] - t[:, 0], t[:, 2] - t[:, 0]), axis=1) > 1e-10; out.append((f'{name}_{k}', v, n, np.clip(c * SEEN[name], 0, 1), f[ok]))
    return out
def thin(t, y, tol, turn=False):
    """steps that can be left out: everywhere the straight line between two kept steps stays within tol"""
    n = len(t); keep = np.zeros(n, bool); keep[[0, -1]] = True; todo = [(0, n - 1)]
    while todo:
        a, b = todo.pop()
        if b - a < 2: continue
        k = ((t[a + 1:b] - t[a]) / (t[b] - t[a]))[:, None]; z = y[a] * (1 - k) + y[b] * k
        if turn: z = z / np.maximum(np.linalg.norm(z, axis=1, keepdims=True), 1e-6)
        e = np.abs(z - y[a + 1:b]).max(1); i = int(e.argmax())
        if e[i] > tol: keep[a + 1 + i] = True; todo += [(a, a + 1 + i), (a + 1 + i, b)]
    return keep

def main(dst, colours, food_dir=None):
    gains = json.load(open(colours)); D = L.light(.60, .60, 1.26); remap = np.array([ALL.index(n) for n in M.NAMES]); ev, en, ec, ef, em, eb = G.effects(); foods = food_mesh()
    bind = {b: (np.eye(3), M.BONES[b][1]) for b in M.NAMES}; Q, pt = np.eye(3), M.TAILR
    for i in range(M.TAILN): Q = Q @ V.Rx(math.radians(K.CURL['stand'][i])); bind[f'tail_{i}'] = (Q, pt); pt = pt + Q @ M.TAILD * M.TAILL
    BR, BH = np.array([bind[b][0] for b in M.NAMES]), np.array([bind[b][1] for b in M.NAMES]); J0, W0 = D['J'], D['W']; pv_ = sum(W0[:, i:i + 1] * (np.einsum('nij,nj->ni', BR[J0[:, i]], D['v'] - V.REST[J0[:, i]]) + BH[J0[:, i]]) for i in range(2)); nv_ = unit(sum(W0[:, i:i + 1] * np.einsum('nij,nj->ni', BR[J0[:, i]], D['n']) for i in range(2)))
    P, N, CO, F, MT, JJ, WW = [pv_], [nv_], [np.c_[G.recolour(D['c'], gains), np.ones(len(pv_))]], [D['f']], [D['mat']], [remap[J0]], [W0]; k = len(pv_)
    def add(v, n, c, f, m, bone):
        nonlocal k; P.append(v + MIDDLE); N.append(n); CO.append(c if c.shape[1] == 4 else np.c_[c, np.ones(len(v))]); F.append(f + k); MT.append(m if np.ndim(m) else np.full(len(f), m)); b = bone if np.ndim(bone) else np.full(len(v), ALL.index(bone)); JJ.append(np.c_[b, 0 * b, 0 * b, 0 * b]); WW.append(np.c_[np.ones(len(v)), np.zeros((len(v), 3))]); k += len(v)
    add(ev, en, np.c_[G.recolour(ec[:, :3], gains), ec[:, 3]], ef, em, eb)
    for name, v, n, c, f in foods: add(v, n, c, f, 3, name)
    for i in range(N3.CRUMBS): v, n, f = M.egg(A(0, 0, 0), A(.011, .009, .010), 5, 7); add(v, n, np.tile(lin('f2c879'), (len(v), 1)), f, 3, f'crumb_{i}')
    v = np.vstack(P) @ C.T * SC; n = np.vstack(N) @ C.T; col = np.vstack(CO); f = np.vstack(F); mat = np.concatenate(MT); J = np.vstack(JJ); W = np.vstack(WW); assert (np.abs(v - CENTRE) < HALF).all(), 'outside the camera box'
    q = np.floor(W / W.sum(1, keepdims=True) * 255); q[np.arange(len(q)), W.argmax(1)] += 255 - q.sum(1); J = np.where(q > 0, J, 0); assert J.max() < 255; X = Blob(); n8 = lambda x: np.c_[np.round(unit(x) * 32767), np.zeros(len(x))][:, :3]
    at = lambda s: dict(POSITION=X.put(v[s].astype('<f4'), 'VEC3', 34962, True), NORMAL=X.put(unit(n[s]).astype('<f4'), 'VEC3', 34962), COLOR_0=X.put((np.clip(col[s], 0, 1) * 65535 + .5).astype('<u2'), 'VEC4', 34962, norm=True), JOINTS_0=X.put(J[s].astype('u1'), 'VEC4', 34962), WEIGHTS_0=X.put(q[s].astype('u1'), 'VEC4', 34962, norm=True)); prims = []
    for m in range(4): used, new = np.unique(f[mat == m], return_inverse=True); assert len(used) < 65535; prims.append(dict(attributes=at(used), indices=X.put(new.reshape(-1).astype('<u2'), 'SCALAR', 34963), material=m))
    # ---- skeleton
    rest = {**{b: M.BONES[b][1] for b in M.NAMES}, **{b: MIDDLE for b in FXN + PIECE}}; at_ = {b: C @ rest[b] * SC for b in ALL}; kids = {b: [ALL.index(c) for c in ALL if PAR[c] == b] for b in ALL}
    N_ = [dict(name=b, translation=[float(u) for u in at_[b] - (at_[PAR[b]] if PAR[b] else 0)], **(dict(children=kids[b]) if kids[b] else {})) for b in ALL]; ibm = np.tile(np.eye(4), (len(ALL), 1, 1))
    for i, b in enumerate(ALL): r_, h_ = bind.get(b, (np.eye(3), rest[b])); r_ = C @ r_ @ C.T; ibm[i, :3, :3] = r_.T; ibm[i, :3, 3] = -r_.T @ (C @ h_ * SC)
    lo, hi = (CENTRE - HALF).astype('<f4'), (CENTRE + HALF).astype('<f4'); frm = dict(attributes=dict(POSITION=X.put(np.stack([lo, lo, lo, hi, hi, hi]), 'VEC3', 34962, True), NORMAL=X.put(np.tile(np.array([0, 1, 0], '<f4'), (6, 1)), 'VEC3', 34962)), indices=X.put(np.arange(6, dtype='<u2'), 'SCALAR', 34963), material=1)
    g = dict(asset=dict(version='2.0', generator='b3_glb.py'), scene=0, scenes=[dict(nodes=[len(ALL)])], materials=MATS, meshes=[dict(name='Character', primitives=prims), dict(name='Framing', primitives=[frm])], skins=[dict(joints=list(range(len(ALL))), inverseBindMatrices=X.put(ibm.transpose(0, 2, 1).astype('<f4'), 'MAT4'))])
    N_.append(dict(name='BlueMonkey', children=[i for i, b in enumerate(ALL) if PAR[b] is None] + [len(ALL) + 1, len(ALL) + 2])); N_ += [dict(name='Character', mesh=0, skin=0), dict(name='Framing', mesh=1)]; g['nodes'] = N_
    # ---- clips
    clips = N3.make(os.environ["B3_ONLY"].split(",") if os.environ.get("B3_ONLY") else None); raw = {}; MOVE = [b for b in ALL if b not in PIECE]
    for name, c in clips.items():
        Pk = {b: ([], [], []) for b in MOVE}
        for fr in c['frames']:
            R = {b: C @ fr['R'][M.IX[b]] @ C.T for b in M.NAMES}; H = {b: C @ fr['H'][M.IX[b]] * SC for b in M.NAMES}; Z = {b: fr['S'][M.IX[b]][[0, 2, 1]] for b in M.NAMES}; sx, sz = fr['p']['sq']; pv = C @ fr['piv'] * SC; S = A(sx, sz, sx)
            for b in MOVE:
                if b == 'root': r, t, s = np.eye(3), pv - S * pv, S
                elif b in K.FX: x, r, k_ = fr['fx'].get(b, (rest[b], np.eye(3), 0.)); r, t, s = C @ r @ C.T, C @ np.asarray(x) * SC, np.full(3, max(float(k_), 1e-4))
                else: p = PAR[b]; s = Z[b]; r, t = (R[b], H[b]) if p == 'root' else (R[p].T @ R[b], R[p].T @ (H[b] - H[p]) / Z[p][0]); s = s if p == 'root' else s / Z[p][0]
                Pk[b][0].append(r); Pk[b][1].append(t); Pk[b][2].append(s)
        raw[name] = {b: (Rotation.from_matrix(np.array(x[0])).as_quat(), np.array(x[1]), np.array(x[2])) for b, x in Pk.items()}
    body = [k_ for k_, c in clips.items() if not c.get('face')]; still = lambda b, i, ref: all(np.abs(raw[k_][b][i] - ref).max() < 1e-5 for k_ in body); use = {b: [i for i in range(3) if not (still(b, i, (A(0, 0, 0, 1), np.array(N_[ALL.index(b)]['translation']), A(1, 1, 1))[i]) or (i == 0 and all(np.abs(np.abs(raw[k_][b][0] @ A(0, 0, 0, 1)) - 1).max() < 1e-9 for k_ in body)))] for b in MOVE}
    g['animations'] = []; info = {}; kept = total = 0
    for name, c in clips.items():
        ts = np.array(c['times'], '<f4'); a = dict(name=name, samplers=[], channels=[])
        for b in (K.FACE_BONES if c.get('face') else MOVE):
            for i in use[b]:
                y = raw[name][b][i].copy(); fx = b in K.FX or b in K.FACE_BONES
                if i == 0:
                    for j in range(1, len(y)): y[j] *= 1 if y[j] @ y[j - 1] >= 0 else -1
                ok = thin(ts, y, (1.2e-3 if fx else 5e-4, 1.2e-3 if fx else 6e-4, 4e-3 if fx else 1e-3)[i], i == 0); kept += ok.sum(); total += len(ok); T = X.put(ts[ok], 'SCALAR', bounds=True)
                a['samplers'].append(dict(input=T, output=X.put(np.round(y[ok] * 32767).astype('<i2') if i == 0 else y[ok].astype('<f4'), 'VEC4' if i == 0 else 'VEC3', norm=i == 0), interpolation='LINEAR')); a['channels'].append(dict(sampler=len(a['samplers']) - 1, target=dict(node=ALL.index(b), path=('rotation', 'translation', 'scale')[i])))
        g['animations'].append(a); info[name] = round(float(ts[-1]), 3)
    for i, b in enumerate(ALL):
        if b in PIECE: continue
        r, t, s = (x[0] for x in raw["Idle" if "Idle" in raw else next(iter(raw))][b]); N_[i].update(rotation=[float(u) for u in r], translation=[float(u) for u in t], scale=[float(u) for u in s])
    size = write(dst, g, X); print(json.dumps(dict(bytes=size, vertices=len(v), triangles=len(f), bones=len(ALL), steps_kept=f'{kept} of {total}', clips=info)))
    # ---- each food alone, in front of the same camera, for its picture
    if food_dir:
        os.makedirs(food_dir, exist_ok=True)
        for fd in FOODS:
            Y = Blob(); v0, n0, c0, f0 = [], [], [], []; k_ = 0
            for nm, a, b, c, e in foods:
                if nm[:-2] == fd: v0.append(a); n0.append(b); c0.append(c); f0.append(e + k_); k_ += len(a)
            mid = A(0, 0, CENTRE[1] / SC); v1 = (np.vstack(v0) + mid) @ C.T * SC; pr = dict(attributes=dict(POSITION=Y.put(v1.astype('<f4'), 'VEC3', 34962, True), NORMAL=Y.put((np.vstack(n0) @ C.T).astype('<f4'), 'VEC3', 34962), COLOR_0=Y.put(np.c_[np.round(np.vstack(c0) * 65535), np.full(k_, 65535)].astype('<u2'), 'VEC4', 34962, norm=True)), indices=Y.put(np.vstack(f0).reshape(-1).astype('<u2'), 'SCALAR', 34963), material=3)
            lo, hi = (CENTRE - .27).astype('<f4'), (CENTRE + .27).astype('<f4'); fm = dict(attributes=dict(POSITION=Y.put(np.stack([lo, lo, lo, hi, hi, hi]), 'VEC3', 34962, True), NORMAL=Y.put(np.tile(np.array([0, 1, 0], '<f4'), (6, 1)), 'VEC3', 34962)), indices=Y.put(np.arange(6, dtype='<u2'), 'SCALAR', 34963), material=1)
            write(f'{food_dir}/{fd}.glb', dict(asset=dict(version='2.0'), scene=0, scenes=[dict(nodes=[0])], nodes=[dict(mesh=0, name=fd)], materials=MATS, meshes=[dict(primitives=[pr, fm])]), Y)
if __name__ == '__main__': main(*sys.argv[1:])
