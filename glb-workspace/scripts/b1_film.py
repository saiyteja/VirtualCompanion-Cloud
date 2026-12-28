"""Puts the monkey on a phone screen.  b1_film.py OUT_DIR fps scale samples part parts [t0 t1]   writes one picture per frame"""
import sys, os, math
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont
import b1_monkey as M, b1_moves as V
out, fps, U, spp, part, parts = sys.argv[1], int(sys.argv[2]), int(sys.argv[3]), int(sys.argv[4]), int(sys.argv[5]), int(sys.argv[6]); t0, t1 = (float(sys.argv[7]), float(sys.argv[8])) if len(sys.argv) > 8 else (0, V.END)
VIEW, MX, MY = 2.1, .16, .14; PW, PH = round((V.W + 2 * MX) * U / 2) * 2, round((V.TOP + 2 * MY) * U / 2) * 2; os.makedirs(out, exist_ok=True)
X = lambda x: (MX + x) * U
Z = lambda z: PH - (MY + z) * U - .03 * U
def backdrop():
    k = 2; w, h = PW * k, PH * k; u = U * k; y = np.linspace(0, 1, h)[:, None, None]; c = lambda s: np.array([int(s[i:i + 2], 16) for i in (0, 2, 4)], float); im = Image.fromarray((c('fdf0dc') * (1 - y) + c('b9dfe6') * y).repeat(w, 1).astype(np.uint8)); d = ImageDraw.Draw(im)
    for cx, cy, rr, col in ((.75, .50, .46, 'fff7df'), (.15, 1.06, .62, '8fd0bf'), (.85, 1.10, .60, '6dbcae'), (.40, 1.17, .56, '4aa79c')): d.ellipse([cx * w - rr * w, cy * h - rr * w, cx * w + rr * w, cy * h + rr * w], fill='#' + col)
    d.rounded_rectangle([(MX + .10) * u, h - (MY + .62) * u, w - (MX + .10) * u, h - (MY + .13) * u], .16 * u, fill='#8fcabf')
    for r_, y0, cols in ((0, h - (MY + .555) * u, ('f28b66', 'f3bd4e', '6f86e8', '4b5563')), (1, (MY + 1.45) * u, ('5aa9e6', 'ef7f9a', '64bf8a', 'f3bd4e'))):
        for i, q in enumerate(cols): x0 = (MX + .24 + i * (V.W - .84) / 3) * u; d.rounded_rectangle([x0, y0, x0 + .36 * u, y0 + .36 * u], .09 * u, fill='#' + q); d.ellipse([x0 + .11 * u, y0 + .11 * u, x0 + .25 * u, y0 + .25 * u], outline='white', width=int(.022 * u))
    f = lambda s: ImageFont.load_default(size=int(s * u)); d.text((w / 2, (MY + .72) * u), '10:24', fill='#35505a', font=f(.42), anchor='mm'); fr = Image.new('L', (w, h), 255); g = ImageDraw.Draw(fr); g.rounded_rectangle([MX * u, MY * u, w - MX * u, h - MY * u], .24 * u, fill=0)
    b = Image.new('RGB', (w, h), '#efe7dd'); e = ImageDraw.Draw(b); e.rounded_rectangle([(MX - .055) * u, (MY - .055) * u, w - (MX - .055) * u, h - (MY - .055) * u], .29 * u, fill='#1c2127'); return im.resize((PW, PH), 1), b.resize((PW, PH), 1), fr.resize((PW, PH), 1)
