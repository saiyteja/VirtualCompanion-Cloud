"""Milestone 5: fur, colour and textures on the approved Milestone 4 rig.   m5_make.py OUTDIR
Order: UV layout > fur baked into textures > solid tufts, tested in every pose > saved .blend. The checks are in m5_check.py and m5_glb_test.py.
Reads milestones/M4_rig_v1/M4_rig_v1.blend and never writes there."""
import sys, os, json, time
import numpy as np
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import bpy
import m5_uv as mu, m5_fur as fu, m5_tufts as tf, m4_rig as rg
from scipy.spatial import cKDTree
from collections import Counter
US = 1.0195 / 1.9075
MOVES = [('walk_contact', 'walk_passing'), ('walk_contact', 'run'), ('run', 'land'), ('fall', 'land'), ('fall_flail', 'land'), ('land', 'crouch'), ('crouch', 'curl_up'), ('sit', 'curl_up'), ('sit', 'crouch'), ('climb', 'climb_high_reach'), ('climb', 'descend'), ('climb', 'hang_one_arm'), ('climb_high_reach', 'fall'), ('hands_to_cheeks', 'overhead'), ('twist', 'side_bend'), ('tail_side', 'tail_s'), ('kick', 'run'), ('stretch_back', 'curl_up')]
TEX = ('Character',) + fu.PARTS; F = np.float32
def co(d): a = np.empty(len(d) * 3, F); d.foreach_get('co', a); return a.reshape(-1, 3).astype(float)
def weights(o):
    W = np.zeros((len(o.data.vertices), len(o.vertex_groups)))
    for v in o.data.vertices:
        for g in v.groups: W[v.index, g.group] = g.weight
    return W
def components(n, faces):
    from scipy.sparse import coo_matrix; from scipy.sparse.csgraph import connected_components
    a = np.concatenate([np.asarray(q) for q in faces]); b = np.concatenate([np.roll(q, -1) for q in faces]); return connected_components(coo_matrix((np.ones(len(a)), (a, b)), shape=(n, n)), directed=False)[1]
def surface(tag, H, U):
    """all textured parts as one set of triangles with the fields the fur needs; parts are moved apart so that fur never spreads from one to another"""
    rig = bpy.data.objects['CreatureRig']; J = {g.name: dict(head=np.array(rig.data.bones[g.name].head_local), tail=np.array(rig.data.bones[g.name].tail_local)) for g in bpy.data.objects['Character'].vertex_groups}; out = {k: [] for k in ('P', 'N', 'tri', 'tuv', 'tn', 'tt', 'isl', 'solid', 'shade')}; fs = []; base = 0; ni = 0
    for pi, name in enumerate(TEX):
        o = bpy.data.objects[name]; me = o.data.copy(); uvl = me.uv_layers.new(name='UVMap'); uv = U['uv_' + name]; uvl.data.foreach_set('uv', uv.ravel()); me.calc_tangents(uvmap='UVMap'); nl = len(me.loops); g = lambda k, d: (lambda a: (me.loops.foreach_get(k, a), a.reshape(nl, d))[1])(np.empty(nl * d, F)).astype(float); tn, tt = g('normal', 3), np.c_[g('tangent', 3), g('bitangent_sign', 1)]
        me.calc_loop_triangles(); T = np.array([t.vertices[:] for t in me.loop_triangles]); TL = np.array([t.loops[:] for t in me.loop_triangles]); X = co(me.vertices); N = np.zeros_like(X); np.add.at(N, T.ravel(), tn[TL.ravel()]); N = fu.unit(N); Q = [p.vertices[:] for p in me.polygons]; n = len(X); solid = np.full((n, 3), np.nan); sh = np.zeros(n)
        uf = {}; key = [(int(v), round(float(u[0]), 5), round(float(u[1]), 5)) for v, u in zip(np.concatenate([np.asarray(p.vertices[:]) for p in me.polygons]), uv)]; ids = {k: i for i, k in enumerate(dict.fromkeys(key))}; lp = np.array([ids[k] for k in key]); comp = components(len(ids), [lp[list(p.loop_indices)] for p in me.polygons]); isl = comp[lp[TL[:, 0]]] + ni; ni = isl.max() + 1
        if name == 'Character':
            E = np.array([e.vertices[:] for e in me.edges]); K = np.max([np.abs(co(k.data) - X).max(1) for k in o.data.shape_keys.key_blocks[1:]], 0); m = {}
            for k in ('belly', 'face', 'tail', 'ear', 'lash', 'mouth'): a = np.empty(n, F); me.attributes[k].data.foreach_get('value', a); m[k] = a.astype(float)
            f = fu.body_fields(X, N, Q, E, tag, H, J, weights(o), K, m)
        else:
            z = np.zeros(n); f = {k: z.copy() for k in fs[0]}; f['T'] = np.tile([0., 0, 1], (n, 1)); f.update(L=z + .02, w=z + .005, jag=z.copy(), rough=z + dict(Nose=.24, Tongue=.38).get(name, .28), **{k: z - 1 for k in fs[0] if k.startswith('m_')})
            if name in ('Cheek_Tufts', 'Hair_Tuft'): f['T'], u = fu.spikes(X, Q, components(n, Q)); f.update(L=z + .034, w=z + .0044, amp=z + .85 - .35 * u, jag=z + 1, rough=z + .70); sh = 1.6 * fu.Z(u, .55, .1)
            elif name == 'Brows': f['T'] = np.stack([np.sign(X[:, 0]), z, z + .25], 1); f.update(L=z + .022, w=z + .0026, amp=z + .55, rough=z + .72); solid[:] = fu.COL['brow']
            else: solid[:] = fu.COL['nose' if name == 'Nose' else 'tongue' if name == 'Tongue' else 'teeth']
        fs.append(f); out['P'].append(X + [pi * 5., 0, 0]); out['N'].append(N); out['tri'].append(T + base); out['tuv'].append(uv[TL]); out['tn'].append(tn[TL]); out['tt'].append(tt[TL]); out['isl'].append(isl); out['solid'].append(solid); out['shade'].append(sh); base += n; bpy.data.meshes.remove(me)
    G = {k: np.concatenate(v).astype(int if k in ('tri', 'isl') else float) for k, v in out.items()}; G['f'] = {k: np.concatenate([f[k] for f in fs]) for k in fs[0]}; return G
