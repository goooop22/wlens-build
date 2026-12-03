PKG=com.Wannoous.wlens
NEW=app/build/outputs/apk/debug/app-x86_64-debug.apk
mkdir -p shots; L=shots/hm.txt
say() { echo "$@" | tee -a $L; }
adb shell settings put global hide_error_dialogs 1 >/dev/null 2>&1
sleep 40
adb root; adb wait-for-device; sleep 4; adb shell "setprop persist.sys.locale ar-EG; stop; start"; adb wait-for-device; for i in $(seq 1 60); do [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1 ] && break; sleep 3; done; sleep 15
adb shell cmd uimode night yes; sleep 2
adb install -r $NEW >/dev/null 2>&1 || say INSTALL_FAILED
adb shell pm grant $PKG android.permission.READ_MEDIA_IMAGES
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
adb shell appops set $PKG MANAGE_EXTERNAL_STORAGE allow >/dev/null 2>&1
dump() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml $1 >/dev/null 2>&1; }
cap() { adb exec-out screencap -p > shots/real-$1.png; }
scan() { adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file://$1 >/dev/null 2>&1; }
tapt() { dump shots/cur.xml; XY=$(python3 ui.py find shots/cur.xml "$1" "$2"); if [ -z "$XY" ]; then say "NOT FOUND: $2 :: $(python3 ui.py texts shots/cur.xml | cut -c1-300)"; return 1; fi; adb shell input tap $XY; return 0; }
pulldb() { rm -rf dbc2; mkdir dbc2; for f in wlens.db wlens.db-wal wlens.db-shm; do adb exec-out run-as $PKG cat databases/$f > dbc2/$f 2>/dev/null; done; }
adb shell mkdir -p /sdcard/Pictures/Screenshots
for f in v/*.png; do adb push $f /sdcard/Pictures/Screenshots/$(basename $f) >/dev/null; scan /sdcard/Pictures/Screenshots/$(basename $f); done
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 150
dump shots/ns.xml; cap nostop-home; say "NOSTOP: $(python3 ui.py texts shots/ns.xml | cut -c1-260)"
adb shell input swipe 150 600 950 600 300; sleep 1; adb shell input swipe 150 600 950 600 300; sleep 1; dump shots/sw.xml; cap swiped-home; say "SWIPED: $(python3 ui.py texts shots/sw.xml | cut -c1-200)"
say "TXT: $(adb shell "run-as $PKG sqlite3 databases/wlens.db \"SELECT count(*), sum(length(text)>0), sum(text LIKE '%http%' OR text LIKE '%www%' OR text LIKE '%.com%') FROM screenshots;\"" 2>&1 | tr '\n' ' ')"
adb shell am force-stop $PKG; sleep 2; adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 15
for k in 1 2; do dump shots/hm$k.xml; cap early-home$k; sleep 20; done
say "EARLYHOME: $(python3 ui.py texts shots/hm2.xml | cut -c1-260)"
tapt exact "روابط"; sleep 3; cap early-links; dump shots/hl.xml; say "EARLYLINKS: $(python3 ui.py texts shots/hl.xml | cut -c1-200)"
adb shell input keyevent KEYCODE_BACK; sleep 2
adb shell am force-stop $PKG; sleep 2
say "SQL: $(adb shell "run-as $PKG sqlite3 databases/wlens.db \"UPDATE screenshots SET category='fblite' WHERE id=(SELECT id FROM screenshots WHERE category='chats' LIMIT 1); SELECT category,count(*) FROM screenshots GROUP BY 1;\"" 2>&1 | tr '\n' ' ')"
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 15
dump shots/ic-home.xml; cap ic-home; say "HOME: $(python3 ui.py texts shots/ic-home.xml | cut -c1-500)"
tapt exact "روابط"; sleep 4; dump shots/ic-links.xml; cap ic-links; say "LINKS: $(python3 ui.py texts shots/ic-links.xml | cut -c1-400)"
tapt has "المجموعات"; sleep 4; dump shots/ic-groups.xml; cap ic-groups; say "GROUPS: $(python3 ui.py texts shots/ic-groups.xml | cut -c1-500)"
tapt has "الرئيسية"; sleep 4
adb shell input tap 200 1300; sleep 4; dump shots/d1.xml; cap d1
adb shell input tap 540 900; sleep 3; dump shots/d2.xml; cap d2; say "VIEWER: $(python3 ui.py texts shots/d2.xml | cut -c1-300)"
cat > lowest.py <<'PY'
import re,sys,xml.etree.ElementTree as ET
best=None
for n in ET.parse(sys.argv[1]).iter('node'):
    if (n.get('text') or '')==sys.argv[2]:
        b=list(map(int,re.findall(r'\d+',n.get('bounds'))))
        if best is None or b[1]>best[1]: best=b
if best: print((best[0]+best[2])//2,(best[1]+best[3])//2)
PY
XY=$(python3 lowest.py shots/d2.xml "حذف"); say "DELETE_BTN at: $XY"
adb shell input tap $XY; sleep 0.5; cap d3; dump shots/d3.xml; XA=$(python3 lowest.py shots/d3.xml "تراجع"); say "UNDO_BAR_AT: $XA"; say "AFTER_DELETE: $(python3 ui.py texts shots/d3.xml | cut -c1-300)"
say "DIALOG_PRESENT: $(grep -c 'هل تريد حذف\|حذف اللقطة' shots/d3.xml)"
[ -n "$XA" ] && adb shell input tap $XA; sleep 2; cap d5; dump shots/d5.xml; say "AFTER_UNDO: $(python3 ui.py texts shots/d5.xml | cut -c1-200)"
cat $L
