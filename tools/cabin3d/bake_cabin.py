"""Bakes three kinds of light with Cycles: sun (direct), sky (dome with bounces + a little sun bounce), lanterns.
Big flat surfaces go to the 2048 px light map, everything else to vertices. Args: images|vertices [quality]"""
import sys, os, time, math
HERE = os.path.dirname(os.path.abspath(__file__)); sys.path.insert(0, HERE)
import numpy as np, bpy
from mathutils import Vector
import toblend as tb
tb.clean()
import cabin as ship, kit
args = sys.argv[sys.argv.index('--') + 1:]
what = args[0]; Q = float(args[1]) if len(args) > 1 else 1.0
OUT = os.path.join(HERE, 'bake'); os.makedirs(OUT, exist_ok=True)
SUN_AZ, SUN_EL = 26, 30        # morning; the evening sun stands low, nearly straight astern
DUSK_AZ, DUSK_EL = 8, 6.5
UNLIT = ('glass', 'pane0', 'pane1', 'nilaglass', 'flames')
G = ship.build()
sc = bpy.context.scene

mat = bpy.data.materials.new('bake'); mat.use_nodes = True
nt = mat.node_tree; nt.nodes.clear()
at = nt.nodes.new('ShaderNodeAttribute'); at.attribute_name = 'col'
df = nt.nodes.new('ShaderNodeBsdfDiffuse'); o = nt.nodes.new('ShaderNodeOutputMaterial')
nt.links.new(at.outputs['Color'], df.inputs['Color']); nt.links.new(df.outputs[0], o.inputs['Surface'])
img_node = nt.nodes.new('ShaderNodeTexImage'); nt.nodes.active = img_node
# cloth lets a third of the light through
cloth = bpy.data.materials.new('cloth'); cloth.use_nodes = True
ct = cloth.node_tree; ct.nodes.clear()
d2 = ct.nodes.new('ShaderNodeBsdfDiffuse'); tr = ct.nodes.new('ShaderNodeBsdfTransparent'); mx = ct.nodes.new('ShaderNodeMixShader'); o2 = ct.nodes.new('ShaderNodeOutputMaterial')
mx.inputs[0].default_value = .62; ct.links.new(tr.outputs[0], mx.inputs[1]); ct.links.new(d2.outputs[0], mx.inputs[2]); ct.links.new(mx.outputs[0], o2.inputs['Surface'])
img2 = ct.nodes.new('ShaderNodeTexImage'); ct.nodes.active = img2

objs = {}
for g in G.values():
    if g.name in UNLIT: continue
    objs[g.name] = tb.to_mesh(g, cloth if g.name == 'curtain' else mat)

def world(top, low):
    w = bpy.data.worlds.new('w'); sc.world = w; w.use_nodes = True; n = w.node_tree
    bg = n.nodes['Background']; tc = n.nodes.new('ShaderNodeTexCoord'); sx = n.nodes.new('ShaderNodeSeparateXYZ'); mr = n.nodes.new('ShaderNodeMapRange')
    mr.inputs['From Min'].default_value = -.12; mr.inputs['From Max'].default_value = .25; mr.inputs['To Min'].default_value = low; mr.inputs['To Max'].default_value = top
    n.links.new(tc.outputs['Generated'], sx.inputs[0]); n.links.new(sx.outputs[2], mr.inputs['Value']); n.links.new(mr.outputs[0], bg.inputs['Strength'])
    bg.inputs['Color'].default_value = (1, 1, 1, 1)
sun = tb.add_sun(tb.sun_dir(SUN_AZ, SUN_EL), math.pi, 1.2)
dusk = tb.add_sun(tb.sun_dir(DUSK_AZ, DUSK_EL), math.pi, 1.6)
lamps = []
for p, k in ship.LIGHTS:
    l = bpy.data.lights.new('lamp', 'POINT'); l.energy = 26 * k; l.shadow_soft_size = .07
    ob = bpy.data.objects.new('lamp', l); ob.location = p; sc.collection.objects.link(ob); lamps.append(ob)
    # the lantern's own floor would black out the deck beneath it: let light pass its base a little
print('LIGHTS', len(lamps))
world(0, 0); W0 = sc.world; world(1, .38); W1 = sc.world

def setup(kind):
    sun.hide_render = kind not in ('sun', 'bounce'); dusk.hide_render = kind != 'dusk'
    for l in lamps: l.hide_render = kind != 'lamp'
    for n in ('lantern0', 'lantern1', 'nila'): objs[n].visible_shadow = kind != 'lamp'     # its own base would black out the deck below
    sc.world = W1 if kind == 'sky' else W0
    return {'sun': {'DIRECT'}, 'dusk': {'DIRECT'}, 'bounce': {'INDIRECT'}, 'sky': {'DIRECT', 'INDIRECT'}, 'lamp': {'DIRECT', 'INDIRECT'}}[kind]

def select(names):
    for ob in bpy.context.view_layer.objects: ob.select_set(False)
    for n in names: objs[n].select_set(True)
    bpy.context.view_layer.objects.active = objs[names[0]]

