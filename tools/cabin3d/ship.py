"""The ship of the Captain's Deck. X starboard, Y forward, Z up, metres. The helmsman stands near (0, 0, 0)."""
import math
from mathutils import Vector, Matrix
from kit import *
import kit

# ------------------------------------------------------------------ hull lines
QD, MD, FD = 0.0, -1.7, 0.05            # quarterdeck, main deck, forecastle deck heights
BREAK, BULK, BOW = 5.35, 12.3, 18.2     # quarterdeck edge, fore bulkhead, stem
SEA = -4.3
_HB = [(-3.4, 1.75), (-2, 2.05), (0, 2.25), (3, 2.4), (5.4, 2.5), (9, 2.55), (12.3, 2.3), (14, 1.92), (15.5, 1.42), (16.8, .82), (17.7, .32), (18.2, .04)]

def hb(y):
    """Half beam at rail height (smooth)."""
    pts = _HB
    if y <= pts[0][0]: return pts[0][1]
    for i in range(len(pts) - 1):
        (a, va), (b, vb) = pts[i], pts[i + 1]
        if y <= b:
            t = (y - a) / (b - a)
            ma = (vb - pts[max(i - 1, 0)][1]) / (b - pts[max(i - 1, 0)][0]) * (b - a)
            nx = pts[min(i + 2, len(pts) - 1)]
            mb = (nx[1] - va) / (nx[0] - a) * (b - a)
            return (2 * t ** 3 - 3 * t * t + 1) * va + (t ** 3 - 2 * t * t + t) * ma + (-2 * t ** 3 + 3 * t * t) * vb + (t ** 3 - t * t) * mb
    return pts[-1][1]

def fore_z(y): return FD + max(0, y - BULK) ** 2 * .012
def side_path(side, y0, y1, inset, z, n):
    out = []
    for i in range(n + 1):
        y = y0 + (y1 - y0) * i / n
        out.append(Vector((side * max(hb(y) - inset, .02), y, z(y) if callable(z) else z)))
    return out

# ------------------------------------------------------------------ light-map charts (2048 px atlas)
LM = 2048.0
CHARTS = {}
def planar(cid, rect, ax, ay, a0, a1, b0, b1, normal, lim=.6, inside=None):
    """Project world axes ax, ay in [a0,a1]x[b0,b1] into the pixel rect (x, y, w, h)."""
    CHARTS[cid] = rect
    x, y, w, h = rect
    n = Vector(normal)
    def uv(p):
        s = min(max((p[ax] - a0) / (a1 - a0), 0), 1); t = min(max((p[ay] - b0) / (b1 - b0), 0), 1)
        return ((x + 1.5 + s * (w - 3)) / LM, (y + 1.5 + t * (h - 3)) / LM)
    def fn(c, fnm):
        if fnm.dot(n) < lim or (inside and not inside(c)): return None
        return (cid, uv)
    return fn
def any_of(*fns):
    def f(c, n):
        for g in fns:
            r = g(c, n)
            if r: return r
        return None
    return f

CH_QD = planar(0, (0, 0, 988, 1482), 0, 1, -2.6, 2.6, -2.4, 5.4, (0, 0, 1))
CH_BULK = planar(1, (0, 1490, 988, 380), 0, 2, -2.6, 2.6, MD, .3, (0, -1, 0))
CH_SIDE_L = planar(2, (0, 1878, 988, 130), 1, 2, -2.4, 5.4, 0, 1.03, (1, 0, 0))
CH_MD = planar(3, (996, 0, 616, 780), 0, 1, -2.8, 2.8, 5.2, 12.35, (0, 0, 1))
CH_FD = planar(4, (996, 788, 390, 450), 0, 1, -2.6, 2.6, 12.0, 18.2, (0, 0, 1))
CH_STAIR = planar(5, (1394, 788, 218, 450), 0, 1, -1.35, 1.35, 5.3, 7.6, (0, 0, 1))
CH_MS_L = planar(6, (996, 1246, 720, 118), 1, 2, 5.3, 12.4, MD, MD + 1.05, (1, 0, 0))
CH_MS_R = planar(7, (996, 1372, 720, 118), 1, 2, 5.3, 12.4, MD, MD + 1.05, (-1, 0, 0))
CH_SIDE_R = planar(8, (996, 1878, 988, 130), 1, 2, -2.4, 5.4, 0, 1.03, (-1, 0, 0))
CH_SAIL = planar(11, (996, 1498, 480, 372), 0, 2, -3.0, 3.0, 3.0, 7.2, (0, -1, 0), lim=.05)
# 9 table, 10 journal are set where the furniture stands

def local_chart(cid, rect, inv, a0, a1, b0, b1, lim=.75):
    """Top projection in a furniture's own space."""
    CHARTS[cid] = rect
    x, y, w, h = rect
    up = (inv.inverted().to_3x3() @ Vector((0, 0, 1))).normalized()
    def uv(p):
        q = inv @ p
        s = min(max((q.x - a0) / (a1 - a0), 0), 1); t = min(max((q.y - b0) / (b1 - b0), 0), 1)
        return ((x + 1.5 + s * (w - 3)) / LM, (y + 1.5 + t * (h - 3)) / LM)
    return lambda c, n: (cid, uv) if n.dot(up) > lim else None

# ------------------------------------------------------------------ small shared pieces
GOLD = (1.0, .93, .78)
def fine(g):
    """Small static detail lives in its own group, so a slower phone can leave it out."""
    return group('fine') if g.name == 'ship' else g

def rivet(g, m, r=.012, strip='brass'):
    lathe(fine(g), [(r, 0), (0, r * .75)], m, strip, 6, tint=(1, 1, 1), smooth=80)

def baluster_profile(h, r=.034, lod=0):
    pts = [(.9, 0), (.9, .07), (.55, .10), (.62, .125), (.42, .16), (.62, .24), (.98, .34), (.92, .42), (.5, .56), (.40, .66), (.58, .72), (.42, .75), (.55, .80), (.9, .84), (.9, .93), (.9, 1)]
    if lod == 1: pts = [(.9, 0), (.9, .07), (.5, .12), (.62, .22), (.98, .34), (.88, .44), (.42, .66), (.6, .73), (.5, .79), (.9, .85), (.9, 1)]
    if lod == 2: pts = [(.9, 0), (.85, .08), (.5, .14), (.98, .34), (.42, .68), (.55, .78), (.9, .87), (.9, 1)]
    return [(a * r, b * h) for a, b in pts]

def moulding(g, path, z0=0.0, s=.03, strip='mould', side=1, tint=GOLD):
    """Small gilded half-round moulding along a path."""
    prof = [(0, -s / 2), (side * s * .55, -s * .38), (side * s * .75, 0), (side * s * .55, s * .38), (0, s / 2)]
    if side < 0: prof = list(reversed(prof))
    sweep(g, prof, [p + Vector((0, 0, z0)) for p in path], strip, closed_profile=False, tint=tint, flat_side=True, fit=True)

def flame(g, m, s=1.0):
    lathe(g, [(0, -.028 * s), (.012 * s, -.016 * s), (.015 * s, 0), (.010 * s, .02 * s), (.004 * s, .038 * s), (0, .05 * s)], m, 'glass', 8,
          tint=(1.3, 1.08, .62), par=(0, 0, 1, 0), smooth=80)

def lantern(g, m, s=1.0, chain=0.0, hook=True, pane=None):
    """Six-sided brass ship's lantern hanging from its ring at the local origin."""
    def at(x, y, z, r=(0, 0, 0)): return m @ T((x * s, y * s, z * s), r)
    top = -.09 - chain
    if chain:
        n = max(2, int(chain / .035))
        for i in range(n):
            a = Matrix.Rotation(PI / 2 if i % 2 else 0, 4, 'Z')
            pts = [Vector((.009 * math.cos(t), 0, .016 * math.sin(t))) for t in [TAU * k / 8 for k in range(8)]]
            tube(g, pts, .0032 * s, 'iron', 4, matrix=at(0, 0, -.02 - i * chain / n) @ a @ Matrix.Diagonal((s, s, s, 1)), closed=True, tint=(1.4, 1.25, .95), par=(.8, .8, 0, 0))
    ring = [Vector((.032 * math.cos(t), 0, .032 * math.sin(t))) for t in [TAU * k / 14 for k in range(14)]]
    tube(g, ring, .0055, 'brass', 6, closed=True, matrix=at(0, 0, top + .035) @ Matrix.Diagonal((s, s, s, 1)), tint=GOLD)
    P = lambda pts: [(a * s, b * s) for a, b in pts]
    z = top
    # roof: ogee dome with a vented cap
    lathe(g, P([(.112, z - .115), (.118, z - .108), (.116, z - .1), (.098, z - .088), (.078, z - .062), (.066, z - .04), (.05, z - .028), (.05, z - .008), (.056, z - .004), (.056, z + .001), (.03, z + .008), (.012, z + .014), (0, z + .015)]), m, 'brass', 18, tint=(1, .97, .9), smooth=42)
    # cage: six posts between two rings
    bot = z - .37
    lathe(g, P([(.0, bot - .05), (.022, bot - .05), (.03, bot - .042), (.018, bot - .034), (.05, bot - .024), (.09, bot - .016), (.108, bot - .008), (.112, bot), (.108, bot + .012), (.094, bot + .018), (.05, bot + .018), (0, bot + .018)]), m, 'brass', 18, tint=(1, .97, .9), smooth=42)
    lathe(g, P([(.1, z - .128), (.106, z - .122), (.106, z - .114), (.1, z - .108)]), m, 'brass', 18, tint=GOLD)
    for i in range(6):
        a = TAU * i / 6 + PI / 6
        x, y = .097 * math.cos(a), .097 * math.sin(a)
        tube(g, [Vector((x, y, bot + .01)), Vector((x * 1.02, y * 1.02, bot + .13)), Vector((x, y, z - .118))], .0056, 'brass', 5, matrix=m @ Matrix.Diagonal((s, s, s, 1)), tint=GOLD)
    for k in (.34, .67):
        zz = bot + .01 + (z - .125 - bot) * k
        lathe(g, P([(.0965, zz - .003), (.1005, zz), (.0965, zz + .003)]), m, 'brass', 18, tint=GOLD)
    # candle, holder and flame
    lathe(g, P([(.034, bot + .018), (.034, bot + .024), (.018, bot + .028), (.018, bot + .034), (.0165, bot + .035), (.0165, bot + .125), (.012, bot + .13), (0, bot + .127)]), m, 'paper', 10, tint=(1.1, 1.02, .85), par=(0, .2, .35, 0))
    flame(g, at(0, 0, bot + .155), s * 1.25)
    # bowed glass, drawn later as a warm film
    glass = pane or group('glass')
    lathe(glass, P([(.088, bot + .02), (.0935, bot + .07), (.0945, bot + .13), (.0935, bot + .19), (.088, z - .12)]), m, 'glass', 12, tint=(1, .8, .42), par=(0, 1, .5, 0), smooth=80)
    return m @ Vector((0, 0, (bot + .16) * s))

LIGHTS = []   # (position, power)

def head(g, m, r, n=5, tone=(1, 1, 1), turn=0.0):
    """The round end of a cask: parallel boards with dark seams."""
    m = m @ T((0, 0, 0), (0, 0, turn)); w = 2 * r / n
    lathe(g, [(r, -.004), (0, -.004)], m, 'dark', 14, tint=(.8, .7, .6), par=(0, 0, 0, 0))
    for i in range(n):
        a, b = -r + i * w + .0022, -r + (i + 1) * w - .0022; ys = [a + (b - a) * k / 3 for k in range(4)]
        right = [(math.sqrt(max(r * r - y * y, 0)), y) for y in ys]; pts = right + [(-x, y) for x, y in reversed(right)]
        pts = [p for k, p in enumerate(pts) if k == 0 or math.dist(p, pts[k - 1]) > 1e-4]
        if math.dist(pts[0], pts[-1]) < 1e-4: pts.pop()
        st = S[pick(*BEAMS)]; off = rnd(0, 1); zz = rnd(-.001, .001)
        emit(g, [Vector((x, y, zz)) for x, y in pts], [tuple(range(len(pts)))], [[(off + x / 3.2, st.v((y - a) / max(w, 1e-6))) for x, y in pts]], [[Vector((0, 0, 1))] * len(pts)], mul(vary(.10, .03), tone), strip_mat('beam0'), m)


def rail_run(g, path, h, post_every=None, spacing=.18, chart=None, cap_w=.13, low=.0, strip='mahog', lod=0):
    """Balusters between a foot board and a moulded cap rail along a path of points at deck height."""
    P = [Vector(p) for p in path]
    d = [0]
    for i in range(1, len(P)): d.append(d[-1] + (P[i] - P[i - 1]).length)
    def at(s):
        for i in range(1, len(P)):
            if s <= d[i] or i == len(P) - 1:
                t = (s - d[i - 1]) / max(d[i] - d[i - 1], 1e-6)
                p = P[i - 1].lerp(P[i], min(max(t, 0), 1)); q = (P[i] - P[i - 1])
                return p, math.atan2(q.y, q.x)
    n = max(1, round(d[-1] / spacing))
    prof = baluster_profile(h - .11 - low, lod=lod)
    for i in range(n):
        p, a = at((i + .5) * d[-1] / n)
        lathe(g, prof, Matrix.Translation(p + Vector((0, 0, .045 + low))) @ Matrix.Rotation(a, 4, 'Z'), 'cream', (8, 7, 6)[lod], tint=vary(.04, .01), smooth=40)
    w = cap_w / 2
    foot = [(-w * .8, 0), (w * .8, 0), (w * .8, .035), (w * .6, .048), (-w * .6, .048), (-w * .8, .035)]
    sweep(g, foot, [p + Vector((0, 0, low)) for p in P], strip, tint=vary(.04), flat_side=True)
    cap = [(-w * .55, 0), (w * .55, 0), (w * .75, .014), (w, .022), (w, .046), (w * .82, .06), (w * .4, .068), (-w * .4, .068), (-w * .82, .06), (-w, .046), (-w, .022), (-w * .75, .014)]
    sweep(g, cap, [p + Vector((0, 0, h - .068)) for p in P], strip, tint=(1.05, 1.0, .95), flat_side=True, smooth=50)

def newel(g, x, y, z, h=1.18, w=.15, ball_top=True, tint=None):
    m = T((x, y, z))
    t = tint or vary(.03)
    box(g, (w * 1.25, w * 1.25, .12), m @ T((0, 0, .06)), 'navy', .012, axis=2, tint=t)
    box(g, (w, w, h - .12), m @ T((0, 0, .12 + (h - .12) / 2)), 'navy', .014, axis=2, tint=t)
    for s in (-1, 1):   # raised gilt panels
        box(g, (w * .56, .012, h * .5), m @ T((0, s * w / 2, h * .5)), 'cream', .005, axis=2, tint=(1, .97, .9))
        box(g, (.012, w * .56, h * .5), m @ T((s * w / 2, 0, h * .5)), 'cream', .005, axis=2, tint=(1, .97, .9))
    for zz in (.13, h - .02):
        sq = [Vector((a * w / 2, b * w / 2, 0)) for a, b in ((-1, -1), (1, -1), (1, 1), (-1, 1))]
        prof = [(0, -.014), (.012, -.010), (.017, 0), (.012, .010), (0, .014)]
        sweep(g, prof, [m @ (p + Vector((0, 0, zz))) for p in sq], 'mould', closed_profile=False, closed=True, tint=GOLD, fit=True, flat_side=True)
    box(g, (w * 1.35, w * 1.35, .035), m @ T((0, 0, h + .012)), 'navy', .012, axis=0, tint=t)
    if ball_top:
        lathe(g, [(.045, 0), (.05, .01), (.03, .022), (.022, .034), (.05, .052), (.066, .085), (.062, .118), (.038, .146), (.012, .158), (.008, .172), (0, .178)], m @ T((0, 0, h + .028)), 'brass', 16, tint=GOLD, smooth=50)

