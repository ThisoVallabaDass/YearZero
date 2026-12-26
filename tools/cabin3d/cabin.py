"""The Captain's Cabin: the room behind the port door of the Captain's Deck.
X to the right, Y from the door (y = -1) to the stern windows (y = 6), Z up, metres. The visitor stands near (0, -.35).
Reuses the Deck's mesh kit and its smaller pieces (lantern, chest, telescope, quill), so both rooms belong to one ship."""
import math
from mathutils import Vector, Matrix
from kit import *
import kit, ship
from ship import GOLD, PIC, fine, rivet, moulding, flame, lantern, star, quill, disc, picture, crest, baluster_profile, planks, shell, LIGHTS
from places import PLACES

ship.PICS.clear(); ship.PICS.update(PLACES)
ship.hb = lambda y: 99
CEIL, SILL = 2.74, .80
HALF, DOOR_Y, CORNER_Y = 1.95, -1.0, 4.55         # half width, door wall, where the corner walls start
BOW_X, BOW_Y, BULGE = 1.30, 5.85, .30             # ends of the curved stern wall and how far it swells out
def arc(x): return BOW_Y + BULGE * (1 - (x / BOW_X) ** 2)
def arc_turn(x): return math.degrees(math.atan(-2 * BULGE * x / BOW_X ** 2))
WINDOWS = [(-.86, .70, 2.32), (0, .88, 2.50), (.86, .70, 2.32)]      # middle, width, top

# ------------------------------------------------------------------ light-map charts
LM = 2048.0
CHARTS = ship.CHARTS; CHARTS.clear()
def flat_chart(cid, rect, m, a0, a1, b0, b1, wall=True, lim=.8):
    """Wall: local x and z, facing local -y. Otherwise local x and y, facing up."""
    CHARTS[cid] = rect; x, y, w, h = rect; inv = m.inverted(); n = (m.to_3x3() @ Vector((0, -1, 0) if wall else (0, 0, 1))).normalized()
    def uv(p):
        q = inv @ p; b = q.z if wall else q.y
        s = min(max((q.x - a0) / (a1 - a0), 0), 1); t = min(max((b - b0) / (b1 - b0), 0), 1)
        return ((x + 1.5 + s * (w - 3)) / LM, (y + 1.5 + t * (h - 3)) / LM)
    return lambda c, fn: (cid, uv) if fn.dot(n) > lim else None

ID = Matrix.Identity(4)
LEFT = T((-HALF, DOOR_Y, 0), (0, 0, 90)); RIGHT = T((HALF, CORNER_Y, 0), (0, 0, -90))
L_SIDE = CORNER_Y - DOOR_Y
SLANT = math.degrees(math.atan2(BOW_Y - CORNER_Y, HALF - BOW_X)); L_CORNER = math.hypot(HALF - BOW_X, BOW_Y - CORNER_Y)
CORNER_L = T((-HALF, CORNER_Y, 0), (0, 0, SLANT)); CORNER_R = T((BOW_X, BOW_Y, 0), (0, 0, -SLANT))
BACK = T((HALF, DOOR_Y, 0), (0, 0, 180))
DESK = T((0, 3.30, 0)); DW, DD, DH = 1.84, .86, .79
RUG = T((0, 2.55, 0)); RW, RD = 2.72, 1.70

CH_FLOOR = flat_chart(0, (0, 0, 975, 1375), ID, -1.97, 1.97, -1.05, 6.0, wall=False)
CH_RUG = flat_chart(1, (985, 0, 650, 475), RUG, -RW / 2, RW / 2, -RD / 2, RD / 2, wall=False)
CH_DESK = flat_chart(2, (985, 485, 640, 320), DESK, -DW / 2 - .02, DW / 2 + .02, -DD / 2 - .02, DD / 2 + .02, wall=False)
CH_STERN = flat_chart(3, (985, 815, 540, 560), ID, -1.32, 1.32, 0, CEIL)
CH_CL = flat_chart(4, (1535, 815, 250, 550), CORNER_L, 0, L_CORNER, 0, CEIL); CH_CR = flat_chart(5, (1791, 815, 250, 550), CORNER_R, 0, L_CORNER, 0, CEIL)
CH_CEIL = flat_chart(6, (1645, 0, 398, 800), T((0, 0, 0), (0, 180, 0)), -1.97, 1.97, -1.05, 6.2, wall=False)
CH_LEFT = flat_chart(7, (0, 1385, 840, 325), LEFT, 0, L_SIDE, 0, CEIL); CH_RIGHT = flat_chart(8, (0, 1716, 840, 325), RIGHT, 0, L_SIDE, 0, CEIL)
CH_BACK = flat_chart(9, (850, 1385, 560, 390), BACK, 0, 2 * HALF, 0, CEIL)
CH_SEAT = flat_chart(10, (850, 1785, 700, 150), ID, -1.55, 1.55, 5.20, 6.0, wall=False)

VELVET, DEEP = (.62, .085, .075), (.44, .055, .06)
WARM = (1.10, 1.02, .94)

# ------------------------------------------------------------------ the shell of the room
def floor(g):
    planks(g, -1.97, 1.97, DOOR_Y - .06, 6.05, 0, .19, chart=CH_FLOOR, nails=True, lengths=(1.8, 3.0))
    grid(g, lambda u, v: (-2 + 4 * u, -1.1 + 7.2 * v, -.014), 2, 4, lambda u, v: (u, S['dark'].v(.5)), tint=(.7, .6, .55), par=(0, .25, 0, 0))

def ceiling(g):
    n = 13; w = 2 * (HALF + .02) / n
    for i in range(n):
        box(g, (w - .006, 7.15, .035), T((-HALF - .02 + (i + .5) * w, 2.52, CEIL + .0175)), pick(*BEAMS), .004, axis=1, tint=mul(vary(.10), (1.25, 1.16, 1.06)), chart=CH_CEIL, cuts=5)
    grid(g, lambda u, v: (2 - 4 * u, -1.1 + 7.3 * v, CEIL + .012), 2, 2, lambda u, v: (u, S['dark'].v(.5)), tint=(.6, .5, .45))
    for y in (-.45, .85, 2.15, 3.45, 4.72):
        box(g, (3.92, .17, .17), T((0, y, CEIL - .085)), 'beam0', .018, axis=0, tint=vary(.04), cuts=7)
        moulding(g, [Vector((-1.93, y - .086, CEIL - .15)), Vector((1.93, y - .086, CEIL - .15))], 0, .020, side=1)
        for s in (-1, 1):       # knees
            k = catmull([(s * 1.90, y, CEIL - .62), (s * 1.86, y, CEIL - .40), (s * 1.70, y, CEIL - .22), (s * 1.42, y, CEIL - .16)], 4)
            sweep(g, rounded(.11, .12, .02, 1), k, 'mahog', tint=(1.05, 1, .95), up=Vector((0, 1, 0)), smooth=50)

def panel_wall(g, m, L, chart, n, skip=()):
    """Mahogany wainscot with recessed navy panels, a gilt rail, and honey boards above."""
    H0, H1 = .10, .92; at = lambda x, y, z: m @ T((x, y, z)); w = L / n
    box(g, (L, .05, H0), at(L / 2, -.010, H0 / 2), 'mahog', .008, axis=0, tint=(.86, .82, .8), chart=chart, cuts=4)
    for z0, z1 in ((H0, H0 + .09), (H1 - .09, H1)): box(g, (L, .03, z1 - z0), at(L / 2, .010, (z0 + z1) / 2), 'mahog', .004, axis=0, tint=vary(.03), chart=chart, cuts=6)
    for i in range(n + 1):
        x = min(max(i * w, .045), L - .045); box(g, (.09, .03, H1 - H0 - .18), at(x, .010, (H0 + H1) / 2), 'mahog', .004, axis=2, tint=vary(.04), chart=chart, cuts=2)
    for i in range(n):
        x0, x1 = (.09 if i == 0 else i * w + .045), (L - .09 if i == n - 1 else (i + 1) * w - .045); z0, z1 = H0 + .09, H1 - .09
        box(g, (x1 - x0, .012, z1 - z0), at((x0 + x1) / 2, .022, (z0 + z1) / 2), 'navy', .002, axis=0, tint=vary(.04, .01), chart=chart)
        path = [m @ Vector((x, .010, z)) for x, z in ((x0 + .018, z0 + .018), (x1 - .018, z0 + .018), (x1 - .018, z1 - .018), (x0 + .018, z1 - .018))]
        tube(g, path, .0075, 'mould', 5, closed=True, tint=GOLD, par=MAT['gold'])
    nb = max(4, round(L / .155)); bw = L / nb
    for i in range(nb):
        box(g, (bw - .005, .024, CEIL - H1 - .03), at((i + .5) * bw, .012, (CEIL + H1 + .03) / 2), pick(*BEAMS), .004, axis=2, tint=mul(vary(.08), (1.30, 1.17, 1.02)), chart=chart, cuts=4)
    grid(g, lambda u, v: m @ Vector((L * u, .020, .9 + (CEIL - .9) * v)), 1, 1, lambda u, v: (u, S['dark'].v(.5)), tint=(.7, .6, .55))
    sweep(g, [(-.030, 0), (.016, 0), (.034, .012), (.034, .026), (.020, .040), (-.030, .040)], [m @ Vector((x * L, 0, H1 - .004)) for x in (0, .25, .5, .75, 1)], 'mahog', tint=(1.1, 1.04, .98), flat_side=True, smooth=45)
    moulding(g, [m @ Vector((x * L, -.010, H1 - .030)) for x in (0, .5, 1)], 0, .024, side=1)
    sweep(g, [(-.02, 0), (.020, 0), (.035, .02), (.06, .05), (.085, .065), (.085, .10), (-.02, .10)], [m @ Vector((x * L, 0, CEIL - .10)) for x in (0, .25, .5, .75, 1)], 'mahog', tint=(1.05, 1, .95), flat_side=True, smooth=35)

def post(g, x, y, turn=0.0):
    """A navy corner post with gilt bands."""
    m = T((x, y, 0), (0, 0, turn))
    box(g, (.13, .13, CEIL), m @ T((0, 0, CEIL / 2)), 'navy', .016, axis=2, tint=(1.05, 1.05, 1.05), cuts=5)
    for z in (.12, .95, 2.45):
        sq = [m @ Vector((a * .065, b * .065, z)) for a, b in ((-1, -1), (1, -1), (1, 1), (-1, 1))]
        sweep(g, [(0, -.018), (.014, -.012), (.020, 0), (.014, .012), (0, .018)], sq, 'mould', closed_profile=False, closed=True, tint=GOLD, fit=True, flat_side=True)

