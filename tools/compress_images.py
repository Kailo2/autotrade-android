"""Converts build_site/images/car-*.png to compact JPEGs in the APK assets."""
import glob
import os
from PIL import Image

site = os.path.join(os.getcwd(), "build_site", "images")
out = os.path.join(os.getcwd(), "app", "src", "main", "assets", "www", "images")
os.makedirs(out, exist_ok=True)

for path in sorted(glob.glob(os.path.join(site, "car-*.png"))):
    name = os.path.splitext(os.path.basename(path))[0] + ".jpg"
    im = Image.open(path).convert("RGB")
    w, h = im.size
    if w > 900:
        im = im.resize((900, round(h * 900 / w)), Image.LANCZOS)
    dst = os.path.join(out, name)
    im.save(dst, "JPEG", quality=70, optimize=True)
    print(name, os.path.getsize(dst))
print("compress_images done")
