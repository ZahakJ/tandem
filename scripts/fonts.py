#!/usr/bin/env python3
"""Makes Tandem's own fonts (app/src/main/res/font/font_*.ttf) from the files at github.com/google/fonts.

    python3 scripts/fonts.py <folder with the originals> app/src/main/res/font

Needs fontTools. Each keeps its weight axis alone, loses its hinting, and gets Nunito's line height and about its
size, so a page is as tall in one as in another. All are under the SIL Open Font License without a reserved name;
the licences are in app/src/main/assets/licenses.
"""
import os
import sys

from fontTools import subset
from fontTools.ttLib import TTFont
from fontTools.varLib.instancer import instantiateVariableFont

UP, DOWN = 1.011, 0.353  # Nunito's line, in ems
# Every letter, mark and sign of the original stays, but for scripts Android sets as well by itself.
LEFT_OUT = [(0x0590, 0x05FF), (0x0600, 0x07FF), (0x0900, 0x097F), (0xA8E0, 0xA8FF), (0x1CD0, 0x1CFF), (0xFB1D, 0xFDFF), (0xFE70, 0xFEFC)]
JOBS = {  # original: (Tandem's file, axes held still, size)
    "baloo2": ("bubble", {}, 1.06),
    "handjet": ("pixel", {"ELGR": 1, "ELSH": 2}, 1.1),
    "inclusive": ("easy", {}, 0.98),
    "fraunces": ("story", {"opsz": 30, "SOFT": 100, "WONK": 0}, 0.97),
    "tektur": ("racer", {"wdth": 100}, 0.92),
}


def make(source, target, still, size):
    f = TTFont(source)
    if still:
        f = instantiateVariableFont(f, still)
    em = f["head"].unitsPerEm = round(f["head"].unitsPerEm / size)
    for tag in ("MVAR", "DSIG"):
        if tag in f:
            del f[tag]
    if "gvar" in f:
        v = f["gvar"].variations
        f["gvar"].variations = {g: (v[g] if g in v else []) for g in f.getGlyphOrder()}
    o = subset.Options()
    o.hinting = False
    o.layout_features = ["*"]
    o.name_IDs = ["*"]
    o.notdef_outline = True
    o.glyph_names = False
    s = subset.Subsetter(o)
    s.populate(unicodes=[c for c in f.getBestCmap() if not any(a <= c <= b for a, b in LEFT_OUT)])
    s.subset(f)
    line, os2 = f["hhea"], f["OS/2"]
    up, down = round(UP * em), round(DOWN * em)
    line.ascent, line.descent, line.lineGap = up, -down, 0
    os2.sTypoAscender, os2.sTypoDescender, os2.sTypoLineGap = up, -down, 0
    os2.usWinAscent, os2.usWinDescent = up, down
    f.save(target)
    print(target, os.path.getsize(target))


for name, (ours, still, size) in JOBS.items():
    make(os.path.join(sys.argv[1], name + ".ttf"), os.path.join(sys.argv[2], f"font_{ours}.ttf"), still, size)
