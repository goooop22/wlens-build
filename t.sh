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
adb shell appops set $PKG MANAGE_EXTERNAL_STORAGE allow >/dev/null 2>&1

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

# --- upgrade test: install v1.1, let it index everything, then install v1.2 over it ---
pulldb() { mkdir -p shots/$1; for f in wlens.db wlens.db-wal wlens.db-shm; do adb exec-out run-as $PKG cat databases/$f > shots/$1/$f 2>/dev/null; done; }
OLD=old/app/build/outputs/apk/debug/app-x86_64-debug.apk
HAS_OLD=0
if [ -f "$OLD" ]; then
  HAS_OLD=1
  adb uninstall $PKG >/dev/null 2>&1
  adb install -r $OLD >/dev/null 2>&1 && check "V11_INSTALLED"
  adb shell pm grant $PKG android.permission.READ_MEDIA_IMAGES
adb shell appops set $PKG MANAGE_EXTERNAL_STORAGE allow >/dev/null 2>&1
  adb logcat -c
  adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1
  for i in $(seq 1 120); do
    sleep 10
    pulldb v11
    c=$(python3 dbtool.py count shots/v11 2>/dev/null | tr -d '(),' | awk '{print $1}')
    echo "v1.1 index poll $i: ocrDone=$c of $N" >> shots/snaplog.txt
    [ "${c:-0}" -ge "$N" ] && break
  done
  sleep 3; pulldb v11
  python3 dbtool.py dump shots/v11 shots/before.json >> shots/snaplog.txt 2>&1
  python3 dbtool.py cols shots/v11 > shots/v11-cols.txt 2>&1
  adb shell am force-stop $PKG
  adb logcat -c
  adb install -r $APK >/dev/null 2>&1 && check "V12_INSTALLED_OVER_V11"
  adb shell pm grant $PKG android.permission.READ_MEDIA_IMAGES
adb shell appops set $PKG MANAGE_EXTERNAL_STORAGE allow >/dev/null 2>&1
  adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1
  for i in $(seq 1 150); do
    sleep 10
    pulldb v12
    c=$(python3 dbtool.py count shots/v12 2>/dev/null | tr -d '(),' | awk '{print $1}')
    r=$(adb logcat -d | grep -c "queued full re-OCR")
    echo "v1.2 upgrade poll $i: ocrDone=$c requeued=$r" >> shots/snaplog.txt
    [ "$r" -ge 1 ] && [ "${c:-0}" -ge "$N" ] && break
  done
  sleep 3; pulldb v12
  python3 dbtool.py dump shots/v12 shots/after.json >> shots/snaplog.txt 2>&1
  python3 dbtool.py cols shots/v12 > shots/v12-cols.txt 2>&1
  adb logcat -d | grep -q "queued full re-OCR" && check "UPGRADE_HEAL_TRIGGERED"
  adb logcat -d | grep -q "reused text of exact copy" && check "EXACT_COPY_REUSED"
  python3 - >> shots/checks.txt 2>&1 <<'EOFPY'
import json
a=json.load(open('shots/after.json'))
x=a.get('Screenshot_chat_light.png',{}); y=a.get('Screenshot_chat_light_copy.png',{})
print("EXACT_COPY_TEXT_EQUAL", bool(x.get('text')) and x.get('text')==y.get('text') and x.get('category')==y.get('category'))
EOFPY
  grep -q "starred" shots/v12-cols.txt && grep -q "phash" shots/v12-cols.txt && check "UPGRADE_MIGRATION_COLUMNS_OK"
  adb logcat -d | grep -E "FATAL|AndroidRuntime" | head -5 >> shots/crash-upgrade.txt
else
  adb shell pm clear $PKG >/dev/null 2>&1
  sleep 4
  adb shell pm grant $PKG android.permission.READ_MEDIA_IMAGES
adb shell appops set $PKG MANAGE_EXTERNAL_STORAGE allow >/dev/null 2>&1
  adb logcat -c
fi
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1
for i in $(seq 1 100); do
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
tapany "Search…" "ابحث…" >/dev/null 2>&1; sleep 1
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
settap "Appearance" "المظهر"
dump apper; snap s-09-appearance
grep -q "Pure black\|الأسود النقي" shots/ui-apper.xml && check "APPEARANCE_SCREEN_OK"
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

# --- delete flow: PERMANENT delete from detail (in-app confirm + system dialog) ---
# MediaStore delete raises a SYSTEM dialog (android.providers.media.module) that must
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
  dump predel
  grep -q "My Shots\|لقطاتي" shots/ui-predel.xml && break
  adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2
done
for i in 1 2 3 4 5 6; do
  dump findsmall
  grep -q "small" shots/ui-findsmall.xml && break
  adb shell input swipe 540 1600 540 700 >/dev/null 2>&1; sleep 1
done
tapany "small" >/dev/null 2>&1; sleep 3
settap "Delete" "حذف"
sleep 1
dump delask
grep -q 'package="com.Wannoous.wlens"' shots/ui-delask.xml && grep -q "Delete permanently\|حذف نهائي" shots/ui-delask.xml && check "DELETE_ASKS_PERMANENT_CONFIRM"
python3 taplast.py "Delete" >/dev/null 2>&1 || python3 taplast.py "حذف" >/dev/null 2>&1
sleep 2; allowdlg; sleep 2
# back to home (app may stay on detail or pop to home after delete)
for i in 1 2 3; do
  dump postdel
  grep -q "My Shots\|لقطاتي" shots/ui-postdel.xml && break
  adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2
done
grep -q "My Shots\|لقطاتي" shots/ui-postdel.xml || { adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 4; }
# the shot must be gone from the index AND from MediaStore
pulldb deldb; python3 dbtool.py q shots/deldb "SELECT COUNT(*) FROM screenshots WHERE name='Screenshot_small.png'" >> shots/checks.txt 2>&1
python3 dbtool.py q shots/deldb "SELECT COUNT(*) FROM screenshots WHERE name='Screenshot_small.png'" | grep -q "(0,)" && check "DELETE_PERMANENT_GONE"
adb shell ls /sdcard/Pictures/Screenshots/Screenshot_small.png >/dev/null 2>&1 || check "FILE_PERMANENTLY_DELETED"
# the permanent delete removed a row: keep the poll target in sync (was counted before the delete)
N=$((N-1))
# Settings must have no Trash row anymore
tapany "Settings" "الإعدادات" >/dev/null 2>&1; sleep 3
dump setnotrash; snap s-14-settings-notrash
grep -q 'package="com.Wannoous.wlens"' shots/ui-setnotrash.xml && ! grep -q "Trash\|سلة المحذوفات" shots/ui-setnotrash.xml && check "SETTINGS_NO_TRASH_ROW"
adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2
allowdlg

# ================= v1.2 feature tests =================
go() { adb shell am start -f 0x10008000 -n $PKG/com.wannoous.wlens.MainActivity -d "'wlens://go?to=$1${2:+&$2}'" >> shots/amstart.txt 2>&1; sleep ${3:-6}; echo "go $1 $2: $(adb shell dumpsys activity activities | grep -m1 -i topResumedActivity)" >> shots/snaplog.txt; adb logcat -d -b crash >> shots/crash2.txt 2>&1; adb logcat -c -b crash; }
# --- chatFix migration: restore the OLD wrong state (file-manager shots filed as chats), clear the flag, relaunch ---
adb shell am force-stop $PKG; sleep 3
pulldb sim0
python3 - >> shots/snaplog.txt 2>&1 <<'EOFPY'
import sqlite3
con=sqlite3.connect('shots/sim0/wlens.db')
n=con.execute("UPDATE screenshots SET category='chats' WHERE name LIKE 'Screenshot_neg_%'").rowcount
print("SIM set neg shots to chats:", n)
con.commit(); con.execute("PRAGMA wal_checkpoint(TRUNCATE)"); con.close()
EOFPY
adb shell "run-as $PKG sh -c 'rm -f databases/wlens.db-wal databases/wlens.db-shm; sed -i /chatFix/d shared_prefs/wlens_ocr.xml'" >> shots/snaplog.txt 2>&1
adb shell "run-as $PKG sh -c 'cat > databases/wlens.db'" < shots/sim0/wlens.db
adb logcat -c
adb shell am start -f 0x10008000 -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1
for i in $(seq 1 60); do
  sleep 10
  pulldb sim1
  c=$(python3 dbtool.py count shots/sim1 2>/dev/null | tr -d '(),' | awk '{print $1}')
  r=$(adb logcat -d | grep -c "chatFix: queued")
  echo "chatFix poll $i: ocrDone=$c queued_log=$r" >> shots/snaplog.txt
  [ "$r" -ge 1 ] && [ "${c:-0}" -ge "$N" ] && break