# ------------------------------------------------------------------ decks, sides, rails
def planks(g, x0, x1, y0, y1, z, width=.2, clip=None, chart=None, gap=.007, lengths=(2.2, 3.4), thick=.05, nails=False, hole=None):
    """Boards laid fore and aft with staggered butts, cut to the hull line."""
    n = round((x1 - x0) / width)
    w = (x1 - x0) / n
    for i in range(n):
        cx = x0 + (i + .5) * w
        y = y0 - rnd(0, lengths[0])
        while y < y1:
            L = rnd(*lengths)
            a, b = max(y, y0), min(y + L, y1)
            y += L
            if b - a < .12: continue
            if clip:   # trim where the hull narrows
                outer = abs(cx) - w * .5
                if outer > max(hb(a), hb(b)): continue
                while b - a > .2 and hb(b) < outer: b -= .1
            if hole and cx + w / 2 > hole[0] and cx - w / 2 < hole[1] and b > hole[2] and a < hole[3]:      # boards stop at the hatch
                for a2, b2 in ((a, hole[2]), (hole[3], b)):
                    if b2 - a2 > .05: box(g, (w - gap, b2 - a2 - gap, thick), T((cx, (a2 + b2) / 2, z - thick / 2)), pick(*PLANKS), .0045, axis=1, tint=vary(.13, .05), chart=chart, wear=1.12, open_bottom=True)
                continue
            zz = z((a + b) / 2) if callable(z) else z
            tilt = math.degrees(math.atan2(z(b) - z(a), b - a)) if callable(z) else 0
            strip = pick(*PLANKS); cy = (a + b) / 2; cut = {}
            if clip and max(abs(cx) + w * .5 - hb(y1_) + .07 for y1_ in (a, cy, b)) > 0:      # sawn to the curve of the side
                def saw(p, cx=cx, cy=cy):
                    lim = hb(cy + p.y) - .07; x = min(max(cx + p.x, -lim), lim); return Vector((x - cx, p.y, p.z))
                cut = dict(cuts=5, bend=saw)
            box(g, (w - gap, b - a - gap, thick), T((cx, cy, zz - thick / 2 + rnd(-.0012, .0012)), (tilt, 0, 0)), strip, .0045, axis=1, tint=vary(.13, .05), chart=chart, wear=1.12, open_bottom=True, **cut)
            # treenails at the butts, near enough to be seen
            if nails and b - a > .5:
                for yy in (a + .06, b - .06):
                    for sx in (-.28, .28):
                        lathe(group('fine'), [(.0095, 0), (0, .0014)], T((cx + sx * w, yy, zz + .0004)), 'dark', 6, tint=(1.5, 1.2, .9), par=(0, .1, 0, 0))

def decks(g):
    planks(g, -2.4, 2.4, -3.3, BREAK, QD, .2, clip=True, chart=CH_QD, nails=True)
    hx, hy0, hy1 = HATCH_W / 2 + .02, HATCH_Y - HATCH_D / 2 - .02, HATCH_Y + HATCH_D / 2 + .02
    planks(g, -2.6, 2.6, BREAK, BULK, MD, .2, clip=True, chart=CH_MD, lengths=(2.4, 3.6), hole=(-hx, hx, hy0, hy1))
    planks(g, -2.4, 2.4, BULK, BOW - .3, fore_z, .2, clip=True, chart=CH_FD, lengths=(1.6, 2.6))
    # pitch under the seams
    for z, y0, y1, w, xa, xb in ((QD - .012, -3.3, BREAK, 2.4, -1, 1), (MD - .012, BREAK - .2, hy0, 2.6, -1, 1), (MD - .012, hy1, BULK, 2.6, -1, 1), (MD - .012, hy0, hy1, 2.6, -1, -hx), (MD - .012, hy0, hy1, 2.6, hx, 1)):
        def seam(u, v):
            y = y0 + (y1 - y0) * v; lim = min(w, hb(y) - .08); a = -lim if xa == -1 else xa; b = lim if xb == 1 else xb
            return (a + (b - a) * u, y, z)
        grid(g, seam, 2, 4, lambda u, v: (u, S['dark'].v(.5)), tint=(.7, .6, .55), par=(0, .25, 0, 0))
    grid(g, lambda u, v: ((2 * u - 1) * max(min(2.3, hb(BULK + (BOW - BULK) * v) - .08), .01), BULK + (BOW - BULK) * v, fore_z(BULK + (BOW - BULK) * v) - .046), 2, 14, lambda u, v: (u, S['dark'].v(.5)), tint=(.7, .6, .55), par=(0, .25, 0, 0))

def quarterdeck_sides(g):
    for s in (-1, 1):
        ch = CH_SIDE_L if s < 0 else CH_SIDE_R
        n = 14
        # solid lower wall with panels, then balusters and cap
        face = side_path(s, -3.3, BREAK, .10, 0, n)
        wall = [(0, 0), (s * .10, 0), (s * .10, .46), (0, .46)]
        if s > 0: prof = [(-.0, 0), (.10, 0), (.10, .46), (0, .46)]
        else: prof = [(-.10, 0), (0, 0), (0, .46), (-.10, .46)]
        sweep(g, prof, face, 'navy', tint=(1, 1, 1), flat_side=True, chart=ch, smooth=30)
        water = [(-.09, 0), (.09, 0), (.09, .05), (.05, .075), (-.05, .075), (-.09, .05)]
        sweep(g, water, side_path(s, -3.3, BREAK, .14, 0, n), 'beam1', tint=vary(.04), flat_side=True)
        moulding(g, side_path(s, -3.3, BREAK, .10, 0, n), .40, .034, side=-s)
        moulding(g, side_path(s, -3.3, BREAK, .10, 0, n), .13, .022, side=-s)
        # cream inset panels between the frames
        ys = [-2.9 + i * .83 for i in range(10)]
        for i, y in enumerate(ys):
            yy = y + .415
            if yy > BREAK - .3: continue
            ang = math.degrees(math.atan2(hb(yy + .3) - hb(yy - .3), .6)) * -s
            box(g, (.014, .60, .19), T((s * (hb(yy) - .105), yy, .265), (0, 0, ang)), 'cream', .006, axis=1, tint=(.98, .95, .88), chart=ch)
        rail_run(g, side_path(s, .3, BREAK - .02, .05, .46, 9), .56, spacing=.20, lod=1)
        rail_run(g, side_path(s, -3.3, .3, .05, .46, 5), .56, spacing=.30, lod=2)
        for y in (-2.0, -.1, 1.8, 3.6):
            newel(g, s * (hb(y) - .05), y, 0, 1.02, .13)
        newel(g, s * (hb(BREAK) - .05), BREAK - .02, 0, 1.12, .15)
        # belaying pins with coiled ropes hung on them
        for y in (2.45, 2.9, 4.2, 4.65):
            x = s * (hb(y) - .10)
            lathe(g, [(.011, -.16), (.013, -.02), (.02, 0), (.018, .05), (.024, .1), (.014, .135), (0, .14)], T((x - s * .03, y, .92), (0, 0, 0)), 'mahog', 6, tint=vary())
            for k in range(3):
                r = .10 + .015 * k
                pts = [Vector((x - s * (.045 + .012 * k), y + r * .62 * math.cos(t), .78 - .04 * k + r * 1.25 * math.sin(t))) for t in [TAU * q / 12 for q in range(12)]]
                tube(fine(g), pts, .011, 'rope', 4, closed=True, tint=vary(.08))

def break_rail(g):
    """The after edge of the main deck: rails either side of the wide stair."""
    for s in (-1, 1):
        x0, x1 = s * 1.42, s * (hb(BREAK) - .1)
        rail_run(g, [Vector((x0, BREAK - .04, 0)), Vector((x1, BREAK - .04, 0))] if s > 0 else [Vector((x1, BREAK - .04, 0)), Vector((x0, BREAK - .04, 0))], 1.0)
        newel(g, s * 1.36, BREAK - .04, 0, 1.12, .17)
    # edge board and fascia
    box(g, (4.9, .16, .07), T((0, BREAK + .02, -.032)), 'mahog', .016, axis=0, tint=(1, .96, .9), chart=None)
    box(g, (5.0, .06, 1.6), T((0, BREAK + .06, -.86)), 'navy', .01, axis=0, tint=(.9, .9, .95))
    moulding(g, [Vector((-2.5, BREAK - .06, -.06)), Vector((2.5, BREAK - .06, -.06))], 0, .03, side=-1)

def stairs(g):
    n, run, rise = 7, .27, -MD / 7.0
    for i in range(1, n):
        y = BREAK + .06 + i * run
        z = -i * rise
        box(g, (2.5, run + .05, .055), T((0, y - run / 2 + .02, z - .028)), pick(*PLANKS), .012, axis=0, tint=vary(.08), chart=CH_STAIR, wear=1.25)
        box(g, (2.46, .03, rise), T((0, y - run + .03, z + rise / 2 - .03)), 'navy', .004, axis=0, tint=(.95, .95, 1))
        box(g, (2.4, .014, .02), T((0, y + .03, z - .03)), 'brass', .004, axis=0, tint=GOLD)
    for s in (-1, 1):
        a = Vector((s * 1.29, BREAK + .05, -.10)); b = Vector((s * 1.29, BREAK + .06 + n * run, MD + .02))
        prof = [(-.045, -.22), (.045, -.22), (.045, .10), (.03, .125), (-.03, .125), (-.045, .10)]
        sweep(g, prof, [a, b], 'navy', tint=(1, 1, 1), flat_side=True)
        # hand rail on turned posts
        h0, h1 = a + Vector((0, 0, .92)), b + Vector((0, 0, .92))
        cap = [(-.045, 0), (.045, 0), (.055, .02), (.045, .045), (.02, .055), (-.02, .055), (-.045, .045), (-.055, .02)]
        sweep(g, cap, [h0, h1], 'mahog', tint=(1.05, 1, .95), flat_side=True, smooth=50)
        for i in range(1, 9):
            p = a.lerp(b, i / 9)
            lathe(g, baluster_profile(.80, .03, 2), T((p.x, p.y, p.z + .12)), 'cream', 6, tint=vary(.04, .01), smooth=40)
        newel(g, s * 1.29, BREAK + .06 + n * run + .04, MD, 1.05, .14)

def main_sides(g):
    for s in (-1, 1):
        ch = CH_MS_L if s < 0 else CH_MS_R
        n = 12
        prof = [(0, 0), (.12, 0), (.12, .92), (0, .92)] if s > 0 else [(-.12, 0), (0, 0), (0, .92), (-.12, .92)]
        sweep(g, prof, side_path(s, BREAK, BULK, .12, MD, n), 'navy', tint=(1, 1, 1), flat_side=True, chart=ch, smooth=30)
        water = [(-.09, 0), (.09, 0), (.09, .05), (.05, .08), (-.05, .08), (-.09, .05)]
        sweep(g, water, side_path(s, BREAK, BULK, .17, MD, n), 'beam1', tint=vary(.04), flat_side=True)
        cap = [(-.11, 0), (.11, 0), (.13, .02), (.13, .05), (.10, .07), (-.10, .07), (-.13, .05), (-.13, .02)]
        sweep(g, cap, side_path(s, BREAK, BULK, .06, MD + .92, n), 'mahog', tint=(1.04, 1, .95), flat_side=True, smooth=50)
        moulding(g, side_path(s, BREAK, BULK, .12, MD, n), .84, .034, side=-s)
        moulding(g, side_path(s, BREAK, BULK, .12, MD, n), .20, .024, side=-s)
        for i in range(8):   # frames
            y = BREAK + .35 + i * .88
            box(g, (.07, .11, .86), T((s * (hb(y) - .15), y, MD + .44)), 'beam2', .014, axis=2, tint=vary(.05))
        for y in (6.35, 7.2, 10.9, 11.6):   # coiled ropes on pins
            x = s * (hb(y) - .15)
            for k in range(3):
                r = .13 + .012 * k
                pts = [Vector((x - s * (.05 + .014 * k), y + r * .6 * math.cos(t), MD + .62 - .03 * k + r * 1.2 * math.sin(t))) for t in [TAU * q / 12 for q in range(12)]]
                tube(fine(g), pts, .014, 'rope', 4, closed=True, tint=vary(.08))

def hull_shell(g):
    """Outside planking down to the water: navy with gilt stripes, seen in the entrance and when looking over the side."""
    def pt(s, y, t):
        top = (QD + .50) if y < BREAK else (MD + .95 if y < BULK else fore_z(y) + .5)
        z = top + (SEA - .5 - top) * t
        b = hb(y)
        tum = .16 * math.sin(PI * min(t * 1.25, 1))          # slight tumblehome, then in to the keel
        w = b + tum - .55 * max(0, t - .45) ** 1.6 * b
        flare = max(0, y - 14) / 4
        w *= 1 - .42 * flare * t
        return Vector((s * max(w, .02), y + .5 * flare * (1 - t), z))
    ys = [-3.4 + (BOW + 3.4) * i / 40 for i in range(41)]
    for s in (-1, 1):
        rows = 12
        for j in range(rows):
            strip = 'cream' if j in (3,) else 'navy'
            t0, t1 = j / rows, (j + 1) / rows
            verts, faces, uvs = [], [], []
            for i, y in enumerate(ys): verts += [pt(s, y, t0), pt(s, y, t1)]
            st = S[strip]
            for i in range(40):
                q = (2 * i, 2 * i + 2, 2 * i + 3, 2 * i + 1)
                u = [(ys[i] / st.len_m, st.v(0)), (ys[i + 1] / st.len_m, st.v(0)), (ys[i + 1] / st.len_m, st.v(1)), (ys[i] / st.len_m, st.v(1))]
                if s > 0: q = tuple(reversed(q)); u = u[::-1]
                faces.append(q); uvs.append(u)
            emit(g, verts, faces, uvs, weighted_normals(verts, faces, 60), vary(.05, .01), strip_mat(strip))
        for t in (.0, .245, .34):
            path = [pt(s, y, t) for y in ys]
            sweep(g, [(-.03, -.03), (.03, -.03), (.045, 0), (.03, .03), (-.03, .03), (-.045, 0)], path, 'mould', tint=GOLD, flat_side=True, fit=True, par=MAT['gold'])
    # transom
    y = -3.4
    pts = [pt(-1, y, t / 12) for t in range(13)] + [pt(1, y, t / 12) for t in range(12, -1, -1)]
    verts = [Vector((p.x, p.y, p.z)) for p in pts]
    faces = [(i, i + 1, 24 - i, 25 - i) for i in range(12)]
    uvs = [[(verts[k].x / 3.2, S['navy'].v((verts[k].z * .37) % 1)) for k in f] for f in faces]
    emit(g, verts, faces, uvs, weighted_normals(verts, faces, 30), (1, 1, 1), strip_mat('navy'))

# ------------------------------------------------------------------ forecastle: doors, rail, bow
DOORS = [(-1.42, 'door0'), (1.42, 'door1')]
DOOR_W, DOOR_H = .84, 1.42

