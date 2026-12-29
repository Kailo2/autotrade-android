"""Generates Android launcher icons and splash image from build_site/images/icon-512.png."""
import os
from PIL import Image

ROOT = os.getcwd()
SRC = os.path.join(ROOT, "build_site", "images", "icon-512.png")
RES = os.path.join(ROOT, "app", "src", "main", "res")

icon = Image.open(SRC).convert("RGBA")

LEGACY = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}
FOREGROUND = {"mdpi": (108, 66), "hdpi": (162, 99), "xhdpi": (216, 132), "xxhdpi": (324, 198), "xxxhdpi": (432, 264)}

for dpi, size in LEGACY.items():
    d = os.path.join(RES, f"mipmap-{dpi}")
    os.makedirs(d, exist_ok=True)
    im = icon.resize((size, size), Image.LANCZOS)
    im.save(os.path.join(d, "ic_launcher.png"))
    im.save(os.path.join(d, "ic_launcher_round.png"))

for dpi, (canvas, content) in FOREGROUND.items():
    d = os.path.join(RES, f"mipmap-{dpi}")
    os.makedirs(d, exist_ok=True)
    im = icon.resize((content, content), Image.LANCZOS)
    fg = Image.new("RGBA", (canvas, canvas), (0, 0, 0, 0))
    off = (canvas - content) // 2
    fg.paste(im, (off, off), im)
    fg.save(os.path.join(d, "ic_launcher_foreground.png"))

drawable = os.path.join(RES, "drawable-nodpi")
os.makedirs(drawable, exist_ok=True)
icon.save(os.path.join(drawable, "at_splash_icon.png"))
print("make_icons done")
