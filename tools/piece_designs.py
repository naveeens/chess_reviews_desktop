#!/usr/bin/env python3
"""
Other looks for the app's pieces, to choose from. Each style is a family of shapes (the Wrklabs shapes in pieces.py,
or the Geometric ones here) with its own colours and line weights.

    python3 tools/piece_designs.py           # candidates for PieceSheetTest, in src/test/resources (CHESS_PIECES=cand_<style>)
    python3 tools/piece_designs.py --svg     # the shapes as SVG symbols, for the design canvas

Nothing here changes the app: the set it uses is still written by pieces.py.
"""
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from pieces import PIECES, PLINTH, COLLAR, SCALE, rrect, circle, cross  # noqa: E402

TEST_OUT = Path(__file__).resolve().parent.parent / "src/test/resources/res/drawable"

# New, more abstract shapes: one bold idea per piece.
GEO_PLINTH = rrect(10.5, 34, 34.5, 39, 2.2)
GEO = {
    "pawn": dict(body=[circle(22.5, 17, 5.2), "M14.5,34A8,8.5 0 0 1 30.5,34Z", GEO_PLINTH], details=[]),
    "rook": dict(body=["M14,34V10.5H18.6V14H20.4V10.5H24.6V14H26.4V10.5H31V34Z", GEO_PLINTH], details=["M14.6,18.5H30.4"]),
    "knight": dict(
        body=["M15.5,34L17.6,24.2H10.6V19L18,11.4L19,5.6L23.4,10C29.4,10.6 32.6,16 32,34Z", GEO_PLINTH],
        details=[], dots=[circle(18.3, 15.6, 1.2)],
    ),
    "bishop": dict(body=["M22.5,7L31,21L22.5,34L14,21Z", GEO_PLINTH], details=["M20,16.6L25.6,22.4"]),
    "queen": dict(
        body=["M13,34L10,13.5L17,21.5L22.5,9.5L28,21.5L35,13.5L32,34Z", GEO_PLINTH],
        details=["M14.2,28.5H30.8"],
    ),
    "king": dict(
        # An arch under a cross: a crowned head, not a box.
        body=[cross(21, 24, 3.8, 14.5, 6.4, 9.4, 18.2, 26.8), "M13.5,34V22.5A9,9 0 0 1 31.5,22.5V34Z", GEO_PLINTH],
        details=["M14.2,27.5H30.8"],
    ),
}

STYLES = {
    "wrklabs": dict(shapes=PIECES, w=("#F4F5F8", "#1B1C20", "#1B1C20"), b=("#2B2C32", "#0E0E10", "#E6EAF2"), edge=1.35, detail=1.25),
    "bold": dict(shapes=PIECES, w=("#FFFFFF", "#141417", "#141417"), b=("#202126", "#09090B", "#F4F5F8"), edge=2.1, detail=1.7),
    "silhouette": dict(shapes=PIECES, w=("#F6F7FA", "#1B1C20", None), b=("#1A1B1F", "#1A1B1F", None), edge=1.35, detail=0),
    "duo": dict(shapes=PIECES, w=("#E6EAF2", "#0E0E10", "#0E0E10"), b=("#6A85C2", "#0E0E10", "#0E0E10"), edge=1.45, detail=1.25),
    "shaded": dict(shapes=PIECES, w=("#FAFBFD", "#1B1C20", "#1B1C20"), b=("#34363D", "#0E0E10", "#E6EAF2"), edge=1.35, detail=1.25,
                   shade=("#D9DCE3", "#22232A")),
    "geometric": dict(shapes=GEO, w=("#F4F5F8", "#1B1C20", "#1B1C20"), b=("#2B2C32", "#0E0E10", "#E6EAF2"), edge=1.4, detail=1.3),
}

RIGHT_HALF = "M22.5,-5H50V50H22.5Z"


