"""Joins geometry and baked light into captains_deck.glb (quantised, chunked) and light.png.
GL axes: x starboard, y up, z aft (so the bow is -z). python package.py [outdir]"""
import sys, os, json, struct
import numpy as np
from scipy.ndimage import gaussian_filter, median_filter, zoom
from PIL import Image
HERE = os.path.dirname(os.path.abspath(__file__)); OUT = sys.argv[1] if len(sys.argv) > 1 else os.path.join(HERE, 'tex')
B = os.path.join(HERE, 'bake')
geo = np.load(os.path.join(B, 'geo.npz')); meta = json.load(open(os.path.join(B, 'geo.json'))); V = np.load(os.path.join(B, 'verts.npz'))
LAMP_MAX = 3.0; BOUNCE = .9; SKY_GAIN = float(os.environ.get('SKY_GAIN', '11'))       # a room gets little of the sky: stretch what there is over the whole scale
def enc(x): return np.sqrt(np.clip(x, 0, 1))
def room(x): return np.sqrt(1 - np.exp(-SKY_GAIN * (np.maximum(x, 0) + .014)))          # bright places ease off instead of burning out

# ------------------------------------------------------------------ light map
def load(n):
    a = np.load(os.path.join(B, f'img_{n}.npy')).astype(np.float32)
    if n in ('sun', 'dusk'): return a
    m = median_filter(a, 3); return np.where((a > m * 1.35 + .01) | (a < m * .6 - .01), m, a)      # drop single wild texels
sun = load('sun')
used = (load('sky') > 2e-4).astype(np.float32)          # texels that belong to a surface
def soften(a, s, m):    # smooth noise and shadow edges without pulling in the empty texels
    w = gaussian_filter(m, s); return np.where(w > 1e-2, gaussian_filter(a * m, s) / np.maximum(w, 1e-2), a)
sky = zoom(soften(load('sky') + BOUNCE * load('bounce'), 1.4, used), 2, order=1)
lamp = zoom(soften(np.minimum(load('lamp'), 12), 1.0, used), 2, order=1)
lm = np.stack([np.clip(soften(sun, 1.25, (zoom(used, 2, order=1) > .5).astype(np.float32)), 0, 1), room(sky), enc(lamp / LAMP_MAX)], -1)     # sun as it is, the others as square roots
dusk = np.clip(soften(load('dusk'), 1.0, used), 0, 1); dusk[1018:, 1018:] = 1; Image.fromarray((dusk * 255 + .5).astype(np.uint8)).save(os.path.join(OUT, 'dusk.png'))
lm[2036:2048, 2036:2048] = 1            # white texels for everything lit per vertex
Image.fromarray((np.clip(lm, 0, 1) * 255 + .5).astype(np.uint8)).save(os.path.join(OUT, 'light.png'))
WHITE = (2042 / 2048, 2042 / 2048)

# ------------------------------------------------------------------ meshes
STRIDE = 32
bin_, views, accessors, meshes, nodes = bytearray(), [], [], [], []
def align(n=4):
    while len(bin_) % n: bin_.append(0)
def zone(c):         # c: triangle centres in ship axes -> chunk id
    x, y, z = c[:, 0], c[:, 1], c[:, 2]
    k = np.full(len(c), 9)
    k[:] = 3; k[x < -1.0] = 1; k[x > 1.0] = 2; k[y > 4.35] = 4; k[(y > 3.2) & (x < -1.0)] = 5; k[(y > 3.2) & (x > 1.0)] = 6; k[(y > 5.0) & (np.abs(x) < 1.5)] = 4; k[y < .3] = 0; k[(z > 2.42)] = 7
    return k
ZN = {0: 'door', 1: 'left', 2: 'right', 3: 'desk', 4: 'windows', 5: 'books', 6: 'globe', 7: 'ceiling'}
stats = {'verts': 0, 'tris': 0}

INKED = {'chart': (0, 0, 1024, 768), 'journal': (1024, 0, 1024, 704)}     # pictures the app writes on, in sheet pixels
def inked(tri, uv, tint):
    """Which of them this mesh shows."""
    t = tri[(tint[tri, 3] > .5).all(1)]
    if not len(t): return []
    m = uv[t].mean(1) * 2048
    return [n for n, (x, y, w, h) in INKED.items() if ((m[:, 0] > x + 8) & (m[:, 0] < x + w - 8) & (m[:, 1] > y + 8) & (m[:, 1] < y + h - 8)).any()]