def star(d, x, y, r, sq, a): p = [(x + math.cos(-math.pi / 2 + i * math.pi / 5 + a) * (r if i % 2 == 0 else r * .47) * sq, y + math.sin(-math.pi / 2 + i * math.pi / 5 + a) * (r if i % 2 == 0 else r * .47)) for i in range(10)]; d.polygon(p, fill=(255, 209, 58, 255), outline=(232, 160, 20, 255))
def puff(L, x, z, r, a): d = ImageDraw.Draw(L); d.ellipse([X(x) - r * U, Z(z) - r * U, X(x) + r * U, Z(z) + r * U], fill=(255, 250, 240, int(a)))
STEPS = [(t, ) for t in np.arange(0, V.STOP, 1 / 120) if math.floor((V.walk_x(t) - V.XE) / V.STRIDE * 2) != math.floor((V.walk_x(t - 1 / 120) - V.XE) / V.STRIDE * 2)]
def effects(t, fr, front):
    L = Image.new('RGBA', (PW, PH), (255, 250, 240, 0)); d = ImageDraw.Draw(L)
    if not front:
        for (s,) in STEPS:
            u = (t - s) / .34
            if 0 <= u < 1:
                for j in range(3): puff(L, V.walk_x(s) + .11 - .10 * u - .05 * j, .025 + .035 * u * (j + 1) * .6, .022 + .032 * u - .004 * j, 150 * (1 - u))
        u = t - V.FALL
        if .22 < u < V.LAND - V.FALL + .12:
            p = fr['p']['pos']; f = min(1, (u - .22) / .2) * (1 - max(0, (u - 1.0) / .12)); 
            for j in range(8): x = p[0] - .38 + .11 * j; q = .42 + .16 * ((j * 7) % 5) / 5; d.line([X(x), Z(p[2] + .55 + q * .5), X(x), Z(p[2] + .55 + q * .5 + .5 * f)], fill=(255, 255, 255, int(150 * f)), width=max(1, U // 90))
    u = (t - V.LAND) / 1.0
    if 0 <= u < 1 :
        for j in range(12):
            s = 1 if j % 2 else -1; e = 1 - (1 - u) ** 2.6; far = .22 + e * (.30 + .045 * (j // 2) * 1.5); back = (j % 3 == 0)
            if back != front: puff(L, V.XF + s * far, .05 + .04 * ((j * 5) % 4) / 2 + .07 * u, (.050 + .085 * e) * (1 - .05 * (j // 2)), 215 * (1 - u) ** 1.3)
        L = L.filter(ImageFilter.GaussianBlur(U * .010 + U * .02 * u)); d = ImageDraw.Draw(L)
    if front and V.BONK <= t < V.BONK + .3:
        u = (t - V.BONK) / .3; c = X(fr['H'][M.IX['head']][0] - .02), Z(V.TOP - .06)
        for a in (-160, -140, -120, -35, -15): a = math.radians(a + 0); r1, r2 = (.26 + .16 * u) * U, (.26 + .30 * min(1, u * 2)) * U; d.line([c[0] + math.cos(a) * r1, c[1] - math.sin(a) * r1 * .7, c[0] + math.cos(a) * r2, c[1] - math.sin(a) * r2 * .7], fill=(255, 255, 255, int(255 * (1 - u))), width=max(2, U // 40))
    if V.LAND + .22 < t < V.WAKE + .02:
        g = min(1, (t - V.LAND - .22) / .25, (V.WAKE + .02 - t) / .12); Rh, h = fr['R'][M.IX['head']], fr['H'][M.IX['head']]; c = h + Rh @ np.array([0, 0, .46])
        for j in range(6):
            a = t * 4.4 + j * math.pi / 3; y = math.sin(a)
            if (y > 0) == front: star(d, X(c[0] + .27 * math.cos(a) * g), Z(c[2] - .055 * y), .055 * U * g * (1 + .16 * y), .35 + .65 * abs(math.cos(t * 3 + j)), .2 * math.sin(t * 5 + j))
    return L
if __name__ == '__main__':
    from b1_render import Studio
    D = M.build(); F = [f for f in V.perform(fps) if t0 <= f['t'] < t1]; s = Studio(D, round(VIEW * U), VIEW, spp); s.sc.render.threads_mode = 'FIXED'; s.sc.render.threads = max(1, 4 // parts); scr, bez, fm = backdrop()
    for i, f in enumerate(F):
        if i % parts != part: continue
        fr = f; c = fr['p']['pos'] + np.array([-.12, 0, .22]); c = np.round(c * U) / U; v = V.skin(D, fr); tmp = f'{out}/_{part}.png'; s.shoot(tmp, v, centre=(c[0], 0, c[2]), up=0); m = Image.open(tmp).convert('RGBA'); im = scr.convert('RGBA'); t = fr['t']; at = (round(X(c[0]) - m.width / 2), round(Z(c[2]) - m.height / 2))
        sh = Image.new('RGBA', (PW, PH)); low = v[:, 2].min(); k = max(0, 1 - max(0, low) / .9); x = fr['p']['pos'][0]; ImageDraw.Draw(sh).ellipse([X(x) - .24 * U * (1.2 - .3 * k), Z(.012) - .035 * U, X(x) + .24 * U * (1.2 - .3 * k), Z(.012) + .03 * U], fill=(20, 60, 60, int(125 * k * k))); im.alpha_composite(sh.filter(ImageFilter.GaussianBlur(U * .022)))
        im.alpha_composite(effects(t, fr, False)); al = m.getchannel('A').filter(ImageFilter.GaussianBlur(U * .03)).point(lambda q: int(q * .26)); ds = Image.new('RGBA', (PW, PH)); ds.paste(Image.composite(Image.new('RGBA', m.size, (20, 50, 70, 255)), Image.new('RGBA', m.size, (20, 50, 70, 0)), al), (at[0] - round(.02 * U), at[1] + round(.04 * U))); im.alpha_composite(ds)
        ml = Image.new('RGBA', (PW, PH)); ml.paste(m, at); im.alpha_composite(ml); im.alpha_composite(effects(t, fr, True)); r = im.convert('RGB'); r.paste(bez, (0, 0), fm); r.save(f'{out}/f{round(t * fps):05d}.png', compress_level=1)
    os.path.exists(f'{out}/_{part}.png') and os.remove(f'{out}/_{part}.png')