def stern(g):
    """The curved stern wall: boards that leave three arched windows open."""
    def top(x):
        for c, w, t in WINDOWS:
            d = abs(x - c)
            if d < w / 2: r = w * .30; return t - r + r * math.sqrt(max(1 - (d / (w / 2)) ** 2, 0))
        return None
    edges = sorted({-BOW_X, BOW_X} | {round(c + s * w / 2, 4) for c, w, _ in WINDOWS for s in (-1, 1)})
    for a, b in zip(edges[:-1], edges[1:]):
        n = max(1, round((b - a) / .11))
        for i in range(n):
            x0, x1 = a + (b - a) * i / n, a + (b - a) * (i + 1) / n; cx = (x0 + x1) / 2; m = T((cx, arc(cx) + .04, 0), (0, 0, arc_turn(cx))); w = (x1 - x0) / math.cos(math.radians(arc_turn(cx))) - .002
            tint = mul(vary(.05), (1.0, .97, .94))
            if top(cx) is None:
                box(g, (w, .09, CEIL), m @ T((0, 0, CEIL / 2)), 'mahog', .003, axis=2, tint=tint, chart=CH_STERN, cuts=6); continue
            box(g, (w, .09, SILL), m @ T((0, 0, SILL / 2)), 'mahog', .003, axis=2, tint=tint, chart=CH_STERN, cuts=2)
            xs = [x0 + (x1 - x0) * k / 4 for k in range(5)]; low = [((x - cx) * w / (x1 - x0), top(min(max(x, a + 1e-4), b - 1e-4))) for x in xs]
            prism(g, low + [(w / 2, CEIL), (-w / 2, CEIL)], .09, m, 'mahog', .003, axis=2, tint=tint, chart=CH_STERN)
    for c, w, t in WINDOWS:
        r = w * .30; out = lambda x, z, y=0: Vector((x, arc(x) + y, z))
        rim = [(c - w / 2, SILL)] + [(c - w / 2, SILL + (t - r - SILL) * k / 5) for k in range(1, 6)] + [(c - w / 2 * math.cos(PI * k / 16), t - r + r * math.sin(PI * k / 16)) for k in range(1, 16)] + [(c + w / 2, SILL + (t - r - SILL) * k / 5) for k in range(5, -1, -1)]
        for rad, y, st in ((.026, -.022, 'brass'), (.013, -.010, 'mould')):       # a gilt frame, and one inside it
            k = 1 if st == 'brass' else .93
            tube(g, [out(c + (x - c) * k, SILL + (z - SILL) * (1 - (1 - k) * .45), y) for x, z in rim], rad, st, 8 if st == 'brass' else 5, tint=GOLD, caps=True)
        def zt(x): return t - r + r * math.sqrt(max(1 - ((x - c) / (w / 2)) ** 2, 0))
        cols = 4 if w > .8 else 3
        for k in range(1, cols):
            x = c - w / 2 + w * k / cols; tube(g, [out(x, SILL, .03), out(x, (SILL + zt(x)) / 2, .03), out(x, zt(x), .03)], .0085, 'brass', 5, tint=GOLD)
        rows = 5
        for k in range(1, rows):
            z = SILL + (t - r - SILL) * k / (rows - .5); a = w / 2 if z <= t - r else w / 2 * math.sqrt(max(1 - ((z - t + r) / r) ** 2, 0))
            tube(g, [out(c - a + 2 * a * j / 6, z, .03) for j in range(7)], .0085 if k != 3 else .012, 'brass', 5, tint=GOLD)
        # the panes: a thin film, drawn after everything else
        for k in range(6):
            x0, x1 = c - w / 2 + w * k / 6, c - w / 2 + w * (k + 1) / 6; P = [out(x0, SILL, .04), out(x1, SILL, .04), out(x1, zt(x1), .04), out(x0, zt(x0), .04)]
            n = newell(P) if (P[2] - P[1]).length > 1e-3 else Vector((0, -1, 0)); emit(group('glass'), P, [(0, 1, 2, 3)], [[(.2, S['glass'].v(.5))] * 4], [[n] * 4], (.55, .74, .82), (0, 1, 0, 0))
        box(g, (w + .10, .10, .035), T((c, arc(c) - .03, SILL - .012), (0, 0, arc_turn(c))), 'mahog', .008, axis=0, tint=WARM, cuts=2)
    for x in (-.475, .475):         # half columns between the windows
        lathe(g, [(.036, SILL), (.036, SILL + .03), (.026, SILL + .05), (.028, SILL + .4), (.024, 2.14), (.026, 2.16), (.036, 2.20), (.038, 2.24)], T((x, arc(x) - .03, 0)), 'mahog', 12, tint=WARM, smooth=45)
        for z in (SILL + .05, 2.16): lathe(g, [(.028, z), (.034, z + .008), (.028, z + .018)], T((x, arc(x) - .03, 0)), 'brass', 12, tint=GOLD)
    xs = [-BOW_X + 2 * BOW_X * i / 14 for i in range(15)]
    sweep(g, [(-.02, 0), (.020, 0), (.035, .02), (.06, .05), (.085, .065), (.085, .10), (-.02, .10)], [Vector((x, arc(x), CEIL - .10)) for x in xs], 'mahog', tint=(1.05, 1, .95), flat_side=True, smooth=35)
    moulding(g, [Vector((x, arc(x), CEIL - .115)) for x in xs], 0, .024, side=1)

def window_seat(g):
    """A bench under the windows with velvet cushions."""
    y0 = 5.36
    box(g, (2.96, .035, .38), T((0, y0 + .02, .23)), 'mahog', .006, axis=0, tint=(.95, .92, .9), cuts=6)
    for i in range(5):
        x = -1.16 + i * .58; box(g, (.46, .016, .24), T((x, y0, .23)), 'navy', .004, axis=0, tint=vary(.04, .01))
        tube(g, [Vector((x + a * .215, y0 - .010, .23 + b * .105)) for a, b in ((-1, -1), (1, -1), (1, 1), (-1, 1))], .0065, 'mould', 5, closed=True, tint=GOLD, par=MAT['gold'])
    box(g, (3.02, .74, .035), T((0, y0 + .36, .425)), 'mahog', .010, axis=0, tint=WARM, cuts=5)
    for i in range(3):              # seat cushions
        x = -.92 + i * .92; w = .90
        def pad(u, v, x=x, w=w):
            a, b = abs(2 * u - 1), abs(2 * v - 1); puff = (1 - a ** 6) ** .5 * (1 - b ** 6) ** .5
            return (x + (u - .5) * w, y0 + .02 + v * .46, .445 + .075 * puff - .010 * math.cos(u * PI * 6) * math.cos(v * PI * 2) * puff)
        grid(g, pad, 18, 8, lambda u, v: (u * .3, S['canvas'].v(v)), tint=mul(VELVET, (rnd(.92, 1.08),) * 3), par=(0, .12, 0, 0), chart=CH_SEAT, smooth=80)
        tube(g, [Vector(pad(u, v)) + Vector((0, -.004, .004)) for u, v in [(k / 10, 0) for k in range(11)]], .007, 'rope', 5, tint=(1.1, .92, .55))
    for x, a, c in ((-1.05, 12, (.14, .24, .40)), (-.72, -16, (.86, .60, .22)), (.98, -10, (.14, .24, .40))):       # loose cushions
        m = T((x, y0 + .34, .66), (-22, 0, a))
        def cush(s): return lambda u, v: ((u - .5) * .34 * (1 - .10 * math.sin(PI * v)), -s * .075 * (math.sin(PI * u) * math.sin(PI * v)) ** .45, (v - .5) * .34 * (1 - .10 * math.sin(PI * u)))
        for s in (-1, 1): grid(g, (lambda f: (lambda u, v: f(u if s > 0 else 1 - u, v)))(cush(s)), 10, 10, lambda u, v: (u * .1, S['canvas'].v(v)), tint=c, par=(0, .1, 0, 0), matrix=m, smooth=80)

def curtains(g):
    """Velvet at both ends of the windows and a swagged pelmet; the shader lets them breathe."""
    c = group('curtain', (0, 5.5, 1.5)); y = 5.62; z1, z0 = 2.56, .50
    tube(g, [Vector((-1.42 + 2.84 * k / 8, y, z1 + .02)) for k in range(9)], .016, 'brass', 8, tint=GOLD, caps=True)
    for s in (-1, 1):
        ball(g, .032, T((s * 1.44, y, z1 + .02)), 'brass', 10, 6, tint=GOLD)
        def drape(u, v, s=s):       # v: 0 hem .. 1 rod
            z = z0 + (z1 - z0) * v; tie = math.exp(-((z - 1.18) / .30) ** 2); wide = (.30 - .17 * tie + (.06 if z < 1.0 else 0) * (1 - v)) * (1.0 if v < .97 else .98)
            outer = 1.36 - .02 * tie; fold = math.cos(u * TAU * 5.0 + .5 * math.sin(z * 3)) * (.030 - .012 * tie)
            return (s * (outer - wide * u), y - .012 + fold - .03 * tie, z)
        nu, nv = 40, 18; verts, faces, uvs, pars = [], [], [], []
        for j in range(nv + 1):
            for i in range(nu + 1): verts.append(Vector(drape(i / nu if s < 0 else 1 - i / nu, j / nv)))
        for j in range(nv):
            for i in range(nu):
                a = j * (nu + 1) + i; faces.append((a, a + 1, a + nu + 2, a + nu + 1)); uvs.append([(q * .12, S['canvas'].v(r)) for q, r in ((i / nu, j / nv), ((i + 1) / nu, j / nv), ((i + 1) / nu, (j + 1) / nv), (i / nu, (j + 1) / nv))])
                v = (j + .5) / nv; z = z0 + (z1 - z0) * v; pars.append((0, .15, 0, min(1, max(0, (1 - v)) * 1.1) * (1 - .75 * math.exp(-((z - 1.18) / .22) ** 2))))
        emit(c, verts, faces, uvs, weighted_normals(verts, faces, 80), [mul(VELVET, (1.06,) * 3) if j % 2 else VELVET for j in range(len(faces))], pars)
        # hem, tie-back and tassel
        hem = [Vector(drape(k / nu, 0)) for k in range(nu + 1)]
        sweep(c, [(-.008, -.02), (.008, -.02), (.008, .012), (-.008, .012)], hem, 'rope', tint=(1.1, .9, .5), flat_side=True, smooth=60)
        tie = [Vector((s * (1.31 - .11 * math.cos(t) + .02), y - .035 - .065 * math.sin(t), 1.18 - .03 * math.sin(t))) for t in [PI * k / 10 for k in range(11)]]
        tube(g, tie, .012, 'rope', 6, tint=(1.15, .95, .5))
        lathe(g, [(0, .02), (.018, .012), (.020, 0), (.012, -.012), (.022, -.03), (.026, -.12), (0, -.122)], T((s * 1.23, y - .11, 1.13)), 'rope', 10, tint=(1.15, .95, .5))
    for k in range(3):          # swags
        x0, x1 = -1.40 + k * .934, -1.40 + (k + 1) * .934
        def swag(u, v, x0=x0, x1=x1):
            d = (1 - (2 * u - 1) ** 2); return (x0 + (x1 - x0) * u, y - .045 - .035 * d - .020 * math.cos(v * TAU * 2.5) * (.3 + d), z1 + .03 - (.07 + .20 * d) * (1 - v) - .02 * d)
        nu, nv = 18, 9; verts, faces, uvs, pars = [], [], [], []
        for j in range(nv + 1):
            for i in range(nu + 1): verts.append(Vector(swag(i / nu, j / nv)))
        for j in range(nv):
            for i in range(nu):
                a = j * (nu + 1) + i; faces.append((a, a + 1, a + nu + 2, a + nu + 1)); uvs.append([(q * .2, S['canvas'].v(r)) for q, r in ((i / nu, j / nv), ((i + 1) / nu, j / nv), ((i + 1) / nu, (j + 1) / nv), (i / nu, (j + 1) / nv))]); pars.append((0, .15, 0, .22 * (1 - j / nv)))
        emit(c, verts, faces, uvs, weighted_normals(verts, faces, 80), DEEP if k == 1 else VELVET, pars)
        tube(c, [Vector(swag(i / 18, 0)) for i in range(19)], .009, 'rope', 5, tint=(1.15, .95, .5))

