APK=app/build/outputs/apk/debug/app-x86_64-debug.apk
test -f "$APK" || { echo "APK missing" >&2; exit 1; }
PKG=com.Wannoous.wlens
mkdir -p shots v
tapany() { for lbl in "$@"; do if python3 tap.py "$lbl" >/dev/null 2>&1; then return 0; fi; done; return 1; }
snap() { sleep 1; adb exec-out screencap -p </dev/null > /tmp/raw.png; echo "snap $1 raw=$(stat -c%s /tmp/raw.png)" >> shots/snaplog.txt; ffmpeg -loglevel error -y -i /tmp/raw.png -vf scale=540:-1 shots/$1.png </dev/null 2>>shots/snaplog.txt || true; }
dump() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml shots/ui-$1.xml >/dev/null 2>&1; }
check() { echo "$1" >> shots/checks.txt; }
# scroll down until a label is visible, then up if not found, then tap it (exact node text)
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
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
adb shell input keyevent KEYCODE_HOME
sleep 45
adb root; adb wait-for-device; sleep 4
adb install -r $APK
adb shell pm grant $PKG android.permission.READ_MEDIA_IMAGES

# --- synthetic battery ---
pip3 install -q pillow arabic-reshaper python-bidi 2>>shots/pip.log || pip3 install -q --break-system-packages pillow arabic-reshaper python-bidi 2>>shots/pip.log
python3 gen_images.py >> shots/gen.log 2>&1
adb shell mkdir -p /sdcard/Pictures/Screenshots
for f in v/Screenshot_*.png; do adb push "$f" /sdcard/Pictures/Screenshots/ >/dev/null; done

# --- REAL Arabic screenshots: Chrome rendering local Arabic HTML via adb reverse (real HarfBuzz shaping) ---
(cd w && python3 -m http.server 8901 >/dev/null 2>&1 &)
sleep 2
adb reverse tcp:8901 tcp:8901
# pass Chrome first-run once: launch, accept "Use without an account", dismiss sync/notifications
adb shell am start -n com.android.chrome/com.google.android.apps.chrome.Main >/dev/null 2>&1
sleep 10
tapany "Use without an account" "Continue without an account" >/dev/null 2>&1; sleep 5
tapany "No thanks" "NO THANKS" "Not now" "Skip" >/dev/null 2>&1; sleep 3
tapany "No thanks" "NO THANKS" "Not now" "Skip" >/dev/null 2>&1; sleep 2
adb shell am start -a android.intent.action.VIEW -d "http://localhost:8901/arabic_wiki.html" >/dev/null 2>&1
sleep 14
adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml shots/ui-webwiki.xml >/dev/null 2>&1
grep -qP '[؀-ۿ]{4}' shots/ui-webwiki.xml && echo "WEB_WIKI_DUMP_OK" >> shots/webchecks.txt || echo "WEB_WIKI_DUMP_FLAKEY(chrome-a11y)" >> shots/webchecks.txt
adb shell screencap -p /sdcard/Pictures/Screenshots/Screenshot_web_wiki.png
adb shell am start -a android.intent.action.VIEW -d "http://localhost:8901/arabic_news.html" >/dev/null 2>&1
sleep 14
adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml shots/ui-webnews.xml >/dev/null 2>&1
grep -qP '[؀-ۿ]{4}' shots/ui-webnews.xml && echo "WEB_NEWS_DUMP_OK" >> shots/webchecks.txt || echo "WEB_NEWS_DUMP_FLAKEY(chrome-a11y)" >> shots/webchecks.txt
adb shell screencap -p /sdcard/Pictures/Screenshots/Screenshot_web_bbc.png
adb shell input keyevent KEYCODE_HOME >/dev/null 2>&1

for f in $(adb shell ls /sdcard/Pictures/Screenshots/ | tr -d '\r'); do
  adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d "file:///sdcard/Pictures/Screenshots/$f" >/dev/null 2>&1
done
sleep 8
N=$(adb shell ls /sdcard/Pictures/Screenshots/ | wc -l | tr -d ' \r')
echo "IMAGES_ON_DEVICE=$N" > shots/checks.txt
cat shots/webchecks.txt >> shots/checks.txt 2>/dev/null || true
adb shell content query --uri content://media/external/images/media --projection _id:_display_name > shots/ids.txt 2>&1

