"""Small 3D pictures for what the monkey says about the screen time, in the same toy look as the food and the toys.
  b13_pictures.py DIR [NAME ...]      renders DIR/NAME.png (see-through, square)
  b13_pictures.py finish DIR OUT      cuts them out and makes the .webp files for the app"""
import sys, os, math
SIZE, FINAL = 512, 288
def finish(src, out):
    from PIL import Image
    os.makedirs(out, exist_ok=True)
    for n in PICTURES:
        im = Image.open(f'{src}/{n}.png').convert('RGBA'); b = im.crop(im.getchannel('A').point(lambda a: 255 if a > 12 else 0).getbbox()); k = (FINAL - 8) / max(b.size)
        b = b.resize((round(b.width * k), round(b.height * k)), Image.LANCZOS); o = Image.new('RGBA', (FINAL, FINAL)); o.alpha_composite(b, ((FINAL - b.width) // 2, (FINAL - b.height) // 2)); o.save(f'{out}/{n}.webp', quality=90, method=6)

def lin(h): return tuple(((c / 12.92) if c <= .04045 else ((c + .055) / 1.055) ** 2.4) for c in (int(h[i:i + 2], 16) / 255 for i in (0, 2, 4)))
def mat(h, rough=.34, alpha=1., glow=0.):
    m = bpy.data.materials.new(h); m.use_nodes = True; p = m.node_tree.nodes['Principled BSDF']; I = p.inputs
    I['Base Color'].default_value = (*lin(h), 1); I['Roughness'].default_value = rough; I['Coat Weight'].default_value = .25; I['Coat Roughness'].default_value = .2; I['Alpha'].default_value = alpha
    I['Subsurface Weight'].default_value = .12 if alpha == 1 else 0; I['Subsurface Scale'].default_value = .08
    if glow: I['Emission Color'].default_value = (*lin(h), 1); I['Emission Strength'].default_value = glow
    return m
def done(o, m, at=(0, 0, 0), rot=(0, 0, 0), scale=(1, 1, 1)):
    o.data.materials.clear(); o.data.materials.append(m if not isinstance(m, str) else mat(m)); o.location = at; o.rotation_euler = [math.radians(a) for a in rot]; o.scale = scale; return o
def smooth(o):
    for p in o.data.polygons: p.use_smooth = True
    return o
def ball(m, at, r=1., scale=(1, 1, 1), rot=(0, 0, 0)):
    bpy.ops.mesh.primitive_uv_sphere_add(segments=64, ring_count=32, radius=r); return done(smooth(bpy.context.object), m, at, rot, scale)
def box(m, at, size, r=.1, rot=(0, 0, 0)):
    bpy.ops.mesh.primitive_cube_add(size=1); o = bpy.context.object; o.scale = size; bpy.ops.object.transform_apply(scale=True); b = o.modifiers.new('b', 'BEVEL'); b.width = r; b.segments = 10; return done(smooth(o), m, at, rot)
def lathe(m, pts, at=(0, 0, 0), rot=(0, 0, 0), n=96, soft=2, scale=(1, 1, 1)):
    """turns the line of (radius, height) around; the corners are rounded"""
    for _ in range(soft):
        q = [pts[0]]
        for a, b in zip(pts, pts[1:]): q += [(a[0] * .75 + b[0] * .25, a[1] * .75 + b[1] * .25), (a[0] * .25 + b[0] * .75, a[1] * .25 + b[1] * .75)]
        pts = q + [pts[-1]]
    v = [(r * math.cos(2 * math.pi * i / n), r * math.sin(2 * math.pi * i / n), z) for r, z in pts for i in range(n)]
    f = [(j * n + i, j * n + (i + 1) % n, (j + 1) * n + (i + 1) % n, (j + 1) * n + i) for j in range(len(pts) - 1) for i in range(n)]
    me = bpy.data.meshes.new('lathe'); me.from_pydata(v, [], f); me.update(); o = bpy.data.objects.new('lathe', me); bpy.context.collection.objects.link(o); return done(smooth(o), m, at, rot, scale)
def tube(m, pts, r, at=(0, 0, 0), rot=(0, 0, 0), radii=None, flat=None):
    c = bpy.data.curves.new('tube', 'CURVE'); c.dimensions = '3D'; c.bevel_depth = r; c.bevel_resolution = 8; c.resolution_u = 16; c.use_fill_caps = True; s = c.splines.new('BEZIER'); s.bezier_points.add(len(pts) - 1)
    for i, (b, p) in enumerate(zip(s.bezier_points, pts)): b.co = p; b.handle_left_type = b.handle_right_type = 'AUTO'; b.radius = radii[i] if radii else 1
    o = bpy.data.objects.new('tube', c); bpy.context.collection.objects.link(o); done(o, m, at, rot)
    if not radii:
        from mathutils import Euler, Vector
        e = Euler(o.rotation_euler).to_matrix()
        for p in (pts[0], pts[-1]): ball(m, tuple(Vector(at) + e @ Vector(p)), r)
    return o
def shape(m, outline, depth, at=(0, 0, 0), rot=(0, 0, 0), bevel=.08):
    """a flat form with round edges, standing in x and z"""
    c = bpy.data.curves.new('shape', 'CURVE'); c.dimensions = '2D'; c.fill_mode = 'BOTH'; c.extrude = depth; c.bevel_depth = bevel; c.bevel_resolution = 8; s = c.splines.new('POLY'); s.points.add(len(outline) - 1); s.use_cyclic_u = True
    for p, (x, y) in zip(s.points, outline): p.co = (x, y, 0, 1)
    o = bpy.data.objects.new('shape', c); bpy.context.collection.objects.link(o); return done(o, m, at, (rot[0] + 90, rot[1], rot[2]))
def star_line(n=5, r=1., k=.52, turns=6):
    p = [(r * (1 if i % 2 == 0 else k) * math.sin(math.pi * i / n), r * (1 if i % 2 == 0 else k) * math.cos(math.pi * i / n)) for i in range(2 * n)]
    for _ in range(3): p = [q for a, b in zip(p, p[1:] + p[:1]) for q in ((a[0] * .8 + b[0] * .2, a[1] * .8 + b[1] * .2), (a[0] * .2 + b[0] * .8, a[1] * .2 + b[1] * .8))]
    return p

def water():
    lathe(mat('39a9f7', .15), [(0, -1.02), (.62, -1.02), (.66, -.95), (.80, .42), (.80, .46), (0, .46)], soft=1); lathe(mat('a9defc', .1), [(0, .47), (.785, .47), (.79, .44)], soft=0)
    lathe(mat('d9f1ff', .08, .34), [(0, -1.2), (.66, -1.2), (.74, -1.1), (.97, 1.12), (.95, 1.2), (.90, 1.14), (.70, -1.0), (0, -1.05)], soft=2)
    for x, y, z, r in ((-.3, -.72, -.5, .09), (.1, -.74, -.1, .07), (.34, -.66, -.62, .06)): ball(mat('d8f2ff', .1), (x, y, z), r)
    tube(mat('ff6f91'), [(.15, .1, .1), (.42, .1, 1.3), (.5, .1, 1.62), (.85, .05, 1.78)], .09)
def tea():
    c = mat('ff8a5c'); lathe(c, [(0, -.86), (.62, -.86), (.88, -.62), (1.0, .1), (1.0, .72), (.94, .78), (.88, .72), (.88, .5)]); lathe(mat('9a4f24', .12), [(0, .52), (.89, .52)], soft=0)
    tube(c, [(.9, 0, .45), (1.42, 0, .42), (1.5, 0, -.1), (1.2, 0, -.42), (.84, 0, -.38)], .135); lathe(mat('fff3e4'), [(0, -1.02), (.9, -1.02), (1.5, -.86), (1.52, -.8), (.9, -.9), (0, -.9)])
    shape('ffe1c9', [(x * .30, z * .30) for x, z in heart()], .05, (-.12, -.97, .02), (-4, 0, -6), .0)
    for x, h, k in ((-.34, 1.0, 1), (.06, 1.22, -1), (.44, .96, 1)): tube(mat('ffffff', .5, .92), [(x, 0, h - .05), (x + .13 * k, 0, h + .22), (x - .11 * k, 0, h + .5), (x + .05 * k, 0, h + .78)], .075, radii=(.5, 1, .9, .12))
def heart(): return [(math.sin(t) ** 3 * 1.0, (13 * math.cos(t) - 5 * math.cos(2 * t) - 2 * math.cos(3 * t) - math.cos(4 * t)) / 15) for t in (2 * math.pi * i / 60 for i in range(60))]
def moon():
    k = 14; arc = [math.radians(52 + 262 * i / k) for i in range(k + 1)]; fat = [.16 + .84 * math.sin(math.pi * i / k) ** .8 for i in range(k + 1)]; m = mat('ffd35a', .35)
    line = [((1.15 - .36 * f) * math.cos(t), 0, (1.15 - .36 * f) * math.sin(t)) for t, f in zip(arc, fat)]; tube(m, line, .36, radii=fat)
    for q in (line[0], line[-1]): ball(m, q, .36 * .16)
    for x, z, r in ((-.75, -.95, .36), (-.25, -.8, .5), (.35, -.88, .42), (.82, -1.0, .3)): ball(mat('f3f6ff', .6), (x, -.35, z), r)
    box(mat('f3f6ff', .6), (.03, -.35, -1.1), (2.1, .5, .36), .17); shape(mat('fff0b0', .4), [(x * .30, z * .30) for x, z in star_line()], .03, (.72, -.1, .75), (0, 12, 0), .05); shape(mat('fff0b0', .4), [(x * .17, z * .17) for x, z in star_line()], .03, (.32, -.1, .18), (0, -10, 0), .04)
def window():
    box(mat('8fd8ff', .5, glow=.15), (0, .12, .1), (1.7, .08, 2.0), .03); ball(mat('ffd34d', glow=.1), (.36, .06, .55), .3, (1, .3, 1)); shape(mat('7ed36b', .6), [(-.84, -.95), (-.84, -.38), (-.6, -.24), (-.35, -.24), (-.1, -.36), (.2, -.62), (.45, -.95)], .02, (0, .05, 0), bevel=.01); shape(mat('5fc060', .6), [(-.5, -.95), (-.1, -.62), (.25, -.44), (.55, -.40), (.84, -.48), (.84, -.95)], .02, (0, .0, 0), bevel=.01)
    for x, r in ((-.55, .16), (-.34, .22), (-.1, .15)): ball(mat('ffffff', .6), (x, .0, .52), r, (1, .4, 1))
    f = mat('fff8ee'); [box(f, *q) for q in (((-.92, 0, .1), (.22, .3, 2.3), .08), ((.92, 0, .1), (.22, .3, 2.3), .08), ((0, 0, 1.16), (2.06, .3, .22), .08), ((0, 0, .1), (.13, .2, 2.1), .05), ((0, 0, .16), (1.8, .2, .13), .05))]; box(mat('ffb26b'), (0, -.14, -1.08), (2.4, .62, .24), .1)
    lathe(mat('ff7d6b'), [(0, -.2), (.17, -.2), (.24, .1), (.24, .14), (0, .14)], (.62, -.22, -.78), soft=1)
    for a in (-38, 0, 38): ball(mat('3fae5a'), (.62 + .17 * math.sin(math.radians(a)), -.22, -.5 + .1 * math.cos(math.radians(a))), .2, (.42, .42, 1), (0, a, 0))
def shoe(at=(0, 0, 0)):
    from mathutils import Vector
    e = bpy.data.objects.new('shoe', None); bpy.context.collection.objects.link(e); before = set(bpy.data.objects)
    def blob(m, parts):
        d = bpy.data.metaballs.new('blob'); d.resolution = d.render_resolution = .05; d.threshold = .3; o = bpy.data.objects.new('blob', d); bpy.context.collection.objects.link(o); d.materials.append(mat(m))
        for p, s in parts: q = d.elements.new(type='ELLIPSOID'); q.co = p; q.size_x, q.size_y, q.size_z = s; q.radius = 1.25
        return o
    blob('ff5a4e', [((-.72, 0, -.12), (.50, .46, .52)), ((-.78, 0, .28), (.40, .40, .5)), ((-.25, 0, -.18), (.62, .46, .5)), ((.35, 0, -.32), (.62, .46, .36)), ((.78, 0, -.38), (.5, .46, .30))])
    for c, z, h, k in (('ffffff', -.62, .05, 1.), ('ffc24a', -.80, .015, .97)):
        o = [(1.36 * k * abs(math.cos(t)) ** .7 * math.copysign(1, math.cos(t)) + .04, (.50 + .05 * math.cos(t)) * k * abs(math.sin(t)) ** .8 * math.copysign(1, math.sin(t))) for t in (2 * math.pi * i / 80 for i in range(80))]; shape(mat(c), o, h, (0, 0, z), (-90, 0, 0), .06)
    lathe(mat('ffe3dc'), [(.38, -.05), (.44, .04), (.36, .1), (.28, .02)], (-.66, 0, .62), (0, 16, 0), scale=(1.15, 1, 1)); lathe(mat('7c2b2b', .7), [(0, .0), (.34, .0)], (-.66, 0, .63), (0, 16, 0), soft=0, scale=(1.15, 1, 1))
    for i in range(3): tube(mat('ffffff'), [(-.02 + .25 * i, -.33 + .02 * i, .24 - .17 * i), (.02 + .25 * i, 0, .40 - .17 * i), (-.02 + .25 * i, .33 - .02 * i, .24 - .17 * i)], .065)
    shape(mat('ffffff'), [(x * .17, z * .17) for x, z in star_line()], .02, (-.62, -.46, .12), (-6, 0, 0), .04)
    for o in set(bpy.data.objects) - before - {e}:
        if o.parent is None: o.parent = e
    e.location = at; e.rotation_euler = (0, math.radians(-8), math.radians(-14)); return e
def walk(): shoe()
def eyes():
    p = [(x, .58 * (abs(1 - abs(x / 1.3) ** 2.6)) ** (1 / 2.2)) for x in (1.3 * math.cos(math.pi * i / 60) for i in range(61))]; low = [(x, -.62 * (abs(1 - abs(x / 1.3) ** 2.6)) ** (1 / 2.2) + .30 * math.exp(-(x / .26) ** 2)) for x in (-1.3 * math.cos(math.pi * i / 60) for i in range(1, 60))]
    shape(mat('8d6bf2', .55), p + low, .1, (0, 0, 0), bevel=.14)
    for s in (-1, 1):
        tube(mat('ffffff', .5), [(s * .62 + .36 * math.cos(a), -.27, .06 - .26 * math.sin(a)) for a in (math.pi * i / 6 for i in range(7))], .055)
        for a in (.45, 1.57 / 1 , 2.69): c, d = math.cos(a), math.sin(a); tube(mat('ffffff', .5), [(s * .62 + .36 * c, -.27, .06 - .26 * d), (s * .62 + .50 * c, -.27, .06 - .44 * d)], .045)
        tube(mat('c9b6ff', .6), [(s * 1.34, .06, .05), (s * 1.62, .34, .12), (s * 1.66, .7, .14)], .11)
    for x, z, r in ((.86, .98, .20), (1.24, 1.32, .30)): letter_z(x, z, r)
def letter_z(x, z, r): m = mat('ffd35a', .4); tube(m, [(x - r, -.1, z + r), (x + r, -.1, z + r)], r * .24); tube(m, [(x + r, -.1, z + r), (x - r, -.1, z - r)], r * .24); tube(m, [(x - r, -.1, z - r), (x + r, -.1, z - r)], r * .24)
def plant():
    lathe(mat('ff9d5c'), [(0, -1.25), (.5, -1.25), (.56, -1.2), (.72, -.42), (0, -.42)], soft=1); lathe(mat('ffb47d'), [(0, -.52), (.8, -.52), (.84, -.46), (.84, -.24), (.8, -.18), (.68, -.2), (.66, -.3)]); lathe(mat('6b4028', .9), [(0, -.28), (.7, -.28)], soft=0)
    for a, l, w, c, y in ((-46, 1.25, .36, '48b85e', .1), (44, 1.3, .36, '48b85e', .1), (-18, 1.6, .38, '63cd70', .0), (20, 1.45, .36, '55c266', -.12), (-70, .8, .27, '7bdc80', -.25), (68, .85, .28, '7bdc80', -.25)):
        t = math.radians(a); ball(mat(c), (math.sin(t) * l * .55, y, -.25 + math.cos(t) * l * .55), 1, (w, .11, l * .52), (0, a, 0)); tube(mat('a8f0a0'), [(math.sin(t) * l * .15, y - .10, -.25 + math.cos(t) * l * .15), (math.sin(t) * l * .55, y - .125, -.25 + math.cos(t) * l * .55), (math.sin(t) * l * .92, y - .09, -.25 + math.cos(t) * l * .92)], .022)
def stretch():
    m = []; turns = 3.3
    for i in range(181): t = i / 180 * turns * 2 * math.pi; r = .16 + .125 * t / (2 * math.pi) * 1.55; m.append((r * math.cos(t), r * math.sin(t)))
    for w, c, y in ((.075, 'ff6fa8', 0), ):
        n = len(m); out, inn = [], []
        for i in range(n): a, b = m[max(0, i - 1)], m[min(n - 1, i + 1)]; dx, dy = b[0] - a[0], b[1] - a[1]; L = math.hypot(dx, dy); out.append((m[i][0] - dy / L * w, m[i][1] + dx / L * w)); inn.append((m[i][0] + dy / L * w, m[i][1] - dx / L * w))
        shape(mat(c, .6), out + inn[::-1], 1.1, (0, 0, 0), bevel=.02)
    R = .16 + .125 * turns * 1.55 + .06
    for y in (-.55, .55): lathe(mat('7a5cf0', .5), [(R, -.1), (R + .05, -.1), (R + .05, .1), (R, .1)], (0, y, 0), (90, 0, 0), soft=1)
def clock():
    c = mat('ff5d5d'); lathe(c, [(0, -.34), (.9, -.34), (1.1, -.2), (1.12, .2), (1.0, .36), (.9, .34), (.88, .2)], rot=(90, 0, 0)); lathe(mat('fffaf0', .4), [(0, .25), (.92, .25)], rot=(90, 0, 0), soft=0)
    k = mat('2c3566')
    for i in range(12): a = math.pi * i / 6; r = .76; q = .05 if i % 3 else .075; ball(k if i % 3 == 0 else mat('a9b2d6'), (r * math.sin(a), -.27, r * math.cos(a)), q, (1, .5, 1))
    tube(k, [(0, -.31, 0), (-.30, -.31, .30)], .062); tube(k, [(0, -.33, 0), (.16, -.33, .58)], .05); ball(mat('ffc24a'), (0, -.35, 0), .1)
    for s in (-1, 1):
        lathe(mat('ffc24a', .25), [(.0, .36), (.2, .33), (.4, .12), (.44, -.04), (.40, -.08), (0, -.06)], (s * .68, 0, 1.06), (0, s * 34, 0)); tube(mat('ffc24a', .25), [(s * .5, 0, .85), (s * .66, 0, 1.06)], .07); tube(c, [(s * .62, 0, -.86), (s * .84, 0, -1.24)], .13)
    tube(k, [(0, 0, 1.0), (0, 0, 1.42)], .055); ball(k, (0, 0, 1.46), .13)
def trophy():
    g = mat('ffc531', .2); lathe(g, [(0, -.35), (.16, -.35), (.5, -.1), (.78, .4), (.84, 1.02), (.9, 1.1), (.84, 1.14), (.76, 1.02), (.7, .5), (0, .1)]); lathe(mat('a8690a', .5), [(0, .86), (.78, .86)], soft=0); lathe(g, [(.0, -.95), (.5, -.95), (.46, -.86), (.17, -.72), (.14, -.3), (0, -.3)]); box(mat('6a4be0'), (0, 0, -1.15), (1.25, 1.1, .42), .12)
    for s in (-1, 1): tube(g, [(s * .74, 0, .92), (s * 1.22, 0, .96), (s * 1.28, 0, .5), (s * .95, 0, .16), (s * .6, 0, .1)], .095)
    shape(mat('fff6d8', .3), [(x * .36, z * .36) for x, z in star_line()], .04, (0, -.80, .55), (-12, 0, 0), .05)
def sand():
    w = mat('7a5cf0'); [lathe(w, [(0, z - .13), (.8, z - .13), (.86, z), (.8, z + .13), (0, z + .13)]) for z in (-1.2, 1.2)]
    for a in (35, 145, 270): x, y = .7 * math.cos(math.radians(a)), .7 * math.sin(math.radians(a)); tube(mat('a48bff'), [(x, y, -1.1), (x, y, 1.1)], .065)
    lathe(mat('dff0ff', .08, .34), [(.56, -1.08), (.62, -.9), (.55, -.5), (.12, -.06), (.12, .06), (.55, .5), (.62, .9), (.56, 1.08)], soft=3)
    s = mat('ffc24a', .7); lathe(s, [(0, .03), (.06, .05), (.40, .44), (.46, .54), (0, .48)], soft=1); lathe(s, [(0, -1.07), (.54, -1.07), (.55, -.85), (.3, -.62), (0, -.42)], soft=2); tube(s, [(0, 0, .1), (0, 0, -.6)], .028)
PICTURES = dict(water=(water, 12, -18), tea=(tea, 20, -20), moon=(moon, 2, 10), window=(window, 6, -24), walk=(walk, 12, 20), eyes=(eyes, 2, -12), plant=(plant, 8, 10), stretch=(stretch, 16, 40), clock=(clock, 4, 16), trophy=(trophy, 10, 16), sand=(sand, 10, 12))

def render(name, out):
    build, up, turn = PICTURES[name]; bpy.ops.wm.read_factory_settings(use_empty=True); sc = bpy.context.scene; build(); from mathutils import Vector
    w = bpy.data.worlds.new('w'); sc.world = w; w.use_nodes = True; w.node_tree.nodes['Background'].inputs[0].default_value = (.86, .92, 1, 1); w.node_tree.nodes['Background'].inputs[1].default_value = .55
    bpy.context.view_layer.update(); dg = bpy.context.evaluated_depsgraph_get(); P = []
    for o in sc.objects:
        if o.type in ('MESH', 'CURVE', 'META'): e = o.evaluated_get(dg); P += [o.matrix_world @ Vector(c) for c in e.bound_box]
    lo, hi = [min(p[i] for p in P) for i in range(3)], [max(p[i] for p in P) for i in range(3)]; mid = Vector([(a + b) / 2 for a, b in zip(lo, hi)]); rad = max((p - mid).length for p in P)
    u, t = math.radians(up), math.radians(turn); d = Vector((math.sin(t) * math.cos(u), -math.cos(t) * math.cos(u), math.sin(u))); cam = bpy.data.objects.new('cam', bpy.data.cameras.new('cam')); cam.data.lens = 100 if name in ('walk', 'water') else 128; cam.location = mid + d * rad * 5.4; cam.rotation_euler = (-d).to_track_quat('-Z', 'Y').to_euler(); sc.collection.objects.link(cam); sc.camera = cam
    q = cam.rotation_euler.to_matrix()
    for (x, y, z), power, size, col in (((-2.2, 3, 3), 430, 3.2, (1, .97, .92)), ((3.4, .6, 2.4), 130, 4, (.85, .92, 1)), ((1.4, 3, -3.4), 300, 2.4, (1, 1, 1))):
        l = bpy.data.lights.new('l', 'AREA'); l.energy = power * (rad / 1.6) ** 2; l.size = size; l.color = col; o = bpy.data.objects.new('l', l); o.location = mid + q @ Vector((x, y, z)) * rad / 1.6 * 1.3; o.rotation_euler = (o.location - mid).to_track_quat('Z', 'Y').to_euler(); sc.collection.objects.link(o)
    sc.render.engine = 'CYCLES'; sc.cycles.samples = 40; sc.cycles.use_denoising = True; sc.cycles.max_bounces = 6; sc.cycles.transparent_max_bounces = 12; sc.render.film_transparent = True; sc.view_settings.view_transform = 'Standard'; sc.render.resolution_x = sc.render.resolution_y = SIZE; sc.render.threads_mode = 'FIXED'; sc.render.threads = 2
    sc.render.image_settings.file_format = 'PNG'; sc.render.image_settings.color_mode = 'RGBA'; sc.render.filepath = f'{out}/{name}.png'; bpy.ops.render.render(write_still=True)
if __name__ == '__main__':
    if sys.argv[1] == 'finish': finish(*sys.argv[2:])
    else:
        import bpy
        for n in sys.argv[2:] or PICTURES: render(n, sys.argv[1])
