"""Milestone 6: turns the plain export (m6_export.py) into the GLB for the app.   m6_glb.py PLAIN.glb OUT.glb COLOURS.json [TEXTURE_OUT.jpg]
1 Size     Only the part of the head that the sliders move keeps slider tables (mesh Character); the rest becomes the mesh Body. Both use the same skin and material.
2 Framing  The app aims its camera at the middle of the model's bounding box, turns the character round that point and sets the distance from the box size.
           The invisible mesh Framing (triangles without area) sets that box: middle on the body axis instead of halfway to the tail tip, and high enough for the ears.
3 Colour   The base colour is corrected per colour family, so that orange, cream and pink look under the app's lights as they do in the approved pictures. Brows, nose and mouth keep their colour.
4 Clips    Still clips under the names the app asks for (see m5_android_test_glb.py). No movement: that is Milestone 7."""
import json, struct, sys, io
import numpy as np
from PIL import Image
CENTRE, HALF = (0., .975, 0.), 1.08
src, dst, colours = sys.argv[1:4]; raw = open(src, 'rb').read(); n = struct.unpack('<I', raw[12:16])[0]; g = json.loads(raw[20:20 + n]); B = raw[28 + n:]; A, V, N = g['accessors'], g['bufferViews'], g['nodes']
TY = {5121: 'u1', 5123: '<u2', 5125: '<u4', 5126: '<f4'}; WD = dict(SCALAR=1, VEC2=2, VEC3=3, VEC4=4, MAT4=16); blob = bytearray(); views, accs = [], []
def read(i): a = A[i]; v = V[a['bufferView']]; assert 'byteStride' not in v and 'sparse' not in a; return np.frombuffer(B, TY[a['componentType']], a['count'] * WD[a['type']], v.get('byteOffset', 0) + a.get('byteOffset', 0)).reshape(a['count'], -1)
def view(b, **k): blob.extend(b'\0' * (-len(blob) % 4)); views.append(dict(buffer=0, byteOffset=len(blob), byteLength=len(b), **k)); blob.extend(b); return len(views) - 1
def put(x, ty, bounds=False, norm=False, target=None):
    x = np.ascontiguousarray(x); ct = {v: k for k, v in {5121: np.dtype('u1'), 5123: np.dtype('<u2'), 5125: np.dtype('<u4'), 5126: np.dtype('<f4')}.items()}[x.dtype]; q = x.reshape(-1, WD[ty]); a = dict(bufferView=view(q.tobytes(), **({'target': target} if target else {})), componentType=ct, count=len(q), type=ty)
    if bounds: a.update(min=[float(v) for v in q.min(0)], max=[float(v) for v in q.max(0)])
    if norm: a['normalized'] = True
    accs.append(a); return len(accs) - 1
def geometry(at, F, targets=None, keep=None):
    """one primitive from full arrays; keep = faces to take"""
    F = F if keep is None else F[keep]; used, new = np.unique(F, return_inverse=True); new = new.reshape(-1).astype('<u2'); assert len(used) < 65535; out = {}
    for k, v in at.items():
        x = v[used]
        if k == 'WEIGHTS_0':      # two bytes per weight, sum exactly 65535
            x = np.where(x > 1e-5, x, 0).astype('f8'); w = x / x.sum(1, keepdims=True) * 65535; q = np.floor(w); rest = (65535 - q.sum(1)).astype(int); o = np.argsort(q - w, 1); [q.__setitem__((np.nonzero(rest > j)[0], o[rest > j, j]), q[np.nonzero(rest > j)[0], o[rest > j, j]] + 1) for j in range(4)]; assert (q.sum(1) == 65535).all(); out[k] = put(q.astype('<u2'), 'VEC4', norm=True, target=34962)
        elif k == 'JOINTS_0': out[k] = put(np.where(at['WEIGHTS_0'][used] > 1e-5, x, 0).astype('u1'), 'VEC4', target=34962)
        else: out[k] = put(x.astype('<f4'), {2: 'VEC2', 3: 'VEC3', 4: 'VEC4'}[x.shape[1]], k == 'POSITION', target=34962)
    p = dict(attributes=out, indices=put(new, 'SCALAR', target=34963))
    if targets: p['targets'] = [{k: put(v[used].astype('<f4'), 'VEC3', k == 'POSITION', target=34962) for k, v in t.items()} for t in targets]
    return p, len(used), len(F)
mi = next(i for i, x in enumerate(N) if x['name'] == 'Character'); info = {}; meshes = []; body = None
for i, x in enumerate(N):
    if 'mesh' not in x: continue
    m = g['meshes'][x['mesh']]; assert len(m['primitives']) == 1; p = m['primitives'][0]; at = {k: read(v) for k, v in p['attributes'].items()}; F = read(p['indices']).reshape(-1, 3); mat = p.get('material')
    if i == mi:
        names = m['extras']['targetNames']; tg = [{k: read(v) for k, v in t.items()} for t in p['targets']]; moved = np.any([(np.linalg.norm(t['POSITION'], axis=1) > 1e-5) | (np.linalg.norm(t['NORMAL'], axis=1) > 1e-2) for t in tg], 0); face = moved[F].any(1)
        for t in tg: t['POSITION'] = np.where(moved[:, None], t['POSITION'], 0); t['NORMAL'] = np.where(moved[:, None], t['NORMAL'], 0)
        q, a, b = geometry(at, F, tg, face); body, c, d = geometry(at, F, None, ~face); body['material'] = mat; info.update(face_part=dict(vertices=a, triangles=b), body_part=dict(vertices=c, triangles=d)); mm = dict(name='Character', primitives=[q], weights=[0.] * len(names), extras=dict(targetNames=names))
    else: q, _, _ = geometry({k: v for k, v in at.items() if k != 'TANGENT'}, F); mm = dict(name=m['name'], primitives=[q])
    q['material'] = mat; meshes.append(mm); x['mesh'] = len(meshes) - 1
