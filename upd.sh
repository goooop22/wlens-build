PKG=com.Wannoous.wlens
NEW=app/build/outputs/apk/debug/app-x86_64-debug.apk
mkdir -p shots; L=shots/upd.txt
say() { echo "$@" | tee -a $L; }
adb shell settings put global window_animation_scale 1
adb shell settings put global transition_animation_scale 1
adb shell settings put global animator_duration_scale 1
sleep 40
adb root; adb wait-for-device; sleep 4
adb install -r $NEW >/dev/null 2>&1 || say INSTALL_FAILED
adb shell pm grant $PKG android.permission.READ_MEDIA_IMAGES
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
adb shell appops set $PKG MANAGE_EXTERNAL_STORAGE allow >/dev/null 2>&1
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 15


dump() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml shots/u.xml >/dev/null 2>&1; }
cat > tapt.py <<'PY'
import re,sys,xml.etree.ElementTree as ET
want=[w.lower() for w in sys.argv[1].split('|')]
for n in ET.parse('shots/u.xml').iter('node'):
    t=(n.get('text') or '').lower()
    if t and any((t==w[1:] if w.startswith('=') else w in t) for w in want):
        b=list(map(int,re.findall(r'\d+',n.get('bounds'))));print((b[0]+b[2])//2,(b[1]+b[3])//2);sys.exit(0)
print('');sys.exit(1)
PY
tapt() { dump; XY=$(python3 tapt.py "$1"); if [ -n "$XY" ]; then adb shell input tap $XY; say "tap '$1' at $XY"; else say "NOT FOUND on screen: $1"; fi; }
upd_log() { adb logcat -d | grep -E "WLensUpdate|FATAL" | sed 's/^[^:]*: //' | tr '\n' ';'; }

APK=$NEW
SZ=$(stat -c %s $APK); SHA=$(sha256sum $APK | cut -d' ' -f1)
mkdir -p srv; cp $APK srv/WLens.apk
cat > srv/version.json <<J
{"versionCode":9,"versionName":"1.4","notes":["البحث يطابق الكلمة مع أل التعريف وحروف الجر","قراءة اللقطات تستمر في الخلفية مع إشعار هادئ"],"url":"WLens.apk","sha256":"$SHA","size":$SZ}
J
cat > srv/bad.json <<J
{"versionCode":9,"versionName":"1.4","notes":["ملف بتوقيع خاطئ"],"url":"WLens.apk","sha256":"0000000000000000000000000000000000000000000000000000000000000000","size":$SZ}
J
cat > srv/same.json <<J
{"versionCode":8,"versionName":"1.3","notes":[],"url":"WLens.apk","sha256":"$SHA","size":$SZ}
J
cat > srv.py <<'PY'
import http.server,time,os
os.chdir('srv')
class H(http.server.SimpleHTTPRequestHandler):
    def copyfile(self,src,dst):
        while True:
            b=src.read(262144)
            if not b: break
            dst.write(b); dst.flush()
            if self.path.endswith('.apk'): time.sleep(0.12)
http.server.ThreadingHTTPServer(('0.0.0.0',8765),H).serve_forever()
PY
nohup python3 srv.py > srv.log 2>&1 &
sleep 2
say "server: $(curl -s localhost:8765/version.json | head -c 80) size=$SZ"

go() { adb shell am start -f 0x10008000 -n $PKG/com.wannoous.wlens.MainActivity -d "'wlens://go?to=updates&url=http://10.0.2.2:8765/$1'" >/dev/null 2>&1; }
# 1. new version -> screen, check, download with progress, ready, install
adb logcat -c; go version.json; sleep 5
adb exec-out screencap -p > shots/upd-1-open.png
tapt "check for updates|التحقق"; sleep 4
adb exec-out screencap -p > shots/upd-2-available.png
say "after check: $(upd_log)"
tapt "download and install|تنزيل"; sleep 3
adb exec-out screencap -p > shots/upd-3-progress.png
for i in $(seq 1 40); do sleep 3; dump; if grep -qiE 'text="(Install|تثبيت)"' shots/u.xml; then say "download finished after ~$((i*3+3))s"; break; fi; done
adb exec-out screencap -p > shots/upd-4-ready.png
say "after download: $(upd_log)"
ls -l $(adb shell run-as $PKG ls -l cache/updates 2>&1 | head -0) >/dev/null 2>&1
say "cache/updates: $(adb shell run-as $PKG ls -l cache/updates | tr '\n' ' ')"
# install: permission page first
adb shell appops set $PKG REQUEST_INSTALL_PACKAGES default >/dev/null 2>&1
tapt "=install|=تثبيت"; sleep 4
adb exec-out screencap -p > shots/upd-5-perm.png
say "top after Install tap (no permission): $(adb shell dumpsys activity activities | grep -m1 -E 'topResumedActivity|mResumedActivity' | sed 's/.*ActivityRecord//')"
adb shell appops set $PKG REQUEST_INSTALL_PACKAGES allow
adb shell input keyevent KEYCODE_BACK; sleep 3
tapt "=install|=تثبيت"; sleep 5
adb exec-out screencap -p > shots/upd-6-installer.png
say "top after Install tap (permission allowed): $(adb shell dumpsys activity activities | grep -m1 -E 'topResumedActivity|mResumedActivity' | sed 's/.*ActivityRecord//')"
say "log: $(upd_log)"
adb shell input keyevent KEYCODE_BACK; sleep 2

# 2. wrong checksum
adb shell am force-stop $PKG; adb logcat -c; go bad.json; sleep 5
tapt "check for updates|التحقق"; sleep 4
tapt "download and install|تنزيل"
for i in $(seq 1 40); do sleep 3; dump; if grep -qiE 'failed|فشل' shots/u.xml; then break; fi; done
adb exec-out screencap -p > shots/upd-7-badhash.png
say "bad checksum: $(upd_log) cache=$(adb shell run-as $PKG ls cache/updates | tr '\n' ' ')"

# 3. already latest
adb shell am force-stop $PKG; adb logcat -c; go same.json; sleep 5
tapt "check for updates|التحقق"; sleep 4
adb exec-out screencap -p > shots/upd-8-latest.png
say "same version: $(upd_log)"

# 4. server unreachable
adb shell am force-stop $PKG; pkill -f srv.py; adb logcat -c; go version.json; sleep 5
tapt "check for updates|التحقق"; sleep 5
adb exec-out screencap -p > shots/upd-9-offline.png
say "server down: $(upd_log)"

# 5. frequency dialog + saved value
tapt "automatic check|الفحص التلقائي"; sleep 2
adb exec-out screencap -p > shots/upd-10-freq.png
tapt "weekly|أسبوعياً"; sleep 1
say "prefs after choosing weekly: $(adb shell run-as $PKG cat shared_prefs/wlens_update.xml | tr '\n' ' ')"

# 6. auto-check on open: due vs manual
setp() { printf '<?xml version="1.0" encoding="utf-8" standalone="yes" ?>\n<map>\n<string name="freq">%s</string>\n<long name="lastCheck" value="%s" />\n</map>\n' "$1" "$2" > p.xml; adb push p.xml /data/local/tmp/p.xml >/dev/null; adb shell run-as $PKG cp /data/local/tmp/p.xml shared_prefs/wlens_update.xml; }
adb shell am force-stop $PKG; setp monthly 0; adb logcat -c
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 10
say "auto monthly, never checked, open app: $(upd_log)"
adb shell am force-stop $PKG; setp manual 0; adb logcat -c
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 10
say "auto manual, open app: [$(upd_log)]"
NOW=$(date +%s)000
adb shell am force-stop $PKG; setp weekly $NOW; adb logcat -c
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 10
say "auto weekly, checked just now, open app: [$(upd_log)]"

# ---- settings screen (switch row) and home title shine frames
adb shell am force-stop $PKG
adb shell am start -f 0x10008000 -n $PKG/com.wannoous.wlens.MainActivity -d "'wlens://go?to=settings'" >/dev/null 2>&1; sleep 12
adb exec-out screencap -p > shots/set-1.png
adb shell input swipe 540 1800 540 700 300; sleep 1
adb exec-out screencap -p > shots/set-2.png
adb shell am force-stop $PKG; adb logcat -c
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 7
for i in 1 2 3 4 5 6 7 8 9 10 11 12 13 14; do adb exec-out screencap -p > shots/home-$i.png; sleep 0.4; done
say "home done; log: $(adb logcat -d | grep -E 'FATAL|AndroidRuntime' | head -3)"
cat $L
