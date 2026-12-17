#!/usr/bin/env python3
"""Draws a Newt app's launcher icon: a big dark symbol on the app's own color, over a
faint full-size newt. Every Newt app's icon comes from this one script, so they all
match. Edit this script, not the icon files it writes.

Usage (from the app's folder):
    scripts/make-icon.py messages              # writes this app's three icon files
    scripts/make-icon.py --list                # the symbols and their colors
    scripts/make-icon.py maps --preview maps.svg   # also writes a picture to look at

An app made before this script existed can run the template's copy:
    ../newt-android-template/scripts/make-icon.py weather --app-dir .

Files written, under app/src/main/res/:
    values/ic_launcher_background.xml    the app's color
    drawable/ic_launcher_foreground.xml  the faint newt and the big symbol
    drawable/ic_launcher_monochrome.xml  the symbol alone, for Android's themed icons
                                         (and Newt Messages' notification icon)
"""

import argparse
import sys
from dataclasses import dataclass, field
from pathlib import Path

DARK = "#0B0C14"          # Tokyo Night's deepest background: the symbol color.
WATERMARK_STRENGTH = 0.22  # How much of the dark color the faint newt gets.
HALO = 1.0                 # A rim of app color around the symbol (in symbol units, the
                           # same for every app), so the symbol never touches
                           # the faint newt and always sits on the full app color.
MIN_CONTRAST = 7.0         # The house rule, checked for the symbol on the app color.


# ---- Shapes -------------------------------------------------------------------------

@dataclass
class Path_:
    d: str
    stroke_width: float = 0.0  # 0 means filled; otherwise a round-capped line.
    even_odd: bool = False     # Lets inner shapes cut holes (the pin's dot, the newt's eyes).


@dataclass
class Group:
    tx: float = 0.0
    ty: float = 0.0
    scale: float = 1.0
    children: list = field(default_factory=list)


# The newt, on a 100x100 grid: body with eye holes, toes, and four legs.
NEWT_BODY = (
    "M46,10.5 C52,10.5 57,14 56.5,20 C56,25 53,27.5 53.5,30 C56,34 56,48 53.5,54 "
    "C52,62 49,70 44,76 C38,82 28,87 19,84.5 C13,83 10.5,79 12,75.5 C15,78 21,79 27,77 "
    "C33,75 38,70 40.5,62 C41,58 39.5,56 38.5,54 C36,48 36,34 38.5,30 C39,27.5 36,25 "
    "35.5,20 C35,14 40,10.5 46,10.5 Z "
    "M39.3,17.5 a2.2,2.2 0 1,0 4.4,0 a2.2,2.2 0 1,0 -4.4,0 Z "
    "M48.3,17.5 a2.2,2.2 0 1,0 4.4,0 a2.2,2.2 0 1,0 -4.4,0 Z"
)
NEWT_TOES = " ".join(
    f"M{x},{y} a2,2 0 1,0 4,0 a2,2 0 1,0 -4,0 Z"
    for x, y in [(21.6, 25.7), (23.7, 22.6), (26.7, 22.5), (66.4, 25.7), (64.3, 22.6),
                 (61.3, 22.5), (24.1, 59.3), (26.2, 62.4), (29.2, 62.5), (63.9, 59.3),
                 (61.8, 62.4), (58.8, 62.5)]
)
NEWT_LEGS = ["M40,33 Q32,32 27,26", "M52,33 Q60,32 65,26",
             "M40.5,50 Q33,52 29.5,59", "M51.5,50 Q59,52 62.5,59"]


def newt():
    return ([Path_(NEWT_BODY, even_odd=True), Path_(NEWT_TOES)]
            + [Path_(d, stroke_width=5) for d in NEWT_LEGS])


