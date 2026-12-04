PKG=com.Wannoous.wlens
NEW=app/build/outputs/apk/debug/app-x86_64-debug.apk
mkdir -p shots; L=shots/hm.txt
say() { echo "$@" | tee -a $L; }
adb shell settings put global hide_error_dialogs 1 >/dev/null 2>&1
adb shell settings put global window_animation_scale 0; adb shell settings put global transition_animation_scale 0; adb shell settings put global animator_duration_scale 0
sleep 40
adb root; adb wait-for-device; sleep 3
adb uninstall $PKG >/dev/null 2>&1
adb install -r $NEW >/dev/null 2>&1 || say INSTALL_FAILED
adb shell pm grant $PKG android.permission.READ_MEDIA_IMAGES
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
adb shell appops set $PKG MANAGE_EXTERNAL_STORAGE allow >/dev/null 2>&1
jank() { adb shell dumpsys gfxinfo $PKG reset >/dev/null 2>&1; for i in 1 2 3 4 5 6 7 8; do adb shell input swipe 540 1700 540 600 250; sleep 0.4; done; adb shell dumpsys gfxinfo $PKG | grep -E "Total frames rendered|Janky frames:|50th percentile|90th percentile|99th percentile" | tr '\n' ' ' | tee -a $L; echo | tee -a $L; }
cpu() { adb shell top -b -n 2 -d 3 | grep -E "wlens|Wannoous" | tail -1 | tee -a $L; }
mem() { adb shell dumpsys meminfo $PKG | grep -E "Java Heap|Native Heap|TOTAL PSS" | head -3 | tr -s ' ' | tr '\n' '|' | tee -a $L; echo | tee -a $L; }
plog() { adb logcat -d | grep -E "WLensPerf|WLensQR|WLensSvc" > shots/$1.log; }
# ================= PHASE A: 16000 seeded rows, scanning off ================
say "=== A: 16000 rows (seeded), no scan ==="
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 15
adb shell am force-stop $PKG; sleep 2
mkdir -p seeddb; for f in wlens.db wlens.db-wal wlens.db-shm; do adb exec-out run-as $PKG cat databases/$f > seeddb/$f 2>/dev/null; done
python3 seed.py seeddb/wlens.db 16000 | tee -a $L
rm -f seeddb/wlens.db-wal seeddb/wlens.db-shm
adb push seeddb/wlens.db /data/local/tmp/seeded.db >/dev/null
adb uninstall $PKG >/dev/null 2>&1; adb install -r $NEW >/dev/null 2>&1; adb shell pm grant $PKG android.permission.READ_MEDIA_IMAGES; adb shell appops set $PKG MANAGE_EXTERNAL_STORAGE allow >/dev/null 2>&1
adb shell "run-as $PKG sh -c 'mkdir -p databases files; rm -f databases/wlens.db*; cp /data/local/tmp/seeded.db databases/wlens.db; touch files/perf_noscan'"
say "A db rows after copy: $(adb shell "run-as $PKG sqlite3 databases/wlens.db 'SELECT count(*) FROM screenshots;'" 2>&1 | tr -d '\r')"
adb logcat -c
adb shell am start -W -n $PKG/com.wannoous.wlens.MainActivity > shots/A-start.txt 2>&1; grep -E "TotalTime" shots/A-start.txt | tee -a $L
sleep 30
plog A-log
say "A derived-state timings:"; grep -E "typeIndex|dupGroups|nearPairs|shots emit" shots/A-log.log | sed 's/.*WLensPerf: //' | head -12 | tee -a $L
say "A idle:"; mem; cpu
say "A scroll jank (idle, 16000 rows):"; jank
adb shell am force-stop $PKG
# ================= PHASE B: real files, live indexing ================
say "=== B: real images indexed live ==="
python3 gen_many.py 500 | tee -a $L
adb uninstall $PKG >/dev/null 2>&1
adb install -r $NEW >/dev/null 2>&1 || say INSTALL2_FAILED
adb shell pm grant $PKG android.permission.READ_MEDIA_IMAGES
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
adb shell appops set $PKG MANAGE_EXTERNAL_STORAGE allow >/dev/null 2>&1
adb shell mkdir -p /sdcard/Pictures/Screenshots
adb push v2/. /sdcard/Pictures/Screenshots/ >/dev/null 2>&1
adb shell 'for f in /sdcard/Pictures/Screenshots/p_*.png; do am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file://$f >/dev/null 2>&1; done'
sleep 5
say "B mediastore rows: $(adb shell content query --uri content://media/external/images/media --projection _id 2>/dev/null | wc -l)"
adb logcat -c
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1
T0=$(date +%s)
cnt() { adb shell "run-as $PKG sqlite3 databases/wlens.db 'SELECT sum(ocrDone), count(*) FROM screenshots;'" 2>/dev/null | tr -d '\r'; }
sleep 45
say "B t=$(( $(date +%s)-T0 ))s read/total=$(cnt)"
say "B during indexing:"; cpu; mem
say "B scroll jank DURING indexing:"; jank
say "B t=$(( $(date +%s)-T0 ))s read/total=$(cnt)"
for k in $(seq 1 24); do sleep 30; R=$(cnt); say "B t=$(( $(date +%s)-T0 ))s read/total=$R"; case "$R" in 500\|500) break;; esac; done
plog B-log
say "B timings:"; grep -E "incremental|typeIndex done|dupGroups|nearPairs" shots/B-log.log | sed 's/.*WLensPerf: //' | head -40 | tee -a $L
say "B shots emits: $(grep -c 'shots emit' shots/B-log.log) ; typeIndex runs: $(grep -c 'typeIndex done' shots/B-log.log)"
adb logcat -d | grep -E "FATAL|ANR in" | head -3 | tee -a $L
# restart: cost of a pass with all rows known; then one new screenshot
adb shell am force-stop $PKG; sleep 2
adb logcat -c
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 40
plog B2-log
say "B2 restart pass (all rows known):"; grep -E "incremental|WLensQR" shots/B2-log.log | sed 's/.*WLens/WLens/' | head -20 | tee -a $L
adb logcat -c
python3 gen_many.py 3 >/dev/null; for i in 0 1 2; do cp v2/p_000$i.png v2/n_$i.png; done
adb push v2/n_0.png /sdcard/Pictures/Screenshots/Screenshot_new_1.png >/dev/null 2>&1
adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Pictures/Screenshots/Screenshot_new_1.png >/dev/null 2>&1
sleep 25
plog B3-log
say "B3 one new screenshot -> pass:"; grep -E "incremental" shots/B3-log.log | sed 's/.*WLensPerf: //' | head -12 | tee -a $L
dump_ui() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml shots/ui-home.xml >/dev/null 2>&1; }
dump_ui; adb exec-out screencap -p > shots/real-home.png
cat $L
