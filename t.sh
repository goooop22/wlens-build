APK=app/build/outputs/apk/debug/app-x86_64-debug.apk
test -f "$APK" || { echo "APK missing" >&2; exit 1; }
PKG=com.Wannoous.wlens
mkdir -p shots v
snap() { sleep 1; adb exec-out screencap -p </dev/null > /tmp/raw.png; echo "snap $1 raw=$(stat -c%s /tmp/raw.png)" >> shots/snaplog.txt; ffmpeg -loglevel error -y -i /tmp/raw.png -vf scale=540:-1 shots/$1.png </dev/null 2>>shots/snaplog.txt || true; }
dump() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml shots/ui-$1.xml >/dev/null 2>&1; }
tapany() { for lbl in "$@"; do if python3 tap.py "$lbl" >/dev/null 2>&1; then return 0; fi; done; return 1; }
adb shell settings put global hide_error_dialogs 1
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
adb shell input keyevent KEYCODE_HOME
sleep 45
adb root; adb wait-for-device; sleep 4
adb install -r $APK
adb shell pm grant $PKG android.permission.READ_MEDIA_IMAGES

# --- generate and push test screenshots ---
pip3 install -q pillow arabic-reshaper python-bidi 2>>shots/pip.log || pip3 install -q --break-system-packages pillow arabic-reshaper python-bidi 2>>shots/pip.log
python3 gen_images.py >> shots/gen.log 2>&1
adb shell mkdir -p /sdcard/Pictures/Screenshots
for f in v/Screenshot_*.png; do adb push "$f" /sdcard/Pictures/Screenshots/; done
for f in receipt chat links code note_en note_ar; do adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d "file:///sdcard/Pictures/Screenshots/Screenshot_$f.png" >/dev/null 2>&1; done
sleep 8
adb shell content query --uri content://media/external/images/media --projection _id:_display_name > shots/ids.txt 2>&1

# --- launch app, wait for indexing (6 images, OCR on emulator) ---
adb shell pm clear $PKG >/dev/null 2>&1
adb shell pm grant $PKG android.permission.READ_MEDIA_IMAGES
adb logcat -c
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1
for i in $(seq 1 40); do
  sleep 6
  dump wait
  if grep -q "جاري فهرسة" shots/ui-wait.xml 2>/dev/null; then echo "still indexing $i" >> shots/wait.log; fi
  if grep -qE "6 لقطة|6 shots" shots/ui-wait.xml 2>/dev/null; then
    if ! grep -q "جاري فهرسة" shots/ui-wait.xml 2>/dev/null; then echo "indexed at $i" >> shots/wait.log; break; fi
  fi
done
sleep 5
dump home; snap s-01-home

# --- search: English query ---
tapany "Search" "البحث" >/dev/null 2>&1; sleep 2
tapany "Search shot text" "ابحث" >/dev/null 2>&1; sleep 1
adb shell input text "Account"; sleep 5
dump search; snap s-02-search
grep -o "results matching\|نتائج مطابقة\|TRX-99120\|تحويل بنكي" shots/ui-search.xml | sort -u >> shots/checks.txt 2>&1

# --- open first result (receipt) ---
tapany "TRX" "receipt" >/dev/null 2>&1
sleep 4
dump detail; snap s-03-detail
grep -o "Account number\|رقم الحساب\|4520\|Reference" shots/ui-detail.xml | sort -u >> shots/checks.txt 2>&1
grep -oP '[\x{0600}-\x{06FF}]{4,}' shots/ui-detail.xml | sort -u | head -5 >> shots/checks.txt 2>&1
echo "ARABIC_IN_DETAIL=$(grep -cP '[\x{0600}-\x{06FF}]' shots/ui-detail.xml)" >> shots/checks.txt
tapany "Copy text" "نسخ النص" >/dev/null 2>&1; sleep 1; snap s-04-copy

# --- groups ---
adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 1
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 4
tapany "Collections" "المجموعات" >/dev/null 2>&1; sleep 3
dump groups; snap s-05-groups

# --- settings incl. developer section ---
tapany "Settings" "الإعدادات" >/dev/null 2>&1; sleep 3
dump settings; snap s-06-settings
adb shell input swipe 540 1700 540 500 >/dev/null 2>&1; sleep 1
adb shell input swipe 540 1700 540 500 >/dev/null 2>&1; sleep 1
adb shell input swipe 540 1700 540 500 >/dev/null 2>&1; sleep 1
dump settings2; snap s-07-settings-dev
grep -o "Wannoous\|عن المطور\|Developer" shots/ui-settings2.xml | sort -u >> shots/checks.txt 2>&1

# --- crash check ---
adb logcat -d | grep -E "FATAL|AndroidRuntime" -A15 | head -80 > shots/crash.txt 2>&1
adb logcat -d | grep -iE "WLensOCR|tesseract|traineddata|leptonica|Error opening" > shots/ocrlog.txt 2>&1
adb shell am force-stop $PKG
echo DONE > shots/done.txt
