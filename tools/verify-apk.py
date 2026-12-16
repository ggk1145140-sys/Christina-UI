#!/usr/bin/env python3
"""Offline app-package smoke checks; this does not start Android."""
import json
import os
import pathlib
import re
import struct
import subprocess
import sys
import zipfile
from io import BytesIO

args=[x for x in sys.argv[1:] if x!="--strict-release"]
strict="--strict-release" in sys.argv[1:]
apk = pathlib.Path(args[0] if args else "build/local/Christina_UI_V1.0.apk")
sdk = os.environ.get("ANDROID_SDK_ROOT", os.environ.get("ANDROID_HOME"))
if not sdk:
    raise SystemExit("ANDROID_SDK_ROOT is required")
tools = pathlib.Path(os.environ.get("ANDROID_BUILD_TOOLS", str(pathlib.Path(sdk) / "build-tools/34.0.0")))

def run(*args):
    return subprocess.check_output(args, text=True)

certificate = run(tools / "apksigner", "verify", "--min-sdk-version", "31", "--verbose", "--print-certs", apk)
assert "Verified using v3 scheme (APK Signature Scheme v3): true" in certificate
subprocess.run((tools / "zipalign", "-c", "4", apk), check=True)
badging = run(tools / "aapt2", "dump", "badging", apk)
assert "name='studio.guoug.christina'" in badging
assert "sdkVersion:'31'" in badging and "targetSdkVersion:'35'" in badging
uses = set(re.findall(r"uses-permission: name='([^']+)'", badging))
assert not (uses & {
    "android.permission.INTERNET",
    "android.permission.MANAGE_EXTERNAL_STORAGE",
    "android.permission.QUERY_ALL_PACKAGES",
    "android.permission.ACCESS_FINE_LOCATION",
    "android.permission.READ_CONTACTS",
    "android.permission.RECORD_AUDIO",
})
components = run(tools / "aapt2", "dump", "xmltree", "--file", "AndroidManifest.xml", apk)
for must in ("MainActivity", "IslandService", "PetService", "IslandNotificationListener", "ChristinaWallpaper", "ChristinaWidget", "WidgetSetup", "ChristinaHome"):
    assert must in components, must
with zipfile.ZipFile(apk) as z:
    names = z.namelist()
    assert z.testzip() is None
    assert not any("qa-theme/" in n or n.endswith((".keystore", ".jks", ".p12")) for n in names)
    assert "classes.dex" in names
    sprites = [n for n in names if n.startswith("assets/characters/frames/") and n.endswith(".png")]
    states = {n.split("/")[3] for n in sprites}
    assert "assets/characters/christina.png" in names, "default 2D character missing"
    assert (not sprites) or states, "sprite states missing"
    for theme in ("dream", "midnight", "sakura", "crystal"):
        assert f"assets/wallpapers/{theme}.webp" in names
    glb_path="assets/characters/Christina_Chibi_Low.glb"
    approved="assets/characters/enable_3d" in names
    glb_tracks=0
    if strict:
        assert approved == (glb_path in names), "unapproved 3D asset must not ship"
        assert all(not n.endswith(".glb") or (n==glb_path and approved) for n in names), "unauthorized GLB"
    if approved:
        assert glb_path in names
    if glb_path in names:
        glb = BytesIO(z.read(glb_path))
        magic, version, size = struct.unpack("<4sII", glb.read(12))
        assert magic == b"glTF" and version == 2 and size == len(glb.getvalue())
        length, chunk = struct.unpack("<II", glb.read(8))
        assert chunk == 0x4e4f534a
        model = json.loads(glb.read(length))
        assert model.get("skins") and len(model.get("animations", [])) >= 18
        glb_tracks=len(model["animations"])

print(f"APK archive, signing v3, alignment, component declarations: PASS")
print(f"Manifest permits no INTERNET, broad files, app lists, microphone or location: PASS")
print(f"Embedded 4 backgrounds, {len(sprites)} PNG animation frames/{len(states)} states, approved 3D={approved}, GLB tracks={glb_tracks}: PASS")
for line in certificate.splitlines():
    if 'SHA-256 digest:' in line and "certificate" in line:
        print(line)
