#!/usr/bin/env python3
"""Ikonka PNG'larini generatsiya qiladi: eski qurilmalar (API 24-25) uchun mipmap-* va Play Store 512x512.
Ishlatish: pip install pillow && python scripts/generate_icon.py  (loyiha ildizidan)"""
import math
import os
from PIL import Image, ImageDraw

SS = 4  # supersampling
C1, C2 = (0x0B, 0x2A, 0x4A), (0x20, 0xB8, 0xCD)


def gradient(n=256):
    img = Image.new("RGB", (n, n))
    px = img.load()
    for y in range(n):
        for x in range(n):
            t = (x + y) / (2 * (n - 1))
            px[x, y] = tuple(int(C1[i] + (C2[i] - C1[i]) * t) for i in range(3))
    return img


GRAD = gradient()


def render(size, shape):
    """shape: 'square' | 'round' | 'rounded'. Belgi 108-viewport'ning 21..87 qismidan olinadi."""
    n = size * SS
    img = GRAD.resize((n, n), Image.BICUBIC).convert("RGBA")
    d = ImageDraw.Draw(img)
    k = n / 66.0

    def p(x, y):
        return ((x - 21) * k, (y - 21) * k)

    cx, cy = p(50, 50)
    r, w = 17 * k, 5 * k
    d.ellipse([cx - r - w / 2, cy - r - w / 2, cx + r + w / 2, cy + r + w / 2], outline="white", width=int(w))
    (x1, y1), (x2, y2) = p(62.5, 62.5), p(76, 76)
    hw = 6 * k
    d.line([x1, y1, x2, y2], fill="white", width=int(hw))
    for (x, y) in ((x1, y1), (x2, y2)):
        d.ellipse([x - hw / 2, y - hw / 2, x + hw / 2, y + hw / 2], fill="white")
    # Uchqun: astroida (to'rt uchli yulduz)
    big = 9 * k
    pts = []
    for i in range(0, 360, 3):
        t = math.radians(i)
        pts.append((cx + big * math.cos(t) ** 3, cy + big * math.sin(t) ** 3))
    d.polygon(pts, fill="white")

    mask = Image.new("L", (n, n), 0)
    md = ImageDraw.Draw(mask)
    if shape == "round":
        md.ellipse([0, 0, n - 1, n - 1], fill=255)
    elif shape == "rounded":
        md.rounded_rectangle([0, 0, n - 1, n - 1], radius=int(n * 0.22), fill=255)
    else:
        md.rectangle([0, 0, n, n], fill=255)
    out = Image.new("RGBA", (n, n), (0, 0, 0, 0))
    out.paste(img, (0, 0), mask)
    return out.resize((size, size), Image.LANCZOS)


def main():
    root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    res = os.path.join(root, "app", "src", "main", "res")
    for folder, size in {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}.items():
        d = os.path.join(res, f"mipmap-{folder}")
        os.makedirs(d, exist_ok=True)
        render(size, "rounded").save(os.path.join(d, "ic_launcher.png"))
        render(size, "round").save(os.path.join(d, "ic_launcher_round.png"))
    os.makedirs(os.path.join(root, "store"), exist_ok=True)
    render(512, "square").save(os.path.join(root, "store", "ic_store_512.png"))
    print("Ikonkalar tayyor.")


if __name__ == "__main__":
    main()