# ------------------------------------------------------------------ the door end
AW, AH = .92, 2.02
def door_end(g):
    y = DOOR_Y; tz = lambda x: AH - AW / 2 * .7 + AW / 2 * .7 * math.sqrt(max(1 - (x / (AW / 2)) ** 2, 0)) if abs(x) < AW / 2 else 0
    n = 26; w = 2 * HALF / n
    for i in range(n):
        cx = -HALF + (i + .5) * w; xs = [cx - w / 2 + w * k / 4 for k in range(5)]
        for e in (-AW / 2, AW / 2):
            if xs[0] < e < xs[-1]: xs += [e - .0005, e + .0005]
        xs = sorted(xs); low = [(x, tz(x)) for x in xs]
        low = [low[0]] + [p for k, p in enumerate(low[1:], 1) if k == len(low) - 1 or p[1] > 0 or low[k - 1][1] > 0 or low[k + 1][1] > 0]
        prism(g, low + [(xs[-1], CEIL), (xs[0], CEIL)], .07, T((0, y - .045, 0)), 'navy', .004, axis=2, tint=vary(.05, .01), chart=CH_BACK, wear=1.2)
    rim = [(-AW / 2, 0)] + [(-AW / 2, AH * .3), (-AW / 2, AH * .6)] + [(-AW / 2 * math.cos(PI * k / 14), AH - AW * .35 + AW * .35 * math.sin(PI * k / 14)) for k in range(0, 15)] + [(AW / 2, AH * .6), (AW / 2, AH * .3), (AW / 2, 0)]
    for yy, s in ((y + .002, 1), (y - .092, -1)):
        tube(g, [Vector((x * 1.05, yy, z * 1.012)) for x, z in rim], .034, 'mahog', 8, tint=WARM)
        tube(g, [Vector((x * 1.13, yy, z * 1.032)) for x, z in rim], .012, 'mould', 6, tint=GOLD, par=MAT['gold'])
    for (xa, za), (xb, zb) in zip(rim[:-1], rim[1:]):
        q = [Vector((xa, y - .08, za)), Vector((xa, y - .01, za)), Vector((xb, y - .01, zb)), Vector((xb, y - .08, zb))]; nn = newell(q)
        if nn.dot(Vector((0, y, 1)) - q[0]) < 0: q = q[::-1]; nn = -nn
        st = S['beam2']; emit(g, q, [(0, 1, 2, 3)], [[(.1, st.v(.1)), (.14, st.v(.1)), (.14, st.v(.6)), (.1, st.v(.6))]], [[nn] * 4], (.9, .85, .8), strip_mat('beam2'))
    crest(g, Vector((0, y - .10, 2.32)), .24)
    d = group('door', (-AW / 2 + .01, y - .045, 0)); w, h = AW - .02, AH - .012; nb = 6; bw = w / nb
    zt = lambda x: h - w * .35 + w * .35 * math.sqrt(max(1 - (x / (w / 2)) ** 2, 0))
    for i in range(nb):
        x0, x1 = -w / 2 + i * bw + .002, -w / 2 + (i + 1) * bw - .002
        prism(d, [(x0, .012), (x1, .012)] + [(x1 + (x0 - x1) * k / 4, zt(x1 + (x0 - x1) * k / 4)) for k in range(5)], .05, T((0, y - .045, 0)), pick(*BEAMS), .005, axis=2, tint=mul(vary(.07), (1.25, 1.15, 1.0)), wear=1.25)
    prism(d, [(-w * .46, .02), (w * .46, .02)] + [(w * .46 * math.cos(PI * k / 12), h - w * .36 + w * .33 * math.sin(PI * k / 12)) for k in range(13)], .02, T((0, y - .045, 0)), 'beam2', .002, axis=2, tint=(.8, .74, .7))
    for zz in (.32, 1.42):
        for s in (-1, 1):
            yy = y - .045 + s * .032; box(d, (w * .74, .012, .06), T((-w * .10, yy, zz)), 'iron', .004, axis=0, tint=(1.15, 1.1, 1.05)); prism(d, star(4, .062, .03), .012, T((w * .29, yy, zz)), 'iron', .003, tint=(1.15, 1.1, 1.05))
            for k in range(5): rivet(d, T((-w * .42 + k * w * .16, yy + s * .006, zz), (-90 * s, 0, 0)), .011, 'iron')
    c = Vector((0, y - .045, 1.62))
    tube(d, [c + Vector((.15 * math.cos(t), -.03, .15 * math.sin(t))) for t in [TAU * k / 28 for k in range(28)]], .019, 'brass', 6, closed=True, tint=GOLD)
    tube(d, [c + Vector((.15 * math.cos(t), .03, .15 * math.sin(t))) for t in [TAU * k / 28 for k in range(28)]], .019, 'brass', 6, closed=True, tint=GOLD)
    for s in (-1, 1): lathe(d, [(.145, 0), (0, .004)], Matrix.Translation(c + Vector((0, s * .030, 0))) @ Matrix.Rotation(-s * PI / 2, 4, 'X'), 'glass', 24, tint=(1.0, .72, .36), par=(0, .8, .8, 0))
    for r in (0, 90):
        for s in (-1, 1): box(d, (.29, .012, .015), Matrix.Translation(c + Vector((0, s * .036, 0))) @ Matrix.Rotation(math.radians(r), 4, 'Y'), 'brass', .003, axis=0, tint=GOLD)
    for s in (-1, 1):
        yy = y - .045 + s * .034; rivet(d, T((w / 2 - .09, yy, .98), (-90 * s, 0, 0)), .032)
        tube(d, [Vector((w / 2 - .09 + .046 * math.cos(t), yy + s * .018, .94 + .046 * math.sin(t))) for t in [TAU * k / 16 for k in range(16)]], .009, 'brass', 6, closed=True, tint=GOLD)

def porch():
    """What lies outside the door: a strip of deck, bulwarks and the foot of the mast. Drawn only while the door is open."""
    g = group('porch', (0, -3, 0))
    planks(g, -2.4, 2.4, -5.6, DOOR_Y - .07, -.02, .2, lengths=(1.4, 2.4))
    for s in (-1, 1):
        box(g, (.12, 4.6, .92), T((s * 2.36, -3.3, .44)), 'navy', .01, axis=1, tint=(1, 1, 1), cuts=3); box(g, (.26, 4.6, .07), T((s * 2.36, -3.3, .93)), 'mahog', .014, axis=1, tint=WARM, cuts=3)
        moulding(g, [Vector((s * 2.30, -5.6, .80)), Vector((s * 2.30, -1.1, .80))], 0, .032, side=-s)
    box(g, (4.8, .12, .92), T((0, -5.62, .44)), 'navy', .01, axis=0, tint=(1, 1, 1), cuts=3); box(g, (4.9, .24, .07), T((0, -5.62, .93)), 'mahog', .014, axis=0, tint=WARM, cuts=3)
    lathe(g, [(.27, 0), (.27, .10), (.22, .16), (.20, .22), (.19, 3.6)], T((0, -4.75, -.02)), 'beam0', 18, tint=(1.08, 1, .9), smooth=40)
    for z in (.9, 1.02): lathe(g, [(.20, z), (.215, z + .01), (.215, z + .05), (.20, z + .06)], T((0, -4.75, 0)), 'iron', 18, tint=(1.1, 1.05, 1))

# ------------------------------------------------------------------ furniture
def drawer_front(g, m, w, h, pull=True):
    box(g, (w, .018, h), m, 'mahog', .005, axis=0, tint=mul(vary(.04), (1.08, 1.02, .96)))
    tube(g, [m @ Vector((a * (w / 2 - .018), -.010, b * (h / 2 - .018))) for a, b in ((-1, -1), (1, -1), (1, 1), (-1, 1))], .0045, 'mould', 4, closed=True, tint=GOLD, par=MAT['gold'])
    if pull:
        tube(g, [m @ Vector((.034 * math.cos(t), -.026, .012 + .026 * math.sin(t))) for t in [PI + PI * k / 8 for k in range(9)]], .0055, 'brass', 5, tint=GOLD)
        for s in (-1, 1): rivet(g, m @ T((s * .034, -.010, .012), (90, 0, 0)), .012)

