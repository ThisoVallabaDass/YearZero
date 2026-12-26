"""Mesh kit for the Captain's Deck: parts are built in their own space, given trim-sheet UVs, weighted
normals, a tint and material parameters, then placed into groups. Runs inside Blender (bpy, bmesh)."""
import math, random
import numpy as np
import bpy, bmesh
from mathutils import Vector, Matrix, Euler

PI = math.pi
TAU = 2 * math.pi

# ------------------------------------------------------------------ trim sheet (layer 0, 2048 px)
SHEET = 2048.0
class Strip:
    def __init__(s, y0, y1, len_m, h_m, layer=0):
        s.y0, s.y1, s.len_m, s.h_m, s.layer = y0, y1, len_m, h_m, layer
    def v(s, t, pad=3.0):
        a, b = s.y0 + pad, s.y1 - pad
        return (a + (b - a) * t) / SHEET

S = {
    'plank0': Strip(0, 128, 3.2, .2), 'plank1': Strip(128, 256, 3.2, .2),
    'plank2': Strip(256, 384, 3.2, .2), 'plank3': Strip(384, 512, 3.2, .2),
    'beam0': Strip(512, 640, 3.2, .2), 'beam1': Strip(640, 768, 3.2, .2), 'beam2': Strip(768, 896, 3.2, .2),
    'navy': Strip(896, 1024, 3.2, .2), 'cream': Strip(1024, 1152, 3.2, .2), 'mahog': Strip(1152, 1280, 3.2, .2),
    'brass': Strip(1280, 1344, 3.2, .1), 'mould': Strip(1344, 1408, 1.6, .05), 'rope': Strip(1408, 1472, .8, .05),
    'iron': Strip(1472, 1536, 3.2, .1), 'canvas': Strip(1536, 1792, 3.2, .4), 'leather': Strip(1792, 1856, 1.6, .05),
    'paper': Strip(1856, 1920, .8, .03), 'glass': Strip(1920, 1984, 1.6, .05), 'dark': Strip(1984, 2048, 1.6, .05),
}
# params: metal, gloss, emissive, sway
MAT = {
    'plank': (0, .10, 0, 0), 'beam': (0, .16, 0, 0), 'paint': (0, .30, 0, 0), 'mahog': (0, .45, 0, 0),
    'brass': (1, .9, 0, 0), 'gold': (.82, .8, 0, 0), 'iron': (.35, .5, 0, 0), 'rope': (0, .03, 0, 0),
    'cloth': (0, .02, 0, 0), 'paper': (0, .05, 0, 0), 'leather': (0, .3, 0, 0), 'glow': (0, .3, 1, 0), 'dark': (0, 0, 0, 0),
    'glass': (.25, 1, 0, 0),
}
STRIP_MAT = {'navy': 'paint', 'cream': 'paint', 'mahog': 'mahog', 'brass': 'brass', 'mould': 'gold', 'rope': 'rope',
             'iron': 'iron', 'canvas': 'cloth', 'leather': 'leather', 'paper': 'paper', 'glass': 'glass', 'dark': 'dark'}

def strip_mat(name):
    if name.startswith('plank'): return MAT['plank']
    if name.startswith('beam'): return MAT['beam']
    return MAT[STRIP_MAT[name]]

RNG = random.Random(7)
def rnd(a, b): return RNG.uniform(a, b)
def pick(*names): return RNG.choice(names)
PLANKS = ('plank0', 'plank1', 'plank2', 'plank3')
BEAMS = ('beam0', 'beam1', 'beam2')

def vary(amount=.07, warm=.03):
    k = 1 + rnd(-amount, amount); w = rnd(-warm, warm)
    return (k * (1 + w), k, k * (1 - w))
def mul(a, b): return tuple(x * y for x, y in zip(a, b))

# ------------------------------------------------------------------ groups
class Group:
    """Polygons with per-corner normals and UVs. `chart` >= 0 marks faces that use the light map."""
    def __init__(s, name, pivot=(0, 0, 0)):
        s.name, s.pivot = name, Vector(pivot)
        s.v, s.f, s.n, s.uv, s.uv1, s.tint, s.par, s.chart = [], [], [], [], [], [], [], []
    def tris(s): return sum(len(f) - 2 for f in s.f)

