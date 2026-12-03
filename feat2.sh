PKG=com.Wannoous.wlens
NEW=app/build/outputs/apk/debug/app-x86_64-debug.apk
mkdir -p shots; L=shots/feat2.txt
say() { echo "$@" | tee -a $L; }
adb shell settings put global window_animation_scale 1
adb shell settings put global transition_animation_scale 1
adb shell settings put global animator_duration_scale 1
adb shell settings put global hide_error_dialogs 1 >/dev/null 2>&1
sleep 40
adb root; adb wait-for-device; sleep 4; adb shell settings put global hide_error_dialogs 1; adb shell settings put secure anr_show_background 0 >/dev/null 2>&1; adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS >/dev/null 2>&1
adb install -r $NEW >/dev/null 2>&1 || say INSTALL_FAILED
adb shell pm grant $PKG android.permission.READ_MEDIA_IMAGES
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
adb shell appops set $PKG MANAGE_EXTERNAL_STORAGE allow >/dev/null 2>&1
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 15

PNG=com.Wannoous.wlens
snap() { rm -rf dbc2; mkdir dbc2; for f in wlens.db wlens.db-wal wlens.db-shm; do adb exec-out run-as $PKG cat databases/$f > dbc2/$f 2>/dev/null; done; }
scan() { adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file://$1 >/dev/null 2>&1; }
dump() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml $1 >/dev/null 2>&1; }