def add(name, tri, arrs, pivot, extras):
    """One primitive: weld equal corners, quantise, append. Splits above 65k vertices."""
    pos, nor, uv, uv1, tint, par, light = arrs
    shows = inked(tri, uv, tint)
    if shows: extras = dict(extras, pictures=shows); print(name, 'shows', shows)
    used, inv = np.unique(tri, return_inverse=True); tri = inv.reshape(-1, 3)
    pos, nor, uv, uv1, tint, par, light = (a[used] for a in (pos, nor, uv, uv1, tint, par, light))
    c = np.array(pivot, np.float64)
    p = pos - c
    gl = np.stack([p[:, 0], p[:, 2], -p[:, 1]], 1); gn = np.stack([nor[:, 0], nor[:, 2], -nor[:, 1]], 1)
    S = float(np.abs(gl).max()) * 1.0001
    q = np.zeros(len(gl), np.dtype([('p', '<i2', 4), ('n', 'i1', 4), ('t', '<u2', 2), ('l', '<u2', 2), ('c', 'u1', 4), ('m', 'u1', 4), ('g', 'u1', 4)]))
    q['p'][:, :3] = np.round(gl / S * 32767); q['n'][:, :3] = np.round(np.clip(gn, -1, 1) * 127)
    q['t'] = np.round(np.clip(np.stack([uv[:, 0] / 4, uv[:, 1]], 1), 0, 1) * 65535); q['l'] = np.round(np.clip(uv1, 0, 1) * 65535)
    q['c'][:, :3] = np.round(np.clip(tint[:, :3] / 2, 0, 1) * 255); q['c'][:, 3] = np.round(np.clip(tint[:, 3], 0, 1) * 255)
    q['m'] = np.round(np.clip(par, 0, 1) * 255); q['g'] = np.round(np.clip(light, 0, 1) * 255)
    raw = q.view(np.dtype((np.void, STRIDE))); _, first, inv = np.unique(raw, return_index=True, return_inverse=True)
    order = np.argsort(first); rank = np.empty_like(order); rank[order] = np.arange(len(order))
    q = q[first[order]]; tri = rank[inv.reshape(-1)[tri]]
    tri = tri[(tri[:, 0] != tri[:, 1]) & (tri[:, 1] != tri[:, 2]) & (tri[:, 0] != tri[:, 2])]
    if len(q) > 65535: raise SystemExit(f'{name}: {len(q)} vertices, split the chunk')
    align(); v0 = len(bin_); bin_.extend(q.tobytes()); align(); i0 = len(bin_); bin_.extend(tri.astype('<u2').tobytes())
    views.append(dict(buffer=0, byteOffset=v0, byteLength=len(q) * STRIDE, byteStride=STRIDE, target=34962)); bv = len(views) - 1
    views.append(dict(buffer=0, byteOffset=i0, byteLength=tri.size * 2, target=34963)); bi = len(views) - 1
    def acc(off, ct, ty, **k): accessors.append(dict(bufferView=bv, byteOffset=off, componentType=ct, count=len(q), type=ty, normalized=True, **k)); return len(accessors) - 1
    mn, mx = q['p'][:, :3].min(0), q['p'][:, :3].max(0)
    attrs = dict(POSITION=acc(0, 5122, 'VEC3', min=[int(a) for a in mn], max=[int(a) for a in mx]), NORMAL=acc(8, 5120, 'VEC3'), TEXCOORD_0=acc(12, 5123, 'VEC2'), TEXCOORD_1=acc(16, 5123, 'VEC2'),
                 COLOR_0=acc(20, 5121, 'VEC4'), _PARAM=acc(24, 5121, 'VEC4'), _LIGHT=acc(28, 5121, 'VEC4'))
    accessors.append(dict(bufferView=bi, componentType=5123, count=int(tri.size), type='SCALAR'))
    meshes.append(dict(name=name, primitives=[dict(attributes=attrs, indices=len(accessors) - 1)]))
    nodes.append(dict(name=name, mesh=len(meshes) - 1, translation=[round(float(c[0]), 5), round(float(c[2]), 5), round(float(-c[1]), 5)], scale=[S] * 3, extras=extras))
    stats['verts'] += len(q); stats['tris'] += len(tri)
    return len(q), len(tri)

def shared(tri, light, *keys):
    """Corners that meet at one point with the same surface get one light value, so they can be one vertex."""
    q = np.concatenate([np.round(k.reshape(len(light), -1).astype(np.float64) * s) for k, s in keys], 1).astype(np.int64)
    _, inv = np.unique(q, axis=0, return_inverse=True); inv = inv.reshape(-1); n = np.bincount(inv).astype(np.float32); out = light.copy()
    for i in range(4): out[:, i] = (np.bincount(inv, light[:, i]) / n)[inv]
    return out

o = 0
for g in meta['groups']:
    if not g['lit']: continue
    free = geo[g['name'] + '/chart'] < 0; m = int(free.sum())
    if g['name'] == 'cover':
        i = o + np.flatnonzero(geo['cover/nor'][free][:, 2] > .9)
        top_light = np.array([np.clip(V['sun'][i], 0, 1).mean(), room(V['sky'][i] + BOUNCE * V['bounce'][i]).mean(), enc(V['lamp'][i] / LAMP_MAX).mean(), np.clip(V['dusk'][i], 0, 1).mean()], np.float32)
    o += m
