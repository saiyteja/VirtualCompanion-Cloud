"""Small 3D pictures for the kinds of apps and for the user's own ideas, made with the tools of b13_pictures.py.
  b14_pictures.py DIR [NAME ...]      renders DIR/NAME.png (see-through, square)
  b14_pictures.py finish DIR OUT      cuts them out and makes the .webp files for the app"""
import sys, os, math
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import b13_pictures as b
from b13_pictures import mat, ball, box, lathe, tube, shape, heart, star_line

def play(m, at, k=.4, depth=.06): shape(m, [(-.62 * k, -.9 * k), (-.62 * k, .9 * k), (.95 * k, 0)], depth, at, bevel=.1)
def far(r):
    "the camera steps back so that all is seen"
    for x in (-r, r): ball(mat('ffffff'), (x, 0, 0), .001)
def soft_heart(m, at, k, depth, rot=(0, 0, 0)):
    h = heart(); n, rows, v = len(h), 24, []
    for j in range(rows + 1):
        a = math.pi * (j / rows - .5); q = max(.0, math.cos(a)) ** .55
        v += [(x * q * k, depth * math.sin(a), (z * q + .12 * (1 - q)) * k) for x, z in h]
    f = [(j * n + i, j * n + (i + 1) % n, (j + 1) * n + (i + 1) % n, (j + 1) * n + i) for j in range(rows) for i in range(n)]
    me = b.bpy.data.meshes.new('heart'); me.from_pydata(v, [], f); me.update(); o = b.bpy.data.objects.new('heart', me); b.bpy.context.collection.objects.link(o); return b.done(b.smooth(o), m, at, rot)
def phone(screen):
    box(mat('3a4170'), (0, 0, 0), (1.5, .3, 2.7), .14); box(mat(screen, .3, glow=.1), (0, -.13, 0), (1.3, .1, 2.44), .045); box(mat('3a4170'), (0, -.19, 1.06), (.4, .03, .1), .014)
def social():
    phone('ffffff'); box(mat('d9e1ff', .5), (0, -.2, .55), (1.02, .05, .62), .02); box(mat('ffe0ea', .5), (0, -.2, -.62), (1.02, .05, .8), .02)
    soft_heart(mat('ff4f79', .25), (.56, -.5, -.25), .72, .3, (0, 8, 0)); ball(mat('4c8dff', .3), (-.72, -.4, .82), .34, (1, .7, 1)); tube(mat('ffffff'), [(-.88, -.66, .82), (-.56, -.66, .82)], .05)
def short():
    phone('8d6bf2'); play(mat('ffffff', .25), (-.06, -.3, .2), .36)
    for z, c in ((-.45, 'ff6fa8'), (-.85, 'ffd35a')): ball(mat(c, .3), (.48, -.26, z), .13, (1, .6, 1))
    tube(mat('d9ccff', .5), [(-.5, -.2, -.72), (.1, -.2, -.72)], .05); tube(mat('d9ccff', .5), [(-.5, -.2, -.95), (-.1, -.2, -.95)], .05)
def video():
    box(mat('ff5148', .28), (0, 0, .1), (2.7, .5, 1.9), .24); play(mat('ffffff', .25), (0, -.36, .1), .62)
    tube(mat('ffd9d4', .5), [(-1.15, -.02, -1.15), (1.15, -.02, -1.15)], .085); tube(mat('ff5148', .28), [(-1.15, -.06, -1.15), (-.1, -.06, -1.15)], .1); ball(mat('ffffff', .25), (-.1, -.1, -1.15), .2)
