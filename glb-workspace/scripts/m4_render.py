# run by m4_make.py --render GROUP[,GROUP]: pictures of the saved rig (Cycles, same studio as before) into views/ poses/ before/ app/ face/ hands/ rig/
from bpy_extras.object_utils import world_to_camera_view
from PIL import Image, ImageDraw, ImageFont
GROUPS = sys.argv[sys.argv.index('--render') + 1].split(','); PART = [int(q) for q in sys.argv[sys.argv.index('--part') + 1].split('/')] if '--part' in sys.argv else (0, 1); count = 0
bpy.ops.wm.open_mainfile(filepath=BLEND); sc = bpy.context.scene; body, rig = bpy.data.objects['Character'], bpy.data.objects['CreatureRig']; col = bpy.data.collections['M3_Character']; ground, light, cam = (bpy.data.objects[n] for n in ('Backdrop', 'LightRig', 'Cam')); PO = rg.poses(US); names = [b.name for b in rig.data.bones]
J = {b.name: dict(parent=b.parent.name if b.parent else None, head=np.array(b.head_local, float), M=np.array(b.matrix_local.to_3x3(), float)) for b in rig.data.bones}; X = co(body.data.shape_keys.key_blocks['Basis'].data).astype(float); rig.hide_render = True
for s in 'LR': rig.pose.bones['forearm_twist.' + s].driver_remove('rotation_euler')
for s in 'LR': rig.pose.bones['forearm_twist.' + s].rotation_mode = 'QUATERNION'
sc.render.engine = 'CYCLES'; sc.cycles.samples = 14; sc.cycles.max_bounces = 3; sc.cycles.use_denoising = True; sc.render.use_persistent_data = True; AIR = ('climb', 'fall', 'fall_flail', 'hang_one_arm', 'climb_high_reach', 'descend')
def camera(tgt, dist, az, el, res): a, e = math.radians(az), math.radians(el); d = Vector((math.sin(a) * math.cos(e), -math.cos(a) * math.cos(e), math.sin(e))); cam.location = Vector(tgt) + d * dist; cam.rotation_euler = d.to_track_quat('Z', 'Y').to_euler(); light.rotation_euler = (0, 0, a); sc.render.resolution_x, sc.render.resolution_y = res
OLD = None; statics = []
def before(p):       # the Milestone 2 test rig on the same model, as plain copies of the meshes
    global OLD
    if OLD is None: Fc = mf.Face(); OLD = mr.weights(dict(v=Fc.v, f=Fc.f, tag=Fc.tag, E=Fc.E, deg=Fc.deg, mirror=Fc.mirror, B=Fc.B))
    oJ, B, W = OLD; Y, G, O = mr.skin(dict(v=X), oJ, B, W, ck.mr_pose(p)); h = np.asarray(oJ['head'][1], float)
    for o in col.objects:
        me = o.data.copy(); q = bpy.data.objects.new('old_' + o.name, me); q.shape_key_clear() if me.shape_keys else None; v = Y if o is body else (co(o.data.shape_keys.key_blocks['Basis'].data if o.data.shape_keys else o.data.vertices) - h) @ G['head'].T + O['head']; q.data.vertices.foreach_set('co', v.astype(F).ravel()); q.data.update(); sc.collection.objects.link(q); statics.append(q)
    return float(Y[:, 2].min())
def shot(path, pose, tgt, dist, az, el=6, res=(640, 640), expr=None, old=False, post=None, free=True):
    global count; count += 1
    if count % PART[1] != PART[0]: return
    t = time.time(); p = PO[pose] if isinstance(pose, str) else pose; os.makedirs(os.path.dirname(f'{OUT}/{path}'), exist_ok=True); col.hide_render = old
    if old: lowest = before(p); dz = 0
    else: G, O = set_pose(rig, J, p, mf.FULL.get(expr, {}) if isinstance(expr, str) else expr, body); rig.location.z = 0; bpy.context.view_layer.update(); lowest = float(evaluated(body)[:, 2].min())
    ground.location.z = lowest - (.07 if pose in AIR else 0); camera(np.array(tgt) + [0, 0, lowest if p.ground and free else 0], dist, az, el, res); sc.render.filepath = f'{OUT}/{path}.png'; bpy.ops.render.render(write_still=True)
    if post: post(f'{OUT}/{path}.png', G, O)
    while statics: q = statics.pop(); m = q.data; bpy.data.objects.remove(q); bpy.data.meshes.remove(m)
    print(path, f'{time.time() - t:.0f}s', flush=True)
