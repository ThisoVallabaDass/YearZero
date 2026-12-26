"""Builds the ship and writes flat arrays (corners + triangles) for package.py. Runs in Blender."""
import sys, os, json
HERE = os.path.dirname(os.path.abspath(__file__)); sys.path.insert(0, HERE)
import numpy as np, bpy
import toblend as tb
tb.clean()
import cabin as ship, kit
G = ship.build()
os.makedirs(os.path.join(HERE, 'bake'), exist_ok=True)
data, meta = {}, []
for g in G.values():
    a = tb.arrays(g)
    me = bpy.data.meshes.new(g.name); me.from_pydata([tuple(p) for p in a['pos']], [], g.f)
    me.calc_loop_triangles()
    t = np.empty(len(me.loop_triangles) * 3, np.int32); me.loop_triangles.foreach_get('loops', t)
    face_of = np.repeat(np.arange(len(g.f)), a['counts'])
    k = g.name
    data[k + '/tri'] = t.reshape(-1, 3); data[k + '/pos'] = a['pos'][a['idx']]; data[k + '/nor'] = a['nor']; data[k + '/uv'] = a['uv']; data[k + '/uv1'] = a['uv1']
    data[k + '/tint'] = a['tint'][face_of]; data[k + '/par'] = a['par'][face_of]; data[k + '/chart'] = a['chart'][face_of]; data[k + '/face'] = face_of.astype(np.int32)
    meta.append(dict(name=k, pivot=list(g.pivot), lit=k not in ('glass', 'pane0', 'pane1', 'nilaglass', 'flames')))
np.savez(os.path.join(HERE, 'bake', 'geo.npz'), **data)
json.dump(dict(fly=[[*p, L] for p, L in ship.FLY], groups=meta, lights=[list(p) for p, _ in ship.LIGHTS], charts=ship.CHARTS), open(os.path.join(HERE, 'bake', 'geo.json'), 'w'))
print('DUMP', len(meta), 'groups', sum(len(data[m['name'] + '/tri']) for m in meta), 'tris')
