"""Measures how much room every clip of the finished blue-monkey.glb needs in its window, seen by the app's own camera, so
that the window can be as narrow as the body and the screen beside it can be touched.
  b9_frames.py IN.glb OUT.json      left, right and top edge of everything that is to be seen, as shares of the window"""
import sys, os, json, math, struct
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from concurrent.futures import ProcessPoolExecutor
import numpy as np, b2_glb as G
STEP = .05
cy, h = G.CENTRE[1], G.HALF; eye = np.array([0, cy + .15 * h, h * 2.8 * .92]); fw = np.array([0, cy, 0]) - eye; fw /= np.linalg.norm(fw)
rt = np.cross(fw, [0, 1, 0]); rt /= np.linalg.norm(rt); up = np.cross(rt, fw); f = 1 / math.tan(math.radians(22.5)); asp = 1 / .92
def screen(v): p = v - eye; d = p @ fw; return (p @ rt / d * f / asp + 1) / 2, (1 - p @ up / d * f) / 2      # x to the right, y down, 0..1
class Glb:
    def __init__(s, file):
        b = open(file, 'rb').read(); n = struct.unpack('<I', b[12:16])[0]; s.j = json.loads(b[20:20 + n]); s.d = b[28 + n:]; j = s.j
        s.nodes = j['nodes']; s.parent = [-1] * len(s.nodes)
        for i, q in enumerate(s.nodes):
            for c in q.get('children', []): s.parent[c] = i
        s.order = []; todo = [i for i, p in enumerate(s.parent) if p < 0]
        while todo: i = todo.pop(); s.order.append(i); todo += s.nodes[i].get('children', [])
        k = j['skins'][0]; s.joints = k['joints']; s.inv = s.acc(k['inverseBindMatrices']).reshape(-1, 4, 4).transpose(0, 2, 1); V, J, W = [], [], []
        for p in j['meshes'][next(q['mesh'] for q in s.nodes if 'skin' in q)]['primitives']:
            a = p['attributes']; V.append(s.acc(a['POSITION'])); J.append(s.acc(a['JOINTS_0'])); w = s.acc(a['WEIGHTS_0']).astype(float); W.append(w / w.sum(1, keepdims=True))
        s.V, s.J, s.W = np.vstack(V), np.vstack(J).astype(int), np.vstack(W)
    def acc(s, i):
        a = s.j['accessors'][i]; v = s.j['bufferViews'][a['bufferView']]; t = {5121: 'u1', 5123: '<u2', 5125: '<u4', 5126: '<f4', 5120: 'i1', 5122: '<i2'}[a['componentType']]; k = {'SCALAR': 1, 'VEC2': 2, 'VEC3': 3, 'VEC4': 4, 'MAT4': 16}[a['type']]
        o = v.get('byteOffset', 0) + a.get('byteOffset', 0); size = np.dtype(t).itemsize * k; st = v.get('byteStride', size); raw = np.frombuffer(s.d, 'u1', count=st * (a['count'] - 1) + size, offset=o)
        r = np.lib.stride_tricks.as_strided(raw, (a['count'], size), (st, 1)).copy().view(t).reshape(a['count'], k); return r / {'u1': 255., '<u2': 65535., '<i2': 32767., 'i1': 127.}[t] if a.get('normalized') and t != '<f4' else r
def one(arg):
    file, n = arg; g = Glb(file); an = next(a for a in g.j['animations'] if a['name'] == n); names = [q.get('name', '') for q in g.nodes]
    ch = [(c['target']['node'], c['target']['path'], g.acc(an['samplers'][c['sampler']]['input'])[:, 0], g.acc(an['samplers'][c['sampler']]['output']).astype(float)) for c in an['channels']]
    end = max(t[-1] for _, _, t, _ in ch); box = [1., 0., 1.]; who = ['', '', '']; jn = np.array([names[i] for i in g.joints]); main = jn[g.J[np.arange(len(g.J)), g.W.argmax(1)]]
    # what the app hides: phones, cap and blanket only belong to some clips, and of the foods only their own clip shows one
    night = n.startswith(('Night_', 'Asleep', 'Sleep_', 'Pet_Sleep')); music = n.startswith(('Phones', 'Music', 'Chill')); food = ('banana', 'apple', 'melon', 'watermelon', 'cookie')
    see = np.array([(night or not m.startswith(('cap', 'blanket'))) and (music or not m.startswith('phones')) and (n == 'Eat' or not m.startswith(food)) for m in main]); V = np.c_[g.V, np.ones(len(g.V))][see]; J, W = g.J[see], g.W[see]; main = main[see]
    for t in np.arange(0, end + STEP / 2, STEP):
        T = {i: (np.array(q.get('translation', [0, 0, 0]), float), np.array(q.get('rotation', [0, 0, 0, 1]), float), np.array(q.get('scale', [1, 1, 1]), float)) for i, q in enumerate(g.nodes)}
        for node, path, ti, o in ch:
            k = min(max(int(np.searchsorted(ti, t, 'right')) - 1, 0), len(ti) - 1); m = min(k + 1, len(ti) - 1); u = 0 if m == k else min(max((t - ti[k]) / (ti[m] - ti[k]), 0), 1); a, b = o[k], o[m]
            if path == 'rotation' and a @ b < 0: b = -b
            v = a + (b - a) * u; r = list(T[node]); r[('translation', 'rotation', 'scale').index(path)] = v / np.linalg.norm(v) if path == 'rotation' else v; T[node] = tuple(r)
        world = [None] * len(g.nodes)
        for i in g.order:
            p, (x, y, z, w), s = T[i]; M = np.eye(4); M[:3, :3] = np.array([[1 - 2 * (y * y + z * z), 2 * (x * y - z * w), 2 * (x * z + y * w)], [2 * (x * y + z * w), 1 - 2 * (x * x + z * z), 2 * (y * z - x * w)], [2 * (x * z - y * w), 2 * (y * z + x * w), 1 - 2 * (x * x + y * y)]]) * s; M[:3, 3] = p
            world[i] = M if g.parent[i] < 0 else world[g.parent[i]] @ M
        S = np.array([world[i] for i in g.joints]) @ g.inv; size = np.abs(np.linalg.det(S[:, :3, :3])) ** (1 / 3); P = 0
        for k in range(J.shape[1]): P = P + W[:, k:k + 1] * np.einsum('nij,nj->ni', S[J[:, k]], V)[:, :3]
        on = size[J[np.arange(len(J)), W.argmax(1)]] > .03; x, y = screen(P[on]); m = main[on]
        for q, (v, i) in enumerate(((x.min(), x.argmin()), (x.max(), x.argmax()), (y.min(), y.argmin()))):
            if (v < box[q]) if q != 1 else (v > box[q]): box[q] = float(v); who[q] = str(m[i])
    return n, [round(v, 3) for v in box] + who
if __name__ == '__main__':
    file = sys.argv[1]; names = [a['name'] for a in Glb(file).j['animations']]
    with ProcessPoolExecutor(3) as ex: r = dict(ex.map(one, [(file, n) for n in names]))
    for k, v in r.items(): print(k, *v)
    json.dump(r, open(sys.argv[2], 'w'), indent=0)
