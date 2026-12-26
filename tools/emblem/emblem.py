"""YearZero's own mark, drawn from scratch.

A skull in a captain's tricorne, over crossed bones, inside a compass ring. The ring is the zero that the year is
counted from, the star on the hat and in the eye is the compass that keeps the course.

One set of shapes makes every picture of it:
  assets/deck/crest.png               the banner and the masthead flag
  drawable/ic_launcher_foreground.xml the app icon
  drawable/ic_stat_yearzero.xml       the status bar icon (white only)

Run from anywhere:  python tools/emblem/emblem.py [preview.png]
"""
import math
import sys
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[2] / "app" / "src" / "main"

BONE, SHADE = "#F6EBD2", "#D9C6A0"
INK = "#10202E"
SEA, DEEP = "#1F6F8F", "#154D68"
GOLD, BRASS = "#F0C063", "#B98432"


# ---------------------------------------------------------------- shapes: lists of (colour, [points]) in -1..1, y down

def curve(points, steps=10):
    """A closed smooth line through the points (Catmull-Rom)."""
    n, out = len(points), []
    for i in range(n):
        a, b, c, d = (points[(i + k) % n] for k in (-1, 0, 1, 2))
        for s in range(steps):
            t = s / steps
            out.append(tuple(.5 * (2 * b[k] + (c[k] - a[k]) * t + (2 * a[k] - 5 * b[k] + 4 * c[k] - d[k]) * t * t
                                   + (3 * b[k] - a[k] - 3 * c[k] + d[k]) * t ** 3) for k in (0, 1)))
    return out


def mirrored(half):
    """Adds the left half; [half] runs down the right side, starting and ending on the middle line."""
    return half + [(-x, y) for x, y in reversed(half[1:-1])]


def disc(x, y, rx, ry=None, tilt=0.0, n=48):
    ry = rx if ry is None else ry
    c, s = math.cos(tilt), math.sin(tilt)
    pts = [(rx * math.cos(2 * math.pi * i / n), ry * math.sin(2 * math.pi * i / n)) for i in range(n)]
    return [(x + c * u - s * v, y + s * u + c * v) for u, v in pts]


def star(x, y, r, points=4, waist=.27):
    out = []
    for i in range(points * 2):
        a = math.pi * i / points
        d = r if i % 2 == 0 else r * waist
        out.append((x + d * math.sin(a), y - d * math.cos(a)))
    return out


def ring(r, w, n=96):
    """A ring as one outline, cut open at the bottom by a hairline."""
    def at(d, i):
        a = math.pi / 2 + 2 * math.pi * i / n
        return (d * math.cos(a), d * math.sin(a))
    return [at(r + w / 2, i) for i in range(n + 1)] + [at(r - w / 2, i) for i in range(n, -1, -1)]


def bone(angle, reach, w):
    """A bone across the middle, knuckled at both ends."""
    c, s = math.cos(angle), math.sin(angle)
    turn = lambda p: (c * p[0] - s * p[1], s * p[0] + c * p[1])
    shaft = [turn(p) for p in ((-reach, -w), (reach, -w), (reach, w), (-reach, w))]
    ends = [[turn(q) for q in disc(sx * (reach + w * .35), sy * w * 1.25, w * 1.42)] for sx in (-1, 1) for sy in (-1, 1)]
    return [shaft] + ends


SKULL = curve(mirrored([(0, -.46), (.25, -.42), (.41, -.26), (.455, -.03), (.42, .13), (.325, .215), (.285, .30), (.27, .42), (.17, .49), (0, .505)]))
HAT = curve(mirrored([(0, -.80), (.17, -.77), (.30, -.62), (.46, -.52), (.70, -.50), (.60, -.32), (.36, -.22), (0, -.185)]))
CROWN = curve(mirrored([(0, -.735), (.14, -.71), (.25, -.575), (.42, -.455), (.61, -.44), (.53, -.35), (.33, -.275), (0, -.245)]))
EYES = [disc(s * .185, .015, .128, .118, s * .25) for s in (-1, 1)]
NOSE = curve([(0, .125), (.055, .215), (.02, .235), (0, .215), (-.02, .235), (-.055, .215)], 6)
TEETH = [[(x - .013, .345), (x + .013, .345), (x + .013, .475), (x - .013, .475)] for x in (-.135, -.045, .045, .135)]


