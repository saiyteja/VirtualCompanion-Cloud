"""Draws the blue monkey with Blender Cycles on a transparent background."""
import bpy, numpy as np, math
from mathutils import Vector, Matrix
class Studio:
    def __init__(s, D, px=600, width=1.6, samples=16):
        bpy.ops.wm.read_factory_settings(use_empty=True); sc = s.sc = bpy.context.scene; me = s.me = bpy.data.meshes.new('monkey'); me.from_pydata(D['v'].tolist(), [], D['f'].tolist()); s.ob = bpy.data.objects.new('monkey', me); sc.collection.objects.link(s.ob)
        at = me.color_attributes.new('Col', 'FLOAT_COLOR', 'POINT'); at.data.foreach_set('color', np.c_[D['c'], np.ones(len(D['c']))].astype(np.float32).ravel()); me.polygons.foreach_set('material_index', D['mat'].astype(np.int32)); me.polygons.foreach_set('use_smooth', np.ones(len(D['f']), bool))
        for name, rough, spec, sheen in (('soft', .85, .25, .0), ('gloss', .16, .5, 0)):
            m = bpy.data.materials.new(name); m.use_nodes = True; nt = m.node_tree; b = nt.nodes['Principled BSDF']; a = nt.nodes.new('ShaderNodeVertexColor'); a.layer_name = 'Col'; nt.links.new(a.outputs[0], b.inputs['Base Color']); b.inputs['Roughness'].default_value = rough; b.inputs['Specular IOR Level'].default_value = spec; me.materials.append(m)
        sc.render.engine = 'CYCLES'; sc.cycles.device = 'CPU'; sc.cycles.samples = samples; sc.cycles.max_bounces = 3; sc.cycles.use_denoising = True; sc.render.use_persistent_data = True; sc.render.film_transparent = True; sc.view_settings.view_transform = 'Khronos PBR Neutral'
        sc.render.resolution_x = sc.render.resolution_y = px; sc.render.image_settings.file_format = 'PNG'; sc.render.image_settings.color_mode = 'RGBA'; sc.render.image_settings.compression = 20
        w = bpy.data.worlds.new('W'); sc.world = w; w.use_nodes = True; w.node_tree.nodes['Background'].inputs[0].default_value = (.93, .95, 1, 1); w.node_tree.nodes['Background'].inputs[1].default_value = .75
        for rot, e, ang, col in (((48, 0, -28), 2.5, 14, (1, .96, .90)), ((62, 0, 130), 1.1, 25, (.85, .92, 1))):
            l = bpy.data.lights.new('sun', 'SUN'); l.energy = e; l.angle = math.radians(ang); l.color = col; o = bpy.data.objects.new('sun', l); o.rotation_euler = [math.radians(a) for a in rot]; sc.collection.objects.link(o)
        c = bpy.data.cameras.new('cam'); c.type = 'ORTHO'; c.ortho_scale = width; s.cam = bpy.data.objects.new('cam', c); sc.collection.objects.link(s.cam); sc.camera = s.cam
    def shoot(s, path, v=None, n=None, centre=(0, 0, .55), yaw=0, up=4):
        if v is not None: s.me.vertices.foreach_set('co', np.asarray(v, np.float32).ravel()); s.me.update()
        a, e = math.radians(yaw), math.radians(up); d = Vector((math.sin(a) * math.cos(e), -math.cos(a) * math.cos(e), math.sin(e))); s.cam.location = Vector(centre) + d * 6; s.cam.rotation_euler = (-d).to_track_quat('-Z', 'Y').to_euler(); s.sc.render.filepath = path; bpy.ops.render.render(write_still=True)
if __name__ == '__main__':      # b1_render.py OUT_PREFIX: the standing character from four sides, and three faces
    import sys, os; sys.path.insert(0, os.path.dirname(os.path.abspath(__file__))); import b1_monkey as M, b1_moves as V
    D = M.build(); F = V.perform(30); at = lambda t: F[round(t * 30)]; s = Studio(D, 640, 1.45, 24); f = at(19.93); x = f['p']['pos'][0]; v = V.skin(D, f)
    for i, y in enumerate((0, 40, 90, 180)): s.shoot(f'{sys.argv[1]}_{i}.png', v, yaw=y, centre=(x, .10 if y == 90 else 0, .52))
    s.cam.data.ortho_scale = .80
    for i, t in enumerate((3.0, 11.75, 15.7, 17.6)): f = at(t); h = f['H'][M.IX['head']] + f['R'][M.IX['head']] @ np.array([0, 0, .20]); s.shoot(f'{sys.argv[1]}_{4 + i}.png', V.skin(D, f), centre=(h[0], 0, h[2]))
