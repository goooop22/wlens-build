PKG=com.Wannoous.wlens
NEW=app/build/outputs/apk/debug/app-x86_64-debug.apk
BASE=base/app/build/outputs/apk/debug/app-x86_64-debug.apk
mkdir -p shots
L=shots/perf.txt
say() { echo "$@" | tee -a $L; }
adb shell settings put global hide_error_dialogs 1
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
adb shell input keyevent KEYCODE_HOME
sleep 40
adb root; adb wait-for-device; sleep 4
ls -l $NEW $BASE >> $L 2>&1
enc() { python3 -c "import urllib.parse,sys;print(urllib.parse.quote(sys.argv[1]))" "$1"; }
# 1) create a real DB with the app's schema, then seed 16000 rows into it
adb uninstall $PKG >/dev/null 2>&1
adb install -r $NEW >/dev/null 2>&1 || say "NEW_INSTALL_FAILED"
adb shell pm grant $PKG android.permission.READ_MEDIA_IMAGES
adb shell appops set $PKG MANAGE_EXTERNAL_STORAGE allow >/dev/null 2>&1
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 15
adb shell am force-stop $PKG; sleep 2
mkdir -p seeddb; for f in wlens.db wlens.db-wal wlens.db-shm; do adb exec-out run-as $PKG cat databases/$f > seeddb/$f 2>/dev/null; done
python3 seed.py seeddb/wlens.db 16000 | tee -a $L
rm -f seeddb/wlens.db-wal seeddb/wlens.db-shm
adb push seeddb/wlens.db /data/local/tmp/seeded.db >/dev/null
run_variant() {
  TAG=$1; APK=$2
  say "=== $TAG ==="
  adb uninstall $PKG >/dev/null 2>&1
  adb install -r $APK >/dev/null 2>&1 || say "${TAG}_INSTALL_FAILED"
  adb shell pm grant $PKG android.permission.READ_MEDIA_IMAGES
  adb shell appops set $PKG MANAGE_EXTERNAL_STORAGE allow >/dev/null 2>&1
  adb shell "run-as $PKG sh -c 'mkdir -p databases files; cp /data/local/tmp/seeded.db databases/wlens.db; touch files/perf_noscan'" 
  adb logcat -c
  adb shell am start -W -n $PKG/com.wannoous.wlens.MainActivity > shots/perf-$TAG-start.txt 2>&1
  grep -E "TotalTime|WaitTime" shots/perf-$TAG-start.txt | tee -a $L
  sleep 14
  adb logcat -d | grep WLensPerf > shots/perf-$TAG-log0.txt
  say "$TAG first_full_list: $(grep -m1 'n=16000' shots/perf-$TAG-log0.txt)"
  say "$TAG list_emits_in_first_14s: $(grep -c 'shots emit' shots/perf-$TAG-log0.txt)"
  adb shell dumpsys meminfo $PKG | grep -E "Java Heap|TOTAL PSS|TOTAL:" | head -3 | tee -a $L
  adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml shots/ui-perf-$TAG-home.xml >/dev/null 2>&1
  say "$TAG home_count_node: $(grep -oE 'text="[^"]*shots"' shots/ui-perf-$TAG-home.xml | head -2 | tr '\n' ' ')"
  # scroll jank
  adb shell dumpsys gfxinfo $PKG reset >/dev/null 2>&1
  for i in 1 2 3 4 5 6 7 8; do adb shell input swipe 540 1700 540 600 250; sleep 0.4; done
  adb shell dumpsys gfxinfo $PKG | grep -E "Total frames rendered|Janky frames|50th percentile|90th percentile|95th percentile|99th percentile" | tee -a $L
  adb shell input keyevent KEYCODE_BACK; sleep 1
  # searches: exact word, two words, rare word, typo, english; first-render time from the render log
  for q in "تحويل" "تحويل مبلغ" "كهرباء" "تحويلل" "payment"; do
    adb logcat -c
    adb shell am start -f 0x10008000 -n $PKG/com.wannoous.wlens.MainActivity -d "'wlens://search?q=$(enc "$q")'" >/dev/null 2>&1
    sleep 8
    say "$TAG search: $(adb logcat -d | grep 'WLensPerf: search' | tail -1 | sed 's/.*WLensPerf: //')"
    say "$TAG render: $(adb logcat -d | grep -m1 'WLensPerf: render' | sed 's/.*WLensPerf: //')"
    say "$TAG similar: $(adb logcat -d | grep 'WLensPerf: similar' | tail -1 | sed 's/.*WLensPerf: //')"
    if [ "$q" = "تحويلل" ]; then
      sleep 4
      adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml shots/ui-perf-$TAG-typo.xml >/dev/null 2>&1
      say "$TAG chip_text: $(grep -oE 'text="[^"]*(similar results|نتائج مشابهة)[^"]*"' shots/ui-perf-$TAG-typo.xml | head -2 | tr '\n' ' ')"
      adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1
      python3 - <<'PY' > shots/chip-xy.txt
import re,subprocess
PY
      adb shell input tap 540 400; sleep 3
      adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml shots/ui-perf-$TAG-typo2.xml >/dev/null 2>&1
      say "$TAG after_chip_tap: $(grep -oE 'text="[^"]*(Similar results|Hide similar|نتائج مشابهة|إخفاء)[^"]*"' shots/ui-perf-$TAG-typo2.xml | head -3 | tr '\n' ' ')"
    fi
  done
  # result cap: common word with 400+ matches, cap 400 / 100 / 50 (NEW variant only)
  if [ "$TAG" = "NEW" ]; then
    for cap in 400 100 50 400 100 50; do
      adb shell "run-as $PKG sh -c 'echo $cap > files/perf_cap'"
      adb logcat -c
      adb shell am start -f 0x10008000 -n $PKG/com.wannoous.wlens.MainActivity -d "'wlens://search?q=$(enc "تحويل")'" >/dev/null 2>&1
      sleep 8
      say "CAP $cap: $(adb logcat -d | grep 'WLensPerf: search' | tail -1 | sed 's/.*WLensPerf: //') | $(adb logcat -d | grep -m1 'WLensPerf: render' | sed 's/.*WLensPerf: //')"
    done
    adb shell "run-as $PKG sh -c 'rm -f files/perf_cap'"
  fi
  # smart suggestions on the groups screen (phone count, duplicates)
  adb shell am start -f 0x10008000 -n $PKG/com.wannoous.wlens.MainActivity -d "'wlens://go?to=groups'" >/dev/null 2>&1
  sleep 14
  adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml shots/ui-perf-$TAG-groups.xml >/dev/null 2>&1
  say "$TAG groups_suggestions: $(grep -oE 'text="[^"]*(phone numbers|duplicate shots)[^"]*"' shots/ui-perf-$TAG-groups.xml | tr '\n' ' ')"
  adb logcat -d | grep -E "FATAL|AndroidRuntime" | head -5 >> $L
  adb shell am force-stop $PKG
}
run_variant BASE $BASE
run_variant NEW $NEW
cat $L
