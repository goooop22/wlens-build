PKG=com.Wannoous.wlens
NEW=app/build/outputs/apk/debug/app-x86_64-debug.apk
OLD=old/app/build/outputs/apk/debug/app-x86_64-debug.apk
mkdir -p shots; L=shots/hm.txt
say() { echo "$@" | tee -a $L; }
adb shell settings put global hide_error_dialogs 1 >/dev/null 2>&1
sleep 40
adb root; adb wait-for-device; sleep 3
dump() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml shots/$1.xml >/dev/null 2>&1; }
cap() { adb exec-out screencap -p > shots/real-$1.png; }
cnt() { adb shell "run-as $PKG sqlite3 databases/wlens.db 'SELECT count(*), sum(ocrDone), sum(length(text)), sum(category IS NOT NULL) FROM screenshots;'" 2>/dev/null | tr -d '\r'; }
grants() { adb shell pm grant $PKG android.permission.READ_MEDIA_IMAGES; adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS; adb shell appops set $PKG MANAGE_EXTERNAL_STORAGE allow >/dev/null 2>&1; }
python3 gen_many.py 150 | tee -a $L
adb uninstall $PKG >/dev/null 2>&1
adb install -r $OLD >/dev/null 2>&1 || say OLD_INSTALL_FAILED
grants
say "OLD pkg: $(adb shell dumpsys package $PKG | grep -E 'versionName|versionCode' | tr -s ' ' | tr '\n' ' ')"
adb shell mkdir -p /sdcard/Pictures/Screenshots
adb push v2/. /sdcard/Pictures/Screenshots/ >/dev/null 2>&1
adb shell 'for f in /sdcard/Pictures/Screenshots/p_*.png; do am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file://$f >/dev/null 2>&1; done'
sleep 3
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1
T0=$(date +%s)
for k in $(seq 1 30); do sleep 15; R=$(cnt); say "1.6 t=$(( $(date +%s)-T0 ))s rows|done|textchars|cat=$R"; D=$(echo "$R" | cut -d'|' -f2); [ -n "$D" ] && [ "$D" -ge 40 ] 2>/dev/null && break; done
adb shell am force-stop $PKG; sleep 3
BEFORE=$(cnt); say "BEFORE upgrade: $BEFORE"
adb shell "run-as $PKG sqlite3 databases/wlens.db 'SELECT id, ocrDone, length(text), ifnull(category,\"-\"), phash FROM screenshots WHERE ocrDone=1 ORDER BY id;'" 2>/dev/null | tr -d '\r' > shots/before-rows.txt
adb logcat -c
adb install -r $NEW >/dev/null 2>&1 && say "INSTALL_OVER_OK" || say "INSTALL_OVER_FAILED"
say "NEW pkg: $(adb shell dumpsys package $PKG | grep -E 'versionName|versionCode' | tr -s ' ' | tr '\n' ' ')"
adb shell am start -W -n $PKG/com.wannoous.wlens.MainActivity > shots/start-new.txt 2>&1; grep TotalTime shots/start-new.txt | tee -a $L
sleep 20; dump home; cap home1; say "HOME: $(python3 ui.py texts shots/home.xml | cut -c1-260)"
AFTER=$(cnt); say "AFTER upgrade (20s): $AFTER"
adb shell am force-stop $PKG; sleep 2
adb shell "run-as $PKG sqlite3 databases/wlens.db 'SELECT id, ocrDone, length(text), ifnull(category,\"-\"), phash FROM screenshots WHERE id IN (SELECT id FROM screenshots) ORDER BY id;'" 2>/dev/null | tr -d '\r' > shots/after-rows.txt
python3 - <<'PY' | tee -a shots/hm.txt
b = {l.split("|")[0]: l for l in open("shots/before-rows.txt") if l.strip()}
a = {l.split("|")[0]: l for l in open("shots/after-rows.txt") if l.strip()}
same = sum(1 for k in b if a.get(k) == b[k]); diff = [k for k in b if a.get(k) != b[k]]
print("ROWS read-before:", len(b), "identical after upgrade:", same, "changed:", diff[:5])
PY
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 45
S1=$(cnt); say "after 45s more: $S1"
adb logcat -d | grep -E "WLensSvc|WLensOCR|WLensUpdate" | sed 's/^.*W Lens//' | tail -5 | cut -c1-200 >> $L
# search
adb shell am start -f 0x10008000 -n $PKG/com.wannoous.wlens.MainActivity -d "'wlens://search?q=payment'" >/dev/null 2>&1; sleep 8; dump srch; cap search; say "SEARCH payment: $(python3 ui.py texts shots/srch.xml | cut -c1-300)"
# updates screen (sourced from raw URL, which now exists and says 1.6 code 12)
adb shell am start -f 0x10008000 -n $PKG/com.wannoous.wlens.MainActivity -d "'wlens://go?to=updates'" >/dev/null 2>&1; sleep 4
dump u0; X=$(python3 ui.py find shots/u0.xml has "Check for updates"); [ -n "$X" ] && adb shell input tap $X; sleep 8; dump u1; cap updates; say "UPDATES: $(python3 ui.py texts shots/u1.xml | cut -c1-300)"
adb logcat -d | grep -E "WLensUpdate" | tail -3 | cut -c1-220 >> $L
# groups screen (duplicate/phone suggestions) and a scroll
adb shell am start -f 0x10008000 -n $PKG/com.wannoous.wlens.MainActivity -d "'wlens://go?to=groups'" >/dev/null 2>&1; sleep 12; dump grp; cap groups; say "GROUPS: $(python3 ui.py texts shots/grp.xml | cut -c1-300)"
adb logcat -d | grep -E "FATAL|AndroidRuntime: Process|ANR in" | head -5 | tee -a $L
say "CRASH_LINES=$(adb logcat -d | grep -c 'FATAL EXCEPTION')"
cat $L
