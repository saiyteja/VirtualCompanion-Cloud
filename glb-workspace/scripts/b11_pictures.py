"""Pictures of the toys for the app, from the same shapes as the toys in blue-monkey.glb.
  b11_pictures.py glb DIR            writes ball.glb, balloon.glb and wand.glb to be photographed
  b11_pictures.py finish DIR OUT     makes the .webp files from DIR/{ball,balloon,wand,tricks}.png (see-through, 660 x 607)"""
import sys, os, math
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import numpy as np
from PIL import Image, ImageDraw
import b11_model as P, b3_glb as W
from b2_glb import C, CENTRE, SC
from b1_monkey import A
def glb(out):
    for name, v, n, c, f in P.pieces():
        v = v - (v.max(0) + v.min(0)) / 2; r = np.abs(v).max() * 1.16; Y = W.Blob(); mid = A(0, 0, CENTRE[1] / SC); q = (v + mid) @ C.T * SC; col = np.c_[np.round(np.clip(c, 0, 1) * 65535), np.full(len(v), 65535)].astype('<u2')
        pr = dict(attributes=dict(POSITION=Y.put(q.astype('<f4'), 'VEC3', 34962, True), NORMAL=Y.put((n @ C.T).astype('<f4'), 'VEC3', 34962), COLOR_0=Y.put(col, 'VEC4', 34962, norm=True)), indices=Y.put(f.reshape(-1).astype('<u2'), 'SCALAR', 34963), material=3)
        h = r * SC; lo, hi = (CENTRE - h).astype('<f4'), (CENTRE + h).astype('<f4'); fm = dict(attributes=dict(POSITION=Y.put(np.stack([lo, lo, lo, hi, hi, hi]), 'VEC3', 34962, True), NORMAL=Y.put(np.tile(np.array([0, 1, 0], '<f4'), (6, 1)), 'VEC3', 34962)), indices=Y.put(np.arange(6, dtype='<u2'), 'SCALAR', 34963), material=1)
        W.write(f'{out}/{name}.glb', dict(asset=dict(version='2.0'), scene=0, scenes=[dict(nodes=[0])], nodes=[dict(mesh=0, name=name)], materials=W.MATS, meshes=[dict(primitives=[pr, fm])]), Y)
def flat_ball(n=256, over=4):
    """the ball without light: the app turns it and lays a light that stands still over it"""
    N = n * over; y, x = np.mgrid[0:N, 0:N]; x, z = (x + .5) / N * 2 - 1, 1 - (y + .5) / N * 2; r2 = x * x + z * z; d = np.stack([x, -np.sqrt(np.clip(1 - r2, 0, 1)), z], -1) @ P.tilt(*P.LEAN); th, ph = np.arccos(np.clip(d[..., 2], -1, 1)), np.arctan2(d[..., 1], d[..., 0]) % (2 * math.pi)
    hexa = lambda s: np.array([int(s[i:i + 2], 16) for i in (0, 2, 4)], float); pan = np.array([hexa(s) for s in ('ff4d5e', 'fbfbf7', 'ffc928', 'fbfbf7', '2f8df5', 'fbfbf7')]); col = pan[(ph / (math.pi / 3)).astype(int) % 6]; col[th < .30] = hexa('ff4d5e'); col[th > math.pi - .30] = hexa('2f8df5'); im = np.dstack([col, 255. * (r2 <= 1)]).astype(np.uint8); return Image.fromarray(im).resize((n, n), Image.LANCZOS)
def bubble(im, x, y, r):
    S = 4; s = int(r * 2 * S); g = np.mgrid[0:s, 0:s]; yy, xx = (g + .5) / s * 2 - 1; d = np.hypot(xx, yy); a = np.arctan2(yy, xx) % (2 * math.pi) / (2 * math.pi); K = np.array([[255, 155, 210], [255, 224, 138], [141, 240, 208], [127, 196, 255], [181, 155, 255], [255, 155, 210]], float); col = np.stack([np.interp(a, np.linspace(0, 1, 6), K[:, i]) for i in range(3)], -1); ring = np.clip(1 - np.abs(d - .92) / .07, 0, 1); body = np.interp(d, (0, .6, .88, .97), (.10, .14, .34, .5)) * (d < .97); al = np.maximum(body, ring * .95); base = np.array([176, 206, 255.]); rgb = base * (1 - ring[..., None]) + col * ring[..., None]
    u, w = xx * math.cos(-.73) + yy * math.sin(-.73), -xx * math.sin(-.73) + yy * math.cos(-.73); shine = ((xx + .42) * .74 + (yy + .47) * -.67) ** 2 / .07 + ((xx + .42) * .67 + (yy + .47) * .74) ** 2 / .018 < 1; rgb[shine] = 255; al[shine] = .95; q = Image.fromarray(np.dstack([rgb, al * 255]).astype(np.uint8)).resize((int(r * 2), int(r * 2)), Image.LANCZOS); im.alpha_composite(q, (int(x - r), int(y - r)))
def finish(src, out):
    os.makedirs(out, exist_ok=True); save = lambda im, n: im.save(f'{out}/{n}.webp', quality=90, method=6); flat_ball().save(f'{out}/ball_fly.webp', quality=92, method=6)
    im = Image.open(f'{src}/balloon.png').convert('RGBA'); save(im.crop(im.getchannel('A').point(lambda a: 255 if a > 40 else 0).getbbox()).resize((300, 366), Image.LANCZOS), 'balloon_fly')
    def tile(name, k, dy=0):
        im = Image.open(f'{src}/{name}.png').convert('RGBA'); b = im.crop(im.getchannel('A').point(lambda a: 255 if a > 20 else 0).getbbox()); s = min(k * 304 / b.height, k * 330 / b.width); b = b.resize((round(b.width * s), round(b.height * s)), Image.LANCZOS); o = Image.new('RGBA', (330, 304)); o.alpha_composite(b, ((330 - b.width) // 2, (304 - b.height) // 2 + dy)); return o
    save(tile('ball', .62), 'ball'); save(tile('balloon', .74), 'balloon'); save(tile('tricks', .80), 'tricks')
    w = tile('wand', .66).rotate(-24, Image.BICUBIC, translate=(-34, 30)); [bubble(w, *q) for q in ((222, 96, 40), (150, 66, 23), (246, 178, 26))]; save(w, 'bubbles')
if __name__ == '__main__': dict(glb=glb, finish=finish)[sys.argv[1]](*sys.argv[2:])
