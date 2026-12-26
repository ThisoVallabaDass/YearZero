"""Draws the picture sheet: sea chart, journal pages, sail with the ship's mark, compass card, flag, name board.
All original drawings made here in code. python pictures.py [outdir]"""
import sys, os, math
import numpy as np
from scipy.ndimage import gaussian_filter, distance_transform_edt
from PIL import Image, ImageDraw
from textures import hexc, noise, smooth, mix, ramp, wood, canvas, MH, OUT

SS = 3
def field(seed, h, w, s):
    n = np.random.default_rng(seed).standard_normal((h, w)).astype(np.float32)
    n = gaussian_filter(n, s, mode='reflect'); n -= n.mean(); return n / n.std()

def parchment(seed, h, w, light='F6E8C6', mid='E8D2A2', dark='B98F58', edge=26, stains=1.0):
    y, x = np.mgrid[0:h, 0:w].astype(np.float32)
    t = .12 + .10 * field(seed, h, w, 60) + .07 * field(seed + 1, h, w, 14) + .03 * field(seed + 2, h, w, 1.2)
    e = np.minimum(np.minimum(x, w - 1 - x), np.minimum(y, h - 1 - y)) + 6 * field(seed + 3, h, w, 10)
    t += .75 * np.exp(-np.clip(e, 0, None) / edge)
    t += stains * .10 * smooth(1.1, 1.9, field(seed + 4, h, w, 26))
    t = np.clip(t, 0, 1)
    c = mix(np.broadcast_to(hexc(light), (h, w, 3)), np.broadcast_to(hexc(mid), (h, w, 3)), np.clip(t * 2, 0, 1))
    return mix(c, np.broadcast_to(hexc(dark), (h, w, 3)), np.clip(t * 2 - 1, 0, 1))

class Pen:
    """Anti-aliased drawing on a float image through a supersampled mask."""
    def __init__(s, img): s.img = img; s.h, s.w = img.shape[:2]
    def _mask(s, f):
        m = Image.new('L', (s.w * SS, s.h * SS), 0); f(ImageDraw.Draw(m))
        return np.asarray(m.resize((s.w, s.h), Image.LANCZOS), np.float32) / 255
    def draw(s, f, color, a=1.0, tex=None, mult=False):
        m = s._mask(f) * a
        if tex is not None: m = m * tex
        c = np.broadcast_to(hexc(color), s.img.shape)
        s.img = mix(s.img, s.img * c if mult else c, m)
    def poly(s, pts, color, a=1.0, tex=None): s.draw(lambda d: d.polygon([(x * SS, y * SS) for x, y in pts], fill=255), color, a, tex)
    def line(s, pts, color, w=1.0, a=1.0, tex=None):
        def f(d):
            q = [(x * SS, y * SS) for x, y in pts]
            d.line(q, fill=255, width=max(1, round(w * SS)), joint='curve')
        s.draw(f, color, a, tex)
    def lines(s, segs, color, w=1.0, a=1.0, tex=None):
        def f(d):
            for q in segs: d.line([(x * SS, y * SS) for x, y in q], fill=255, width=max(1, round(w * SS)), joint='curve')
        s.draw(f, color, a, tex)
    def circle(s, x, y, r, color, a=1.0, w=None, tex=None):
        def f(d):
            b = [(x - r) * SS, (y - r) * SS, (x + r) * SS, (y + r) * SS]
            if w: d.ellipse(b, outline=255, width=max(1, round(w * SS)))
            else: d.ellipse(b, fill=255)
        s.draw(f, color, a, tex)

