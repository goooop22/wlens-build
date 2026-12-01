import subprocess, sys, re
import xml.etree.ElementTree as ET
t = sys.argv[1]
occ = int(sys.argv[2]) if len(sys.argv) > 2 else 0
dur = int(sys.argv[3]) if len(sys.argv) > 3 else 900
subprocess.run("adb shell uiautomator dump /sdcard/u.xml && adb pull /sdcard/u.xml u.xml", shell=True, capture_output=True)
try:
    nodes = list(ET.parse("u.xml").iter("node"))
except Exception as e:
    print("dump error", e)
    nodes = []
hits = []
for n in nodes:
    tx = (n.get("text") or "") or (n.get("content-desc") or "")
    if tx == t or t in tx:
        hits.append(n)
idx = occ if occ >= 0 else len(hits) + occ
if 0 <= idx < len(hits):
    n = hits[idx]
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", n.get("bounds")))
    cx, cy = (x1 + x2) // 2, (y1 + y2) // 2
    if dur < 100:
        subprocess.run(["adb", "shell", "input", "tap", str(cx), str(cy)])
        print("tapped", t, occ)
    else:
        subprocess.run(["adb", "shell", "input", "swipe", str(cx), str(cy), str(cx), str(cy), str(dur)])
        print("longpressed", t, occ)
    sys.exit(0)
print("notfound", t, occ)
sys.exit(1)
