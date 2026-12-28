"""Checks the Milestone 6 GLB against the plain export of the approved M5 character and against the app's camera.   m6_check.py PLAIN.glb M6.glb V12.glb OUT.json"""
import sys, os, json, math, struct, io
import numpy as np
from PIL import Image
H = os.path.dirname(os.path.abspath(__file__)); sys.path.insert(0, H)
exec('class Glb:' + open(H + '/m4_glb_test.py').read().split('\nclass Glb:')[1].split('\ndef bend(')[0])      # glTF reader and the copy of the app's walk and climb code
def rot(y, p): y, p = map(math.radians, (y, p)); return np.array([[math.cos(y), 0, math.sin(y)], [0, 1, 0], [-math.sin(y), 0, math.cos(y)]]) @ np.array([[1, 0, 0], [0, math.cos(p), -math.sin(p)], [0, math.sin(p), math.cos(p)]])
def margins(v, c, e, yaw, pitch):      # same camera as FilamentRenderer.applyCameraLookAt, in a 660 x 607 window; pixels between character and window edge: top, bottom, left, right
    q = (v - c) @ rot(yaw, pitch).T; cam = np.array([0, .15 * e, 2.8 * .92 * e]); f = -cam / np.linalg.norm(cam); r = np.cross(f, [0, 1, 0]); r /= np.linalg.norm(r); u = np.cross(r, f); d = q - cam; k = 303.5 / math.tan(math.radians(22.5)) / (d @ f); x, y = 330 + (d @ r) * k, 303.5 - (d @ u) * k
    return [y.min(), 607 - y.max(), x.min(), 660 - x.max()]
plain, new, old = (Glb(p) for p in sys.argv[1:4]); node = lambda g, n: g.ix[n]; names = plain.g['meshes'][plain.N[plain.mesh]['mesh']]['extras']['targetNames']; out = {}
from scipy.spatial import cKDTree
UV = lambda g, i: g.acc(g.g['meshes'][g.N[i]['mesh']]['primitives'][0]['attributes']['TEXCOORD_0'])
def full(g, L={}, w=None):
    if g is plain: return g.verts(g.mesh, L, w)
    return np.vstack([g.verts(node(g, 'Character'), L, w), g.verts(node(g, 'Body'), L)])
a0, b0 = full(plain), full(new); ua, ub = UV(plain, plain.mesh), np.vstack([UV(new, node(new, n)) for n in ('Character', 'Body')]); ja = cKDTree(np.c_[a0, ua]); near = ja.query_ball_point(np.c_[b0, ub], 2e-5)
def err(L, w): A, B = full(plain, L, w), full(new, L, w); return max(min(float(np.linalg.norm(B[i] - A[j])) for j in n) for i, n in enumerate(near)) / 1.9075
one = lambda i: [1. if k == i else 0. for k in range(26)]
out['every_slider_alone_largest_difference'] = max(err({}, one(i)) for i in range(26)); POSES = [(m, 2 * math.pi * i / 8) for m in ('walk', 'climb') for i in range(8)]; out['walk_and_climb_with_a_slider_largest_difference'] = max(err(app(plain, m, p), one(21 + i % 5)) for i, (m, p) in enumerate(POSES)); out['unit'] = 'part of the body height'
out['triangles_shown_same'] = sum(plain.g['accessors'][p['indices']]['count'] for m in plain.g['meshes'] for p in m['primitives']) == sum(new.g['accessors'][p['indices']]['count'] for m in new.g['meshes'] if m['name'] != 'Framing' for p in m['primitives'])
jn = lambda g: [g.N[i]['name'] for i in g.g['skins'][0]['joints']]; out['bones_same_order_and_rest'] = jn(plain) == jn(new) and all(np.allclose(plain.local(i), new.local(j)) for i, j in zip(plain.g['skins'][0]['joints'], new.g['skins'][0]['joints'])); out['bones'] = len(jn(new)); m = new.g['meshes'][new.N[node(new, 'Character')]['mesh']]; out['sliders_same_order'] = m['extras']['targetNames'] == names; out['sliders'] = len(names); out['sparse_tables'] = sum('sparse' in a for a in new.g['accessors'])
fr = new.g['accessors'][new.g['meshes'][new.N[node(new, 'Framing')]['mesh']]['primitives'][0]['attributes']['POSITION']]; c = (np.array(fr['min']) + fr['max']) / 2; e = float(((np.array(fr['max']) - fr['min']) / 2).max()); out['turning_centre'] = c.round(4).tolist(); out['box_half_size'] = round(e, 4)
VIEWS = [('standing', None, 0, 0), ('tap_left', None, -20, -8), ('tap_right', None, 20, -8), ('double_tap_left', None, -45, -12), ('double_tap_right', None, 45, -12), ('walk_right', 'walk', 65, 0), ('walk_left', 'walk', -65, 0), ('climb_up_right', 'climb', 90, -18), ('climb_up_left', 'climb', -90, -18), ('climb_down_right', 'climb', 90, 18), ('climb_down_left', 'climb', -90, 18), ('asleep', None, 0, 12), ('falling', None, 0, 15)]
ears = [1. if n.startswith('Ear_Twitch') else 0. for n in names]
def table(g, c, e, skip=()):
    r = {}
    for n, mode, y, p in VIEWS:
        LL = [app(g, mode, 2 * math.pi * i / 8) for i in range(8)] if mode else [{}]; q = [margins(np.vstack([g.verts(i, L, w if i == g.mesh and len(w) == 26 else None) for i in g.all if g.N[i]['name'] not in skip]), c, e, y, p) for L in LL for w in ([0.] * 26, ears)]; r[n] = dict(zip(('top', 'bottom', 'left', 'right'), np.min(q, 0).round(1).tolist()))
    return r
t = table(new, c, e, ('Framing',)); out['pixels_to_window_edge'] = t; out['smallest_margin_px'] = min(v for r in t.values() for v in r.values()); t0 = table(plain, np.array([0, .9131, -.3107]), 1.03646); out['before_M5_smallest_margin_px'] = min(v for r in t0.values() for v in r.values()); t2 = table(old, np.array([-.00028, -.0342, .0106]), 1.0937); out['feet_height_walking_px'] = dict(M6=t['walk_right']['bottom'], v12=t2['walk_right']['bottom'])
P = [p for m in new.g['meshes'] for p in m['primitives']]; ac = new.g['accessors']; nv = sum(ac[p['attributes']['POSITION']]['count'] for p in P); mv = sum(ac[p['attributes']['POSITION']]['count'] * len(p.get('targets', [])) for p in P); out['size'] = dict(glb_mb=round(new.size / 1e6, 2), vertices=nv, draw_calls=len(P), geometry_memory_mb_estimate=round((nv * 60 + mv * 24) / 1e6, 1), textures=[Image.open(io.BytesIO(new.bin[(v := new.g['bufferViews'][i['bufferView']])['byteOffset']:v['byteOffset'] + v['byteLength']])).size for i in new.g['images']])
json.dump(out, open(sys.argv[4], 'w'), indent=1); print(json.dumps({k: v for k, v in out.items() if k != 'pixels_to_window_edge'}, indent=1))