def star_split(p, cx, cy, n, r0, r1, turn, ca, cb, a=1.0, tex=None):
    """Compass star whose points are lit on one side and dark on the other."""
    A, B = [], []
    for k in range(n):
        t = turn + 2 * math.pi * k / n; h = math.pi / n
        tip = (cx + r0 * math.sin(t), cy - r0 * math.cos(t))
        l = (cx + r1 * math.sin(t - h), cy - r1 * math.cos(t - h)); r = (cx + r1 * math.sin(t + h), cy - r1 * math.cos(t + h))
        A.append([(cx, cy), l, tip]); B.append([(cx, cy), tip, r])
    p.draw(lambda d: [d.polygon([(x * SS, y * SS) for x, y in q], fill=255) for q in A], ca, a, tex)
    p.draw(lambda d: [d.polygon([(x * SS, y * SS) for x, y in q], fill=255) for q in B], cb, a, tex)

def flame_pts(cx, cy, s):
    pts = []
    for i in range(41):
        t = i / 40 * 2 * math.pi
        x = math.sin(t) * (.36 + .10 * math.cos(t)) * (1 - .55 * max(0, math.cos(t)) ** 1.4)
        y = -math.cos(t) * (.62 if math.cos(t) > 0 else .42)
        pts.append((cx + s * (x + .10 * math.sin(3 * (y + .4)) * max(0, -y)), cy + s * y))
    return pts

def emblem(p, cx, cy, r, ring='1B4A6C', gold='C9973F', gold2='8F6526', star1='1B4A6C', star2='123450', flame='D9702E', tex=None):
    p.circle(cx, cy, r, ring, 1, w=r * .13, tex=tex)
    p.circle(cx, cy, r * .83, gold, 1, w=r * .035, tex=tex)
    p.circle(cx, cy, r * 1.045, gold, 1, w=r * .022, tex=tex)
    star_split(p, cx, cy, 4, r * .60, r * .17, math.pi / 4, gold, gold2, 1, tex)
    star_split(p, cx, cy, 4, r * .80, r * .17, 0, star1, star2, 1, tex)
    p.circle(cx, cy, r * .225, 'F4E5C8', 1, tex=tex); p.circle(cx, cy, r * .225, gold2, 1, w=r * .025, tex=tex)
    p.poly(flame_pts(cx, cy + r * .02, r * .30), flame, 1, tex); p.poly(flame_pts(cx, cy + r * .055, r * .16), 'FFD27A', 1, tex)

def shade(a, tint=(.62, .42, .26)):
    """Darkens toward a warm brown instead of grey."""
    return 1 - np.clip(a, 0, 1)[..., None] * (1 - np.array(tint, np.float32))