# --- launch app, wait for full indexing ---
adb shell pm clear $PKG >/dev/null 2>&1
sleep 4
adb shell pm grant $PKG android.permission.READ_MEDIA_IMAGES
adb logcat -c
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1
for i in $(seq 1 55); do
  sleep 6
  dump wait
  if ! grep -q "package=\"$PKG\"" shots/ui-wait.xml 2>/dev/null; then
    echo "app not foreground at poll $i, relaunching" >> shots/wait.log
    adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1
    continue
  fi
  if grep -q "جاري فهرسة\|Indexing" shots/ui-wait.xml 2>/dev/null; then echo "still indexing $i" >> shots/wait.log; fi
  if grep -qE "$N (لقطة|shots)" shots/ui-wait.xml 2>/dev/null; then
    if ! grep -q "جاري فهرسة\|Indexing" shots/ui-wait.xml 2>/dev/null; then echo "indexed at $i" >> shots/wait.log; break; fi
  fi
done
sleep 5
dump home; snap s-01-home

# --- ground truth: pull the OCR index DB and report what was actually extracted ---
for f in wlens.db wlens.db-wal wlens.db-shm; do adb exec-out run-as $PKG cat databases/$f > shots/$f 2>/dev/null; done
python3 - >> shots/checks.txt 2>&1 <<'PY'
import sqlite3, re
try:
    con = sqlite3.connect('file:shots/wlens.db?mode=ro', uri=True)
    rows = con.execute("SELECT rowid, name, length(text), text FROM shots_fts").fetchall()
    wt = [r for r in rows if (r[2] or 0) > 20]
    ar = [r for r in wt if re.search(r'[؀-ۿ]', r[3] or '')]
    print(f"FTS_ROWS={len(rows)} WITH_TEXT={len(wt)} AR_ROWS={len(ar)}")
    for r in wt:
        words = re.findall(r'[؀-ۿ]{3,}(?: [؀-ۿ]{2,}){0,5}', r[3] or '')[:2]
        en = re.findall(r'[A-Za-z0-9][A-Za-z0-9 .#/-]{6,40}', r[3] or '')[:2]
        print(f"OCR {r[1]}: {r[2]}ch AR[{' | '.join(words)[:90]}] EN[{' | '.join(en)[:60]}]")
except Exception as e:
    print("DB_PULL_FAILED", repr(e))
PY

# --- English search via typed query ---
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 4
tapany "Search" "البحث" >/dev/null 2>&1; sleep 2
tapany "Search shot text" "ابحث" >/dev/null 2>&1; sleep 1
adb shell input keyevent KEYCODE_MOVE_END >/dev/null 2>&1
for i in $(seq 1 40); do adb shell input keyevent 67 >/dev/null 2>&1; done
adb shell input text "Account"; sleep 5
dump search-en; snap s-02-search-en
if grep -q "TRX-99120" shots/ui-search-en.xml; then check "EN_SEARCH_OK"; else check "EN_SEARCH_FAILED"; fi

# --- Arabic search via debug deep link (adb cannot type Arabic) ---
adb shell input keyevent KEYCODE_HOME >/dev/null 2>&1; sleep 1
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity -d "wlens://search?q=%D8%A3%D8%AD%D9%85%D8%AF" >/dev/null 2>&1
sleep 7
dump search-ar; snap s-03-search-ar
if grep -qP '<node[^>]*text="[^"]*[؀-ۿ][^"]*"[^>]*class="android.widget.TextView"' shots/ui-search-ar.xml; then check "AR_SEARCH_RESULT_TEXT_OK"; else check "AR_SEARCH_NO_TEXT_ROWS"; fi
if grep -q "No matching results" shots/ui-search-ar.xml; then check "AR_SEARCH_ZERO_RESULTS"; else check "AR_SEARCH_HAS_RESULTS"; fi

# --- open receipt detail: Arabic extraction evidence ---
for i in 1 2 3; do
  dump predetail
  grep -q "My Shots\|لقطاتي" shots/ui-predetail.xml && break
  adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2
