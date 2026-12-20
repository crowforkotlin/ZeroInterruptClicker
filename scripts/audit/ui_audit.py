#!/usr/bin/env python3
"""ADB UI audit helper for ZeroInterruptClicker.

Usage examples:
  ui_audit.py shot 02-home
  ui_audit.py nodes                 # print text/content-desc nodes
  ui_audit.py tap "方案"             # tap node by text or content-desc
  ui_audit.py tap --index 2 "方案"
  ui_audit.py tapxy 540 1400
  ui_audit.py swipe 540 1800 540 600 300
  ui_audit.py key BACK
  ui_audit.py logcat-clear | logcat-check
  ui_audit.py launch [--no-wait] | force-stop
"""
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
OUT = os.path.join(ROOT, "build", "ui-audit")
SERIAL = os.environ.get("ANDROID_SERIAL", "emulator-5554")
PKG = "com.zerointerrupt.clicker"
ACT = f"{PKG}/.ui.MainActivity"


def adb(*args, check=True, capture=True, timeout=60):
    cmd = ["adb", "-s", SERIAL, *args]
    res = subprocess.run(cmd, capture_output=True, timeout=timeout)
    if check and res.returncode != 0:
        sys.stderr.write(res.stderr.decode("utf-8", "replace"))
        raise SystemExit(res.returncode)
    return res.stdout.decode("utf-8", "replace") if capture else res.stdout


def shot(name):
    os.makedirs(os.path.join(OUT, "screenshots"), exist_ok=True)
    path = os.path.join(OUT, "screenshots", name if name.endswith(".png") else name + ".png")
    data = adb("exec-out", "screencap", "-p", capture=False)
    with open(path, "wb") as f:
        f.write(data)
    print(path)


def dump_nodes():
    adb("shell", "uiautomator", "dump", "/sdcard/ui.xml", capture=True)
    xml = adb("shell", "cat", "/sdcard/ui.xml")
    os.makedirs(os.path.join(OUT, "ui"), exist_ok=True)
    with open(os.path.join(OUT, "ui", "latest.xml"), "w") as f:
        f.write(xml)
    root = ET.fromstring(xml)
    nodes = []
    for n in root.iter("node"):
        a = n.attrib
        b = re.findall(r"-?\d+", a.get("bounds", ""))
        if len(b) != 4:
            continue
        x1, y1, x2, y2 = map(int, b)
        nodes.append({
            "text": a.get("text", ""),
            "desc": a.get("content-desc", ""),
            "cls": a.get("class", ""),
            "bounds": (x1, y1, x2, y2),
            "clickable": a.get("clickable") == "true",
            "checked": a.get("checked") == "true",
            "enabled": a.get("enabled") == "true",
            "selected": a.get("selected") == "true",
        })
    return nodes


def cmd_nodes():
    for i, n in enumerate(dump_nodes()):
        if n["text"] or n["desc"]:
            x1, y1, x2, y2 = n["bounds"]
            print(f"{i:3d} {n['text']!r:40} desc={n['desc']!r:24} "
                  f"[{x1},{y1}][{x2},{y2}] {'C' if n['clickable'] else ' '}"
                  f"{'K' if n['checked'] else ' '}{'S' if n['selected'] else ' '}"
                  f"{'D' if not n['enabled'] else ' '} {n['cls'].split('.')[-1]}")


def cmd_tap(args):
    want_index = None
    if len(args) >= 3 and args[0] == "--index":
        want_index = int(args[1])
        args = args[2:]
    if not args:
        raise SystemExit("tap needs text")
    target = args[0]
    nodes = dump_nodes()
    cands = []
    for n in nodes:
        if n["text"] == target or n["desc"] == target:
            cands.append(n)
    if not cands:
        for n in nodes:
            if target in n["text"] or target in n["desc"]:
                cands.append(n)
    if not cands:
        hits = [n for n in nodes if n["cls"].endswith("EditText")]
        print(f"NOT FOUND: {target!r}; edittexts={[(n['bounds'], n['text']) for n in hits]}", file=sys.stderr)
        raise SystemExit(2)
    # prefer clickable nodes, then larger area
    cands.sort(key=lambda n: (not n["clickable"], -(n["bounds"][2] - n["bounds"][0]) * (n["bounds"][3] - n["bounds"][1])))
    n = cands[want_index if want_index is not None else 0]
    x1, y1, x2, y2 = n["bounds"]
    cx, cy = (x1 + x2) // 2, (y1 + y2) // 2
    adb("shell", "input", "tap", str(cx), str(cy))
    print(f"tapped {n['text']!r}/{n['desc']!r} at {cx},{cy} (cands={len(cands)})")
    time.sleep(0.6)


def main():
    if len(sys.argv) < 2:
        raise SystemExit(__doc__)
    cmd, args = sys.argv[1], sys.argv[2:]
    if cmd == "shot":
        shot(args[0])
    elif cmd == "nodes":
        cmd_nodes()
    elif cmd == "tap":
        cmd_tap(args)
    elif cmd == "tapxy":
        adb("shell", "input", "tap", args[0], args[1])
        time.sleep(0.4)
    elif cmd == "swipe":
        adb("shell", "input", "swipe", *args)
        time.sleep(0.6)
    elif cmd == "key":
        adb("shell", "input", "keyevent", args[0])
        time.sleep(0.3)
    elif cmd == "text":
        # input text (spaces as %s)
        adb("shell", "input", "text", args[0].replace(" ", "%s"))
        time.sleep(0.4)
    elif cmd == "focus":
        print(adb("shell", "dumpsys", "window", "windows"))
    elif cmd == "launch":
        cold = args and args[0] == "--cold"
        if cold:
            adb("shell", "am", "force-stop", PKG)
            time.sleep(0.5)
        out = adb("shell", "am", "start", "-W", "-n", ACT)
        print(out.strip())
        time.sleep(2.0)
    elif cmd == "force-stop":
        adb("shell", "am", "force-stop", PKG)
    elif cmd == "logcat-clear":
        adb("logcat", "-c")
        print("cleared")
    elif cmd == "logcat-check":
        out = adb("logcat", "-d", "-v", "threadtime")
        pat = re.compile(r"FATAL EXCEPTION|ANR in |Process: com\.zerointerrupt\.clicker|"
                         r"E/AndroidRuntime|StrictMode|W/System\.err")
        hits = [ln for ln in out.splitlines() if pat.search(ln)]
        for ln in hits[:80]:
            print(ln)
        print(f"-- {len(hits)} suspicious lines")
    else:
        raise SystemExit(f"unknown command {cmd}")


if __name__ == "__main__":
    main()
