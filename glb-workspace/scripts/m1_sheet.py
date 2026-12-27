"""Join per-variation renders into comparison sheets. m1_sheet.py DIR OUT CELL_H view [view...]"""
import sys
from PIL import Image, ImageDraw, ImageFont
D, out, h, *views = sys.argv[1:]; h = int(h); N = {'A': 'A  Cute Athletic', 'B': 'B  Agile Adventurer', 'C': 'C  Soft Fantasy Pet'}
import glob
dirs = {k: sorted(glob.glob(f'{D}/{k}*/'))[0] for k in N}; f = ImageFont.load_default(max(18, h // 24)); rows = []
for k in N:
    im = [Image.open(f'{dirs[k]}/{v}.png').convert('RGB') for v in views]; rows.append([i.resize((round(i.width * h / i.height), h), Image.LANCZOS) for i in im])
S = Image.new('RGB', (sum(i.width for i in rows[0]), h * 3)); d = ImageDraw.Draw(S)
for r, k in enumerate(N):
    x = 0
    for i in rows[r]: S.paste(i, (x, r * h)); x += i.width
    d.text((h // 40, r * h + h // 50), N[k], fill='white', font=f, stroke_width=2, stroke_fill=(30, 45, 60))
S.save(out, quality=92)