def games():
    far(2.5)
    m = mat('5b6ef5', .3)
    for s in (-1, 1): ball(m, (s * .92, 0, -.12), .78, (1, .62, 1)); ball(m, (s * 1.16, 0, -.62), .5, (.8, .8, 1.25), (0, -s * 18, 0))
    box(m, (0, 0, .1), (1.9, .86, 1.0), .36); k = mat('ffffff', .3)
    box(k, (-.92, -.48, .06), (.66, .16, .21), .07); box(k, (-.92, -.48, .06), (.21, .16, .66), .07)
    for x, z, c in ((.92, .3, 'ffd35a'), (1.17, .05, 'ff5d6e'), (.67, .05, '58d68d'), (.92, -.2, '5cc8ff')): ball(mat(c, .2), (x, -.47, z), .135, (1, .6, 1))
    for s in (-1, 1): lathe(mat('2f3768'), [(0, 0), (.27, 0), (.3, .1), (.24, .2), (0, .17)], (s * .36, -.36, -.3), (78, 0, 0))
    ball(mat('dfe5ff', .3), (0, -.43, .28), .09, (1.6, .5, .8))
def shopping():
    shape(mat('ff8a3d', .4), [(-.95, -1.1), (.95, -1.1), (1.08, .62), (-1.08, .62)], .42, bevel=.12); shape(mat('ffb573', .4), [(-1.06, .42), (1.06, .42), (1.08, .62), (-1.08, .62)], .44, bevel=.13)
    for y in (-.35, .35): tube(mat('fff3e4'), [(-.5, y, .55), (-.48, y, 1.1), (0, y, 1.45), (.48, y, 1.1), (.5, y, .55)], .075)
    shape(mat('ffffff', .3), [(x * .46, z * .46) for x, z in star_line()], .05, (0, -.6, -.3), bevel=.06)
def news():
    w = mat('fffdf6', .6); box(w, (0, 0, 0), (2.2, .26, 2.7), .07); box(mat('e6e9f6', .6), (.16, .2, -.1), (2.2, .2, 2.7), .07); k = mat('8a93bd', .6)
    box(mat('3b55e0', .4), (0, -.14, 1.02), (1.8, .07, .36), .03); box(mat('5cc8ff', .4), (-.44, -.14, .22), (.92, .07, .82), .03); ball(mat('ffd35a', .4), (-.2, -.17, .38), .15, (1, .3, 1)); shape(mat('63cd70', .5), [(-.36, -.2), (-.05, .18), (.2, -.02), (.42, .14), (.42, -.2)], .01, (-.46, -.18, .05), bevel=.01)
    for i, (x, L) in enumerate(((.56, .3), (.56, .3), (.56, .22), (0, .84), (0, .84), (-.2, .62))): z = (.5, .22, -.06, -.48, -.76, -1.04)[i]; tube(k, [(x - L, -.15, z), (x + L, -.15, z)], .05)
def movies():
    far(2.3)
    r, w = mat('ff4d4d', .45), mat('fff8ee', .45); n = 14
    for i in range(n):
        t = 2 * math.pi * i / n; q = math.pi / n; v = []
        for z, R in ((-1.25, .66), (.45, .98)): v += [(R * math.cos(t - q), R * math.sin(t - q), z), (R * 1.03 * math.cos(t), R * 1.03 * math.sin(t), z), (R * math.cos(t + q), R * math.sin(t + q), z)]
        me = b.bpy.data.meshes.new('s'); me.from_pydata(v, [], [(0, 1, 4, 3), (1, 2, 5, 4)]); me.update(); o = b.bpy.data.objects.new('s', me); b.bpy.context.collection.objects.link(o); b.done(o, r if i % 2 else w)
    lathe(w, [(.94, .4), (1.05, .42), (1.06, .54), (.94, .54)], soft=1)
    import random; g = random.Random(4); c = (mat('fff0c2', .6), mat('ffe08a', .6), mat('fff8e2', .6))
    for ring, k, z in ((.0, 1, 1.06), (.42, 6, .9), (.78, 11, .62)):
        for i in range(k):
            a = 2 * math.pi * i / k + ring; x, y = ring * math.cos(a), ring * math.sin(a)
            for j in range(4): ball(c[(i + j) % 3], (x + g.uniform(-.14, .14), y + g.uniform(-.14, .14), z + g.uniform(-.1, .12)), g.uniform(.15, .21))