skin = g['skins'][0]; skin['inverseBindMatrices'] = put(read(skin['inverseBindMatrices']), 'MAT4'); joints = skin['joints']; rig = next(i for i, x in enumerate(N) if mi in x.get('children', []))
def add(name, prim, **k): meshes.append(dict(name=name, primitives=[prim])); N.append(dict(name=name, mesh=len(meshes) - 1, **k)); N[rig]['children'].append(len(N) - 1)
add('Body', body, skin=N[mi]['skin'])
c = np.array(CENTRE); lo, hi = (c - HALF).astype('<f4'), (c + HALF).astype('<f4'); mid = c.astype('<f4'); fr = put(np.stack([lo, lo, lo, hi, hi, hi]), 'VEC3', True, target=34962); nr = put(np.tile(np.array([0, 1, 0], '<f4'), (6, 1)), 'VEC3', target=34962)
add('Framing', dict(attributes=dict(POSITION=fr, NORMAL=nr), indices=put(np.arange(6, dtype='<u2'), 'SCALAR', target=34963), material=next(i for i, x in enumerate(g['materials']) if x['name'] == 'Eye')))
# colour
C = json.load(open(colours)); lin = lambda v: np.where(v <= .04045, v / 12.92, ((v + .055) / 1.055) ** 2.4); srgb = lambda v: np.where(v <= .0031308, v * 12.92, 1.055 * np.clip(v, 0, None) ** (1 / 2.4) - .055)
P = lin(np.array([C['from'][k] for k in C['order']]) / 255.); Q = lin(np.array([C['to'][k] for k in C['order']]) / 255.); GAIN = np.log(Q / P); hue = lambda v: np.stack([v[..., 0], v[..., 1]], -1) / (v.sum(-1, keepdims=True) + 1e-6)
def correct(v):      # every colour is scaled like the listed colours it resembles; shade does not matter, so fur shadows keep their character
    d = ((hue(v)[..., None, :] - hue(P)) ** 2).sum(-1); w = np.exp(-(d - d.min(-1, keepdims=True)) / (2 * .035 ** 2)); return v * np.exp((w / w.sum(-1, keepdims=True)) @ GAIN)
for im in g['images']:
    v = V[im['bufferView']]; data = B[v.get('byteOffset', 0):v.get('byteOffset', 0) + v['byteLength']]
    if im['name'].startswith('creature_base'):
        t = np.asarray(Image.open(io.BytesIO(data)).convert('RGB')) / 255.; t = srgb(np.clip(correct(lin(t)), 0, 1)); q = io.BytesIO(); Image.fromarray((t * 255 + .5).astype('u1')).save(q, 'JPEG', quality=90, subsampling=0); data = q.getvalue()
        if len(sys.argv) > 4: open(sys.argv[4], 'wb').write(data)
    im['bufferView'] = view(data)
# still clips
T = put(np.array([0, 1], '<f4'), 'SCALAR', True); g['animations'] = []
def clip(name, weights, bones=False):
    a = dict(name=name, samplers=[], channels=[])
    def ch(node, path, v, ty): a['samplers'].append(dict(input=T, output=put(np.stack([v, v]).astype('<f4'), ty), interpolation='LINEAR')); a['channels'].append(dict(sampler=len(a['samplers']) - 1, target=dict(node=node, path=path)))
    if bones:
        for j in joints: ch(j, 'translation', np.array(N[j].get('translation', [0, 0, 0])), 'VEC3'); ch(j, 'rotation', np.array(N[j].get('rotation', [0, 0, 0, 1])), 'VEC4')
    ch(mi, 'weights', np.array([weights.get(k, 0.) for k in names]), 'SCALAR'); g['animations'].append(a)
clip('Gentle_Idle', {}, True); clip('Mouth_Smile', {'Mouth_Smile': 1.}); clip('Mouth_CornersDown', {'Mouth_Sad': 1.}); [clip('Viseme_' + v, {'Viseme_' + v: 1.}) for v in 'AEIOU']
g.update(meshes=meshes, accessors=accs, bufferViews=views, buffers=[dict(byteLength=len(blob))]); blob.extend(b'\0' * (-len(blob) % 4)); js = json.dumps(g, separators=(',', ':')).encode(); js += b' ' * (-len(js) % 4)
open(dst, 'wb').write(struct.pack('<4sII', b'glTF', 2, 28 + len(js) + len(blob)) + struct.pack('<I4s', len(js), b'JSON') + js + struct.pack('<I4s', len(blob), b'BIN\0') + blob); print(json.dumps(dict(bytes=28 + len(js) + len(blob), **info, bones=len(joints), sliders=len(names), clips=len(g['animations']))))
