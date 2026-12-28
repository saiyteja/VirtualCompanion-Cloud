"""Milestone 7: puts the movements of m7_motion.py into the Milestone 6 GLB.   m7_glb.py M6.glb OUT.glb
The meshes, textures, skin, bones and sliders are copied byte for byte. New are only the clips and the resting stance of the bones:
the app starts its own walk from that stance, so the arms hang down instead of standing off."""
import sys, os, json, math, struct
import numpy as np
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import m7_motion as mo, m4_rig as rg
from scipy.spatial.transform import Rotation
C = np.array([[1, 0, 0], [0, 0, 1], [0, -1, 0]], float)      # Blender axes > glTF axes
class Model:
    def __init__(s, path):
        b = open(path, 'rb').read(); n = struct.unpack('<I', b[12:16])[0]; s.g = json.loads(b[20:20 + n]); s.bin = b[28 + n:][:s.g['buffers'][0]['byteLength']]; s.N = s.g['nodes']; s.par = {c: i for i, x in enumerate(s.N) for c in x.get('children', [])}; s.joints = s.g['skins'][0]['joints']; s.names = [s.N[i]['name'] for i in s.joints]
        ibm = s.read(s.g['skins'][0]['inverseBindMatrices']).reshape(-1, 4, 4).transpose(0, 2, 1); bind = {n: np.linalg.inv(m) for n, m in zip(s.names, ibm.astype(float))}; s.node = {x['name']: i for i, x in enumerate(s.N)}
        # height 1 units: the crown of the resting character is at 1.9075 in the app's units
        me = {x['name']: s.g['meshes'][x['mesh']]['primitives'][0] for x in s.N if 'mesh' in x}; s.mesh = me; s.SC = 1.9075 / 1.0195
        top = max(float(s.read(me[k]['attributes']['POSITION'])[:, 1].max()) for k in ('Character', 'Body')); s.SC = top / H_BODY
        order = sorted(s.names, key=lambda n: s.depth(s.node[n])); s.J = {n: dict(parent=(lambda p: p if p in bind else None)(s.N[s.par[s.node[n]]]['name']), head=C.T @ bind[n][:3, 3] / s.SC, M=C.T @ bind[n][:3, :3]) for n in order}
        q = [me[k] for k in ('Character', 'Body')]; P = np.vstack([s.read(m['attributes']['POSITION']) for m in q]).astype(float) @ C / s.SC; ix = {n: i for i, n in enumerate(s.J)}; perm = np.array([ix[n] for n in s.names]); W = np.zeros((len(P), len(ix))); jj = np.vstack([s.read(m['attributes']['JOINTS_0']) for m in q]).astype(int); ww = np.vstack([s.read(m['attributes']['WEIGHTS_0']) for m in q]) / 65535.
        for k in range(4): np.add.at(W, (np.arange(len(P)), perm[jj[:, k]]), ww[:, k])
        s.X, s.W = P, W; s.F = np.vstack([s.read(q[0]['indices']).reshape(-1, 3).astype(int), s.read(q[1]['indices']).reshape(-1, 3).astype(int) + s.g['accessors'][q[0]['attributes']['POSITION']]['count']])
    def depth(s, i): return 0 if i not in s.par else 1 + s.depth(s.par[i])
    def read(s, i):
        a = s.g['accessors'][i]; v = s.g['bufferViews'][a['bufferView']]; return np.frombuffer(s.bin, {5121: 'u1', 5123: '<u2', 5125: '<u4', 5126: '<f4'}[a['componentType']], a['count'] * dict(SCALAR=1, VEC2=2, VEC3=3, VEC4=4, MAT4=16)[a['type']], v.get('byteOffset', 0) + a.get('byteOffset', 0)).reshape(a['count'], -1)
    def body(s): return mo.Body(s.J, s.X, s.W)
    def local(s, G, O, move={}):
        """world pose > each bone's own turn (quaternion) and place, as glTF stores it"""
        R = {b: C @ G[b] @ s.J[b]['M'] for b in s.J}; T = {b: C @ O[b] * s.SC for b in s.J}; out = {}
        for b, j in s.J.items():
            p = j['parent']; r, t = (R[b], T[b]) if p is None else (R[p].T @ R[b], R[p].T @ (T[b] - T[p]))
            if b in move: t = t + (j['M'].T @ np.asarray(move[b], float) if p is None else s.J[p]['M'].T @ np.asarray(move[b], float)) * s.SC
            out[b] = (Rotation.from_matrix(r).as_quat(), t)
        return out
