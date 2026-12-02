PKG=com.Wannoous.wlens
NEW=app/build/outputs/apk/debug/app-x86_64-debug.apk
mkdir -p shots
L=shots/chip.txt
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
dump() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml shots/$1.xml >/dev/null 2>&1; cp shots/$1.xml shots/ui-$1.xml; adb exec-out screencap -p > shots/$1.png; }
tapany() { for lbl in "$@"; do if python3 tap.py "$lbl" >/dev/null 2>&1; then return 0; fi; done; return 1; }
settap() {
  for i in 1 2 3 4 5 6; do
    dump scroll
    for lbl in "$@"; do
      if grep -qF "text=\"$lbl\"" shots/ui-scroll.xml 2>/dev/null; then tapany "$@" >/dev/null 2>&1; sleep 2; return 0; fi
    done
    adb shell input swipe 540 1600 540 700 >/dev/null 2>&1; sleep 1
  done
  for i in 1 2 3 4 5 6; do
    dump scroll
    for lbl in "$@"; do
      if grep -qF "text=\"$lbl\"" shots/ui-scroll.xml 2>/dev/null; then tapany "$@" >/dev/null 2>&1; sleep 2; return 0; fi
    done
    adb shell input swipe 540 700 540 1600 >/dev/null 2>&1; sleep 1
  done
  tapany "$@" >/dev/null 2>&1; sleep 2
}
adb shell settings put global hide_error_dialogs 1

# Arabic + dark like his phone, set on the first launch so the seeded DB copy later does not touch it
adb shell cmd uimode night yes >/dev/null 2>&1
adb shell am start -f 0x10008000 -n $PKG/com.wannoous.wlens.MainActivity -d "'wlens://go?to=settings'" >/dev/null 2>&1; sleep 8
settap "App language" "لغة التطبيق"
tapany "العربية" >/dev/null 2>&1; sleep 3
dump c0-settings-ar
adb shell am force-stop $PKG; sleep 2
mkdir -p seeddb; for f in wlens.db wlens.db-wal wlens.db-shm; do adb exec-out run-as $PKG cat databases/$f > seeddb/$f 2>/dev/null; done
python3 seed.py seeddb/wlens.db 16000 | tee -a $L
rm -f seeddb/wlens.db-wal seeddb/wlens.db-shm
adb push seeddb/wlens.db /data/local/tmp/seeded.db >/dev/null
adb shell "run-as $PKG sh -c 'mkdir -p databases files; rm -f databases/wlens.db databases/wlens.db-wal databases/wlens.db-shm; cp /data/local/tmp/seeded.db databases/wlens.db; touch files/perf_noscan'"
tapt() { # tap center of the first node whose text contains $1 in dump $2
  python3 - "$1" shots/$2.xml <<'PY' > shots/xy.txt
import re,sys
s=open(sys.argv[2]).read()
for m in re.finditer(r'<node[^>]*text="([^"]*)"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',s):
    if sys.argv[1] in m.group(1):
        x1,y1,x2,y2=map(int,m.groups()[1:]); print((x1+x2)//2,(y1+y2)//2); break
PY
  XY=$(cat shots/xy.txt); [ -n "$XY" ] && adb shell input tap $XY && return 0; return 1; }
has() { grep -q "$1" shots/$2.xml; }
open() { adb logcat -c; adb shell am start -f 0x10008000 -n $PKG/com.wannoous.wlens.MainActivity -d "'wlens://search?q=$(enc "$1")'" >/dev/null 2>&1; sleep 14; }
open "تحويلل"
adb logcat -d | grep -E "WLensPerf|WLensSearch" > shots/chip-log1.txt
dump c1-typo-closed
sleep 12
adb logcat -d | grep -E "WLensPerf|WLensSearch" > shots/chip-log1b.txt
dump c1b-typo-closed-later
has "عرض نتائج مشابهة" c1-typo-closed && say "CHIP_AR_SHOWN" || say "CHIP_AR_MISSING"
has "نتائج مشابهة" c1-typo-closed && say "COUNT_IN_CHIP: $(grep -oE 'text="عرض نتائج مشابهة[^"]*"' shots/c1-typo-closed.xml | head -1)"
has "إخفاء النتائج المشابهة" c1-typo-closed && say "HIDE_CHIP_WRONGLY_SHOWN" || say "HEADING_NOT_SHOWN_WHEN_CLOSED_OK"
tapt "عرض نتائج مشابهة" c1-typo-closed && say "CHIP_TAPPED" || say "CHIP_TAP_FAILED"
sleep 3
dump c2-typo-open
has "إخفاء النتائج المشابهة" c2-typo-open && say "OPEN_HIDE_CHIP_SHOWN" || say "OPEN_HIDE_CHIP_MISSING"
has 'text="نتائج مشابهة"' c2-typo-open && say "OPEN_HEADING_SHOWN" || say "OPEN_HEADING_MISSING"
has "كلمات قريبة من كلمتك" c2-typo-open && say "OPEN_NOTE_SHOWN" || say "OPEN_NOTE_MISSING"
say "OPEN_CARD_COUNT: $(grep -c 'Screenshot_\|شاشة\|صورة' shots/c2-typo-open.xml)"
tapt "إخفاء النتائج المشابهة" c2-typo-open && say "HIDE_TAPPED" || say "HIDE_TAP_FAILED"
sleep 3
dump c3-typo-hidden
has "إخفاء النتائج المشابهة" c3-typo-hidden && say "HIDE_DID_NOT_CLOSE" || say "HIDE_CLOSED_OK"
has "عرض نتائج مشابهة" c3-typo-hidden && say "SHOW_CHIP_BACK_OK" || say "SHOW_CHIP_BACK_MISSING"
# open again, then a new search: must reset to closed
tapt "عرض نتائج مشابهة" c3-typo-hidden; sleep 3
open "تحويلل مبلغ"
dump c4-new-search
has "إخفاء النتائج المشابهة" c4-new-search && say "NOT_RESET_AFTER_NEW_SEARCH" || say "RESET_AFTER_NEW_SEARCH_OK"
has 'text="نتائج مشابهة"' c4-new-search && say "HEADING_STILL_SHOWN_AFTER_NEW_SEARCH" || say "HEADING_GONE_AFTER_NEW_SEARCH_OK"
adb logcat -d | grep -E "FATAL|AndroidRuntime" | head -5 >> $L
cat $L