done
adb logcat -d | grep "chatFix" >> shots/snaplog.txt
adb logcat -d | grep -q "chatFix: queued" && check "CHATFIX_MIGRATION_RAN"
python3 dbtool.py q shots/sim1 "SELECT name,category FROM screenshots WHERE name LIKE 'Screenshot_neg_%'" >> shots/checks.txt 2>&1
python3 dbtool.py q shots/sim1 "SELECT COUNT(*) FROM screenshots WHERE name LIKE 'Screenshot_neg_%' AND category IN ('chats','whatsapp','telegram','messenger','fblite')" | grep -q "(0,)" && check "CHATFIX_NEG_CLEARED"
pulldb now
python3 dbtool.py dump shots/now shots/now.json >> shots/snaplog.txt 2>&1
python3 - >> shots/checks.txt 2>&1 <<'PY'
import json,re
a=json.load(open('shots/now.json'))
exp={'Screenshot_app_wa.png':'whatsapp','Screenshot_app_tg.png':'telegram','Screenshot_app_ms.png':'messenger','Screenshot_app_fl.png':'fblite','Screenshot_app_other.png':'chats','Screenshot_app_ms_kbd.png':'messenger'}
for k,v in exp.items():
    got=a.get(k,{}).get('category')
    print(f"CHAT_APP {k} expected={v} got={got} {'OK' if got==v else 'FAIL'}")
exp2={'Screenshot_chat_dark.png':'chats','Screenshot_chat_light.png':'chats','Screenshot_chat_light_copy.png':'chats','Screenshot_chat_lastseen_ar.png':'chats','Screenshot_neardup.png':'chats'}
for k,v in exp2.items():
    got=a.get(k,{}).get('category')
    print(f"CHAT_GENERIC {k} expected={v} got={got} {'OK' if got==v else 'FAIL'}")
others=[k for k,v in a.items() if v['category'] in ('whatsapp','telegram','messenger','fblite') and k not in exp]
print("CHAT_APP_FALSE_POSITIVES=",others)
negs=[k for k in a if k.startswith('Screenshot_neg_')]
bad=[(k,a[k]['category']) for k in negs if a[k]['category'] in ('whatsapp','telegram','messenger','fblite','chats')]
print("NEG_FILEMANAGER_COUNT=",len(negs),"WRONGLY_CHATS=",bad, "NEG_OK" if negs and not bad else "NEG_FAIL")
withclock=[k for k,v in a.items() if "11:01" in (v.get('text') or '')]
print("STATUSBAR_CLOCK_IN_TEXT=",withclock,"STATUSBAR_EXCLUDED" if not withclock else "STATUSBAR_FAIL")
print("CHATS_FOUND=",sorted(k for k,v in a.items() if v['category'] in ('whatsapp','telegram','messenger','fblite','chats')))
def has(f,s): return s in (a.get(f,{}).get('text') or '')
print("OCR_RECEIPT_ACCOUNT", has('Screenshot_receipt.png','4520 8831') or has('Screenshot_receipt.png','4520'))
print("OCR_RECEIPT_AMOUNT", has('Screenshot_receipt.png','450'))
print("OCR_SMALL_250", has('Screenshot_small.png','250'))
print("OCR_CHATDARK_PHONE", has('Screenshot_chat_dark.png','01077881234'))
for n in ('01025879077','+201112345678','0122'):
    print("OCR_PHONES_HAS", n, has('Screenshot_phones.png', n))
print("PHASH_FILLED", sum(1 for v in a.values() if len(v.get('phash') or '')==64), "of", len(a))
PY
grep -q "CHAT_APP Screenshot_app_ms_kbd.png expected=messenger got=messenger OK" shots/checks.txt && check "CHAT_KBD_MESSENGER_OK"

# --- groups: per-app sections + categories ---
go groups
dump groups2; snap s-20-groups
for w in "WhatsApp" "Telegram" "Messenger" "Facebook Lite" "Chats" "Favorites" "Apps" "Categories"; do
  grep -q "text=\"$w\"" shots/ui-groups2.xml && check "GROUPS_HAS_$w" || check "GROUPS_MISSING_$w"
done

# --- favorites: star a shot, share text, favorites view ---
go detail "name=Screenshot_receipt.png"
dump detail2; snap s-21-detail
tapany "Favorite" >/dev/null 2>&1; sleep 2
snap s-22-detail-starred
pulldb st; python3 dbtool.py q shots/st "SELECT name,starred FROM screenshots WHERE starred=1" >> shots/checks.txt 2>&1
python3 dbtool.py q shots/st "SELECT COUNT(*) FROM screenshots WHERE starred=1" | grep -q "(1,)" && check "STAR_PERSISTED"
adb shell input swipe 270 1000 270 300 300; sleep 1; snap s-22b-detail-scrolled; tapany "Copy text" >/dev/null 2>&1 && check "COPY_TAPPED"; sleep 1; snap s-23-copied
tapany "Share text" >/dev/null 2>&1; sleep 3
dump sharetext; snap s-24-share-text
grep -qiE "intentresolver|chooser|ShareSheet|android:id/resolver" shots/ui-sharetext.xml && check "SHARE_TEXT_CHOOSER_OK"
adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2
go groups
tapany "Home" >/dev/null 2>&1; sleep 3
dump home-fav; snap s-25-home-chips
grep -q "★ Favorites" shots/ui-home-fav.xml && check "HOME_FAV_CHIP_OK"
tapany "★ Favorites" >/dev/null 2>&1; sleep 3
dump fav; snap s-26-favorites
grep -q 'text="Favorites"' shots/ui-fav.xml && grep -q "receipt" shots/ui-fav.xml && check "FAVORITES_VIEW_OK"

# --- smart text chips: tap-to-copy phone / code / link chips on the detail screen ---
go detail "name=Screenshot_phones.png"
dump chips1
grep -q "Tap any item to copy it" shots/ui-chips1.xml && grep -q "01025879077" shots/ui-chips1.xml && check "SMART_CHIP_PHONE"
tapany "01025879077" >/dev/null 2>&1; sleep 1
dump chips2
grep -q "Copied" shots/ui-chips2.xml && check "SMART_CHIP_COPY"
go detail "name=Screenshot_code.png"
dump chips3
grep -q "Tap any item to copy it" shots/ui-chips3.xml && grep -q "884213" shots/ui-chips3.xml && check "SMART_CHIP_CODE"
go detail "name=Screenshot_links.png"
dump chips4
grep -q "Tap any item to copy it" shots/ui-chips4.xml && grep -q "example.com/article" shots/ui-chips4.xml && check "SMART_CHIP_LINK"

# --- re-read this shot: button on detail re-runs OCR, text survives ---
go detail "name=Screenshot_receipt.png"
settap "Re-read this shot" "إعادة قراءة اللقطة"
dump reread
grep -q "Reading\.\.\." shots/ui-reread.xml && check "REREAD_STARTED"
sleep 25
dump reread2
grep -q "Re-read this shot" shots/ui-reread2.xml && check "REREAD_DONE"
grep -q "تحويل بنكي" shots/ui-reread2.xml && check "REREAD_KEPT_TEXT"