def desk(g):
    m, W, D, H = DESK, DW, DD, DH; at = lambda x, y, z, r=(0, 0, 0): m @ T((x, y, z), r)
    # the top: a mahogany frame round inlaid navy leather
    fr = .11
    for s in (-1, 1): box(g, (W, fr, .045), at(0, s * (D / 2 - fr / 2), H - .0225), 'mahog', .010, axis=0, tint=mul(vary(.03), WARM), chart=CH_DESK, cuts=6)
    for s in (-1, 1): box(g, (fr, D - 2 * fr - .001, .045), at(s * (W / 2 - fr / 2), 0, H - .0225), 'mahog', .008, axis=1, tint=mul(vary(.03), WARM), chart=CH_DESK, cuts=3)
    grid(g, lambda u, v: m @ Vector(((u - .5) * (W - 2 * fr), (v - .5) * (D - 2 * fr), H - .003)), 6, 4, lambda u, v: (u * .9, S['leather'].v(.3 + .4 * v)), tint=(.30, .62, .92), par=(0, .22, 0, 0), chart=CH_DESK)
    tube(g, [m @ Vector((a * (W / 2 - fr - .008), b * (D / 2 - fr - .008), H - .002)) for a, b in ((-1, -1), (1, -1), (1, 1), (-1, 1))], .0045, 'mould', 5, closed=True, tint=GOLD, par=MAT['gold'])
    moulding(g, [m @ Vector((-W / 2, -D / 2 + .004, H - .050)), m @ Vector((W / 2, -D / 2 + .004, H - .050))], 0, .024, side=1)
    for sx in (-1, 1):
        for sy in (-1, 1): box(g, (.075, .075, .054), at(sx * (W / 2 - .034), sy * (D / 2 - .034), H - .024), 'brass', .010, axis=2, tint=GOLD)
    # pedestals of drawers
    for s in (-1, 1):
        x = s * (W / 2 - .29); box(g, (.50, D - .10, H - .14), at(x, 0, .07 + (H - .14) / 2), 'mahog', .008, axis=2, tint=(.92, .88, .86), cuts=3)
        box(g, (.54, D - .06, .08), at(x, 0, .04), 'mahog', .012, axis=0, tint=(.82, .78, .76))
        for k in range(3): drawer_front(g, at(x, -(D - .10) / 2 - .006, .19 + k * .195), .42, .172)
        for sx in (-1, 1):
            lathe(g, baluster_profile(H - .14, .026, 0), at(x + sx * .232, -(D - .10) / 2 - .012, .075), 'cream', 10, tint=(.96, .84, .58), par=(.45, .6, 0, 0), smooth=40)
        for sy in (-1, 1):
            c = at(x + s * .252, 0, .42); box(g, (.012, D - .24, .42), c, 'navy', .004, axis=1, tint=(1, 1, 1))
    # the middle: a rail with the drawer that opens, over a modesty panel with the ship's mark
    box(g, (.80, .02, .145), at(0, D / 2 - .10, H - .12), 'mahog', .004, axis=0, tint=(.9, .86, .84)); box(g, (.80, .025, .60), at(0, D / 2 - .12, .36), 'mahog', .006, axis=0, tint=(.80, .76, .74), cuts=3)
    for s in (-1, 1): box(g, (.03, D - .16, .13), at(s * .395, -.02, H - .125), 'mahog', .004, axis=1, tint=(.86, .82, .8))
    dr = group('drawer', m @ Vector((0, -(D - .10) / 2, H - .12))); W1, D1, y0 = .72, .50, -(D - .10) / 2
    drawer_front(dr, at(0, y0 - .006, H - .118), .755, .125, pull=False)
    for s in (-1, 1):
        q = at(s * .21, y0 - .006, H - .118); tube(dr, [q @ Vector((.034 * math.cos(t), -.026, .012 + .026 * math.sin(t))) for t in [PI + PI * k / 8 for k in range(9)]], .0055, 'brass', 5, tint=GOLD)
        for e in (-1, 1): rivet(dr, q @ T((e * .034, -.010, .012), (90, 0, 0)), .012)
    q = at(0, y0 - .020, H - .118); lathe(dr, [(.022, 0), (.023, .004), (.010, .007), (0, .007)], q @ T((0, 0, 0), (90, 0, 0)), 'brass', 14, tint=GOLD); box(dr, (.006, .004, .016), q @ T((0, -.008, -.002)), 'dark', .001, tint=(.4, .3, .3))
    box(dr, (W1, D1, .010), at(0, y0 + D1 / 2, H - .172), 'canvas', .002, axis=0, tint=DEEP, par=(0, .05, 0, 0))
    for s in (-1, 1): box(dr, (.012, D1, .10), at(s * W1 / 2, y0 + D1 / 2, H - .125), 'mahog', .003, axis=1, tint=(1, .95, .9))
    box(dr, (W1, .012, .10), at(0, y0 + D1, H - .125), 'mahog', .003, axis=0, tint=(1, .95, .9))
    zb = H - .166
    f = ship.pic_uv('letter'); lm = at(-.20, y0 + .17, zb + .002, (0, 0, 9)); emit(dr, [Vector((a * .10, b * .10, 0)) for a, b in ((-1, -1), (1, -1), (1, 1), (-1, 1))], [(0, 1, 2, 3)], [[f(0, 0), f(1, 0), f(1, 1), f(0, 1)]], [[Vector((0, 0, 1))] * 4], (1, 1, 1, PIC), (0, .05, 0, 0), lm)
    km = at(.05, y0 + .15, zb + .008, (0, 0, -38))          # three brass keys on a ring: Nila's radio keys live in this drawer
    tube(dr, [Vector((.030 * math.cos(t), .030 * math.sin(t), .002)) for t in [TAU * k / 18 for k in range(18)]], .0028, 'brass', 5, closed=True, matrix=km, tint=GOLD)
    for a in (-34, -6, 24):
        r = km @ T((0, 0, .003), (0, 0, a)) @ T((0, -.030, 0)); tube(dr, [Vector((.013 * math.cos(t), -.013 + .013 * math.sin(t), 0)) for t in [TAU * k / 14 for k in range(14)]], .003, 'brass', 5, closed=True, matrix=r, tint=GOLD)
        tube(dr, [Vector((0, -.026, 0)), Vector((0, -.088, 0))], .0034, 'brass', 6, matrix=r, tint=GOLD, caps=True)
        for yy in (-.074, -.084): box(dr, (.013, .004, .005), r @ T((.007, yy, 0)), 'brass', .001, tint=GOLD)
    for k, c in enumerate(((.75, .12, .10), (.16, .34, .56), (.80, .55, .16))): lathe(dr, [(0, 0), (.012, 0), (.013, .10), (.012, .102), (0, .102)], at(.20 + .030 * k, y0 + .10 + .012 * k, zb + .014, (-90, 0, -6 + 5 * k)), 'paper', 10, tint=mul(c, (1.25,) * 3), par=(0, .3, 0, 0))

BOOK = DESK @ T((.375, -.155, DH), (0, 0, -4)); BW, BD = .272, .372; SPINE = 0.0
def journal(g):
    """The captain's journal lies shut; its cover and two leaves turn over to the left."""
    f = ship.pic_uv('book'); b = BOOK
    box(g, (BW + .014, BD + .018, .008), b @ T((BW / 2 + .003, 0, .004)), 'leather', .003, axis=1, tint=(1, .9, .82))
    st = S['paper']; zp = .036
    page = lambda u, v: Vector((u * BW, (v - .5) * BD, zp - .014 * math.exp(-u / .07) + .003 * math.sin(PI * u)))
    grid(group('journal', b.translation), page, 16, 8, lambda u, v: f(.5 + .5 * u, v), tint=(1, 1, 1, PIC), par=(0, .05, 0, 0), matrix=b, smooth=80)
    for s in (-1, 1): grid(g, lambda u, v: Vector((BW * (u if s < 0 else 1 - u), s * BD / 2, .008 + (page(u if s < 0 else 1 - u, 0).z - .008) * v)), 10, 1, lambda u, v: (u * .4, st.v(v)), tint=(1, .97, .9), matrix=b)
    grid(g, lambda u, v: Vector((BW, (u - .5) * BD, .008 + (page(1, 0).z - .008) * v)), 2, 1, lambda u, v: (u * .5, st.v(v)), tint=(1, .97, .9), matrix=b)
    lathe(g, [(0, -BD / 2 - .009), (.015, -BD / 2 - .009), (.017, -BD / 2), (.017, BD / 2), (.015, BD / 2 + .009), (0, BD / 2 + .009)], b @ T((.002, 0, .020), (-90, 0, 0)), 'leather', 12, tint=(1, .9, .82))
    pv = b @ Vector((0, 0, .022))
    # leaves: front shows a right page, back a left page. par.w tells the shader how far a corner lags behind
    for k in range(2):
        L = group(f'leaf{k}', pv); z = zp + .0025 + .0016 * (1 - k); nu = 12
        for back in (False, True):
            verts = [Vector((BW * i / nu, (j / 4 - .5) * BD, z - .012 * math.exp(-(i / nu) / .07) + (-.0004 if back else .0004))) for j in range(5) for i in range(nu + 1)]; faces, uvs, pars = [], [], []
            for j in range(4):
                for i in range(nu):
                    a = j * (nu + 1) + i; q = [(a, i, j), (a + 1, i + 1, j), (a + nu + 2, i + 1, j + 1), (a + nu + 1, i, j + 1)]
                    if back: q = q[::-1]
                    faces.append(tuple(p for p, _, _ in q)); uvs.append([f(.5 - .5 * i2 / nu, j2 / 4) if back else f(.5 + .5 * i2 / nu, j2 / 4) for _, i2, j2 in q]); pars.append((0, .05, 0, 0))
            emit(L, verts, faces, uvs, weighted_normals(verts, faces, 80), (1, 1, 1, PIC), pars, b)
    c = group('cover', pv); cw, cd = BW + .016, BD + .020; z = zp + .006
    box(c, (cw, cd, .007), b @ T((cw / 2, 0, z + .0035)), 'leather', .003, axis=1, tint=(1, .9, .82))
    e = ship.pic_uv('cover'); emit(c, [Vector((x, y, z + .0078)) for x, y in ((.004, -cd / 2 + .003), (cw - .003, -cd / 2 + .003), (cw - .003, cd / 2 - .003), (.004, cd / 2 - .003))], [(0, 1, 2, 3)], [[e(0, 0), e(1, 0), e(1, 1), e(0, 1)]], [[Vector((0, 0, 1))] * 4], (1.1, 1.05, 1, PIC), (0, .34, 0, 0), b)
    emit(c, [Vector((x, y, z - .0006)) for x, y in ((.006, cd / 2 - .012), (cw - .012, cd / 2 - .012), (cw - .012, -cd / 2 + .012), (.006, -cd / 2 + .012))], [(0, 1, 2, 3)], [[(.1, st.v(.2)), (.3, st.v(.2)), (.3, st.v(.8)), (.1, st.v(.8))]], [[Vector((0, 0, -1))] * 4], (.95, .82, .62), (0, .05, 0, 0), b)
    for sx in (1,):
        for sy in (-1, 1): box(c, (.042, .042, .011), b @ T((cw - .020, sy * (cd / 2 - .020), z + .0035)), 'brass', .003, axis=0, tint=GOLD)
    grid(g, lambda u, v: Vector((BW * .62 + (v - .5) * .014, -BD / 2 - .055 * u, .020 - .018 * u)), 4, 1, lambda u, v: (u * .2, S['leather'].v(v)), tint=(1.9, .45, .38), par=(0, .2, 0, 0), matrix=b, two_sided=True)

