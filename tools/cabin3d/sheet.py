"""Contact sheet: python sheet.py out.png cols cell_w a.png b.png ..."""
import sys
from PIL import Image, ImageDraw
out, cols, cw = sys.argv[1], int(sys.argv[2]), int(sys.argv[3])
ims = []
for p in sys.argv[4:]:
    im = Image.open(p).convert('RGB'); im = im.resize((cw, round(im.height * cw / im.width)), Image.LANCZOS)
    ImageDraw.Draw(im).text((6, 4), p.replace('\\', '/').split('/')[-1][:-4], fill=(255, 0, 90)); ims.append(im)
rows = [ims[i:i + cols] for i in range(0, len(ims), cols)]
H = sum(max(i.height for i in r) for r in rows)
s = Image.new('RGB', (cols * cw, H)); y = 0
for r in rows:
    for k, im in enumerate(r): s.paste(im, (k * cw, y))
    y += max(i.height for i in r)
s.save(out)