def bones_on(path, G, O):      # draws the skeleton over the picture
    im = Image.open(path).convert('RGB'); w, h = im.size; k = 2; im = im.resize((w * k, h * k), Image.LANCZOS); im = Image.blend(im, Image.new('RGB', im.size, (28, 36, 46)), .45); d = ImageDraw.Draw(im); T = {b.name: np.array(b.tail_local) for b in rig.data.bones}; cam_ = lambda v: (lambda q: (q.x * w * k, (1 - q.y) * h * k))(world_to_camera_view(sc, cam, Vector(v)))
    for b, j in J.items():
        a, c = cam_(O[b]), cam_(O[b] + G[b] @ (T[b] - j['head'])); cl = (120, 220, 255) if b.split('.')[0] in ('root', 'hips', 'spine', 'chest', 'neck', 'head') or b.startswith('tail') else (255, 120, 200) if b.startswith(('eye', 'ear', 'Mouth')) else (170, 255, 120) if 'twist' in b else (255, 214, 80); n = np.array([-(c[1] - a[1]), c[0] - a[0]]); L = np.linalg.norm(n) or 1; n = n / L * min(8, L * .14); m = (a[0] + (c[0] - a[0]) * .18, a[1] + (c[1] - a[1]) * .18); d.polygon([a, (m[0] + n[0], m[1] + n[1]), c, (m[0] - n[0], m[1] - n[1])], outline=cl, width=3); d.ellipse([a[0] - 4, a[1] - 4, a[0] + 4, a[1] + 4], fill=cl)
    im.save(path)
c0, up, nk = (0, 0, .50), (0, 0, .62), (0, 0, .66); big = (720, 864)
PAIRS = [('overhead', up, 2.55, 0, 4), ('shoulders_back:overhead', (0, 0, .60), 1.35, 165, 8), ('climb', c0, 3.2, -20, 6), ('climb_cheek:climb', (.10, 0, .66), 1.15, 20, 2), ('land', (0, 0, .36), 2.9, -50, 6), ('land_neck:land', (0, .02, .42), 1.35, -115, 12), ('elbows', (0, 0, .52), 2.3, -20, 6), ('turn_neck:turn_left', (0, 0, .62), 1.3, -20, 4), ('tail:tail_s', (0, .22, .42), 2.2, -100, 10), ('grip:grip_full', (.37, -.02, .28), .62, 35, 0), ('hang_one_arm', (0, 0, .58), 3.2, 12, 4), ('sit', (0, 0, .40), 2.9, -50, 8)]
if 'before' in GROUPS:
    for n, tg, ds, az, el in PAIRS: a, _, b = n.partition(':'); shot(f'before_after/{a}_before', b or a, tg, ds, az, el, old=True)
if 'after' in GROUPS:
    for n, tg, ds, az, el in PAIRS: a, _, b = n.partition(':'); shot(f'before_after/{a}_after', b or a, tg, ds, az, el)
if 'poses' in GROUPS:
    for n, tg, ds, az in (('walk_contact', c0, 3.1, -55), ('walk_passing', c0, 3.1, -55), ('run', c0, 3.2, -60), ('kick', c0, 3.2, -50), ('climb_high_reach', (0, 0, .58), 3.4, -25), ('descend', (0, 0, .55), 3.3, 20), ('climb:climb', c0, 3.3, 150), ('fall', c0, 3.4, -30), ('fall_flail', (0, 0, .52), 3.5, -30), ('land', (0, 0, .36), 2.9, -40), ('crouch', (0, 0, .42), 2.9, -40), ('curl_up', (0, 0, .42), 2.9, -60), ('twist', c0, 3.1, 0), ('stretch_back', c0, 3.2, -55), ('side_bend', (0, 0, .56), 3.3, 0), ('hands_to_cheeks', (0, 0, .56), 2.6, -15)): a, _, b = n.partition(':'); shot(f'poses/{a}' + ('_back' if b else ''), b or a, tg, ds, az, res=big, expr='smile' if 'fall' not in n else 'surprised')
