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
crash() { n=$(adb logcat -d | grep -c -E 'FATAL EXCEPTION|ANR in|OutOfMemoryError'); if [ "$n" -gt 0 ]; then say "CRASH at $1"; adb logcat -d | grep -B2 -A40 -E 'FATAL EXCEPTION|ANR in|OutOfMemoryError' | head -90 > shots/crash-$1.txt; adb logcat -c; adb shell am force-stop $PKG; return 1; fi; return 0; }
python3 gen_big.py 10700 | tee -a $L
adb uninstall $PKG >/dev/null 2>&1
adb install -r $NEW >/dev/null 2>&1 || say INSTALL_FAILED
adb shell pm grant $PKG android.permission.READ_MEDIA_IMAGES; adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
adb shell appops set $PKG MANAGE_EXTERNAL_STORAGE allow >/dev/null 2>&1
adb shell mkdir -p /sdcard/Pictures/Screenshots
T0=$(date +%s); adb push v3/. /sdcard/Pictures/Screenshots/ >/dev/null 2>&1; say "pushed in $(( $(date +%s)-T0 ))s, files=$(nfiles)"
adb shell content call --uri content://media --method scan_volume --arg external_primary >/dev/null 2>&1
sleep 20
MS=$(adb shell content query --uri content://media/external/images/media --projection _id 2>/dev/null | wc -l); say "mediastore rows after scan_volume: $MS"
if [ "$MS" -lt 10000 ]; then T0=$(date +%s); adb shell "ls /sdcard/Pictures/Screenshots/b_*.jpg | xargs -n 1 -P 8 -I{} am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file://{} >/dev/null 2>&1"; say "fallback scan took $(( $(date +%s)-T0 ))s"; MS=$(adb shell content query --uri content://media/external/images/media --projection _id 2>/dev/null | wc -l); say "mediastore rows now: $MS"; fi
adb logcat -c
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1
for k in $(seq 1 40); do sleep 15; R=$(cnt); say "rows|done=$R"; D=$(echo "$R" | cut -d'|' -f1); [ -n "$D" ] && [ "$D" -ge 10600 ] 2>/dev/null && break; done
say "files on sdcard: $(nfiles); appop: $(adb shell appops get $PKG MANAGE_EXTERNAL_STORAGE | tr -d '\r')"
cap start
opendetail() { adb shell am start -f 0x10008000 -n $PKG/com.wannoous.wlens.MainActivity -d "'wlens://go?to=detail&name=$1'" >/dev/null 2>&1; sleep 7; }

ondetail() { texts | grep -c "Shot details"; }
inviewer() { texts | grep -c -E "Close| / "; }
mem() { adb shell dumpsys meminfo $PKG | grep -E "Java Heap|TOTAL PSS|TOTAL:" | head -2 | tr -s ' ' | tr '\n' ';'; }
gohome() { adb shell am force-stop $PKG; adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 10; }
opentile() { adb shell input tap 180 1200; sleep 3; }

say "=== V1: grid -> open -> DETAIL delete x25, 1s apart (all-files granted, 10.7k library, OCR running)"
gohome; opentile; say "detail: $(texts | cut -c1-140)"; cap V1_0; say "mem: $(mem)"
for i in $(seq 1 25); do r=$(tapt exact Delete); sleep 1; say "V1.$i del=$r rows=$(cnt) onDetail=$(ondetail)"; [ $((i % 8)) = 0 ] && say "mem: $(mem)"; crash V1.$i || { gohome; opentile; }; done
cap V1_end
say "=== V1b: DETAIL delete FAST x20 (0.5s)"
gohome; opentile; dumpx fast; X=$(python3 ui.py find shots/fast.xml exact Delete); say "btn $X"
for i in $(seq 1 20); do adb shell input tap $X; sleep 0.5; done; sleep 4; say "V1b rows=$(cnt) onDetail=$(ondetail) mem: $(mem)"; crash V1b
say "=== V1c: DETAIL delete + Undo alternating x10"
gohome; opentile
for i in $(seq 1 10); do r=$(tapt exact Delete); sleep 0.7; u=$(tapt exact Undo); sleep 1.2; say "V1c.$i del=$r undo=$u rows=$(cnt) onDetail=$(ondetail)"; crash V1c.$i || { gohome; opentile; }; done
say "=== V2: grid -> detail -> tap image -> FULL VIEWER delete x25"
gohome; opentile; adb shell input tap 540 700; sleep 2; say "viewer: $(texts | cut -c1-140)"; cap V2_0
for i in $(seq 1 25); do r=$(tapt exact Delete); sleep 1; say "V2.$i del=$r rows=$(cnt) viewer=$(inviewer) detail=$(ondetail)"; [ $((i % 8)) = 0 ] && say "mem: $(mem)"; crash V2.$i || { gohome; opentile; adb shell input tap 540 700; sleep 2; }; done
cap V2_end
say "=== V2b: FULL VIEWER delete FAST x20 (0.5s)"
gohome; opentile; adb shell input tap 540 700; sleep 2; dumpx fastv; X=$(python3 ui.py find shots/fastv.xml exact Delete); say "viewer btn $X"
for i in $(seq 1 20); do adb shell input tap $X; sleep 0.5; done; sleep 4; say "V2b rows=$(cnt) viewer=$(inviewer) mem: $(mem)"; cap V2b_end; crash V2b
say "=== V3: not granted, DETAIL delete with system dialog x6"
adb shell appops set $PKG MANAGE_EXTERNAL_STORAGE deny >/dev/null 2>&1
gohome; opentile
for i in $(seq 1 6); do
  r1=$(tapt exact Delete); sleep 2; r2=$(tapt has "Continue without it"); sleep 2; r3=$(tapt exact Allow); sleep 3
  say "V3.$i del=$r1 skip=$r2 allow=$r3 rows=$(cnt) onDetail=$(ondetail)"; cap V3_$i; crash V3.$i || { gohome; opentile; }
done
say "FATAL_TOTAL=$(adb logcat -d | grep -c -E 'FATAL EXCEPTION|ANR in|OutOfMemoryError')"
adb logcat -d | grep -E "AndroidRuntime|WLens|lowmemorykiller|has died" | grep -i -E "exception|error|crash|died|kill" | head -30 | tee -a $L
cat $L
