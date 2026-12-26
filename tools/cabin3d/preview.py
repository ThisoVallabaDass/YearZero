"""Quick look at the cabin from the phone's viewpoint (Cycles). Args: out.png cams w h samples"""
import sys, os, time, math
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import bpy
from mathutils import Vector
import toblend as tb
tb.clean()
import cabin as ship, kit
args = sys.argv[sys.argv.index('--') + 1:]
out = args[0]; cams = args[1].split(','); W, H = int(args[2]), int(args[3]); spp = int(args[4])
t0 = time.time(); G = ship.build()
print('BUILD %.1fs' % (time.time() - t0), 'tris', sum(g.tris() for g in G.values()), {k: g.tris() for k, g in G.items()})
for g in G.values():
    if g.name in ('glass', 'pane0', 'pane1', 'nilaglass'): continue
    tb.to_mesh(g)
sc = bpy.context.scene; w = bpy.data.worlds.new('w'); sc.world = w; w.use_nodes = True
bg = w.node_tree.nodes['Background']; bg.inputs[0].default_value = (.45, .68, .95, 1); bg.inputs[1].default_value = 2.6
tb.add_sun(tb.sun_dir(26, 30), 11, 1.2, (1, .90, .74))
for p, k in ship.LIGHTS:
    l = bpy.data.lights.new('lamp', 'POINT'); l.energy = 9 * k; l.color = (1, .6, .25); l.shadow_soft_size = .07; o = bpy.data.objects.new('lamp', l); o.location = p; sc.collection.objects.link(o)
fill = bpy.data.lights.new('fill', 'POINT'); fill.energy = 60; fill.color = (1, .85, .7); fill.shadow_soft_size = 1.0; o = bpy.data.objects.new('fill', fill); o.location = (0, .2, 2.0); sc.collection.objects.link(o)
CAMS = {'home': ((0, -.35, 1.72), 0, -9, 76), 'desk': ((0, 1.9, 1.62), 0, -30, 52), 'left': ((0, .6, 1.7), -48, -10, 70), 'right': ((0, .6, 1.7), 48, -10, 70), 'back': ((0, 3.0, 1.7), 180, -8, 70), 'out': ((0, -3.0, 1.5), 0, -3, 62),
        'shelf': ((-.55, 3.6, 1.5), -32, -4, 60), 'globe': ((.5, 2.8, 1.5), 28, -16, 56), 'chest': ((-.4, 1.0, 1.35), -20, -38, 50), 'wide': ((0, -.35, 1.72), 0, -9, 62)}
cam = bpy.data.cameras.new('c'); co = bpy.data.objects.new('c', cam); sc.collection.objects.link(co); sc.camera = co
cam.sensor_fit = 'VERTICAL'; cam.clip_end = 500; cam.clip_start = .02; sc.render.resolution_x, sc.render.resolution_y = W, H; sc.view_settings.view_transform = 'AgX'
tb.cycles(spp, gpu=True)
for name in cams:
    eye, yaw, pitch, fov = CAMS[name]; co.location = eye; co.rotation_euler = (math.radians(90 + pitch), 0, math.radians(-yaw)); cam.angle_y = math.radians(fov)
    sc.render.filepath = out.replace('.png', f'_{name}.png'); t0 = time.time(); bpy.ops.render.render(write_still=True); print('RENDER', name, '%.1fs' % (time.time() - t0))