GROUPS = {}
def group(name, pivot=(0, 0, 0)):
    if name not in GROUPS: GROUPS[name] = Group(name, pivot)
    return GROUPS[name]

def newell(pts):
    """Normal of any outline, concave ones too."""
    n = Vector()
    for i, a in enumerate(pts):
        b = pts[(i + 1) % len(pts)]; n += Vector(((a.y - b.y) * (a.z + b.z), (a.z - b.z) * (a.x + b.x), (a.x - b.x) * (a.y + b.y)))
    return n.normalized() if n.length > 1e-12 else Vector((0, 0, 1))

def emit(g, verts, faces, uvs, normals, tint, par, matrix=None, chart=None):
    """tint/par: one tuple or a per-face list. chart: None or fn(world_co, world_normal) -> (id, u, v) or None."""
    base = len(g.v)
    m = matrix or Matrix.Identity(4)
    nm = m.to_3x3().inverted_safe().transposed()
    flip = m.to_3x3().determinant() < 0
    world = [m @ Vector(p) for p in verts]
    g.v.extend(world)
    for i, f in enumerate(faces):
        order = range(len(f))
        if flip: order = list(reversed(order))
        g.f.append(tuple(base + f[k] for k in order))
        ns = [(nm @ Vector(normals[i][k])).normalized() for k in order]
        g.n.append(ns)
        g.uv.append([uvs[i][k] for k in order])
        g.tint.append(tint[i] if isinstance(tint, list) else tint)
        g.par.append(par[i] if isinstance(par, list) else par)
        hit = None
        if chart:
            c = sum((world[f[k]] for k in order), Vector()) / len(f)
            fn = newell([world[f[k]] for k in order])
            hit = chart(c, fn)
        if hit:
            g.chart.append(hit[0]); g.uv1.append([hit[1](world[f[k]]) for k in order])
        else:
            g.chart.append(-1); g.uv1.append([(0, 0)] * len(f))

def weighted_normals(verts, faces, smooth):
    """Corner normals: area-weighted over the neighbouring faces that are within `smooth` degrees."""
    V = [Vector(v) for v in verts]
    fn, fa = [], []
    for f in faces:
        n = Vector()
        for i in range(len(f)):
            a, b = V[f[i]], V[f[(i + 1) % len(f)]]
            n += Vector(((a.y - b.y) * (a.z + b.z), (a.z - b.z) * (a.x + b.x), (a.x - b.x) * (a.y + b.y)))
        l = n.length
        fn.append(n / l if l > 1e-12 else Vector((0, 0, 1))); fa.append(max(l * .5, 1e-9))
    link = [[] for _ in V]
    for i, f in enumerate(faces):
        for v in f: link[v].append(i)
    lim = math.cos(math.radians(smooth))
    out = []
    for i, f in enumerate(faces):
        row = []
        for v in f:
            s = Vector()
            for j in link[v]:
                if j == i or fn[i].dot(fn[j]) >= lim: s += fn[j] * fa[j]
            row.append(s.normalized() if s.length > 1e-12 else fn[i])
        out.append(row)
    return out

def box_uv(verts, faces, axis, strip, off=None, fit=False):
    """U runs along `axis` (the grain), V across; faces across the grain reuse a short piece."""
    st = S[strip]
    off = rnd(0, 1) if off is None else off
    V = [Vector(v) for v in verts]
    lo = [min(v[k] for v in V) for k in range(3)]; hi = [max(v[k] for v in V) for k in range(3)]
    others = [k for k in range(3) if k != axis]
    out = []
    for f in faces:
        a, b, c = V[f[0]], V[f[1]], V[f[2]]
        n = (b - a).cross(c - a)
        if len(f) > 3: n += (c - a).cross(V[f[3]] - a)
        dom = max(range(3), key=lambda k: abs(n[k]))
        if dom == axis: ua, va = others[0], others[1]
        else: ua, va = axis, [k for k in others if k != dom][0]
        span = max(hi[va] - lo[va], 1e-6)
        h = max(st.h_m, span) if not fit else span
        shift = 0 if fit or span >= st.h_m else (st.h_m - span) * (hash((round(off, 3), dom)) % 97 / 97)
        out.append([(p[ua] / st.len_m + off + .13 * dom, st.v((p[va] - lo[va] + shift) / h)) for p in (V[i] for i in f)])
    return out

