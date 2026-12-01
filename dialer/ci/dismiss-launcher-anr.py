#!/usr/bin/env python3
"""Return a safe action for two exact disposable-emulator system ANR dialogs.

Never interacts with Android itself. Called only by disposable-emulator CI
after a UIAutomator hierarchy is captured. Unknown dialogs produce no output.
"""
import re
import sys
import xml.etree.ElementTree as ET

BOUNDS = re.compile(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]\Z")


def dismiss_coordinates(xml: str):
    try:
        root = ET.fromstring(xml)
    except ET.ParseError:
        return None
    nodes = list(root.iter("node"))
    text = [node.get("text", "") for node in nodes]
    # Never dismiss Dialer, privacy, permission or carrier dialogs.
    system_ui = any(node.get("text", "").strip() == "System UI isn't responding"
                    and node.get("package") == "android" for node in nodes)
    launcher = any(item.strip() == "Pixel Launcher isn't responding" for item in text)
    if system_ui and launcher:
        return None
    if not system_ui and not launcher:
        return None
    target = "Wait" if system_ui else "Close app"
    for node in nodes:
        if node.get("text", "").strip() != target:
            continue
        if system_ui and node.get("package") != "android":
            continue
        match = BOUNDS.fullmatch(node.get("bounds", ""))
        if not match:
            continue
        x1, y1, x2, y2 = (int(v) for v in match.groups())
        if 0 <= x1 < x2 <= 10000 and 0 <= y1 < y2 <= 10000:
            return (x1 + x2) // 2, (y1 + y2) // 2
    return None


if __name__ == "__main__":
    point = dismiss_coordinates(sys.stdin.read())
    if point is not None:
        print(f"{point[0]} {point[1]}")