# Each symbol is drawn about 27 units across, centered on 0,0.
PHONE = (  # Material Symbols "call" (Apache 2.0), on its 24x24 grid.
    "M20.01,15.38c-1.23,0 -2.42,-0.2 -3.53,-0.56 -0.35,-0.12 -0.74,-0.03 -1.01,0.24"
    "l-1.57,1.97c-2.83,-1.35 -5.48,-3.9 -6.89,-6.83l1.95,-1.66c0.27,-0.28 0.35,-0.67 "
    "0.24,-1.02 -0.37,-1.11 -0.56,-2.3 -0.56,-3.53 0,-0.54 -0.45,-0.99 -0.99,-0.99"
    "H4.19C3.65,3 3,3.24 3,3.99 3,13.28 10.73,21 20.01,21c0.71,0 0.99,-0.63 0.99,-1.18"
    "v-3.45c0,-0.54 -0.45,-0.99 -0.99,-0.99z"
)
SYMBOLS = {
    # name: (color, what it shows, shapes)
    "home": ("#7DCFFF", "a house", [Path_(
        "M-13.5,1 L0,-12.5 L13.5,1 L9.5,1 L9.5,12 L-9.5,12 L-9.5,1 Z "
        "M-3,12 L-3,4 L3,4 L3,12 Z", even_odd=True)]),
    "phone": ("#9ECE6A", "a phone handset",
              [Group(scale=1.45, children=[Group(-12, -12, children=[Path_(PHONE)])])]),
    "messages": ("#73DACA", "a speech bubble", [Group(-75, -75.5, children=[Path_(
        "M68,67 L82,67 Q85,67 85,70 L85,77 Q85,80 82,80 L74.5,80 L68.5,84.5 L69.5,80 "
        "L68,80 Q65,80 65,77 L65,70 Q65,67 68,67 Z "
        "M68.6,73.5 a1.6,1.6 0 1,0 3.2,0 a1.6,1.6 0 1,0 -3.2,0 Z "
        "M73.4,73.5 a1.6,1.6 0 1,0 3.2,0 a1.6,1.6 0 1,0 -3.2,0 Z "
        "M78.2,73.5 a1.6,1.6 0 1,0 3.2,0 a1.6,1.6 0 1,0 -3.2,0 Z", even_odd=True)])]),
    "maps": ("#F7768E", "a map pin", [Group(-75, -75, children=[Path_(
        "M75,86 C71.5,81.5 67.5,77 67.5,72 a7.5,7.5 0 1,1 15,0 C82.5,77 78.5,81.5 75,86 Z "
        "M72,72 a3,3 0 1,0 6,0 a3,3 0 1,0 -6,0 Z", even_odd=True)])]),
    "weather": ("#E0AF68", "a sun", [Group(-75, -75, children=[
        Path_("M69.5,75 a5.5,5.5 0 1,0 11,0 a5.5,5.5 0 1,0 -11,0 Z"),
        Path_("M75,66 L75,63 M75,84 L75,87 M66,75 L63,75 M84,75 L87,75 "
              "M68.6,68.6 L66.5,66.5 M81.4,68.6 L83.5,66.5 M68.6,81.4 L66.5,83.5 "
              "M81.4,81.4 L83.5,83.5", stroke_width=2.8)])]),
    "reader": ("#BB9AF7", "round reading glasses", [Group(-75, -76, children=[
        Path_("M61.5,76 a6,6 0 1,0 12,0 a6,6 0 1,0 -12,0 Z "
              "M64.1,76 a3.4,3.4 0 1,0 6.8,0 a3.4,3.4 0 1,0 -6.8,0 Z "
              "M76.5,76 a6,6 0 1,0 12,0 a6,6 0 1,0 -12,0 Z "
              "M79.1,76 a3.4,3.4 0 1,0 6.8,0 a3.4,3.4 0 1,0 -6.8,0 Z", even_odd=True),
        Path_("M73,73 L77,73 L77,75 L73,75 Z")])]),
    "draw": ("#FF9E64", "a pencil", [Group(-74, -76, children=[Path_(
        "M85.5,69.5 L80.5,64.5 L64.5,80.5 L69.5,85.5 Z M64.5,80.5 L69.5,85.5 L62,88 Z")])]),
    "calendar": ("#7AA2F7", "a calendar page", [
        Path_("M-12,-9 L12,-9 L12,12 L-12,12 Z "
              "M-9,-2 L-5,-2 L-5,2 L-9,2 Z M-2,-2 L2,-2 L2,2 L-2,2 Z M5,-2 L9,-2 L9,2 L5,2 Z "
              "M-9,5 L-5,5 L-5,9 L-9,9 Z M-2,5 L2,5 L2,9 L-2,9 Z M5,5 L9,5 L9,9 L5,9 Z",
              even_odd=True),
        Path_("M-6,-13.5 L-6,-7 M6,-13.5 L6,-7", stroke_width=3)]),
    # A new app before it picks a symbol: the newt itself, solid.
    "newt": ("#A9B1D6", "the newt", [Group(scale=1 / 2.2, children=[
        Group(-50, -52, children=newt())])]),
}

