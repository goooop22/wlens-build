PKG=com.Wannoous.wlens
NEW=app/build/outputs/apk/debug/app-x86_64-debug.apk
mkdir -p shots; L=shots/feat.txt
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

PNG=com.Wannoous.wlens
snap() { rm -rf dbc2; mkdir dbc2; for f in wlens.db wlens.db-wal wlens.db-shm; do adb exec-out run-as $PKG cat databases/$f > dbc2/$f 2>/dev/null; done; }
scan() { adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file://$1 >/dev/null 2>&1; }
dump() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml $1 >/dev/null 2>&1; }


anr() { for k in 1 2 3; do dump shots/anr.xml; if grep -qi "isn't responding\|not responding" shots/anr.xml; then say "ANR dialog seen, tapping Wait"; XY=$(python3 - <<'PY'
import re,xml.etree.ElementTree as ET
for n in ET.parse('shots/anr.xml').iter('node'):
    if (n.get('text') or '')=='Wait':
        b=list(map(int,re.findall(r'\d+',n.get('bounds'))));print((b[0]+b[2])//2,(b[1]+b[3])//2)
PY
); adb shell input tap $XY; sleep 3; else break; fi; done; }

dump() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml $1 >/dev/null 2>&1; }
snap() { rm -rf dbc2; mkdir dbc2; for f in wlens.db wlens.db-wal wlens.db-shm; do adb exec-out run-as $PKG cat databases/$f > dbc2/$f 2>/dev/null; done; }
scan() { adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file://$1 >/dev/null 2>&1; }


tapt() { # tapt MODE TEXT -> dump, find, tap; echo whether found
  dump shots/cur.xml; XY=$(python3 ui.py find shots/cur.xml "$1" "$2")
  if [ -z "$XY" ]; then adb shell input swipe 540 1700 540 900 300; sleep 1; dump shots/cur.xml; XY=$(python3 ui.py find shots/cur.xml "$1" "$2"); fi
  if [ -z "$XY" ]; then say "NOT FOUND: $2"; return 1; fi
  adb shell input tap $XY; return 0; }
exists() { adb shell "[ -e '$1' ] && echo yes || echo no"; }
q() { snap; python3 dbtool.py q dbc2 "$1" 2>&1 | tail -6 | tee -a $L; }

# seed: three bank-like shots so one section exists, plus one shot to delete
cat > b.html <<'H'
<html dir="rtl"><body style="margin:0;background:#fff;font-family:sans-serif;width:1080px;height:2400px;font-size:46px;color:#111;padding:140px 60px"><p>رصيد حسابك الحالي ٤٥٢٠ جنيه</p><p>تحويل بنكي ناجح IBAN EG380019000500000000263180002</p><p>فودافون كاش تم شحن رصيد ٥٠ جنيه</p></body></html>
H
google-chrome --headless --no-sandbox --disable-gpu --hide-scrollbars --screenshot=b.png --window-size=1080,2400 b.html >/dev/null 2>&1
for n in secA secB secC delD; do adb push b.png /sdcard/Pictures/Screenshots/Screenshot_$n.png >/dev/null; scan /sdcard/Pictures/Screenshots/Screenshot_$n.png; done
adb shell am force-stop $PKG; sleep 2
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 50; anr
say "== categories of seeded shots"
q "select name,category,catManual,trashed,ocrDone from screenshots where name like '%secA%' or name like '%secB%' or name like '%secC%' or name like '%delD%'"
CAT=$(python3 -c "
import sqlite3
c=sqlite3.connect('file:dbc2/wlens.db?mode=ro',uri=True)
r=c.execute(\"select category from screenshots where name like '%secA%'\").fetchone()
print(r[0] if r and r[0] else '')")
say "section key used: [$CAT]"

# ---- A. remove from section
adb shell am start -f 0x10008000 -n $PKG/com.wannoous.wlens.MainActivity -d "'wlens://go?to=section&key=$CAT'" >/dev/null 2>&1; sleep 8; anr
adb exec-out screencap -p > shots/sec-1-list.png; dump shots/sec1.xml
say "SECTION list texts: $(python3 ui.py texts shots/sec1.xml)"
adb shell input tap 180 520; sleep 5; anr
adb exec-out screencap -p > shots/sec-2-detail.png
dump shots/sec2.xml; say "DETAIL (from section) texts: $(python3 ui.py texts shots/sec2.xml)"
NAME_BEFORE=$(python3 dupui.py dbg shots/sec2.xml >/dev/null 2>&1; echo)
if tapt has "Remove from section"; then
  sleep 1; adb exec-out screencap -p > shots/sec-3-snackbar.png; dump shots/sec3.xml
  say "AFTER REMOVE texts: $(python3 ui.py texts shots/sec3.xml)"
  q "select name,category,catManual from screenshots where name like '%sec%' order by name"
  say "files still on disk: A=$(exists /sdcard/Pictures/Screenshots/Screenshot_secA.png) B=$(exists /sdcard/Pictures/Screenshots/Screenshot_secB.png) C=$(exists /sdcard/Pictures/Screenshots/Screenshot_secC.png)"
  if tapt exact "Undo"; then sleep 2; say "UNDO tapped"; q "select name,category,catManual from screenshots where name like '%sec%' order by name"; else say "UNDO not found"; fi
else say "REMOVE BUTTON NOT SHOWN"; fi
adb exec-out screencap -p > shots/sec-4-after-undo.png

# ---- B. delete with undo (all-files access granted by appops)
say "all files access: $(adb shell appops get $PKG MANAGE_EXTERNAL_STORAGE)"
adb shell am start -f 0x10008000 -n $PKG/com.wannoous.wlens.MainActivity -d "'wlens://go?to=detail&name=delD'" >/dev/null 2>&1; sleep 8; anr
adb exec-out screencap -p > shots/del-1-detail.png
dump shots/del1.xml; say "DELETE detail texts: $(python3 ui.py texts shots/del1.xml)"
T0=$(date +%s.%N)
if tapt exact "Delete"; then
  sleep 1; adb exec-out screencap -p > shots/del-2-snackbar.png; dump shots/del2.xml
  say "AFTER DELETE (about 1.5s) texts: $(python3 ui.py texts shots/del2.xml)"
  q "select name,trashed from screenshots where name like '%delD%'"
  say "file exists during undo window: $(exists /sdcard/Pictures/Screenshots/Screenshot_delD.png)"
  if tapt exact "Undo"; then sleep 2; say "UNDO tapped at $(echo "$(date +%s.%N) - $T0" | bc 2>/dev/null)s"; q "select name,trashed from screenshots where name like '%delD%'"; say "file exists after undo: $(exists /sdcard/Pictures/Screenshots/Screenshot_delD.png)"; adb exec-out screencap -p > shots/del-3-after-undo.png; else say "UNDO not found"; fi
fi
# delete again and let the window expire
adb shell am start -f 0x10008000 -n $PKG/com.wannoous.wlens.MainActivity -d "'wlens://go?to=detail&name=delD'" >/dev/null 2>&1; sleep 6; anr
dump shots/del4.xml; XY=$(python3 ui.py find shots/del4.xml exact Delete); [ -z "$XY" ] && { adb shell input swipe 540 1700 540 900 300; sleep 1; dump shots/del4.xml; XY=$(python3 ui.py find shots/del4.xml exact Delete); }
adb shell input tap $XY; S=$(date +%s.%N)
sleep 1.5; dump shots/del5.xml; say "at ~2s snackbar present: $(python3 ui.py find shots/del5.xml has 'Undo')"
sleep 2.5; dump shots/del6.xml; say "at ~5s snackbar present: [$(python3 ui.py find shots/del6.xml has 'Undo')]"
sleep 3
say "file exists after expiry: $(exists /sdcard/Pictures/Screenshots/Screenshot_delD.png)"
q "select count(*) from screenshots where name like '%delD%'"
adb exec-out screencap -p > shots/del-4-after-expiry.png
adb logcat -d | grep -E "FATAL" | head -5 >> $L
cat $L