done
tapany "receipt" >/dev/null 2>&1; sleep 4
dump detail; snap s-04-detail
grep -o "Account number\|4520\|Reference" shots/ui-detail.xml | sort -u >> shots/checks.txt 2>&1
ARB=$(grep -coP '<node[^>]*text="[^"]*[؀-ۿ]{4,}[^"]*"[^>]*class="android.widget.TextView"' shots/ui-detail.xml)
check "ARABIC_IN_DETAIL=$ARB"
grep -oP 'text="[^"]*[؀-ۿ]{4,}[^"]*"' shots/ui-detail.xml | sort -u | head -8 >> shots/checks.txt 2>&1

# --- copy text button ---
tapany "Copy text" "نسخ النص" >/dev/null 2>&1 && check "COPY_TAPPED"; sleep 1; snap s-05-copy

# --- back navigation: detail -> home, app must stay alive ---
adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2
dump back1
grep -q "My Shots\|لقطاتي" shots/ui-back1.xml && check "BACK_TO_HOME_OK"
adb shell pidof $PKG >/dev/null 2>&1 && check "APP_ALIVE_AFTER_BACK"

# --- groups screen ---
tapany "Collections" "المجموعات" >/dev/null 2>&1; sleep 3
dump groups; snap s-06-groups
grep -q "Receipts\|إيصالات\|Chats\|محادثات" shots/ui-groups.xml && check "GROUPS_OK"
tapany "Receipts" "إيصالات" >/dev/null 2>&1; sleep 3
dump grouplist; snap s-07-grouplist
grep -q "receipt" shots/ui-grouplist.xml && check "GROUP_OPEN_OK"
adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2

# --- settings: appearance section, appearance dialog, language switch, developer section ---
tapany "Settings" "الإعدادات" >/dev/null 2>&1; sleep 3
dump settings; snap s-08-settings
grep -q "Appearance\|المظهر" shots/ui-settings.xml && check "SETTINGS_APPEARANCE_SECTION_OK"
settap "Theme" "السمة"
dump apper; snap s-09-appearance
grep -q "Dark\|داكن\|Light\|فاتح" shots/ui-apper.xml && check "APPEARANCE_DIALOG_OK"
adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 1
# language switch to Arabic (row: 'App language', below Appearance section)
settap "App language" "لغة التطبيق"
dump lang; snap s-10-language
tapany "العربية" >/dev/null 2>&1; sleep 3
dump lang-ar; snap s-11-lang-arabic
grep -q "الإعدادات" shots/ui-lang-ar.xml && check "ARABIC_UI_OK"
# scroll to developer section (now in Arabic UI)
for i in 1 2 3 4; do adb shell input swipe 540 1700 540 500 >/dev/null 2>&1; sleep 1; done
dump settings2; snap s-12-settings-dev
grep -o "Wannoous\|عن المطور\|المطور" shots/ui-settings2.xml | sort -u >> shots/checks.txt 2>&1 && check "DEV_SECTION_OK"
snap s-13-dev-full
# back to English for remaining tests
settap "لغة التطبيق"
tapany "English" >/dev/null 2>&1; sleep 3

# --- trash flow: delete receipt from detail (immediate, no dialog), restore from trash ---
# MediaStore trash/untrash raises a SYSTEM dialog (android.providers.media.module) that must
# be accepted with Allow, and whose window steals uiautomator dumps (false greps via content-desc).
# allowdlg accepts it whenever present; app-state greps are package-guarded to the app window only.
allowdlg() {
  for i in 1 2 3 4 5; do
    adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml shots/ui-dlg.xml >/dev/null 2>&1
    if grep -q "providers.media.module" shots/ui-dlg.xml 2>/dev/null; then
      tapany "Allow" "سماح" "السماح" >/dev/null 2>&1; sleep 2
    else
      return 0
    fi
  done
}
for i in 1 2 3; do
  dump pretrash
  grep -q "My Shots\|لقطاتي" shots/ui-pretrash.xml && break
  adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2
done
tapany "receipt" >/dev/null 2>&1; sleep 3
settap "Delete" "حذف"
sleep 2; allowdlg; sleep 2
# back to home (app may stay on detail or pop to home after delete)
for i in 1 2 3; do
  dump postdel
  grep -q "My Shots\|لقطاتي" shots/ui-postdel.xml && break
  adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2
