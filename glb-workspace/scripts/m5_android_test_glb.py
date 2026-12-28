"""Makes the GLB for the isolated Android test build from a plain 1K export of M5_fur_v1.   m5_android_test_glb.py IN.glb OUT.glb
Adds only STILL clips under the names the existing app asks for. No movement is animated here (that is Milestone 7).
  Gentle_Idle                      holds every bone at rest and every slider at 0. The app turns the spine a little further in each frame while climbing
                                   and relies on this clip to put it back; without the clip the spine would keep turning.
  Mouth_Smile, Mouth_CornersDown, Viseme_A/E/I/O/U    hold one approved mouth slider at 1.
Also stores the sliders in full. The plain export stores them in the compact "sparse" form, which Filament ignores: the model loads, but no expression shows.
Mesh, skin, slider values, textures and bones stay the same."""
import json, struct, sys
import numpy as np
src, dst = sys.argv[1:3]; raw = open(src, 'rb').read(); n = struct.unpack('<I', raw[12:16])[0]; g = json.loads(raw[20:20 + n]); blob = bytearray(raw[28 + n:28 + n + struct.unpack('<I', raw[20 + n:24 + n])[0]]); old = bytes(blob)
assert not g.get('animations'), 'the export already has clips'
N = g['nodes']; mesh = next(i for i, x in enumerate(N) if x['name'] == 'Character'); names = g['meshes'][N[mesh]['mesh']]['extras']['targetNames']; joints = g['skins'][0]['joints']
def acc(a, kind):
    a = np.asarray(a, '<f4'); blob.extend(b'\0' * (-len(blob) % 4)); g['bufferViews'].append(dict(buffer=0, byteOffset=len(blob), byteLength=a.nbytes)); blob.extend(a.tobytes())
    x = dict(bufferView=len(g['bufferViews']) - 1, componentType=5126, count=a.size // dict(SCALAR=1, VEC3=3, VEC4=4)[kind], type=kind)
    if a.ndim == 1 and a.size == 2: x.update(min=[float(a.min())], max=[float(a.max())])
    g['accessors'].append(x); return len(g['accessors']) - 1
TY = {5121: 'u1', 5123: '<u2', 5125: '<u4', 5126: '<f4'}; full = 0
for a in g['accessors']:
    if 'sparse' not in a: continue
    assert 'bufferView' not in a and a['type'] == 'VEC3' and a['componentType'] == 5126; s = a.pop('sparse'); a.pop('byteOffset', 0); i, x = s['indices'], s['values']; at = lambda q: g['bufferViews'][q['bufferView']].get('byteOffset', 0) + q.get('byteOffset', 0)
    o = np.zeros((a['count'], 3), '<f4'); o[np.frombuffer(old, TY[i['componentType']], s['count'], at(i))] = np.frombuffer(old, '<f4', s['count'] * 3, at(x)).reshape(-1, 3)
    blob.extend(b'\0' * (-len(blob) % 4)); g['bufferViews'].append(dict(buffer=0, byteOffset=len(blob), byteLength=o.nbytes)); a['bufferView'] = len(g['bufferViews']) - 1; blob.extend(o.tobytes()); full += 1
if not any('sparse' in a for a in g['accessors']) and g.get('extensionsRequired') == []: g.pop('extensionsRequired')
T = acc(np.array([0, 1]), 'SCALAR')
def clip(name, weights, bones=False):
    a = dict(name=name, samplers=[], channels=[])
    def ch(node, path, v, kind): a['samplers'].append(dict(input=T, output=acc(np.stack([v, v]), kind), interpolation='LINEAR')); a['channels'].append(dict(sampler=len(a['samplers']) - 1, target=dict(node=node, path=path)))
    if bones:
        for j in joints: ch(j, 'translation', N[j].get('translation', [0, 0, 0]), 'VEC3'); ch(j, 'rotation', N[j].get('rotation', [0, 0, 0, 1]), 'VEC4')
    ch(mesh, 'weights', [[weights.get(k, 0.)] for k in names], 'SCALAR'); g.setdefault('animations', []).append(a)
clip('Gentle_Idle', {}, True); clip('Mouth_Smile', {'Mouth_Smile': 1.}); clip('Mouth_CornersDown', {'Mouth_Sad': 1.}); [clip('Viseme_' + v, {'Viseme_' + v: 1.}) for v in 'AEIOU']
g['buffers'][0]['byteLength'] = len(blob); blob.extend(b'\0' * (-len(blob) % 4)); js = json.dumps(g, separators=(',', ':')).encode(); js += b' ' * (-len(js) % 4)
open(dst, 'wb').write(struct.pack('<4sII', b'glTF', 2, 28 + len(js) + len(blob)) + struct.pack('<I4s', len(js), b'JSON') + js + struct.pack('<I4s', len(blob), b'BIN\0') + blob); assert bytes(blob[:len(old)]) == old
print(json.dumps(dict(bytes=28 + len(js) + len(blob), bones=len(joints), sliders=len(names), clips=[a['name'] for a in g['animations']], slider_tables_stored_in_full=full)))
