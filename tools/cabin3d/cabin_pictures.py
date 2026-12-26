"""Draws the cabin's picture sheet: chart, journal, globe, rug, paintings, cover, clock, weather glass.
All original drawings made here in code. python cabin_pictures.py [outdir]"""
import math, os
import numpy as np
from scipy.ndimage import gaussian_filter, distance_transform_edt
from PIL import Image, ImageDraw
from textures import hexc, noise, smooth, mix, ramp, OUT
from places import PLACES
from pictures import SS, INK, Pen, field, parchment, star_split, emblem, shade, chart, book, card, flame_pts

def grid(h, w): return np.mgrid[0:h, 0:w].astype(np.float32)
def flat(c, h, w): return np.broadcast_to(hexc(c), (h, w, 3)).astype(np.float32)

def sphere_noise(h, w, seed, scale):
    """Noise that closes round the globe: sampled from a 3D field along the sphere."""
    from scipy.ndimage import map_coordinates
    n = 48; r = np.random.default_rng(seed).standard_normal((n, n, n)).astype(np.float32)
    r = gaussian_filter(r, scale, mode='wrap'); r = (r - r.mean()) / r.std()
    y, x = grid(h, w); lat = math.pi / 2 - (y + .5) / h * math.pi; lon = (x + .5) / w * 2 * math.pi
    p = np.stack([np.cos(lat) * np.cos(lon), np.cos(lat) * np.sin(lon), np.sin(lat)]) * (n * .32) + n / 2
    return map_coordinates(r, p, order=1, mode='wrap')

def globe():
    h, w = 512, 1024
    y, x = grid(h, w); lat = 90 - (y + .5) / h * 180
    f = sphere_noise(h, w, 21, 5.2) + .42 * sphere_noise(h, w, 22, 2.3) + .20 * sphere_noise(h, w, 23, 1.1)
    f -= .10 + .5 * smooth(66, 84, np.abs(lat)); land = f > .34
    pad = 120; wrap = np.concatenate([land[:, -pad:], land, land[:, :pad]], 1)
    inside = distance_transform_edt(wrap)[:, pad:-pad]; outside = distance_transform_edt(~wrap)[:, pad:-pad]
    sea = ramp(np.clip(.5 + .12 * sphere_noise(h, w, 31, 3), 0, 1), [(0, '1C5A74'), (.5, '2F7F92'), (1, '58A6A8')])
    img = mix(sea, flat('A9CDB8', h, w), np.exp(-outside / 9) * .75)
    for k, d in enumerate((3.5, 8, 13.5)): img = mix(img, flat('1D4C62', h, w), np.exp(-((outside - d) / .8) ** 2) * (~land) * (.55 - .13 * k))
    hgt = np.clip((f - .34) * .9 + .06 * sphere_noise(h, w, 24, .9), 0, 1)
    lc = ramp(hgt, [(0, 'E2CD96'), (.2, 'B9BC78'), (.45, 'CDAE6A'), (.75, 'A9743E'), (1, '87552C')])
    img = np.where(land[..., None], lc, img)
    img = mix(img, flat(INK, h, w), np.exp(-((np.where(land, inside, -outside) - .6) / 1.0) ** 2) * .85)
    p = Pen(img)
    p.lines([[(x0, 0), (x0, h)] for x0 in np.linspace(0, w, 25)] + [[(0, y0), (w, y0)] for y0 in np.linspace(0, h, 13)], INK, .8, .30)
    p.lines([[(0, h / 2), (w, h / 2)]], 'A33A26', 2.2, .8)
    p.lines([[(0, h / 2 + s * h * .13), (w, h / 2 + s * h * .13)] for s in (-1, 1)], 'A33A26', 1.1, .6)
    return np.clip(p.img, 0, 1)