def bm_arrays(bm):
    bm.verts.ensure_lookup_table(); bm.verts.index_update()
    return [v.co.copy() for v in bm.verts], [tuple(v.index for v in f.verts) for f in bm.faces]

def T(loc=(0, 0, 0), rot=(0, 0, 0), scale=(1, 1, 1)):
    return Matrix.Translation(loc) @ Euler([math.radians(a) for a in rot], 'XYZ').to_matrix().to_4x4() @ Matrix.Diagonal((*scale, 1))

# ------------------------------------------------------------------ parts
def box(g, size, matrix=None, strip='beam0', bevel=.012, axis=None, tint=None, segs=1, wear=1.18, chart=None,
        smooth=62, taper=None, par=None, cuts=0, bend=None, open_bottom=False):
    """Bevelled board. taper=(sx, sy) scales the far end of `axis`. bend(co)->co deforms after cutting."""
    sx, sy, sz = size
    axis = axis if axis is not None else max(range(3), key=lambda k: size[k])
    bm = bmesh.new()
    bmesh.ops.create_cube(bm, size=1)
    for v in bm.verts: v.co = Vector((v.co.x * sx, v.co.y * sy, v.co.z * sz))
    if taper:
        o = [k for k in range(3) if k != axis]
        for v in bm.verts:
            if v.co[axis] > 0:
                v.co[o[0]] *= taper[0]; v.co[o[1]] *= taper[1]
    if open_bottom:
        bmesh.ops.delete(bm, geom=[f for f in bm.faces if f.normal.z < -.9], context='FACES')
    worn = set()
    if bevel > 0:
        b = min(bevel, min(size) * .45)
        edges = [e for e in bm.edges if not e.is_boundary]
        res = bmesh.ops.bevel(bm, geom=edges, offset=b, segments=segs, affect='EDGES', profile=.6, clamp_overlap=True)
        worn = set(res['faces'])
    if cuts:
        n = Vector((0, 0, 0)); n[axis] = 1
        for i in range(1, cuts + 1):
            p = Vector((0, 0, 0)); p[axis] = (-.5 + i / (cuts + 1)) * size[axis]
            bmesh.ops.bisect_plane(bm, geom=bm.verts[:] + bm.edges[:] + bm.faces[:], plane_co=p, plane_no=n)
        worn = {f for f in bm.faces if f.is_valid and min(e.calc_length() for e in f.edges) < bevel * 1.6 and f.calc_area() < .5 * max(size) * bevel * 3}
    bm.normal_update()
    base = tint or vary()
    k = [mul(base, (wear,) * 3) if f in worn else base for f in bm.faces]
    verts, faces = bm_arrays(bm)
    uvs = box_uv(verts, faces, axis, strip)
    normals = weighted_normals(verts, faces, smooth)
    if bend:
        verts = [bend(v) for v in verts]
        normals = weighted_normals(verts, faces, smooth)
    bm.free()
    emit(g, verts, faces, uvs, normals, k, par or strip_mat(strip), matrix, chart)

def prism(g, poly, depth, matrix=None, strip='beam0', bevel=.01, axis=0, tint=None, wear=1.18, chart=None, smooth=50, par=None, segs=1):
    """Extrude a 2D outline (x, z, counter-clockwise seen from -y) by `depth` along y, centred."""
    bm = bmesh.new()
    vs = [bm.verts.new((x, -depth / 2, z)) for x, z in poly]
    f = bm.faces.new(vs)
    ext = bmesh.ops.extrude_face_region(bm, geom=[f])
    moved = [e for e in ext['geom'] if isinstance(e, bmesh.types.BMVert)]
    bmesh.ops.translate(bm, verts=moved, vec=(0, depth, 0))
    bmesh.ops.recalc_face_normals(bm, faces=bm.faces[:])
    worn = set()
    if bevel > 0:
        bm.normal_update()
        edges = [e for e in bm.edges if len(e.link_faces) == 2 and e.calc_face_angle(0) > .6]
        res = bmesh.ops.bevel(bm, geom=edges, offset=bevel, segments=segs, affect='EDGES', profile=.6, clamp_overlap=True)
        worn = set(res['faces'])
    bm.normal_update()
    base = tint or vary()
    k = [mul(base, (wear,) * 3) if f in worn else base for f in bm.faces]
    verts, faces = bm_arrays(bm)
    uvs = box_uv(verts, faces, axis, strip)
    emit(g, verts, faces, uvs, weighted_normals(verts, faces, smooth), k, par or strip_mat(strip), matrix, chart)
    bm.free()

