PKG=com.Wannoous.wlens
NEW=app/build/outputs/apk/debug/app-x86_64-debug.apk
mkdir -p shots; L=shots/hm.txt
say() { echo "$@" | tee -a $L; }
adb shell settings put global hide_error_dialogs 1 >/dev/null 2>&1
adb shell settings put global window_animation_scale 0; adb shell settings put global transition_animation_scale 0; adb shell settings put global animator_duration_scale 0
sleep 40
adb root; adb wait-for-device; sleep 3
adb install -r $NEW >/dev/null 2>&1 || say INSTALL_FAILED
adb shell pm grant $PKG android.permission.READ_MEDIA_IMAGES
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
adb shell appops set $PKG MANAGE_EXTERNAL_STORAGE allow >/dev/null 2>&1
adb shell locksettings set-pin 1234 >> shots/snaplog.txt 2>&1
dump() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml shots/$1.xml >/dev/null 2>&1; }
cap() { adb exec-out screencap -p > shots/real-$1.png; }
scan() { adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file://$1 >/dev/null 2>&1; }
tapt() { dump cur; XY=$(python3 ui.py find shots/cur.xml "$1" "$2"); if [ -z "$XY" ]; then say "NOT FOUND: $2 :: $(python3 ui.py texts shots/cur.xml | cut -c1-300)"; return 1; fi; adb shell input tap $XY; return 0; }
pulldb() { mkdir -p shots/$1; for f in wlens.db wlens.db-wal wlens.db-shm; do adb exec-out run-as $PKG cat databases/$f > shots/$1/$f 2>/dev/null; done; }
q() { pulldb $1; python3 dbtool.py q shots/$1 "$2" | tr -d ' \n'; }
has() { grep -qF "$2" shots/$1.xml; }
texts() { python3 ui.py texts shots/$1.xml | cut -c1-${2:-400}; }
go() { adb shell am force-stop $PKG; sleep 2; adb shell am start -a android.intent.action.VIEW -d "wlens://go?to=$1" -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep ${2:-8}; }
search() { adb shell am force-stop $PKG; sleep 2; adb shell am start -f 0x10008000 -n $PKG/com.wannoous.wlens.MainActivity -d "wlens://search?q=$1" >/dev/null 2>&1; sleep 9; }

pip3 install -q pillow 2>>shots/pip.log || pip3 install -q --break-system-packages pillow 2>>shots/pip.log
python3 - <<'PY'
import os
from PIL import Image
im=Image.frombytes('RGB',(540,1200),os.urandom(540*1200*3)); im.save('/tmp/notext.png')
PY
adb shell mkdir -p /sdcard/Pictures/Screenshots /sdcard/Pictures/TestScan
for f in v/*.png; do adb push $f /sdcard/Pictures/Screenshots/$(basename $f) >/dev/null; scan /sdcard/Pictures/Screenshots/$(basename $f); done
adb push v/Screenshot_note_en.png /sdcard/Pictures/TestScan/IMG_scanpick1.png >/dev/null; scan /sdcard/Pictures/TestScan/IMG_scanpick1.png
adb push /tmp/notext.png /sdcard/Pictures/TestScan/IMG_notext1.png >/dev/null; scan /sdcard/Pictures/TestScan/IMG_notext1.png
for i in 1 2 3; do head -c 3000 /dev/urandom > /tmp/bad$i.png; adb push /tmp/bad$i.png /sdcard/Pictures/TestScan/IMG_bad$i.png >/dev/null; scan /sdcard/Pictures/TestScan/IMG_bad$i.png; done
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1
for i in $(seq 1 40); do sleep 10; N=$(q idx0 "SELECT COUNT(*) FROM screenshots WHERE ocrDone=1"); echo "$N" | grep -qE "\((2[3-9]|[3-9][0-9]),\)" && break; done
say "INDEXED_BEFORE_TESTS=$N"; say "TESTSCAN_ROWS_DEFAULT=$(q idx1 "SELECT COUNT(*) FROM screenshots WHERE path LIKE '%TestScan%'")"

# ================= LOCK vs SEARCH =================
say "=== LOCK ==="
go lock 6
dump l0; say "L0: $(texts l0)"; cap l0
tapt exact "Lock specific sections"; sleep 2; dump l1; say "L1 after master toggle: $(texts l1)"; cap l1
tapt exact "Add"; sleep 2; dump l2; say "L2 picker: $(texts l2)"; cap l2
tapt exact "Receipts"; sleep 2; dump l3; say "L3 after pick: $(texts l3)"; cap l3
adb shell input keyevent 4; sleep 2; dump l4; say "L4 lock screen: $(texts l4)"; cap l4
has l4 'text="Receipts"' && say "LOCK_CHIP_RECEIPTS_SHOWN" || say "LOCK_CHIP_RECEIPTS_MISSING"
# restart: lock must be active
search Account
dump s1; say "SEARCH_Account: $(texts s1)"; cap s-account
has s1 "TRX-99120" && say "LEAK: locked receipt text visible in search" || say "OK: receipt text NOT in search (Account)"
has s1 "Screenshot_receipt" && say "LEAK: locked receipt file visible in search" || say "OK: receipt file NOT in search"
search 4520
dump s2; say "SEARCH_4520: $(texts s2)"; cap s-4520
has s2 "Screenshot_receipt" && say "LEAK: receipt visible for 4520" || say "OK: nothing for 4520"
search verification
dump s3; say "SEARCH_verification (control, unlocked section): $(texts s3)"; cap s-control
has s3 "884213" && say "CONTROL_OK: unlocked shot still found" || say "CONTROL_FAILED: unlocked shot not found"
go "section\&key=receipts" 6
dump s4; say "OPEN_LOCKED_SECTION: $(texts s4)"; cap s-open
has s4 "TRX-99120" && say "LEAK: section opened without unlock" || say "OK: section did not show content"
go groups 6
dump s5; say "GROUPS: $(texts s5)"; cap s-groups
has s5 "Locked" && say "GROUPS_SHOWS_LOCKED" || say "GROUPS_NO_LOCKED_LABEL"
go "detail\&name=receipt" 8
dump s6; say "DETAIL_LOCKED_SHOT: $(texts s6)"; cap s-detail
has s6 "TRX-99120" && say "LEAK: locked shot detail opened" || say "OK: locked shot detail not shown"
home() { adb shell am force-stop $PKG; sleep 2; adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 9; }
home; dump s7; say "HOME_LOCKED: $(texts s7 700)"; cap s-home
has s7 "Screenshot_receipt" && say "LEAK: receipt on home" || say "OK: no receipt on home"
adb shell locksettings clear --old 1234 >> shots/snaplog.txt 2>&1

# ================= SCAN ROW / SCOPE =================
say "=== SCAN ==="
go read 6
dump r0; say "R0: $(texts r0 600)"; cap r0
has r0 "Screenshots only" && say "SCOPE_DEFAULT_LABEL_OK" || say "SCOPE_DEFAULT_LABEL_MISSING"
tapt exact "Change"; sleep 3; dump r1; say "R1 sheet: $(texts r1 600)"; cap r1
has r1 "Choose folders to index" && say "SHEET_OPENED" || say "SHEET_NOT_OPENED"
has r1 "TestScan" && say "SHEET_LISTS_TESTSCAN" || say "SHEET_TESTSCAN_MISSING"
tapt exact "TestScan"; sleep 2; dump r2; say "R2 ticked: $(texts r2 600)"; cap r2
has r2 "Choose folders to index" && say "SHEET_STAYS_OPEN_AFTER_TICK" || say "SHEET_DISMISSED_AFTER_TICK"
python3 lpress.py "Done" -1 50 >/dev/null 2>&1; sleep 3
dump r3; say "R3 after Done: $(texts r3 600)"; cap r3
has r3 "Selected folders" && say "SCOPE_LABEL_SELECTED_FOLDERS" || say "SCOPE_LABEL_NOT_UPDATED"
FOUND=0; for i in $(seq 1 24); do sleep 5; N=$(q sc1 "SELECT COUNT(*) FROM screenshots WHERE name='IMG_scanpick1.png'"); [ "$N" = "(1,)" ] && { FOUND=1; break; }; done
[ "$FOUND" = 1 ] && say "PICKED_FOLDER_INDEXED" || say "PICKED_FOLDER_NOT_INDEXED ($N)"

# ================= CORRUPT / TEXT-FREE IMAGES =================
say "=== BAD IMAGES ==="
sleep 30
say "BAD_ROWS=$(q b1 "SELECT COUNT(*), SUM(CASE WHEN ocrDone=0 THEN 1 ELSE 0 END) FROM screenshots WHERE name LIKE 'IMG_bad%'")"
say "NOTEXT_ROW=$(q b2 "SELECT ocrDone, length(text) FROM screenshots WHERE name='IMG_notext1.png'")"
say "PENDING_TOTAL=$(q b3 "SELECT COUNT(*) FROM screenshots WHERE ocrDone=0")"
adb exec-out run-as $PKG cat shared_prefs/wlens_ocr.xml > shots/ocrprefs.txt 2>/dev/null
say "UNREADABLE_PREF: $(grep -o 'name="unreadable">[^<]*' shots/ocrprefs.txt | cut -c1-200)"
say "BAD_IDS=$(python3 dbtool.py q shots/b1 "SELECT id FROM screenshots WHERE name LIKE 'IMG_bad%'" | tr '\n' ' ')"
home; dump b4; say "HOME_AFTER_BAD: $(texts b4 500)"; cap b-home
has b4 " left" && say "REMAINING_STILL_SHOWN" || say "REMAINING_NOT_SHOWN"
go read 6; dump b5; say "READ_AFTER_BAD: $(texts b5 600)"; cap b-read
has b5 " left" && say "READ_SHOWS_LEFT" || say "READ_NO_LEFT"

# ================= SEARCH FOLDER SCOPE =================
say "=== SEARCH FOLDER ==="
adb shell am force-stop $PKG; sleep 2
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity -d "'wlens://search?q=%D8%A3%D8%AD%D9%85%D8%AF'" >/dev/null 2>&1; sleep 9
dump f0; say "F0: $(texts f0 500)"; cap f0
tapt exact "Search in a folder"; sleep 3; dump f1; say "F1 sheet: $(texts f1 600)"; cap f1
has f1 "Choose a folder to search in" && say "FOLDER_SHEET_OPENS" || say "FOLDER_SHEET_MISSING"
has f1 "TestScan" && say "FOLDER_SHEET_LISTS_TESTSCAN" || say "FOLDER_SHEET_NO_TESTSCAN"
tapt exact "TestScan"; sleep 2; dump f2; say "F2: $(texts f2 500)"
has f2 "Choose a folder to search in" && say "FOLDER_TAP_KEEPS_SHEET" || say "FOLDER_TAP_CLOSED_SHEET"
python3 lpress.py "Done" -1 50 >/dev/null 2>&1; sleep 2
dump f3; say "F3 after Done: $(texts f3 500)"; cap f3
has f3 "Searching in:" && say "SCOPE_BANNER_SHOWN" || say "SCOPE_BANNER_MISSING"
has f3 "No matching results" && say "SCOPE_RESTRICTS_RESULTS_OK" || say "SCOPE_DID_NOT_RESTRICT"
tapt exact "Search in a folder"; sleep 3; tapt exact "Screenshots"; sleep 2
python3 lpress.py "Done" -1 50 >/dev/null 2>&1; sleep 2
dump f4; say "F4 two folders: $(texts f4 500)"; cap f4
has f4 "2 folders" && say "MULTISELECT_2_FOLDERS_LABEL" || say "MULTISELECT_LABEL_MISSING"
adb logcat -d -b crash > shots/crash.txt 2>&1; say "CRASH_LINES=$(grep -c 'FATAL EXCEPTION' shots/crash.txt)"
cat $L
