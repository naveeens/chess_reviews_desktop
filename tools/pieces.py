#!/usr/bin/env python3
"""
The app's own piece set ("Wrklabs"): flat, geometric pieces drawn on a 45 x 45 grid, the size the board expects.

Each piece is a body (filled, with an outline) and details (lines and dots inside it, in the outline's colour on
White and in a light colour on Black). Run it to write the 12 Android vector drawables:

    python3 tools/pieces.py

The shapes are original to this app (the icon's rook and bishop were the starting point), except the knight,
which is adapted from the cburnett knight.
"""
from pathlib import Path

OUT = Path(__file__).resolve().parent.parent / "src/main/resources/res/drawable"

WHITE = dict(fill="#FFF4F5F8", edge="#FF1B1C20", detail="#FF1B1C20")
BLACK = dict(fill="#FF2B2C32", edge="#FF0E0E10", detail="#FFE6EAF2")
SCALE = 1.12
# The line widths are in the drawing's units, so they grow with SCALE: these come out at about 1.5 and 1.4.
EDGE = 1.35
DETAIL = 1.25


def rrect(x1, y1, x2, y2, r):
    """A rounded rectangle as path data."""
    return (f"M{x1 + r},{y1}H{x2 - r}A{r},{r} 0 0 1 {x2},{y1 + r}V{y2 - r}A{r},{r} 0 0 1 {x2 - r},{y2}"
            f"H{x1 + r}A{r},{r} 0 0 1 {x1},{y2 - r}V{y1 + r}A{r},{r} 0 0 1 {x1 + r},{y1}Z")


def cross(x1, x2, top, bottom, y1, y2, ax1, ax2):
    """A cross as ONE outline: the upright from x1 to x2 (top to bottom), the arm from ax1 to ax2 (y1 to y2).
    Two overlapping bars would each be outlined, and one outline would cut across the other."""
    return (f"M{x1},{top}H{x2}V{y1}H{ax2}V{y2}H{x2}V{bottom}H{x1}V{y2}H{ax1}V{y1}H{x1}Z")


def circle(cx, cy, r):
    return f"M{cx - r},{cy}A{r},{r} 0 1 0 {cx + r},{cy}A{r},{r} 0 1 0 {cx - r},{cy}Z"


def fit(d, scale=0.826, tx=0.45, ty=-0.61):
    """Path data moved and scaled (no rotation): absolute points as scale*p + (tx, ty), relative ones and arc radii by
    scale. The defaults take a piece drawn on cburnett's grid (base at y 39) onto this set's (foot under the collar)."""
    import re
    tokens = re.findall(r"[MmLlHhVvCcSsQqTtAaZz]|-?(?:\d+\.?\d*|\.\d+)(?:e-?\d+)?", d)
    sizes = dict(M=2, L=2, H=1, V=1, C=6, S=4, Q=4, T=2, A=7, Z=0)
    out, i, cmd = [], 0, None
    f = lambda v: f"{v:.3f}".rstrip("0").rstrip(".")
    while i < len(tokens):
        if tokens[i].isalpha():
            cmd = tokens[i]; i += 1; out.append(cmd)
            if cmd in "Zz": continue
        n = sizes[cmd.upper()]
        args = [float(t) for t in tokens[i:i + n]]; i += n
        rel = cmd.islower()
        if cmd.upper() == "A":
            rx, ry, rot, large, sweep, x, y = args
            x, y = (x * scale, y * scale) if rel else (x * scale + tx, y * scale + ty)
            out.append(" ".join([f(rx * scale), f(ry * scale), f(rot), str(int(large)), str(int(sweep)), f(x), f(y)]))
        elif cmd.upper() == "H":
            out.append(f(args[0] * scale + (0 if rel else tx)))
        elif cmd.upper() == "V":
            out.append(f(args[0] * scale + (0 if rel else ty)))
        else:
            pts = [v * scale + (0 if rel else (tx if k % 2 == 0 else ty)) for k, v in enumerate(args)]
            out.append(" ".join(f(v) for v in pts))
        # Further coordinates after a moveto are linetos.
        if cmd == "M": cmd = "L"
        elif cmd == "m": cmd = "l"
    return " ".join(out)


# Every piece but the pawn stands on the same plinth, with a collar above it.
PLINTH = rrect(10.5, 34.5, 34.5, 39, 1.6)
COLLAR = rrect(13, 31, 32, 34.5, 1.2)

