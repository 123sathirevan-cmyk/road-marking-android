#!/usr/bin/env python3
"""Milk Assistant logo: 3D-looking yellow orb + mic, dark road background
with lane-line dashes. Generates launcher mipmaps, adaptive foreground,
and in-app header logo."""
from PIL import Image, ImageDraw, ImageFilter
import os

ROOT = os.path.expanduser("~/workspace/milk-assistant-apk/app/src/main/res")
DARK = (20, 22, 28, 255)
YELLOW = (247, 201, 72, 255)
YELLOW_D = (170, 122, 10, 255)
YELLOW_L = (255, 236, 170, 255)

def draw_mark(size, with_bg=True):
    S = 2048
    img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    u = S / 512.0
    if with_bg:
        d.rounded_rectangle([0, 0, S, S], radius=int(110 * u), fill=DARK)
        # lane-line dashes at bottom
        for i in range(4):
            x = (60 + i * 115) * u
            d.rounded_rectangle([x, 440 * u, x + 70 * u, 462 * u], radius=int(10 * u), fill=YELLOW)
    cx, cy, r = 256 * u, 240 * u, 150 * u
    # shadow (3D offset)
    shadow = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    sd = ImageDraw.Draw(shadow)
    sd.ellipse([cx - r + 14 * u, cy - r + 22 * u, cx + r + 14 * u, cy + r + 22 * u], fill=(0, 0, 0, 140))
    img.alpha_composite(shadow.filter(ImageFilter.GaussianBlur(18 * u)))
    d = ImageDraw.Draw(img)
    # orb with vertical gradient bands
    for i in range(120):
        t = i / 119.0
        col = tuple(int(YELLOW_L[j] + (YELLOW_D[j] - YELLOW_L[j]) * t) for j in range(3)) + (255,)
        y0 = cy - r + (2 * r) * t
        half = (r * r - (y0 - cy) ** 2) ** 0.5 if abs(y0 - cy) < r else 0
        d.line([cx - half, y0, cx + half, y0 + 2 * r / 120 + 1], fill=col, width=int(2 * r / 120 + 2))
    d.ellipse([cx - r, cy - r, cx + r, cy + r], outline=YELLOW_D, width=int(6 * u))
    # highlight
    d.ellipse([cx - r * 0.62, cy - r * 0.78, cx - r * 0.05, cy - r * 0.30], fill=(255, 255, 255, 110))
    # mic mark
    mw, mh = 52 * u, 96 * u
    d.rounded_rectangle([cx - mw / 2, cy - mh / 2 - 14 * u, cx + mw / 2, cy + mh / 2 - 14 * u],
                        radius=int(mw / 2), fill=DARK)
    d.arc([cx - 52 * u, cy - 46 * u, cx + 52 * u, cy + 58 * u], start=0, end=180, fill=DARK, width=int(14 * u))
    d.line([cx, cy + 58 * u, cx, cy + 84 * u], fill=DARK, width=int(14 * u))
    return img.resize((size, size), Image.LANCZOS)

def save(img, path):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.save(path)
    print(path)

for density, px in [("mdpi", 48), ("hdpi", 72), ("xhdpi", 96), ("xxhdpi", 144), ("xxxhdpi", 192)]:
    save(draw_mark(px, True), f"{ROOT}/mipmap-{density}/ic_launcher.png")
    save(draw_mark(px, True), f"{ROOT}/mipmap-{density}/ic_launcher_round.png")
save(draw_mark(432, False), f"{ROOT}/drawable/ic_launcher_foreground.png")
save(draw_mark(512, True), f"{ROOT}/drawable/logo.png")
