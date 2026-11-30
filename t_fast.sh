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


for f in $(adb shell ls /sdcard/Pictures/Screenshots/ | tr -d '\r'); do
  adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d "file:///sdcard/Pictures/Screenshots/$f" >/dev/null 2>&1
done
sleep 8
N=$(adb shell ls /sdcard/Pictures/Screenshots/ | wc -l | tr -d ' \r')
echo "IMAGES_ON_DEVICE=$N" > shots/checks.txt
pulldb() { mkdir -p shots/$1; for f in wlens.db wlens.db-wal wlens.db-shm; do adb exec-out run-as $PKG cat databases/$f > shots/$1/$f 2>/dev/null; done; }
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
adb shell pm clear $PKG >/dev/null 2>&1
sleep 4
adb shell pm grant $PKG android.permission.READ_MEDIA_IMAGES
adb logcat -c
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
exp={'Screenshot_app_wa.png':'whatsapp','Screenshot_app_tg.png':'telegram','Screenshot_app_ms.png':'messenger','Screenshot_app_fl.png':'fblite','Screenshot_app_other.png':'chats'}
for k,v in exp.items():
    got=a.get(k,{}).get('category')
    print(f"CHAT_APP {k} expected={v} got={got} {'OK' if got==v else 'FAIL'}")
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

# --- duplicates review ---
go dups
dump dups; snap s-27-dups
grep -qE "Group 1 of" shots/ui-dups.xml && check "DUPS_GROUPS_SHOWN"
grep -oE "Group 1 of [0-9]+|Move [0-9]+ shots to trash|[0-9]+ shots · [0-9]+ MB" shots/ui-dups.xml | sort -u >> shots/checks.txt
grep -q "Original" shots/ui-dups.xml && grep -q "Duplicate" shots/ui-dups.xml && check "DUPS_LABELS_OK"
DN=$(grep -oE "Move [0-9]+ shots" shots/ui-dups.xml | grep -oE "[0-9]+" | head -1)
tapany "Move $DN shots to trash" >/dev/null 2>&1; sleep 3; allowdlg; sleep 3
dump dups-after; snap s-28-dups-after
pulldb dt; python3 dbtool.py q shots/dt "SELECT COUNT(*) FROM screenshots WHERE trashed=1" >> shots/checks.txt 2>&1
python3 dbtool.py q shots/dt "SELECT COUNT(*) FROM screenshots WHERE trashed=1" | grep -q "($DN,)" && check "DUPS_TRASHED_OK"
grep -q "No duplicate shots found" shots/ui-dups-after.xml && check "DUPS_EMPTY_AFTER"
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
settap "Receipts"
dump lock2; snap s-34-lock-receipts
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
adb logcat -d | grep -E "FATAL|AndroidRuntime|F DEBUG|F libc|F \.Wannoous" -A15 | head -120 > shots/crash.txt 2>&1
grep -qE "FATAL EXCEPTION|signal [0-9]+ \(SIG" shots/crash.txt && check "NATIVE_OR_FATAL_CRASHES"
adb shell am force-stop $PKG
echo DONE > shots/done.txt

