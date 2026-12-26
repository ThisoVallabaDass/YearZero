"""Turns the kit's groups into Blender meshes (for previews and for baking light)."""
import math
import numpy as np
import bpy
from mathutils import Vector, Matrix
from kit import S, SHEET, GROUPS

def srgb(h):
    c = [int(h[i:i + 2], 16) / 255 for i in (0, 2, 4)]
    return tuple(x / 12.92 if x <= .04045 else ((x + .055) / 1.055) ** 2.4 for x in c)

BASE = {'plank0': 'C49A68', 'plank1': 'B98D5C', 'plank2': 'CDA675', 'plank3': 'AE8152', 'beam0': '946641', 'beam1': '80542F', 'beam2': '6F4728',
        'navy': '1D4566', 'cream': 'EBDAB6', 'mahog': '8A4A28', 'brass': 'E0AE55', 'mould': 'DDAA52', 'rope': 'C9AC7C', 'iron': '4A4C54',
        'canvas': 'F3E7CB', 'leather': '6A3824', 'paper': 'F2E4C2', 'glass': 'FFC870', 'dark': '1C130D'}
PIC_BASE = srgb('EFDDB4')

def strip_at(v):
    y = v * SHEET
    for k, s in S.items():
        if s.y0 <= y <= s.y1: return k
    return 'dark'
LIN = {k: srgb(v) for k, v in BASE.items()}

def arrays(g):
    """Flat per-corner arrays of a group."""
    counts = np.array([len(f) for f in g.f], np.int32)
    idx = np.fromiter((i for f in g.f for i in f), np.int32)
    nor = np.array([n for r in g.n for n in r], np.float32).reshape(-1, 3)
    uv = np.array([u for r in g.uv for u in r], np.float32).reshape(-1, 2)
    uv1 = np.array([u for r in g.uv1 for u in r], np.float32).reshape(-1, 2)
    tint = np.array([(*t, 0.0) if len(t) == 3 else t for t in g.tint], np.float32)
    par = np.array(g.par, np.float32)
    chart = np.array(g.chart, np.int32)
    pos = np.array([tuple(v) for v in g.v], np.float32)
    return dict(counts=counts, idx=idx, nor=nor, uv=uv, uv1=uv1, tint=tint, par=par, chart=chart, pos=pos)

def material():
    m = bpy.data.materials.get('deck')
    if m: return m
    m = bpy.data.materials.new('deck'); m.use_nodes = True
    nt = m.node_tree; b = nt.nodes['Principled BSDF']
    a = nt.nodes.new('ShaderNodeAttribute'); a.attribute_name = 'col'
    p = nt.nodes.new('ShaderNodeAttribute'); p.attribute_name = 'parm'
    sep = nt.nodes.new('ShaderNodeSeparateColor')
    nt.links.new(p.outputs['Color'], sep.inputs[0])
    nt.links.new(a.outputs['Color'], b.inputs['Base Color'])
    nt.links.new(sep.outputs[0], b.inputs['Metallic'])
    inv = nt.nodes.new('ShaderNodeMath'); inv.operation = 'SUBTRACT'; inv.inputs[0].default_value = .85
    mulg = nt.nodes.new('ShaderNodeMath'); mulg.operation = 'MULTIPLY'; mulg.inputs[1].default_value = .6
    nt.links.new(sep.outputs[1], mulg.inputs[0]); nt.links.new(mulg.outputs[0], inv.inputs[1])
    nt.links.new(inv.outputs[0], b.inputs['Roughness'])
    nt.links.new(a.outputs['Color'], b.inputs['Emission Color'])
    ms = nt.nodes.new('ShaderNodeMath'); ms.operation = 'MULTIPLY'; ms.inputs[1].default_value = 4
    nt.links.new(sep.outputs[2], ms.inputs[0]); nt.links.new(ms.outputs[0], b.inputs['Emission Strength'])
    return m

def to_mesh(g, mat=None):
    a = arrays(g)
    me = bpy.data.meshes.new(g.name)
    me.from_pydata([tuple(p) for p in a['pos']], [], g.f)
    n = len(a['idx'])
    assert len(me.loops) == n, (g.name, len(me.loops), n)
    face_of = np.repeat(np.arange(len(g.f)), a['counts'])
    first = np.concatenate([[0], np.cumsum(a['counts'])[:-1]])
    vm = np.add.reduceat(a['uv'][:, 1], first) / a['counts']
    base = np.array([LIN[strip_at(v)] if t[3] < .5 else PIC_BASE for v, t in zip(vm, a['tint'])], np.float32)
    col = np.ones((n, 4), np.float32); col[:, :3] = (base * a['tint'][:, :3])[face_of]
    par = np.ones((n, 4), np.float32); par[:, :3] = a['par'][face_of][:, :3]
    for name, data in (('col', col), ('parm', par)):
        at = me.color_attributes.new(name=name, type='FLOAT_COLOR', domain='CORNER')
        at.data.foreach_set('color', data.ravel())
    uv = me.uv_layers.new(name='uv1')
    uv.data.foreach_set('uv', a['uv1'].ravel())
    me.polygons.foreach_set('use_smooth', np.ones(len(g.f), bool))
    me.normals_split_custom_set([tuple(x) for x in a['nor']])
    me.materials.append(mat or material())
    o = bpy.data.objects.new(g.name, me)
    bpy.context.scene.collection.objects.link(o)
    return o

def clean():
    bpy.ops.wm.read_factory_settings(use_empty=True)

def sun_dir(az, el):
    """Unit vector toward the sun; az from the bow toward starboard."""
    a, e = math.radians(az), math.radians(el)
    return Vector((math.sin(a) * math.cos(e), math.cos(a) * math.cos(e), math.sin(e)))

def add_sun(d, strength, angle=1.0, color=(1, 1, 1)):
    l = bpy.data.lights.new('sun', 'SUN'); l.energy = strength; l.angle = math.radians(angle); l.color = color
    o = bpy.data.objects.new('sun', l); o.rotation_euler = d.to_track_quat('Z', 'Y').to_euler()
    bpy.context.scene.collection.objects.link(o)
    return o

def cycles(samples, gpu=True, denoise=True):
    s = bpy.context.scene
    s.render.engine = 'CYCLES'
    s.cycles.samples = samples
    s.cycles.use_adaptive_sampling = False
    s.cycles.use_denoising = denoise
    s.cycles.max_bounces = 4; s.cycles.diffuse_bounces = 3; s.cycles.glossy_bounces = 2; s.cycles.transparent_max_bounces = 4
    s.cycles.caustics_reflective = False; s.cycles.caustics_refractive = False
    if gpu:
        cp = bpy.context.preferences.addons['cycles'].preferences
        cp.compute_device_type = 'ONEAPI'; cp.get_devices()
        for d in cp.devices: d.use = d.type == 'ONEAPI'
        s.cycles.device = 'GPU'
    else:
        s.cycles.device = 'CPU'
        s.render.threads_mode = 'FIXED'; s.render.threads = 8
