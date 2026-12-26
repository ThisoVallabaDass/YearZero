"""Paints the trim sheet (wood, paint, brass, rope, cloth...) as horizontal strips that tile left to right.
Everything here is generated: no photographs, no third-party art. python textures.py [outdir]"""
import sys, os
import numpy as np
from scipy.ndimage import gaussian_filter, gaussian_filter1d, map_coordinates
from PIL import Image

OUT = sys.argv[1] if len(sys.argv) > 1 else os.path.join(os.path.dirname(os.path.abspath(__file__)), 'tex')
os.makedirs(OUT, exist_ok=True)
W = 2048

def hexc(h): return np.array([int(h[i:i + 2], 16) / 255 for i in (0, 2, 4)], np.float32)
def noise(rng, h, w, sx, sy, wrap_y=False):
    """Smooth noise, unit variance, tiling in x. sx along the grain, sy across, in pixels."""
    n = rng.standard_normal((h, w)).astype(np.float32)
    n = gaussian_filter1d(n, sx, axis=1, mode='wrap', truncate=3)
    n = gaussian_filter1d(n, sy, axis=0, mode='wrap' if wrap_y else 'reflect', truncate=3)
    n -= n.mean(); return n / (n.std() + 1e-9)
def smooth(a, b, x):
    t = np.clip((x - a) / (b - a), 0, 1); return t * t * (3 - 2 * t)
def mix(a, b, t): return a + (b - a) * (t[..., None] if np.ndim(t) == 2 else t)
def ramp(v, stops):
    """v in 0..1 through colour stops [(pos, hex)]."""
    pos = [p for p, _ in stops]; cols = np.stack([hexc(c) for _, c in stops])
    return np.stack([np.interp(v, pos, cols[:, k]) for k in range(3)], -1).astype(np.float32)

def wood(seed, h, stops, bands=5.0, knots=1, contrast=1.0, cracks=3, edge=1.0, figure=1.0, polish=False):
    """Painterly wood: grain contours round knots, soft-stepped tones, fibre streaks, lit edges."""
    rng = np.random.default_rng(seed)
    y, x = np.mgrid[0:h, 0:W].astype(np.float32)
    v = y / h
    bend = noise(rng, h, W, 190, h * .55) * .55 + noise(rng, h, W, 60, h * .25) * .16
    f = v * bands + bend * figure
    dark = np.zeros((h, W), np.float32)
    for _ in range(knots):
        kx, ky, r = rng.uniform(0, W), rng.uniform(.25, .75) * h, rng.uniform(.07, .13) * h
        dx = (x - kx + W / 2) % W - W / 2
        d = np.sqrt((dx / 2.0) ** 2 + (y - ky) ** 2)
        f += 1.9 * np.exp(-(d / (r * 2.6)) ** 2) * np.sign(y - ky) * (1 - np.exp(-(np.abs(y - ky) / (r * .9)) ** 2)) + 1.1 * np.exp(-(d / (r * 1.5)) ** 2)
        dark += .42 * smooth(r * 1.0, r * .30, d)
    g = .5 + .5 * np.sin(2 * np.pi * f)
    g = g ** 1.5                                       # wide light bands, narrow dark lines
    line = smooth(.86, 1.0, .5 + .5 * np.sin(2 * np.pi * f * 1.0 + 2.6 + .5 * bend))
    fine = noise(rng, h, W, 70, .75) * .6 + noise(rng, h, W, 22, .6) * .4
    tone = .56 + .20 * contrast * (.55 - g) - .20 * contrast * line + .055 * fine * contrast + .06 * noise(rng, h, W, 260, h * .3)
    # soft steps read as brush strokes
    steps = 7
    q = tone * steps; k = np.floor(q); tone = tone * .45 + .55 * (k + smooth(.32, .68, q - k)) / steps
    for _ in range(cracks):
        cx, cy, L = rng.uniform(0, W), rng.uniform(.12, .88) * h, rng.uniform(90, 330)
        dx = (x - cx + W / 2) % W - W / 2
        path = cy + 2.2 * np.sin(dx / 37 + cx) + 1.4 * np.sin(dx / 13)
        t = np.clip(1 - np.abs(dx) / L, 0, 1)
        tone -= .34 * np.exp(-((y - path) / (.55 + 1.0 * t)) ** 2) * smooth(0, .3, t)
        tone += .12 * np.exp(-((y - path - 2.4) / 1.1) ** 2) * smooth(0, .3, t)
    tone -= dark * .5
    # worn light edge, then a dark line just inside it
    e = np.minimum(y, h - 1 - y) / h
    wob = noise(rng, h, W, 40, h) * .006
    tone += edge * (.17 * np.exp(-((e - .012 + wob) / .016) ** 2) - .10 * np.exp(-((e - .055 + wob) / .022) ** 2))
    col = ramp(np.clip(tone, 0, 1), stops)
    # hue drift, warmer and cooler patches
    d1 = noise(rng, h, W, 150, h * .4)
    col *= 1 + np.stack([.030 * d1, .006 * d1, -.040 * d1], -1)
    if polish: col = mix(col, col * 1.18 + .02, smooth(.4, 1.6, noise(rng, h, W, 120, h * .16)) * .5)
    return col