MAP = DESK @ T((-.48, -.085, DH), (0, 0, 5))
def desk_things(g):
    m = DESK; H = DH; at = lambda x, y, z=0.0, r=(0, 0, 0): m @ T((x, y, H + z), r)
    f = ship.pic_uv('chart'); cw, cd = .66, .495
    def sheet(u, v):
        ex = max(0, abs(u - .5) * 2 - .80) / .2; ey = max(0, abs(v - .5) * 2 - .86) / .14
        return ((u - .5) * cw * (1 - .012 * ex * ex), (v - .5) * cd, .0045 + .034 * ex ** 2.2 + .006 * ey ** 2 + .0016 * math.sin(9 * u + 5 * v))
    grid(group('chart', MAP.translation), sheet, 26, 14, f, tint=(1, 1, 1, PIC), par=(0, .06, 0, 0), matrix=MAP, smooth=80)
    for a in (-13, 13):         # dividers
        q = MAP @ T((.10, -.03, .015), (0, 0, 32)) @ Matrix.Rotation(math.radians(a), 4, 'Z'); lathe(g, [(.0, 0), (.0022, .004), (.0065, .09), (.0075, .15), (0, .152)], q @ T((0, 0, 0), (-90, 0, 0)) @ T((0, 0, -.15)), 'brass', 6, tint=GOLD)
    ball(g, .013, MAP @ T((.10, -.03, .015)), 'brass', 10, 6, tint=GOLD)
    for x, y in ((-.275, .19), (.28, -.19)): lathe(g, [(.034, 0), (.036, .006), (.030, .012), (.022, .015), (.012, .024), (.012, .034), (.019, .042), (.014, .053), (0, .056)], MAP @ T((x, y, .010)), 'brass', 16, tint=GOLD, smooth=45)
    # inkwell and quill
    q = at(.30, .23); box(g, (.17, .10, .018), q @ T((0, 0, .009)), 'mahog', .005, axis=0, tint=WARM)
    for x, c in ((-.045, (.16, .26, .42)), (.045, (.42, .10, .08))): lathe(g, [(.026, 0), (.030, .006), (.030, .026), (.022, .036), (.014, .038), (.014, .048), (.018, .052), (.012, .054), (0, .05)], q @ T((x, 0, .018)), 'glass', 14, tint=c, par=(.1, 1, 0, 0), smooth=45)
    quill(g, q @ T((-.045, 0, .05), (20, 22, 0)))
    # three books with a compass on top
    z = 0
    for w, d, h, a, c in ((.25, .18, .042, 8, (.55, .95, 1.5)), (.22, .165, .034, -7, (1.35, .42, .36)), (.20, .15, .030, 14, (.62, .92, .50))): book_block(g, at(-.70, .235, z, (0, 0, a)), w, d, h, c); z += h
    cm = at(-.70, .235, z); lathe(g, [(0, 0), (.052, 0), (.058, .006), (.058, .020), (.052, .026), (.047, .022), (0, .020)], cm, 'brass', 24, tint=GOLD, smooth=42); disc(g, cm @ T((0, 0, .0215), (0, 0, 24)), .046, 'card', 24)
    # candle, coins, magnifying glass, letter
    c = at(.70, .24); lathe(g, [(0, 0), (.052, 0), (.055, .006), (.045, .012), (.016, .018), (.012, .05), (.020, .058), (.014, .066), (.012, .10), (.028, .112), (.030, .120), (.014, .122), (0, .122)], c, 'brass', 18, tint=GOLD, smooth=45)
    lathe(g, [(.012, .12), (.0125, .22), (.010, .226), (0, .222)], c, 'paper', 10, tint=(1.1, 1.02, .85), par=(0, .2, .35, 0)); flame(group('flames'), c @ T((0, 0, .245)), 1.1)
    for k, (x, y, z) in enumerate(((.62, .02, 0), (.625, .018, .0056), (.618, .024, .0112), (.655, .055, 0), (.685, .015, 0), (.68, .018, .0056))): lathe(g, [(.0215, 0), (.0225, .0015), (.0225, .0038), (.0205, .0050), (0, .0050)], at(x, y, z), 'brass', 14, tint=(1.1, 1.0, .72))
    gm = at(-.02, -.30, .010, (0, 0, -62)); tube(g, [Vector((.045 * math.cos(t), .045 * math.sin(t), 0)) for t in [TAU * k / 24 for k in range(24)]], .0055, 'brass', 6, closed=True, matrix=gm, tint=GOLD); tube(g, [Vector((.050, 0, 0)), Vector((.066, 0, 0)), Vector((.14, 0, 0))], .0085, 'mahog', 8, matrix=gm, tint=WARM, caps=True)
    lathe(group('glass'), [(.043, 0), (0, .004)], gm, 'glass', 18, tint=(.75, .92, 1), par=(0, 1, 0, 0))
    f = ship.pic_uv('letter'); emit(g, [Vector((a * .085, b * .085, .003)) for a, b in ((-1, -1), (1, -1), (1, 1), (-1, 1))], [(0, 1, 2, 3)], [[f(0, 0), f(1, 0), f(1, 1), f(0, 1)]], [[Vector((0, 0, 1))] * 4], (1, 1, 1, PIC), (0, .05, 0, 0), at(-.03, .10, 0, (0, 0, 14)))

def book_block(g, m, w, d, h, c):
    """A book lying down; its spine faces -y."""
    for z in (.003, h - .003): box(g, (w, d, .006), m @ T((0, 0, z)), 'leather', .002, axis=0, tint=c)
    box(g, (w - .012, d - .010, h - .012), m @ T((0, .003, h / 2)), 'paper', 0, axis=0, tint=(1, .96, .86)); box(g, (w, .006, h), m @ T((0, -d / 2 + .002, h / 2)), 'leather', .002, axis=0, tint=c)
    for x in (-.32, .32): box(g, (.010, .008, h + .001), m @ T((x * w, -d / 2 + .0015, h / 2)), 'brass', 0, axis=2, tint=GOLD)

NILA = DESK @ Vector((.02, .235, DH + .385))
def nila_lantern():
    """Nila's signal lantern, the light on the captain's desk."""
    g = group('nila', NILA); g2 = group('nilaglass', NILA); m = Matrix.Translation(NILA)
    base = -.385; lathe(g, [(0, base), (.095, base), (.098, base + .010), (.080, base + .020), (.040, base + .030), (.032, base + .040), (0, base + .040)], m, 'brass', 22, tint=GOLD, smooth=45)
    LIGHTS.append((lantern(g, m @ T((0, 0, .028)), .80, pane=g2), .9))
    for s in (-1, 1):       # little gilded wings, after the ship's figurehead
        for k in range(4):
            pts = [Vector((s * (.088 + .030 * t * (1 + .4 * k)), .012, -.235 + .028 * k + .085 * t * (.6 + .3 * k) ** .7)) for t in [j / 5 for j in range(6)]]
            tube(g, pts, lambda t: .0075 * (1 - .75 * t), 'brass', 5, matrix=m, tint=GOLD)

def chair(g):
    """The captain's chair: buttoned red velvet in a gilt frame, turned a little from the desk."""
    m = T((-.02, 4.42, 0), (0, 0, 9)); at = lambda x, y, z, r=(0, 0, 0): m @ T((x, y, z), r)
    leg = [(.020, 0), (.030, .02), (.022, .05), (.034, .12), (.040, .20), (.028, .30), (.034, .36), (.034, .40)]
    for sx in (-1, 1):
        for sy in (-1, 1): lathe(g, leg, at(sx * .27, sy * .24, 0), 'mahog', 12, tint=WARM, smooth=45)
    box(g, (.64, .58, .07), at(0, 0, .43), 'mahog', .014, axis=0, tint=WARM)
    pad = lambda u, v: ((u - .5) * .58, (v - .5) * .52, .465 + .085 * (1 - abs(2 * u - 1) ** 5) ** .5 * (1 - abs(2 * v - 1) ** 5) ** .5)
    grid(g, pad, 14, 12, lambda u, v: (u * .2, S['canvas'].v(v)), tint=VELVET, par=(0, .14, 0, 0), matrix=m, smooth=80)
    # back: local +y is behind the sitter; the camera sees the front of it over the desk
    def back(u, v):
        x = (u - .5) * .56 * (1 + .06 * math.sin(PI * v)); z = .56 + .62 * v + .05 * math.cos((u - .5) * PI) * (v > .95); dip = 0
        for i in range(4):
            for j in range(4):
                a, b = (i + .5 + .5 * (j % 2)) / 4.5, (j + .6) / 4.2; dip += math.exp(-(((u - a) * 1.0) ** 2 + ((v - b) * 1.1) ** 2) / .0022)
        return (x, .245 + .07 * v - .055 * (1 - abs(2 * u - 1) ** 6) ** .5 * (1 - abs(2 * v - 1) ** 6) ** .5 + .024 * min(dip, 1), z)
    grid(g, lambda u, v: back(u, v), 30, 30, lambda u, v: (u * .2, S['canvas'].v(v)), tint=VELVET, par=(0, .14, 0, 0), matrix=m, smooth=80)
    for i in range(4):
        for j in range(4):
            a, b = (i + .5 + .5 * (j % 2)) / 4.5, (j + .6) / 4.2
            if a < .97: p = Vector(back(a, b)); rivet(g, m @ T((p.x, p.y - .002, p.z), (90, 0, 0)), .011)
    grid(g, lambda u, v: ((.5 - u) * .60, .285 + .07 * v, .54 + .66 * v), 6, 6, lambda u, v: (u * .2, S['mahog'].v(v)), tint=(.95, .9, .86), par=(0, .4, 0, 0), matrix=m)
    fr = catmull([(-.31, .255, .46), (-.315, .275, .80), (-.31, .315, 1.12), (-.20, .335, 1.24), (0, .345, 1.30), (.20, .335, 1.24), (.31, .315, 1.12), (.315, .275, .80), (.31, .255, .46)], 5)
    tube(g, fr, .026, 'mahog', 9, matrix=m, tint=WARM, caps=True); tube(g, [Vector((p.x * .93, p.y - .024, p.z - .018)) for p in fr], .0075, 'mould', 5, matrix=m, tint=GOLD, par=MAT['gold'])
    prism(g, star(8, .060, .028), .020, at(0, .32, 1.335), 'brass', .005, tint=GOLD)
    for s in (-1, 1):
        tube(g, catmull([(s * .31, .27, .74), (s * .33, .08, .76), (s * .33, -.16, .735), (s * .33, -.25, .70)], 5), .026, 'mahog', 8, matrix=m, tint=WARM, caps=True); ball(g, .038, at(s * .33, -.25, .70), 'mahog', 10, 6, tint=WARM)
        lathe(g, [(.022, 0), (.030, .05), (.018, .10), (.026, .18), (.020, .25)], at(s * .315, -.19, .46), 'mahog', 10, tint=WARM)
        box(g, (.05, .26, .035), at(s * .33, -.02, .785), 'canvas', .012, axis=1, tint=VELVET, par=(0, .14, 0, 0))

