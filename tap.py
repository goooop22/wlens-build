import subprocess, sys, re
import xml.etree.ElementTree as ET
t = sys.argv[1]
dy = int(sys.argv[2]) if len(sys.argv) > 2 else 0
subprocess.run("adb shell uiautomator dump /sdcard/u.xml && adb pull /sdcard/u.xml u.xml", shell=True, capture_output=True)
try:
    nodes = list(ET.parse("u.xml").iter("node"))
except Exception as e:
    print("dump error", e)
    nodes = []
for exact in (True, False):
    for n in nodes:
        tx = (n.get("text") or "") or (n.get("content-desc") or "")
        if (tx == t) if exact else (t in tx):
            x1, y1, x2, y2 = map(int, re.findall(r"\d+", n.get("bounds")))
            subprocess.run(["adb", "shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2 + dy)])
            print("tapped", t)
            sys.exit(0)
print("notfound", t)