PIECES = {
    "pawn": dict(
        body=[
            circle(22.5, 13.5, 4.6),
            rrect(17, 18.6, 28, 21.2, 1.2),
            # A flared stem down to the foot.
            "M19.6,21.2H25.4C25.6,25.5 27.4,29 30,31.5H15C17.6,29 19.4,25.5 19.6,21.2Z",
            rrect(12.5, 31.5, 32.5, 37.5, 1.6),
        ],
        details=[],
    ),
    "rook": dict(
        body=[
            # The battlements: three merlons, the gaps between cut down.
            "M12,17.5V9.5H16.5V12.5H20V9.5H25V12.5H28.5V9.5H33V17.5Z",
            "M14.5,17.5H30.5L29.5,31H15.5Z",
            COLLAR, PLINTH,
        ],
        details=["M15.8,21H29.2"],
    ),
    "knight": dict(
        # Adapted from the cburnett knight (Colin M. L. Burnett; see NOTICE): its outline, with a fuller neck, a taller
        # ear, a round eye and a mane line, scaled down to stand on this set's collar and plinth like the others.
        body=[
            fit("M22 10c11 1 17 8.5 16.4 29H15c0-9 10-6.5 8-21z"),
            fit("M24 18c.38 2.91-5.55 7.37-8 9-3 2-2.82 4.34-5 4-1.042-.94 1.41-3.04 0-3-1 0 .19 1.23-1 2-1 0-4.003 1-4-4 0-2 6-12 6-12"
                "s1.89-1.9 2-3.5c-.73-.994-.5-2-.5-3 1-1 3 2.5 3 2.5h2s.9-2.6 2.6-3.7c1.1 0 1.3 3.7 1.3 3.7z"),
            COLLAR, PLINTH,
        ],
        details=[
            # The mane, inside the back of the neck.
            fit("M24.6 11.6c4.6 1.1 9.4 5.2 11.1 14.4"),
        ],
        dots=[fit(circle(14.4, 15.6, 1.15)), fit(circle(9, 25.5, 0.6))],
    ),
    "bishop": dict(
        body=[
            circle(22.5, 7.6, 2.7),
            # The mitre, pointed at the top and pinched at the waist.
            "M22.5,10.8C29.2,15.3 31.2,21.8 28.1,27.2C27.6,28.1 27.3,29.1 27.4,31H17.6C17.7,29.1 17.4,28.1 16.9,27.2"
            "C13.8,21.8 15.8,15.3 22.5,10.8Z",
            COLLAR, PLINTH,
        ],
        # The slit across the mitre.
        details=["M20.6,16.6L25.2,21.4"],
    ),
    "queen": dict(
        body=[
            # A crown of five points, each with a ball, over a band.
            "M13,28.5L9.2,15.2L16.2,21.6L15.6,11.6L20.4,20.3L22.5,10L24.6,20.3L29.4,11.6L28.8,21.6L35.8,15.2L32,28.5Z",
            circle(9.2, 14.4, 2.1), circle(15.6, 10.8, 2.1), circle(22.5, 9.1, 2.2), circle(29.4, 10.8, 2.1), circle(35.8, 14.4, 2.1),
            COLLAR, PLINTH,
        ],
        details=["M14.2,28.6H30.8"],
    ),
    "king": dict(
        body=[
            # The cross on top: the king is the tallest piece. Its foot is tucked under the crown (drawn after it).
            cross(20.9, 24.1, 3.2, 13.5, 5.6, 8.7, 17.8, 27.2),
            # A crown and nothing else, like the queen's, but closed: a tall middle arch between two low side points.
            "M13,28.5L11.4,17.6C11.2,15.8 12.9,15 14.3,16L18.2,18.8C18.9,14.4 20.4,12.4 22.5,12.4C24.6,12.4 26.1,14.4 26.8,18.8"
            "L30.7,16C32.1,15 33.8,15.8 33.6,17.6L32,28.5Z",
            COLLAR, PLINTH,
        ],
        # The band across the crown, as on the queen.
        details=["M13.9,24.6H31.1"],
    ),
}


def drawable(piece, colours):
    paths = []
    for d in piece["body"]:
        paths.append(
            f'    <path android:pathData="{d}" android:fillColor="{colours["fill"]}" android:strokeColor="{colours["edge"]}"'
            f' android:strokeWidth="{EDGE}" android:strokeLineJoin="round" android:strokeLineCap="round" />'
        )
    for d in piece.get("details", []):
        paths.append(
            f'    <path android:pathData="{d}" android:strokeColor="{colours["detail"]}" android:strokeWidth="{DETAIL}"'
            f' android:strokeLineCap="round" android:strokeLineJoin="round" />'
        )
    for d in piece.get("dots", []):
        paths.append(f'    <path android:pathData="{d}" android:fillColor="{colours["detail"]}" />')
    return (
        '<?xml version="1.0" encoding="utf-8"?>\n'
        "<!-- Wrklabs piece set, written by tools/pieces.py: edit the script, not this file. -->\n"
        '<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="45dp" android:height="45dp"'
        ' android:viewportWidth="45" android:viewportHeight="45">\n'
        # Drawn a little small for comfort; scaled about the middle so the set fills its square as others do.
        f'  <group android:pivotX="22.5" android:pivotY="21.5" android:scaleX="{SCALE}" android:scaleY="{SCALE}">\n'
        + "\n".join("  " + p for p in paths) + "\n  </group>\n</vector>\n"
    )


if __name__ == "__main__":
    for name, piece in PIECES.items():
        for side, colours in (("w", WHITE), ("b", BLACK)):
            (OUT / f"ic_piece_{side}_{name}.xml").write_text(drawable(piece, colours))
    print(f"wrote {len(PIECES) * 2} pieces to {OUT}")
