"""Non-destructive toolchain check: import GLB, report, round-trip export, render stills.
Usage: .venv/bin/python scripts/blender_probe.py source/X.glb exports/OUT.glb previews/PREFIX [ENGINE ...]"""
import sys, time, math
import bpy
from mathutils import Vector
src, out, prefix, *engines = sys.argv[1:]
bpy.ops.wm.read_factory_settings(use_empty=True)
print('BLENDER', bpy.app.version_string)
bpy.ops.import_scene.gltf(filepath=src)
sc = bpy.context.scene
print('FPS', sc.render.fps, 'range', sc.frame_start, sc.frame_end)
for o in bpy.data.objects:
    print('OBJ', o.type, o.name, len(o.data.vertices) if o.type == 'MESH' else '')
    ad = o.animation_data
    if ad: print('  action', ad.action and ad.action.name, 'nla', [(t.name, t.mute) for t in ad.nla_tracks])
for a in bpy.data.actions: print('ACTION', a.name, tuple(a.frame_range), [s.identifier for s in a.slots])
arm = next(o for o in bpy.data.objects if o.type == 'ARMATURE')
for b in arm.data.bones:
    print('BONE', b.name, 'parent', b.parent and b.parent.name, 'deform', b.use_deform, 'len %.3f' % b.length, 'head', [round(x, 3) for x in b.head_local])
t = time.time()
bpy.ops.export_scene.gltf(filepath=out, export_format='GLB', export_animation_mode='ACTIONS', export_yup=True)
print('EXPORT %.1fs' % (time.time() - t))
cam = bpy.data.objects.new('PreviewCam', bpy.data.cameras.new('PreviewCam')); sc.collection.objects.link(cam); sc.camera = cam
cam.location = (0, -3.2, 0.2); cam.rotation_euler = (Vector((0, 0, 0)) - cam.location).to_track_quat('-Z', 'Y').to_euler()
sun = bpy.data.objects.new('Sun', bpy.data.lights.new('Sun', 'SUN')); sun.data.energy = 3; sun.rotation_euler = (.8, 0, .5); sc.collection.objects.link(sun)
sc.world = bpy.data.worlds.new('W'); sc.world.use_nodes = True; sc.world.node_tree.nodes['Background'].inputs[0].default_value = (.6, .6, .65, 1)
sc.render.resolution_x = sc.render.resolution_y = 512
for e in engines:
    try:
        sc.render.engine = e
        if e == 'CYCLES': sc.cycles.samples = 16; sc.cycles.device = 'CPU'; sc.cycles.use_denoising = False
        for f in (1, 2):
            t = time.time(); sc.frame_set(f); sc.render.filepath = f'{bpy.path.abspath("//")}' ; import os
            sc.render.filepath = os.path.abspath(f'{prefix}_{e}_{f}.png'); bpy.ops.render.render(write_still=True)
            print('RENDER', e, f, '%.1fs' % (time.time() - t), flush=True)
    except Exception as x: print('RENDERFAIL', e, x, flush=True)