BOOK_TINTS = [(.50, .95, 1.55), (1.45, .42, .36), (.55, .98, .55), (1.35, .95, .42), (.80, .70, .66), (1.1, .62, .44), (.42, .66, 1.05), (.95, .30, .42), (.42, .74, .74)]
TOME = [None]
def upright(g, m, w, h, d, c, bands=2):
    """A book standing on a shelf, spine toward -y."""
    box(g, (w, d, h), m @ T((0, d / 2, h / 2)), 'leather', min(.0035, w * .2), axis=2, tint=c, open_bottom=True)
    for k in range(bands): box(g, (w + .0014, .004, .006), m @ T((0, .0005, h * (.20 + .60 * k / max(bands - 1, 1)))), 'brass', 0, axis=0, tint=GOLD)
    if w > .03: box(g, (w * .7, .004, h * .18), m @ T((0, .0005, h * .58)), 'mahog', 0, axis=2, tint=(1.4, .5, .4) if c[0] < 1 else (.35, .8, 1.3))

def bookshelf(g):
    """Built into the port corner, facing the desk."""
    m = CORNER_L @ T((.61, 0, 0)); W, D, H = 1.02, .25, 2.40; at = lambda x, y, z, r=(0, 0, 0): m @ T((x, y - D, z), r)      # local y: 0 front .. D wall
    for s in (-1, 1): box(g, (.045, D, H), at(s * (W / 2 - .022), D / 2, H / 2), 'mahog', .006, axis=2, tint=WARM, cuts=6)
    box(g, (W, .012, H - .05), at(0, D - .008, H / 2), 'mahog', 0, axis=2, tint=(.62, .58, .56), cuts=5)
    box(g, (W, D + .03, .06), at(0, D / 2 - .015, .03), 'mahog', .01, axis=0, tint=(.86, .82, .8)); box(g, (W + .06, D + .05, .05), at(0, D / 2 - .025, H + .02), 'mahog', .012, axis=0, tint=WARM)
    moulding(g, [m @ Vector((x * (W / 2 + .03), -D - .05, H - .005)) for x in (-1, 1)], 0, .034, side=1); prism(g, star(8, .085, .040), .022, at(0, -.065, H + .02), 'brass', .005, tint=GOLD)
    for s in (-1, 1):       # cupboard doors
        x = s * (W / 4 - .012); box(g, (W / 2 - .05, .020, .47), at(x, .002, .31), 'mahog', .006, axis=2, tint=mul(vary(.03), WARM)); box(g, (W / 2 - .17, .010, .33), at(x, -.010, .31), 'navy', .003, axis=2, tint=(1, 1, 1))
        tube(g, [at(x, 0, .31) @ Vector((a * (W / 4 - .092), -.016, b * .158)) for a, b in ((-1, -1), (1, -1), (1, 1), (-1, 1))], .006, 'mould', 5, closed=True, tint=GOLD, par=MAT['gold']); rivet(g, at(x - s * (W / 4 - .045), -.010, .31, (90, 0, 0)), .016)
    levels = [.565, .985, 1.375, 1.755, 2.10]
    for i, z in enumerate(levels):
        box(g, (W - .09, D - .02, .028), at(0, D / 2, z - .014), 'mahog', .005, axis=0, tint=WARM, cuts=3)
        tube(g, [at(0, 0, 0) @ Vector((-W / 2 + .05, .012, z + .045)), at(0, 0, 0) @ Vector((W / 2 - .05, .012, z + .045))], .0045, 'brass', 5, tint=GOLD)
    for i, z in enumerate(levels):
        room = (levels[i + 1] if i < 4 else H - .02) - z - .035; x, end = -W / 2 + .055, W / 2 - .055
        gap = {0: (.10, .30), 1: (-.40, -.18), 2: (.18, .40), 3: (-.10, .16), 4: (.05, .36)}[i]
        while x < end - .02:
            if gap[0] < x < gap[1]: x = gap[1]; continue
            w = rnd(.022, .050); h = min(room * rnd(.72, .98), .33); d = rnd(.15, .185)
            if x + w > end: break
            c = mul(pick(*BOOK_TINTS), (rnd(.85, 1.12),) * 3)
            if i == 2 and TOME[0] is None and x > -.16:            # the book that slides out when the shelf is chosen
                w, h, d = .056, .30, .18; q = at(x + w / 2, .035, z); TOME[0] = q; upright(group('tome', q.translation), q, w, h, d, (1.45, .42, .36), 3)
            else:
                lean = -9 if gap[1] <= x < gap[1] + .03 and h < room * .9 else 0
                upright(g, at(x + w / 2 + (.018 if lean else 0), rnd(.030, .050), z, (0, lean, 0)), w, h, d, c, 2 if RNG.random() < .7 else 3)
                if lean: x += .030
            x += w + rnd(.0004, .002)
    z = levels[0]; q = at(.20, .11, z)             # hourglass
    for zz in (0, .20): lathe(g, [(0, zz), (.050, zz), (.053, zz + .006), (.050, zz + .014), (0, zz + .014)], q, 'mahog', 16, tint=WARM)
    for k in range(3): a = TAU * k / 3; tube(g, [Vector((.043 * math.cos(a), .043 * math.sin(a), .012)), Vector((.043 * math.cos(a), .043 * math.sin(a), .202))], .004, 'brass', 5, matrix=q, tint=GOLD)
    lathe(g, [(0, .016), (.034, .018), (.030, .045), (0, .070)], q, 'canvas', 14, tint=(1.05, .72, .34)); lathe(group('glass'), [(.034, .014), (.038, .05), (.022, .092), (.005, .107), (.022, .122), (.038, .162), (.034, .200)], q, 'glass', 14, tint=(.8, .93, 1), par=(0, 1, 0, 0), smooth=80)
    q = at(-.30, .10, levels[1]); lathe(g, [(0, 0), (.045, 0), (.048, .010), (.014, .022), (.010, .05), (0, .05)], q, 'brass', 16, tint=GOLD); ball(g, .070, q @ T((0, 0, .115), (22, 0, 30)), 'navy', 18, 10, tint=(.95, 1.15, 1.25), par=(0, .7, 0, 0))
    tube(g, [Vector((.080 * math.cos(t), 0, .115 + .080 * math.sin(t))) for t in [TAU * k / 24 for k in range(24)]], .004, 'brass', 5, closed=True, matrix=q, tint=GOLD)
    q = at(.29, .11, levels[2]); shell_spiral(g, q)
    model_ship(g, at(.03, .11, levels[3], (0, 0, 8)), .115); q = at(.205, .11, levels[4])
    for k, (x, r) in enumerate(((-.07, .022), (-.02, .019), (.035, .024), (.01, .018))): lathe(g, [(0, -.10), (r, -.10), (r, .10), (0, .10)], q @ T((x, 0, r if k < 3 else .056), (0, 0, 0)) @ T((0, 0, 0), (90, 0, 4 * k)), 'paper', 12, tint=(1.02, .95, .82))

def shell_spiral(g, m):
    pts = [Vector((.060 * math.exp(-.22 * t) * math.cos(t * 2.1), .060 * math.exp(-.22 * t) * math.sin(t * 2.1), .045 + .018 * t)) for t in [k * .16 for k in range(34)]]
    tube(g, pts, lambda t: .040 * (1 - .93 * t), 'cream', 9, matrix=m @ T((0, 0, 0), (0, 14, 0)), tint=(1.08, .88, .78), par=(0, .6, 0, 0), caps=True)

def model_ship(g, m, s):
    hull = lambda u, v: ((u - .5) * 2.0 * s, (1 if v > .5 else -1) * .26 * s * math.sin(PI * min(max(u, .02), .98)) ** .6 * abs(2 * v - 1) ** .5, s * (.12 + .40 * abs(2 * v - 1) + .22 * abs(2 * u - 1) ** 3))
    grid(g, hull, 14, 8, lambda u, v: (u * .1, S['mahog'].v(v)), tint=WARM, matrix=m, smooth=70, two_sided=True)
    box(g, (1.5 * s, .34 * s, .03 * s), m @ T((0, 0, .47 * s)), 'plank0', 0, axis=0, tint=(1, 1, 1))
    for mx, top in ((-.5, 1.7), (.02, 2.05), (.5, 1.75)):
        tube(g, [Vector((mx * s, 0, .4 * s)), Vector((mx * s, 0, top * s))], .016 * s * 1.6, 'beam0', 5, matrix=m, tint=WARM)
        z = .66
        for hh, w in ((.50, .46), (.42, .38), (.26, .28)):
            if z + hh > top: break
            grid(g, lambda u, v, z=z, hh=hh, w=w: ((mx + .16 * math.sin(PI * v)) * s, (u - .5) * 2 * w * s, (z + hh * v) * s), 5, 4, lambda u, v: (u * .05, S['canvas'].v(v)), tint=(1, .98, .94), matrix=m, two_sided=True); z += hh + .03
    box(g, (1.5 * s, .14 * s, .05 * s), m @ T((0, 0, .025 * s)), 'mahog', .002, axis=0, tint=(.9, .86, .84))
    for x in (-.4, .4): box(g, (.06 * s, .12 * s, .16 * s), m @ T((x * s, 0, .10 * s)), 'mahog', 0, tint=(.9, .86, .84))