def bulkhead(g):
    """Fore bulkhead with three arched doors, pilasters, a cornice and lanterns between the doors."""
    top = FD - .02
    H = top - MD
    # wall as boards, leaving the arches open
    n = 26
    X0, X1 = -2.34, 2.34
    w = (X1 - X0) / n
    def door_top(x):
        for dx, _ in DOORS:
            d = abs(x - dx)
            if d < DOOR_W / 2: return DOOR_H - DOOR_W / 2 + math.sqrt(max((DOOR_W / 2) ** 2 - d * d, 0))
        return 0
    for i in range(n):
        cx = X0 + (i + .5) * w
        xs = [cx - w / 2 + w * k / 5 for k in range(6)]
        for dx, _ in DOORS:
            for e in (dx - DOOR_W / 2, dx + DOOR_W / 2):
                if xs[0] < e < xs[-1]: xs += [e - .0005, e + .0005]
        xs = sorted(xs); low = [(x, max(door_top(x) + .012, 0) if door_top(x) > 0 else 0) for x in xs]
        pts = [low[0]] + [p for k, p in enumerate(low[1:], 1) if k == len(low) - 1 or p[1] > 0 or low[k - 1][1] > 0 or low[k + 1][1] > 0] + [(xs[-1], H), (xs[0], H)]
        prism(g, pts, .05, T((0, BULK + .03, MD)), 'navy', .005, axis=2, tint=vary(.05, .01), chart=CH_BULK, wear=1.3)
    for dx, _ in DOORS:
        rim = [(dx + x, z) for x, z in arch(DOOR_W + .02, DOOR_H + .01, 14)]; rim = rim[1:] + rim[:1]         # inside of the arch
        for (xa, za), (xb, zb) in zip(rim[:-1], rim[1:]):
            q = [Vector((xa, BULK, MD + za)), Vector((xa, BULK + .10, MD + za)), Vector((xb, BULK + .10, MD + zb)), Vector((xb, BULK, MD + zb))]
            n = (q[1] - q[0]).cross(q[2] - q[0]).normalized(); mid = Vector((dx, BULK, MD + .7)) - q[0]
            if n.dot(mid) < 0: q = q[::-1]; n = -n
            st = S['beam2']; emit(g, q, [(0, 1, 2, 3)], [[(.1, st.v(.1)), (.14, st.v(.1)), (.14, st.v(.6)), (.1, st.v(.6))]], [[n] * 4], (.9, .85, .8), strip_mat('beam2'))
    rooms(g)
    st = S['beam2']
    for dx, _ in DOORS:                 # the stop each door closes against: it covers the gap round the leaf
        o, i = arch(DOOR_W + .06, DOOR_H + .03, 14), arch(DOOR_W - .07, DOOR_H - .035, 14); o, i = o[1:] + o[:1], i[1:] + i[:1]; y = BULK + .040
        for k in range(len(o) - 1):
            a, b, c, e = (Vector((dx + p[0], y, MD + p[1])) for p in (o[k], o[k + 1], i[k + 1], i[k])); q = [a, b, c, e]; n = newell(q)
            if n.y > 0: q = q[::-1]; n = -n
            emit(g, q, [(0, 1, 2, 3)], [[(.3, st.v(.1)), (.36, st.v(.1)), (.36, st.v(.5)), (.3, st.v(.5))]], [[n] * 4], (.8, .74, .7), strip_mat('beam2'))
            q = [e, c, c + Vector((0, .05, 0)), e + Vector((0, .05, 0))]; n = newell(q); mid = Vector((dx, y, MD + .7)) - q[0]
            if n.dot(mid) < 0: q = q[::-1]; n = -n
            emit(g, q, [(0, 1, 2, 3)], [[(.3, st.v(.5)), (.36, st.v(.5)), (.36, st.v(.9)), (.3, st.v(.9))]], [[n] * 4], (.8, .74, .7), strip_mat('beam2'))
    for dx, _ in DOORS:
        # stone-grey threshold and gilded arch surround
        box(g, (DOOR_W + .26, .16, .05), T((dx, BULK - .04, MD + .025)), 'mahog', .014, axis=0, tint=(.95, .9, .85))
        outer, inner = arch(DOOR_W + .20, DOOR_H + .10, 14), arch(DOOR_W, DOOR_H, 14)
        for k in range(1, len(outer)):   # surround in blocks, like a carved frame
            a, b = outer[k], outer[(k + 1) % len(outer)]
            c, d = inner[(k + 1) % len(inner)], inner[k]
            if k == len(outer) - 1: b, c = outer[0], inner[0]
            prism(g, [a, b, c, d], .09, T((dx, BULK - .02, MD)), 'mahog', .008, axis=0, tint=vary(.05), chart=CH_BULK)
        path = [Vector((dx + x * 1.0, BULK - .068, MD + z)) for x, z in arch(DOOR_W + .10, DOOR_H + .05, 18)[1:]] + [Vector((dx - (DOOR_W + .10) / 2, BULK - .068, MD))]
        tube(g, path, .013, 'brass', 6, tint=GOLD)
        # keystone: small gilded star shell
        prism(g, star(8, .085, .04), .03, T((dx, BULK - .085, MD + DOOR_H + .10)), 'brass', .006, tint=GOLD)
    # pilasters and cornice
    for x in (-2.2, -.70, .70, 2.2):
        box(g, (.16, .07, H - .02), T((x, BULK - .015, MD + H / 2)), 'mahog', .014, axis=2, tint=vary(.04), chart=CH_BULK)
        box(g, (.20, .10, .10), T((x, BULK - .02, MD + .05)), 'mahog', .014, axis=0, tint=vary(.04))
        box(g, (.20, .11, .09), T((x, BULK - .02, MD + H - .16)), 'cream', .014, axis=0, tint=(1, .96, .88))
        box(g, (.08, .012, H * .5), T((x, BULK - .055, MD + H * .46)), 'cream', .004, axis=2, tint=(1, .96, .88))
    corn = [(-.02, 0), (.10, 0), (.13, .03), (.13, .055), (.17, .08), (.17, .12), (-.02, .12)]
    sweep(g, [(-a, b) for a, b in reversed(corn)], [Vector((2.42, BULK, FD - .13)), Vector((-2.42, BULK, FD - .13))][::-1], 'mahog', tint=(1.05, 1, .95), flat_side=True, flip=False, smooth=35)
    moulding(g, [Vector((-2.4, BULK - .0, 0)), Vector((2.4, BULK, 0))], FD - .16, .03, side=-1)
    for x in (-.725, .725):   # bracket lanterns
        y = BULK - .30
        arm = catmull([(x, BULK - .05, MD + 1.22), (x, BULK - .10, MD + 1.40), (x, BULK - .22, MD + 1.47), (x, y, MD + 1.42)], 5)
        tube(g, arm, .010, 'iron', 6, tint=(1.3, 1.2, 1.05))
        curl = [Vector((x, BULK - .12 - .045 * math.cos(t) * (1 - t / 9), MD + 1.33 + .045 * math.sin(t) * (1 - t / 9))) for t in [i * .5 for i in range(13)]]
        tube(g, curl, .006, 'iron', 5, tint=(1.3, 1.2, 1.05))
        LIGHTS.append((lantern(g, T((x, y, MD + 1.42)), .82), .8))
    crest(g, Vector((0, BULK - .02, MD + .92)), .40)

def picture(g, m, pic, w, h):
    """A flat picture facing -y, in a gilded frame."""
    f = pic_uv(pic); P = [(-w / 2, 0, -h / 2), (w / 2, 0, -h / 2), (w / 2, 0, h / 2), (-w / 2, 0, h / 2)]
    emit(g, [Vector(p) for p in P], [(0, 1, 2, 3)], [[f(0, 0), f(1, 0), f(1, 1), f(0, 1)]], [[Vector((0, -1, 0))] * 4], (.95, .92, .88, PIC), (0, .1, 0, 0), m)
    for s in (-1, 1):
        box(g, (w + .07, .03, .035), m @ T((0, .004, s * (h / 2 + .016))), 'mould', .006, axis=0, tint=GOLD, par=MAT['gold'])
        box(g, (.035, .03, h), m @ T((s * (w / 2 + .016), .004, 0)), 'mould', .006, axis=2, tint=GOLD, par=MAT['gold'])