def bones(): return {b.name: dict(parent=b.parent.name if b.parent else None, head=np.array(b.head_local, float), M=np.array(b.matrix_local.to_3x3(), float)) for b in (bpy.data.objects['CreatureRig'].data.bones[g.name] for g in bpy.data.objects['Character'].vertex_groups)}      # same order as the weight columns
def tufts(G, reg, H, say=print):
    """grow, test in every pose, shorten or drop what cuts into the body, test again"""
    o = bpy.data.objects['Character']; X = co(o.data.vertices); Q = np.array([p.vertices[:] for p in o.data.polygons]); n = len(X); tri = G['tri'][(G['tri'] < n).all(1)]; J = bones(); K = {k.name: co(k.data) - X for k in o.data.shape_keys.key_blocks[1:]}; body = dict(X=X, Q=Q, tri=tri, W=weights(o), K={k: d for k, d in K.items() if k.startswith('Ear')}); assert [g.name for g in o.vertex_groups] == list(J)
    other = np.max([np.abs(d).max(1) for k, d in K.items() if not k.startswith('Ear')], 0) > 1e-6; E = np.array([e.vertices[:] for e in o.data.edges])
    for _ in range(2): other[E[other[E].any(1)].ravel()] = True      # keep tufts away from everything the face sliders move
    reg_v = np.empty(n, 'U16'); reg_v[Q.ravel()] = np.repeat(reg, 4); own, r, c, t, bc = fu.raster(G['tuv'][:len(tri)], 1024); P = np.einsum('ij,ijk->ik', bc, X[tri[t]]); uv = np.einsum('ij,ijk->ik', bc, G['tuv'][t]); isl = G['isl'][:len(tri)]; trees = {i: (cKDTree(P[isl[t] == i]), uv[isl[t] == i]) for i in np.unique(isl)}
    def own_uv(p, i): kd, u = trees[int(i)]; d, k = kd.query(p, k=4); w = 1 / (d + 1e-5); return (u[k] * (w / w.sum(1, keepdims=True))[..., None]).sum(1)
    kt = cKDTree(P)
    def mirror_tri(p): _, k = kt.query(p); return int(t[k]), np.clip(bc[k], 0, 1) / np.clip(bc[k], 0, 1).sum()
    L = tf.grow(G, body, reg_v, H, other, own_uv); N0 = Counter(q['zone'] for q in L); po = rg.poses(US); mk_ = lambda L: tf.build(L, body, mirror_tri, own_uv, isl); log = []; po = {**po, **{f'half way to {n}': tf.between(J, rg.Pose(), p, .5) for n, p in po.items() if n != 'neutral'}, **{f'{a} to {b} {t}': tf.between(J, po[a], po[b], t) for a, b in MOVES for t in (.25, .5, .75)}}
    for turn in range(7):
        M = mk_(L); h = tf.hits(M, body, J, po); bad = {M['own'][k] for k in h}; log.append(len(bad)); say('round', turn, 'tufts', 2 * len(L), 'pairs cutting into the body', len(bad))
        if not bad: break
        for i in bad: q = L[i]; q['try'] = q.get('try', 0) + 1; q['L'] *= .80; q['lift'] = q['lift'] * 1.12 + .02; q['side'] *= .5
        L = [q for q in L if q.get('try', 0) < 4]
    M['zone'] = [L[i]['zone'] for i in M['own']]; return M, L, J, body, dict(grown=dict(N0), kept=dict(Counter(q['zone'] for q in L)), cutting_per_round=log)