anr() { for k in 1 2 3; do dump shots/anr.xml; if grep -qi "isn't responding\|not responding" shots/anr.xml; then say "ANR dialog seen, tapping Wait"; XY=$(python3 - <<'PY'
import re,xml.etree.ElementTree as ET
for n in ET.parse('shots/anr.xml').iter('node'):
    if (n.get('text') or '')=='Wait':
        b=list(map(int,re.findall(r'\d+',n.get('bounds'))));print((b[0]+b[2])//2,(b[1]+b[3])//2)
PY
); adb shell input tap $XY; sleep 3; else break; fi; done; }

dump() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml $1 >/dev/null 2>&1; }
snap() { rm -rf dbc2; mkdir dbc2; for f in wlens.db wlens.db-wal wlens.db-shm; do adb exec-out run-as $PKG cat databases/$f > dbc2/$f 2>/dev/null; done; }
scan() { adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file://$1 >/dev/null 2>&1; }


tapt() { # tapt MODE TEXT -> dump, find, tap; echo whether found
  dump shots/cur.xml; XY=$(python3 ui.py find shots/cur.xml "$1" "$2")
  if [ -z "$XY" ]; then adb shell input swipe 540 1700 540 900 300; sleep 1; dump shots/cur.xml; XY=$(python3 ui.py find shots/cur.xml "$1" "$2"); fi
  if [ -z "$XY" ]; then say "NOT FOUND: $2"; return 1; fi
  adb shell input tap $XY; return 0; }
exists() { adb shell "[ -e '$1' ] && echo yes || echo no"; }
q() { snap; python3 dbtool.py q dbc2 "$1" 2>&1 | tail -6 | tee -a $L; }



tapxy() { adb shell input tap $1 $2; }
tapt() { dump shots/cur.xml; XY=$(python3 ui.py find shots/cur.xml "$1" "$2")
  if [ -z "$XY" ]; then adb shell input swipe 540 1700 540 900 300; sleep 1; dump shots/cur.xml; XY=$(python3 ui.py find shots/cur.xml "$1" "$2"); fi
  if [ -z "$XY" ]; then say "NOT FOUND: $2"; return 1; fi
  adb shell input tap $XY; return 0; }
exists() { adb shell "[ -e '$1' ] && echo yes || echo no"; }
q() { snap; python3 dbtool.py q dbc2 "$1" 2>&1 | tail -6 | tee -a $L; }
now() { date +%s.%N; }
texts() { dump shots/cur.xml; python3 ui.py texts shots/cur.xml; }

# ---------- seeds ----------
cat > t1.html <<'H'
<html dir="rtl"><body style="margin:0;box-sizing:border-box;background:#fff;font-family:sans-serif;width:1080px;height:2400px;font-size:46px;color:#111;padding:140px 60px"><p>فاتورة الكهرباء لشهر نوفمبر</p><p>المبلغ المستحق ٢٤٠ جنيه</p></body></html>
H
cat > t2.html <<'H'
<html dir="rtl"><body style="margin:0;box-sizing:border-box;background:#123;font-family:sans-serif;width:1080px;height:2400px;font-size:46px;color:#fff;padding:300px 60px"><p>تحويل ناجح إلى حساب أحمد</p><p>رقم العملية ٩٩١٢٣</p></body></html>
H
cat > b.html <<'H'
<html dir="rtl"><body style="margin:0;box-sizing:border-box;background:#fff;font-family:sans-serif;width:1080px;height:2400px;font-size:46px;color:#111;padding:140px 60px"><p>رصيد حسابك الحالي ٤٥٢٠ جنيه</p><p>تحويل بنكي ناجح IBAN EG380019000500000000263180002</p><p>فودافون كاش تم شحن رصيد ٥٠ جنيه</p></body></html>
H
cat > c.html <<'H'
<html dir="ltr"><body style="margin:0;box-sizing:border-box;background:#fff;font-family:sans-serif;width:1080px;height:2400px;font-size:42px;color:#111;padding:200px 60px;line-height:1.6">
Call 01025879077 now<br>IBAN EG38 0019 0005 0000 0000 2631 8000 2<br>mail sara.k@example.com<br>site www.example.com/pay
</body></html>
H
for n in t1 t2 b c; do google-chrome --headless --no-sandbox --disable-gpu --hide-scrollbars --screenshot=$n.png --window-size=1080,2400 $n.html >/dev/null 2>&1; done
adb shell mkdir -p /sdcard/Pictures/Screenshots/Telegram
S=/sdcard/Pictures/Screenshots
adb push t1.png $S/Screenshot_dupA.png >/dev/null; adb push t1.png $S/Screenshot_dupB.png >/dev/null
adb push t2.png $S/Screenshot_dupE.png >/dev/null; adb push t2.png $S/Telegram/tg_dupF.png >/dev/null
for n in secA secB secC delD delE; do adb push b.png $S/Screenshot_$n.png >/dev/null; done
adb push c.png $S/Screenshot_typeT.png >/dev/null
for f in Screenshot_dupA Screenshot_dupB Screenshot_dupE Screenshot_secA Screenshot_secB Screenshot_secC Screenshot_delD Screenshot_delE Screenshot_typeT; do scan $S/$f.png; done
scan $S/Telegram/tg_dupF.png
adb shell am force-stop $PKG; sleep 2
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 60; anr
q "select count(*),sum(ocrDone) from screenshots"

# ---------- 1. duplicates, with exact coordinates from the first run ----------
adb shell am start -f 0x10008000 -n $PKG/com.wannoous.wlens.MainActivity -d "'wlens://go?to=dups'" >/dev/null 2>&1; sleep 10; anr
adb exec-out screencap -p > shots/dups-1.png; say "DUPS before: $(texts | cut -c1-500)"
tapxy 470 682; sleep 2; adb exec-out screencap -p > shots/dups-2-toggled.png; say "DUPS after 1 tap: $(texts | cut -c1-120)"
say "tap OPEN FULL IMAGE button of group 1 duplicate card"; tapxy 549 534; sleep 4
adb exec-out screencap -p > shots/dups-3-opened.png; say "after open: $(texts | cut -c1-200)"
adb shell input keyevent KEYCODE_BACK; sleep 3
adb exec-out screencap -p > shots/dups-4-back.png; say "DUPS after BACK (selection kept if still '1 shots'): $(texts | cut -c1-120)"
tapxy 470 682; sleep 2; adb exec-out screencap -p > shots/dups-5-retoggled.png; say "DUPS after 2nd tap on same card: $(texts | cut -c1-120)"

# ---------- 2. remove from section + Undo (tap Undo by fixed coords within ~1.2 s) ----------
adb shell am start -f 0x10008000 -n $PKG/com.wannoous.wlens.MainActivity -d "'wlens://go?to=section&key=receipts'" >/dev/null 2>&1; sleep 8; anr
adb exec-out screencap -p > shots/sec-1-list.png
tapxy 180 520; sleep 5; anr
adb exec-out screencap -p > shots/sec-2-detail.png
dump shots/sec2.xml; say "button visible: $(python3 ui.py find shots/sec2.xml has 'Remove from section')"
adb shell input swipe 540 1700 540 900 300; sleep 1
dump shots/sec2b.xml; XY=$(python3 ui.py find shots/sec2b.xml has 'Remove from section'); say "button at $XY"; adb exec-out screencap -p > shots/sec-2b-button.png
adb shell input tap $XY; sleep 0.7; adb exec-out screencap -p > shots/sec-3-snackbar.png
adb shell input tap 951 2209; sleep 2
q "select name,category,catManual from screenshots where name like '%sec%' order by name"
say "^ after Remove + immediate Undo tap: all three should still be receipts"
adb exec-out screencap -p > shots/sec-4-after-undo.png
# remove again, no undo
adb shell input swipe 540 1700 540 900 300; sleep 1; dump shots/sec5.xml; XY=$(python3 ui.py find shots/sec5.xml has 'Remove from section'); say "button again at [$XY]"
[ -n "$XY" ] && { adb shell input tap $XY; sleep 6; q "select name,category,catManual from screenshots where name like '%sec%' order by name"; say "^ after Remove with no undo"; }
say "files on disk: $(exists $S/Screenshot_secA.png) $(exists $S/Screenshot_secB.png) $(exists $S/Screenshot_secC.png)"

# ---------- 3. delete + Undo (fixed coords), then delete + let it expire ----------
say "all files access: $(adb shell appops get $PKG MANAGE_EXTERNAL_STORAGE)"
adb shell am start -f 0x10008000 -n $PKG/com.wannoous.wlens.MainActivity -d "'wlens://go?to=detail&name=delD'" >/dev/null 2>&1; sleep 8; anr
dump shots/del1.xml; DXY=$(python3 ui.py find shots/del1.xml exact Delete); say "delete button at $DXY"
adb exec-out screencap -p > shots/del-1-detail.png
adb shell input tap $DXY; sleep 0.7; adb exec-out screencap -p > shots/del-2-snackbar.png
say "file during window: $(exists $S/Screenshot_delD.png)"
adb shell input tap 951 2209; sleep 2
q "select name,trashed from screenshots where name like '%delD%'"
say "after Undo: file $(exists $S/Screenshot_delD.png) (row trashed must be 0)"
adb exec-out screencap -p > shots/del-3-after-undo.png
adb shell am start -f 0x10008000 -n $PKG/com.wannoous.wlens.MainActivity -d "'wlens://go?to=detail&name=delE'" >/dev/null 2>&1; sleep 8; anr
dump shots/del4.xml; DXY=$(python3 ui.py find shots/del4.xml exact Delete)
T0=$(now); adb shell input tap $DXY
sleep 1.0; say "t=$(echo "$(now) - $T0" | bc)s file: $(exists $S/Screenshot_delE.png)"
sleep 1.5; say "t=$(echo "$(now) - $T0" | bc)s file: $(exists $S/Screenshot_delE.png)"
sleep 2.5; say "t=$(echo "$(now) - $T0" | bc)s file: $(exists $S/Screenshot_delE.png)"
sleep 2; say "t=$(echo "$(now) - $T0" | bc)s file: $(exists $S/Screenshot_delE.png)"
q "select count(*) from screenshots where name like '%delE%'"
adb exec-out screencap -p > shots/del-4-after-expiry.png

# ---------- 4. data-type filter, reorder (long-press drag), gear sheet ----------
adb shell am force-stop $PKG; sleep 2
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 25; anr
adb exec-out screencap -p > shots/type-1-home.png; say "HOME texts: $(texts | cut -c1-600)"
if tapt has "Phones"; then sleep 2; adb exec-out screencap -p > shots/type-2-phones.png; say "AFTER tap Phones: $(texts | cut -c1-500)"; tapt has "Phones" >/dev/null; sleep 1; fi
dump shots/ty.xml; say "chip bounds: $(python3 - <<'PY'
import re,xml.etree.ElementTree as ET
out=[]
for n in ET.parse('shots/ty.xml').iter('node'):
    t=n.get('text') or ''
    if any(w in t for w in ('Links','Phones','Emails','Bank')): out.append((t,n.get('bounds')))
print(out)
PY
)"
LX=$(python3 ui.py find shots/ty.xml has Links)
say "drag first type chip (Links) to the right end of the strip with long press: from [$LX]"
if [ -n "$LX" ]; then set -- $LX; adb shell input draganddrop $1 $2 $(( $1 - 420 )) $2 1200; sleep 2; adb exec-out screencap -p > shots/type-3-dragged.png; say "AFTER DRAG: $(texts | cut -c1-300)"; dump shots/ty2.xml
 say "order now: $(python3 - <<'PY'