def rug():
    h, w = 640, 1024
    y, x = grid(h, w)
    weave = 1 + .055 * np.sin(x * 1.57) * np.sin(y * 1.57) + .05 * field(41, h, w, 1.1) + .05 * field(42, h, w, 26)
    p = Pen(flat('7C1E1C', h, w).copy())
    def frame(a, c, r=0): p.draw(lambda d: d.rounded_rectangle([a * SS, a * SS, (w - a) * SS, (h - a) * SS], r * SS, fill=255), c)
    frame(14, 'D8A94E'); frame(22, '102F49'); frame(84, 'D8A94E'); frame(90, '7C1E1C')
    # wave scroll in the navy border
    segs = []
    def scroll(x0, y0, dx, dy):
        n = 22; pts = []
        for i in range(n + 1):
            a = i / n * 2.6 * math.pi; r = 15 * (1 - i / n * .82); pts.append((math.cos(a) * r, math.sin(a) * r))
        return [(x0 + a * dx - b * dy, y0 + a * dy + b * dx) for a, b in pts]
    for k in range(20):
        t = 74 + k * (w - 148) / 19
        segs += [scroll(t, 53, 1, 0), scroll(w - t, h - 53, -1, 0)]
    for k in range(11):
        t = 90 + k * (h - 180) / 10
        segs += [scroll(w - 53, t, 0, 1), scroll(53, h - t, 0, -1)]
    p.lines(segs, 'E6C678', 4.2, .95)
    # field: fine diamonds, corner stars and the ship's star in the middle
    s = 46
    p.lines([[(a, 96), (a + (h - 192), h - 96)] for a in range(-h, w, s)] + [[(a, h - 96), (a + (h - 192), 96)] for a in range(-h, w, s)], '9C3527', 2.4, .75, tex=((x > 96) & (x < w - 96) & (y > 96) & (y < h - 96)).astype(np.float32))
    for cx in (168, w - 168):
        for cy in (168, h - 168): star_split(p, cx, cy, 8, 44, 17, 0, 'E6C678', 'B07E32'); p.circle(cx, cy, 10, '102F49')
    p.circle(w / 2, h / 2, 184, 'D8A94E'); p.circle(w / 2, h / 2, 177, '102F49'); p.circle(w / 2, h / 2, 158, 'D8A94E', 1, w=3)
    star_split(p, w / 2, h / 2, 8, 128, 46, math.pi / 8, 'B07E32', '8A5C22'); star_split(p, w / 2, h / 2, 4, 146, 42, math.pi / 4, 'E6C678', 'B07E32')
    star_split(p, w / 2, h / 2, 4, 170, 44, 0, 'F4E5C8', 'CDB68A'); p.circle(w / 2, h / 2, 32, '7C1E1C'); p.circle(w / 2, h / 2, 32, 'E6C678', 1, w=4)
    p.poly(flame_pts(w / 2, h / 2 + 2, 40), 'FFB347')
    worn = 1 + .10 * smooth(.6, 2.0, field(43, h, w, 40))
    return np.clip(p.img * (weave * worn)[..., None], 0, 1)

def brush(img, seed, s=2.2, k=.05):
    """Breaks a smooth picture into strokes."""
    h, w = img.shape[:2]; a = gaussian_filter(np.random.default_rng(seed).standard_normal((h, w)), (s * .5, s * 2.6)); a /= a.std()
    q = np.clip(img, 0, 1) * 13; f = np.floor(q); img = (img * .45 + .55 * (f + smooth(.25, .75, q - f)) / 13)
    return np.clip(img * (1 + k * a)[..., None], 0, 1)

def varnish(img):
    h, w = img.shape[:2]; y, x = grid(h, w); r = np.hypot((x / w - .5) * 1.25, (y / h - .5) * 1.25)
    return np.clip(img * (1 - .42 * smooth(.30, .78, r))[..., None] * np.array([1.04, .99, .88], np.float32), 0, 1)

