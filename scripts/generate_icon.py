#!/usr/bin/env python3
"""Logotipdan launcher ikonkalarini generatsiya qiladi.

Dizayn (mockup): qora-ko'k fon ustida gradiyent ramkali yumaloq logotip plitasi.
Manba: core/src/main/res/drawable/uz_assistent_logo.png (yagona brend logotipi).

Natijalar:
  - app/src/main/res/drawable/uz_assistent_icon_fg.png — adaptive icon old qismi
  - app/src/main/res/mipmap-*/ic_launcher.png — eski qurilmalar (API 24-25) uchun
  - app/src/main/res/mipmap-*/ic_launcher_round.png — dumaloq variant
  - store/ic_store_512.png — Play Store uchun 512x512

Ishlatish: pip install pillow && python scripts/generate_icon.py  (loyiha ildizidan)
"""
import os
from PIL import Image, ImageDraw

BG = (0x0D, 0x11, 0x18, 255)
TILE_RATIO = 0.64       # plitkaning ikonka kengligiga nisbati (mockupdagidek)
TILE_RADIUS = 0.16      # plitka burchak radiusi (plitka o'lchamiga nisbatan)


def rounded_mask(size, radius):
    mask = Image.new("L", (size, size), 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, size - 1, size - 1], radius=radius, fill=255)
    return mask


def circle_mask(size):
    mask = Image.new("L", (size, size), 0)
    ImageDraw.Draw(mask).ellipse([0, 0, size - 1, size - 1], fill=255)
    return mask


def logo_tile(logo, size):
    """Logotip plitasi: ramkasi bilan, yumaloq burchakli."""
    tile = logo.resize((size, size), Image.LANCZOS).convert("RGBA")
    out = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    out.paste(tile, (0, 0), rounded_mask(size, int(size * TILE_RADIUS)))
    return out


def square_icon(logo, size):
    """To'rtburchak ikonka: to'q fon + markazda logotip plitasi."""
    n = size * 4
    canvas = Image.new("RGBA", (n, n), BG)
    tile_size = int(n * TILE_RATIO)
    off = (n - tile_size) // 2
    canvas.alpha_composite(logo_tile(logo, tile_size), (off, off))
    return canvas.resize((size, size), Image.LANCZOS)


def round_icon(logo, size):
    """Dumaloq ikonka: to'q doira + markazda logotip plitasi."""
    n = size * 4
    canvas = Image.new("RGBA", (n, n), (0, 0, 0, 0))
    disc = Image.new("RGBA", (n, n), BG)
    canvas.paste(disc, (0, 0), circle_mask(n))
    tile_size = int(n * 0.58)
    off = (n - tile_size) // 2
    canvas.alpha_composite(logo_tile(logo, tile_size), (off, off))
    return canvas.resize((size, size), Image.LANCZOS)


def adaptive_foreground(logo):
    """Adaptive icon old qismi: 72dp ko'rinadigan maydon uchun shaffof kanvas."""
    n = 512
    tile_size = int(n * TILE_RATIO)
    canvas = Image.new("RGBA", (n, n), (0, 0, 0, 0))
    off = (n - tile_size) // 2
    canvas.alpha_composite(logo_tile(logo, tile_size), (off, off))
    return canvas


def main():
    root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    res = os.path.join(root, "app", "src", "main", "res")
    logo_path = os.path.join(root, "core", "src", "main", "res", "drawable", "uz_assistent_logo.png")
    logo = Image.open(logo_path).convert("RGBA")

    adaptive_foreground(logo).save(os.path.join(res, "drawable", "uz_assistent_icon_fg.png"))

    for folder, size in {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}.items():
        d = os.path.join(res, f"mipmap-{folder}")
        os.makedirs(d, exist_ok=True)
        square_icon(logo, size).save(os.path.join(d, "ic_launcher.png"))
        round_icon(logo, size).save(os.path.join(d, "ic_launcher_round.png"))

    os.makedirs(os.path.join(root, "store"), exist_ok=True)
    square_icon(logo, 512).save(os.path.join(root, "store", "ic_store_512.png"))
    print("Ikonkalar tayyor.")


if __name__ == "__main__":
    main()