import re,xml.etree.ElementTree as ET
out=[]
for n in ET.parse('shots/ty2.xml').iter('node'):
    t=n.get('text') or ''
    if any(w in t for w in ('Links','Phones','Emails','Bank')):
        b=list(map(int,re.findall(r'\d+',n.get('bounds')))); out.append((b[0],t))
print([t for _,t in sorted(out)])
PY
)"
fi
adb shell am force-stop $PKG; sleep 2; adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 20; anr
dump shots/ty3.xml; say "order after restart: $(python3 - <<'PY'
import re,xml.etree.ElementTree as ET
out=[]
for n in ET.parse('shots/ty3.xml').iter('node'):
    t=n.get('text') or ''
    if any(w in t for w in ('Links','Phones','Emails','Bank')):
        b=list(map(int,re.findall(r'\d+',n.get('bounds')))); out.append((b[0],t))
print([t for _,t in sorted(out)])
PY
)"
adb exec-out screencap -p > shots/type-4-after-restart.png
dump shots/ty3.xml; GXY=$(python3 ui.py find shots/ty3.xml has 'Manage data types'); say "gear at [$GXY]"
if [ -n "$GXY" ]; then adb shell input tap $GXY; sleep 2; adb exec-out screencap -p > shots/type-5-sheet.png; say "SHEET: $(texts | cut -c1-400)"
  dump shots/sh.xml; python3 - <<'PY' | tee -a $L
import re,xml.etree.ElementTree as ET
sw=[n for n in ET.parse('shots/sh.xml').iter('node') if n.get('class','').endswith('Switch') or n.get('checkable')=='true']
print('switches',[n.get('bounds') for n in sw])
PY
  SW=$(python3 - <<'PY'
import re,xml.etree.ElementTree as ET
sw=[n for n in ET.parse('shots/sh.xml').iter('node') if n.get('checkable')=='true']
if sw:
    b=list(map(int,re.findall(r'\d+',sw[0].get('bounds')))); print((b[0]+b[2])//2,(b[1]+b[3])//2)
PY
)
  [ -n "$SW" ] && { adb shell input tap $SW; sleep 1; adb exec-out screencap -p > shots/type-6-hidden.png; }
  adb shell input keyevent KEYCODE_BACK; sleep 2; say "HOME after hiding first type: $(texts | cut -c1-300)"; adb exec-out screencap -p > shots/type-7-strip.png
fi
adb logcat -d | grep -E "FATAL" -A8 | head -20 >> $L
cat $L