def material(files):
    m = bpy.data.materials.new('Creature_Fur'); m.use_nodes = True; nt = m.node_tree; p = nt.nodes['Principled BSDF']; img = {}
    for k in ('base', 'normal', 'orm'): t = nt.nodes.new('ShaderNodeTexImage'); t.image = bpy.data.images.load(files[k]); t.image.name = 'creature_' + k; t.image.colorspace_settings.name = 'sRGB' if k == 'base' else 'Non-Color'; img[k] = t
    L = nt.links.new; L(img['base'].outputs['Color'], p.inputs['Base Color']); nm = nt.nodes.new('ShaderNodeNormalMap'); L(img['normal'].outputs['Color'], nm.inputs['Color']); L(nm.outputs['Normal'], p.inputs['Normal']); s = nt.nodes.new('ShaderNodeSeparateColor'); L(img['orm'].outputs['Color'], s.inputs['Color']); L(s.outputs['Green'], p.inputs['Roughness']); L(s.outputs['Blue'], p.inputs['Metallic'])
    from io_scene_gltf2.blender.com.material_helpers import create_settings_group      # Blender's own group for the glTF shadow map
    g = bpy.data.node_groups.get('glTF Material Output') or create_settings_group('glTF Material Output')
    q = nt.nodes.new('ShaderNodeGroup'); q.node_tree = g; L(s.outputs['Red'], q.inputs['Occlusion']); return m
def apply(U, files):
    m = material(files)
    for n in TEX:
        me = bpy.data.objects[n].data; me.uv_layers.new(name='UVMap'); me.uv_layers[0].data.foreach_set('uv', U['uv_' + n].astype(F).ravel()); me.materials.clear(); me.materials.append(m)
    return m
def tuft_object(M, J, mat):
    me = bpy.data.meshes.new('Fur_Tufts'); me.from_pydata(M['V'].tolist(), [], M['F']); o = bpy.data.objects.new('Fur_Tufts', me); bpy.data.collections['M5_Fur'].objects.link(o); me.materials.append(mat); li = np.array([v for f in M['F'] for v in f]); u = me.uv_layers.new(name='UVMap'); u.data.foreach_set('uv', M['UV'][li].astype(F).ravel()); [setattr(p, 'use_smooth', True) for p in me.polygons]; me.normals_split_custom_set_from_vertices(tf.normals(M).tolist())
    o.shape_key_add(name='Basis', from_mix=False)
    for k, d in M['D'].items():
        if np.abs(d).max() > 1e-7: s = o.shape_key_add(name=k, from_mix=False); s.data.foreach_set('co', (M['V'] + d).astype(F).ravel()); s.value = 0
    for i, b in enumerate(J):
        w = M['W'][:, i]; ix = np.nonzero(w > 0)[0]
        if len(ix): g = o.vertex_groups.new(name=b); [g.add([int(v)], float(w[v]), 'REPLACE') for v in ix]
    m = o.modifiers.new('CreatureRig', 'ARMATURE'); m.object = bpy.data.objects['CreatureRig']; o.parent = m.object; body = bpy.data.objects['Character'].data
    for k in o.data.shape_keys.key_blocks[1:]:      # the ear tufts follow the ear sliders of the body by themselves
        d = k.driver_add('value').driver; d.type = 'AVERAGE'; v = d.variables.new(); v.targets[0].id_type = 'KEY'; v.targets[0].id = body.shape_keys; v.targets[0].data_path = f'key_blocks["{k.name}"].value'
    return o