INK = '4A2F1C'
def chart():
    h, w = 768, 1024
    img = parchment(101, h, w, edge=20)
    y, x = np.mgrid[0:h, 0:w].astype(np.float32)
    # islands: soft bumps broken up by noise
    isles = [(185, 520, 92, 70), (395, 350, 120, 84), (640, 505, 104, 92), (842, 300, 96, 118), (560, 185, 60, 38), (260, 210, 52, 44), (820, 600, 58, 40), (455, 610, 44, 30), (150, 330, 26, 20)]
    f = np.zeros((h, w), np.float32)
    for cx, cy, rx, ry in isles: f = np.maximum(f, 1.25 - np.sqrt(((x - cx) / rx) ** 2 + ((y - cy) / ry) ** 2))
    f += .17 * field(7, h, w, 20) + .10 * field(8, h, w, 8) + .035 * field(9, h, w, 3)
    land = f > .32
    inside = distance_transform_edt(land); outside = distance_transform_edt(~land)
    frame = np.minimum(np.minimum(x, w - 1 - x), np.minimum(y, h - 1 - y))
    sea_mask = smooth(48, 54, frame)
    # sea wash, stronger near the coast, then engraved waterlines
    sea = (~land) * sea_mask
    wash = np.broadcast_to(hexc('7FB2AE'), img.shape)
    img = mix(img, img * .45 + wash * .55, sea * (.30 + .50 * np.exp(-outside / 26)) * (.9 + .1 * field(11, h, w, 9)))
    for k, d in enumerate((4, 9, 15, 22.5, 31, 41)):
        img = mix(img, np.broadcast_to(hexc('3F6E77'), img.shape), sea * np.exp(-((outside - d) / .75) ** 2) * (.62 - .085 * k))
    # land: green lowland to ochre highland, dark coast
    hgt = np.clip(f - .32, 0, 1)
    lc = ramp(np.clip(hgt * 1.5 + .06 * field(12, h, w, 6), 0, 1), [(0, 'C9C58B'), (.25, 'A9B676'), (.5, 'C8B573'), (.8, 'B98A52'), (1, '9A6A3C')])
    img = mix(img, img * .25 + lc * .75, land * smooth(0, 3, inside) * .95)
    img = mix(img, np.broadcast_to(hexc(INK), img.shape), np.exp(-((np.where(land, inside, -outside) - .8) / 1.1) ** 2) * sea_mask * .9)
    p = Pen(img)
    # rhumb lines from the roses
    segs = []
    for cx, cy in ((730, 180), (300, 640)):
        for k in range(16):
            a = math.pi * 2 * k / 16
            segs.append([(cx, cy), (cx + 1400 * math.cos(a), cy + 1400 * math.sin(a))])
    p.lines(segs, INK, .8, .26, tex=(~land) * sea_mask)
    # hills and trees in ink
    rng = np.random.default_rng(3)
    for cx, cy, rx, ry in isles[:7]:
        n = int(rx * ry / 900) + 1
        for _ in range(n):
            a, r = rng.uniform(0, 2 * math.pi), rng.uniform(0, .5)
            px, py = cx + rx * r * math.cos(a), cy + ry * r * math.sin(a)
            if not land[int(py), int(px)] or inside[int(py), int(px)] < 14: continue
            s = rng.uniform(9, 17)
            p.poly([(px - s, py + s * .5), (px - s * .2, py - s * .75), (px + s * .15, py - s * .5), (px + s, py + s * .5)], 'D9B77C', .85)
            p.poly([(px + s * .15, py - s * .5), (px - s * .2, py - s * .75), (px + s * .25, py + s * .5), (px + s, py + s * .5)], '8A5C34', .75)
            p.line([(px - s, py + s * .5), (px - s * .2, py - s * .75), (px + s * .15, py - s * .5), (px + s, py + s * .5)], INK, 1.5, .9)
        for _ in range(n + 2):
            a, r = rng.uniform(0, 2 * math.pi), rng.uniform(.35, .8)
            px, py = cx + rx * r * math.cos(a), cy + ry * r * math.sin(a)
            if not (0 < px < w and 0 < py < h) or not land[int(py), int(px)] or inside[int(py), int(px)] < 9: continue
            p.circle(px, py - 4, 4.4, '5E7F4A', .95); p.circle(px, py - 4, 4.4, INK, .8, w=1.1); p.line([(px, py), (px, py + 4)], INK, 1.4)
    # the course: dashes from isle to isle, a cross at the end
    way = [(120, 660), (185, 560), (262, 455), (372, 392), (470, 420), (560, 470), (628, 520), (712, 470), (768, 372), (838, 318)]
    P = [np.array(q, float) for q in way]; pts = []
    for i in range(len(P) - 1):
        p0, p1, p2, p3 = P[max(i - 1, 0)], P[i], P[i + 1], P[min(i + 2, len(P) - 1)]
        for k in range(14):
            t = k / 14; pts.append(.5 * (2 * p1 + (p2 - p0) * t + (2 * p0 - 5 * p1 + 4 * p2 - p3) * t * t + (-p0 + 3 * p1 - 3 * p2 + p3) * t ** 3))
    pts.append(P[-1]); run, segs, cur, on = 0, [], [pts[0]], True
    for a, b in zip(pts, pts[1:]):
        run += np.linalg.norm(b - a); cur.append(b)
        if run > (13 if on else 8):
            if on: segs.append(cur)
            cur, run, on = [b], 0, not on
    p.lines(segs, 'A33A26', 3.4, .95)
    for q in (way[1], way[3], way[6]): p.circle(*q, 7, 'F6E8C6', 1); p.circle(*q, 7, 'A33A26', 1, w=2.6)
    x0, y0 = way[-1]
    p.lines([[(x0 - 13, y0 - 12), (x0 + 13, y0 + 12)], [(x0 + 13, y0 - 13), (x0 - 13, y0 + 13)]], 'A33A26', 5.4, .96)
    # big compass rose
    for cx, cy, R in ((730, 180 - 34, 74),):
        p.circle(cx, cy, R * .74, 'F4E5C8', .75); p.circle(cx, cy, R * .74, INK, .9, w=1.4); p.circle(cx, cy, R * .66, INK, .8, w=.9)
        star_split(p, cx, cy, 8, R * .62, R * .16, math.pi / 8, 'C9973F', '8F6526'); star_split(p, cx, cy, 4, R * .80, R * .19, math.pi / 4, '2A628A', '123450')
        star_split(p, cx, cy, 4, R * 1.12, R * .20, 0, 'C2573C', '7E2F1D'); p.circle(cx, cy, R * .10, 'F4E5C8'); p.circle(cx, cy, R * .10, INK, w=1.2)
    # a little ship and a whale
    def ship(cx, cy, s):
        q = lambda pts: [(cx + a * s, cy + b * s) for a, b in pts]
        p.poly(q([(-1.0, .15), (1.15, .05), (.8, .55), (-.75, .55)]), '6B3D22'); p.line(q([(-1.0, .15), (1.15, .05), (.8, .55), (-.75, .55), (-1.0, .15)]), INK, 1.4)
        for mx, t, wd in ((-.45, -.95, .36), (.2, -1.25, .46), (.72, -.75, .27)):
            p.line(q([(mx, .12), (mx, t)]), INK, 1.8)
            p.poly(q([(mx - wd, t + .12), (mx + wd, t + .12), (mx + wd * 1.1, -.12), (mx + .1, -.02), (mx - wd * 1.1, -.12)]), 'FBF0D4'); p.line(q([(mx - wd, t + .12), (mx + wd, t + .12), (mx + wd * 1.1, -.12), (mx + .1, -.02), (mx - wd * 1.1, -.12), (mx - wd, t + .12)]), INK, 1.2)
        p.lines([q([(-1.5 + i * .5, .66 + .05 * (i % 2)), (-1.25 + i * .5, .58), (-1.0 + i * .5, .66 + .05 * (i % 2))]) for i in range(7)], '3F6E77', 1.3)
    ship(560, 330, 30)
    wx, wy = 330, 500
    p.poly([(wx - 34, wy), (wx - 22, wy - 15), (wx, wy - 18), (wx + 20, wy - 8), (wx + 32, wy - 20), (wx + 44, wy - 22), (wx + 38, wy - 10), (wx + 46, wy - 2), (wx + 30, wy - 2), (wx + 14, wy + 5), (wx - 18, wy + 7)], '55808A', .95)
    p.lines([[(wx - 16, wy - 18), (wx - 20, wy - 30), (wx - 28, wy - 32)], [(wx - 16, wy - 18), (wx - 11, wy - 31), (wx - 3, wy - 32)]], '3F6E77', 1.6)
    # border with alternating scale bars
    p.draw(lambda d: d.rectangle([34 * SS, 34 * SS, (w - 34) * SS, (h - 34) * SS], outline=255, width=round(1.6 * SS)), INK, .85)
    p.draw(lambda d: d.rectangle([48 * SS, 48 * SS, (w - 48) * SS, (h - 48) * SS], outline=255, width=round(2.2 * SS)), INK, .9)
    bars = []
    for k in range(0, 29, 2):
        x0 = 48 + k * (w - 96) / 29; bars += [(x0, 36.5, x0 + (w - 96) / 29, 46), (x0, h - 46, x0 + (w - 96) / 29, h - 36.5)]
    for k in range(0, 21, 2):
        y0 = 48 + k * (h - 96) / 21; bars += [(36.5, y0, 46, y0 + (h - 96) / 21), (w - 46, y0, w - 36.5, y0 + (h - 96) / 21)]
    p.draw(lambda d: [d.rectangle([v * SS for v in b], fill=255) for b in bars], 'A8762F', .85)
    # an empty cartouche for the title, drawn at run time
    p.draw(lambda d: d.rounded_rectangle([78 * SS, 78 * SS, 420 * SS, 146 * SS], 16 * SS, fill=255), 'F4E5C8', .92)
    p.draw(lambda d: d.rounded_rectangle([78 * SS, 78 * SS, 420 * SS, 146 * SS], 16 * SS, outline=255, width=round(2.2 * SS)), 'A8762F', 1)
    p.draw(lambda d: d.rounded_rectangle([84 * SS, 84 * SS, 414 * SS, 140 * SS], 12 * SS, outline=255, width=round(1.1 * SS)), INK, .8)
    # fold creases
    im = p.img
    for cx in (w / 3, 2 * w / 3): im = im * (1 - .10 * np.exp(-((x - cx) / 1.6) ** 2) + .06 * np.exp(-((x - cx - 4) / 3) ** 2))[..., None]
    im = im * (1 - .10 * np.exp(-((y - h / 2) / 1.6) ** 2) + .06 * np.exp(-((y - h / 2 - 4) / 3) ** 2))[..., None]
    return im

