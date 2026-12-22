#!/usr/bin/env python3
"""Find a node in a uiautomator dump by its text and print its tap point."""
import re
import sys
import xml.etree.ElementTree as ET


def main() -> int:
    if len(sys.argv) < 3:
        print("usage: tap_text.py dump.xml NEEDLE", file=sys.stderr)
        return 2
    path, needle = sys.argv[1], sys.argv[2]
    try:
        tree = ET.parse(path)
    except Exception as exc:  # noqa: BLE001
        print(f"parse error: {exc}", file=sys.stderr)
        return 1
    best = None
    for node in tree.iter():
        label = (node.get("text") or "") + " " + (node.get("content-desc") or "")
        if needle in label:
            bounds = node.get("bounds") or ""
            m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", bounds)
            if not m:
                continue
            x1, y1, x2, y2 = (int(v) for v in m.groups())
            best = ((x1 + x2) // 2, (y1 + y2) // 2)
            break
    if best is None:
        return 1
    print(f"{best[0]} {best[1]}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