def paint(seed, h, stops, under, chips=.5, edge=1.0):
    """Brushed ship's paint with wood showing through at the worn edges."""
    rng = np.random.default_rng(seed)
    y, x = np.mgrid[0:h, 0:W].astype(np.float32)
    tone = .55 + .07 * noise(rng, h, W, 90, 1.6) + .06 * noise(rng, h, W, 240, h * .3) + .03 * noise(rng, h, W, 14, 1.0)
    q = tone * 8; k = np.floor(q); tone = tone * .5 + .5 * (k + smooth(.3, .7, q - k)) / 8
    e = np.minimum(y, h - 1 - y) / h
    tone += edge * (.13 * np.exp(-((e - .02) / .02) ** 2) - .07 * np.exp(-((e - .07) / .03) ** 2))
    col = ramp(np.clip(tone, 0, 1), stops)
    n = noise(rng, h, W, 13, 3.0) + .7 * noise(rng, h, W, 46, 7)
    lim = 2.55 - chips * 1.5 * np.exp(-(e / .05) ** 2) - .25 * chips
    m = smooth(lim, lim + .12, n)
    w = wood(seed + 50, h, under, edge=.4)
    rim = smooth(lim - .20, lim - .02, n) * (1 - m)
    col = mix(col, col * 1.22 + .03, rim * .7)
    return mix(col, w * .92, m)

def rope(seed, h):
    rng = np.random.default_rng(seed)
    y, x = np.mgrid[0:h, 0:W].astype(np.float32)
    v = y / h
    period = 64.0                                       # three strands per 64 px lay
    s = (x / period - v * 1.0) % 1.0
    bulge = np.sin(np.pi * s)
    fib = noise(rng, h, W, 1.2, 1.2) * .5 + np.sin(2 * np.pi * ((x + y * 2.0) / 9.0)) * .35
    tone = .22 + .62 * bulge ** .8 + .05 * fib
    return ramp(np.clip(tone, 0, 1), [(0, '4A3420'), (.3, '8A6A43'), (.6, 'C6A673'), (.85, 'E6CC9C'), (1, 'F6E6C2')])

def mould(seed, h):
    """Gilded gadroon: a run of slanted lobes with bright rims."""
    y, x = np.mgrid[0:h, 0:W].astype(np.float32)
    v = y / h; period = 64.0
    s = (x / period + .55 * np.sin(np.pi * (v - .5))) % 1.0
    lobe = np.sin(np.pi * s) ** .7 * np.sin(np.pi * np.clip(v * 1.0, 0, 1)) ** .45
    hi = np.exp(-((s - .36) / .10) ** 2) * np.exp(-((v - .34) / .16) ** 2)
    tone = .16 + .62 * lobe + .34 * hi
    band = np.maximum(smooth(.10, .05, v), smooth(.90, .95, v))
    tone = tone * (1 - band) + band * .78
    line = np.exp(-((v - .115) / .02) ** 2) + np.exp(-((v - .885) / .02) ** 2)
    tone -= .5 * line
    return ramp(np.clip(tone, 0, 1), [(0, '4A2A0C'), (.25, '8C5A1C'), (.5, 'C8963C'), (.75, 'F0C765'), (1, 'FFF0B8')])

def brass(seed, h):
    rng = np.random.default_rng(seed)
    tone = .60 + .05 * noise(rng, h, W, 120, 2) + .05 * noise(rng, h, W, 30, 10) - .10 * smooth(1.0, 2.6, noise(rng, h, W, 18, 9))
    return ramp(np.clip(tone, 0, 1), [(0, '6A4316'), (.35, 'B07E32'), (.6, 'DDAE57'), (.85, 'F2CE82'), (1, 'FFE9B4')])

def iron(seed, h):
    rng = np.random.default_rng(seed)
    tone = .5 + .13 * noise(rng, h, W, 7, 6) + .06 * noise(rng, h, W, 60, 3)
    return ramp(np.clip(tone, 0, 1), [(0, '1E2126'), (.4, '3A3E47'), (.65, '565B66'), (1, '8D93A0')])

def canvas(seed, h):
    rng = np.random.default_rng(seed)
    y, x = np.mgrid[0:h, 0:W].astype(np.float32)
    tone = .72 + .05 * noise(rng, h, W, 90, 30) + .03 * noise(rng, h, W, 1.0, 5) + .03 * noise(rng, h, W, 5, 1.0)
    return ramp(np.clip(tone, 0, 1), [(0, 'A48D66'), (.5, 'DECBA0'), (.75, 'F3E6C6'), (1, 'FFF9E6')])