def book():
    h, w = 704, 1024
    img = parchment(201, h, w, light='FBF1D8', mid='F0DEB6', dark='C79F66', edge=11, stains=.5)
    y, x = np.mgrid[0:h, 0:w].astype(np.float32)
    p = Pen(img)
    rows = [128 + 46 * k for k in range(12)]
    p.lines([[(44, r), (w / 2 - 34, r)] for r in rows] + [[(w / 2 + 34, r), (w - 44, r)] for r in rows], 'A9835A', 1.1, .38)
    p.lines([[(84, 70), (84, h - 40)], [(w / 2 + 74, 70), (w / 2 + 74, h - 40)]], 'B4543C', 1.4, .42)
    for cx in (w / 4 + 6, 3 * w / 4 - 6):      # header rule with a small star
        p.lines([[(cx - 170, 92), (cx - 20, 92)], [(cx + 20, 92), (cx + 170, 92)]], 'A8762F', 2.0, .85)
        p.lines([[(cx - 170, 97), (cx - 26, 97)], [(cx + 26, 97), (cx + 170, 97)]], 'A8762F', .9, .8)
        star_split(p, cx, 94, 4, 15, 4.5, 0, 'C9973F', '8F6526'); star_split(p, cx, 94, 4, 9, 3.6, math.pi / 4, 'C9973F', '8F6526')
    im = p.img
    g = np.abs(x - w / 2)
    return im * shade(.80 * np.exp(-(g / 10) ** 2) + .30 * np.exp(-(g / 48) ** 2))