H_BODY = 1.0195
def main(src, dst):
    m = Model(src); g = m.g; B = m.body(); blob = bytearray(m.bin); names = g['meshes'][m.N[m.node['Character']]['mesh']]['extras']['targetNames']; n0 = min([len(g['accessors'])] + [i for a in g['animations'] for sm in a['samplers'] for i in (sm['input'], sm['output'])]); g['accessors'] = g['accessors'][:n0]; keep = max(a['bufferView'] for a in g['accessors']); keep = max([keep] + [i['bufferView'] for i in g['images']]); g['bufferViews'] = g['bufferViews'][:keep + 1]; v = g['bufferViews'][-1]; del blob[v['byteOffset'] + v['byteLength']:]
    def put(x, ty, bounds=False):
        x = np.asarray(x, '<f4'); blob.extend(b'\0' * (-len(blob) % 4)); g['bufferViews'].append(dict(buffer=0, byteOffset=len(blob), byteLength=x.nbytes)); blob.extend(x.tobytes()); a = dict(bufferView=len(g['bufferViews']) - 1, componentType=5126, count=x.size // dict(SCALAR=1, VEC3=3, VEC4=4)[ty], type=ty)
        if bounds: a.update(min=[float(x.min())], max=[float(x.max())])
        g['accessors'].append(a); return len(g['accessors']) - 1
    rest = m.local(*rg.solve(m.J, rg.Pose()))
    for b, (q, t) in rest.items():      # the conversion must give back the approved skeleton
        x = m.N[m.node[b]]; q0 = np.array(x.get('rotation', [0, 0, 0, 1.])); assert min(np.abs(q - q0).max(), np.abs(q + q0).max()) < 2e-5 and np.abs(t - x.get('translation', [0, 0, 0])).max() < 2e-5, b
    g['animations'] = []; info = {}; MOVES = ('hips', 'Mouth_Corner_L', 'Mouth_Corner_R', 'Mouth_UpperLip', 'Mouth_LowerLip')
    def clip(name, times, frames, weights, bones):
        a = dict(name=name, samplers=[], channels=[]); T = put(times, 'SCALAR', True); T2 = put([times[0], times[-1]], 'SCALAR', True)
        def ch(node, path, val, ty):
            val = np.asarray(val, float); still = np.abs(val - val[0]).max() < 1e-6; a['samplers'].append(dict(input=T2 if still else T, output=put(val[[0, -1]] if still else val, ty), interpolation='LINEAR')); a['channels'].append(dict(sampler=len(a['samplers']) - 1, target=dict(node=node, path=path)))
        for b in bones:
            q = np.array([f[b][0] for f in frames])
            for i in range(1, len(q)): q[i] *= 1 if q[i] @ q[i - 1] >= 0 else -1
            ch(m.node[b], 'rotation', q, 'VEC4')
            if b in MOVES: ch(m.node[b], 'translation', [f[b][1] for f in frames], 'VEC3')
        ch(m.node['Character'], 'weights', [[w.get(k, 0.) for k in names] for w in weights], 'SCALAR'); g['animations'].append(a); info[name] = dict(seconds=round(float(times[-1]), 3), keys=len(times))
    for name, (T, fn) in mo.CLIPS.items():
        n = round(T * mo.FPS); ts = [T * i / n for i in range(n + 1)]; fr = []; ws = []
        for t in ts: G, O, w, _ = mo.moment(B, fn, t % T if t < T else 0.); fr.append(m.local(G, O)); ws.append(w)
        clip(name, ts, fr, ws, m.J)
        if name == 'Gentle_Idle': stance = fr[0]
    # mouth clips. Smile and sad mouth use the mouth bones, because the app sets all sliders it was not given to 0 while the brows move
    MB = ('Mouth_Jaw', 'Mouth_LowerLip', 'Mouth_UpperLip', 'Mouth_Corner_L', 'Mouth_Corner_R')
    for name, (turn, move) in mo.MOUTH.items(): p = rg.Pose(); [p.own(b, 0, d) for b, d in turn.items()]; f = m.local(*rg.solve(m.J, p), move); clip(name, [0., 1.], [f, f], [{}, {}], MB)
    f = rest
    for k in 'AEIOU': clip('Viseme_' + k, [0., 1.], [f, f], [{'Viseme_' + k: 1.}] * 2, MB)
    for b, (q, t) in stance.items():      # the resting stance the app's own walk starts from
        x = m.N[m.node[b]]; x['rotation'] = [float(v) for v in q]
        if b in MOVES: x['translation'] = [float(v) for v in t]
    blob.extend(b'\0' * (-len(blob) % 4)); g['buffers'] = [dict(byteLength=len(blob))]; js = json.dumps(g, separators=(',', ':')).encode(); js += b' ' * (-len(js) % 4); size = 28 + len(js) + len(blob)
    open(dst, 'wb').write(struct.pack('<4sII', b'glTF', 2, size) + struct.pack('<I4s', len(js), b'JSON') + js + struct.pack('<I4s', len(blob), b'BIN\0') + blob); print(json.dumps(dict(bytes=size, clips=info)))
if __name__ == '__main__': main(*sys.argv[1:3])