def lathe(g, profile, matrix=None, strip='beam0', segs=16, tint=None, par=None, smooth=48, arc=TAU, start=0.0, along=True, flute=None, chart=None):
    """Turn a profile [(radius, z), ...] around z. Radius 0 ends close the shape. flute=(count, depth)."""
    n = len(profile)
    closed = abs(arc - TAU) < 1e-6
    cols = segs if closed else segs + 1
    verts, index = [], []
    length = [0]
    for i in range(1, n): length.append(length[-1] + math.dist(profile[i], profile[i - 1]))
    for r, z in profile:
        row = []
        if r < 1e-6:
            verts.append((0, 0, z)); row = [len(verts) - 1] * cols
        else:
            for c in range(cols):
                a = start + arc * c / segs
                rr = r
                if flute: rr = r * (1 + flute[1] * (math.cos(a * flute[0]) - 1) * .5)
                verts.append((rr * math.cos(a), rr * math.sin(a), z)); row.append(len(verts) - 1)
        index.append(row)
    st = S[strip]; off = rnd(0, 1)
    faces, uvs = [], []
    maxr = max(r for r, _ in profile)
    around = min(1.0, TAU * maxr / st.h_m) if along else TAU * maxr / st.len_m
    v0 = rnd(0, 1 - around) if along and around < 1 else 0
    for i in range(n - 1):
        for c in range(segs):
            c2 = (c + 1) % cols
            q = [index[i][c], index[i][c2], index[i + 1][c2], index[i + 1][c]]
            if along:
                w = [(length[i], c / segs), (length[i], (c + 1) / segs), (length[i + 1], (c + 1) / segs), (length[i + 1], c / segs)]
                # mirror the wrap so the strip has no visible seam
                uv = [(l / st.len_m + off, st.v(v0 + around * (1 - abs(2 * t - 1)))) for l, t in w]
            else:
                w = [(length[i], c / segs), (length[i], (c + 1) / segs), (length[i + 1], (c + 1) / segs), (length[i + 1], c / segs)]
                span = max(length[-1], 1e-6)
                uv = [(t * around + off, st.v(l / span)) for l, t in w]
            keep, kuv = [], []
            for a, b in zip(q, uv):
                if a not in keep: keep.append(a); kuv.append(b)
            if len(keep) >= 3: faces.append(tuple(keep)); uvs.append(kuv)
    emit(g, verts, faces, uvs, weighted_normals(verts, faces, smooth), tint or vary(), par or strip_mat(strip), matrix, chart)

def catmull(points, per=6, closed=False):
    P = [Vector(p) for p in points]
    if len(P) < 3 and not closed:
        return [P[0].lerp(P[-1], i / per) for i in range(per + 1)]
    out = []
    n = len(P)
    rng = range(n) if closed else range(n - 1)
    for i in rng:
        p0 = P[(i - 1) % n] if closed or i > 0 else P[0] * 2 - P[1]
        p1, p2 = P[i], P[(i + 1) % n]
        p3 = P[(i + 2) % n] if closed or i + 2 < n else P[-1] * 2 - P[-2]
        for k in range(per):
            t = k / per
            out.append(.5 * ((2 * p1) + (p2 - p0) * t + (2 * p0 - 5 * p1 + 4 * p2 - p3) * t * t + (-p0 + 3 * p1 - 3 * p2 + p3) * t ** 3))
    if not closed: out.append(P[-1].copy())
    return out

def frames(path, up=Vector((0, 0, 1)), closed=False):
    """Tangent, side and up at each point, without twisting."""
    n = len(path); out = []
    for i in range(n):
        a = path[(i - 1) % n] if closed or i > 0 else path[i]
        b = path[(i + 1) % n] if closed or i < n - 1 else path[i]
        t = (b - a).normalized()
        u = up if abs(t.dot(up)) < .985 else Vector((1, 0, 0))
        s = t.cross(u).normalized()
        out.append((t, s, s.cross(t).normalized()))
    return out