def ship_shape(p, cx, base, s, hull='2B1A14', sail='F6DDB0', dark='B98455', light=1):
    """A three-masted ship under sail, seen from the side; bow toward +x."""
    q = lambda pts: [(cx + a * s, base - b * s) for a, b in pts]
    p.poly(q([(-1.0, .30), (-.86, .02), (.70, .0), (1.02, .30), (.82, .24), (-.52, .20), (-.56, .36), (-1.02, .42)]), hull)
    p.line(q([(-.98, .28), (-.5, .16), (.8, .18), (1.0, .28)]), 'D8A94E', max(1.2, s * .02))
    p.line(q([(.9, .28), (1.42, .52)]), hull, max(1.5, s * .03))
    for mx, top, wd in ((-.55, 1.22, .30), (.02, 1.55, .38), (.52, 1.30, .31)):
        p.line(q([(mx, .2), (mx, top)]), hull, max(1.5, s * .028))
        z = .36
        for hh, k in ((.42, 1.0), (.36, .84), (.26, .64)):
            if z + hh > top: break
            a, b = wd * k, wd * k * .86
            p.poly(q([(mx - a, z), (mx + a * .82, z), (mx + a * 1.05, z + hh * .45), (mx + b, z + hh * .95), (mx - b, z + hh * .95), (mx - a * .84, z + hh * .45)]), sail)
            p.poly(q([(mx - a, z), (mx - a * .35, z), (mx - b * .42, z + hh * .95), (mx - b, z + hh * .95), (mx - a * .84, z + hh * .45)]), dark, .45)
            z += hh
    p.poly(q([(.60, 1.16), (1.36, .50), (.66, .44)]), sail, .95)

def sea_strokes(p, h, w, y0, seed, col, a=.5, n=90):
    r = np.random.default_rng(seed); segs = []
    for _ in range(n):
        t = r.uniform(0, 1) ** 1.6; y = y0 + 3 + t * (h - y0); L = 5 + 46 * t; x = r.uniform(-10, w)
        segs.append([(x, y), (x + L * .5, y - 1.5 - 2.5 * t), (x + L, y)])
    p.lines(segs, col, 1.7, a)

def sunset():
    h, w = 384, 512; y, x = grid(h, w); hz = 236
    sky = ramp(np.clip(y / hz, 0, 1), [(0, '274A86'), (.45, 'A86A92'), (.75, 'F09A62'), (1, 'FFDD94')])
    cl = field(51, h, w, 16) + .6 * field(52, h, w, (6)); band = np.exp(-((y - hz * .55) / 60) ** 2)
    sky = mix(sky, flat('FFC38A', h, w), smooth(.35, 1.3, cl) * band * .8); sky = mix(sky, flat('6A4E86', h, w), smooth(.5, 1.5, -cl) * band * .5)
    sun = np.hypot(x - 330, (y - hz + 10)); sky = mix(sky, flat('FFF3C8', h, w), smooth(34, 30, sun)); sky = np.clip(sky + .35 * np.exp(-sun / 80)[..., None] * hexc('FFB060'), 0, 1)
    sea = ramp(np.clip((y - hz) / (h - hz), 0, 1), [(0, 'E8A070'), (.25, '5E7C9A'), (1, '123452')])
    img = np.where((y > hz)[..., None], sea, sky)
    img = mix(img, flat('FFE0A0', h, w), (y > hz) * np.exp(-((x - 330) / (10 + np.maximum(y - hz, 0) * .5)) ** 2) * (.5 + .5 * np.sin(y * .9 + 3 * np.sin(x * .05))) * .75)
    p = Pen(img); sea_strokes(p, h, w, hz, 5, 'FFD9A0', .40); ship_shape(p, 180, hz + 26, 104, sail='FFE3B0', dark='A8623E')
    return varnish(brush(p.img, 6))

