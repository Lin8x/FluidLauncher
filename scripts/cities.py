#!/usr/bin/env python3
"""Makes app/src/main/assets/cities.txt from GeoNames' cities5000.txt (https://download.geonames.org/export/dump/, CC BY 4.0).

Usage: python3 -I scripts/cities.py path/to/cities5000.txt
One line per place: latitude and longitude in hundredths of a degree, size (0 to 9), name.
"""
import math
import pathlib
import sys

out = []
for line in open(sys.argv[1], encoding="utf-8"):
    f = line.rstrip("\n").split("\t")
    # Parts of a city, and places that are gone, would name the wrong thing.
    if f[7] in ("PPLX", "PPLH", "PPLQ", "PPLW", "PPLCH"):
        continue
    name = " ".join(f[1].split())
    size = min(9, max(0, round(2 * math.log10(max(int(f[14] or 0), 5000) / 5000))))
    out.append((round(float(f[4]) * 100), round(float(f[5]) * 100), size, name))
out.sort()
target = pathlib.Path(__file__).resolve().parent.parent / "app/src/main/assets/cities.txt"
target.write_text("".join(f"{a}\t{b}\t{c}\t{n}\n" for a, b, c, n in out), encoding="utf-8")
print(len(out), "places,", target.stat().st_size, "bytes")