def smooth_frames(path, closed=False):
    """Frames carried along the path without a jump where it runs straight up."""
    fr = frames(path, closed=closed); out = [fr[0]]
    for t, _, _ in fr[1:]:
        s = out[-1][1] - t * out[-1][1].dot(t)
        s = s.normalized() if s.length > 1e-5 else t.orthogonal().normalized()
        out.append((t, s, s.cross(t).normalized()))
    if closed and len(out) > 2:          # share out what twist is left where the ends meet
        t0, s0, u0 = fr[0]; s = out[-1][1] - t0 * out[-1][1].dot(t0); a = math.atan2(s.dot(u0), s.dot(s0)); n = len(out)
        out = [(t, (s * math.cos(-a * i / n) + u * math.sin(-a * i / n)), (u * math.cos(-a * i / n) - s * math.sin(-a * i / n))) for i, (t, s, u) in enumerate(out)]
    return out

def tube(g, path, radius, strip='rope', sides=6, tint=None, par=None, closed=False, caps=False, matrix=None, sway=None, ulen=None):
    """radius: number or fn(t). sway: fn(t) 0..1 for wind-moved ropes."""
    P = [Vector(p) for p in path]
    fr = smooth_frames(P, closed)
    n = len(P); st = S[strip]; off = rnd(0, 1)
    dist = [0]
    for i in range(1, n): dist.append(dist[-1] + (P[i] - P[i - 1]).length)
    total = max(dist[-1], 1e-6)
    if closed: total += (P[0] - P[-1]).length
    r = radius if callable(radius) else (lambda t: radius)
    verts = []
    for i, p in enumerate(P):
        _, s, u = fr[i]; rr = r(dist[i] / total)
        for k in range(sides):
            a = TAU * k / sides
            verts.append(p + s * (math.cos(a) * rr) + u * (math.sin(a) * rr))
    faces, uvs, par_list = [], [], []
    base = par or strip_mat(strip)
    ulen = ulen or st.len_m
    for i in range(n if closed else n - 1):
        j = (i + 1) % n
        u0, u1 = dist[i] / ulen + off, (dist[j] if j else total) / ulen + off
        for k in range(sides):
            k2 = (k + 1) % sides
            faces.append((i * sides + k, j * sides + k, j * sides + k2, i * sides + k2))
            uvs.append([(u0, st.v(k / sides)), (u1, st.v(k / sides)), (u1, st.v((k + 1) / sides)), (u0, st.v((k + 1) / sides))])
            par_list.append(base if not sway else (base[0], base[1], base[2], sway((dist[i] + dist[j]) / 2 / total)))
    if caps and not closed:
        a = tuple(range(sides)); b = tuple((n - 1) * sides + k for k in reversed(range(sides)))
        for cap in (a, b):
            faces.append(cap); uvs.append([(off, st.v(.5))] * sides); par_list.append(base)
    emit(g, verts, faces, uvs, weighted_normals(verts, faces, 70), tint or vary(.05), par_list, matrix)