def drawable(style, side, name):
    st = STYLES[style]
    piece = st["shapes"][name]
    fill, edge, detail = st[side]
    body = "".join(piece["body"])
    out = [f'<path android:pathData="{body}" android:fillColor="#FF{fill[1:]}" />']
    if "shade" in st:
        shade = st["shade"][0 if side == "w" else 1]
        out.append(f'<group><clip-path android:pathData="{RIGHT_HALF}" /><path android:pathData="{body}" android:fillColor="#FF{shade[1:]}" /></group>')
    for d in piece["body"]:
        out.append(f'<path android:pathData="{d}" android:strokeColor="#FF{edge[1:]}" android:strokeWidth="{st["edge"]}" android:strokeLineJoin="round" android:strokeLineCap="round" />')
    if detail and st["detail"]:
        for d in piece.get("details", []):
            out.append(f'<path android:pathData="{d}" android:strokeColor="#FF{detail[1:]}" android:strokeWidth="{st["detail"]}" android:strokeLineCap="round" />')
        for d in piece.get("dots", []):
            out.append(f'<path android:pathData="{d}" android:fillColor="#FF{detail[1:]}" />')
    elif piece.get("dots") and style != "silhouette":
        pass
    return ('<?xml version="1.0" encoding="utf-8"?>\n<vector xmlns:android="http://schemas.android.com/apk/res/android" '
            'android:width="45dp" android:height="45dp" android:viewportWidth="45" android:viewportHeight="45">\n'
            f'<group android:pivotX="22.5" android:pivotY="21.5" android:scaleX="{SCALE}" android:scaleY="{SCALE}">\n'
            + "\n".join(out) + "\n</group>\n</vector>\n")


def svg_symbols():
    """One colourless symbol per shape: colours and widths come from CSS variables on each <use>."""
    lines = []
    for family, shapes in (("f", PIECES), ("g", GEO)):
        for name, p in shapes.items():
            body = "".join(p["body"])
            parts = [f'<path d="{body}" fill="var(--fill)"/>',
                     f'<path d="{body}" fill="var(--shade,none)" clip-path="url(#half)"/>',
                     f'<path d="{body}" fill="none" stroke="var(--edge)" stroke-width="var(--ew)" stroke-linejoin="round" stroke-linecap="round"/>']
            if p.get("details"):
                parts.append(f'<path d="{"".join(p["details"])}" fill="none" stroke="var(--detail)" stroke-width="var(--dw)" stroke-linecap="round" stroke-linejoin="round"/>')
            if p.get("dots"):
                parts.append(f'<path d="{"".join(p["dots"])}" fill="var(--detail)"/>')
            lines.append(f'<symbol id="{family}-{name}" viewBox="0 0 45 45"><g transform="translate(22.5 21.5) scale({SCALE}) translate(-22.5 -21.5)">{"".join(parts)}</g></symbol>')
    return "\n".join(lines)


def svg_defs():
    """Compact SVG defs: each body drawn once and reused; colours come from CSS on the <use> (classes pb ps pe pd pt)."""
    import re
    r = lambda d: re.sub(r"-?\d+\.\d+", lambda m: f"{float(m.group()):.2f}".rstrip("0").rstrip("."), d)
    out = ['<clipPath id="half"><rect x="22.5" y="-5" width="30" height="55"></rect></clipPath>']
    for family, shapes in (("f", PIECES), ("g", GEO)):
        for name, p in shapes.items():
            k = f"{family}-{name}"
            # The body is defined once, unstyled, so each <use> below can paint it its own way (fill, shade, outline).
            parts = [f'<defs><path id="{k}-b" d="{r("".join(p["body"]))}"></path></defs>',
                     f'<use href="#{k}-b" class="pb"></use>', f'<use href="#{k}-b" class="ps"></use>', f'<use href="#{k}-b" class="pe"></use>']
            if p.get("details"):
                parts.append(f'<path class="pd" d="{r("".join(p["details"]))}"></path>')
            if p.get("dots"):
                parts.append(f'<path class="pt" d="{r("".join(p["dots"]))}"></path>')
            out.append(f'<symbol id="{k}" viewBox="0 0 45 45"><g transform="translate(22.5 21.5) scale({SCALE}) translate(-22.5 -21.5)">{"".join(parts)}</g></symbol>')
    return "\n".join(out)


if __name__ == "__main__":
    if "--defs" in sys.argv:
        print(svg_defs())
    elif "--svg" in sys.argv:
        print(svg_symbols())
    else:
        TEST_OUT.mkdir(parents=True, exist_ok=True)
        for style in STYLES:
            for side in ("w", "b"):
                for name in PIECES:
                    (TEST_OUT / f"cand_{style}_{side}_{name}.xml").write_text(drawable(style, side, name))
        print(f"wrote {len(STYLES) * 12} candidates to {TEST_OUT}")