def rooms(g):
    """What an open door shows: the captain's cabin to port, the navigation room to starboard. Small, warm and lit."""
    top = MD + 1.68
    for dx, name in DOORS:
        g = group('room' + name[-1], (dx, BULK + .7, MD + .8))          # drawn only while its door is open
        x0, x1, y0, y1 = dx - .64, dx + .64, BULK + .06, BULK + 1.42; ym, D = (y0 + y1) / 2, y1 - y0
        shell(g, x0 - .03, x1 + .03, y0 - .02, y1 + .03, MD - .04, top + .05, leave=('near',))
        for i in range(6): box(g, (.21, D, .03), T((x0 + .107 + i * .2133, ym, MD - .012)), pick(*PLANKS), .004, axis=1, tint=vary(.10))
        for i in range(7): box(g, (.182, .03, 1.7), T((x0 + .0915 + i * .1829, y1, MD + .84)), 'mahog', .005, axis=2, tint=vary(.06))
        for x in (x0, x1):
            for k in range(5): box(g, (.03, D, .338), T((x, ym, MD + .17 + k * .338)), 'beam1', .005, axis=1, tint=mul(vary(.06), (1.1, 1.05, 1)), cuts=2)
        box(g, (1.3, D, .03), T((dx, ym, top + .01)), 'beam2', 0, axis=1, tint=(.9, .85, .8), cuts=2)
        for yy in (y0 + .35, y0 + .95): box(g, (1.26, .08, .09), T((dx, yy, top - .05)), 'beam0', .012, axis=0, tint=vary(.04), cuts=2)
        box(g, (.78, .92, .008), T((dx, ym - .05, MD + .008)), 'canvas', .002, axis=1, tint=(.92, .64, .26))
        box(g, (.68, .82, .008), T((dx, ym - .05, MD + .013)), 'canvas', .002, axis=1, tint=(.62, .13, .10))
        LIGHTS.append((lantern(g, T((dx + (.30 if name == 'door0' else -.30), y0 + .95, top - .09)), .70), 1.0))
        if name == 'door0':     # a stern window over a writing desk
            c = Vector((dx - .06, y1 - .02, MD + 1.13))
            lathe(g, [(.21, 0), (0, .002)], Matrix.Translation(c) @ Matrix.Rotation(PI / 2, 4, 'X'), 'glass', 24, tint=(.42, .74, .98), par=(0, .8, .55, 0))
            tube(g, [c + Vector((.215 * math.cos(t), -.012, .215 * math.sin(t))) for t in [TAU * k / 28 for k in range(28)]], .024, 'brass', 6, closed=True, tint=GOLD)
            for r in (0, 90): box(g, (.41, .016, .018), Matrix.Translation(c + Vector((0, -.012, 0))) @ Matrix.Rotation(math.radians(r), 4, 'Y'), 'brass', .004, axis=0, tint=GOLD)
            box(g, (.86, .36, .035), T((dx, y1 - .21, MD + .66)), 'mahog', .008, axis=0, tint=(1.1, 1.05, 1), cuts=2)
            for s in (-1, 1): box(g, (.05, .30, .64), T((dx + s * .38, y1 - .21, MD + .33)), 'mahog', .008, axis=2, tint=(1, .95, .9))
            box(g, (.20, .14, .035), T((dx - .10, y1 - .24, MD + .70), (0, 0, 12)), 'leather', .006, axis=0, tint=(1.5, .7, .55))
            lathe(g, [(.03, 0), (.03, .008), (.012, .014), (.012, .10), (0, .10)], T((dx + .20, y1 - .22, MD + .678)), 'paper', 10, tint=(1.1, 1.02, .85), par=(0, .2, .35, 0)); flame(g, T((dx + .20, y1 - .22, MD + .81)))
        else:                   # a great chart and a globe
            picture(g, T((dx + .02, y1 - .02, MD + 1.12)), 'chart', .84, .60)
            c = Vector((dx + .20, y1 - .36, MD + .60))
            ball(g, .17, Matrix.Translation(c), 'navy', 18, 11, tint=(.95, 1.15, 1.25), par=(0, .7, 0, 0))
            tube(g, [c + Vector((.195 * math.cos(t), 0, .195 * math.sin(t))) for t in [TAU * k / 28 for k in range(28)]], .010, 'brass', 6, closed=True, tint=GOLD)
            tube(g, [c + Vector((.20 * math.cos(t), .20 * math.sin(t), -.02)) for t in [TAU * k / 28 for k in range(28)]], .012, 'mahog', 6, closed=True, tint=(1.2, 1.1, 1))
            lathe(g, [(.15, 0), (.15, .03), (.04, .06), (.03, .30), (.05, .36), (.03, .40)], T((c.x, c.y, MD)), 'mahog', 12, tint=(1.1, 1, .95))
            for k in range(4): lathe(g, [(.022, 0), (.024, .004), (.024, .52), (.022, .525), (0, .52)], T((dx - .44 + .055 * (k % 2), y1 - .16 - .05 * (k // 2), MD), (4 * (k - 1.5), 3 * (k - 2), 0)), 'paper', 9, tint=(1.05, .98, .84))

def shell(g, x0, x1, y0, y1, z0, z1, leave=()):
    """A dark box seen from inside, so no daylight shows between thin boards."""
    st = S['dark']; m = Vector(((x0 + x1) / 2, (y0 + y1) / 2, (z0 + z1) / 2)); P = lambda i, j, k: Vector(((x0, x1)[i], (y0, y1)[j], (z0, z1)[k]))
    for name, q in dict(left=[(0, 0, 0), (0, 1, 0), (0, 1, 1), (0, 0, 1)], right=[(1, 0, 0), (1, 1, 0), (1, 1, 1), (1, 0, 1)], near=[(0, 0, 0), (1, 0, 0), (1, 0, 1), (0, 0, 1)], far=[(0, 1, 0), (1, 1, 0), (1, 1, 1), (0, 1, 1)], floor=[(0, 0, 0), (1, 0, 0), (1, 1, 0), (0, 1, 0)], roof=[(0, 0, 1), (1, 0, 1), (1, 1, 1), (0, 1, 1)]).items():
        if name in leave: continue
        q = [P(*c) for c in q]; n = newell(q)
        if n.dot(m - q[0]) < 0: q = q[::-1]; n = -n
        emit(g, q, [(0, 1, 2, 3)], [[(.1, st.v(.5))] * 4], [[n] * 4], (.55, .5, .45), (0, 0, 0, 0))

def crest(g, c, r):
    """The ship's mark: a gold ring (the zero) round an eight-point star with a small flame."""
    ring = lambda q, y: [c + Vector((q * math.cos(TAU * i / 48), y, q * math.sin(TAU * i / 48))) for i in range(48)]
    lathe(g, [(r * 1.02, 0), (r * 1.02, .02), (0, .02)], Matrix.Translation(c) @ Matrix.Rotation(PI / 2, 4, 'X'), 'navy', 40, tint=(.8, .85, .95))
    tube(g, ring(r, -.028), r * .085, 'brass', 8, closed=True, tint=GOLD)
    tube(g, ring(r * .84, -.022), r * .022, 'brass', 5, closed=True, tint=GOLD)
    prism(g, star(4, r * .80, r * .17), .035, Matrix.Translation(c + Vector((0, -.035, 0))), 'brass', .008, tint=GOLD)
    prism(g, star(4, r * .54, r * .16, PI / 4), .026, Matrix.Translation(c + Vector((0, -.030, 0))), 'mould', .006, tint=(.9, .84, .7), par=MAT['gold'])
    lathe(g, [(r * .20, 0), (r * .21, .012), (r * .17, .022), (0, .024)], Matrix.Translation(c + Vector((0, -.050, 0))) @ Matrix.Rotation(PI / 2, 4, 'X'), 'navy', 20, tint=(1, 1, 1))
    fl = [(0, -.10), (.055, -.05), (.066, .01), (.040, .065), (.012, .12), (0, .155), (-.030, .085), (-.060, .03), (-.058, -.04)]
    prism(g, [(x * r * 1.5, z * r * 1.5) for x, z in fl], .016, Matrix.Translation(c + Vector((0, -.078, -.006))), 'glass', .004, tint=(1.25, .92, .42), par=(0, .4, .9, 0))

def star(n, r0, r1, turn=0.0):
    return [((r0 if k % 2 == 0 else r1) * math.sin(PI * k / n + turn), (r0 if k % 2 == 0 else r1) * math.cos(PI * k / n + turn)) for k in range(2 * n)][::-1]

def doors():
    """Door leaves: boards, iron straps, a round window and a ring handle. Each is its own group with a hinge."""
    for dx, name in DOORS:
        g = group(name, (dx - DOOR_W / 2, BULK + .01, MD))
        w, h = DOOR_W - .02, DOOR_H - .012
        n = 5
        bw = w / n
        for i in range(n):
            x0, x1 = -w / 2 + i * bw + .002, -w / 2 + (i + 1) * bw - .002
            def tz(x): return h - w / 2 + math.sqrt(max((w / 2) ** 2 - x * x, 0))
            pts = [(x0, .012), (x1, .012)] + [(x1 + (x0 - x1) * k / 4, tz(x1 + (x0 - x1) * k / 4)) for k in range(5)]
            prism(g, pts, .045, T((dx, BULK + .012, MD)), pick(*BEAMS), .005, axis=2, tint=mul(vary(.07), (1.25, 1.15, 1.0)), wear=1.25, chart=None)
        # a board behind the leaf: no daylight between its planks
        prism(g, arch(w - .09, h - .045, 12), .012, T((dx, BULK + .041, MD + .012)), 'beam2', .002, axis=2, tint=(.80, .74, .70))
        for zz in (.28, .98):   # strap hinges with a fleur tip
            box(g, (w * .74, .010, .055), T((dx - w * .11, BULK - .014, MD + zz)), 'iron', .004, axis=0, tint=(1.15, 1.1, 1.05))
            prism(g, star(4, .058, .028), .010, T((dx + w * .28, BULK - .014, MD + zz)), 'iron', .003, tint=(1.15, 1.1, 1.05))
            for k in range(5): rivet(g, T((dx - w * .42 + k * w * .16, BULK - .019, MD + zz), (90, 0, 0)), .011, 'iron')
        # round window with a brass ring and a cross
        c = Vector((dx, BULK - .012, MD + .98 + .0))
        c.z = MD + 1.08 - .40 + .28
        c.z = MD + .66 + .02
        c.z = MD + 1.12
        ring = [Vector((c.x + .135 * math.cos(t), c.y - .004, c.z + .135 * math.sin(t))) for t in [TAU * k / 28 for k in range(28)]]
        tube(g, ring, .017, 'brass', 6, closed=True, tint=GOLD)
        lathe(g, [(.13, 0), (0, .004)], Matrix.Translation(c + Vector((0, -.004, 0))) @ Matrix.Rotation(PI / 2, 4, 'X'), 'glass', 24, tint=(1.0, .72, .36), par=(0, .8, .8, 0))
        for r in (0, 90): box(g, (.26, .012, .014), Matrix.Translation(c + Vector((0, -.008, 0))) @ Matrix.Rotation(math.radians(r), 4, 'Y'), 'brass', .003, axis=0, tint=GOLD)
        hx = dx + w / 2 - .10
        rivet(g, T((hx, BULK - .016, MD + .66), (90, 0, 0)), .03)
        tube(g, [Vector((hx + .042 * math.cos(t), BULK - .035, MD + .625 + .042 * math.sin(t))) for t in [TAU * k / 16 for k in range(16)]], .008, 'brass', 6, closed=True, tint=GOLD)

def forecastle(g):
    n = 12
    for s in (-1, 1):
        prof = [(0, 0), (.09, 0), (.09, .30), (0, .30)] if s > 0 else [(-.09, 0), (0, 0), (0, .30), (-.09, .30)]
        p = side_path(s, BULK, BOW - .15, .10, fore_z, n)
        sweep(g, prof, p, 'navy', tint=(1, 1, 1), flat_side=True, smooth=30)
        rail_run(g, [q + Vector((0, 0, .30)) for q in side_path(s, BULK, BOW - .35, .06, fore_z, n)], .46, spacing=.23, lod=2)
        moulding(g, p, .26, .028, side=-s)
        newel(g, s * (hb(BULK) - .06), BULK + .02, FD, .9, .14)
    # rail along the after edge of the forecastle, open in the middle for a ladder
    for s in (-1, 1):
        a, b = Vector((s * .52, BULK + .02, FD)), Vector((s * (hb(BULK) - .14), BULK + .02, FD))
        rail_run(g, [a, b] if s > 0 else [b, a], .74, spacing=.19, lod=2)
        newel(g, s * .48, BULK + .02, FD, .86, .13)
    # capstan, bitts and anchor davits give the foredeck something to look at
    lathe(g, [(.26, 0), (.26, .06), (.2, .08), (.15, .16), (.13, .3), (.15, .42), (.2, .46), (.24, .47), (.24, .6), (.21, .63), (0, .65)], T((0, 14.6, fore_z(14.6))), 'mahog', 16, tint=(1, .97, .92), smooth=40)
    for k in range(6):
        a = TAU * k / 6
        box(g, (.62, .045, .045), T((.45 * math.cos(a), 14.6 + .45 * math.sin(a), fore_z(14.6) + .54), (0, 0, math.degrees(a))), 'beam0', .01, axis=0, tint=vary())
    # bowsprit
    a, b = Vector((0, 15.9, .42)), Vector((0, 23.6, 2.9))
    d = (b - a); q = d.to_track_quat('Z', 'Y').to_matrix().to_4x4()
    L = d.length
    lathe(g, [(0, 0), (.15, 0), (.17, .02), (.17, L * .3), (.15, L * .6), (.10, L * .96), (.11, L * .965), (.11, L), (0, L + .02)], Matrix.Translation(a) @ q, 'beam0', 14, tint=(1.05, 1, .95))
    for s in (-1, 1):   # knightheads that hold the heel of the bowsprit
        box(g, (.13, .16, .95), T((s * .25, 16.0, fore_z(16) + .46)), 'navy', .02, axis=2, tint=(1, 1, 1))
        lathe(g, [(.06, 0), (.07, .02), (.05, .06), (.03, .1), (0, .11)], T((s * .25, 16.0, fore_z(16) + .935)), 'brass', 12, tint=GOLD)
    box(g, (.66, .13, .15), T((0, 15.98, fore_z(16) + .74)), 'mahog', .02, axis=0, tint=(1, .96, .92))
    for t in (.12, .3, .55, .8):
        r = .175 - .05 * t
        lathe(g, [(r, 0), (r + .014, .006), (r + .014, .06), (r, .066)], Matrix.Translation(a + d * t) @ q, 'iron', 14, tint=(1.1, 1.05, 1))

def figurehead(g):
    """An arctic tern with raised gilded wings: the bird that travels the whole world in one year."""
    base = Vector((0, 17.75, .30))
    par = (.82, .85, 0, 0)
    # body, neck and head as stacked ovals along a curve
    spine = catmull([(0, 17.2, -.05), (0, 17.9, .22), (0, 18.6, .62), (0, 18.95, 1.0), (0, 19.2, 1.16)], 6)
    def rad(t): return (.10 + .26 * math.sin(PI * min(t * 1.35, 1)) ** .8) * (1 - .55 * t) if t < .82 else .12 * (1 - ((t - .82) / .18) ** 2 * .85)
    tube(g, spine, rad, 'brass', 14, tint=(1.02, .95, .8), par=par, caps=True)
    # beak
    lathe(g, [(.042, 0), (.03, .1), (.012, .22), (0, .27)], Matrix.Translation((0, 19.18, 1.15)) @ Matrix.Rotation(math.radians(-96), 4, 'X'), 'mahog', 8, tint=(1.6, .8, .5))
    # wings raised as if just landing: long flight feathers, then two rows of coverts, along a curved arm
    for s in (-1, 1):
        arm = catmull([(s * .10, 17.75, .20), (s * .42, 17.70, .62), (s * .78, 17.62, 1.18), (s * .98, 17.60, 1.62), (s * 1.02, 17.62, 1.98)], 8)
        na = len(arm) - 1
        def arm_at(t):
            k = min(int(t * na), na - 1); return arm[k].lerp(arm[k + 1], t * na - k)
        tube(g, arm, lambda t: .062 * (1 - .62 * t), 'brass', 8, tint=(1.05, .98, .84), par=par, caps=True)
        def feather(start, ang, L, W, off, tone, sweep_back):
            d = Vector((s * math.cos(ang), sweep_back, math.sin(ang))).normalized()
            side = Vector((s * math.sin(ang), 0, -math.cos(ang))); side = (side - d * side.dot(d)).normalized()
            nrm = d.cross(side).normalized()
            if nrm.y > 0: nrm = -nrm             # the good side faces the deck
            def fn(u, v):
                x = (v - .5) * 2
                w = W * (.62 + .38 * min(1, u * 2.2)) * (max(0, 1 - u ** 5) ** .5) * .5
                return start + d * (L * u) + side * (x * w - .10 * L * u * u) + nrm * (off + (1 - abs(x)) * .030 + .10 * L * u * u)
            st = S['brass']; o = rnd(0, 1)
            grid(g, fn if s > 0 else (lambda u, v: fn(u, 1 - v)), 6, 2, lambda u, v: (u * L / 3.2 + o, st.v(v)), tint=mul((1.0, .94, .80), (tone * rnd(.94, 1.06),) * 3), par=par, smooth=26, two_sided=True)
        for i in range(13):          # flight feathers: short and level at the shoulder, long and upright at the tip
            t = i / 12
            ang = math.radians(-6 + 92 * t ** 1.05)
            feather(arm_at(.12 + .88 * t), ang, .62 + .88 * math.sin(PI * (.10 + .62 * t)), .235, 0, .92, -.10)
        for i in range(11):
            t = i / 10
            feather(arm_at(.10 + .90 * t), math.radians(-2 + 90 * t), .34 + .34 * math.sin(PI * (.12 + .6 * t)), .20, .040, 1.04, -.12)
        for i in range(10):
            t = i / 9
            feather(arm_at(.06 + .94 * t), math.radians(2 + 88 * t), .20 + .12 * math.sin(PI * t), .15, .078, 1.14, -.15)
    # collar and scroll at the stem
    tube(g, catmull([(0, 17.4, -.25), (0, 18.1, -.5), (0, 18.35, -1.1), (0, 18.0, -1.5)], 6), lambda t: .13 * (1 - .5 * t), 'brass', 10, tint=GOLD, par=par, caps=True)

# ------------------------------------------------------------------ mast, yard, rigging
MAST_Y = 9.7
YARD_Z, FOOT_Z = 6.75, 3.55

def mast(g):
    base = MD
    lathe(g, [(.34, 0), (.34, .10), (.27, .16), (.235, .22), (.235, 2.2), (.225, 5.0), (.20, 9.0), (.17, 11.6), (.17, 11.9)], T((0, MAST_Y, base)), 'beam0', 20, tint=(1.08, 1.0, .9), smooth=40)
    lathe(g, [(.12, 0), (.105, 3.0), (.07, 5.2), (0, 5.22)], T((0, MAST_Y + .12, base + 11.2)), 'beam0', 12, tint=(1.08, 1, .92))
    for z in (.9, 2.3, 3.7, 5.2, 6.7, 8.3, 9.9):
        r = .235 - .006 * z
        lathe(g, [(r - .004, 0), (r + .012, .008), (r + .012, .085), (r - .004, .093)], T((0, MAST_Y, base + z)), 'iron', 20, tint=(1.1, 1.05, 1))
    lathe(g, [(.25, 0), (.30, .03), (.31, .07), (.28, .12), (.25, .15)], T((0, MAST_Y, base + 1.55)), 'mould', 20, tint=GOLD, par=MAT['gold'])
    # rope wolding
    for z in (3.0, 6.1):
        for k in range(7):
            lathe(g, [(.226, 0), (.243, .012), (.226, .024)], T((0, MAST_Y, base + z + .025 * k)), 'rope', 18, tint=vary(.06), along=False)
    # fife rail with pins round the foot
    for x, y in ((-.5, -.42), (.5, -.42), (-.5, .42), (.5, .42)):
        newel(g, x, MAST_Y + y, MD, .72, .10)
    for y in (-.42, .42):
        box(g, (1.2, .12, .055), T((0, MAST_Y + y, MD + .68)), 'mahog', .014, axis=0, tint=(1.05, 1, .95))
        for k in range(4):
            x = -.33 + .22 * k
            lathe(g, [(.011, -.14), (.013, 0), (.02, .02), (.018, .07), (.023, .12), (0, .15)], T((x, MAST_Y + y, MD + .70)), 'mahog', 7, tint=vary())
            for q in range(3):
                pts = [Vector((x + (.045 + .006 * q) * math.cos(t), MAST_Y + y + math.copysign(.07, y), MD + .50 + .13 * math.sin(t) - .02 * q)) for t in [TAU * a / 10 for a in range(10)]]
                tube(g, pts, .010, 'rope', 4, closed=True, tint=vary(.08))
    # crow's nest
    z = 8.55
    lathe(g, [(.30, 0), (.52, .10), (.62, .16), (.62, .20), (.0, .20)], T((0, MAST_Y, z)), 'mahog', 18, tint=(1, .97, .92), smooth=35)
    lathe(g, [(.60, .2), (.68, .55), (.72, .86), (.70, .88), (.66, .86), (.62, .55), (.55, .2)], T((0, MAST_Y, z)), 'navy', 18, tint=(1, 1, 1), smooth=40)
    for zz, r in ((.32, .645), (.80, .725)):
        lathe(g, [(r - .01, 0), (r + .012, .01), (r + .012, .03), (r - .01, .04)], T((0, MAST_Y, z + zz)), 'mould', 18, tint=GOLD, par=MAT['gold'], along=False)

def yard(g, z=YARD_Z, half=3.0, y=MAST_Y + .34, r=.10):
    pr = [(0, -half), (r * .5, -half), (r * .55, -half * .9), (r * .85, -half * .45), (r, -half * .2), (r, half * .2), (r * .85, half * .45), (r * .55, half * .9), (r * .5, half), (0, half)]
    m = T((0, y, z), (0, 90, 0))
    lathe(g, pr, m, 'beam0', 12, tint=(1.1, 1.02, .92), smooth=40)
    for x in (-.94, -.6, -.28, .28, .6, .94):
        k = 1 - .45 * abs(x)
        lathe(g, [(r * k, 0), (r * k + .010, .006), (r * k + .010, .045), (r * k, .05)], T((x * half, y, z), (0, 90, 0)), 'iron', 12, tint=(1.1, 1.05, 1))
    # parrel and sling
    for dz in (-.05, .0, .05):
        ring = [Vector((.26 * math.cos(t), MAST_Y + .12 + .30 * math.sin(t), z + dz)) for t in [TAU * i / 16 for i in range(16)]]
        tube(g, ring, .02, 'rope', 5, closed=True, tint=vary(.05))
    for s in (-1, 1):   # lifts
        tube(g, [Vector((s * half * .93, y, z)), Vector((s * .16, MAST_Y, z + 1.85))], .014, 'rope', 5, tint=vary(.05))

def rigging(g):
    R = group('ropes')
    for s in (-1, 1):
        # shrouds with ratlines
        feet = [Vector((s * (hb(y) + .16), y, MD + .92)) for y in (8.55, 9.2, 9.85, 10.5)]
        tops = [Vector((s * .17, MAST_Y - .12 + .08 * i, 8.3)) for i in range(4)]
        for a, b in zip(feet, tops):
            tube(g, [a, b], .019, 'rope', 6, tint=(.62, .52, .44))
            # deadeyes
            for k, zz in ((.0, .05), (.035, .30)):
                p = a.lerp(b, .008 + k)
                lathe(g, [(.0, -.022), (.05, -.022), (.058, -.01), (.058, .01), (.05, .022), (0, .022)], Matrix.Translation(p) @ Matrix.Rotation(PI / 2, 4, 'Y'), 'beam2', 12, tint=vary())
        for i in range(1, 27):
            t = i / 28
            pts = [a.lerp(b, t) for a, b in zip(feet, tops)]
            line = []
            for k in range(3):
                p, q = pts[k], pts[k + 1]
                line += [p, p.lerp(q, .5) - Vector((0, 0, .012))]
            line.append(pts[3])
            tube(g, line, .0085, 'rope', 4, tint=(.75, .64, .52))
        # backstays to the quarterdeck rail
        for y, zt in ((4.0, 10.0),):
            tube(R, [Vector((s * (hb(y) - .02), y, 1.0)).lerp(Vector((s * .14, MAST_Y - .15, zt)), t / 12) for t in range(13)], .014, 'rope', 6, tint=(.72, .62, .5), sway=lambda t: math.sin(PI * t) * .5)
        # braces from the yard arms, clew lines
        tube(R, sag((s * 2.8, MAST_Y + .3, YARD_Z - .06), (s * (hb(5.2) - .05), 5.25, 1.05), .22, 14), .010, 'rope', 5, tint=(.95, .85, .68), sway=lambda t: math.sin(PI * t))
        tube(R, sag((s * 2.72, MAST_Y + .55, FOOT_Z + .02), (s * (hb(8.0) - .1), 8.0, MD + .98), .10, 10), .011, 'rope', 5, tint=(.95, .85, .68), sway=lambda t: math.sin(PI * t))
    # fore stay
    tube(g, [Vector((0, MAST_Y + .2, 9.2)), Vector((0, 22.6, 2.72))], .018, 'rope', 6, tint=(.62, .52, .44))
    tube(g, [Vector((0, MAST_Y + .15, 6.9)), Vector((0, 17.0, 1.0))], .016, 'rope', 6, tint=(.62, .52, .44))

# ------------------------------------------------------------------ the helm
WHEEL = Vector((0, 3.35, 1.10))
R_TIP, R_RIM = .60, .455

def wheel():
    g = group('wheel', WHEEL)
    c = Matrix.Translation(WHEEL)
    # felloes: eight joined arcs
    prof = rounded(.088, .066, .016, 2)
    for k in range(8):
        a0 = TAU * (k + .5) / 8 + .004; a1 = TAU * (k + 1.5) / 8 - .004
        pts = [WHEEL + Vector((R_RIM * math.cos(a0 + (a1 - a0) * i / 7), 0, R_RIM * math.sin(a0 + (a1 - a0) * i / 7))) for i in range(8)]
        sweep(g, prof, pts, 'mahog', tint=mul(vary(.06), (1.0, .97, .94)), up=Vector((0, 1, 0)), smooth=60)
    ring = [WHEEL + Vector((R_RIM * math.cos(TAU * i / 56), -.035, R_RIM * math.sin(TAU * i / 56))) for i in range(56)]
    flat = [(-.017, 0), (-.012, -.005), (.012, -.005), (.017, 0)]
    sweep(g, flat, ring, 'brass', closed_profile=False, closed=True, tint=GOLD, up=Vector((0, 1, 0)), fit=True)
    for rr in (R_RIM - .042, R_RIM + .042):
        ring = [WHEEL + Vector((rr * math.cos(TAU * i / 48), -.026, rr * math.sin(TAU * i / 48))) for i in range(48)]
        tube(g, ring, .0055, 'brass', 5, closed=True, tint=GOLD)
    for k in range(8):
        a = TAU * k / 8
        m = c @ Matrix.Rotation(-a, 4, 'Y')     # local z points out along the spoke
        spoke = [(.018, .085), (.026, .10), (.026, .118), (.016, .128), (.021, .145), (.028, .19), (.026, .235), (.017, .30), (.015, .345), (.022, .362), (.024, .376), (.017, .388), (.021, .405)]
        lathe(g, spoke, m, 'mahog', 12, tint=vary(.05), smooth=55)
        king = k == 0
        handle = [(.020, .492), (.026, .500), (.026, .512), (.015, .520), (.014, .528), (.021, .545), (.027, .572), (.0275, .592), (.023, .612), (.012, .622), (0, .625)]
        lathe(g, handle, m, 'brass' if king else 'mahog', 12, tint=GOLD if king else vary(.05), smooth=60)
        b = a + TAU / 16
        for r in (R_RIM - .02, R_RIM + .02):
            rivet(g, Matrix.Translation(WHEEL + Vector((r * math.sin(b), -.033, r * math.cos(b)))) @ Matrix.Rotation(PI / 2, 4, 'X'), .007)
    face = c @ Matrix.Rotation(PI / 2, 4, 'X')   # local z points aft, to the helmsman
    lathe(g, [(.0, -.07), (.10, -.07), (.112, -.055), (.112, .030), (.104, .042), (.092, .046), (.088, .040), (.0, .040)], face, 'mahog', 28, tint=(.95, .92, .9), smooth=40)
    lathe(g, [(.086, .040), (.086, .050), (.074, .058), (.060, .060), (.056, .054), (0, .054)], face, 'brass', 28, tint=GOLD, smooth=40)
    prism(g, star(8, .052, .022), .010, c @ T((0, -.059, 0)), 'brass', .003, tint=(1.12, 1.0, .8))
    lathe(g, [(.016, .06), (.014, .069), (0, .073)], face, 'brass', 12, tint=GOLD)

def helm_stand(g):
    x, y = WHEEL.x, WHEEL.y
    # pedestal behind the wheel, with a rope drum
    box(g, (.42, .62, .10), T((x, y + .46, .13)), 'mahog', .02, axis=1, tint=vary(.03))
    for dy in (.22, .66):
        pts = [(-.19, 0), (.19, 0), (.14, .22), (.10, .55), (.13, .86), (.135, 1.02)] + [(.135 * math.cos(PI * i / 10), 1.02 + .135 * math.sin(PI * i / 10)) for i in range(1, 10)] + [(-.135, 1.02), (-.13, .86), (-.10, .55), (-.14, .22)]
        prism(g, pts, .075, T((x, y + dy, .18 - .10)), 'mahog', .012, axis=2, tint=vary(.04))
        prism(g, star(8, .07, .03), .012, T((x, y + dy - .042, 1.10)), 'brass', .003, tint=GOLD)
    m = T((x, y + .06, WHEEL.z), (-90, 0, 0))
    lathe(g, [(.03, 0), (.03, .16), (.075, .20), (.075, .54), (.03, .58), (.03, .66)], m, 'mahog', 14, tint=vary(.03))
    for k in range(9):
        lathe(g, [(.076, 0), (.092, .015), (.076, .03)], T((x, y + .28 + .034 * k, WHEEL.z), (-90, 0, 0)), 'rope', 14, tint=vary(.06), along=False)
    # grating platform
    zt = .075
    for sx in (-1, 1): box(g, (.07, 1.06, .075), T((x + sx * .64, y + .02, .0375)), 'beam0', .010, axis=1, tint=vary(.04))
    for sy in (-1, 1): box(g, (1.35, .07, .075), T((x, y + .02 + sy * .53, .0375)), 'beam0', .010, axis=0, tint=vary(.04))
    for i in range(13): box(g, (.04, .99, .045), T((x - .55 + i * 1.10 / 12, y + .02, .045)), 'beam1', .005, axis=1, tint=vary(.08))
    for i in range(10): box(g, (1.21, .04, .02), T((x, y - .43 + i * .90 / 9, .068)), 'beam1', .004, axis=0, tint=vary(.08))

# ------------------------------------------------------------------ instruments and furniture
BINNACLE = Vector((-.90, 3.15, 0))
def binnacle(g):
    m = Matrix.Translation(BINNACLE)
    lathe(g, [(.21, 0), (.215, .05), (.19, .07), (.17, .10), (.135, .16), (.125, .40), (.135, .66), (.165, .72), (.19, .75), (.195, .79), (.18, .81), (0, .81)], m @ T((0, 0, 0), (0, 0, 22.5)), 'mahog', 8, tint=(1, .96, .92), smooth=24)
    for k in range(8):
        a = TAU * k / 8
        p = Vector((math.cos(a) * .119, math.sin(a) * .119, .30))
        box(g, (.010, .050, .28), m @ Matrix.Translation(p) @ Matrix.Rotation(a, 4, 'Z'), 'cream', .004, axis=2, tint=(1, .96, .88))
    for z, r in ((.085, .188), (.735, .178)):
        lathe(g, [(r, 0), (r + .012, .008), (r + .012, .02), (r, .028)], m @ T((0, 0, z)), 'mould', 24, tint=GOLD, par=MAT['gold'], along=False)
    tilt = 24
    b = m @ T((0, 0, .905), (-tilt, 0, 0)) @ Matrix.Identity(4)
    b = m @ T((0, 0, .915), (tilt, 0, 0))
    # bowl leaning toward the helmsman
    lathe(g, [(0, -.105), (.06, -.10), (.12, -.075), (.158, -.03), (.166, .0), (.178, .006), (.182, .018), (.176, .028), (.160, .030), (.150, .022), (.148, .0), (0, -.004)], b, 'brass', 48, tint=(1, .96, .86), smooth=42)
    # gimbal ring and knobs
    ring = [Vector((.200 * math.cos(t), .200 * math.sin(t), .004)) for t in [TAU * k / 48 for k in range(48)]]
    tube(g, ring, .009, 'brass', 6, closed=True, matrix=b, tint=GOLD)
    for s in (-1, 1):
        ball(g, .068, m @ T((s * .275, .02, .93)), 'cream', 16, 9, tint=(.70, .13, .10) if s < 0 else (.08, .38, .30), par=(0, .9, 0, 0))
        tube(g, catmull([Vector((s * .16, .02, .80)), Vector((s * .23, .02, .80)), Vector((s * .275, .02, .87))], 4), .013, 'brass', 6, matrix=m, tint=GOLD)
        lathe(g, [(.030, 0), (.036, .008), (.024, .016)], m @ T((s * .275, .02, .858)), 'brass', 12, tint=GOLD)
    # the card turns: its own group, textured from the picture sheet
    c = group('compass', b @ Vector((0, 0, .012)))
    disc(c, b @ T((0, 0, .012)), .147, 'card')
    gl = group('glass')
    lathe(gl, [(.158, .024), (.125, .046), (.07, .060), (0, .065)], b, 'glass', 20, tint=(.9, .96, 1), par=(0, 1, 0, 0), smooth=80)

# picture sheet (layer 1): name -> (x, y, w, h) in 2048 px
PICS = {
    'chart': (0, 0, 1024, 768), 'book': (1024, 0, 1024, 704), 'card': (0, 768, 512, 512), 
    'sail': (1024, 704, 1024, 704), 'flag': (512, 768, 512, 512), 'board': (0, 1280, 640, 160), 'stud0': (640, 1280, 160, 160), 'stud1': (800, 1280, 160, 160),
}
def pic_uv(name):
    x, y, w, h = PICS[name]
    return lambda u, v: ((x + 2 + u * (w - 4)) / SHEET, (y + 2 + (1 - v) * (h - 4)) / SHEET)

PIC = 1.0   # the tint's alpha: 1 = picture sheet
def disc(g, m, r, pic, n=36, tint=(1, 1, 1), par=(0, .15, 0, 0)):
    f = pic_uv(pic)
    verts = [Vector((0, 0, 0))] + [Vector((r * math.cos(TAU * k / n), r * math.sin(TAU * k / n), 0)) for k in range(n)]
    faces, uvs = [], []
    for k in range(n):
        a, b = TAU * k / n, TAU * (k + 1) / n
        faces.append((0, 1 + k, 1 + (k + 1) % n))
        uvs.append([f(.5, .5), f(.5 + .5 * math.cos(a), .5 + .5 * math.sin(a)), f(.5 + .5 * math.cos(b), .5 + .5 * math.sin(b))])
    emit(g, verts, faces, uvs, [[Vector((0, 0, 1))] * 3] * n, (*tint, PIC), par, m)

TABLE_M = T((-.315, 2.10, 0), (0, 0, 7))
TABLE_W, TABLE_D, TABLE_H = .80, .56, .88

def chart_table(g):
    m, W, D, H = TABLE_M, TABLE_W, TABLE_D, TABLE_H
    ch = local_chart(9, (1620, 0, 424, 298), m.inverted(), -W / 2, W / 2, -D / 2, D / 2)
    n = 4
    for i in range(n):
        box(g, (W - .06, (D - .06) / n - .003, .035), m @ T((0, -D / 2 + .03 + (i + .5) * (D - .06) / n, H - .0175)), 'mahog', .004, axis=0, tint=vary(.05), chart=ch)
    for s in (-1, 1):   # raised edge
        box(g, (W - .085, .035, .06), m @ T((0, s * (D / 2 - .015), H - .012)), 'mahog', .010, axis=0, tint=(.92, .88, .85), chart=ch, cuts=5)
        box(g, (.035, D - .085, .06), m @ T((s * (W / 2 - .015), 0, H - .012)), 'mahog', .010, axis=1, tint=(.92, .88, .85), chart=ch, cuts=3)
        for sy in (-1, 1):
            c = m @ T((s * (W / 2 - .02), sy * (D / 2 - .02), H - .012))
            box(g, (.055, .055, .066), c, 'brass', .010, axis=2, tint=GOLD)
    # apron with a drawer to the captain's side
    box(g, (W - .12, D - .12, .13), m @ T((0, 0, H - .10)), 'mahog', .008, axis=0, tint=(.86, .82, .8))
    for sx in (-.17, .17):
        box(g, (.30, .016, .092), m @ T((sx, -(D - .12) / 2 - .004, H - .10)), 'mahog', .006, axis=0, tint=vary(.04))
        ring = [Vector((sx + .026 * math.cos(t), -(D - .12) / 2 - .022, H - .112 + .02 * math.sin(t))) for t in [PI + PI * k / 8 for k in range(9)]]
        tube(g, ring, .005, 'brass', 5, matrix=m, tint=GOLD)
        for s in (-1, 1): rivet(g, m @ T((sx + s * .026, -(D - .12) / 2 - .012, H - .112), (90, 0, 0)), .010)
    leg = [(.032, 0), (.040, .02), (.024, .05), (.034, .10), (.040, .22), (.026, .38), (.024, .46), (.036, .50), (.026, .53), (.036, .57), (.036, H - .165)]
    for sx in (-1, 1):
        for sy in (-1, 1): lathe(g, leg, m @ T((sx * (W / 2 - .09), sy * (D / 2 - .09), 0)), 'mahog', 12, tint=vary(.04), smooth=45)
        box(g, (.05, D - .2, .05), m @ T((sx * (W / 2 - .09), 0, .13)), 'mahog', .01, axis=1, tint=vary(.04))
    box(g, (W - .2, .06, .04), m @ T((0, 0, .15)), 'mahog', .01, axis=0, tint=vary(.04))
    # the chart, edges curling up, held by brass weights
    cw, cd = .63, .445
    f = pic_uv('chart')
    def sheet(u, v):
        x, y = (u - .5) * cw, (v - .5) * cd
        ex = max(0, abs(u - .5) * 2 - .80) / .2; ey = max(0, abs(v - .5) * 2 - .86) / .14
        return (x * (1 - .012 * ex * ex) , y, .0035 + .030 * ex ** 2.2 + .006 * ey ** 2 + .0016 * math.sin(9 * u + 5 * v))
    cm = m @ T((-.01, -.015, H), (0, 0, -3))
    grid(group('chart', cm.translation), sheet, 26, 14, f, tint=(1, 1, 1, PIC), par=(0, .06, 0, 0), matrix=cm, chart=ch)
    items = m @ T((0, 0, H + .003))
    # dividers
    for a in (-13, 13):
        q = items @ T((.10, -.03, .012), (0, 0, 32)) @ Matrix.Rotation(math.radians(a), 4, 'Z')
        lathe(g, [(.0, 0), (.0022, .004), (.0065, .09), (.0075, .15), (0, .152)], q @ T((0, 0, 0), (-90, 0, 0)) @ T((0, 0, -.15)), 'brass', 6, tint=GOLD)
    ball(g, .013, items @ T((.10, -.03, .012)), 'brass', 10, 6, tint=GOLD)
    # weights: a little brass anchor stone and a stack of coins
    for x, y in ((-.262, .165), (.268, -.172)):
        lathe(g, [(.034, 0), (.036, .006), (.030, .012), (.022, .015), (.012, .024), (.012, .034), (.019, .042), (.014, .053), (0, .056)], items @ T((x, y, .01)), 'brass', 16, tint=GOLD, smooth=45)
    for k, (x, y) in enumerate(((.338, .06), (.343, .066), (.334, .072), (.352, .018))):
        lathe(g, [(.0215, 0), (.0225, .0015), (.0225, .0038), (.0205, .0050), (0, .0050)], items @ T((x, y, .0055 * (k if k < 3 else 0) + .012)), 'brass', 14, tint=(1.1, 1.0, .72))
    # inkwell and quill
    q = items @ T((.340, .188, 0))
    lathe(g, [(.030, 0), (.034, .006), (.034, .028), (.024, .038), (.014, .040), (.014, .050), (.018, .054), (.012, .056), (.0, .05)], q, 'glass', 14, tint=(.16, .26, .42), par=(.1, 1, 0, 0), smooth=45)
    quill(g, q @ T((0, 0, .03), (24, 18, 0)))
    # rolled charts lying at the far edge
    for k, (y, r, L) in enumerate(((.243, .021, .40), (.209, .017, .35))):
        rr = T((-.17 + .05 * k, y, r + .002), (0, 90, 4 - 6 * k))
        lathe(g, [(r * .25, -L / 2), (r * .95, -L / 2), (r, -L / 2 + .004), (r, L / 2 - .004), (r * .95, L / 2), (r * .25, L / 2)], items @ rr, 'paper', 14, tint=(1.02, .97, .86))
        lathe(g, [(r, -.012), (r + .003, -.008), (r + .003, .008), (r, .012)], items @ rr @ T((0, 0, .05)), 'leather', 14, tint=(1.4, .5, .4))

def quill(g, m):
    tube(g, catmull([(0, 0, 0), (0, .004, .08), (0, .016, .17), (0, .04, .26)], 4), lambda t: .0024 * (1 - .6 * t), 'paper', 5, matrix=m, tint=(1.1, 1.05, .95))
    st = S['paper']
    def vane(u, v):
        t = .22 + .78 * u
        w = .030 * math.sin(PI * min(u * .92 + .08, 1)) ** .6
        x = (v - .5) * 2
        return (x * w * (1 if x < 0 else .72), .004 + .036 * t * t + .012 * abs(x) * (1 - u), .26 * t + .035 * abs(x))
    grid(g, vane, 8, 4, lambda u, v: (u * .4, st.v(v)), tint=(1.12, 1.10, 1.08), par=(0, .1, 0, 0), matrix=m, two_sided=True)

LECT_M = T((.435, 2.06, 0), (0, 0, -9))
def lectern(g):
    m = LECT_M
    lathe(g, [(.20, 0), (.205, .03), (.17, .05), (.12, .08), (.06, .13), (.045, .20), (.06, .26), (.075, .34), (.05, .46), (.042, .58), (.06, .62), (.045, .65), (.06, .70), (.06, .80)], m, 'mahog', 16, tint=(1, .96, .92), smooth=42)
    for k in range(3):
        a = TAU * k / 3 + PI / 2
        tube(g, catmull([(0, 0, .10), (.12 * math.cos(a), .12 * math.sin(a), .10), (.22 * math.cos(a), .22 * math.sin(a), .03), (.27 * math.cos(a), .27 * math.sin(a), .035)], 4), lambda t: .036 * (1 - .35 * t), 'mahog', 8, matrix=m, tint=vary(.03), caps=True)
    top = m @ T((0, 0, .85), (24, 0, 0))
    W, D = .47, .36
    ch = local_chart(10, (1620, 308, 424, 312), top.inverted(), -W / 2, W / 2, -D / 2, D / 2)
    for i in range(3):
        box(g, (W, D / 3 - .003, .028), top @ T((0, -D / 2 + (i + .5) * D / 3, -.014)), 'mahog', .005, axis=0, tint=vary(.05), chart=ch)
    box(g, (W + .02, .030, .055), top @ T((0, -D / 2 - .006, .004)), 'mahog', .010, axis=0, tint=(.9, .86, .84), chart=ch)
    for s in (-1, 1): box(g, (.025, D, .045), top @ T((s * (W / 2 + .004), 0, -.006)), 'mahog', .008, axis=1, tint=(.9, .86, .84), chart=ch)
    moulding(g, [m @ Vector((-W / 2, -D / 2 * math.cos(math.radians(24)) - .02, .85 - D / 2 * math.sin(math.radians(24)) - .02)), m @ Vector((W / 2, -D / 2 * math.cos(math.radians(24)) - .02, .85 - D / 2 * math.sin(math.radians(24)) - .02))], 0, .022, side=1)
    # the journal: leather cover, two page blocks and curved open pages
    b = top @ T((0, .012, .002))
    bw, bd = .415, .285
    box(g, (bw + .022, bd + .018, .010), b @ T((0, 0, .006)), 'leather', .004, axis=0, tint=(1, .9, .82), chart=ch)
    for s in (-1, 1):
        for sy in (-1, 1):
            box(g, (.045, .045, .014), b @ T((s * (bw / 2 - .008), sy * (bd / 2 - .010), .006)), 'brass', .004, axis=0, tint=GOLD)
    f = pic_uv('book')
    def lift(u):   # page height across the spread: swells beside the spine
        x = abs(u - .5) * 2
        return .012 + .034 * math.exp(-((x - .16) / .22) ** 2) * (1 - math.exp(-(x / .05) ** 2)) + .010 * (1 - x) + .006 * math.exp(-(x / .05) ** 2)
    def page(u, v): return ((u - .5) * (bw - .012), (v - .5) * (bd - .012), lift(u))
    grid(group('journal', b.translation), page, 34, 10, f, tint=(1, 1, 1, PIC), par=(0, .05, 0, 0), matrix=b, chart=ch, smooth=80)
    st = S['paper']
    for s in (-1, 1):    # page edges
        grid(g, lambda u, v: (((u if s > 0 else 1 - u) - .5) * (bw - .012), s * -.5 * (bd - .012), .010 + (lift(u) - .010) * v), 34, 1, lambda u, v: (u * .6, st.v(v)), tint=(1, .97, .9), matrix=b)
        grid(g, lambda u, v: (s * .5 * (bw - .012), ((u if s > 0 else 1 - u) - .5) * (bd - .012), .010 + (lift(1) - .010) * v), 2, 1, lambda u, v: (u * .4, st.v(v)), tint=(1, .97, .9), matrix=b)
    # ribbon
    def ribbon(u, v): return (.012 + (v - .5) * .014, -.5 * bd + .10 - .20 * u, lift(.52) + .002 if u < .5 else lift(.52) + .002 - .06 * (u - .5) * 2)
    grid(g, ribbon, 8, 1, lambda u, v: (u * .3, S['leather'].v(v)), tint=(1.9, .45, .38), par=(0, .2, 0, 0), matrix=b, two_sided=True)

CASK = Vector((.87, 3.02, .40))
def water_cask(g):
    m = Matrix.Translation(CASK)
    H, R = .64, .205
    n = 18
    def rad(t): return R * (.80 + .20 * math.sin(PI * (.06 + .88 * t)))
    st = S['beam0']
    for k in range(n):      # staves
        a0, a1 = TAU * k / n + .012, TAU * (k + 1) / n - .012
        tone = mul(vary(.09, .03), (1.18, 1.05, .92)); off = rnd(0, 1); strip = S[pick(*BEAMS)]
        verts, faces, uvs = [], [], []
        cols = ((a0, -.006), (a0 + .02, 0), ((a0 + a1) / 2, .002), (a1 - .02, 0), (a1, -.006))
        rows = 11
        for i in range(rows):
            t = i / (rows - 1)
            for a, d in cols:
                r = rad(t) + d
                verts.append((r * math.cos(a), r * math.sin(a), .03 + H * t))
        c = len(cols)
        for i in range(rows - 1):
            for j in range(c - 1):
                faces.append((i * c + j, i * c + j + 1, (i + 1) * c + j + 1, (i + 1) * c + j))
                uvs.append([(off + H * i / (rows - 1) / 3.2, strip.v(j / 4)), (off + H * i / (rows - 1) / 3.2, strip.v((j + 1) / 4)), (off + H * (i + 1) / (rows - 1) / 3.2, strip.v((j + 1) / 4)), (off + H * (i + 1) / (rows - 1) / 3.2, strip.v(j / 4))])
        emit(g, verts, faces, uvs, weighted_normals(verts, faces, 70), tone, strip_mat('beam0'), m)
    lathe(g, [(rad(i * .235) - .010, .03 + H * i * .235) for i in range(5)], m, 'dark', n, tint=(.9, .75, .6), par=(0, .05, 0, 0))
    lathe(g, [(R * .87, 0), (R * .87, .03)], m @ T((0, 0, .03 + H - .03)), 'beam2', n, tint=(1, .95, .9))
    head(g, m @ T((0, 0, .03 + H - .020)), R * .80, 5, (1.25, 1.12, 1.0), 24)
    lathe(g, [(rad(1) + .004, .028 + H), (R * .80, .028 + H), (R * .80, .03 + H - .024)], m, 'beam1', 32, tint=(1.25, 1.15, 1.05), along=False)
    for t, w in ((.03, .042), (.24, .036), (.73, .036), (.93, .042)):
        r0, r1 = rad(t), rad(t + w / H)
        lathe(g, [(r0 - .002, 0), (r0 + .009, .003), (r1 + .009, w - .003), (r1 - .002, w)], m @ T((0, 0, .03 + H * t)), 'brass', 32, tint=(1, .95, .84), along=False)
        for a in (3.9, 4.0): rivet(g, m @ Matrix.Rotation(a, 4, 'Z') @ T((r0 + .010, 0, .03 + H * t + w / 2), (0, 90, 0)), .007)
    # cradle foot
    lathe(g, [(.0, -.035), (.225, -.035), (.24, -.025), (.24, .0), (.215, .012), (.17, .03)], m, 'mahog', 20, tint=(.9, .87, .85))
    for k in range(4):
        q = PI / 4 + PI / 2 * k
        lathe(g, [(.030, -.40), (.036, -.385), (.022, -.36), (.030, -.30), (.034, -.22), (.022, -.12), (.030, -.07), (.030, -.03)], m @ T((.165 * math.cos(q), .165 * math.sin(q), 0)), 'mahog', 10, tint=vary(.04), smooth=45)
    # sight glass toward the helmsman: brass fittings; the water inside is its own group
    a = math.atan2(-3.1, -.87)
    fx, fy = math.cos(a) * (R + .045), math.sin(a) * (R + .045)
    z0, z1 = .10, .60
    for z in (z0, z1):
        lathe(g, [(.0, -.018), (.026, -.018), (.030, -.010), (.030, .010), (.026, .018), (0, .018)], m @ T((fx, fy, z)), 'brass', 14, tint=GOLD)
        tube(g, [Vector((fx * .78, fy * .78, z)), Vector((fx, fy, z))], .012, 'brass', 8, matrix=m, tint=GOLD)
    for k in (-1, 1):
        d = Vector((-math.sin(a), math.cos(a), 0)) * (.026 * k)
        tube(g, [Vector((fx, fy, z0)) + d, Vector((fx, fy, z1)) + d], .0032, 'brass', 5, matrix=m, tint=GOLD)
    for i in range(1, 5):   # quarter marks
        z = z0 + .02 + (z1 - z0 - .04) * i / 4
        tube(g, [Vector((fx, fy, z)) + Vector((-math.sin(a), math.cos(a), 0)) * q + Vector((math.cos(a), math.sin(a), 0)) * .018 for q in (-.026, .026)], .0026, 'brass', 4, matrix=m, tint=GOLD)
    wg = group('water', m @ Vector((fx, fy, z0 + .018)))
    lathe(wg, [(.0, 0), (.0165, 0), (.0165, z1 - z0 - .036), (0, z1 - z0 - .036)], m @ T((fx, fy, z0 + .018)), 'glass', 12, tint=(.22, .72, .95), par=(0, 1, .35, 0), smooth=40)
    lathe(group('glass'), [(.020, 0), (.020, z1 - z0 - .036)], m @ T((fx, fy, z0 + .018)), 'glass', 12, tint=(.75, .92, 1), par=(0, 1, 0, 0), smooth=80)
    # tap, cup on the lid
    t = m @ Matrix.Rotation(a - .75, 4, 'Z')
    lathe(g, [(.012, 0), (.016, .004), (.012, .06), (.02, .064), (.02, .078), (0, .08)], t @ T((R - .01, 0, .17), (0, 90, 0)), 'brass', 10, tint=GOLD)
    lathe(g, [(.011, -.05), (.012, 0), (.008, .02), (0, .022)], t @ T((R + .058, 0, .17)), 'brass', 10, tint=GOLD)
    box(g, (.07, .010, .012), t @ T((R + .058, 0, .198)), 'brass', .004, axis=0, tint=GOLD)
    cup = m @ T((.03, -.02, .03 + H - .018))
    lathe(g, [(.0, 0), (.040, 0), (.043, .006), (.046, .075), (.049, .082), (.043, .082), (.039, .01), (0, .008)], cup, 'brass', 18, tint=(1, .94, .82), smooth=45)
    tube(g, catmull([(.044, 0, .066), (.074, 0, .062), (.076, 0, .03), (.046, 0, .018)], 4), .005, 'brass', 6, matrix=cup, tint=GOLD)

BELL_PIVOT = Vector((.80, 3.78, 1.735))
def bell(g):
    px, py = 1.10, 3.78
    m = T((px, py, 0))
    lathe(g, [(.11, 0), (.115, .03), (.075, .06), (.05, .10), (.045, .5), (.055, .54), (.045, .58), (.04, 1.45), (.055, 1.5), (.045, 1.54), (.04, 1.78), (.06, 1.80), (.06, 1.83), (.02, 1.86), (.03, 1.89), (.036, 1.92), (.02, 1.95), (0, 1.96)], m, 'mahog', 14, tint=(1, .96, .92), smooth=45)
    for z in (.54, 1.5, 1.81): lathe(g, [(.05, 0), (.062, .008), (.062, .02), (.05, .028)], m @ T((0, 0, z - .012)), 'brass', 14, tint=GOLD)
    # scrolled bracket
    tube(g, catmull([(px, py, 1.70), (px - .10, py, 1.80), (px - .22, py, 1.82), (px - .30, py, 1.775)], 6), .014, 'brass', 8, tint=GOLD, caps=True)
    tube(g, [Vector((px - .02, py, 1.42)).lerp(Vector((px - .10, py, 1.50)), k / 4) for k in range(4)] + [Vector((px - .095 + (.075 - .0042 * k) * math.cos(-.9 + k * .34), py, 1.60 + (.105 - .0060 * k) * math.sin(-.9 + k * .34) + .02)) for k in range(17)][::1], .009, 'brass', 6, tint=GOLD)
    b = group('bell', BELL_PIVOT)
    c = Matrix.Translation(BELL_PIVOT)
    tube(b, [Vector((.018 * math.cos(t), 0, .02 + .018 * math.sin(t))) for t in [TAU * k / 12 for k in range(12)]], .006, 'brass', 5, closed=True, matrix=c, tint=GOLD)
    lathe(b, [(.128, -.235), (.140, -.232), (.141, -.222), (.126, -.205), (.108, -.17), (.094, -.12), (.084, -.07), (.076, -.04), (.052, -.02), (.026, -.012), (.022, 0), (.012, .006), (0, .006)], c, 'brass', 30, tint=(1.04, .97, .82), smooth=50)
    lathe(b, [(0, -.05), (.07, -.055), (.09, -.12), (.118, -.20), (.128, -.235)], c, 'brass', 24, tint=(.45, .38, .28), smooth=60)
    for z, r in ((-.195, .1215), (-.10, .0905), (-.082, .0875)): lathe(b, [(r - .002, 0), (r + .004, .003), (r - .002, .006)], c @ T((0, 0, z)), 'brass', 30, tint=GOLD, along=False)
    tube(b, [Vector((0, 0, -.05)), Vector((0, 0, -.215))], .006, 'iron', 5, matrix=c)
    ball(b, .022, c @ T((0, 0, -.225)), 'iron', 10, 6, tint=(1.2, 1.1, 1))
    # lanyard with a turk's head
    tube(b, catmull([(0, 0, -.24), (.004, -.004, -.32), (0, 0, -.40), (.003, 0, -.47)], 5), .0085, 'rope', 6, matrix=c, tint=(1.05, .98, .85))
    ball(b, .019, c @ T((0, 0, -.41)), 'rope', 10, 6, tint=(1.1, .5, .42))
    lathe(b, [(.004, 0), (.019, -.012), (.022, -.05), (.010, -.052), (0, -.05)][::-1], c @ T((.003, 0, -.465)), 'rope', 8, tint=(1.05, .98, .85))

SCOPE = Vector((-1.06, 3.95, 1.36))
def telescope(g):
    x, y, z = SCOPE
    # tripod
    for k in range(3):
        a = TAU * k / 3 + PI / 6
        foot = Vector((x + .30 * math.cos(a), y + .30 * math.sin(a), 0)); top = Vector((x + .035 * math.cos(a), y + .035 * math.sin(a), z - .12))
        d = top - foot
        box(g, (.034, .026, d.length), Matrix.Translation((foot + top) / 2) @ d.to_track_quat('Z', 'Y').to_matrix().to_4x4(), 'mahog', .006, axis=2, tint=vary(.04), taper=(1.15, 1.15))
        lathe(g, [(0, 0), (.012, .02), (.02, .05), (.018, .06)], Matrix.Translation(foot) @ d.to_track_quat('Z', 'Y').to_matrix().to_4x4(), 'brass', 8, tint=GOLD)
    lathe(g, [(.022, -.02), (.05, -.012), (.056, 0), (.05, .014), (.022, .022), (.016, .06), (.016, .09)], T((x, y, z - .13)), 'brass', 14, tint=GOLD, smooth=45)
    ring = [Vector((x + .15 * math.cos(t), y + .15 * math.sin(t), .55)) for t in [TAU * k / 20 for k in range(20)]]
    t = group('telescope', SCOPE)
    # points ahead and to port, a little up
    m = Matrix.Translation(SCOPE) @ Matrix.Rotation(math.radians(24), 4, 'Z') @ Matrix.Rotation(math.radians(9), 4, 'X') @ Matrix.Rotation(-PI / 2, 4, 'X')
    # local z now runs along the tube, forward
    lathe(t, [(.0, -.45), (.017, -.45), (.027, -.446), (.029, -.436), (.024, -.426), (.020, -.42), (.020, -.31), (.026, -.306), (.027, -.29), (.026, -.274), (.0255, -.27), (.0255, -.14), (.032, -.136), (.034, -.12), (.032, -.104)], m, 'brass', 20, tint=GOLD, smooth=45)
    lathe(t, [(.0315, -.104), (.033, -.10), (.0345, .22), (.0345, .222)], m, 'leather', 20, tint=(.95, .82, .74), smooth=45)
    lathe(t, [(.034, .22), (.040, .226), (.041, .25), (.038, .262), (.0395, .40), (.047, .404), (.049, .425), (.047, .446), (.041, .45), (.039, .435), (0, .43)], m, 'brass', 22, tint=GOLD, smooth=45)
    for zz in (-.03, .13): lathe(t, [(.034, 0), (.039, .004), (.039, .016), (.034, .02)], m @ T((0, 0, zz)), 'brass', 20, tint=GOLD)
    lathe(t, [(.039, .4315), (0, .433)], m, 'glass', 20, tint=(.35, .62, .85), par=(.2, 1, .12, 0))
    # yoke
    for s in (-1, 1):
        tube(t, catmull([(0, 0, -.055), (s * .032, 0, -.052), (s * .047, 0, -.02), (s * .047, 0, .008)], 4), .007, 'brass', 6, matrix=Matrix.Translation(SCOPE) @ Matrix.Rotation(math.radians(24), 4, 'Z'), tint=GOLD)
        lathe(t, [(.0, 0), (.013, 0), (.015, .005), (.013, .011), (0, .012)], Matrix.Translation(SCOPE) @ Matrix.Rotation(math.radians(24), 4, 'Z') @ T((s * .044, 0, 0), (0, 90 * s, 0)), 'brass', 10, tint=GOLD)

def barrel(g, m, H=.78, R=.27, tone=(1.0, .95, .9), hoop='iron', n=14):
    def rad(t): return R * (.80 + .20 * math.sin(PI * (.06 + .88 * t)))
    for k in range(n):
        a0, a1 = TAU * k / n + .015, TAU * (k + 1) / n - .015
        strip = S[pick(*BEAMS)]; off = rnd(0, 1)
        verts, faces, uvs = [], [], []
        cols = ((a0, -.006), ((a0 + a1) / 2, .002), (a1, -.006)); rows = 7
        for i in range(rows):
            t = i / (rows - 1)
            for a, d in cols: verts.append(((rad(t) + d) * math.cos(a), (rad(t) + d) * math.sin(a), H * t))
        for i in range(rows - 1):
            for j in range(2):
                faces.append((i * 3 + j, i * 3 + j + 1, i * 3 + j + 4, i * 3 + j + 3))
                u0, u1 = off + H * i / (rows - 1) / 3.2, off + H * (i + 1) / (rows - 1) / 3.2
                uvs.append([(u0, strip.v(j / 2)), (u0, strip.v((j + 1) / 2)), (u1, strip.v((j + 1) / 2)), (u1, strip.v(j / 2))])
        emit(g, verts, faces, uvs, weighted_normals(verts, faces, 70), mul(vary(.09, .03), tone), strip_mat('beam0'), m)
    lathe(g, [(rad(i * .235) - .011, H * i * .235) for i in range(5)], m, 'dark', n, tint=(.9, .75, .6), par=(0, .05, 0, 0))
    head(g, m @ T((0, 0, H - .022)), R * .80, 5, mul(tone, (1.2, 1.1, 1.0)), rnd(0, 180))
    lathe(g, [(rad(1) + .004, H - .002), (R * .80, H - .002), (R * .80, H - .026)], m, 'beam1', 24, tint=mul(tone, (1.2, 1.1, 1.0)), along=False)
    for t, w in ((.03, .045), (.24, .038), (.72, .038), (.92, .045)):
        r0, r1 = rad(t), rad(t + w / H)
        lathe(g, [(r0 - .002, 0), (r0 + .008, .003), (r1 + .008, w - .003), (r1 - .002, w)], m @ T((0, 0, H * t)), hoop, 24, tint=(1.1, 1.05, 1), along=False)

def crate(g, m, s=.55):
    for sx in (-1, 1):
        for sy in (-1, 1): box(g, (.06, .06, s), m @ T((sx * (s / 2 - .03), sy * (s / 2 - .03), s / 2)), 'beam0', .008, axis=2, tint=vary(.06))
        for z in (.04, s - .04):
            box(g, (.05, s - .1, .07), m @ T((sx * (s / 2 - .022), 0, z)), 'beam0', .008, axis=1, tint=vary(.06))
            box(g, (s - .1, .05, .07), m @ T((0, sx * (s / 2 - .022), z)), 'beam0', .008, axis=0, tint=vary(.06))
        for k in range(3):
            z = .11 + k * (s - .22) / 2.6 + .04
            box(g, (.022, s - .12, (s - .2) / 3.1), m @ T((sx * (s / 2 - .035), 0, z)), pick(*PLANKS), .005, axis=1, tint=vary(.1))
            box(g, (s - .12, .022, (s - .2) / 3.1), m @ T((0, sx * (s / 2 - .035), z)), pick(*PLANKS), .005, axis=0, tint=vary(.1))
    for k in range(4): box(g, (s / 4 - .006, s - .01, .024), m @ T((-s / 2 + (k + .5) * s / 4, 0, s)), pick(*PLANKS), .005, axis=1, tint=vary(.1))

def rope_coil(g, m, r=.24, turns=5, layers=3, th=.018):
    for l in range(layers):
        for k in range(turns - l) if l == layers - 1 else (0,):
            rr = r - k * th * 1.9
            tube(g, [Vector((rr * math.cos(t), rr * math.sin(t), th + l * th * 1.65)) for t in [TAU * i / 22 for i in range(22)]], th, 'rope', 6, closed=True, matrix=m, tint=vary(.09))
    tube(g, catmull([(r, 0, th), (r + .12, .10, th), (r + .20, .30, th), (r + .06, .46, th)], 4), th, 'rope', 6, matrix=m, tint=vary(.06))

CHEST = T((-1.22, 9.55, MD), (0, 0, 36))
def chest(g):
    m = CHEST
    W, D, H = .74, .46, .34
    for i in range(3):
        for s in (-1, 1): box(g, (W, .03, H / 3 - .004), m @ T((0, s * (D / 2 - .015), .03 + (i + .5) * H / 3)), 'mahog', .006, axis=0, tint=vary(.07))
    for s in (-1, 1): box(g, (.03, D - .02, H), m @ T((s * (W / 2 - .015), 0, .03 + H / 2)), 'mahog', .006, axis=1, tint=vary(.05))
    box(g, (W, D, .03), m @ T((0, 0, .015)), 'mahog', .006, axis=0, tint=(.8, .78, .75))
    for x in (-W / 2 + .06, 0, W / 2 - .06):
        for s in (-1, 1): box(g, (.055, .012, H + .02), m @ T((x, s * (D / 2 + .002), .03 + H / 2)), 'brass', .004, axis=2, tint=GOLD)
    for sx in (-1, 1):
        for sy in (-1, 1): box(g, (.07, .07, .06), m @ T((sx * (W / 2 - .02), sy * (D / 2 - .02), .035)), 'brass', .010, axis=0, tint=GOLD)
    # treasure, drawn while the lid is up
    lid_g = g; g = group('treasure', m @ Vector((0, 0, .03 + H))); st = S['brass']
    def heap(u, v):
        x, y = (u - .5) * (W - .08), (v - .5) * (D - .08)
        return (x, y, .03 + H - .085 + .10 * (math.sin(PI * u) * math.sin(PI * v)) ** .8 + .010 * math.sin(37 * u) * math.cos(29 * v))
    grid(g, heap, 14, 10, lambda u, v: (u, st.v(v)), tint=(.62, .48, .24), par=(.6, .5, .05, 0), matrix=m)
    for k in range(165):
        u, v = rnd(.05, .95), rnd(.06, .94); p = Vector(heap(u, v)); r = rnd(.019, .027); lean = 62 * (k % 5 == 0) + 26
        lathe(g, [(r, .0005), (r, .0042), (r * .84, .0050), (0, .0038)], m @ T((p.x, p.y, p.z + rnd(.002, .010)), (rnd(-lean, lean), rnd(-lean, lean), 0)), 'brass', 9, tint=mul((1.18, 1.0, .62), (rnd(.78, 1.12),) * 3), par=(.85, 1, .10, 0), smooth=30)
    for (u, v), col, r in (((.30, .30), (.95, .08, .12), .026), ((.66, .42), (.08, .42, .95), .030), ((.48, .72), (.05, .70, .36), .024), ((.80, .22), (.95, .08, .12), .020), ((.18, .66), (.08, .42, .95), .020)):
        p = Vector(heap(u, v)); lathe(g, [(0, -r * .9), (r * .55, -r * .45), (r, r * .12), (r * .72, r * .52), (0, r * .52)], m @ T((p.x, p.y, p.z + r * .7), (rnd(-30, 30), rnd(-30, 30), rnd(0, 60))), 'glass', 6, tint=col, par=(0, 1, .30, 0), smooth=10)
    cup = m @ T((.17, .05, .03 + H - .02), (12, 66, 20))
    lathe(g, [(.0, 0), (.036, 0), (.038, .006), (.012, .016), (.010, .050), (.020, .060), (.040, .080), (.046, .120), (.042, .120), (.034, .082), (0, .068)], cup, 'brass', 16, tint=(1.1, .98, .7), par=(1, 1, .05, 0), smooth=45)
    g = lid_g
    hinge = m @ Vector((0, D / 2, .03 + H))
    lid = group('lid', hinge)
    lm = Matrix.Translation(hinge) @ m.to_3x3().to_4x4()
    seg = 8
    for i in range(seg):   # barrel lid
        a = PI * (i + .5) / seg
        r = D / 2
        box(lid, (W, r * PI / seg + .002, .024), lm @ T((0, -D / 2 + r * math.cos(a), .72 * r * math.sin(a) + .004)) @ Matrix.Rotation(math.atan2(.72 * math.cos(a), -math.sin(a)) + PI, 4, 'X'), 'mahog', .004, axis=0, tint=vary(.06))
    for x in (-W / 2 + .06, 0, W / 2 - .06):
        pts = [lm @ Vector((x, -D / 2 + (D / 2 + .014) * math.cos(PI * i / 12), .72 * (D / 2 + .016) * math.sin(PI * i / 12) + .004)) for i in range(13)]
        sweep(lid, [(-.027, 0), (.027, 0), (.027, .008), (-.027, .008)], pts, 'brass', tint=GOLD, up=Vector((0, 0, 1)))
    for s in (-1, 1):
        pts = [(-D / 2 + (D / 2 - .004) * math.cos(PI * i / 12), .72 * (D / 2 - .004) * math.sin(PI * i / 12)) for i in range(13)]
        prism(lid, pts[::-1] if False else pts, .024, lm @ T((s * (W / 2 - .014), 0, .004), (0, 0, 90)), 'mahog', .004, axis=0, tint=vary(.04))
    prism(lid, star(8, .055, .026), .014, lm @ T((0, -D - .012, .02)), 'brass', .004, tint=GOLD)

HATCH_Y, HATCH_W, HATCH_D = 7.85, 1.10, .92
def hatch(g):
    """Companionway to the crew's quarters: a coaming, a ladder in warm light, and a grating that lifts."""
    y0, w, d = HATCH_Y, HATCH_W, HATCH_D
    for s in (-1, 1):
        box(g, (w + .18, .09, .22), T((0, y0 + s * (d / 2 + .045), MD + .11)), 'mahog', .016, axis=0, tint=vary(.03))
        box(g, (.09, d, .22), T((s * (w / 2 + .045), y0, MD + .11)), 'mahog', .016, axis=1, tint=vary(.03))
    for s in (-1, 1):
        for sy in (-1, 1): box(g, (.12, .12, .05), T((s * (w / 2 + .04), y0 + sy * (d / 2 + .04), MD + .205)), 'brass', .012, axis=0, tint=GOLD)
    dp = 1.30; hold = g; g = group('below', (0, y0, MD - .65))       # the way down, lit by its own lantern
    shell(g, -w / 2 - .035, w / 2 + .035, y0 - d / 2 - .035, y0 + d / 2 + .035, MD - dp - .05, MD, leave=('roof',))
    for s in (-1, 1):
        for k in range(4):
            zz = MD - .02 - dp * (k + .5) / 4
            box(g, (w + .08, .03, dp / 4 - .004), T((0, y0 + s * (d / 2 + .015), zz)), 'beam0', .005, axis=0, tint=vary(.07), cuts=3)
            box(g, (.03, d + .02, dp / 4 - .004), T((s * (w / 2 + .015), y0, zz)), 'beam0', .005, axis=1, tint=vary(.07), cuts=2)
    for i in range(5): box(g, (w / 5 - .004, d + .02, .03), T((-w / 2 + (i + .5) * w / 5, y0, MD - .02 - dp)), pick(*PLANKS), .004, axis=1, tint=vary(.08), cuts=2)
    box(g, (.60, .34, .012), T((0, y0 + .24, MD + .004 - dp)), 'canvas', .003, axis=0, tint=(.16, .34, .52))
    for i in range(6):
        box(g, (.66, .135, .032), T((0, y0 - d / 2 + .11 + .088 * i, MD - .10 - .195 * i)), 'mahog', .008, axis=0, tint=vary(.05), cuts=2)
    for s in (-1, 1):
        box(g, (.035, 1.36, .13), T((s * .35, y0 - d / 2 + .34, MD - .60), (-65.5, 0, 0)), 'mahog', .008, axis=1, tint=(.95, .9, .86), cuts=3)
    LIGHTS.append((lantern(g, T((.38, y0 + .30, MD - .16)), .62), 1.1)); g = hold
    lid = group('hatch', (0, y0 + d / 2, MD + .215))
    for i in range(12): box(lid, (.045, d, .045), T((-w / 2 + .05 + i * (w - .1) / 11, y0, MD + .19)), 'beam1', .006, axis=1, tint=vary(.08))
    for i in range(9): box(lid, (w, .045, .028), T((0, y0 - d / 2 + .05 + i * (d - .1) / 8, MD + .212)), 'beam1', .006, axis=0, tint=vary(.08))
    ring = [Vector((.045 * math.cos(t), y0 - d / 2 + .07, MD + .235 + .020 * math.sin(t))) for t in [TAU * k / 14 for k in range(14)]]
    tube(lid, ring, .008, 'brass', 6, closed=True, tint=GOLD)

def props(g):
    barrel(g, T((2.0, 6.35, MD)), .80, .28)
    barrel(g, T((1.78, 6.95, MD)), .74, .26)
    barrel(g, T((-2.02, 11.55, MD)), .80, .28)
    barrel(g, T((-1.92, 6.3, MD)), .78, .27)
    crate(g, T((1.95, 11.55, MD), (0, 0, 9)), .60)
    crate(g, T((1.98, 11.52, MD + .612), (0, 0, -14)), .42)
    crate(g, T((-2.0, 7.05, MD), (0, 0, 7)), .52)
    rope_coil(g, T((1.72, 8.05, MD)), .26, 5, 3, .021)
    rope_coil(g, T((-1.70, 4.55, 0)), .23, 5, 3, .018)
    rope_coil(g, T((1.80, 4.35, 0), (0, 0, 120)), .22, 4, 2, .018)
    barrel(g, T((1.95, 2.15, 0)), .70, .24, tone=(1.08, 1.0, .92), hoop='brass')
    barrel(g, T((-1.98, 2.55, 0)), .70, .24, tone=(1.08, 1.0, .92), hoop='brass')
    # a small swivel gun on each side rail
    for s in (-1, 1):
        x, y, z = s * (hb(9.0) - .05), 7.75, MD + 1.0
        lathe(g, [(.02, 0), (.025, .06), (.05, .09), (.02, .11), (.02, .17)], T((x, y, z)), 'iron', 10, tint=(1.1, 1, 1))
        m = T((x, y, z + .21), (0, 90 * s, 0)) @ T((0, 0, 0), (0, -6, 0))
        lathe(g, [(0, -.26), (.018, -.255), (.022, -.235), (.014, -.215), (.045, -.20), (.062, -.18), (.066, -.05), (.058, .0), (.05, .22), (.046, .30), (.062, .33), (.064, .36), (.05, .37), (.034, .37), (.032, .2), (0, .2)], m, 'brass', 16, tint=(.92, .84, .7), smooth=45)

def hanging_lanterns(g):
    """Lanterns near the viewer hang from a spar overhead and swing with the ship."""
    box(g, (5.3, .15, .17), T((0, 2.42, 3.66), (4, 0, 0)), 'beam0', .03, axis=0, tint=(1.0, .95, .88))
    for x in (-1.9, -.95, 0, .95, 1.9): box(g, (.06, .162, .182), T((x, 2.42, 3.66), (4, 0, 0)), 'iron', .006, axis=0, tint=(1.1, 1.05, 1))
    for s in (-1, 1):
        x = s * (hb(2.42) - .06)
        box(g, (.15, .15, 3.45), T((x, 2.42, 1.86)), 'navy', .022, axis=2, tint=(1, 1, 1))
        for z in (1.12, 2.2, 3.3): box(g, (.172, .172, .05), T((x, 2.42, z)), 'brass', .008, axis=0, tint=GOLD)
        knee = catmull([(x - s * .06, 2.42, 2.72), (x - s * .12, 2.42, 3.10), (x - s * .30, 2.42, 3.38), (x - s * .66, 2.42, 3.52)], 5)
        sweep(g, rounded(.10, .11, .02, 1), knee, 'mahog', tint=(1, .96, .92), up=Vector((0, 1, 0)), smooth=50)
    for i, (x, s) in enumerate(((-.62, 1.0), (.66, 1.0))):
        p = Vector((x, 2.42, 3.56))
        gg = group(f'lantern{i}', p)
        LIGHTS.append((lantern(gg, Matrix.Translation(p), 1.0, chain=.10, pane=group(f'pane{i}', p)), 2.3))

def nameplate():
    """The board between the lanterns: the app writes the day on it. A brass stud at each end is a button."""
    p = Vector((.02, 2.42, 3.56)); g = group('plate', p); w, h = .88, .212; c = p + Vector((0, 0, -.36)); y = -.0165
    box(g, (w + .03, .026, h + .03), T(c), 'mahog', .008, axis=0, tint=(1.0, .95, .9), cuts=4)
    f = pic_uv('board'); n = 8
    for i in range(n):
        u0, u1 = i / n, (i + 1) / n; P = [c + Vector((-w / 2 + w * u, y, (v - .5) * h)) for u, v in ((u0, 0), (u1, 0), (u1, 1), (u0, 1))]
        emit(g, P, [(0, 1, 2, 3)], [[f(u0, 0), f(u1, 0), f(u1, 1), f(u0, 1)]], [[Vector((0, -1, 0))] * 4], (1.0, .97, .94, PIC), (0, .25, 0, 0))
    edge = [c + Vector((sx * (w / 2 + .006), y + .004, sz * (h / 2 + .006))) for sx, sz in ((-1, -1), (1, -1), (1, 1), (-1, 1))]
    tube(g, edge, .0085, 'brass', 6, closed=True, tint=GOLD)
    for s in (-1, 1):
        q = c + Vector((s * (w / 2 - .064), y, 0))
        lathe(g, [(.056, 0), (.056, .006), (.050, .012), (.046, .010), (0, .013)], Matrix.Translation(q) @ Matrix.Rotation(PI / 2, 4, 'X'), 'brass', 28, tint=(1, .96, .86), smooth=40)
        disc(g, Matrix.Translation(q + Vector((0, -.0142, 0))) @ Matrix.Rotation(PI / 2, 4, 'X'), .0445, 'stud0' if s < 0 else 'stud1', 28, par=(0, .55, 0, 0))
        x = c.x + s * .31; top = c.z + h / 2
        tube(g, [Vector((x + .016 * math.cos(t), p.y, top + .024 + .016 * math.sin(t))) for t in [TAU * k / 12 for k in range(12)]], .0045, 'brass', 5, closed=True, tint=GOLD)
        tube(g, catmull([(x, p.y, top + .030), (x - s * .010, p.y, top + .13), (x - s * .004, p.y, p.z + .02)], 5), .0085, 'rope', 6, tint=(1.05, 1, .95))
        for k in range(3): lathe(g, [(.0125, 0), (.0135, .004), (.0125, .008)], T((x - s * .001, p.y, top + .040 + k * .009)), 'rope', 8, tint=(.95, .9, .85))

# ------------------------------------------------------------------ cloth (animated in the shader)
def sails():
    g = group('sail', (0, MAST_Y + .4, YARD_Z))
    W0, W1, H = 5.3, 5.8, YARD_Z - .12 - FOOT_Z
    f = pic_uv('sail')
    def shape(u, v):   # v: 0 foot, 1 head
        w = W1 + (W0 - W1) * v
        x = (u - .5) * w
        roach = .34 * (1 - (2 * u - 1) ** 2) * (1 - v)      # the foot arches up in the middle
        z = FOOT_Z + H * v + roach
        b = math.sin(PI * (.08 + .84 * v)) ** .8 * math.cos((u - .5) * PI * .86) ** .7
        return (x * (1 - .05 * b), MAST_Y + .46 + 1.05 * b, z)
    # par: sway weight grows away from the head and the corners
    nu, nv = 30, 22
    verts = [Vector(shape(i / nu, j / nv)) for j in range(nv + 1) for i in range(nu + 1)]
    faces, uvs, pars = [], [], []
    for j in range(nv):
        for i in range(nu):
            a = j * (nu + 1) + i
            faces.append((a, a + 1, a + nu + 2, a + nu + 1))
            uvs.append([f(i / nu, j / nv), f((i + 1) / nu, j / nv), f((i + 1) / nu, (j + 1) / nv), f(i / nu, (j + 1) / nv)])
            pars.append((0, 0, 0, 0))
    emit(g, verts, faces, uvs, weighted_normals(verts, faces, 80), (1, 1, 1, PIC), pars, None, CH_SAIL)
    return g

WIND = Vector((.80, .60, 0))      # toward the starboard bow
def flags(g):
    """Two swallowtail pennants on the forecastle and the ship's own flag above the yard. The shader makes them fly."""
    f = group('flags', (0, BULK, FD + 2))
    st = S['canvas']
    def cloth(at, L, h0, h1, notch, nu, nv, uv, tint, stripe=None):
        verts = []
        for j in range(nv + 1):
            for i in range(nu + 1):
                u, v = i / nu, j / nv; h = h0 + (h1 - h0) * u
                cut = notch * (1 - abs(2 * v - 1)) * max(0, (u - .55) / .45) ** 1.0
                verts.append(Vector(at) + WIND * (L * u - cut) + Vector((0, 0, (v - .5) * h - .10 * L * u * u)))
        faces, uvs, pars, tints = [], [], [], []
        for j in range(nv):
            for i in range(nu):
                a = j * (nu + 1) + i; faces.append((a, a + 1, a + nu + 2, a + nu + 1))
                uvs.append([uv(p / nu, q / nv) for p, q in ((i, j), (i + 1, j), (i + 1, j + 1), (i, j + 1))])
                pars.append([0, 0, 0, 0]); tints.append(stripe if stripe and j in (0, nv - 1) else tint)
        emit(f, verts, faces, uvs, weighted_normals(verts, faces, 80), tints, pars)
        # how freely each face moves is written per corner by package.py from the distance to the staff
        FLY.append((Vector(at), L))
    for s in (-1, 1):
        x, y = s * (hb(BULK) - .06), BULK + .02
        lathe(g, [(.026, 0), (.022, .9), (.016, 1.78), (0, 1.79)], T((x, y, FD + .92)), 'mahog', 8, tint=(1.05, 1, .95))
        ball(g, .036, T((x, y, FD + 2.73)), 'brass', 12, 7, tint=GOLD)
        cloth((x + .02, y, FD + 2.42), 1.30, .46, .34, .36, 14, 4, lambda u, v: (.1 + u * .4, st.v(v)), (.86, .20, .13, 0.0), (1.05, .74, .30, 0.0))
    p = pic_uv('flag')
    cloth((.16, MAST_Y + .04, 7.72), 1.55, 1.05, 1.02, 0, 14, 7, p, (1, 1, 1, PIC))
FLY = []

def gull():
    """One gull, half a span of 1, looking along +y. par.w is the place along the wing; the shader beats it."""
    g = group('gull')
    st = S['paper']; white, grey, ink = (1.10, 1.12, 1.16), (.66, .73, .82), (.16, .17, .20)
    secs = [(0, .11, -.10, .012), (.10, .135, -.115, .03), (.26, .17, -.10, .035), (.45, .175, -.055, .028), (.62, .11, -.065, .02), (.80, .015, -.095, .012), (.93, -.075, -.145, .006), (1.0, -.155, -.175, 0)]
    for s in (-1, 1):
        for up in (1, 0):
            verts, faces, uvs, tints, pars = [], [], [], [], []
            for q, a, b, c in secs:
                for k in range(4): verts.append(Vector((s * max(q, .02), a + (b - a) * k / 3, .03 + c * (1, 1.15, .7, 0)[k] * (1 if up else .55))))
            for i in range(len(secs) - 1):
                for k in range(3):
                    f = (i * 4 + k, i * 4 + k + 1, i * 4 + k + 5, i * 4 + k + 4)
                    if (s > 0) != (up == 1): f = f[::-1]
                    faces.append(f); uvs.append([(.2, st.v(.5))] * 4)
                    tone = ink if i >= 5 else (grey if up and k < 2 else white); tints.append((*tone, 0.0)); pars.append((0, .1, 0, 0))
            emit(g, verts, faces, uvs, weighted_normals(verts, faces, 80), tints, pars)
    lathe(g, [(0, -.40), (.035, -.33), (.070, -.18), (.086, -.02), (.080, .12), (.058, .22), (.054, .28), (.038, .33), (.014, .35), (0, .352)], Matrix.Rotation(-PI / 2, 4, 'X'), 'paper', 9, tint=(*white, 0.0), par=(0, .1, 0, 0), smooth=80)
    lathe(g, [(.016, .34), (.010, .39), (0, .43)], Matrix.Rotation(-PI / 2, 4, 'X'), 'paper', 5, tint=(1.35, .72, .16, 0.0), par=(0, .2, 0, 0))
    grid(g, lambda u, v: ((u - .5) * (.05 + .16 * v), -.30 - .20 * v, .012), 3, 1, lambda u, v: (.2, st.v(.5)), tint=(*white, 0.0), par=(0, .1, 0, 0), two_sided=True)

def build():
    kit.RNG.seed(7)
    s = group('ship')
    decks(s); quarterdeck_sides(s); break_rail(s); stairs(s); main_sides(s); hull_shell(s)
    bulkhead(s); doors(); forecastle(s); figurehead(s); mast(s); yard(s); rigging(s)
    helm_stand(s); wheel(); binnacle(s); chart_table(s); lectern(s); water_cask(s); bell(s); telescope(s)
    hatch(s); chest(s); props(s); hanging_lanterns(s); nameplate(); sails(); flags(s); gull()
    return GROUPS