def sweep(g, profile, path, strip='beam0', closed_profile=True, tint=None, par=None, closed=False, matrix=None, smooth=40, up=Vector((0, 0, 1)), caps=True, chart=None, flip=False, fit=False, flat_side=False):
    """Move a 2D profile [(side, up), ...] along a path (rails, mouldings, coamings)."""
    P = [Vector(p) for p in path]
    fr = frames(P, up, closed)
    if flat_side:  # keep the profile's up exactly vertical (for level mouldings on curved sides)
        fr = [(t, Vector((s.x, s.y, 0)).normalized(), up) for t, s, _ in fr]
    n, m = len(P), len(profile)
    st = S[strip]; off = rnd(0, 1)
    dist = [0]
    for i in range(1, n): dist.append(dist[-1] + (P[i] - P[i - 1]).length)
    total = dist[-1] + ((P[0] - P[-1]).length if closed else 0)
    around = [0]
    for k in range(1, m + 1): around.append(around[-1] + math.dist(profile[k % m], profile[k - 1]))
    # mitre: widen the side axis where the path bends
    verts = []
    for i, p in enumerate(P):
        t, s, u = fr[i]
        k = 1.0
        if 0 < i < n - 1 or closed:
            d = (P[(i + 1) % n] - p).normalized()
            c = abs(d.dot(t)); k = 1 / max(c, .5)
        for a, b in profile: verts.append(p + s * (a * k) + u * b)
    faces, uvs = [], []
    span = max(around[-1], 1e-6)
    h = span if fit else max(st.h_m, span)
    segs = m if closed_profile else m - 1
    for i in range(n if closed else n - 1):
        j = (i + 1) % n
        u0, u1 = dist[i] / st.len_m + off, (dist[j] if j else total) / st.len_m + off
        for k in range(segs):
            k2 = (k + 1) % m
            faces.append((i * m + k, j * m + k, j * m + k2, i * m + k2))
            v0, v1 = st.v(around[k] / h), st.v(around[k + 1] / h)
            uvs.append([(u0, v0), (u1, v0), (u1, v1), (u0, v1)])
    if caps and closed_profile and not closed:
        faces.append(tuple(range(m))); uvs.append([(off + a / st.len_m, st.v((b - min(q[1] for q in profile)) / h)) for a, b in profile])
        faces.append(tuple((n - 1) * m + k for k in reversed(range(m)))); uvs.append([(off + a / st.len_m, st.v((b - min(q[1] for q in profile)) / h)) for a, b in reversed(profile)])
    if flip:
        faces = [tuple(reversed(f)) for f in faces]; uvs = [list(reversed(u)) for u in uvs]
    emit(g, verts, faces, uvs, weighted_normals(verts, faces, smooth), tint or vary(), par or strip_mat(strip), matrix, chart)

def grid(g, fn, nu, nv, uvfn, tint=(1, 1, 1), par=(0, 0, 0, 0), smooth=70, chart=None, matrix=None, two_sided=False):
    """Surface from fn(u, v) -> point, u and v in 0..1."""
    verts = [Vector(fn(i / nu, j / nv)) for j in range(nv + 1) for i in range(nu + 1)]
    faces, uvs = [], []
    for j in range(nv):
        for i in range(nu):
            a = j * (nu + 1) + i
            faces.append((a, a + 1, a + nu + 2, a + nu + 1))
            uvs.append([uvfn(i / nu, j / nv), uvfn((i + 1) / nu, j / nv), uvfn((i + 1) / nu, (j + 1) / nv), uvfn(i / nu, (j + 1) / nv)])
    n = weighted_normals(verts, faces, smooth)
    emit(g, verts, faces, uvs, n, tint, par, matrix, chart)
    if two_sided:
        emit(g, verts, [tuple(reversed(f)) for f in faces], [list(reversed(u)) for u in uvs],
             [[-x for x in reversed(r)] for r in n], tint, par, matrix, chart)

def rounded(w, h, r, seg=3, cx=0, cz=0):
    """Rounded rectangle outline, counter-clockwise."""
    pts = []
    for (sx, sz, a0) in ((1, 1, 0), (-1, 1, 90), (-1, -1, 180), (1, -1, 270)):
        for i in range(seg + 1):
            a = math.radians(a0 + 90 * i / seg)
            pts.append((cx + sx * (w / 2 - r) + r * math.cos(a), cz + sz * (h / 2 - r) + r * math.sin(a)))
    return pts

def arch(w, h, seg=10, rise=None):
    """Door outline: straight sides, arched top; bottom centre at the origin."""
    rise = rise or w / 2
    pts = [(-w / 2, 0), (w / 2, 0), (w / 2, h - rise)]
    for i in range(1, seg):
        a = PI * i / seg
        pts.append((w / 2 * math.cos(a), h - rise + rise * math.sin(a)))
    pts.append((-w / 2, h - rise))
    return pts

def ball(g, r, matrix, strip='brass', segs=12, rings=6, **k):
    lathe(g, [(0 if i in (0, rings) else r * math.sin(PI * i / rings), -r * math.cos(PI * i / rings)) for i in range(rings + 1)], matrix, strip, segs, smooth=80, **k)

def sag(a, b, drop, n=10):
    """A rope hanging between two points."""
    a, b = Vector(a), Vector(b)
    return [a.lerp(b, i / n) - Vector((0, 0, drop * 4 * (i / n) * (1 - i / n))) for i in range(n + 1)]
