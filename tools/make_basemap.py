#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Pack Natural Earth (public domain) GeoJSON into the offline basemap asset.

Usage: python3 tools/make_basemap.py <dir with ne_50m_*.geojson> app/src/main/assets/map/basemap.bin

Format (big-endian, java.io.DataInputStream friendly):
  4 bytes magic "Q2GM", int version (1), int layerCount
  per layer: writeUTF name, byte kind (0 = polygon rings, 1 = polylines), int ringCount
    per ring: int pointCount, then pointCount x (short lonQ, short latQ), degrees = q / 180.0
"""
import json, struct, sys, os

SCALE = 180.0

def rings_of(geom, polygons):
    if geom is None:
        return []
    t, c = geom["type"], geom["coordinates"]
    if t == "Polygon":
        return c
    if t == "MultiPolygon":
        return [r for p in c for r in p]
    if t == "LineString":
        return [c]
    if t == "MultiLineString":
        return c
    return []

def quant(ring):
    out, last = [], None
    for lon, lat in ((p[0], p[1]) for p in ring):
        q = (int(round(max(-180, min(180, lon)) * SCALE)), int(round(max(-90, min(90, lat)) * SCALE)))
        if q != last:
            out.append(q)
            last = q
    return out

def layer(path, polygons, keep=None):
    data = json.load(open(path))
    rings = []
    for f in data["features"]:
        if keep and not keep(f["properties"]):
            continue
        for r in rings_of(f["geometry"], polygons):
            q = quant(r)
            if len(q) >= (3 if polygons else 2):
                rings.append(q)
    return rings

def main(src, dst):
    layers = [
        ("land", 0, layer(os.path.join(src, "ne_50m_admin_0_countries.geojson"), True)),
        ("lakes", 0, layer(os.path.join(src, "ne_50m_lakes.geojson"), True)),
        ("states", 1, layer(os.path.join(src, "ne_50m_admin_1_states_provinces_lines.geojson"), False)),
        # Coarse level of detail for zoomed-out views (Natural Earth 1:110m).
        ("land_coarse", 0, layer(os.path.join(src, "ne_110m_admin_0_countries.geojson"), True)),
        ("lakes_coarse", 0, layer(os.path.join(src, "ne_110m_lakes.geojson"), True)),
    ]
    os.makedirs(os.path.dirname(dst), exist_ok=True)
    with open(dst, "wb") as out:
        out.write(b"Q2GM")
        out.write(struct.pack(">ii", 1, len(layers)))
        for name, kind, rings in layers:
            nb = name.encode()
            out.write(struct.pack(">H", len(nb)) + nb)
            out.write(struct.pack(">bi", kind, len(rings)))
            for r in rings:
                out.write(struct.pack(">i", len(r)))
                out.write(b"".join(struct.pack(">hh", a, b) for a, b in r))
        print(name, file=sys.stderr)
    for name, kind, rings in layers:
        print(f"{name}: {len(rings)} rings, {sum(map(len, rings))} points")
    print(dst, os.path.getsize(dst), "bytes")

if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
