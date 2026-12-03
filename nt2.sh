PKG=com.Wannoous.wlens
NEW=app/build/outputs/apk/debug/app-x86_64-debug.apk
mkdir -p shots; L=shots/nt.txt
say() { echo "$@" | tee -a $L; }
adb shell settings put global hide_error_dialogs 1 >/dev/null 2>&1
sleep 40
adb root; adb wait-for-device; sleep 4; adb shell "setprop persist.sys.locale ar-EG; stop; start"; adb wait-for-device; for i in $(seq 1 60); do [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1 ] && break; sleep 3; done; sleep 15
adb shell cmd uimode night yes; sleep 2
adb install -r $NEW >/dev/null 2>&1 || say INSTALL_FAILED
adb shell pm grant $PKG android.permission.READ_MEDIA_IMAGES
adb shell appops set $PKG MANAGE_EXTERNAL_STORAGE allow >/dev/null 2>&1
dump() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml $1 >/dev/null 2>&1; }
cap() { adb exec-out screencap -p > shots/real-$1.png; }
scan() { adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file://$1 >/dev/null 2>&1; }
tapt() { dump shots/cur.xml; XY=$(python3 ui.py find shots/cur.xml "$1" "$2"); if [ -z "$XY" ]; then say "NOT FOUND: $2 :: $(python3 ui.py texts shots/cur.xml | cut -c1-300)"; return 1; fi; adb shell input tap $XY; return 0; }
pulldb() { rm -rf dbc2; mkdir dbc2; for f in wlens.db wlens.db-wal wlens.db-shm; do adb exec-out run-as $PKG cat databases/$f > dbc2/$f 2>/dev/null; done; }
say "granted at start: $(adb shell dumpsys package $PKG | grep -c 'POST_NOTIFICATIONS: granted=true')"
prefs() { adb exec-out run-as $PKG cat shared_prefs/wlens_ocr.xml 2>/dev/null | grep -o 'indexNotif" value="[a-z]*"' ; }
adb shell mkdir -p /sdcard/Pictures/Screenshots; adb push v/Screenshot_links.png /sdcard/Pictures/Screenshots/a.png >/dev/null; scan /sdcard/Pictures/Screenshots/a.png
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 25
adb shell pm revoke $PKG android.permission.POST_NOTIFICATIONS 2>&1 | tee -a $L; sleep 1
say "after revoke granted=$(adb shell dumpsys package $PKG | grep -c 'POST_NOTIFICATIONS: granted=true')"
tapt has "الإعدادات"; sleep 3
dump shots/nt0.xml; cap nt0-settings
say "initial prefs: $(prefs)"
cat > tog.py <<'PY'
import re,sys,xml.etree.ElementTree as ET
ns=list(ET.parse(sys.argv[1]).iter('node'))
def b(n): return list(map(int,re.findall(r'\d+',n.get('bounds'))))
lab=[n for n in ns if (n.get('text') or '')==sys.argv[2]]
if not lab: print(''); sys.exit()
y=(b(lab[0])[1]+b(lab[0])[3])//2
sw=[n for n in ns if n.get('checkable')=='true' and abs((b(n)[1]+b(n)[3])//2-y)<160]
if sw: n=sw[0]; bb=b(n); print((bb[0]+bb[2])//2,(bb[1]+bb[3])//2,n.get('checked'))
PY
for round in 1 2; do
  dump shots/nt$round-a.xml; R=$(python3 tog.py shots/nt$round-a.xml "إشعار القراءة في الخلفية"); say "round $round toggle (x y checked): $R"
  set -- $R; adb shell input tap $1 $2; sleep 3
  dump shots/nt$round-b.xml; cap nt$round-after-tap
  say "round $round after tap: pkg_permissioncontroller_nodes=$(grep -c 'permissioncontroller' shots/nt$round-b.xml) texts=$(python3 ui.py texts shots/nt$round-b.xml | cut -c1-300)"
  if grep -q 'permissioncontroller' shots/nt$round-b.xml; then
    if [ $round = 2 ]; then python3 ui.py find shots/nt$round-b.xml exact "السماح" > /tmp/xy; else python3 ui.py find shots/nt$round-b.xml exact "عدم السماح" > /tmp/xy; fi
    say "dialog button at: $(cat /tmp/xy)"; adb shell input tap $(cat /tmp/xy); sleep 3
  fi
  dump shots/nt$round-c.xml; cap nt$round-final
  say "round $round final texts: $(python3 ui.py texts shots/nt$round-c.xml | cut -c1-300)"
  say "round $round granted=$(adb shell dumpsys package $PKG | grep -c 'POST_NOTIFICATIONS: granted=true') prefs=$(prefs)"
  tapt has "حسنًا" >/dev/null 2>&1; sleep 2
done
reopen() { adb shell am force-stop $PKG; sleep 2; adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 12; tapt has "الإعدادات"; sleep 3; dump shots/ro-$1.xml; cap ro-$1; say "reopen $1: toggle(x y checked)=$(python3 tog.py shots/ro-$1.xml 'إشعار القراءة في الخلفية') granted=$(adb shell dumpsys package $PKG | grep -c 'POST_NOTIFICATIONS: granted=true') prefs=$(prefs)"; }
reopen A-after-allow
adb shell pm revoke $PKG android.permission.POST_NOTIFICATIONS; sleep 2
reopen B-after-revoke-in-system
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS; sleep 2
reopen C-after-grant-in-system
cat $L