def lighthouse():
    h, w = 384, 512; y, x = grid(h, w); hz = 250
    sky = ramp(np.clip(y / hz, 0, 1), [(0, '0C1E3C'), (.6, '274E78'), (1, '6E94A8')])
    cl = field(61, h, w, 22) + .5 * field(62, h, w, 8); sky = mix(sky, flat('8FB0C4', h, w), smooth(.3, 1.5, cl) * .55)
    img = np.where((y > hz)[..., None], ramp(np.clip((y - hz) / (h - hz), 0, 1), [(0, '4C7E90'), (1, '0B2A40')]), sky)
    p = Pen(img); lx, ly = 356, 118
    p.poly([(lx, ly), (0, 40), (0, 132)], 'FFE7A8', .42); p.poly([(lx, ly), (w, 92), (w, 132)], 'FFE7A8', .35)
    p.poly([(250, hz + 16), (292, hz - 32), (330, hz - 52), (392, hz - 50), (430, hz - 22), (480, hz + 18)], '2A3038'); p.poly([(292, hz - 32), (330, hz - 52), (352, hz - 50), (330, hz + 14), (270, hz + 14)], '59606A', .8)
    p.poly([(338, hz - 48), (346, 134), (366, 134), (374, hz - 48)], 'F1E3C4'); p.poly([(358, hz - 48), (357, 134), (366, 134), (374, hz - 48)], 'A98E74', .8)
    for a in (150, 178): p.poly([(345 - (a - 134) * .06, a), (367 + (a - 134) * .06, a), (368 + (a - 134) * .07, a + 13), (344 - (a - 134) * .07, a + 13)], 'A33A26')
    p.poly([(342, 134), (342, 129), (370, 129), (370, 134)], '241A14'); p.poly([(347, 129), (347, 110), (365, 110), (365, 129)], 'FFE9A6'); p.poly([(343, 110), (356, 96), (369, 110)], '7E2F1D')
    p.circle(lx, ly, 26, 'FFF0B8', .35); sea_strokes(p, h, w, hz, 7, 'CFE6EA', .55, 120)
    ship_shape(p, 122, hz + 34, 56, sail='DCE6E2', dark='6C8794')
    return varnish(brush(p.img, 8))

def isle():
    h, w = 384, 512; y, x = grid(h, w); hz = 224
    sky = ramp(np.clip(y / hz, 0, 1), [(0, '0A1434'), (.6, '1F3F78'), (1, '5C86B0')]); r = np.random.default_rng(4)
    p = Pen(np.where((y > hz)[..., None], ramp(np.clip((y - hz) / (h - hz), 0, 1), [(0, '3E6E94'), (1, '08203A')]), sky))
    for _ in range(80): p.circle(r.uniform(0, w), r.uniform(0, hz * .8), r.uniform(.6, 1.6), 'EAF2FF', r.uniform(.4, .95))
    p.circle(150, 82, 62, 'BFD4F0', .20); p.circle(150, 82, 40, 'F6F1DC'); p.circle(162, 74, 8, 'D9D2BC', .8); p.circle(140, 95, 6, 'D9D2BC', .8)
    p.img = mix(p.img, flat('F6F1DC', h, w), (y > hz) * np.exp(-((x - 150) / (8 + np.maximum(y - hz, 0) * .35)) ** 2) * (.5 + .5 * np.sin(y * .8 + 2 * np.sin(x * .07))) * .7)
    p.poly([(250, hz + 8), (300, hz - 40), (344, hz - 112), (372, hz - 126), (400, hz - 108), (440, hz - 50), (512, hz + 8)], '122B30'); p.poly([(344, hz - 112), (372, hz - 126), (366, hz - 60), (330, hz + 6), (268, hz + 6), (300, hz - 40)], '3C6468', .7)
    p.poly([(230, hz + 10), (300, hz - 4), (512, hz + 2), (512, hz + 14), (236, hz + 16)], 'C9B283')
    for px, k in ((286, 1), (312, .8), (470, .9)):
        p.line([(px, hz + 4), (px + 5 * k, hz - 24 * k), (px + 14 * k, hz - 46 * k)], '1A1712', 3)
        for a in range(7): t = -2.9 + a * .44; p.line([(px + 14 * k, hz - 46 * k), (px + 14 * k + 17 * k * math.cos(t), hz - 46 * k + 12 * k * math.sin(t)), (px + 14 * k + 28 * k * math.cos(t), hz - 40 * k + 16 * k * math.sin(t))], '10251E', 3)
    sea_strokes(p, h, w, hz + 10, 9, 'A8C8E4', .45); ship_shape(p, 100, hz + 40, 44, sail='C6D4E6', dark='4C6486')
    return varnish(brush(p.img, 10))