def sail():
    h, w = 704, 1024
    y, x = np.mgrid[0:h, 0:w].astype(np.float32)
    base = canvas(61, h)[:, :w]
    t = .5 + .5 * smooth(-1.5, 1.5, field(63, h, w, 70))
    img = base * (.93 + .09 * t)[..., None]
    n = 8
    for k in range(n):                                   # cloths, each a little different, joined by double seams
        a, b = k * w / n, (k + 1) * w / n
        img[:, int(a):int(b)] *= 1 + .022 * math.sin(k * 2.4 + 1)
    s = np.minimum(x % (w / n), w / n - x % (w / n))
    img = img * shade(.42 * np.exp(-((s - 3) / 1.6) ** 2) + .10 * np.exp(-(s / 9) ** 2))
    p = Pen(np.clip(img, 0, 1))
    p.lines([[(a + d, yy), (a + d, yy + 5)] for a in [k * w / n for k in range(1, n)] for d in (-5, 5) for yy in range(6, h, 12)], 'A98C5C', 1.3, .7)
    for yy in (118, 214):                                # reef bands with their points
        p.draw(lambda d: d.rectangle([0, (yy - 11) * SS, w * SS, (yy + 11) * SS], fill=255), 'D9C294', .55)
        p.lines([[(0, yy - 11), (w, yy - 11)], [(0, yy + 11), (w, yy + 11)]], 'A98C5C', 1.2, .75)
        p.lines([[(x0, yy), (x0 + 3, yy + 26), (x0 - 1, yy + 46)] for x0 in range(40, w, 63)], 'B08D58', 3.0, .95)
    # the mark, worn thin where the cloth has flexed
    wear = 1 - .55 * smooth(.7, 1.9, field(64, h, w, 5) + .5 * field(65, h, w, 1.4)) - .10 * (np.sin(x * 1.4) > .6)
    emblem(p, w / 2, 418, 208, tex=np.clip(wear, 0, 1) * .93)
    e = np.minimum(np.minimum(x, w - 1 - x), np.minimum(y, h - 1 - y))
    im = p.img * shade(.40 * (e < 9) + .55 * np.exp(-((e - 10) / 1.4) ** 2))
    for cx, cy in ((0, 0), (w, 0), (0, h), (w, h)):      # corner patches
        d = np.abs(x - cx) + np.abs(y - cy)
        im = im * shade(.12 * (d < 120) + .45 * np.exp(-((d - 120) / 1.6) ** 2))
    return im

