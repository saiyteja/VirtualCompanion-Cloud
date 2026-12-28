"""Dry run for the app: joins the Milestone 3 parts like a final export would, writes a throw-away GLB outside the project and reports what the app would read.
m3_glb_probe.py MILESTONE_DIR [EARLIER_VERSION_DIR] -> adds app_compatibility (and what changed since the earlier version) to report.json. No GLB is kept."""
import sys, os, json, struct, tempfile
import bpy, numpy as np
D = os.path.abspath(sys.argv[1]); blend = lambda d: f'{d}/{os.path.basename(os.path.abspath(d))}.blend'
def stored():      # stored positions of every slider of every part
    r = {}
    for o in bpy.data.collections['M3_Character'].objects:
        sk = o.data.shape_keys
        for n, d in ([(k.name, k.data) for k in sk.key_blocks] if sk else [('Basis', o.data.vertices)]): a = np.empty(len(d) * 3, 'f'); d.foreach_get('co', a); r[o.name, n] = a
    return r
old = None
if len(sys.argv) > 2: bpy.ops.wm.open_mainfile(filepath=blend(os.path.abspath(sys.argv[2]))); old = stored()
bpy.ops.wm.open_mainfile(filepath=blend(D)); body = bpy.data.objects['Character']; fixed = ('Eye_L', 'Eye_R', 'Eye_Highlight_L', 'Eye_Highlight_R'); out = {}
v12 = ['Eye_Wide', 'Brow_Happy', 'Brow_Sad', 'Brow_Angry', 'Ear_Twitch_L', 'Ear_Twitch_R', 'Blink_Left_Mid', 'Blink_Right_Mid', 'Blink_Left_Full', 'Blink_Right_Full', 'Mouth_Close', 'Mouth_Seal_Corrective', 'Mouth_Open_Original']
if old:
    new = stored(); ch = {}
    for (o, k), a in new.items(): ch[k] = max(ch.get(k, 0), float(np.abs(a - old[o, k]).max()) if (o, k) in old and len(old[o, k]) == len(a) else 9)
    out_changes = dict(compared_with=os.path.basename(os.path.abspath(sys.argv[2])), same_objects_and_sliders=set(old) == set(new), resting_model_largest_difference=ch.pop('Basis'), unchanged_sliders=[k for k, v in ch.items() if v == 0], changed_sliders={k: round(v, 4) for k, v in ch.items() if v})
# stored shape keys must reproduce the checked positions
for o in bpy.data.collections['M3_Character'].objects: o.hide_viewport = False
kb = body.data.shape_keys.key_blocks; assert all(k.value == 0 for k in list(kb)[1:]), 'the file must open in the neutral face'; base = np.empty(len(body.data.vertices) * 3, 'f'); kb['Basis'].data.foreach_get('co', base); mix = base.copy(); want = dict(Brow_Happy=1, Lid_Happy=1, Mouth_Happy=1, Blink_Left_Mid=.5)
for k, w in want.items(): a = np.empty_like(base); kb[k].data.foreach_get('co', a); mix += w * (a - base); kb[k].value = w
dg = bpy.context.evaluated_depsgraph_get(); dg.update(); ev = body.evaluated_get(dg).to_mesh(); e = np.empty_like(base); ev.vertices.foreach_get('co', e); out['shape_key_playback_error'] = float(np.abs(e - mix).max()); td = bpy.data.objects['Teeth_Lower']; out['teeth_follow_main_sliders'] = abs(td.evaluated_get(dg).data.shape_keys.key_blocks['Mouth_Happy'].value - 1) < 1e-5
for k in want: kb[k].value = 0
err = {}
for k in list(kb)[1:]:      # every slider on its own
    k.value = 1; bpy.context.view_layer.update(); m = body.evaluated_get(bpy.context.evaluated_depsgraph_get()).to_mesh(); m.vertices.foreach_get('co', e); a = np.empty_like(base); k.data.foreach_get('co', a); err[k.name] = float(np.abs(e - a).max()); k.value = 0
out['largest_single_slider_error'] = max(err.values()); out['opens_in_neutral_face'] = True; assert max(out['shape_key_playback_error'], out['largest_single_slider_error']) < 1e-5, err
for o in list(bpy.data.objects):
    if o.data and getattr(o.data, 'shape_keys', None) and o is not body: o.data.shape_keys.animation_data_clear()
bpy.ops.object.select_all(action='DESELECT'); parts = [o for o in bpy.data.collections['M3_Character'].objects if o.name not in fixed]; [o.select_set(True) for o in parts]; bpy.context.view_layer.objects.active = body; bpy.ops.object.join(); [bpy.data.objects[n].select_set(True) for n in fixed]
with tempfile.TemporaryDirectory() as t:
    for name, kw in (('sparse', dict(export_try_sparse_sk=True)), ('full', dict(export_try_sparse_sk=False))):
        p = f'{t}/{name}.glb'; bpy.ops.export_scene.gltf(filepath=p, use_selection=True, export_format='GLB', export_morph=True, export_morph_normal=True, export_animations=False, export_yup=True, **kw); b = open(p, 'rb').read(); n = struct.unpack('<I', b[12:16])[0]; g = json.loads(b[20:20 + n]); out[f'geometry_size_mb_{name}'] = round(len(b) / 1e6, 2)
m = [q for q in g['meshes'] if q['primitives'][0].get('targets')]; names = m[0]['extras']['targetNames']; tri = sum(g['accessors'][p['indices']]['count'] // 3 for q in g['meshes'] for p in q['primitives']); vc = sum(g['accessors'][p['attributes']['POSITION']]['count'] for q in g['meshes'] for p in q['primitives'])
out.update(meshes_with_face_shapes=len(m), face_shapes=len(names), first_13_match_current_app=names[:13] == v12, face_shape_order=names, every_part_has_all_shapes=all(len(p['targets']) == len(names) for p in m[0]['primitives']), triangles=tri, exported_vertices=vc, draw_calls=sum(len(q['primitives']) for q in g['meshes']), extensions_required=g.get('extensionsRequired', []))
r = json.load(open(f'{D}/report.json')); r['app_compatibility'] = out; r.update(changes_since_earlier_version=out_changes) if old else None; json.dump(r, open(f'{D}/report.json', 'w'), indent=1); print(json.dumps(out))