def main(OUT):
    from PIL import Image
    ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__))); BASE = f'{ROOT}/milestones/M4_rig_v1/M4_rig_v1.blend'; BLEND = f'{OUT}/{os.path.basename(OUT)}.blend'; t0 = time.time(); say = lambda *a: print(f'[{time.time() - t0:.0f}s]', *a, flush=True); os.makedirs(f'{OUT}/source', exist_ok=True); os.makedirs(f'{OUT}/textures', exist_ok=True); RF = f'{OUT}/source/mesh_regions.npz'
    if not os.path.exists(RF):      # names of the mesh regions, from the scripts that built the approved face
        import m3_face as mf
        Fc = mf.Face(); cav = np.zeros(Fc.nh, bool); cav[Fc.rings('L5', 'C1', 'C2', 'C3', 'C4', 'cap')] = True; np.savez_compressed(RF, tag=np.array([str(t) for t in Fc.tag]), cavity=np.r_[cav, cav[Fc.add]], H=Fc.H)
    z = np.load(RF); bpy.ops.wm.open_mainfile(filepath=BASE); body = bpy.data.objects['Character']; X = co(body.data.vertices); Q = np.array([p.vertices[:] for p in body.data.polygons]); reg, adj = mu.regions(X, Q, z['tag'], z['cavity']); tmp = []; UF = f'{OUT}/source/uv_layout.npz'      # a finished layout is reused; delete the file to make it again
    for n in TEX if not os.path.exists(UF) else (): o = bpy.data.objects[n].copy(); o.data = o.data.copy(); o.name = 'uv_' + n; o.shape_key_clear() if o.data.shape_keys else None; o.modifiers.clear(); o.parent = None; bpy.context.scene.collection.objects.link(o); tmp.append(o)
    U = mu.unwrap(tmp, tmp[0], reg, mu.seams(X, Q, reg, adj, mu.hidden)) if tmp else dict(np.load(UF)); q, area = mu.quality(X, Q, U['uv_Character'], reg); say('UV layout ready'); tmp and np.savez_compressed(UF, region=reg, **U); bpy.ops.wm.open_mainfile(filepath=BASE)
    G = surface(z['tag'], z['H'], U); lk = fu.Locks(G['P'], G['tri'], G['N'], G['f'], None); M = fu.bake(G, lk, 2048); say(lk.n, 'fur locks baked'); files = {}
    for k, big, small, qu in (('base', 2048, 1024, 90), ('normal', 2048, 1024, 92), ('orm', 1024, 512, 88)):      # source size, and half of it for the phone
        im = Image.fromarray(M[k])
        for sz in (big, small): f = f'{OUT}/textures/creature_{k}_{sz}.jpg'; im.resize((sz, sz), Image.LANCZOS).save(f, quality=qu, subsampling=0 if k == 'normal' else 1); files.setdefault(k, f)
    T, L, J, bd, stat = tufts(G, reg, z['H'], say); c = bpy.data.collections.new('M5_Fur'); bpy.context.scene.collection.children.link(c); m = apply(U, files); tuft_object(T, J, m); [i.pack() for i in bpy.data.images if i.name.startswith('creature_')]; bpy.context.view_layer.update()
    for x in [x for x in bpy.data.materials if not x.users]: bpy.data.materials.remove(x)
    body = bpy.data.objects['Character']; body.data['note'] = 'M3_face_v2 mesh and sliders and M4 weights, unchanged; UV layout and fur textures added in Milestone 5'; bpy.context.preferences.filepaths.save_version = 0; bpy.ops.wm.save_as_mainfile(filepath=BLEND, compress=True); say('saved')
    json.dump(dict(uv=dict(islands_per_body_region=q, texture_area_used_percent=round(100 * M['filled'], 1), texels_per_unit_of_height_2k=dict(face=round(2048 * q['head_front']['density'] * 1.0195), body=round(2048 * q['torso_front']['density'] * 1.0195))), fur=dict(locks=int(lk.n), bare_skin_percent=round(100 * M['bare'], 1)), tufts=dict(count=len(T['own']), triangles=sum(len(f) - 2 for f in T['F']), **{k: v for k, v in stat.items()})), open(f'{OUT}/source/build_info.json', 'w'), indent=1); print(json.dumps(stat))
if __name__ == '__main__': main(os.path.abspath(sys.argv[1]))