def cover():
    """The journal's front: tooled leather, brass-gold lines and the ship's mark."""
    h, w = 464, 352; y, x = grid(h, w)
    img = ramp(np.clip(.46 + .09 * field(71, h, w, 3) + .10 * field(72, h, w, 34) + .05 * field(73, h, w, 1), 0, 1), [(0, '1E0D0A'), (.45, '5A2A1C'), (.75, '864732'), (1, 'B87A5A')])
    p = Pen(img)
    for a, c, k in ((16, 'D8A94E', 4), (25, '8A5C22', 1.6), (34, 'D8A94E', 1.6)): p.draw(lambda d, a=a, k=k: d.rounded_rectangle([a * SS, a * SS, (w - a) * SS, (h - a) * SS], 14 * SS, outline=255, width=round(k * SS)), c)
    for cx in (52, w - 52):
        for cy in (52, h - 52): star_split(p, cx, cy, 4, 20, 6, 0, 'F2CE82', 'A8762F')
    emblem(p, w / 2, h / 2 - 8, 92, ring='D8A94E', gold='F2CE82', gold2='8F6526', star1='F2CE82', star2='A8762F', flame='E07A33')
    p.lines([[(96, h - 92), (w - 96, h - 92)], [(120, h - 82), (w - 120, h - 82)]], 'D8A94E', 2.4)
    e = np.minimum(np.minimum(x, w - 1 - x), np.minimum(y, h - 1 - y))
    return np.clip(p.img * (1 - .35 * np.exp(-e / 7))[..., None], 0, 1)

def dial(kind):
    n = 256; c = n / 2; p = Pen(parchment(81 + len(kind), n, n, light='FBF3DE', mid='F1E2BF', dark='D8BE8C', edge=4, stains=.4))
    p.circle(c, c, 126, 'B07E32', 1, w=10); p.circle(c, c, 112, INK, .9, w=1.4)
    for k in range(60):
        a = math.pi * 2 * k / 60; big = k % 5 == 0; r0, r1 = (88 if big else 100), 108
        if kind == 'glass' and 24 < k < 36: continue
        p.line([(c + r0 * math.sin(a), c - r0 * math.cos(a)), (c + r1 * math.sin(a), c - r1 * math.cos(a))], INK, 4 if big else 1.4)
    star_split(p, c, c, 8, 50, 16, 0, 'C9973F', '8F6526')
    if kind == 'glass':
        p.line([(c - 30, c + 62), (c, c), (c + 52, c - 66)], '123450', 5); p.circle(c, c, 9, 'B07E32')
        p.poly([(c + 58, c - 74), (c + 42, c - 60), (c + 54, c - 50)], '123450')
    return p.img

def letter():
    n = 384; p = Pen(parchment(91, n, n, edge=12, stains=.7)); r = np.random.default_rng(12)
    for k in range(13):                       # lines of handwriting that say nothing
        yy = 66 + k * 21; x0 = 40; end = n - 44 if k % 5 != 4 else 210
        while x0 < end:
            L = r.uniform(18, 46); pts = [(x0 + L * t, yy + 3.4 * math.sin(t * L * .55 + k) - 3 * (r.uniform() > .8)) for t in np.linspace(0, 1, 14)]
            p.line(pts, INK, 1.7, .72); x0 += L + 9
    p.circle(n - 84, n - 66, 27, '8E1F1B'); p.circle(n - 84, n - 66, 19, 'B03A30', 1, w=3); star_split(p, n - 84, n - 66, 4, 15, 5, 0, 'C8564A', '7A1814')
    return p.img

if __name__ == '__main__':
    s = np.empty((2048, 2048, 3), np.float32); s[:] = hexc('E8D7B1')
    make = dict(chart=chart, book=book, globe=globe, rug=rug, sunset=sunset, lighthouse=lighthouse, isle=isle, cover=cover, clock=lambda: dial('clock'), weather=lambda: dial('glass'), letter=letter, card=card)
    for k, (x, y, w, h) in PLACES.items():
        im = make[k]()
        if im.shape[:2] != (h, w): im = np.asarray(Image.fromarray((np.clip(im, 0, 1) * 255).astype(np.uint8)).resize((w, h), Image.LANCZOS)).astype(np.float32) / 255
        s[y:y + h, x:x + w] = im
    Image.fromarray((np.clip(s, 0, 1) * 255 + .5).astype(np.uint8)).save(os.path.join(OUT, 'pics.png')); print('pics saved')