done
grep -q "My Shots\|لقطاتي" shots/ui-postdel.xml || { adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 4; }
tapany "Settings" "الإعدادات" >/dev/null 2>&1; sleep 3
settap "Trash" "سلة المحذوفات"
dump trash; snap s-14-trash
grep -q 'package="com.Wannoous.wlens"' shots/ui-trash.xml && grep -q 'text="receipt\|text="Receipt\|text="Screenshot_receipt' shots/ui-trash.xml && check "TRASH_HAS_ITEM"
tapany "receipt" >/dev/null 2>&1; sleep 1
tapany "Restore" "استعادة" >/dev/null 2>&1 && check "RESTORE_TAPPED"; sleep 2
allowdlg; sleep 2
dump trash2
if ! grep -q "Trash is empty\|فارغة" shots/ui-trash2.xml; then
  adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2
  settap "Trash" "سلة المحذوفات"
  dump trash2
fi
grep -q 'package="com.Wannoous.wlens"' shots/ui-trash2.xml && grep -q "Trash is empty\|فارغة" shots/ui-trash2.xml && check "RESTORE_VERIFIED"
adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 1
allowdlg

# --- upgrade-heal test: drop the engine-version pref, relaunch, expect one-time full re-OCR ---
# Simulates his phone: v1.0 DB rows marked done(-empty), v1.1 detects engine change, re-OCRs all.
adb shell run-as $PKG rm -f shared_prefs/wlens_ocr.xml 2>/dev/null
adb shell am force-stop $PKG; sleep 1
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 25
adb logcat -d | grep "queued full re-OCR" | tail -1
adb logcat -d | grep -q "queued full re-OCR" && check "UPGRADE_HEAL_TRIGGERED"
n=0
for i in $(seq 1 20); do
  sleep 10
  for f in wlens.db wlens.db-wal wlens.db-shm; do adb exec-out run-as $PKG cat databases/$f > shots/$f 2>/dev/null; done
  n=$(python3 -c "import sqlite3; con=sqlite3.connect('file:shots/wlens.db?mode=ro', uri=True); print(con.execute('SELECT COUNT(*) FROM shots_fts').fetchone()[0])" 2>/dev/null || echo 0)
  echo "heal poll $i: fts=$n" >> shots/snaplog.txt
  [ "$n" = "12" ] && break
done
[ "$n" = "12" ] && check "UPGRADE_HEAL_REOCR_OK"

# --- app lock: enable, relaunch, verify lock screen, then clear ---
for i in 1 2 3; do
  dump prelock
  grep -q "My Shots\|لقطاتي" shots/ui-prelock.xml && break
  adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2
done
tapany "Settings" "الإعدادات" >/dev/null 2>&1; sleep 3
settap "Lock app with fingerprint" "قفل التطبيق ببصمة الإصبع"
adb shell am force-stop $PKG; sleep 1
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 5
dump lock; snap s-15-applock
grep -q "Unlock\|فتح القفل\|افتح\|بصمة" shots/ui-lock.xml && check "APPLOCK_SCREEN_OK"
adb shell pm clear $PKG >/dev/null 2>&1

# --- OCR + crash logs ---
adb logcat -d | grep -iE "WLensOCR|WLensSearch|tesseract|traineddata|leptonica|paddle|Error opening" > shots/ocrlog.txt 2>&1
grep -q "paddle ready" shots/ocrlog.txt && check "PADDLE_INIT_OK"
grep -qi "paddle screenshot" shots/ocrlog.txt && check "PADDLE_OCR_USED"
grep -q "paddle error\|paddle init failed" shots/ocrlog.txt && check "PADDLE_HAD_ERRORS"
adb logcat -d | grep -E "FATAL|AndroidRuntime|F DEBUG|F libc|F \.Wannoous" -A15 | head -120 > shots/crash.txt 2>&1
grep -qE "FATAL EXCEPTION|signal [0-9]+ \(SIG" shots/crash.txt && check "NATIVE_OR_FATAL_CRASHES"
adb shell am force-stop $PKG
echo DONE > shots/done.txt
