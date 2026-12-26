"""Throwaway range-of-motion test (nothing is exported). Args: source.glb outdir"""
import sys, os, math, time, bpy
from mathutils import Matrix, Vector
src, out = sys.argv[1], os.path.abspath(sys.argv[2])
bpy.ops.wm.read_factory_settings(use_empty=True)
sc = bpy.context.scene; sc.render.fps = 30  # set BEFORE import: source keys are 30 fps
bpy.ops.import_scene.gltf(filepath=src)
arm = next(o for o in bpy.data.objects if o.type == 'ARMATURE'); arm.animation_data_clear()
for o in bpy.data.objects:
    if o.name.startswith('Icosphere'): o.hide_render = True
def rot(name, deg, axis):   # rotate about an armature-space axis through the bone head
    b = arm.pose.bones[name]; h = b.head.copy()
    b.matrix = Matrix.Translation(h) @ Matrix.Rotation(math.radians(deg), 4, axis) @ Matrix.Translation(-h) @ b.matrix
    bpy.context.view_layer.update()
N = 24
for f in range(1, N + 1):
    for b in arm.pose.bones: b.matrix_basis = Matrix()
    bpy.context.view_layer.update()
    s = math.sin(math.pi * (f - 1) / (N - 1))
    rot('upper_arm.L', -95 * s, 'Y'); rot('upper_arm.R', 40 * s, 'Y')
    rot('thigh.L', -60 * s, 'X'); rot('shin.L', 50 * s, 'X')
    for b in arm.pose.bones:
        b.rotation_mode = 'QUATERNION'
        for p in ('rotation_quaternion', 'location'): b.keyframe_insert(p, frame=f)
sc.world = bpy.data.worlds.new('W'); sc.render.engine = 'BLENDER_WORKBENCH'
sc.display.shading.color_type = 'TEXTURE'; sc.display.shading.light = 'STUDIO'
sc.render.resolution_x = sc.render.resolution_y = 480
cam = bpy.data.objects.new('C', bpy.data.cameras.new('C')); sc.collection.objects.link(cam); sc.camera = cam
os.makedirs(out, exist_ok=True)
def shoot(loc, tag, frames):
    cam.location = loc; cam.rotation_euler = (-Vector(loc)).to_track_quat('-Z', 'Y').to_euler()
    for f in frames:
        sc.frame_set(f); sc.render.filepath = f'{out}/{tag}_{f:03}.png'; bpy.ops.render.render(write_still=True)
t = time.time(); shoot((0, -3.4, .1), 'front', range(1, N + 1)); print('WB 24f %.1fs' % (time.time() - t))
shoot((-3.0, -1.6, .2), 'side', [12]); shoot((2.4, 2.4, .3), 'back', [12])