def leather(seed, h):
    rng = np.random.default_rng(seed)
    y, x = np.mgrid[0:h, 0:W].astype(np.float32)
    tone = .48 + .10 * noise(rng, h, W, 5, 4) + .07 * noise(rng, h, W, 50, 14)
    e = np.minimum(y, h - 1 - y)
    stitch = np.exp(-((e - 9) / 1.6) ** 2) * ((x % 22) < 14)
    c = ramp(np.clip(tone, 0, 1), [(0, '2C130C'), (.45, '6B3722'), (.75, '95553A'), (1, 'C48660')])
    return mix(c, np.broadcast_to(hexc('E2C38C'), c.shape), stitch * .75)

def paper(seed, h):
    rng = np.random.default_rng(seed)
    y, x = np.mgrid[0:h, 0:W].astype(np.float32)
    tone = .72 + .05 * noise(rng, h, W, 40, 8) - .16 * (np.sin(y * 2 * np.pi / 4.0) > .55) * (.6 + .4 * np.sin(x / 40))
    return ramp(np.clip(tone, 0, 1), [(0, 'A8875A'), (.5, 'DCC394'), (.8, 'F3E4C2'), (1, 'FFF8E6')])

PL = [(0, '3E2615'), (.22, '7A5030'), (.42, 'A87448'), (.60, 'C9955F'), (.78, 'DFB27A'), (1, 'F6D9A4')]
def shift(stops, mul, add=(0, 0, 0)):
    out = []
    for p, c in stops:
        v = np.clip(hexc(c) * np.array(mul) + np.array(add), 0, 1); out.append((p, ''.join('%02X' % int(round(a * 255)) for a in v)))
    return out
BM = [(0, '26140C'), (.25, '53311C'), (.45, '7A4C2C'), (.62, '996640'), (.80, 'B98455'), (1, 'DDB07C')]
MH = [(0, '2A0E08'), (.25, '58241375'[:6]), (.45, '82381F'), (.62, 'A3502C'), (.80, 'C47444'), (1, 'EBAE78')]
NV = [(0, '0A1E30'), (.35, '123450'), (.55, '1B4A6C'), (.75, '2A628A'), (1, '5C98BC')]
CR = [(0, '9C8258'), (.35, 'CDB68A'), (.6, 'E8D7B1'), (.8, 'F5E9CC'), (1, 'FFFAEA')]

def trim():
    s = np.zeros((2048, W, 3), np.float32)
    rows = [(0, 128, lambda: wood(11, 128, PL, 4.5, 1)), (128, 256, lambda: wood(12, 128, shift(PL, (.96, .93, .90)), 6, 2)),
            (256, 384, lambda: wood(13, 128, shift(PL, (1.03, 1.03, 1.0)), 3.6, 1, .9)), (384, 512, lambda: wood(14, 128, shift(PL, (.92, .90, .90)), 5.2, 2, 1.1)),
            (512, 640, lambda: wood(21, 128, BM, 4.2, 1, 1.05)), (640, 768, lambda: wood(22, 128, shift(BM, (.92, .90, .90)), 5.5, 2, 1.1)), (768, 896, lambda: wood(23, 128, shift(BM, (.84, .82, .84)), 4.8, 1, 1.1)),
            (896, 1024, lambda: paint(31, 128, NV, BM, .55)), (1024, 1152, lambda: paint(32, 128, CR, BM, .40)),
            (1152, 1280, lambda: wood(41, 128, MH, 3.2, 0, .85, 1, .8, 1.1, True)),
            (1280, 1344, lambda: brass(51, 64)), (1344, 1408, lambda: mould(52, 64)), (1408, 1472, lambda: rope(53, 64)), (1472, 1536, lambda: iron(54, 64)),
            (1536, 1792, lambda: canvas(55, 256)), (1792, 1856, lambda: leather(56, 64)), (1856, 1920, lambda: paper(57, 64)),
            (1920, 1984, lambda: np.full((64, W, 3), .93, np.float32)), (1984, 2048, lambda: np.full((64, W, 3), 1, np.float32) * hexc('2A1C14'))]
    for a, b, f in rows: s[a:b] = f()
    return np.clip(s, 0, 1)

