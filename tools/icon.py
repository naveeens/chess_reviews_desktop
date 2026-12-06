#!/usr/bin/env python3
"""
The app icon: a rook, a knight and a bishop on the 108 x 108 grid of an Android launcher icon. The rook, the bishop
and the bases are the original app mark; the knight in front is the Wrklabs set's (pieces.py, adapted from cburnett's),
in the accent blue, with a dark gap round it.

    python3 tools/icon.py      # writes src/test/resources/res/drawable/app_icon.xml

IconTest then renders it to icon-square.png, and rounds it into icon.png and src/main/resources/icon.png
(CHESS_ICON=1 ./gradlew test --tests '*IconTest').
"""
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from pieces import PIECES, COLLAR, PLINTH  # noqa: E402

OUT = Path(__file__).resolve().parent.parent / "src/test/resources/res/drawable/app_icon.xml"

DARK = "#FF0E0E10"
PALE = "#FFE6EAF2"
BLUE = "#FF6A85C2"

ROOK = ("M24.5,52V43H29.5V46.5H32V43H36V46.5H38.5V43H43.5V52z M27.5,55h13v17h-13z "
        "M24.5,71h19.0a1.5,1.5 0 0 1 1.5,1.5v3.5a1.5,1.5 0 0 1 -1.5,1.5h-19.0a1.5,1.5 0 0 1 -1.5,-1.5v-3.5a1.5,1.5 0 0 1 1.5,-1.5z")
BISHOP = ("M71.4,39a2.6,2.6 0 1 0 5.2,0a2.6,2.6 0 1 0 -5.2,0z M74,42C80.5,47 82.5,54 79.5,60C78,63 77.5,66 78.5,72H69.5C70.5,66 70,63 68.5,60C65.5,54 67.5,47 74,42z "
          "M64.5,71h19.0a1.5,1.5 0 0 1 1.5,1.5v3.5a1.5,1.5 0 0 1 -1.5,1.5h-19.0a1.5,1.5 0 0 1 -1.5,-1.5v-3.5a1.5,1.5 0 0 1 1.5,-1.5z")
BISHOP_SLIT = "M71.4,49.6L72.8,48.5L77.9,54.9L76.5,56z"
KNIGHT_BASE = "M44.5,71h19.0a1.5,1.5 0 0 1 1.5,1.5v3.5a1.5,1.5 0 0 1 -1.5,1.5h-19.0a1.5,1.5 0 0 1 -1.5,-1.5v-3.5a1.5,1.5 0 0 1 1.5,-1.5z"

# The knight's neck and head, without the set's collar and plinth: the icon's blue base stands in for them.
knight = PIECES["knight"]
PARTS = [d for d in knight["body"] if d not in (COLLAR, PLINTH)]
S = 1.12
# The neck's foot (y 31.6 on the piece's grid, centred on x 22.5) stands on the base's top edge, centred on it.
TX, TY = 54 - 22.5 * S, 71 - 31.6 * S
GAP = 3.2 / S  # the dark ring round the knight, as wide as the old one


def path(d, fill=None, stroke=None, width=None, cap=False):
    a = f'        <path android:pathData="{d}"'
    if fill: a += f' android:fillColor="{fill}"'
    if stroke: a += f' android:strokeColor="{stroke}" android:strokeWidth="{width:.2f}" android:strokeLineJoin="round"'
    if cap: a += ' android:strokeLineCap="round"'
    return a + " />"


def icon():
    knight_parts = (
        # The dark gap round the whole knight first, then the blue over it, so no line shows between neck and head.
        [path(d, fill=DARK, stroke=DARK, width=GAP) for d in PARTS]
        + [path(d, fill=BLUE) for d in PARTS]
        # The mane, the eye and the nostril, in the mark's dark.
        + [path(d, stroke=DARK, width=1.15, cap=True) for d in knight["details"]]
        + [path(d, fill=DARK) for d in knight["dots"]]
    )
    return "\n".join([
        '<?xml version="1.0" encoding="utf-8"?>',
        "<!-- The app icon, written by tools/icon.py: edit the script, not this file. -->",
        '<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="108dp" android:height="108dp"'
        ' android:viewportWidth="108" android:viewportHeight="108">',
        path("M0,0h108v108h-108z", fill=DARK).strip(),
        '    <group android:translateY="-3.0">',
        path(ROOK, fill=PALE), path(BISHOP, fill=PALE), path(BISHOP_SLIT, fill=DARK),
        path(KNIGHT_BASE, fill=DARK, stroke=DARK, width=3.2), path(KNIGHT_BASE, fill=BLUE),
        f'        <group android:scaleX="{S}" android:scaleY="{S}" android:translateX="{TX:.2f}" android:translateY="{TY:.2f}">',
        *["    " + p for p in knight_parts],
        "        </group>",
        "    </group>",
        "</vector>",
        "",
    ])


if __name__ == "__main__":
    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text(icon())
    print(f"wrote {OUT}")
