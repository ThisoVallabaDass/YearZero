"""Compresses the deck's textures for the phone: ETC2 colour, EAC channels, full mip chains, KTX files.
Every OpenGL ES 3 device can read these directly. python pack_tex.py sheet|sun|sky|clouds|isles outdir"""
import sys, os, struct, time
import numpy as np
from PIL import Image
HERE = os.path.dirname(os.path.abspath(__file__)); TEX = os.path.join(HERE, 'tex')
R11, RG11, SRGB_ETC2, RGBA_ETC2 = 0x9270, 0x9272, 0x9275, 0x9278
F = np.float32

# ------------------------------------------------------------------ blocks (pixel order: down each column)
def blocks(img):
    h, w = img.shape[:2]; H, W = max(4, (h + 3) // 4 * 4), max(4, (w + 3) // 4 * 4)
    if (H, W) != (h, w): img = np.pad(img, ((0, H - h), (0, W - w)) + ((0, 0),) * (img.ndim - 2), mode='edge')
    c = img.shape[2]
    return img.reshape(H // 4, 4, W // 4, 4, c).transpose(0, 2, 3, 1, 4).reshape(-1, 16, c)

# ------------------------------------------------------------------ ETC2 colour
AB = np.array([(2, 8), (5, 17), (9, 29), (13, 42), (18, 60), (24, 80), (33, 106), (47, 183)], F)
MODS = np.stack([AB[:, 0], AB[:, 1], -AB[:, 0], -AB[:, 1]], 1)
IDX = np.arange(16)
HALVES = [(IDX[:8], IDX[8:]), (IDX[(IDX % 4) < 2], IDX[(IDX % 4) >= 2])]
def ex5(q): return ((q << 3) | (q >> 2)).astype(F)
def ex4(q): return ((q << 4) | q).astype(F)
def fit(P, base):
    """Best table and selectors for 8 pixels around a base colour."""
    d = P - base[:, None]; m = d.mean(-1); rest = (d * d).sum((-1, -2)) - 3 * (m * m).sum(-1)
    best = np.full(len(P), 1e30, F); tab = np.zeros(len(P), np.int64); sel = np.zeros((len(P), 8), np.int64)
    for t in range(8):
        q = np.abs(m[..., None] - MODS[t]); s = q.argmin(-1); e = 3 * (np.take_along_axis(q, s[..., None], -1)[..., 0] ** 2).sum(-1)
        k = e < best; best[k] = e[k]; tab[k] = t; sel[k] = s[k]
    return best + rest, tab, sel
def half(P, bits, rounds=2):
    top = 31 if bits == 5 else 15; ex = ex5 if bits == 5 else ex4
    q = np.clip(np.round(P.mean(1) * top / 255), 0, top).astype(np.int64); err, tab, sel = fit(P, ex(q))
    for _ in range(rounds - 1):
        want = (P - MODS[tab[:, None], sel][..., None]).mean(1); q2 = np.clip(np.round(want * top / 255), 0, top).astype(np.int64)
        e2, t2, s2 = fit(P, ex(q2)); k = e2 < err; err[k], tab[k], sel[k], q[k] = e2[k], t2[k], s2[k], q2[k]
    return err, q, tab, sel
X, Y = IDX // 4, IDX % 4
A = np.stack([1 - X / 4 - Y / 4, X / 4, Y / 4], 1); PINV = np.linalg.pinv(A).astype(F)
def planar(P):
    ohv = np.einsum('kp,npc->nkc', PINV, P); top = np.array([63, 127, 63], F)
    q = np.clip(np.round(ohv * top / 255), 0, top).astype(np.int64)
    e = np.stack([(q[..., 0] << 2) | (q[..., 0] >> 4), (q[..., 1] << 1) | (q[..., 1] >> 6), (q[..., 2] << 2) | (q[..., 2] >> 4)], -1)
    O, H, V = e[:, None, 0], e[:, None, 1], e[:, None, 2]
    c = np.clip((X[None, :, None] * (H - O) + Y[None, :, None] * (V - O) + 4 * O + 2) >> 2, 0, 255)
    return ((c - P) ** 2).sum((-1, -2)), q
def etc2(P):
    """(n, 16, 3) floats 0..255 -> n big-endian 64-bit words."""
    n = len(P); best = np.full(n, 1e30, F); word = np.zeros(n, np.uint64); u = lambda a: a.astype(np.uint64)
    def take(err, w):
        nonlocal best
        k = err < best; best[k] = err[k]; word[k] = w[k]
    for flip, (ia, ib) in enumerate(HALVES):
        a, b = P[:, ia], P[:, ib]
        def low(sa, sb):
            w = np.zeros(n, np.uint64)
            for idx, s in ((ia, sa), (ib, sb)):
                for k, i in enumerate(idx): w |= (u(s[:, k] >> 1) << np.uint64(i + 16)) | (u(s[:, k] & 1) << np.uint64(i))
            return w
        ea, qa, ta, sa = half(a, 5); eb, qb, tb, sb = half(b, 5); dq = qb - qa; ok = ((dq >= -4) & (dq <= 3)).all(-1)
        w = low(sa, sb) | u(ta) << np.uint64(37) | u(tb) << np.uint64(34) | np.uint64(1) << np.uint64(33) | np.uint64(flip) << np.uint64(32)
        for c, sh in enumerate((59, 51, 43)): w |= u(qa[:, c]) << np.uint64(sh) | u(dq[:, c] & 7) << np.uint64(sh - 3)
        take(np.where(ok, ea + eb, 1e30), w)
        ea, qa, ta, sa = half(a, 4); eb, qb, tb, sb = half(b, 4)
        w = low(sa, sb) | u(ta) << np.uint64(37) | u(tb) << np.uint64(34) | np.uint64(flip) << np.uint64(32)
        for c, sh in enumerate((60, 52, 44)): w |= u(qa[:, c]) << np.uint64(sh) | u(qb[:, c]) << np.uint64(sh - 4)
        take(ea + eb, w)
    e, q = planar(P); O, H, V = q[:, 0], q[:, 1], q[:, 2]
    f = lambda v, sh: u(v) << np.uint64(sh)
    RO, GO, BO = O[:, 0], O[:, 1], O[:, 2]
    w = f(RO, 57) | f((RO >> 5) ^ 1, 63) | f(GO >> 6, 56) | f(GO & 63, 49) | f(((GO >> 5) & 1) ^ 1, 55) | f(BO >> 5, 48) | f((BO >> 3) & 3, 43) | f(BO & 7, 39)
    ab, cd = (BO >> 3) & 3, (BO >> 1) & 3; over = (ab + cd >= 4).astype(np.int64)          # blue has to overflow: that is what marks a planar block
    w |= f(over * 7, 45) | f(1 - over, 42) | f(H[:, 0] >> 1, 34) | np.uint64(1) << np.uint64(33) | f(H[:, 0] & 1, 32)
    w |= f(H[:, 1], 25) | f(H[:, 2], 19) | f(V[:, 0], 13) | f(V[:, 1], 6) | f(V[:, 2], 0)
    take(e, w)
    return word, best

# ------------------------------------------------------------------ EAC single channel
T = np.array([[-3, -6, -9, -15, 2, 5, 8, 14], [-3, -7, -10, -13, 2, 6, 9, 12], [-2, -5, -8, -13, 1, 4, 7, 12], [-2, -4, -6, -13, 1, 3, 5, 12], [-3, -6, -8, -12, 2, 5, 7, 11], [-3, -7, -9, -11, 2, 6, 8, 10],
              [-4, -7, -8, -11, 3, 6, 7, 10], [-3, -5, -8, -11, 2, 4, 7, 10], [-2, -6, -8, -10, 1, 5, 7, 9], [-2, -5, -8, -10, 1, 4, 7, 9], [-2, -4, -8, -10, 1, 3, 7, 9], [-2, -5, -7, -10, 1, 4, 6, 9],
              [-3, -4, -7, -10, 2, 3, 6, 9], [-1, -2, -3, -10, 0, 1, 2, 9], [-4, -6, -8, -9, 3, 5, 7, 8], [-3, -5, -7, -9, 2, 4, 6, 8]], F)
def eac(P, wide):
    """(n, 16) floats 0..1 -> words. wide: 11-bit channel, else 8-bit alpha."""
    top, step, half_ = (2047, 8, 4) if wide else (255, 1, 0)
    p = P * top; lo, hi = p.min(1), p.max(1); n = len(P)
    best = np.full(n, 1e30, F); word = np.zeros(n, np.uint64); u = lambda a: a.astype(np.uint64)
    flat = (hi - lo) < (1.0 if wide else .5)
    for t in range(16):
        a, b = T[t].min(), T[t].max(); m0 = (hi - lo) / ((b - a) * step)
        for m in {0: (np.floor(m0), np.ceil(m0))}[0]:
            m = np.clip(m, 1, 15); base0 = ((lo + hi) / 2 - (a + b) / 2 * m * step - half_) / step
            for bs in (np.floor(base0), np.ceil(base0)):
                bs = np.clip(bs, 0, 255); v = np.clip(bs[:, None] * step + half_ + T[t][None] * (m * step)[:, None], 0, top)
                q = np.abs(p[:, :, None] - v[:, None, :]); s = q.argmin(-1); e = (np.take_along_axis(q, s[..., None], -1)[..., 0] ** 2).sum(-1)
                k = e < best
                if not k.any(): continue
                w = u(bs) << np.uint64(56) | u(m) << np.uint64(52) | np.uint64(t) << np.uint64(48)
                for i in range(16): w |= u(s[:, i]) << np.uint64(45 - 3 * i)
                best[k] = e[k]; word[k] = w[k]
    return word, best / (top * top) * 65025

def by_chunk(fn, P, size=16384):
    out = [fn(P[i:i + size]) for i in range(0, len(P), size)]
    return np.concatenate([o[0] for o in out]), float(sum(o[1].sum() for o in out))
be = lambda w: w.astype('>u8').tobytes()
def mix2(*w): return np.stack(w, 1).astype('>u8').tobytes()          # np.stack returns native byte order, so convert last

def shrink(a, linear=False):
    h, w = a.shape[:2]; a = a[:h // 2 * 2 or 1, :w // 2 * 2 or 1]
    if h > 1: a = (a[0::2] + a[1::2]) / 2
    if w > 1: a = (a[:, 0::2] + a[:, 1::2]) / 2
    return a
def to_lin(c): return np.where(c <= .04045, c / 12.92, ((c + .055) / 1.055) ** 2.4)
def to_srgb(c): return np.where(c <= .0031308, c * 12.92, 1.055 * np.maximum(c, 1e-9) ** (1 / 2.4) - .055)
def chain(img, srgb=False):
    a = to_lin(img) if srgb else img; out = [img]
    while max(a.shape[:2]) > 1: a = shrink(a); out.append((to_srgb(a) if srgb else a).astype(F))
    return out

def ktx(path, fmt, base, w, h, layers, levels):
    with open(path, 'wb') as f:
        f.write(bytes([0xAB, 0x4B, 0x54, 0x58, 0x20, 0x31, 0x31, 0xBB, 0x0D, 0x0A, 0x1A, 0x0A]))
        f.write(struct.pack('<13I', 0x04030201, 0, 1, 0, fmt, base, w, h, 0, layers, 1, len(levels), 0))
        for d in levels: f.write(struct.pack('<I', len(d))); f.write(d); f.write(b'\0' * (-len(d) % 4))
def load(n): return np.asarray(Image.open(os.path.join(TEX, n + '.png'))).astype(F) / 255
def psnr(err, count): return 10 * np.log10(65025 / max(err / count, 1e-9))

if __name__ == '__main__':
    what, out = sys.argv[1], sys.argv[2]; os.makedirs(out, exist_ok=True); t0 = time.time(); path = os.path.join(out, f'{what}.ktx')
    if what == 'sheet':
        imgs = [chain(load(n)[..., :3], True) for n in ('trim', 'pics')]; lv = []; q = []
        for k in range(len(imgs[0])):
            d = b''
            for im in imgs:
                w, e = by_chunk(etc2, blocks(im[k] * 255)); d += be(w)
                if k == 0: q.append(psnr(e, im[k].size))
            lv.append(d)
        ktx(path, SRGB_ETC2, 0x1907, 2048, 2048, 2, lv); note = 'PSNR ' + ' '.join('%.1f' % x for x in q)
    elif what == 'pics':
        im = chain(load('pics')[..., :3], True); lv = []
        for k, a in enumerate(im):
            w, e = by_chunk(etc2, blocks(a * 255)); lv.append(be(w))
            if k == 0: note = 'PSNR %.1f' % psnr(e, a.size)
        ktx(path, SRGB_ETC2, 0x1907, 2048, 2048, 0, lv)
    elif what in ('sun', 'dusk'):
        a = load('light' if what == 'sun' else 'dusk'); im = chain(a[..., :1] if a.ndim == 3 else a[..., None]); lv = []
        for k, a in enumerate(im):
            w, e = by_chunk(lambda P: eac(P[..., 0], True), blocks(a)); lv.append(be(w))
            if k == 0: note = 'PSNR %.1f' % psnr(e, a.size)
        ktx(path, R11, 0x1903, im[0].shape[1], im[0].shape[0], 0, lv)
    elif what == 'sky':
        a = load('light')[..., 1:3]; im = chain(shrink(a)); lv = []
        for k, a in enumerate(im):
            B = blocks(a); w0, e0 = by_chunk(lambda P: eac(P[..., 0], True), B); w1, e1 = by_chunk(lambda P: eac(P[..., 1], True), B); lv.append(mix2(w0, w1))
            if k == 0: note = 'PSNR %.1f' % psnr(e0 + e1, a.size)
        ktx(path, RG11, 0x8227, 1024, 1024, 0, lv)
    else:
        a = Image.open(os.path.join(TEX, what + '.png')); size = {'clouds': (1536, 960), 'isles': (1024, 1536)}[what]
        if a.size != size: a = a.resize(size, Image.LANCZOS)
        im = chain(np.asarray(a).astype(F) / 255); lv = []
        for k, a in enumerate(im):
            B = blocks(a); wa, ea = by_chunk(lambda P: eac(P[..., 3], False), B); wc, ec = by_chunk(etc2, B[..., :3] * 255); lv.append(mix2(wa, wc))
            if k == 0: note = 'PSNR colour %.1f cover %.1f' % (psnr(ec, a[..., :3].size), psnr(ea, a[..., 3].size))
        ktx(path, RGBA_ETC2, 0x1908, size[0], size[1], 0, lv)
    print('%-7s %5.2f MB  %s  %.0fs' % (what, os.path.getsize(path) / 1e6, note, time.time() - t0))
