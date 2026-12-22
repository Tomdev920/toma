from PIL import Image, ImageDraw
import os

src = Image.open('/downloads/image-b8dc1ab8.jpg').convert('RGB')
W, H = src.size
CROP = (int(W * 0.27), 0, W, H)
crop = src.crop(CROP)
cw, ch = crop.size


def alpha_for(p):
    r, g, b = p
    d = (g - r) - 9
    if b < 118 or g < 148 or d <= 0:
        return 255
    if d >= 18:
        return 0
    t = 1.0 - d / 18.0
    return int(255 * (t * t * (3 - 2 * t)))


def make_fg(size):
    target_h = size * 68.0 / 108.0
    scale = target_h / ch
    aw = int(round(cw * scale))
    ah = int(round(ch * scale))
    art = crop.resize((aw, ah), Image.LANCZOS).convert('RGBA')
    ap = art.load()
    band = aw * 0.16
    for y in range(ah):
        for x in range(aw):
            r, g, b, _ = ap[x, y]
            edge = min(x, y, aw - 1 - x, ah - 1 - y)
            mn = min(r, g, b); mx = max(r, g, b)
            if edge < band and mn > 185 and (mx - mn) < 24:
                # the JPEG's own rounded-corner white: paint it as the mint background
                ap[x, y] = (208, 243, 215, 255)
                continue
            ap[x, y] = (r, g, b, alpha_for((r, g, b)))
    canvas = Image.new('RGBA', (size, size), (0, 0, 0, 0))
    ox = int(round(size * 89.0 / 108.0 - aw))
    oy = int(round(size * 19.0 / 108.0))
    canvas.paste(art, (ox, oy), art)
    return canvas


def make_bg(size):
    im = Image.new('RGB', (size, size))
    d = ImageDraw.Draw(im)
    top = (208, 243, 215)
    bot = (188, 236, 200)
    for y in range(size):
        t = y / size
        d.line([(0, y), (size, y)], fill=tuple(int(top[i] * (1 - t) + bot[i] * t) for i in range(3)))
    return im


def make_mono(size):
    fg = make_fg(size)
    a = fg.getchannel('A')
    w = Image.new('RGBA', (size, size), (255, 255, 255, 0))
    w.putalpha(a)
    return w


for d, mult in {'mdpi': 1, 'hdpi': 1.5, 'xhdpi': 2, 'xxhdpi': 3, 'xxxhdpi': 4}.items():
    s = int(108 * mult)
    os.makedirs('app/src/main/res/mipmap-' + d, exist_ok=True)
    make_bg(s).save('app/src/main/res/mipmap-%s/ic_launcher_background.png' % d)
    make_fg(s).save('app/src/main/res/mipmap-%s/ic_launcher_foreground.png' % d)
    make_mono(s).save('app/src/main/res/mipmap-%s/ic_launcher_monochrome.png' % d)

size = 432
comp = make_bg(size).convert('RGBA')
comp.alpha_composite(make_fg(size))
masks = {}
m = Image.new('L', (size, size), 0)
ImageDraw.Draw(m).ellipse([0, 0, size - 1, size - 1], fill=255)
masks['circle'] = m
m = Image.new('L', (size, size), 0)
ImageDraw.Draw(m).rounded_rectangle([0, 0, size - 1, size - 1], radius=int(size * 0.22), fill=255)
masks['squircle'] = m
m = Image.new('L', (size, size), 0)
ImageDraw.Draw(m).rounded_rectangle([0, 0, size - 1, size - 1], radius=int(size * 0.10), fill=255)
masks['rsquare'] = m

big = Image.new('RGB', (size * 3 + 40, size), (245, 245, 245))
for i, (n, m) in enumerate(masks.items()):
    c = comp.copy()
    c.putalpha(m)
    big.paste(c, (10 + i * (size + 10), 10), c)
big.save('/workspace/tomchat/preview/icon-big.png')

small = comp.resize((48, 48), Image.LANCZOS)
strip = Image.new('RGB', (48 * 3 + 40, 48), (245, 245, 245))
for i, (n, m) in enumerate(masks.items()):
    c = small.copy()
    c.putalpha(m.resize((48, 48), Image.LANCZOS))
    strip.paste(c, (10 + i * 58, 0), c)
strip.resize((strip.width * 4, strip.height * 4), Image.NEAREST).save('/workspace/tomchat/preview/icon-48.png')
print('done')
