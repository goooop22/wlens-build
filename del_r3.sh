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
python3 gen_many.py 300 | tee -a $L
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
for k in $(seq 1 20); do sleep 8; R=$(cnt); say "rows|done=$R"; D=$(echo "$R" | cut -d'|' -f1); [ -n "$D" ] && [ "$D" -ge 300 ] 2>/dev/null && break; done
say "files on sdcard: $(nfiles); appop: $(adb shell appops get $PKG MANAGE_EXTERNAL_STORAGE | tr -d '\r')"
cap start
opendetail() { adb shell am start -f 0x10008000 -n $PKG/com.wannoous.wlens.MainActivity -d "'wlens://go?to=detail&name=$1'" >/dev/null 2>&1; sleep 7; }

ondetail() { texts | grep -c "Shot details"; }
gohome() { adb shell am force-stop $PKG; adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 8; }
opentile() { adb shell input tap 180 1200; sleep 3; }

ondetail() { texts | grep -c "Shot details"; }
gohome() { adb shell am force-stop $PKG; adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 8; }
gosearch() { adb shell am start -f 0x10008000 -n $PKG/com.wannoous.wlens.MainActivity -d "'wlens://search?q=payment'" >/dev/null 2>&1; sleep 8; }
gogroups() { adb shell am start -f 0x10008000 -n $PKG/com.wannoous.wlens.MainActivity -d "'wlens://go?to=groups'" >/dev/null 2>&1; sleep 8; }
multisel() { # $1 label, taps two tiles at y1,y2, deletes via bar then dialog
  adb shell input swipe 540 $2 540 $2 900; sleep 1; adb shell input tap 540 $3; sleep 1; say "$1 sel: $(texts | cut -c1-110)"
  r=$(tapt exact Delete); sleep 1; say "$1 bar=$r dialog: $(texts | cut -c1-90)"; cap $1
  r=$(taplast Delete); sleep 3; say "$1 confirm=$r rows=$(cnt) files=$(nfiles)"; }
detaildel() { # $1 label, $2 count, $3 undo-every-other(1/0)
  for i in $(seq 1 $2); do r=$(tapt exact Delete); sleep 0.8
    if [ "$3" = 1 ] && [ $((i % 2)) = 0 ]; then u=$(tapt exact Undo); sleep 1; say "$1.$i del=$r undo=$u rows=$(cnt) onDetail=$(ondetail)"; else sleep 1.5; say "$1.$i del=$r rows=$(cnt) files=$(nfiles) onDetail=$(ondetail)"; fi
    crash $1.$i || return 1; done; return 0; }

say "=== S1: search results (query payment), multi-select delete x3 (all-files granted, OCR running)"
gosearch; cap S1_0; say "search: $(texts | cut -c1-200)"
for i in 1 2 3; do multisel S1_$i 900 1300; crash S1_$i || gosearch; done
say "=== S1b: search -> open result -> detail delete x6 with Undo on every 2nd"
gosearch; adb shell input tap 540 900; sleep 3; say "S1b detail: $(texts | cut -c1-120)"; cap S1b_0
detaildel S1b 6 1 || true
say "=== S2: section list (Receipts via Collections), multi-select delete x3"
gogroups; r=$(tapt exact Receipts); sleep 4; say "section open=$r: $(texts | cut -c1-160)"; cap S2_0
for i in 1 2 3; do multisel S2_$i 950 1300; crash S2_$i || { gogroups; tapt exact Receipts >/dev/null; sleep 4; }; done
say "=== S2b: section -> open tile -> detail delete x6 with Undo on every 2nd"
gogroups; tapt exact Receipts >/dev/null; sleep 4; adb shell input tap 300 1000; sleep 3; say "S2b detail: $(texts | cut -c1-120)"; cap S2b_0
detaildel S2b 6 1 || true
say "=== S3: grid, open tile -> detail delete x12 no undo, then x12 with undo, library still ~$(cnt)"
gohome; adb shell input tap 180 1200; sleep 3; detaildel S3a 12 0 || true
gohome; adb shell input tap 180 1200; sleep 3; detaildel S3b 12 1 || true
say "=== S4: not granted (system dialog), search multi-select x2"
adb shell appops set $PKG MANAGE_EXTERNAL_STORAGE deny >/dev/null 2>&1
gosearch
for i in 1 2; do adb shell input swipe 540 900 540 900 900; sleep 1; adb shell input tap 540 1300; sleep 1; r=$(tapt exact Delete); sleep 1; r2=$(taplast Delete); sleep 2; say "S4_$i bar=$r confirm=$r2 screen: $(texts | cut -c1-140)"; r3=$(tapt has "Continue without it"); sleep 2; say "S4_$i skip=$r3 screen: $(texts | cut -c1-100)"; r4=$(tapt exact Allow); sleep 3; say "S4_$i allow=$r4 rows=$(cnt) files=$(nfiles)"; cap S4_$i; crash S4_$i || gosearch; done
say "FATAL_TOTAL=$(adb logcat -d | grep -c 'FATAL EXCEPTION')"
adb logcat -d | grep -E "AndroidRuntime|WLens" | grep -i -E "exception|error|crash" | head -20 | tee -a $L
cat $L
