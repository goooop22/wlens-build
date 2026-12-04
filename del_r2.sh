PKG=com.Wannoous.wlens
NEW=app/build/outputs/apk/debug/app-x86_64-debug.apk
mkdir -p shots; L=shots/del.txt
say() { echo "$@" | tee -a $L; }
adb shell settings put global hide_error_dialogs 1 >/dev/null 2>&1
sleep 40
adb root; adb wait-for-device; sleep 3
cap() { adb exec-out screencap -p > shots/real-$1.png; }
dumpx() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml shots/$1.xml >/dev/null 2>&1; }
texts() { dumpx cur; python3 ui.py texts shots/cur.xml | cut -c1-240; }
tapt() { dumpx cur; X=$(python3 ui.py find shots/cur.xml $1 "$2"); if [ -n "$X" ]; then adb shell input tap $X; echo ok; else echo miss; fi; }
taplast() { dumpx cur; X=$(python3 ui2.py shots/cur.xml "$1"); if [ -n "$X" ]; then adb shell input tap $X; echo ok; else echo miss; fi; }
cnt() { adb shell "run-as $PKG sqlite3 databases/wlens.db 'SELECT count(*), sum(ocrDone) FROM screenshots;'" 2>/dev/null | tr -d '\r'; }
nfiles() { adb shell 'ls /sdcard/Pictures/Screenshots | wc -l' | tr -d '\r'; }
crash() { n=$(adb logcat -d | grep -c 'FATAL EXCEPTION'); if [ "$n" -gt 0 ]; then say "CRASH at $1"; adb logcat -d | grep -B2 -A40 'FATAL EXCEPTION' | head -90 > shots/crash-$1.txt; adb logcat -c; adb shell am force-stop $PKG; return 1; fi; return 0; }
python3 gen_many.py 40 | tee -a $L
adb uninstall $PKG >/dev/null 2>&1
adb install -r $NEW >/dev/null 2>&1 || say INSTALL_FAILED
adb shell pm grant $PKG android.permission.READ_MEDIA_IMAGES; adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
adb shell appops set $PKG MANAGE_EXTERNAL_STORAGE allow >/dev/null 2>&1
adb shell mkdir -p /sdcard/Pictures/Screenshots
adb push v2/. /sdcard/Pictures/Screenshots/ >/dev/null 2>&1
adb shell 'for f in /sdcard/Pictures/Screenshots/p_*.png; do am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file://$f >/dev/null 2>&1; done'
sleep 3
adb logcat -c
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1
for k in $(seq 1 12); do sleep 8; R=$(cnt); say "rows|done=$R"; D=$(echo "$R" | cut -d'|' -f1); [ -n "$D" ] && [ "$D" -ge 40 ] 2>/dev/null && break; done
say "files on sdcard: $(nfiles); appop: $(adb shell appops get $PKG MANAGE_EXTERNAL_STORAGE | tr -d '\r')"
cap start
opendetail() { adb shell am start -f 0x10008000 -n $PKG/com.wannoous.wlens.MainActivity -d "'wlens://go?to=detail&name=$1'" >/dev/null 2>&1; sleep 7; }

ondetail() { texts | grep -c "Shot details"; }
gohome() { adb shell am force-stop $PKG; adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 8; }
opentile() { adb shell input tap 180 1200; sleep 3; }

say "=== A: all-files granted, open from grid tile, delete in detail x8 (neighbours known), slow"
gohome; opentile; say "detail: $(texts | cut -c1-160)"; cap A0
for i in 1 2 3 4 5 6 7 8; do r=$(tapt exact Delete); sleep 1.5; say "A$i tap=$r rows=$(cnt) files=$(nfiles) onDetail=$(ondetail)"; [ $i = 2 ] && cap A2; crash A$i || { gohome; opentile; }; done
say "=== A2: same, FAST (fixed coords, 0.4s gaps)"
gohome; opentile; dumpx fast; X=$(python3 ui.py find shots/fast.xml exact Delete); say "delete btn at: $X"
for i in 1 2 3 4 5 6 7 8; do adb shell input tap $X; sleep 0.4; done; sleep 3
say "A2 rows=$(cnt) files=$(nfiles) after: $(texts | cut -c1-200)"; cap A2end; crash A2
say "=== A3: ultra fast 0.1s gaps x6"
gohome; opentile; dumpx fast; X=$(python3 ui.py find shots/fast.xml exact Delete)
for i in 1 2 3 4 5 6; do adb shell input tap $X; sleep 0.1; done; sleep 4
say "A3 rows=$(cnt) files=$(nfiles) after: $(texts | cut -c1-200)"; cap A3end; crash A3

say "=== B: grid multi-select delete x3 rounds"
gohome; cap B0
for i in 1 2 3; do
  adb shell input swipe 180 1200 180 1200 900; sleep 1; adb shell input tap 540 1200; sleep 1; say "B$i sel: $(texts | cut -c1-140)"
  r=$(tapt exact Delete); sleep 1; say "B$i bar=$r dialog: $(texts | cut -c1-120)"; cap B$i
  r=$(taplast Delete); sleep 2.5; say "B$i confirm=$r rows=$(cnt) files=$(nfiles)"; crash B$i || gohome
done

say "=== C: all-files NOT granted, detail delete with system dialog x4"
adb shell appops set $PKG MANAGE_EXTERNAL_STORAGE deny >/dev/null 2>&1
gohome; say "appop now: $(adb shell appops get $PKG MANAGE_EXTERNAL_STORAGE | tr -d '\r')"; opentile
for i in 1 2 3 4; do
  r1=$(tapt exact Delete); sleep 2; say "C$i tapDelete=$r1 screen: $(texts | cut -c1-120)"; cap C${i}a
  r2=$(tapt has "Continue without it"); sleep 2; say "C$i skip=$r2 screen: $(texts | cut -c1-120)"; cap C${i}b
  r3=$(tapt exact Allow); sleep 3; say "C$i allow=$r3 rows=$(cnt) files=$(nfiles) screen: $(texts | cut -c1-120)"; cap C${i}c
  crash C$i || { gohome; opentile; }
done
say "FATAL_TOTAL=$(adb logcat -d | grep -c 'FATAL EXCEPTION')"
adb logcat -d | grep -E "AndroidRuntime|WLens" | grep -i -E "exception|error|crash" | head -20 | tee -a $L
cat $L
