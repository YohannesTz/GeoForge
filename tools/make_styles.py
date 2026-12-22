#!/usr/bin/env python3
"""Generate the bundled MapLibre styles from the Gebeta "osm-bright" light theme.

- Points the OpenMapTiles source at OpenFreeMap (free, no API key) instead of
  tiles.gebeta.app (which requires a key).
- Serves glyphs from OpenFreeMap's font server.
- Drops the sprite and every icon: the map is drawn only from the style's colours (and text),
  so nothing extra has to download before the map can render.
- Derives a dark variant by flipping the lightness of every paint colour.

Usage: python3 tools/make_styles.py
"""
import colorsys
import json
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SRC = ROOT / "tools" / "gebeta_light_theme.json"
OUT = ROOT / "app" / "src" / "main" / "assets" / "styles"

TILES = "https://tiles.openfreemap.org/planet"
GLYPHS = "https://tiles.openfreemap.org/fonts/{fontstack}/{range}.pbf"

HEX = re.compile(r"^#([0-9a-fA-F]{3,4}|[0-9a-fA-F]{6}|[0-9a-fA-F]{8})$")
FUNC = re.compile(r"^(rgba?|hsla?)\(([^)]*)\)$")


def parse(c):
    """Return (r, g, b, a) floats 0..1, or None if c is not a colour string."""
    c = c.strip()
    m = HEX.match(c)
    if m:
        h = m.group(1)
        if len(h) in (3, 4):
            h = "".join(ch * 2 for ch in h)
        vals = [int(h[i:i + 2], 16) / 255 for i in range(0, len(h), 2)]
        return (*vals[:3], vals[3] if len(vals) == 4 else 1.0)
    m = FUNC.match(c)
    if not m:
        return None
    kind, parts = m.group(1), [p.strip() for p in m.group(2).split(",")]
    a = float(parts[3]) if len(parts) > 3 else 1.0
    if kind.startswith("rgb"):
        r, g, b = (float(p) / 255 for p in parts[:3])
    else:
        h = float(parts[0]) / 360
        s = float(parts[1].rstrip("%")) / 100
        l = float(parts[2].rstrip("%")) / 100
        r, g, b = colorsys.hls_to_rgb(h, l, s)
    return r, g, b, a


def darken(c):
    rgba = parse(c)
    if rgba is None:
        return c
    r, g, b, a = rgba
    h, l, s = colorsys.rgb_to_hls(r, g, b)
    l = 0.09 + (1 - l) * 0.78
    s *= 0.55
    r, g, b = colorsys.hls_to_rgb(h, l, s)
    return f"rgba({round(r * 255)},{round(g * 255)},{round(b * 255)},{round(a, 3)})"


def walk(v):
    if isinstance(v, str):
        return darken(v)
    if isinstance(v, list):
        return [walk(x) for x in v]
    if isinstance(v, dict):
        return {k: walk(x) for k, x in v.items()}
    return v


def strip_icons(style):
    """Remove the sprite and all icon properties; drop symbol layers that were icon-only."""
    style.pop("sprite", None)
    kept = []
    for layer in style["layers"]:
        layout = layer.get("layout", {})
        paint = layer.get("paint", {})
        for d in (layout, paint):
            for key in [k for k in d if k.startswith("icon-")]:
                del d[key]
        if layer.get("type") == "symbol" and "text-field" not in layout:
            continue
        kept.append(layer)
    style["layers"] = kept


def main():
    style = json.loads(SRC.read_text())
    style["sources"]["openmaptiles"] = {"type": "vector", "url": TILES}
    style["glyphs"] = GLYPHS
    strip_icons(style)
    style["name"] = "GeoForge Light (Gebeta osm-bright)"
    OUT.mkdir(parents=True, exist_ok=True)
    (OUT / "light.json").write_text(json.dumps(style, separators=(",", ":")))

    dark = json.loads(json.dumps(style))
    dark["name"] = "GeoForge Dark (derived)"
    for layer in dark["layers"]:
        paint = layer.get("paint", {})
        for key in list(paint):
            if "color" in key:
                paint[key] = walk(paint[key])
    (OUT / "dark.json").write_text(json.dumps(dark, separators=(",", ":")))
    print("wrote", OUT / "light.json", OUT / "dark.json")


if __name__ == "__main__":
    main()