o = 0
rows = []
for g in meta['groups']:
    k = g['name']
    tri, pos, nor, uv, uv1, tint, par, chart, face = (geo[f'{k}/{x}'] for x in ('tri', 'pos', 'nor', 'uv', 'uv1', 'tint', 'par', 'chart', 'face'))
    n = len(pos); light = np.ones((n, 4), np.float32); light[:, 3] = 0
    if g['lit']:
        free = chart < 0; m = int(free.sum())
        light[free, 0] = np.clip(V['sun'][o:o + m], 0, 1); light[free, 1] = room(V['sky'][o:o + m] + BOUNCE * V['bounce'][o:o + m]); light[free, 2] = enc(V['lamp'][o:o + m] / LAMP_MAX)
        light[free, 3] = np.clip(V['dusk'][o:o + m], 0, 1); light[~free, 3] = 1
        o += m
        if k == 'lid': light[:, 1] = np.maximum(light[:, 1], .52)          # its lining shows once it is open
        if k == 'drawer': light[:, 1] = np.maximum(light[:, 1], .40); light[:, 2] = np.maximum(light[:, 2], .30)
        if k == 'treasure': light[:, 1] = np.maximum(light[:, 1], .55); light[:, 2] = np.maximum(light[:, 2], .45)
        if k in ('journal', 'leaf0', 'leaf1', 'cover'): light[:] = top_light          # what the open book gets, wherever its leaves lie
    else: light[:, 2] = .28
    if k == 'curtain':   # the hem moves most, the rod and the tie-back hold the rest
        par = par.copy(); z = pos[:, 2]; par[:, 3] = np.clip((2.56 - z) / 2.06 * 1.1, 0, 1) * (1 - .8 * np.exp(-((z - 1.18) / .24) ** 2))
    if k == 'flags':     # freedom to move grows away from the staff
        par = par.copy(); near = np.argmin([np.linalg.norm(pos - np.array(f[:3]), axis=1) for f in meta['fly']], 0); fl = np.array(meta['fly'])[near]
        par[:, 3] = np.clip(((pos - fl[:, :3]) @ np.array([.8, .6, 0])) / fl[:, 3], 0, 1) ** .8
    if k == 'gull': par = par.copy(); par[:, 3] = np.where(np.abs(pos[:, 0]) > .1, np.clip(np.abs(pos[:, 0]), 0, 1), 0)
    uv1 = np.where((chart < 0)[:, None], np.array(WHITE, np.float32), uv1)
    # keep u small: every face starts between 0 and 1, whole turns are free on a tiling strip
    if (tint[:, 3] < .5).any():
        first = np.concatenate([[0], np.flatnonzero(np.diff(face)) + 1]); lo = np.floor(np.minimum.reduceat(uv[:, 0], first))
        uv = uv.copy(); uv[:, 0] -= np.repeat(lo, np.diff(np.concatenate([first, [n]]))) * (tint[:, 3] < .5)
    light = shared(tri, light, (pos, 2000), (nor, 40), (uv1, 4096), (tint, 64), (par, 64))
    arrs = (pos, nor, uv, uv1, tint, par, light)
    if k in ('ship', 'fine', 'glass'):
        z = zone(pos[tri].mean(1))
        for zi in np.unique(z):
            t = tri[z == zi]; c = (pos[t].reshape(-1, 3).min(0) + pos[t].reshape(-1, 3).max(0)) / 2
            rows.append((k + '_' + ZN[zi], *add(k + '_' + ZN[zi], t, arrs, c, dict(kind=k, zone=ZN[zi]))))
    else:
        rows.append((k, *add(k, tri, arrs, g['pivot'], dict(kind='part'))))
assert o == len(V['sun']), (o, len(V['sun']))
align()
gl = dict(asset=dict(version='2.0', generator='YearZero cabin kit'), extensionsUsed=['KHR_mesh_quantization'], extensionsRequired=['KHR_mesh_quantization'], scene=0,
          scenes=[dict(nodes=list(range(len(nodes))))], nodes=nodes, meshes=meshes, accessors=accessors, bufferViews=views, buffers=[dict(byteLength=len(bin_))],
          extras=dict(lampMax=LAMP_MAX, uvScale=4, lights=[[round(p[0], 4), round(p[2], 4), round(-p[1], 4)] for p in meta['lights']]))
js = json.dumps(gl, separators=(',', ':')).encode(); js += b' ' * (-len(js) % 4)
with open(os.path.join(OUT, 'captains_cabin.glb'), 'wb') as f:
    f.write(struct.pack('<III', 0x46546C67, 2, 12 + 8 + len(js) + 8 + len(bin_))); f.write(struct.pack('<II', len(js), 0x4E4F534A)); f.write(js); f.write(struct.pack('<II', len(bin_), 0x004E4942)); f.write(bin_)
for r in rows: print('%-18s %6d v %6d t' % r)
print('total', stats, 'glb %.2f MB' % ((len(bin_) + len(js)) / 1e6))