GLOBE = Vector((1.12, 4.05, .90)); TILT = 23.4; GR = .27
def globe(g):
    c = GLOBE; t = Matrix.Translation(c) @ Matrix.Rotation(math.radians(TILT), 4, 'Y'); f = ship.pic_uv('globe')
    w = group('globe', c); nu, nv = 36, 18; verts = [t @ Vector((GR * math.cos(PI * (j / nv - .5)) * math.cos(TAU * i / nu), GR * math.cos(PI * (j / nv - .5)) * math.sin(TAU * i / nu), GR * math.sin(PI * (j / nv - .5)))) for j in range(nv + 1) for i in range(nu + 1)]
    faces, uvs, ns = [], [], []
    for j in range(nv):
        for i in range(nu):
            a = j * (nu + 1) + i; q = [(a, i, j), (a + 1, i + 1, j), (a + nu + 2, i + 1, j + 1), (a + nu + 1, i, j + 1)]
            if j == 0: q = [q[0], q[2], q[3]]
            elif j == nv - 1: q = q[:3]
            faces.append(tuple(k for k, _, _ in q)); uvs.append([f(i2 / nu, j2 / nv) for _, i2, j2 in q]); ns.append([(verts[k] - c).normalized() for k, _, _ in q])
    emit(w, verts, faces, uvs, ns, (1.04, 1.0, .95, PIC), (0, .62, 0, 0))
    mer = [Vector(((GR + .022) * math.cos(a), 0, (GR + .022) * math.sin(a))) for a in [TAU * k / 48 for k in range(48)]]; sweep(g, [(-.012, -.005), (.012, -.005), (.012, .005), (-.012, .005)], [t @ p for p in mer], 'brass', closed=True, tint=GOLD, up=Vector((0, 1, 0)))
    for s in (-1, 1): lathe(g, [(.012, 0), (.014, .006), (.010, .03), (.016, .038), (0, .052)], t @ T((0, 0, s * (GR + .006)), (0 if s > 0 else 180, 0, 0)), 'brass', 10, tint=GOLD)
    lathe(g, [(GR + .035, -.020), (GR + .095, -.020), (GR + .105, -.010), (GR + .105, .010), (GR + .095, .018), (GR + .035, .018), (GR + .030, 0), (GR + .035, -.020)], Matrix.Translation(c), 'mahog', 44, tint=WARM, smooth=35, along=False)
    lathe(g, [(GR + .045, .0185), (GR + .085, .0185)][::-1], Matrix.Translation(c), 'cream', 44, tint=(1, .96, .86), along=False)
    leg = [(.016, 0), (.026, .02), (.020, .06), (.032, .16), (.036, .26), (.020, .40), (.018, .52), (.030, .58), (.020, .62), (.028, .70), (.026, .885)]
    for k in range(4):
        a = TAU * k / 4 + PI / 4; lathe(g, leg, T((c.x + (GR + .062) * math.cos(a), c.y + (GR + .062) * math.sin(a), 0)), 'mahog', 10, tint=WARM, smooth=45)
        tube(g, [Vector((c.x + (GR + .06) * math.cos(a), c.y + (GR + .06) * math.sin(a), .20)), Vector((c.x, c.y, .25))], .016, 'mahog', 7, tint=WARM)
    lathe(g, [(0, .19), (.05, .20), (.06, .25), (.04, .30), (.016, .34), (.014, c.z - GR - .04), (.03, c.z - GR - .022), (0, c.z - GR - .02)], T((c.x, c.y, 0)), 'mahog', 14, tint=WARM, smooth=45)

CLOCK = CORNER_R @ T((L_CORNER / 2 - .02, -.085, 2.14)) @ Matrix.Scale(.78, 4)
def sword(g, m):
    """A cutlass, hilt at the origin, blade along +z, a little curved."""
    n = 14; edge = [(.0, .0)]; prof = lambda t: (.075 * t * t, .74 * t); half = lambda t: .020 * (1 - .15 * t) * (1 if t < .82 else max(1 - ((t - .82) / .18) ** 1.6, 0))
    for s in (-1, 1): grid(g, lambda u, v: (prof(u)[0] + (v - .5) * 2 * half(u), s * -.0045 * (1 - abs(2 * v - 1)) , prof(u)[1]) if s > 0 else (prof(u)[0] - (v - .5) * 2 * half(u), .0045 * (1 - abs(2 * v - 1)), prof(u)[1]), n, 2, lambda u, v: (u * .2, S['iron'].v(v)), tint=(2.0, 2.0, 2.0), par=(.30, 1, 0, 0), matrix=m, smooth=30)
    lathe(g, [(.012, -.115), (.016, -.10), (.013, -.06), (.016, -.02), (.014, 0)], m, 'leather', 10, tint=(.7, .55, .5)); ball(g, .020, m @ T((0, 0, -.125)), 'brass', 10, 6, tint=GOLD)
    tube(g, catmull([(.012, 0, 0), (.060, 0, -.010), (.066, 0, -.06), (.040, 0, -.11), (.004, 0, -.125)], 4), .0065, 'brass', 6, matrix=m, tint=GOLD); lathe(g, [(0, -.008), (.032, -.006), (.034, 0), (.028, .008), (0, .010)], m, 'brass', 14, tint=GOLD)

def corner_right(g):
    m = CORNER_R; mid = L_CORNER / 2
    for s in (-1, 1): sword(g, m @ T((mid - .02 + .44, -.050, 1.90), (0, -52, 0)) if s > 0 else m @ T((mid - .02 - .44, -.036, 1.90)) @ Matrix.Diagonal((-1, 1, 1, 1)) @ T((0, 0, 0), (0, -52, 0)))
    c = CLOCK; face = c @ T((0, 0, 0), (90, 0, 0)); lathe(g, [(0, -.05), (.185, -.05), (.195, -.03), (.195, .010), (.180, .024), (.165, .020), (.158, .006), (0, .004)], face, 'mahog', 36, tint=WARM, smooth=40)
    tube(g, [Vector((.168 * math.cos(t), .168 * math.sin(t), .022)) for t in [TAU * k / 36 for k in range(36)]], .010, 'brass', 7, closed=True, matrix=face, tint=GOLD); disc(g, face @ T((0, 0, .008)), .158, 'clock', 36)
    for name, L, w, z in (('hour', .085, .011, .013), ('minute', .125, .008, .017)): h = group(name, c.translation); prism(h, [(-w, -.02), (w, -.02), (w * .8, L * .6), (w * 1.8, L * .72), (0, L), (-w * 1.8, L * .72), (-w * .8, L * .6)], .003, c @ T((0, -z, 0)), 'dark', .0006, axis=2, tint=(1.3, 1.5, 2.2), par=(.2, .5, 0, 0))
    lathe(g, [(.010, .018), (.008, .024), (0, .026)], face, 'brass', 10, tint=GOLD); big_picture(g, m @ T((mid, -.020, 1.42)), 'sunset', .72, .54)

def big_picture(g, m, pic, w, h):
    f = ship.pic_uv(pic); emit(g, [Vector(p) for p in ((-w / 2, -.004, -h / 2), (w / 2, -.004, -h / 2), (w / 2, -.004, h / 2), (-w / 2, -.004, h / 2))], [(0, 1, 2, 3)], [[f(0, 0), f(1, 0), f(1, 1), f(0, 1)]], [[Vector((0, -1, 0))] * 4], (1.06, 1.03, 1, PIC), (0, .25, 0, 0), m)
    prof = [(-.004, .006), (-.004, -.012), (.010, -.024), (.024, -.018), (.034, -.030), (.052, -.024), (.058, .006)]
    for (x0, z0), (x1, z1), ax in (((-1, -1), (1, -1), 0), ((1, -1), (1, 1), 1), ((1, 1), (-1, 1), 2), ((-1, 1), (-1, -1), 3)):       # a mitred gilt frame
        P0, P1 = Vector((x0 * w / 2, 0, z0 * h / 2)), Vector((x1 * w / 2, 0, z1 * h / 2)); o = [Vector((0, 0, -1)), Vector((1, 0, 0)), Vector((0, 0, 1)), Vector((-1, 0, 0))][ax]; d = (P1 - P0).normalized(); verts, faces, uvs = [], [], []
        for a, b in prof: verts += [P0 + o * a - d * a + Vector((0, b, 0)), P1 + o * a + d * a + Vector((0, b, 0))]
        L = (P1 - P0).length
        for k in range(len(prof) - 1): faces.append((2 * k + 2, 2 * k + 3, 2 * k + 1, 2 * k)); v0, v1 = S['mould'].v(k / (len(prof) - 1)), S['mould'].v((k + 1) / (len(prof) - 1)); uvs.append([(0, v1), (L / 1.6, v1), (L / 1.6, v0), (0, v0)])
        if newell([verts[i] for i in faces[1]]).y > 0: faces = [tuple(reversed(q)) for q in faces]; uvs = [list(reversed(q)) for q in uvs]
        emit(g, verts, faces, uvs, weighted_normals(verts, faces, 30), GOLD, MAT['gold'], m)

def telescope(g):
    ship.SCOPE = Vector((-.74, 5.02, 1.30)); ship.telescope(g); t = kit.GROUPS['telescope']; turn = Matrix.Rotation(math.radians(-13), 4, 'Z')
    t.v = [ship.SCOPE + turn @ (v - ship.SCOPE) for v in t.v]; t.n = [[turn @ n for n in r] for r in t.n]

def sextant(g, m):
    R = .13; a0, a1 = math.radians(-125), math.radians(-55); p = lambda r, a: Vector((r * math.cos(a), 0, R + r * math.sin(a)))
    sweep(g, [(-.010, -.003), (.010, -.003), (.010, .003), (-.010, .003)], [p(R, a0 + (a1 - a0) * k / 12) for k in range(13)], 'brass', matrix=m, tint=GOLD, up=Vector((0, 1, 0)))
    for a in (a0, a1, math.radians(-78)): tube(g, [p(0, a), p(R, a)], .005, 'brass', 6, matrix=m, tint=GOLD)
    tube(g, [p(R * .55, a0), p(R * .55, a1)], .004, 'brass', 5, matrix=m, tint=GOLD); lathe(g, [(.010, -.05), (.012, -.03), (.010, .03), (.014, .05), (0, .05)], m @ T((-.035, -.012, R * .62), (0, 90, 0)), 'brass', 10, tint=GOLD); box(g, (.026, .006, .032), m @ T((0, -.004, R + .006)), 'glass', .001, tint=(.6, .8, .95), par=(.3, 1, 0, 0))

