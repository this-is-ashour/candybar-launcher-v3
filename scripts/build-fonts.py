#!/usr/bin/env python3
"""Builds the bundled UI fonts in app/src/main/assets-bundled/fonts (committed, so a normal build doesn't need this).

  python3 scripts/build-fonts.py <checkout of github.com/google/fonts>     needs: pip install fonttools

Latin comes from Fira Sans, the closest free relative of the humanist sans Nokia used (both families come from
Erik Spiekermann's FF Meta line). Arabic comes from Vazirmatn. Both are under the SIL Open Font License 1.1, see
OFL.txt next to the fonts. The two are subset, brought to one em size and merged, so mixed Arabic and Latin lines
use a single file and don't depend on the phone's fallback fonts. The result is named "Candybar Sans".
"""
import os
import sys
import tempfile

from fontTools.merge import Merger
from fontTools.subset import Options, Subsetter
from fontTools.ttLib import TTFont
from fontTools.ttLib.scaleUpem import scale_upem
from fontTools.varLib.instancer import instantiateVariableFont

SRC = os.path.join(sys.argv[1], "ofl")
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "app/src/main/assets-bundled/fonts")
ASCII = set(range(0x20, 0x7F)) | {0xA0, 0xB7}
LATIN = set(range(0x20, 0x180)) | set(range(0x2010, 0x2028)) | {0x218, 0x219, 0x21A, 0x21B, 0x2C6, 0x2DC, 0x2030,
        0x2039, 0x203A, 0x20AC, 0x20BA, 0x2122, 0x2190, 0x2191, 0x2192, 0x2193, 0x2212}
ARABIC = (set(range(0x600, 0x700)) - set(range(0x6D6, 0x6EE))) | set(range(0x200B, 0x2010))


def subset(font, chars, gpos):
    o = Options()
    o.hinting = False
    o.notdef_outline = True
    o.layout_features = ["ccmp", "locl", "init", "medi", "fina", "isol", "rlig", "liga", "kern"]
    o.drop_tables += ["STAT", "DSIG"] + ([] if gpos else ["GPOS"])
    s = Subsetter(o)
    s.populate(unicodes=chars)
    s.subset(font)
    return font


def rename(font, style):
    n = font["name"]
    for i, v in {1: "Candybar Sans " + style, 2: "Regular", 3: "CandybarSans-" + style, 4: "Candybar Sans " + style,
                 6: "CandybarSans-" + style}.items():
        n.setName(v, i, 3, 1, 0x409)
    n.names = [r for r in n.names if r.platformID == 3 and r.nameID in (0, 1, 2, 3, 4, 6, 13, 14)]


def build(latin, chars, arabic_weight, style):
    a = subset(TTFont(os.path.join(SRC, latin)), chars, True)
    out = os.path.join(OUT, "candybar-%s.ttf" % style.lower())
    if arabic_weight:
        v = TTFont(os.path.join(SRC, "vazirmatn/Vazirmatn[wght].ttf"))
        instantiateVariableFont(v, {"wght": arabic_weight}, inplace=True)
        v = subset(v, ARABIC, False)
        scale_upem(v, a["head"].unitsPerEm)
        with tempfile.TemporaryDirectory() as d:
            a.save(d + "/a.ttf")
            v.save(d + "/v.ttf")
            a = Merger().merge([d + "/a.ttf", d + "/v.ttf"])
    rename(a, style)
    a.save(out)
    print(os.path.basename(out), os.path.getsize(out))


os.makedirs(OUT, exist_ok=True)
build("firasans/FiraSans-Regular.ttf", LATIN, 400, "Regular")
build("firasans/FiraSans-SemiBold.ttf", LATIN, 650, "Bold")
build("firasans/FiraSans-Light.ttf", ASCII, 0, "Light")               # big clocks
build("firasanscondensed/FiraSansCondensed-Bold.ttf", ASCII, 0, "Condensed")   # the Sony Ericsson clock
with open(os.path.join(OUT, "OFL.txt"), "w") as f:
    f.write("Candybar Sans is made from Fira Sans and Vazirmatn (see scripts/build-fonts.py).\n\n")
    f.write(open(os.path.join(SRC, "vazirmatn/OFL.txt")).readline())
    f.write(open(os.path.join(SRC, "firasans/OFL.txt")).read())
