#!/usr/bin/env python3
"""Loan Reminder logo: 3D-looking yellow calendar + rupee + bell dot,
dark road background with lane-line dashes. Generates launcher mipmaps,
adaptive-icon foreground, and in-app header logo."""
from PIL import Image, ImageDraw, ImageFont, ImageFilter, ImageChops
import os

ROOT = os.path.expanduser("~/workspace/loan-reminder-apk/app/src/main/res")
DARK = (18, 20, 26, 255)
DARK2 = (32, 36, 48, 255)
YELLOW = (247, 201, 72, 255)
YELLOW_D = (196, 148, 20, 255)
YELLOW_L = (255, 224, 130, 255)
WHITE = (255, 255, 255, 255)
RED = (235, 87, 87, 255)

FONT_CANDIDATES = [
    "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf",
    "/usr/share/fonts/truetype/noto/NotoSans-Bold.ttf",
]
FONT = next((f for f in FONT_CANDIDATES if os.path.exists(f)), None)


def draw_mark(size, with_bg=True):
    """Draw the logo at `size` px. Returns RGBA image."""
    S = 2048
    img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    u = S / 512.0

    if with_bg:
        # dark rounded-square background with subtle vertical gradient
        bg = Image.new("RGBA", (S, S), (0, 0, 0, 0))
        bd = ImageDraw.Draw(bg)
        for y in range(S):
            t = y / S
            c = tuple(int(DARK[i] + (DARK2[i] - DARK[i]) * t) for i in range(3)) + (255,)
            bd.line([(0, y), (S, y)], fill=c)
        mask = Image.new("L", (S, S), 0)
        ImageDraw.Draw(mask).rounded_rectangle([0, 0, S - 1, S - 1], radius=int(96 * u), fill=255)
        img.paste(bg, (0, 0), mask)
        d = ImageDraw.Draw(img)
        # lane-line dashes along the bottom (road marking motif)
        y0, y1 = 438 * u, 462 * u
        x = 56 * u
        while x < 420 * u:
            d.rounded_rectangle([x, y0, x + 52 * u, y1], radius=int(10 * u), fill=YELLOW)
            x += 84 * u

    # --- calendar body with 3D offset shadow layers ---
    cx0, cy0, cx1, cy1 = 106 * u, 128 * u, 406 * u, 408 * u
    for off, col in [(26, (90, 66, 6, 255)), (18, YELLOW_D), (10, (222, 172, 40, 255))]:
        d.rounded_rectangle([cx0 + off * u, cy0 + off * u, cx1 + off * u, cy1 + off * u],
                            radius=int(36 * u), fill=col)
    # main face: yellow gradient
    face = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    fd = ImageDraw.Draw(face)
    for y in range(int(cy0), int(cy1)):
        t = (y - cy0) / (cy1 - cy0)
        c = tuple(int(YELLOW_L[i] + (YELLOW[i] - YELLOW_L[i]) * t) for i in range(3)) + (255,)
        fd.line([(cx0, y), (cx1, y)], fill=c)
    fmask = Image.new("L", (S, S), 0)
    ImageDraw.Draw(fmask).rounded_rectangle([cx0, cy0, cx1, cy1], radius=int(36 * u), fill=255)
    face.putalpha(fmask)
    img = Image.alpha_composite(img, face)
    d = ImageDraw.Draw(img)

    # calendar top band (dark) + binder rings
    band_h = 64 * u
    band = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    ImageDraw.Draw(band).rectangle([cx0, cy0, cx1, cy0 + band_h], fill=DARK)
    band.putalpha(ImageChops.multiply(band.split()[3], fmask))
    img = Image.alpha_composite(img, band)
    d = ImageDraw.Draw(img)
    for rx in (166 * u, 256 * u, 346 * u):
        d.rounded_rectangle([rx - 13 * u, cy0 - 34 * u, rx + 13 * u, cy0 + 30 * u],
                            radius=max(1,int(8*u)), fill=WHITE)
        d.rounded_rectangle([rx - 13 * u, cy0 - 34 * u, rx + 13 * u, cy0 + 30 * u],
                            radius=max(1,int(8*u)), outline=(150, 150, 160, 255), width=max(2, int(3 * u)))

    # rupee symbol, big, dark on yellow, with soft white offset for 3D pop
    if FONT:
        font = ImageFont.truetype(FONT, int(215 * u))
        txt = "\u20B9"  # ₹
        bbox = d.textbbox((0, 0), txt, font=font)
        tw, th = bbox[2] - bbox[0], bbox[3] - bbox[1]
        tx = (cx0 + cx1) / 2 - tw / 2 - bbox[0]
        ty = cy0 + band_h + (cy1 - cy0 - band_h) / 2 - th / 2 - bbox[1] - 6 * u
        d.text((tx + 5 * u, ty + 6 * u), txt, font=font, fill=(255, 255, 255, 160))
        d.text((tx, ty), txt, font=font, fill=DARK)

    # red notification bell badge, top-right, with highlight
    bx, by, br = 402 * u, 118 * u, 58 * u
    d.ellipse([bx - br + 6 * u, by - br + 8 * u, bx + br + 6 * u, by + br + 8 * u], fill=(120, 30, 30, 255))
    d.ellipse([bx - br, by - br, bx + br, by + br], fill=RED)
    d.ellipse([bx - br, by - br, bx + br, by + br], outline=WHITE, width=max(2, int(7 * u)))
    # simple bell shape in white
    d.pieslice([bx - 30 * u, by - 38 * u, bx + 30 * u, by + 22 * u], start=180, end=360, fill=WHITE)
    d.rectangle([bx - 30 * u, by - 8 * u, bx + 30 * u, by + 16 * u], fill=WHITE)
    d.rounded_rectangle([bx - 38 * u, by + 12 * u, bx + 38 * u, by + 26 * u], radius=int(7 * u), fill=WHITE)
    d.ellipse([bx - 10 * u, by + 28 * u, bx + 10 * u, by + 46 * u], fill=WHITE)
    d.ellipse([bx - 34 * u, by - 44 * u, bx - 8 * u, by - 24 * u], fill=(255, 255, 255, 90))

    return img.resize((size, size), Image.LANCZOS)


def save(img, path):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.save(path)
    print("wrote", path, img.size)


# legacy launcher mipmaps
for density, px in [("mdpi", 48), ("hdpi", 72), ("xhdpi", 96), ("xxhdpi", 144), ("xxxhdpi", 192)]:
    save(draw_mark(px, with_bg=True), f"{ROOT}/mipmap-{density}/ic_launcher.png")
    save(draw_mark(px, with_bg=True), f"{ROOT}/mipmap-{density}/ic_launcher_round.png")

# adaptive icon foreground (432) - mark scaled into safe zone on transparent
fg = Image.new("RGBA", (432, 432), (0, 0, 0, 0))
mark = draw_mark(300, with_bg=False)
fg.paste(mark, (66, 60), mark)
save(fg, f"{ROOT}/drawable/ic_launcher_foreground.png")

# in-app header logo
save(draw_mark(512, with_bg=True), f"{ROOT}/drawable/logo.png")
print("done")