def sides(g):
    """The long walls: seen when you look around, and on a wide screen."""
    m = LEFT; at = lambda x, y, z, r=(0, 0, 0): m @ T((x, y, z), r)
    # port: a sideboard with instruments, a painting and the weather glass above it
    x, W, D, H = 3.55, 1.50, .42, .84; box(g, (W, D, H - .10), at(x, -D / 2, .08 + (H - .10) / 2), 'mahog', .008, axis=0, tint=(.95, .92, .9), cuts=4); box(g, (W + .06, D + .04, .04), at(x, -D / 2 - .01, H), 'mahog', .012, axis=0, tint=WARM, cuts=4); box(g, (W + .04, D + .02, .08), at(x, -D / 2, .04), 'mahog', .01, axis=0, tint=(.82, .78, .76))
    for i in range(3):
        for k in range(3): drawer_front(g, at(x + (i - 1) * .48, -D - .006, .20 + k * .235), .44, .205)
    sextant(g, at(x - .42, -.22, H + .02, (-14, 0, 12))); q = at(x + .06, -.20, H + .02); lathe(g, [(0, 0), (.055, 0), (.062, .02), (.050, .08), (.020, .12), (.015, .17), (.020, .175), (0, .176)], q, 'glass', 18, tint=(.55, .16, .10), par=(.05, 1, .05, 0), smooth=60)
    ball(g, .018, q @ T((0, 0, .19)), 'brass', 10, 6, tint=GOLD); q = at(x + .46, -.22, H + .02); model_ship(g, q @ T((0, 0, 0), (0, 0, 14)), .16)
    for s in (-.18, -.10): lathe(g, [(.016, 0), (.018, .004), (.006, .010), (.006, .035), (.020, .050), (.022, .085), (.019, .085), (.017, .054), (0, .042)], at(x + .06 + s, -.26, H + .02), 'brass', 12, tint=GOLD)
    big_picture(g, at(x, -.020, 1.72), 'isle', .88, .66); c = at(x - .84, -.03, 1.72, (90, 0, 0)); lathe(g, [(0, -.02), (.13, -.02), (.14, 0), (.13, .022), (.112, .018), (.108, .004), (0, .003)], c, 'brass', 30, tint=GOLD, smooth=42); disc(g, c @ T((0, 0, .006)), .108, 'weather', 30)
    # starboard: charts in pigeonholes, and the lighthouse
    m2 = RIGHT; at2 = lambda x, y, z, r=(0, 0, 0): m2 @ T((x, y, z), r); x, W, D, H = 1.95, 1.30, .34, 1.02
    for s in (-1, 1): box(g, (.035, D, H), at2(x + s * W / 2, -D / 2, H / 2), 'mahog', .006, axis=2, tint=WARM, cuts=3)
    box(g, (W + .08, D + .04, .04), at2(x, -D / 2 - .01, H), 'mahog', .012, axis=0, tint=WARM, cuts=4); box(g, (W, .012, H), at2(x, -.008, H / 2), 'mahog', 0, axis=0, tint=(.55, .5, .48), cuts=3); box(g, (W, D, .06), at2(x, -D / 2, .03), 'mahog', .008, axis=0, tint=(.86, .82, .8))
    for k in range(1, 5): box(g, (.018, D - .02, H - .06), at2(x - W / 2 + W * k / 5, -D / 2, H / 2 + .02), 'mahog', .003, axis=2, tint=vary(.04))
    for k in range(1, 4): box(g, (W, D - .02, .018), at2(x, -D / 2, .06 + (H - .08) * k / 4), 'mahog', .003, axis=0, tint=vary(.04), cuts=4)
    for i in range(5):
        for k in range(4):
            for j in range(int(rnd(1, 4.9))):
                r = rnd(.018, .028); lathe(g, [(r * .3, .02), (r, .02), (r, .30), (0, .30)], at2(x - W / 2 + W * (i + .5) / 5 + (j % 2 - .5) * .07, 0, .095 + (H - .08) * k / 4 + (j // 2) * .052, (90, 0, 0)), 'paper', 9, tint=mul(vary(.08), (1, .94, .8)))
    big_picture(g, at2(x, -.020, 1.72), 'lighthouse', .88, .66); lathe(g, [(0, 0), (.05, 0), (.055, .006), (.015, .016), (.012, .07), (.03, .08), (.014, .09), (.0125, .20), (0, .20)], at2(x - .42, -.18, H + .02), 'brass', 16, tint=GOLD); lathe(g, [(.012, .20), (.012, .29), (0, .288)], at2(x - .42, -.18, H + .02), 'paper', 10, tint=(1.1, 1.02, .85), par=(0, .2, .35, 0)); flame(group('flames'), at2(x - .42, -.18, H + .335), 1.0)
    rope_y = at2(x + .30, -.17, H + .02); ship.rope_coil(g, rope_y, .12, 3, 2, .011)
    # a row of pegs by the door with the captain's coat and a spyglass
    for mm, lx in ((LEFT, 1.05), (RIGHT, L_SIDE - 1.05)):
        box(g, (.70, .026, .10), mm @ T((lx, -.012, 1.72)), 'mahog', .006, axis=0, tint=WARM)
        for k in (-1, 0, 1): lathe(g, [(.012, 0), (.010, .05), (.020, .062), (.018, .074), (0, .078)], mm @ T((lx + k * .24, -.02, 1.72), (78, 0, 0)), 'brass', 10, tint=GOLD)
    cm = LEFT @ T((1.05, -.10, 0))
    def coat(u, v):       # a long navy coat on the middle peg
        a = TAU * u; z = 1.70 - 1.02 * v; w = .055 + .16 * min(v / .10, 1) ** .7 + .07 * v; return (w * math.cos(a) * (1 + .05 * math.sin(a * 7 + 3 * v)), .02 + (.045 + .035 * v) * math.sin(a) * (1 + .18 * math.sin(a * 7 + 3 * v)), z)
    grid(g, lambda u, v: coat(1 - u, v), 42, 16, lambda u, v: (u * .4, S['canvas'].v(v)), tint=(.085, .165, .30), par=(0, .1, 0, 0), matrix=cm, smooth=80)
    for s in (-1, 1):
        tube(g, catmull([(s * .19, 0, 1.56), (s * .25, -.01, 1.36), (s * .255, -.02, 1.12), (s * .24, -.03, .94)], 5), lambda t: .062 - .010 * t, 'canvas', 10, matrix=cm, tint=(.085, .165, .30), par=(0, .1, 0, 0), caps=True); lathe(g, [(.058, 0), (.062, .01), (.062, .07), (.056, .08)], cm @ T((s * .24, -.03, .93)), 'canvas', 12, tint=(.80, .52, .16))
        for k in range(6): rivet(g, cm @ T((s * .045, -.052 - .024 * (k / 6), 1.46 - k * .11), (80, 0, 0)), .012)
        tube(g, [Vector((s * .012 + s * .05 * (1 - t), -.050 - .04 * t, 1.62 - .92 * t)) for t in [k / 8 for k in range(9)]], .006, 'rope', 5, matrix=cm, tint=(1.15, .95, .5))

def scroll_basket(g):
    m = T((1.02, 2.62, 0)); lathe(g, [(0, .02), (.13, .02), (.15, .04), (.165, .40), (.172, .42), (.160, .42), (.150, .40), (.138, .05), (0, .05)], m, 'rope', 22, tint=(.95, .80, .58), smooth=50)
    for z in (.10, .26, .41): lathe(g, [(.150 + z * .04, z - .012), (.162 + z * .04, z), (.150 + z * .04, z + .012)], m, 'leather', 22, tint=(1, .8, .7))
    for k, (x, y, a, b, L, r) in enumerate(((.05, .03, 9, 6, .74, .024), (-.05, .05, 7, -9, .82, .021), (.0, -.06, -8, 3, .66, .028), (-.07, -.03, -4, -13, .70, .019), (.075, -.04, -6, 13, .60, .022))):
        q = m @ T((x, y, .06), (a, b, 0)); lathe(g, [(r * .3, 0), (r, 0), (r, L), (r * .3, L), (r * .28, L - .05)], q, 'paper', 12, tint=mul(vary(.05), (1.02, .95, .82))); lathe(g, [(r, L * .7), (r + .003, L * .7 + .004), (r + .003, L * .7 + .016), (r, L * .7 + .02)], q, 'leather', 12, tint=(1.5, .45, .36) if k % 2 else (.5, .8, 1.3))

def rug(g):
    f = ship.pic_uv('rug'); ripple = lambda u, v: .009 + .0015 * math.sin(u * 17) * math.sin(v * 11)
    grid(g, lambda u, v: ((u - .5) * RW, (v - .5) * RD, ripple(u, v)), 24, 16, f, tint=(1, 1, 1, PIC), par=(0, .03, 0, 0), matrix=RUG, chart=CH_RUG, smooth=80)
    for s in (-1, 1):
        for k in range(66): y = (k / 65 - .5) * RD * .985; tube(fine(g), [Vector((s * RW / 2, y, .006)), Vector((s * (RW / 2 + .05), y + rnd(-.008, .008), .003))], .0045, 'rope', 3, matrix=RUG, tint=(1.1, .98, .7))

def lanterns():
    for i, x in enumerate((-.70, .70)):
        p = Vector((x, 2.94, 2.70)); LIGHTS.append((lantern(group(f'lantern{i}', p), Matrix.Translation(p), 1.0, chain=.13, pane=group(f'pane{i}', p)), 1.9))

def build():
    kit.GROUPS.clear(); kit.RNG.seed(11); LIGHTS.clear(); TOME[0] = None; g = group('ship')
    floor(g); ceiling(g); panel_wall(g, LEFT, L_SIDE, CH_LEFT, 8); panel_wall(g, RIGHT, L_SIDE, CH_RIGHT, 8); panel_wall(g, CORNER_L, L_CORNER, CH_CL, 2); panel_wall(g, CORNER_R, L_CORNER, CH_CR, 2)
    for s in (-1, 1): post(g, s * HALF, CORNER_Y, s * 14); post(g, s * (BOW_X + .02), BOW_Y - .01, s * 30); post(g, s * (HALF - .01), DOOR_Y + .02)
    stern(g); window_seat(g); curtains(g); door_end(g); porch(); rug(g)
    lanterns(); desk(g); journal(g); desk_things(g); nila_lantern(); chair(g); bookshelf(g); globe(g); corner_right(g); telescope(g); sides(g); scroll_basket(g)
    ship.CHEST = T((-.56, 2.24, .010), (0, 0, 20)) @ Matrix.Scale(.78, 4); ship.chest(g)
    LIGHTS.append((DESK @ Vector((.70, .24, DH + .25)), .35)); LIGHTS.append((RIGHT @ Vector((1.53, -.18, 1.355)), .5))
    return kit.GROUPS
FLY = []
