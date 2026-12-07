"""Applies customize.txt (app name + icon) to the Android project before building."""
import os, re, sys
from xml.sax.saxutils import escape

root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
cfg = {}
for line in open(os.path.join(root, "customize.txt"), encoding="utf-8"):
    line = line.strip()
    if line and not line.startswith("#") and "=" in line:
        k, v = line.split("=", 1)
        cfg[k.strip().lower()] = v.strip()

name = cfg.get("name") or "Test123"
icon = cfg.get("icon", "")
res = os.path.join(root, "app/src/main/res")

# App name
manifest = os.path.join(root, "app/src/main/AndroidManifest.xml")
s = open(manifest, encoding="utf-8").read()
s = re.sub(r'android:label="[^"]*"', 'android:label="%s"' % escape(name, {'"': "&quot;"}), s)
open(manifest, "w", encoding="utf-8").write(s)
java = os.path.join(root, "app/src/main/java/com/myapp/messages/MainActivity.java")
j = open(java, encoding="utf-8").read().replace('"Test123"', '"%s"' % name.replace("\\", "\\\\").replace('"', '\\"'))
open(java, "w", encoding="utf-8").write(j)
print("App name:", name)

# App icon
if icon:
    path = os.path.join(root, icon)
    if not os.path.isfile(path):
        sys.exit("Icon file not found in the repository: " + icon)
    from PIL import Image
    img = Image.open(path).convert("RGBA")
    side = min(img.size)
    img = img.crop(((img.width - side) // 2, (img.height - side) // 2,
                    (img.width + side) // 2, (img.height + side) // 2))
    # Icon canvas is 108dp; phones show roughly the middle 72dp, so fit the picture there
    canvas_px, inner_px = 432, 300
    small = img.resize((inner_px, inner_px), Image.LANCZOS)
    r, g, b, a = small.getpixel((2, 2))
    bg = (r, g, b, 255) if a > 200 else (255, 255, 255, 255)
    canvas = Image.new("RGBA", (canvas_px, canvas_px), bg)
    off = (canvas_px - inner_px) // 2
    canvas.alpha_composite(small, (off, off))
    os.makedirs(os.path.join(res, "drawable-nodpi"), exist_ok=True)
    canvas.save(os.path.join(res, "drawable-nodpi/ic_custom.png"))
    open(os.path.join(res, "mipmap-anydpi-v26/ic_launcher.xml"), "w").write(
        '<?xml version="1.0" encoding="utf-8"?>\n'
        '<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
        '    <background android:drawable="@drawable/ic_custom" />\n'
        '    <foreground android:drawable="@android:color/transparent" />\n'
        '</adaptive-icon>\n')
    print("App icon:", icon)
else:
    print("App icon: default")
