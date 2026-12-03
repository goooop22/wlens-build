PKG=com.Wannoous.wlens
NEW=app/build/outputs/apk/debug/app-x86_64-debug.apk
mkdir -p shots
L=shots/miss.txt
say() { echo "$@" | tee -a $L; }
adb shell settings put global hide_error_dialogs 1
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
adb shell input keyevent KEYCODE_HOME
sleep 40
adb root; adb wait-for-device; sleep 4
enc() { python3 -c "import urllib.parse,sys;print(urllib.parse.quote(sys.argv[1]))" "$1"; }
adb uninstall $PKG >/dev/null 2>&1
adb install -r $NEW >/dev/null 2>&1 || say "INSTALL_FAILED"
adb shell pm grant $PKG android.permission.READ_MEDIA_IMAGES
adb shell appops set $PKG MANAGE_EXTERNAL_STORAGE allow >/dev/null 2>&1
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 15
adb shell am force-stop $PKG; sleep 2
mkdir -p seeddb; for f in wlens.db wlens.db-wal wlens.db-shm; do adb exec-out run-as $PKG cat databases/$f > seeddb/$f 2>/dev/null; done
python3 seed2.py seeddb/wlens.db | tee -a $L
rm -f seeddb/wlens.db-wal seeddb/wlens.db-shm
adb push seeddb/wlens.db /data/local/tmp/seeded.db >/dev/null
adb shell "run-as $PKG sh -c 'mkdir -p databases files; rm -f databases/wlens.db databases/wlens.db-wal databases/wlens.db-shm; cp /data/local/tmp/seeded.db databases/wlens.db; touch files/perf_noscan'"
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 12
q() { # query, folder, label
  adb logcat -c
  F=""; [ -n "$2" ] && F="&folder=$(enc "$2")"
  adb shell am start -f 0x10008000 -n $PKG/com.wannoous.wlens.MainActivity -d "'wlens://search?q=$(enc "$1")$F'" >/dev/null 2>&1
  sleep 7
  say "QUERY [$1] folder=[$2] -> $(adb logcat -d | grep 'WLensSearch: q=' | grep -m1 'rawRows' | sed 's/.*WLensSearch: //') | $(adb logcat -d | grep 'WLensSearch: q=' | grep 'exact=' | tail -1 | sed 's/.*WLensSearch: //') | $(adb logcat -d | grep 'WLensPerf: similar' | tail -1 | sed 's/.*WLensPerf: //')"
}
# bare words that exist exactly (controls)
q "فاتورة" ""
q "تحويل" ""
# same words as a user would type them, but the shot has them with a prefix letter (ال / ب / و)
q "الفاتورة" ""
q "نتائج" ""
q "بنك" ""
q "رسالة" ""
q "حمد لله" ""
q "الحمد" ""
# 450 newer shots in Screenshots + 3 older in Other, all with the rare word
q "نادره" ""
q "نادره" "Other"
q "نادره قديمه" "Other"
adb logcat -d | grep -E "FATAL|AndroidRuntime" | head -5 >> $L
cat $L