tb.cycles(64, gpu=os.environ.get('GPU', '1') == '1', denoise=False)
sc.render.bake.margin = 6
sc.cycles.sample_clamp_indirect = 2.5   # lantern light close to brass would sparkle otherwise
if what == 'images':
    names = [g.name for g in G.values() if g.name in objs and any(c >= 0 for c in g.chart)]
    print('CHARTED', names)
    select(names)
    for kind, size, spp in (('sun', 2048, 24), ('dusk', 1024, 32), ('sky', 1024, 160), ('bounce', 1024, 90), ('lamp', 1024, 110)):
        t0 = time.time(); pf = setup(kind)
        im = bpy.data.images.new(kind, size, size, alpha=False, float_buffer=True); im.colorspace_settings.name = 'Non-Color'
        img_node.image = im; img2.image = im
        sc.cycles.samples = max(4, int(spp * Q))
        bpy.ops.object.bake(type='DIFFUSE', pass_filter=pf, target='IMAGE_TEXTURES', use_clear=True, margin=6)
        px = np.empty(size * size * 4, np.float32); im.pixels.foreach_get(px)
        np.save(os.path.join(OUT, f'img_{kind}.npy'), px.reshape(size, size, 4)[:, :, 0].astype(np.float16))
        print('BAKED image', kind, '%.1fs' % (time.time() - t0))
else:
    # every face on its own, pulled in a little and lifted off the surface, so corners tucked into other parts do not go black
    P, N, F, ref = [], [], [], []
    from mathutils.bvhtree import BVHTree
    av, af = [], []
    for g in G.values():
        if g.name in UNLIT or g.name == 'curtain': continue
        b0 = len(av); av.extend(g.v); af.extend(tuple(i + b0 for i in f) for f in g.f)
    tree = BVHTree.FromPolygons(av, af); moved = 0
    def buried(p, n):       # inside another solid: the first wall met on the way out is seen from behind
        h, hn, _, dist = tree.ray_cast(p, n, .35)
        return h is not None and hn.dot(n) > .15
    for g in G.values():
        if g.name in UNLIT: continue
        base = 0
        for fi, f in enumerate(g.f):
            if g.chart[fi] < 0:
                pts = [g.v[i] for i in f]; c = sum(pts, Vector()) / len(pts)
                a = kit.newell(pts)
                s = len(P)
                for k, p in enumerate(pts):
                    q = p.lerp(c, .07) + a * .0016
                    if buried(q, a):
                        L = max((c - p).length, 1e-6)
                        for step in (.02, .035, .055, .08, .12):
                            t = min(step / L, .92); q2 = p.lerp(c, t) + a * .0016
                            if not buried(q2, a): q = q2; moved += 1; break
                    P.append(q); N.append(g.n[fi][k])
                F.append(tuple(range(s, s + len(f))))
    me = bpy.data.meshes.new('proxy'); me.from_pydata(P, [], F)
    lit = me.color_attributes.new(name='lit', type='FLOAT_COLOR', domain='CORNER'); me.color_attributes.active_color = lit
    wc = me.color_attributes.new(name='col', type='FLOAT_COLOR', domain='CORNER')
    wc.data.foreach_set('color', np.full(len(P) * 4, .8, np.float32))
    me.polygons.foreach_set('use_smooth', np.ones(len(F), bool)); me.normals_split_custom_set([tuple(n) for n in N])
    me.materials.append(mat)
    px = bpy.data.objects.new('proxy', me); sc.collection.objects.link(px); objs['proxy'] = px
    for k in ('visible_diffuse', 'visible_glossy', 'visible_transmission', 'visible_shadow', 'visible_volume_scatter'): setattr(px, k, False)   # camera stays on: with every flag off Cycles skips the object
    print('PROXY corners', len(P), 'moved out of other parts', moved)
    for n in ('lid', 'cover', 'leaf0', 'leaf1'):          # what lies under them is only seen while they are open
        for k in ('visible_diffuse', 'visible_shadow'): setattr(objs[n], k, False)
    select(['proxy'])
    me.color_attributes.active_color = me.color_attributes['lit']
    out = {}
    for kind, spp in (('sun', 24), ('dusk', 24), ('sky', 140), ('bounce', 90), ('lamp', 80)):
        t0 = time.time(); pf = setup(kind)
        sc.cycles.samples = max(4, int(spp * Q))
        r = bpy.ops.object.bake(type='DIFFUSE', pass_filter=pf, target='VERTEX_COLORS', use_clear=True)
        print('BAKE result', r, 'active', me.color_attributes.active_color.name, 'render idx', me.color_attributes.render_color_index, [c.name for c in me.color_attributes])
        v = np.empty(len(P) * 4, np.float32); me.color_attributes['lit'].data.foreach_get('color', v)
        out[kind] = v.reshape(-1, 4)[:, 0].astype(np.float16)
        print('BAKED verts', kind, '%.1fs' % (time.time() - t0), 'mean %.3f max %.3f' % (out[kind].mean(), out[kind].max()))
    np.savez(os.path.join(OUT, 'verts.npz'), **out)