def sport():
    ball(mat('d8332f', .22), (0, 0, 0), 1.2); m = mat('fff3e4', .6)
    for s in (-.09, .09): tube(m, [(1.2 * math.cos(t), s * 2, 1.2 * math.sin(t)) for t in (2 * math.pi * i / 24 for i in range(25))], .028)
    for i in range(44): t = 2 * math.pi * i / 44; tube(m, [(1.215 * math.cos(t), -.11, 1.215 * math.sin(t)), (1.215 * math.cos(t), .11, 1.215 * math.sin(t))], .022)
def music():
    m = mat('ff5fa2', .28)
    for x, z in ((-.72, -.95), (.78, -.68)): ball(m, (x, 0, z), .46, (1.12, .8, .86), (0, -18, 0))
    tube(m, [(-.32, 0, -.9), (-.32, 0, 1.0)], .12); tube(m, [(1.18, 0, -.62), (1.18, 0, 1.28)], .12); shape(m, [(-.34, .68), (1.2, .96), (1.2, 1.34), (-.34, 1.06)], .1, bevel=.07)
def book():
    box(mat('18a58b', .4), (0, 0, 0), (1.9, .62, 2.5), .12); box(mat('fffaf0', .7), (.1, -.0, -.03), (1.86, .44, 2.36), .03); box(mat('18a58b', .4), (0, -.27, 0), (1.9, .12, 2.5), .05); box(mat('0f7f6b', .4), (-.78, -.3, 0), (.24, .12, 2.5), .05)
    shape(mat('ffd35a', .3), [(x * .42, z * .42) for x, z in star_line()], .03, (.16, -.37, .34), bevel=.05); tube(mat('c9f3e8', .5), [(-.24, -.35, -.5), (.56, -.35, -.5)], .05); tube(mat('ff5d6e', .5), [(.55, .05, 1.2), (.55, .0, 1.5), (.62, .0, 1.62)], .07)
def love(): soft_heart(mat('ff4f79', .2), (0, 0, 0), 1.3, .62); far(1.6)
def bulb():
    lathe(mat('ffd84a', .16, glow=.25), [(0, 1.42), (.5, 1.36), (.98, .9), (1.02, .38), (.72, -.16), (.46, -.52), (.42, -.72), (0, -.72)], soft=3); g = mat('a9b2d6', .3)
    for i, z in enumerate((-.78, -.98, -1.18)): lathe(g, [(0, z - .1), (.42 - .03 * i, z - .1), (.48 - .03 * i, z), (.42 - .03 * i, z + .1), (0, z + .1)])
    ball(mat('59628f'), (0, 0, -1.34), .24, (1, 1, .6)); tube(mat('ff8a3d', .4), [(-.3, -.86, .1), (-.16, -.98, .5), (0, -1.0, .2), (.16, -.98, .5), (.3, -.86, .1)], .05); ball(mat('fffbe0', .1), (-.5, -.66, .95), .16, (1, .5, 1.3), (0, 30, 0))
    for a in (-62, -31, 31, 62): t = math.radians(a); tube(mat('ffb52e', .4), [(1.35 * math.sin(t), 0, .55 + 1.3 * math.cos(t)), (1.62 * math.sin(t), 0, .55 + 1.58 * math.cos(t))], .075)
b.PICTURES = PICTURES = dict(social=(social, 8, 20), short=(short, 8, -20), video=(video, 8, 18), games=(games, 16, -14), shopping=(shopping, 10, 24), news=(news, 8, -20), movies=(movies, 20, 0), sport=(sport, 18, 34), music=(music, 6, 14), book=(book, 10, 22), love=(love, 6, -16), bulb=(bulb, 4, 8))

if __name__ == '__main__':
    if sys.argv[1] == 'finish': b.finish(*sys.argv[2:])
    else:
        import bpy
        b.bpy = bpy
        for n in sys.argv[2:] or PICTURES: b.render(n, sys.argv[1])