def full():
    out = [(GOLD, ring(.90, .055)), (BRASS, ring(.835, .018))]
    out += [(GOLD, [(.90 * math.cos(a) + d * math.cos(a + b), .90 * math.sin(a) + d * math.sin(a + b))
                    for d, b in ((.085, 0), (.055, math.pi / 2), (.085, math.pi), (.055, -math.pi / 2))])
            for a in (math.pi * k / 4 for k in range(8))]
    ship = len(out)
    for a in (.62, math.pi - .62):
        out += [(BONE, p) for p in bone(a, .60, .062)]
    out += [(INK, [(x * 1.07, (y - .03) * 1.06 + .03) for x, y in SKULL]), (BONE, SKULL)]
    out += [(INK, e) for e in EYES] + [(GOLD, star(.185, .015, .098)), (INK, NOSE)] + [(INK, t) for t in TEETH]
    out += [(GOLD, HAT), (SEA, CROWN), (GOLD, star(0, -.475, .20)), (DEEP, disc(0, -.475, .036))]
    # The skull sits a little low, so that it looks centred under its hat.
    return out[:ship] + [(c, [(x, y + .09) for x, y in p]) for c, p in out[ship:]]


def silhouette():
    """White only, bold enough for 24 dp. Holes are left out of the drawing by drawing them as None."""
    big = lambda pts: [(x * 1.36, y * 1.36 + .2) for x, y in pts]
    return [("#FFFFFF", big(SKULL)), ("#FFFFFF", big(HAT)),
            (None, big(star(0, -.475, .17, waist=.4)))] + [(None, big(disc(s * .185, .035, .118))) for s in (-1, 1)]


# ---------------------------------------------------------------- pictures

def paint(shapes, size, background):
    k = 4
    img = Image.new("RGBA", (size * k, size * k), background)
    d = ImageDraw.Draw(img)
    for colour, pts in shapes:
        d.polygon([((x * .97 + 1) * size * k / 2, (y * .97 + 1) * size * k / 2) for x, y in pts], fill=colour or background)
    return img.resize((size, size), Image.LANCZOS)


def path(pts, size, scale):
    at = lambda p: f"{size / 2 + p[0] * scale:.2f},{size / 2 + p[1] * scale:.2f}"
    return "M" + "L".join(at(p) for p in pts) + "Z"


def vector(name, note, shapes, size, scale):
    body = "\n".join(f'    <path android:fillColor="{c}" android:pathData="{d}" />' for c, d in shapes)
    (ROOT / "res" / "drawable" / name).write_text(
        f'<?xml version="1.0" encoding="utf-8"?>\n<!-- {note} Made by tools/emblem/emblem.py; change it there. -->\n'
        f'<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
        f'    android:width="{size}dp"\n    android:height="{size}dp"\n'
        f'    android:viewportWidth="{size}"\n    android:viewportHeight="{size}">\n{body}\n</vector>\n', encoding="utf-8", newline="\n")


def main():
    # Clear pixels keep the cloth's colour, so the edges get no pale fringe when the picture is scaled down.
    paint(full(), 512, (16, 20, 30, 0)).save(ROOT / "assets" / "deck" / "crest.png", optimize=True)

    # The adaptive icon shows a circle of 66 of its 108 dp for certain.
    vector("ic_launcher_foreground.xml", "The YearZero mark: a skull in a captain's hat inside a compass ring.",
           [(c, path(p, 108, 32.5)) for c, p in full()], 108, 32.5)

    # Holes: one path, the holes wound with the even-odd rule. The hat overlaps the skull, so it is its own path.
    s = silhouette()
    holes = lambda i: path(s[i][1], 24, 11.4)
    rows = [path(s[0][1], 24, 11.4) + holes(3) + holes(4), path(s[1][1], 24, 11.4) + holes(2)]
    note = "Status bar icon: the YearZero skull in its captain's hat (white, tinted by the system)."
    vector("ic_stat_yearzero.xml", note, [('#FFFFFFFF" android:fillType="evenOdd', d) for d in rows], 24, 11.4)

    if len(sys.argv) > 1:
        sheet = Image.new("RGBA", (1180, 640), "#2B6B5B")
        big = paint(full(), 600, (16, 20, 30, 255))
        sheet.paste(big, (10, 20))
        for i, w in enumerate((256, 128, 64, 40)):
            sheet.alpha_composite(paint(full(), w, (16, 20, 30, 0)), (640 + (0, 270, 270, 350)[i], (20, 20, 170, 170)[i]))
        for i, w in enumerate((160, 72, 36)):
            sheet.alpha_composite(paint(silhouette(), w, (43, 107, 91, 255)), (640 + (0, 190, 290)[i], 350))
        sheet.save(sys.argv[1])


if __name__ == "__main__":
    main()