def letter(p, ch, cx, cy, s, color):
    """Four engraved capitals, drawn as strokes with small serifs."""
    L = {'N': [[(-.32, .5), (-.32, -.5)], [(-.32, -.5), (.32, .5)], [(.32, .5), (.32, -.5)]], 'E': [[(-.26, .5), (-.26, -.5)], [(-.26, -.47), (.28, -.47)], [(-.26, 0), (.18, 0)], [(-.26, .47), (.30, .47)]],
         'W': [[(-.46, -.5), (-.22, .5)], [(-.22, .5), (0, -.35)], [(0, -.35), (.22, .5)], [(.22, .5), (.46, -.5)]]}
    if ch == 'S':
        pts = [(.26 * math.cos(t) , -.25 + .25 * math.sin(t)) for t in np.linspace(-.35, -math.pi * 1.5, 14)] + [(.28 * math.cos(t), .25 + .25 * math.sin(t)) for t in np.linspace(-math.pi / 2, math.pi * .86, 16)]
        segs = [pts]
    else: segs = L[ch]
    p.lines([[(cx + a * s, cy + b * s) for a, b in q] for q in segs], color, s * .15)

def card():
    n = 512; c = n / 2
    img = parchment(301, n, n, light='FBF3DE', mid='F1E2BF', dark='D8BE8C', edge=4, stains=.4)
    p = Pen(img)
    p.circle(c, c, 252, '123450', 1, w=50); p.circle(c, c, 254, 'C9973F', 1, w=6); p.circle(c, c, 203, 'C9973F', 1, w=4)
    t5, t15 = [], []
    for k in range(72):
        a = math.pi * 2 * k / 72; r0, r1 = (207, 226) if k % 3 else (207, 238)
        (t5 if k % 3 else t15).append([(c + r0 * math.sin(a), c - r0 * math.cos(a)), (c + r1 * math.sin(a), c - r1 * math.cos(a))])
    p.lines(t5, 'E8D7B1', 2.2); p.lines(t15, 'F4E5C8', 3.6)
    p.circle(c, c, 150, 'A8762F', .8, w=2)
    star_split(p, c, c, 8, 128, 34, math.pi / 8, 'D9B77C', 'A8762F'); star_split(p, c, c, 4, 150, 40, math.pi / 4, 'C9973F', '8F6526'); star_split(p, c, c, 4, 176, 42, 0, '2A628A', '123450')
    p.poly([(c, c - 200), (c - 13, c - 160), (c, c - 170), (c + 13, c - 160)], 'B5452E')
    for ch, a in (('E', 90), ('S', 180), ('W', 270)):
        a = math.radians(a); letter(p, ch, c + 187 * math.sin(a), c - 187 * math.cos(a), 25, '123450')
    p.circle(c, c, 30, 'F4E5C8'); p.circle(c, c, 30, '8F6526', w=3.4); p.poly(flame_pts(c, c + 2, 38), 'D9702E'); p.poly(flame_pts(c, c + 6, 20), 'FFD27A')
    return p.img