# Where things sit. The icon canvas is 108 units; the 100-unit drawing grid is shrunk
# into Android's safe zone, the same way the earlier Newt icons were.
GRID = (20.0, 20.0, 0.68)
SYMBOL_SPOT = (50.0, 52.0, 2.2)          # on the 100 grid
MONOCHROME_SPOT = (54.0, 54.0, 1.8)      # on the 108 canvas: bigger, but inside the safe zone


# ---- Colors -------------------------------------------------------------------------

def rgb(hex_color):
    h = hex_color.lstrip("#")
    return [int(h[i:i + 2], 16) for i in (0, 2, 4)]


def mix(a, b, amount):
    """`amount` of color b over color a."""
    return "#" + "".join(f"{round(x + (y - x) * amount):02X}" for x, y in zip(rgb(a), rgb(b)))


def luminance(hex_color):
    def channel(c):
        c /= 255
        return c / 12.92 if c <= 0.04045 else ((c + 0.055) / 1.055) ** 2.4
    r, g, b = (channel(c) for c in rgb(hex_color))
    return 0.2126 * r + 0.7152 * g + 0.0722 * b


def contrast(a, b):
    hi, lo = sorted((luminance(a), luminance(b)), reverse=True)
    return (hi + 0.05) / (lo + 0.05)


# ---- Writers ------------------------------------------------------------------------

def android(node, color, indent, halo=0.0):
    pad = "    " * indent
    if isinstance(node, Group):
        attrs = []
        if node.tx or node.ty:
            attrs.append(f'android:translateX="{node.tx:g}" android:translateY="{node.ty:g}"')
        if node.scale != 1:
            attrs.append(f'android:scaleX="{node.scale:g}" android:scaleY="{node.scale:g}"')
        inner = "".join(android(c, color, indent + 1, halo / node.scale) for c in node.children)
        return f'{pad}<group {" ".join(attrs)}>\n{inner}{pad}</group>\n'.replace("<group >", "<group>")
    argb = "#FF" + color.lstrip("#").upper()
    if node.stroke_width:
        paint = (f'android:strokeColor="{argb}" android:strokeWidth="{node.stroke_width + 2 * halo:g}" '
                 f'android:strokeLineCap="round"')
    else:
        paint = f'android:fillColor="{argb}"'
        if node.even_odd:
            paint += ' android:fillType="evenOdd"'
        if halo:
            paint += (f' android:strokeColor="{argb}" android:strokeWidth="{2 * halo:g}" '
                      f'android:strokeLineJoin="round"')
    return f'{pad}<path {paint}\n{pad}    android:pathData="{node.d}" />\n'


def svg(node, color, halo=0.0):
    if isinstance(node, Group):
        inner = "".join(svg(c, color, halo / node.scale) for c in node.children)
        return f'<g transform="translate({node.tx:g},{node.ty:g}) scale({node.scale:g})">{inner}</g>'
    if node.stroke_width:
        return (f'<path d="{node.d}" fill="none" stroke="{color}" '
                f'stroke-width="{node.stroke_width + 2 * halo:g}" stroke-linecap="round"/>')
    rule = ' fill-rule="evenodd"' if node.even_odd else ""
    rim = (f' stroke="{color}" stroke-width="{2 * halo:g}" stroke-linejoin="round"'
           if halo else "")
    return f'<path d="{node.d}" fill="{color}"{rule}{rim}/>'


def vector(note, body):
    return ('<?xml version="1.0" encoding="utf-8"?>\n'
            f"<!-- {note}\n"
            "     Made by scripts/make-icon.py (from newt-android-template); edit that, not this. -->\n"
            '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
            '    android:width="108dp"\n    android:height="108dp"\n'
            '    android:viewportWidth="108"\n    android:viewportHeight="108">\n'
            f"{body}</vector>\n")