# --- duplicates review ---
go dups
dump dups; snap s-27-dups
grep -qE "Group 1 of" shots/ui-dups.xml && check "DUPS_GROUPS_SHOWN"
grep -oE "Group 1 of [0-9]+|Delete [0-9]+ shots permanently|[0-9]+ shots · [0-9]+ MB" shots/ui-dups.xml | sort -u >> shots/checks.txt
grep -q "Original" shots/ui-dups.xml && grep -q "Duplicate" shots/ui-dups.xml && check "DUPS_LABELS_OK"
DN=$(grep -oE "Delete [0-9]+ shots" shots/ui-dups.xml | grep -oE "[0-9]+" | head -1)
tapany "Delete $DN shots permanently" >/dev/null 2>&1; sleep 3; allowdlg; sleep 3
dump dups-after; snap s-28-dups-after
# known dhash-identical synthetics (app_* grids and the links/note_ar/paragraph documents) share a raw phash but different OCR text; the UI's sameText gate keeps them out of groups, so exclude them from this raw-phash deletion assertion
DQ="SELECT COUNT(*) FROM screenshots WHERE name NOT LIKE 'Screenshot_app_%' AND name NOT IN ('Screenshot_links.png','Screenshot_note_ar.png','Screenshot_paragraph.png') AND phash IN (SELECT phash FROM screenshots WHERE phash != '' AND name NOT LIKE 'Screenshot_app_%' AND name NOT IN ('Screenshot_links.png','Screenshot_note_ar.png','Screenshot_paragraph.png') GROUP BY phash HAVING COUNT(*) > 1)"
pulldb dt; python3 dbtool.py q shots/dt "$DQ" >> shots/checks.txt 2>&1
python3 dbtool.py q shots/dt "$DQ" | grep -q "(0,)" && check "DUPS_DELETED_OK"
# similar shots: pair shown, nothing pre-selected, he picks one, confirm is permanent, then gone
dump dupssim; snap s-28b-similar
grep -q "Similar shots" shots/ui-dupssim.xml && grep -q "neardup" shots/ui-dupssim.xml && check "NEARDUP_PAIR_SHOWN"
grep -q 'text="Delete (0)"' shots/ui-dupssim.xml && check "NEARDUP_NOTHING_PRESELECTED"
tapany "neardup" >/dev/null 2>&1; sleep 2
dump dupssel
grep -q 'text="Delete (1)"' shots/ui-dupssel.xml && check "NEARDUP_SELECT_WORKS"
tapany "Delete (1)" >/dev/null 2>&1; sleep 2
dump dupsconf
grep -q "Delete permanently\|حذف نهائي" shots/ui-dupsconf.xml && check "NEARDUP_ASKS_PERMANENT_CONFIRM"
python3 taplast.py "Delete" >/dev/null 2>&1 || python3 taplast.py "حذف" >/dev/null 2>&1
sleep 2; allowdlg; sleep 3
dump dups-after2; snap s-28c-dups-empty
grep -q "No duplicate shots found" shots/ui-dups-after2.xml && check "DUPS_EMPTY_AFTER"
go settings
dump settings-v12; snap s-29-settings-top
grep -q "Duplicate shots" shots/ui-settings-v12.xml && check "SETTINGS_DUPS_ROW"