if 'app' in GROUPS:
    for m, az in (('walk', -65), ('climb', 130)):
        for i in (0, 1, 2, 3, 4, 5, 6, 7) if m == 'walk' else (0, 2, 4, 6): shot(f'app_motion/{m}_{i}', f'app_{m}_{i}', c0, 3.1, az)
if 'face' in GROUPS:
    fz = lambda p: tuple(rg.solve(J, PO[p])[1]['head'] + np.array([0, -.03, .13]))
    for e, p, az in (('happy', 'climb', -12), ('sad', 'land', -20), ('angry', 'look_far', 20), ('surprised', 'fall_flail', -12), ('eyes_closed', 'sit', -20), ('viseme_A', 'nod_down', -12), ('viseme_E', 'nod_up', -12), ('viseme_I', 'tilt', -12), ('viseme_O', 'turn_left', 20), ('viseme_U', 'turn_right', -30)):
        t = np.array(fz(p)) ; shot(f'face_on_body/{e}+{p}', p, tuple(t), 1.35, az, 4, expr=e, free=False)
    look = rg.Pose().r('eye.L', (0, 0, 1), 12).r('eye.R', (0, 0, 1), 12); shot('face_on_body/eyes_look_left', look, fz('neutral'), 1.2, 0, 2); q = rg.Pose(); [q.r('ear.' + s, (1, 0, 0), 14) for s in 'LR']; shot('face_on_body/ears_back', q, fz('neutral'), 1.35, -30, 4)
if 'mouth' in GROUPS:
    mt = (0, -.05, .74)
    for n in ck.MOUTH_TESTS:
        d = ck.MOUTH_TESTS[n]; q = rg.Pose(); [q.own(b, 0, a) for b, a in d.get('turn', {}).items()]; cn = d.get('move', {}); sol = rg.solve
        def moved(J_, p_, cn=cn, sol=sol): G, O = sol(J_, p_); [O.__setitem__(b, O[b] + np.asarray(v)) for b, v in cn.items()]; return G, O
        rg.solve = moved; shot(f'mouth_bones/{n}', q, mt, .95, -12, 2, expr={'Brow_Happy': 1} if 'smile' in n else {'Brow_Sad': 1} if n == 'corners_down' else {}); rg.solve = sol
if 'rig' in GROUPS:
    for n, p, tg, ds, az, el in (('skeleton_front', 'neutral', c0, 3.1, 0, 2), ('skeleton_side', 'neutral', (0, .14, .5), 3.3, -90, 2), ('skeleton_hand', 'neutral', (.385, -.03, .27), .55, 40, 4), ('skeleton_climb', 'climb', c0, 3.3, -20, 6)): shot('rig/' + n, p, tg, ds, az, el, post=bones_on)
    g_ = np.array(names); W = np.zeros((len(X), len(names))); ix = {q.index: names.index(q.name) for q in body.vertex_groups}      # weight map: every bone its own colour, mixed by weight
    for v in body.data.vertices:
        for q in v.groups: W[v.index, ix[q.group]] = q.weight
    import colorsys
    C = np.array([colorsys.hsv_to_rgb((i * .381966) % 1, .72, .92 if i % 2 else .72) for i in range(len(names))]); a = body.data.color_attributes.new('wmap', 'FLOAT_COLOR', 'POINT'); a.data.foreach_set('color', np.c_[W @ (C ** 2.2), np.ones(len(X))].astype(F).ravel()); m = bpy.data.materials.new('wmap'); m.use_nodes = True; nt = m.node_tree; at = nt.nodes.new('ShaderNodeAttribute'); at.attribute_name = 'wmap'; nt.links.new(at.outputs['Color'], nt.nodes['Principled BSDF'].inputs['Base Color']); nt.nodes['Principled BSDF'].inputs['Roughness'].default_value = .8; body.data.materials[0] = m
    for n, az in (('weights_front', 0), ('weights_back', 180)): shot('rig/' + n, 'neutral', c0, 3.1, az, 2)
say('rendered')