def flag():
    n = 512
    y, x = np.mgrid[0:n, 0:n].astype(np.float32)
    tone = .5 + .10 * field(401, n, n, 30) + .05 * np.sin(x * 1.5) * .3 + .05 * field(402, n, n, 1.5)
    img = ramp(np.clip(tone, 0, 1), [(0, '0D2A42'), (.5, '1A4567'), (1, '2F6A92')])
    p = Pen(img)
    emblem(p, n / 2, n / 2, 176, ring='F4E5C8', gold='E0B25A', gold2='A8762F', star1='F4E5C8', star2='CDB68A', flame='E07A33')
    p.draw(lambda d: d.rectangle([0, 0, n * SS, 26 * SS], fill=255), 'E0B25A'); p.draw(lambda d: d.rectangle([0, (n - 26) * SS, n * SS, n * SS], fill=255), 'E0B25A')
    return p.img

def board():
    h, w = 160, 640
    img = np.concatenate([wood(71, 160, MH, 3.4, 0, .9, 0, .5, 1, True)])[:, :w]
    p = Pen(np.clip(img, 0, 1))
    for i, (k, c) in enumerate(((8, 'E0B25A'), (15, '6A4316'))): p.draw(lambda d, k=k: d.rounded_rectangle([k * SS, k * SS, (w - k) * SS, (h - k) * SS], (26 - k) * SS, outline=255, width=(5 if i == 0 else 2) * SS), c)
    for cx in (34, w - 34): star_split(p, cx, h / 2, 4, 15, 4.5, 0, 'F2CE82', 'B07E32')
    return p.img

def stud():
    """Navy enamel in a gold ring; the app engraves its sign on it."""
    n = 160; c = n / 2
    y, x = np.mgrid[0:n, 0:n].astype(np.float32)
    tone = .52 + .16 * (1 - np.hypot(x - c * .8, y - c * .7) / n) + .03 * field(77, n, n, 9)
    p = Pen(ramp(np.clip(tone, 0, 1), [(0, '0B2436'), (.5, '123A58'), (1, '225E88')]))
    p.circle(c, c, 78, '8F6526', 1, w=5); p.circle(c, c, 72, 'E0B25A', 1, w=6); p.circle(c, c, 64, 'B07E32', .8, w=1.6)
    return p.img

if __name__ == '__main__':
    s = np.full((2048, 2048, 3), .5, np.float32)
    s[:] = hexc('E8D7B1')
    def put(img, x, y): s[y:y + img.shape[0], x:x + img.shape[1]] = img
    put(chart(), 0, 0); put(book(), 1024, 0); put(sail(), 1024, 704); put(card(), 0, 768); put(flag(), 512, 768); put(board(), 0, 1280); put(stud(), 640, 1280); put(stud(), 800, 1280)
    Image.fromarray((np.clip(s, 0, 1) * 255 + .5).astype(np.uint8)).save(os.path.join(OUT, 'pics.png'))
    print('pics saved')