def matcaps():
    """Two painted spheres: polished brass and dark iron/glass, looked up by view-space normal."""
    n = 256
    y, x = np.mgrid[0:n, 0:n].astype(np.float32)
    u, v = (x + .5) / n * 2 - 1, 1 - (y + .5) / n * 2
    r = np.sqrt(u * u + v * v); z = np.sqrt(np.clip(1 - r * r, 0, 1))
    out = np.zeros((n, n * 2, 3), np.float32)
    # brass: warm sky above, dark horizon band, light bounced off the deck below
    t = v + .10 * np.sin(u * 2.4)
    tone = np.interp(t, [-1, -.62, -.28, -.08, .02, .14, .34, .56, .80, 1], [.36, .58, .40, .12, .10, .42, .60, .86, .70, .46])
    c = ramp(tone, [(0, '241206'), (.18, '573414'), (.4, '9A6B2A'), (.6, 'CF9E4C'), (.8, 'F6D28A'), (1, 'FFF8DC')])
    for (hx, hy, s, k) in ((.36, .50, .17, 1.0), (-.52, .30, .10, .45), (.10, -.72, .16, .30)):
        c = mix(c, np.broadcast_to(hexc('FFFBE6'), c.shape), np.clip(k * np.exp(-(((u - hx) / s) ** 2 + ((v - hy) / s) ** 2)), 0, 1))
    c = mix(c, c * np.array([1.12, .92, .72], np.float32), smooth(.72, 1.0, r) * .8)
    out[:, :n] = c
    tone = np.interp(v + .06 * np.sin(u * 3), [-1, -.5, -.08, .02, .2, .6, 1], [.30, .34, .12, .10, .34, .62, .78])
    c = ramp(tone, [(0, '0A0F16'), (.2, '1C2733'), (.45, '46566A'), (.7, '8AA3B8'), (1, 'E8F4FF')])
    c = mix(c, np.broadcast_to(hexc('FFFFFF'), c.shape), np.exp(-(((u - .36) / .13) ** 2 + ((v - .5) / .13) ** 2)))
    out[:, n:] = c
    return np.clip(out, 0, 1)

def water():
    """Tiling 512 px: RG wave slope, B foam web, A sparkle noise."""
    n = 512; rng = np.random.default_rng(9)
    def fft_noise(lo, hi, seed):
        r = np.random.default_rng(seed); f = np.fft.fft2(r.standard_normal((n, n)))
        k = np.hypot(np.fft.fftfreq(n)[:, None] * n, np.fft.fftfreq(n)[None] * n)
        f *= np.exp(-((np.log(k + 1e-6) - np.log((lo * hi) ** .5)) / (np.log(hi / lo) / 2)) ** 2)
        a = np.real(np.fft.ifft2(f)); return (a - a.mean()) / a.std()
    h = fft_noise(2.5, 7, 1) + .42 * fft_noise(7, 17, 2) + .10 * fft_noise(18, 40, 3)
    h = gaussian_filter(-np.abs(h) ** 1.1 * 1.0 + .45 * h, 2.2, mode='wrap')                 # peaked crests
    gx = (np.roll(h, -1, 1) - np.roll(h, 1, 1)); gy = (np.roll(h, -1, 0) - np.roll(h, 1, 0))
    s = 3.2 * np.sqrt((gx ** 2 + gy ** 2).mean())
    # foam: edges between scattered cells, like the web left on the sea
    pts = []
    while len(pts) < 150:                                   # no two cells too close, or their border turns into a blot
        p = rng.uniform(0, n, 2)
        if all(np.hypot(*((p - q + n / 2) % n - n / 2)) > 27 for q in pts): pts.append(p)
    y, x = np.mgrid[0:n, 0:n].astype(np.float32)
    warpx, warpy = fft_noise(4, 14, 5) * 7, fft_noise(4, 14, 6) * 7
    d1 = np.full((n, n), 1e9, np.float32); d2 = d1.copy()
    for px, py in pts:
        dx = (x + warpx - px + n / 2) % n - n / 2; dy = (y + warpy - py + n / 2) % n - n / 2
        d = np.hypot(dx, dy); m = d < d1
        d2 = np.where(m, d1, np.minimum(d2, d)); d1 = np.where(m, d, d1)
    web = np.exp(-((d2 - d1) / 3.4) ** 2)
    blot = smooth(-.2, 1.4, fft_noise(3, 10, 7))
    foam = np.clip(web * (.35 + .9 * blot) + .55 * smooth(1.0, 2.2, fft_noise(8, 30, 8)), 0, 1)
    spark = np.clip(.5 + .5 * fft_noise(40, 120, 10) / 2.2, 0, 1)
    return np.stack([np.clip(.5 - gx / s * .5, 0, 1), np.clip(.5 - gy / s * .5, 0, 1), foam, spark], -1)

def save(name, a): Image.fromarray((np.clip(a, 0, 1) * 255 + .5).astype(np.uint8)).save(os.path.join(OUT, name))
if __name__ == '__main__':
    what = sys.argv[2:] or ['trim', 'matcap', 'water']
    if 'trim' in what: save('trim.png', trim())
    if 'matcap' in what: save('matcap.png', matcaps())
    if 'water' in what: save('water.png', water())
    print('saved', what)