def build(name):
    color, shows, shapes = SYMBOLS[name]
    faint = mix(color, DARK, WATERMARK_STRENGTH)
    sx, sy, ss = SYMBOL_SPOT
    mx, my, ms = MONOCHROME_SPOT
    gx, gy, gs = GRID
    # Three layers on the same grid: the faint newt, a rim of app color, then the symbol.
    symbol = Group(gx, gy, gs, [Group(sx, sy, ss, shapes)])
    fg_tree = [(Group(gx, gy, gs, newt()), faint, 0.0),
               (symbol, color, HALO),
               (symbol, DARK, 0.0)]
    if name == "newt":  # a new app's placeholder: just the newt, solid
        fg_tree = [(symbol, DARK, 0.0)]
    mono_tree = Group(mx, my, ms, shapes)
    if name == "newt":  # the newt fills the space like the earlier icons did
        mono_tree = Group(gx, gy, gs, [Group(sx, sy, ss, shapes)])

    behind = "" if name == "newt" else ", over a faint newt"
    foreground = vector(
        f"Newt icon: {shows} in Tokyo Night dark on {color}{behind}.",
        "".join(android(g, c, 1, h) for g, c, h in fg_tree))
    monochrome = vector(
        f"Single-color version for Android's themed icons: {shows}, no colors.",
        android(mono_tree, "#FFFFFF", 1))
    background = ("<resources>\n"
                  f"    <!-- This app's own color in the Newt family, behind its symbol. -->\n"
                  f'    <color name="ic_launcher_background">{color}</color>\n'
                  "</resources>\n")
    preview = ('<svg xmlns="http://www.w3.org/2000/svg" viewBox="18 18 72 72" width="288" height="288">'
               '<clipPath id="c"><circle cx="54" cy="54" r="36"/></clipPath><g clip-path="url(#c)">'
               f'<rect width="108" height="108" fill="{color}"/>'
               + "".join(svg(g, c, h) for g, c, h in fg_tree) + "</g></svg>\n")
    return color, faint, foreground, monochrome, background, preview


def main():
    parser = argparse.ArgumentParser(description="Draw a Newt app's launcher icon.")
    parser.add_argument("symbol", nargs="?", choices=sorted(SYMBOLS))
    parser.add_argument("--app-dir", default=".", help="the app's folder (default: here)")
    parser.add_argument("--preview", metavar="FILE.svg", help="also write a picture of the icon")
    parser.add_argument("--list", action="store_true", help="show the symbols and colors")
    args = parser.parse_args()

    # Every color is checked up front, so a bad one is caught when it's added to the list.
    # (The rim keeps the faint newt away from the symbol, so only the app color matters.)
    too_dark = [(n, c, contrast(DARK, c)) for n, (c, _, _) in SYMBOLS.items()
                if contrast(DARK, c) < MIN_CONTRAST]
    for name, color, ratio in too_dark:
        print(f"{name}: the symbol is only {ratio:.1f}:1 against {color}; the rule is "
              f"{MIN_CONTRAST:g}:1. Pick a lighter color.", file=sys.stderr)
    if too_dark:
        return 1

    if args.list:
        for name, (color, shows, _) in sorted(SYMBOLS.items()):
            print(f"{name:9} {color}  {shows}")
        return 0
    if not args.symbol:
        parser.error("say which symbol, for example: scripts/make-icon.py phone "
                     "(--list shows them all)")

    color, faint, foreground, monochrome, background, preview = build(args.symbol)

    res = Path(args.app_dir) / "app/src/main/res"
    if not res.is_dir():
        print(f"No {res} here. Run this from the app's folder, or pass --app-dir.",
              file=sys.stderr)
        return 1
    for rel, text in (("values/ic_launcher_background.xml", background),
                      ("drawable/ic_launcher_foreground.xml", foreground),
                      ("drawable/ic_launcher_monochrome.xml", monochrome)):
        (res / rel).parent.mkdir(parents=True, exist_ok=True)
        (res / rel).write_text(text)
        print(f"wrote {res / rel}")
    if args.preview:
        Path(args.preview).write_text(preview)
        print(f"wrote {args.preview}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
