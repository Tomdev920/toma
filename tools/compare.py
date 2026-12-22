#!/usr/bin/env python3
"""Mean absolute difference between each app screen and the same page screen."""
import json
import os
import sys

from PIL import Image, ImageChops, ImageDraw

SHOTS = "shots"
PAIRS = [
    ("home (sleepy)", "app-home", "page-home-sleepy"),
    ("home (wave)", "app-home-wave", "page-home-wave"),
    ("chat (sleepy)", "app-chat-sleepy", "page-chat-sleepy"),
    ("chat (wave)", "app-chat-wave", "page-chat-wave"),
    ("no internet", "app-offline", "page-offline"),
]


def load(name):
    path = os.path.join(SHOTS, name + ".png")
    if not os.path.exists(path):
        return None
    return Image.open(path).convert("RGB")


def mad(a, b):
    if a.size != b.size:
        b = b.resize(a.size)
    diff = ImageChops.difference(a, b)
    px = list(diff.getdata())
    total = 0
    big = 0
    for p in px:
        v = (p[0] + p[1] + p[2]) / 3.0
        total += v
        if v > 8:
            big += 1
    n = len(px)
    return total / n, 100.0 * big / n, diff


def main():
    rows = []
    for label, app_name, page_name in PAIRS:
        a = load(app_name)
        p = load(page_name)
        if a is None or p is None:
            rows.append((label, None, None, None, app_name, page_name))
            continue
        m, pct, diff = mad(a, p)
        rows.append((label, m, pct, (a, p, diff), app_name, page_name))

        # side by side + amplified diff
        w, h = a.size
        sheet = Image.new("RGB", (w * 3 + 40, h), (250, 250, 250))
        sheet.paste(a, (0, 0))
        sheet.paste(p, (w + 20, 0))
        amp = diff.point(lambda v: min(255, v * 6))
        sheet.paste(amp, (2 * (w + 20), 0))
        sheet = sheet.resize((sheet.width // 3, sheet.height // 3))
        d = ImageDraw.Draw(sheet)
        d.text((10, 10), f"{label}: MAD {m:.2f}", fill=(200, 0, 0))
        sheet.save(os.path.join(SHOTS, f"side-{app_name}.png"))

    lines = ["# TOMA vs the web page, 390x844 CSS px @3x (1170x2532 px)", "",
             "| screen | mean absolute difference (0-255) | pixels differing > 8 |",
             "| --- | --- | --- |"]
    for label, m, pct, _, app_name, page_name in rows:
        if m is None:
            lines.append(f"| {label} | missing shot ({app_name}.png / {page_name}.png) | - |")
        else:
            lines.append(f"| {label} | {m:.2f} | {pct:.1f}% |")
    lines.append("")
    lines.append("Columns: app | page | 6x amplified difference.")
    text = "\n".join(lines)
    with open(os.path.join(SHOTS, "compare.md"), "w") as fh:
        fh.write(text + "\n")
    print(text)
    return 0


if __name__ == "__main__":
    sys.exit(main())
