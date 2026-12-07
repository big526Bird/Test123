"""Applies customize.txt (main name + icon) and icons.txt (switchable icons) before building."""
import os, sys
from xml.sax.saxutils import escape

root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
res = os.path.join(root, "app/src/main/res")
pkg_dir = os.path.join(root, "app/src/main/java/com/myapp/messages")


def read_lines(fname):
    p = os.path.join(root, fname)
    if not os.path.isfile(p):
        return []
    out = []
    for line in open(p, encoding="utf-8-sig"):
        line = line.strip()
        if line and not line.startswith("#") and "=" in line:
            out.append(line)
    return out


def xml_attr(s):
    s = escape(s, {'"': "&quot;"})
    return "\\" + s if s[:1] in ("@", "?") else s


def java_str(s):
    return '"' + s.replace("\\", "\\\\").replace('"', '\\"') + '"'


def make_icon(picture, res_name):
    path = os.path.join(root, picture)
    if not os.path.isfile(path):
        sys.exit("Picture not found in the repository: " + picture)
    from PIL import Image
    img = Image.open(path).convert("RGBA")
    side = min(img.size)
    img = img.crop(((img.width - side) // 2, (img.height - side) // 2,
                    (img.width + side) // 2, (img.height + side) // 2))
    # Canvas is 108dp; phones show about the middle 72dp, so fit the picture there
    canvas_px, inner_px = 432, 300
    small = img.resize((inner_px, inner_px), Image.LANCZOS)
    r, g, b, a = small.getpixel((2, 2))
    bg = (r, g, b, 255) if a > 200 else (255, 255, 255, 255)
    canvas = Image.new("RGBA", (canvas_px, canvas_px), bg)
    off = (canvas_px - inner_px) // 2
    canvas.alpha_composite(small, (off, off))
    os.makedirs(os.path.join(res, "drawable-nodpi"), exist_ok=True)
    canvas.save(os.path.join(res, "drawable-nodpi", res_name + "_bg.png"))
    with open(os.path.join(res, "mipmap-anydpi-v26", res_name + ".xml"), "w") as f:
        f.write('<?xml version="1.0" encoding="utf-8"?>\n'
                '<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
                '    <background android:drawable="@drawable/%s_bg" />\n'
                '    <foreground android:drawable="@android:color/transparent" />\n'
                '</adaptive-icon>\n' % res_name)


# ---- Main name + icon (customize.txt)
cfg = {}
for line in read_lines("customize.txt"):
    k, v = line.split("=", 1)
    cfg[k.strip().lower()] = v.strip()
main_name = cfg.get("name") or "Test123"
if cfg.get("icon"):
    make_icon(cfg["icon"], "ic_launcher")
print("Main:", main_name, "/", cfg.get("icon") or "default icon")

# ---- Extra choices (icons.txt)
choices = [(main_name, "ic_launcher")]
for i, line in enumerate(read_lines("icons.txt"), start=1):
    name, picture = [x.strip() for x in line.rsplit("=", 1)]
    res_name = "ic_choice_%d" % i
    make_icon(picture, res_name)
    choices.append((name or "App", res_name))
    print("Choice %d: %s / %s" % (i, name, picture))

# ---- Manifest: one launcher entry per choice, only the first turned on at install
aliases = []
for i, (name, icon) in enumerate(choices):
    aliases.append('''        <activity-alias
            android:name=".Choice%d"
            android:targetActivity=".MainActivity"
            android:exported="true"
            android:enabled="%s"
            android:label="%s"
            android:icon="@mipmap/%s"
            android:roundIcon="@mipmap/%s">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity-alias>''' % (i, "true" if i == 0 else "false", xml_attr(name), icon, icon))

manifest = '''<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android">

    <uses-permission android:name="android.permission.INTERNET" />

    <application
        android:label="%s"
        android:icon="@mipmap/ic_launcher"
        android:roundIcon="@mipmap/ic_launcher"
        android:theme="@android:style/Theme.Material.NoActionBar">

        <activity
            android:name=".MainActivity"
            android:exported="true"
            android:launchMode="singleTask"
            android:configChanges="orientation|screenSize|screenLayout|keyboardHidden"
            android:windowSoftInputMode="adjustResize">
            <!-- Lets Android offer this app as a browser / default browser -->
            <intent-filter>
                <action android:name="android.intent.action.VIEW" />
                <category android:name="android.intent.category.DEFAULT" />
                <category android:name="android.intent.category.BROWSABLE" />
                <data android:scheme="http" />
                <data android:scheme="https" />
            </intent-filter>
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.APP_BROWSER" />
                <category android:name="android.intent.category.DEFAULT" />
            </intent-filter>
            <intent-filter>
                <action android:name="android.intent.action.WEB_SEARCH" />
                <category android:name="android.intent.category.DEFAULT" />
            </intent-filter>
        </activity>

%s
    </application>
</manifest>
''' % (xml_attr(main_name), "\n\n".join(aliases))
open(os.path.join(root, "app/src/main/AndroidManifest.xml"), "w", encoding="utf-8").write(manifest)

# ---- Java list the Settings screen reads
java = '''package com.myapp.messages;

// Generated by tools/customize.py from customize.txt and icons.txt
final class IconChoices {
    static final String[] NAMES = { %s };
    static final int[] ICONS = { %s };
}
''' % (", ".join(java_str(n) for n, _ in choices), ", ".join("R.mipmap." + r for _, r in choices))
open(os.path.join(pkg_dir, "IconChoices.java"), "w", encoding="utf-8").write(java)