# --- reorder sections (real drag) ---
go reorder
dump reorder1; snap s-30-reorder
python3 - > shots/reorder-plan.txt 2>&1 <<'PY'
import re
import xml.etree.ElementTree as ET
ns=list(ET.parse('shots/ui-reorder1.xml').iter('node'))
hs=[]
for n in ns:
    if n.get('content-desc')=='drag':
        x1,y1,x2,y2=map(int,re.findall(r'\d+',n.get('bounds'))); hs.append(((x1+x2)//2,(y1+y2)//2))
names=[n.get('text') for n in ns if n.get('text') in ('WhatsApp','Telegram','Messenger','Facebook Lite')]
print(hs[0][0],hs[0][1],hs[1][1]-hs[0][1],'|'.join(names))
PY
cat shots/reorder-plan.txt >> shots/checks.txt
read HX HY STEP ORDER1 <<< "$(cat shots/reorder-plan.txt)"
adb shell input swipe $HX $HY $HX $((HY + STEP*2 + STEP/3)) 1500 >/dev/null 2>&1; sleep 2
dump reorder2; snap s-31-reordered
python3 - >> shots/checks.txt 2>&1 <<'PY'
import xml.etree.ElementTree as ET
ns=list(ET.parse('shots/ui-reorder2.xml').iter('node'))
names=[n.get('text') for n in ns if n.get('text') in ('WhatsApp','Telegram','Messenger','Facebook Lite')]
print("REORDER_AFTER_DRAG", '|'.join(names))
PY
tapany "Done" >/dev/null 2>&1; sleep 2
adb shell am force-stop $PKG; sleep 1
go groups
dump groups3; snap s-32-groups-reordered
python3 - >> shots/checks.txt 2>&1 <<'PY'
import xml.etree.ElementTree as ET
ns=list(ET.parse('shots/ui-groups3.xml').iter('node'))
names=[n.get('text') for n in ns if n.get('text') in ('WhatsApp','Telegram','Messenger','Facebook Lite')]
print("GROUPS_ORDER_AFTER_RESTART", '|'.join(names))
PY
adb shell run-as $PKG cat files/datastore/wlens_settings.preferences_pb 2>/dev/null | grep -a -o "sec_order.*" | head -c 120 >> shots/checks.txt; echo >> shots/checks.txt

# --- section locks with a real device PIN ---
adb shell locksettings set-pin 1234 >> shots/snaplog.txt 2>&1
go settings
settap "Lock specific sections"
dump lock1; snap s-33-lock-master
grep -q 'text="Receipts"' shots/ui-lock1.xml && check "LOCK_FLAT_LIST_STILL_THERE_FAIL" || check "LOCK_FLAT_LIST_GONE_OK"
settap "Add"
dump lockpick; snap s-33b-lock-picker
grep -q "Search sections" shots/ui-lockpick.xml && check "LOCK_PICKER_SEARCH_SHOWN"
grep -q 'text="Receipts"' shots/ui-lockpick.xml && check "LOCK_PICKER_LISTS_SECTIONS"
settap "Receipts"; sleep 1
dump lockpick2
grep -q 'text="Receipts"' shots/ui-lockpick2.xml && check "LOCK_PICKER_ROW_STAYS_FAIL" || check "LOCK_PICKER_ADD_WORKS"
adb shell input keyevent 4; sleep 2
dump lock2; snap s-34-lock-receipts
grep -q 'text="Receipts"' shots/ui-lock2.xml && check "LOCK_CHIP_SHOWN_OK"
pulldb x; adb shell run-as $PKG cat files/datastore/wlens_settings.preferences_pb 2>/dev/null | grep -a -o "sec_locked[^a-z]*[a-z,]*" | head -2 >> shots/checks.txt
adb shell run-as $PKG cat files/datastore/wlens_settings.preferences_pb 2>/dev/null | grep -aq "receipts" && check "LOCK_PREF_PERSISTED"
go groups
dump groups-locked; snap s-35-groups-locked
grep -q 'text="Locked"' shots/ui-groups-locked.xml && check "GROUPS_SHOWS_LOCKED"
tapany "Home" >/dev/null 2>&1; sleep 3
dump home-locked; snap s-36-home-locked
grep -q 'text="receipt"' shots/ui-home-locked.xml && check "LOCKED_SHOT_VISIBLE_ON_HOME_FAIL" || check "LOCKED_HIDDEN_ON_HOME"
adb shell am start -f 0x10008000 -n $PKG/com.wannoous.wlens.MainActivity -d "wlens://search?q=Account" >/dev/null 2>&1; sleep 8
dump search-locked; snap s-37-search-locked
grep -q "TRX-99120" shots/ui-search-locked.xml && check "LOCKED_LEAKS_IN_SEARCH_FAIL" || check "LOCKED_HIDDEN_IN_SEARCH"
go section "key=receipts"
dump sheet; snap s-38-lock-sheet
grep -q "Receipts is locked" shots/ui-sheet.xml && check "LOCK_SHEET_SHOWN"
tapany "Use device code" >/dev/null 2>&1; sleep 4
dump pin; snap s-39-pin-prompt
adb shell input text 1234; sleep 1; adb shell input keyevent KEYCODE_ENTER; sleep 5
dump unlocked; snap s-40-unlocked-section
grep -q 'text="receipt' shots/ui-unlocked.xml && check "UNLOCK_WITH_PIN_OK"
adb shell am force-stop $PKG; sleep 1
go section "key=receipts"
dump relocked; snap s-41-relocked
grep -q "Receipts is locked" shots/ui-relocked.xml && check "RELOCK_AFTER_RESTART_OK"
adb shell locksettings clear --old 1234 >> shots/snaplog.txt 2>&1

# --- v1.3 features ---
rel() { adb shell am force-stop $PKG; sleep 1; adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 7; }
rel; dump v13a; snap s-60-v13-home
grep -q 'Shots per row: 3' shots/ui-v13a.xml && check "LAYOUT_DEFAULT_3"
tapany "Shots per row: 3" >/dev/null 2>&1; sleep 2; dump v13b; snap s-61-layout-4
grep -q 'Shots per row: 4' shots/ui-v13b.xml && check "LAYOUT_CYCLE_3_TO_4"
tapany "Shots per row: 4" >/dev/null 2>&1; sleep 2; dump v13c; snap s-62-layout-1
grep -q 'Shots per row: 1' shots/ui-v13c.xml && check "LAYOUT_WRAPS_4_TO_1"
rel; dump v13d
grep -q 'Shots per row: 1' shots/ui-v13d.xml && check "LAYOUT_PERSISTED_AFTER_RESTART"
tapany "Shots per row: 1" >/dev/null 2>&1; sleep 1; tapany "Shots per row: 2" >/dev/null 2>&1; sleep 2
dump v13e; grep -q 'Shots per row: 3' shots/ui-v13e.xml && check "LAYOUT_BACK_TO_3"
# multi-select on home: long-press the first shot
python3 - > shots/lp.txt 2>&1 <<'EOFPY'
import re, xml.etree.ElementTree as ET
for n in ET.parse('shots/ui-v13e.xml').iter('node'):
    d = n.get('content-desc') or ''
    if d.startswith('Screenshot_'):
        x1,y1,x2,y2 = map(int, re.findall(r'\d+', n.get('bounds')))
        print((x1+x2)//2, (y1+y2)//2); break
EOFPY
read LX LY < shots/lp.txt
adb shell input swipe $LX $LY $LX $LY 900; sleep 2
dump v13f; snap s-63-select-one
grep -q 'content-desc="Share"' shots/ui-v13f.xml && grep -q 'text="Delete (1)"' shots/ui-v13f.xml && check "MULTISELECT_HOME_BAR_SHOWN"
tapany "Select all" >/dev/null 2>&1; sleep 2; dump v13g; snap s-64-select-all
grep -qE 'text="Delete \([0-9,]{2,}\)"' shots/ui-v13g.xml && check "MULTISELECT_SELECT_ALL"
tapany "Delete (" >/dev/null 2>&1 ; sleep 2
dump v13h; grep -q 'Delete permanently\|حذف نهائي' shots/ui-v13h.xml && check "MULTISELECT_DELETE_ASKS_PERMANENT_CONFIRM"
adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 1
# --- all-files access: in-app confirm stays, the SYSTEM dialog must NOT appear, delete is direct ---
adb shell appops set $PKG MANAGE_EXTERNAL_STORAGE allow >> shots/snaplog.txt 2>&1
adb shell am force-stop $PKG; sleep 1
go detail "name=Screenshot_note_en.png"
settap "Delete" "حذف"
sleep 1
dump af2
grep -q 'package="com.Wannoous.wlens"' shots/ui-af2.xml && grep -q "Delete permanently\|حذف نهائي" shots/ui-af2.xml && check "ALLFILES_ASKS_PERMANENT_CONFIRM"
python3 taplast.py "Delete" >/dev/null 2>&1 || python3 taplast.py "حذف" >/dev/null 2>&1
sleep 3
dump af3; snap s-88-allfiles-after-delete
if grep -q "providers.media.module" shots/ui-af3.xml; then check "ALLFILES_STILL_ASKED_SYSTEM"; else check "ALLFILES_NO_SYSTEM_DIALOG"; fi
allowdlg
pulldb af; python3 dbtool.py q shots/af "SELECT COUNT(*) FROM screenshots WHERE name='Screenshot_note_en.png'" | grep -q "(0,)" && check "ALLFILES_DIRECT_DELETED"
adb shell ls /sdcard/Pictures/Screenshots/Screenshot_note_en.png >/dev/null 2>&1 || check "ALLFILES_FILE_GONE"
adb shell appops set $PKG MANAGE_EXTERNAL_STORAGE deny >> shots/snaplog.txt 2>&1
for i in 1 2 3; do
  dump postaf
  grep -q "My Shots\|لقطاتي" shots/ui-postaf.xml && break
  adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2
done
# all-files ask now lives at delete time (the Settings card is gone): without the grant, deleting shows the in-app ask first; skipping it falls back to the per-delete system dialog
go detail "name=Screenshot_code.png"
sleep 1
dump afask; snap s-89-allfiles-ask
grep -q "Delete without the system prompt?" shots/ui-afask.xml && check "ALLFILES_ASK_SHOWN_ON_PHOTO_OPEN" || check "ALLFILES_ASK_MISSING"
tapany "Continue without it" >/dev/null 2>&1; sleep 2
settap "Delete" "حذف"
sleep 1
python3 taplast.py "Delete" >/dev/null 2>&1 || python3 taplast.py "حذف" >/dev/null 2>&1
sleep 3
dump afask2
grep -q "Delete without the system prompt?" shots/ui-afask2.xml && check "ALLFILES_ASK_AGAIN_AT_DELETE" || check "ALLFILES_NO_ASK_AT_DELETE_BAD"
tapany "Continue without it" >/dev/null 2>&1; sleep 3
dump afsys
grep -q "providers.media.module" shots/ui-afsys.xml && check "ALLFILES_SKIP_FALLS_BACK_TO_SYSTEM" || check "ALLFILES_SKIP_NO_SYSTEM_DIALOG"
allowdlg; sleep 2
pulldb afb; python3 dbtool.py q shots/afb "SELECT COUNT(*) FROM screenshots WHERE name='Screenshot_code.png'" | grep -q "(0,)" && check "ALLFILES_SYSTEM_DELETE_WORKS" || check "ALLFILES_SYSTEM_DELETE_FAILED"
# search inside a folder (debug deep link): matching folder finds it, other folder does not
adb shell am force-stop $PKG; sleep 1
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity -d "'wlens://search?q=%D8%A3%D8%AD%D9%85%D8%AF&folder=Pictures/Screenshots/'" >/dev/null 2>&1; sleep 8
dump v13i; snap s-65-folder-search-in
if grep -qP '<node[^>]*text="[^"]*[؀-ۿ][^"]*"[^>]*class="android.widget.TextView"' shots/ui-v13i.xml && ! grep -q "No matching results" shots/ui-v13i.xml; then check "FOLDER_SEARCH_FINDS_IN_FOLDER"; else check "FOLDER_SEARCH_FOUND_NOTHING_IN_FOLDER"; fi
adb shell am force-stop $PKG; sleep 1
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity -d "'wlens://search?q=%D8%A3%D8%AD%D9%85%D8%AF&folder=Nowhere/Else/'" >/dev/null 2>&1; sleep 8
dump v13j; snap s-66-folder-search-out
grep -q "No matching results" shots/ui-v13j.xml && check "FOLDER_SEARCH_EXCLUDES_OTHER_FOLDER" || check "FOLDER_SEARCH_LEAKS_OTHER_FOLDER"
# folder picker sheet + empty state with a folder chosen
adb shell am force-stop $PKG; sleep 1
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity -d "'wlens://search?q=&folder=Pictures/Screenshots/'" >/dev/null 2>&1; sleep 7
dump v13k; snap s-68-folder-empty-state
grep -q "shots in this folder" shots/ui-v13k.xml && check "FOLDER_EMPTY_STATE_SHOWN"
tapany "Search in a folder" >/dev/null 2>&1; sleep 3
dump v13l; snap s-69-folder-sheet
grep -q "Choose a folder to search in" shots/ui-v13l.xml && check "FOLDER_SHEET_SHOWN"
grep -q "All folders" shots/ui-v13l.xml && check "FOLDER_SHEET_HAS_ALL_FOLDERS"
adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 1
# scan-folder picker (Settings > search scope > Specific folders): a plain image (no "screenshot" in the name) in its own folder is skipped by the default scope, indexed after its folder is ticked, and kept after reset
ffmpeg -loglevel error -y -f lavfi -i "testsrc2=size=1080x2400:duration=0.1" -frames:v 1 /tmp/scanpick.png </dev/null 2>>shots/snaplog.txt
adb shell mkdir -p /sdcard/Pictures/TestScan
adb push /tmp/scanpick.png /sdcard/Pictures/TestScan/IMG_scanpick1.png >/dev/null
ffmpeg -loglevel error -y -f lavfi -i "color=c=gray:size=1080x2400,noise=alls=60:allf=t" -frames:v 1 /tmp/notext.png </dev/null 2>>shots/snaplog.txt
adb push /tmp/notext.png /sdcard/Pictures/TestScan/IMG_notext1.png >/dev/null
adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Pictures/TestScan/IMG_notext1.png >/dev/null 2>&1
adb push /tmp/scanpick.png /sdcard/Pictures/TestScan/Screenshot_namerule1.png >/dev/null
adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Pictures/TestScan/Screenshot_namerule1.png >/dev/null 2>&1
adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Pictures/TestScan/IMG_scanpick1.png >/dev/null 2>&1
sleep 2
adb shell am force-stop $PKG; sleep 1
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 12
pulldb sc0; python3 dbtool.py q shots/sc0 "SELECT COUNT(*) FROM screenshots WHERE name='IMG_scanpick1.png'" | grep -q "(0,)" && check "SCAN_DEFAULT_SKIPS_PLAIN_IMAGE" || check "SCAN_DEFAULT_INDEXED_PLAIN_IMAGE"
python3 dbtool.py q shots/sc0 "SELECT COUNT(*) FROM screenshots WHERE name='Screenshot_namerule1.png'" | grep -q "(0,)" && check "SCAN_NAME_RULE_GONE" || check "SCAN_NAME_RULE_STILL_INDEXES"
tapany "Settings" >/dev/null 2>&1; sleep 3
tapany "Screenshots only" >/dev/null 2>&1; sleep 4
dump scs; snap s-78-scan-sheet
grep -q "Choose folders to index" shots/ui-scs.xml && ! grep -q "All photos" shots/ui-scs.xml && check "SCAN_ROW_OPENS_SHEET_DIRECT" || check "SCAN_ROW_DID_NOT_OPEN_SHEET"
grep -q 'checked="true"' shots/ui-scs.xml && check "SCAN_DEFAULT_HAS_TICK" || check "SCAN_DEFAULT_NO_TICK"
grep -q "Select all" shots/ui-scs.xml && check "SCAN_SHEET_SELECT_ALL_ROW" || check "SCAN_SHEET_NO_SELECT_ALL"
grep -q "TestScan" shots/ui-scs.xml && check "SCAN_SHEET_LISTS_DEVICE_FOLDER" || check "SCAN_SHEET_FOLDER_MISSING"
tapany "TestScan" >/dev/null 2>&1; sleep 2
dump scs2; snap s-79-scan-sheet-ticked
grep -q "Choose folders to index" shots/ui-scs2.xml && check "SCAN_SHEET_TOGGLE_STAYS" || check "SCAN_SHEET_DISMISSED"
python3 lpress.py "Done" -1 50 >/dev/null 2>&1; sleep 3
dump scl; snap s-80-scope-label
grep -q "Specific folders" shots/ui-scl.xml && check "SCAN_SCOPE_LABEL_SET" || check "SCAN_SCOPE_LABEL_MISSING"
FOUND=0
for i in 1 2 3 4 5 6; do
  sleep 5
  pulldb sc1; python3 dbtool.py q shots/sc1 "SELECT COUNT(*) FROM screenshots WHERE name='IMG_scanpick1.png'" | grep -q "(1,)" && { FOUND=1; break; }
done
[ "$FOUND" = "1" ] && check "SCAN_PICKED_FOLDER_INDEXED" || check "SCAN_PICKED_FOLDER_NOT_INDEXED"
# text-free image: no garbage text may be saved for it (OCR confidence filter)
NT=""
for i in 1 2 3 4 5 6 7 8 9 10 11 12; do
  pulldb nt1; NT=$(python3 dbtool.py q shots/nt1 "SELECT ocrDone, length(text) FROM screenshots WHERE name='IMG_notext1.png'" | tr -d ' \n')
  echo "$NT" | grep -q "(1," && break
  sleep 5
done
echo "NOTEXT_ROW=$NT" >> shots/snaplog.txt
echo "$NT" | grep -q "(1,0)" && check "TEXTFREE_IMAGE_NO_TEXT" || check "TEXTFREE_IMAGE_HAS_TEXT_OR_PENDING"
# deleted-while-indexing: 30 plain images in the picked folder, delete one file while the pass is running; its row must be gone once the pass ends
for i in $(seq 1 30); do adb push /tmp/notext.png /sdcard/Pictures/TestScan/IMG_race$i.png >/dev/null; done
adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Pictures/TestScan >/dev/null 2>&1
for i in $(seq 1 30); do adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Pictures/TestScan/IMG_race$i.png >/dev/null 2>&1; done
sleep 2
adb shell am force-stop $PKG; sleep 1
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 6
adb shell rm /sdcard/Pictures/TestScan/IMG_race15.png
adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Pictures/TestScan/IMG_race15.png >/dev/null 2>&1
RP=""
for i in $(seq 1 24); do
  sleep 5
  pulldb rc1; RP=$(python3 dbtool.py q shots/rc1 "SELECT COUNT(*), SUM(CASE WHEN ocrDone=0 THEN 1 ELSE 0 END) FROM screenshots WHERE name LIKE 'IMG_race%'" | tr -d ' \n')
  echo "$RP" | grep -q "(29,0)" && break
done
echo "RACE_ROWS=$RP" >> shots/snaplog.txt
python3 dbtool.py q shots/rc1 "SELECT COUNT(*) FROM screenshots WHERE name='IMG_race15.png'" | grep -q "(0,)" && check "DELETED_DURING_PASS_ROW_GONE" || check "DELETED_DURING_PASS_ROW_STILL_THERE"
echo "$RP" | grep -q "(29,0)" && check "DELETED_DURING_PASS_REST_INDEXED" || check "DELETED_DURING_PASS_REST_INCOMPLETE"
for i in $(seq 1 30); do adb shell rm -f /sdcard/Pictures/TestScan/IMG_race$i.png; done
adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Pictures/TestScan >/dev/null 2>&1
# stalled "remaining" counter: unreadable (corrupt) images must not keep it above 0, and the pass must resume after the app is killed
for i in 1 2 3; do head -c 3000 /dev/urandom > /tmp/bad$i.png; adb push /tmp/bad$i.png /sdcard/Pictures/TestScan/IMG_bad$i.png >/dev/null; done
for i in $(seq 1 20); do adb push /tmp/notext.png /sdcard/Pictures/TestScan/IMG_res$i.png >/dev/null; done
for n in $(seq 1 3); do adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Pictures/TestScan/IMG_bad$n.png >/dev/null 2>&1; done
for n in $(seq 1 20); do adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Pictures/TestScan/IMG_res$n.png >/dev/null 2>&1; done
sleep 2
adb shell am force-stop $PKG; sleep 1
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 4
adb shell am force-stop $PKG; sleep 2
pulldb rk0; echo "KILL_MID_PASS_PENDING=$(python3 dbtool.py q shots/rk0 "SELECT COUNT(*) FROM screenshots WHERE name LIKE 'IMG_res%' AND ocrDone=0" | tr -d ' \n')" >> shots/snaplog.txt
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1
RS=""; T0=$(date +%s); DT=-1
for i in $(seq 1 30); do
  sleep 4
  pulldb rk1; RS=$(python3 dbtool.py q shots/rk1 "SELECT COUNT(*) FROM screenshots WHERE name LIKE 'IMG_res%' AND ocrDone=0" | tr -d ' \n')
  [ "$RS" = "(0,)" ] && { DT=$(( $(date +%s) - T0 )); break; }
done
echo "RESUME_SECONDS=$DT RES_PENDING=$RS" >> shots/snaplog.txt
[ "$RS" = "(0,)" ] && check "PASS_RESUMES_AFTER_KILL" || check "PASS_DID_NOT_RESUME_AFTER_KILL"
python3 dbtool.py q shots/rk1 "SELECT COUNT(*), SUM(CASE WHEN ocrDone=0 THEN 1 ELSE 0 END) FROM screenshots WHERE name LIKE 'IMG_bad%'" >> shots/snaplog.txt
python3 dbtool.py q shots/rk1 "SELECT COUNT(*), SUM(CASE WHEN ocrDone=0 THEN 1 ELSE 0 END) FROM screenshots WHERE name LIKE 'IMG_bad%'" | grep -q "(3, 3)" && check "BAD_IMAGES_STAY_PENDING" || check "BAD_IMAGES_NOT_INDEXED_OR_DONE"
sleep 6
adb exec-out run-as $PKG cat shared_prefs/wlens_ocr.xml > shots/ocrprefs.txt 2>/dev/null
BADIDS=$(python3 dbtool.py q shots/rk1 "SELECT id FROM screenshots WHERE name LIKE 'IMG_bad%'" | grep -oP '\d+')
ALLIN=1; [ -z "$BADIDS" ] && ALLIN=0
for id in $BADIDS; do grep -oP 'name="unreadable">[^<]*' shots/ocrprefs.txt | grep -qE "(>|,)$id(,|$)" || ALLIN=0; done
[ "$ALLIN" = "1" ] && check "BAD_IMAGES_MARKED_UNREADABLE" || check "BAD_IMAGES_NOT_MARKED"
dump rkui; snap s-82-remaining-after-bad
grep -q " left\"" shots/ui-rkui.xml && check "REMAINING_ROW_STILL_SHOWN" || check "REMAINING_REACHED_ZERO"
for i in 1 2 3; do adb shell rm -f /sdcard/Pictures/TestScan/IMG_bad$i.png; done
for i in $(seq 1 20); do adb shell rm -f /sdcard/Pictures/TestScan/IMG_res$i.png; done
adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Pictures/TestScan >/dev/null 2>&1
tapany "Settings" "الإعدادات" >/dev/null 2>&1; sleep 3
dump scr0; snap s-81a-before-scope-reset
tapany "Change" >/dev/null 2>&1; sleep 3
dump scr1; snap s-81b-scope-sheet
tapany "Screenshots folder only" >/dev/null 2>&1; sleep 2
python3 lpress.py "Done" -1 50 >/dev/null 2>&1; sleep 3
dump scr; snap s-81-scope-reset
grep -q "Screenshots only" shots/ui-scr.xml && check "SCAN_RESET_DEFAULT" || check "SCAN_RESET_FAILED"
adb exec-out run-as $PKG cat shared_prefs/wlens_ocr.xml > shots/scanprefs-after-reset.txt 2>/dev/null; grep -oE 'name="(scope|scanScope|scanMode|scanFolders)[^>]*>[^<]*' shots/scanprefs-after-reset.txt >> shots/snaplog.txt 2>&1
pulldb sc2; python3 dbtool.py q shots/sc2 "SELECT COUNT(*) FROM screenshots WHERE name='IMG_scanpick1.png'" | grep -q "(1,)" && check "SCAN_KEEPS_RESULTS_AFTER_RESET" || check "SCAN_RESET_DROPPED_RESULTS"
# interactive folder-scope test: real taps through the sheet, with TWO real folders on device
sleep 2
adb shell am force-stop $PKG; sleep 1
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 15
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity -d "'wlens://search?q=%D8%A3%D8%AD%D9%85%D8%AF'" >/dev/null 2>&1; sleep 8
tapany "Search in a folder" >/dev/null 2>&1; sleep 3
dump v13m; snap s-70-folder-sheet-tap
grep -q "Choose a folder to search in" shots/ui-v13m.xml && check "FOLDER_TAP_SHEET_OPENS" || check "FOLDER_TAP_SHEET_MISSING"
grep -q "TestScan" shots/ui-v13m.xml && check "FOLDER_SHEET_LISTS_SECOND_FOLDER" || check "FOLDER_SHEET_ONE_FOLDER_ONLY"
# tapping a folder row now TOGGLES it (multi-select) and keeps the sheet open; Done closes
tapany "TestScan" >/dev/null 2>&1; sleep 2
dump v13m2; snap s-71a-folder-toggle-stays
grep -q "Choose a folder to search in" shots/ui-v13m2.xml && check "FOLDER_TAP_KEEPS_SHEET_OPEN" || check "FOLDER_TAP_DISMISSED_SHEET"
python3 lpress.py "Done" -1 50 >/dev/null 2>&1; sleep 2
dump v13n; snap s-71-folder-tap-picked
grep -q "Searching in:" shots/ui-v13n.xml && grep -q "TestScan" shots/ui-v13n.xml && check "FOLDER_TAP_APPLIES_SCOPE" || check "FOLDER_TAP_SCOPE_NOT_APPLIED"
grep -q "No matching results" shots/ui-v13n.xml && check "FOLDER_TAP_RESTRICTS_RESULTS" || check "FOLDER_TAP_LEAKS_OTHER_FOLDERS"
tapany "Search in a folder" >/dev/null 2>&1; sleep 3
tapany "Screenshots" >/dev/null 2>&1; sleep 2
python3 lpress.py "Done" -1 50 >/dev/null 2>&1; sleep 2
dump v13o; snap s-72-folder-tap-back
if grep -q "2 folders" shots/ui-v13o.xml && grep -qP '<node[^>]*text="[^"]*[؀-ۿ][^"]*"[^>]*class="android.widget.TextView"' shots/ui-v13o.xml && ! grep -q "No matching results" shots/ui-v13o.xml; then check "FOLDER_MULTISELECT_FINDS"; else check "FOLDER_MULTISELECT_EMPTY"; fi
tapany "Search in a folder" >/dev/null 2>&1; sleep 3
tapany "All folders" >/dev/null 2>&1; sleep 2
python3 lpress.py "Done" -1 50 >/dev/null 2>&1; sleep 2
dump v13p; snap s-72b-folder-all-again
if grep -qP '<node[^>]*text="[^"]*[؀-ۿ][^"]*"[^>]*class="android.widget.TextView"' shots/ui-v13p.xml && ! grep -q "No matching results" shots/ui-v13p.xml; then check "FOLDER_BACK_TO_ALL_FINDS"; else check "FOLDER_BACK_TO_ALL_EMPTY"; fi
adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2
# bulk move/remove from the Home multiselect bar + undo snackbar (approved mock)
adb shell am force-stop $PKG; sleep 1
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 12
selN() { grep -oP '\K[0-9]+(?= shots selected)' shots/ui-$1.xml | head -1; }
snapK() { grep -oP "$2 \K[0-9]+" shots/ui-$1.xml | head -1; }
dbs() { pulldb $1; python3 bulkcheck.py snap shots/$1 shots/db-$1.txt >/dev/null 2>&1; }
# --- A: move 2 selected shots into Facebook Lite (home, All) ---
dbs bmA0
python3 lpress.py "Screenshot_" 0 900 >/dev/null 2>&1; sleep 2
python3 lpress.py "Screenshot_" 1 50 >/dev/null 2>&1; sleep 2
dump bmv0; snap s-73-bulk-bar
NSEL=$(selN bmv0); echo "bulk selected count shown: $NSEL" >> shots/snaplog.txt
grep -q "shots selected" shots/ui-bmv0.xml && check "BULK_COUNT_SHOWN" || check "BULK_COUNT_MISSING"
grep -q "Move to section" shots/ui-bmv0.xml && ! grep -q "Remove from section" shots/ui-bmv0.xml && check "BULK_MOVE_BUTTONS_SHOWN" || check "BULK_MOVE_BUTTONS_MISSING"
grep -qP 'text="Delete \(' shots/ui-bmv0.xml && check "BULK_DELETE_STILL_NUMBERED" || check "BULK_DELETE_NO_NUMBER"
tapany "Move to section" >/dev/null 2>&1; sleep 3
dump bmv1; snap s-74-move-sheet
grep -q "Move $NSEL shots to" shots/ui-bmv1.xml && check "MOVE_SHEET_SHOWN" || check "MOVE_SHEET_MISSING"
grep -q "App sections" shots/ui-bmv1.xml && grep -q "Remove from current section" shots/ui-bmv1.xml && check "MOVE_SHEET_CONTENT_OK" || check "MOVE_SHEET_CONTENT_MISSING"
python3 lpress.py "Facebook Lite" -1 50 >/dev/null 2>&1; sleep 2
dump bmv1s
KMOVE=$(snapK bmv1s "Moved")
dbs bmA1
RES=$(python3 bulkcheck.py moved shots/bmA0 shots/bmA1 "$NSEL" 2>&1); echo "MOVE: $RES sel=$NSEL snackbar=$KMOVE" >> shots/snaplog.txt
echo "$RES" | grep -q "^changed $NSEL matching $NSEL" && check "MOVE_APPLIED_STICKS_MANUAL" || check "MOVE_APPLY_MISMATCH_SEL${NSEL}_$(echo $RES | tr ' ' '_' | cut -c1-40)"
[ -n "$KMOVE" ] && [ "$KMOVE" = "$NSEL" ] && check "MOVE_SNACKBAR_COUNT_MATCHES_SELECTION" || check "MOVE_SNACKBAR_COUNT_MISMATCH_SEL${NSEL}_SNACK${KMOVE}"
# --- B: remove the shots in the Facebook Lite chip from that section ---
adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 1
adb shell dumpsys window | grep -q "mCurrentFocus.*wlens" || { adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 6; }
tapany "Facebook Lite" >/dev/null 2>&1; sleep 2
dbs bmB0
python3 lpress.py "Screenshot_" 0 900 >/dev/null 2>&1; sleep 2
python3 lpress.py "Screenshot_" 1 50 >/dev/null 2>&1; sleep 2
dump bmr0; snap s-75b-remove-bar
NSEL2=$(selN bmr0)
grep -q "Remove from section" shots/ui-bmr0.xml && check "REMOVE_BUTTON_ON_SECTION" || check "REMOVE_BUTTON_MISSING_ON_SECTION"
tapany "Remove from section" >/dev/null 2>&1; sleep 2
dump bmr; snap s-76-remove-snackbar
KREM=$(snapK bmr "Removed")
grep -q "Removed .* shots from the section" shots/ui-bmr.xml && check "REMOVE_SNACKBAR_SHOWN" || check "REMOVE_SNACKBAR_MISSING"
dbs bmB1
RES=$(python3 bulkcheck.py removed shots/bmB0 shots/bmB1 "$NSEL2" 2>&1); echo "REMOVE: $RES sel=$NSEL2 snackbar=$KREM" >> shots/snaplog.txt
echo "$RES" | grep -q "^changed $NSEL2 matching $NSEL2" && check "REMOVE_FROM_SECTION_APPLIED" || check "REMOVE_FROM_SECTION_MISMATCH_SEL${NSEL2}_$(echo $RES | tr ' ' '_' | cut -c1-40)"
[ -n "$KREM" ] && [ "$KREM" = "$NSEL2" ] && check "REMOVE_SNACKBAR_COUNT_MATCHES_SELECTION" || check "REMOVE_SNACKBAR_COUNT_MISMATCH_SEL${NSEL2}_SNACK${KREM}"
# --- C: move, then Undo: every row must return to its exact previous section ---
tapany "All" >/dev/null 2>&1; sleep 2
dbs bmC0
python3 lpress.py "Screenshot_" 0 900 >/dev/null 2>&1; sleep 2
python3 lpress.py "Screenshot_" 1 50 >/dev/null 2>&1; sleep 2
NSEL3=$(selN bmv0); dump bmc0; NSEL3=$(selN bmc0)
tapany "Move to section" >/dev/null 2>&1; sleep 3
python3 lpress.py "Facebook Lite" -1 50 >/dev/null 2>&1; sleep 1
dump bmv2; snap s-75-move-snackbar
KMOVE2=$(snapK bmv2 "Moved")
grep -q "Moved .* shots to" shots/ui-bmv2.xml && grep -q "Undo" shots/ui-bmv2.xml && check "MOVE_SNACKBAR_UNDO_SHOWN" || check "MOVE_SNACKBAR_MISSING"
[ -n "$KMOVE2" ] && [ "$KMOVE2" = "$NSEL3" ] && check "MOVE2_SNACKBAR_COUNT_MATCHES_SELECTION" || check "MOVE2_SNACKBAR_COUNT_MISMATCH_SEL${NSEL3}_SNACK${KMOVE2}"
dbs bmC1
tapany "Undo" >/dev/null 2>&1; sleep 2
dbs bmC2
RES=$(python3 bulkcheck.py same shots/bmC0 shots/bmC2 2>&1); echo "UNDO: $RES" >> shots/snaplog.txt
echo "$RES" | grep -q "^diff 0 " && check "MOVE_UNDO_RESTORES" || check "MOVE_UNDO_MISMATCH_$(echo $RES | tr ' ' '_' | cut -c1-60)"
python3 bulkcheck.py moved shots/bmC0 shots/bmC1 "$NSEL3" >/dev/null 2>&1 && check "MOVE2_APPLIED_BEFORE_UNDO" || check "MOVE2_NOT_APPLIED_BEFORE_UNDO"
# new shots while the app is open / in the background
FONT=$(find /usr/share/fonts -name 'NotoSans-Regular.ttf' | head -1)
ffmpeg -loglevel error -y -f lavfi -i color=c=white:s=1080x2400 -vf "drawtext=fontfile=$FONT:text='ZEBRAQUARTZ 7781':fontsize=90:x=80:y=600:fontcolor=black" -frames:v 1 v/new1.png </dev/null 2>>shots/snaplog.txt
ffmpeg -loglevel error -y -f lavfi -i color=c=white:s=1080x2400 -vf "drawtext=fontfile=$FONT:text='MANGOQUILL 5520':fontsize=90:x=80:y=700:fontcolor=black" -frames:v 1 v/new2.png </dev/null 2>>shots/snaplog.txt
rel
adb push v/new1.png /sdcard/Pictures/Screenshots/Screenshot_newshot1.png >/dev/null
adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Pictures/Screenshots/Screenshot_newshot1.png >/dev/null 2>&1
sleep 40; pulldb new1
adb shell input keyevent KEYCODE_HOME >/dev/null 2>&1; sleep 2
adb push v/new2.png /sdcard/Pictures/Screenshots/Screenshot_newshot2.png >/dev/null
adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Pictures/Screenshots/Screenshot_newshot2.png >/dev/null 2>&1
sleep 2
adb shell monkey -p $PKG -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1
sleep 40; pulldb new2
python3 - >> shots/checks.txt 2>&1 <<'EOFPY'
import sqlite3
def has(d, w):
    try:
        c = sqlite3.connect(f'shots/{d}/wlens.db')
        return c.execute("SELECT count(*) FROM screenshots WHERE text LIKE ?", (f'%{w}%',)).fetchone()[0]
    except Exception as e:
        return f'ERR {e}'
print("NEWSHOT_WHILE_APP_OPEN_INDEXED", has('new1', 'ZEBRAQUARTZ'))
print("NEWSHOT_AFTER_RESUME_INDEXED", has('new2', 'MANGOQUILL'))
EOFPY
# splash after the system killed the background process and restored the app
adb shell settings put global animator_duration_scale 1
adb shell settings put global transition_animation_scale 1
adb shell input keyevent KEYCODE_HOME >/dev/null 2>&1; sleep 2
adb shell am kill $PKG; sleep 2
adb shell pidof $PKG >/dev/null 2>&1 && check "KILL_DID_NOT_KILL" || check "PROCESS_KILLED_FOR_RESTORE"
adb shell "screenrecord --time-limit 7 --size 540x1200 /sdcard/sp2.mp4" >/dev/null 2>&1 &
sleep 1
adb shell monkey -p $PKG -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1
wait
adb pull /sdcard/sp2.mp4 shots/splash2.mp4 >/dev/null 2>&1
for t in 1.2 1.6 2.0 2.4 2.8 3.2 4.0 5.0; do
  ffmpeg -loglevel error -y -ss $t -i shots/splash2.mp4 -frames:v 1 -vf scale=360:-1 shots/spk-$t.png </dev/null 2>>shots/snaplog.txt
done
ffmpeg -loglevel error -y -i shots/spk-1.2.png -i shots/spk-1.6.png -i shots/spk-2.0.png -i shots/spk-2.4.png -i shots/spk-2.8.png -i shots/spk-3.2.png -i shots/spk-4.0.png -i shots/spk-5.0.png -filter_complex "hstack=inputs=8" shots/s-67-splash-after-kill-strip.png </dev/null 2>>shots/snaplog.txt
adb shell settings put global animator_duration_scale 0
adb shell settings put global transition_animation_scale 0

# --- splash: record the cold start ---
adb shell settings put global animator_duration_scale 1
adb shell settings put global transition_animation_scale 1
adb shell am force-stop $PKG; sleep 1
adb shell "screenrecord --time-limit 9 --size 540x1200 /sdcard/sp.mp4" >/dev/null 2>&1 &
sleep 1
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1
wait
adb pull /sdcard/sp.mp4 shots/splash.mp4 >/dev/null 2>&1
for t in 1.5 2.0 2.5 3.0 3.5 4.0 5.0 6.0; do
  ffmpeg -loglevel error -y -ss $t -i shots/splash.mp4 -frames:v 1 -vf scale=360:-1 shots/sp-$t.png </dev/null 2>>shots/snaplog.txt
done
ffmpeg -loglevel error -y -i shots/sp-1.5.png -i shots/sp-2.0.png -i shots/sp-2.5.png -i shots/sp-3.0.png -i shots/sp-3.5.png -i shots/sp-4.0.png -i shots/sp-5.0.png -i shots/sp-6.0.png -filter_complex "hstack=inputs=8" shots/s-50-splash-strip.png </dev/null 2>>shots/snaplog.txt
adb shell settings put global animator_duration_scale 0
adb shell settings put global transition_animation_scale 0

# --- dark + Arabic pass: the user's phone runs dark + Arabic; light/English missed real bugs ---
for i in 1 2 3; do
  dump predark
  grep -q "My Shots\|لقطاتي" shots/ui-predark.xml && break
  adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2
done
adb shell cmd uimode night yes
tapany "Settings" "الإعدادات" >/dev/null 2>&1; sleep 3
settap "App language" "لغة التطبيق"
tapany "العربية" >/dev/null 2>&1; sleep 3
dump dark-set; snap s-80-dark-ar-settings
grep -q "الإعدادات" shots/ui-dark-set.xml && check "DARK_AR_SETTINGS_OK"
tapany "الرئيسية" >/dev/null 2>&1; sleep 3
dump dark-home; snap s-81-dark-ar-home
grep -q "لقطاتي" shots/ui-dark-home.xml && check "DARK_AR_HOME_OK"
tapany "ابحث" >/dev/null 2>&1; sleep 3
dump dark-search; snap s-82-dark-ar-search
grep -q "ابحث" shots/ui-dark-search.xml && check "DARK_AR_SEARCH_OK"
tapany "المجموعات" >/dev/null 2>&1; sleep 3
dump dark-groups; snap s-83-dark-ar-groups
grep -q "المجموعات\|محادثات\|إيصالات" shots/ui-dark-groups.xml && check "DARK_AR_GROUPS_OK"
# open the first shot from Home (Home-tap flow) then tap the image for the fullscreen viewer
tapany "الرئيسية" >/dev/null 2>&1; sleep 3
dump dark-home2
python3 - > shots/dc.txt 2>&1 <<'EOFPY'
import re, xml.etree.ElementTree as ET
best=None
for n in ET.parse('shots/ui-dark-home2.xml').iter('node'):
    d = n.get('content-desc') or ''
    if d.startswith('Screenshot_'):
        x1,y1,x2,y2 = map(int, re.findall(r'\d+', n.get('bounds')))
        print((x1+x2)//2, (y1+y2)//2); break
EOFPY
if [ -s shots/dc.txt ]; then
  read DX DY < shots/dc.txt
  adb shell input tap $DX $DY; sleep 3
  dump dark-detail; snap s-84-dark-ar-detail
  grep -q "تفاصيل اللقطة" shots/ui-dark-detail.xml && check "DARK_AR_DETAIL_OK"
  python3 - > shots/dc2.txt 2>&1 <<'EOFPY'
import re, xml.etree.ElementTree as ET
best=None;barea=0
for n in ET.parse('shots/ui-dark-detail.xml').iter('node'):
    d = n.get('content-desc') or ''
    if d.startswith('Screenshot_'):
        x1,y1,x2,y2 = map(int, re.findall(r'\d+', n.get('bounds')))
        a=(x2-x1)*(y2-y1)
        if a>barea: barea=a; best=((x1+x2)//2,(y1+y2)//2)
if best: print(*best)
EOFPY
  if [ -s shots/dc2.txt ]; then
    read VX VY < shots/dc2.txt
    adb shell input tap $VX $VY; sleep 3
    dump dark-viewer; snap s-85-dark-ar-viewer
    grep -q "مشاركة" shots/ui-dark-viewer.xml && grep -q "حذف" shots/ui-dark-viewer.xml && check "DARK_AR_VIEWER_OK" || check "DARK_AR_VIEWER_MISSING"
    adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 1
  fi
  adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 1
else
  check "DARK_AR_NO_SHOT_ON_HOME"
fi
# search-tap flow in dark + Arabic: search via deep link, open the first result
adb shell am force-stop $PKG; sleep 1
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity -d "'wlens://search?q=%D8%A3%D8%AD%D9%85%D8%AF'" >/dev/null 2>&1; sleep 8
dump dark-searchtap; snap s-86-dark-ar-search-results
python3 - > shots/dc3.txt 2>&1 <<'EOFPY'
import re, xml.etree.ElementTree as ET
for n in ET.parse('shots/ui-dark-searchtap.xml').iter('node'):
    d = n.get('content-desc') or ''
    if d.startswith('Screenshot_'):
        x1,y1,x2,y2 = map(int, re.findall(r'\d+', n.get('bounds')))
        print((x1+x2)//2, (y1+y2)//2); break
EOFPY
if [ -s shots/dc3.txt ]; then
  read SX SY < shots/dc3.txt
  adb shell input tap $SX $SY; sleep 3
  dump dark-sdetail; snap s-87-dark-ar-search-detail
  grep -q "تفاصيل اللقطة" shots/ui-dark-sdetail.xml && check "DARK_AR_SEARCH_TAP_DETAIL_OK" || check "DARK_AR_SEARCH_TAP_NO_DETAIL"
  adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 1
else
  check "DARK_AR_SEARCH_TAP_NO_RESULT"
fi
# back to English for the remaining (English-oriented) checks
tapany "الإعدادات" >/dev/null 2>&1; sleep 3
settap "لغة التطبيق"
tapany "English" >/dev/null 2>&1; sleep 3
adb shell cmd uimode night no

# --- app lock: enable, relaunch, verify lock screen, then clear ---
for i in 1 2 3; do
  dump prelock
  grep -q "My Shots\|لقطاتي" shots/ui-prelock.xml && break
  adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2
done
tapany "Settings" "الإعدادات" >/dev/null 2>&1; sleep 3
adb shell locksettings set-pin 1234 >/dev/null 2>&1
settap "Lock the whole app" "قفل التطبيق بالكامل"
adb shell am force-stop $PKG; sleep 1
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 5
dump lock; snap s-15-applock
grep -q "Unlock\|فتح القفل\|افتح\|بصمة" shots/ui-lock.xml && check "APPLOCK_SCREEN_OK"
adb shell pm clear $PKG >/dev/null 2>&1
adb shell locksettings clear --old 1234 >/dev/null 2>&1

# --- OCR + crash logs ---
adb logcat -d | grep -iE "WLensOCR|WLensSearch|tesseract|traineddata|leptonica|paddle|Error opening" > shots/ocrlog.txt 2>&1
grep -q "paddle ready" shots/ocrlog.txt && check "PADDLE_INIT_OK"
grep -qi "paddle screenshot" shots/ocrlog.txt && check "PADDLE_OCR_USED"
grep -q "paddle error\|paddle init failed" shots/ocrlog.txt && check "PADDLE_HAD_ERRORS"
adb logcat -d | grep -E "FATAL|AndroidRuntime|F DEBUG|F libc|F \.Wannoous" -A15 | head -400 > shots/crash.txt 2>&1
grep -qE "FATAL EXCEPTION|signal [0-9]+ \(SIG" shots/crash.txt && check "NATIVE_OR_FATAL_CRASHES"
adb shell am force-stop $PKG
echo DONE > shots/done.txt
