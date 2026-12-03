PKG=com.Wannoous.wlens
NEW=app/build/outputs/apk/debug/app-x86_64-debug.apk
mkdir -p shots; L=shots/ar.txt
say() { echo "$@" | tee -a $L; }
adb shell settings put global window_animation_scale 1
adb shell settings put global transition_animation_scale 1
adb shell settings put global animator_duration_scale 1
adb shell settings put global hide_error_dialogs 1 >/dev/null 2>&1
sleep 40
adb root; adb wait-for-device; sleep 4; adb shell "setprop persist.sys.locale ar-EG; stop; start"; adb wait-for-device; for i in $(seq 1 60); do [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1 ] && break; sleep 3; done; sleep 15; echo "system locale: $(adb shell getprop persist.sys.locale)" >> shots/ar.txt; adb shell settings put global hide_error_dialogs 1; adb shell settings put secure anr_show_background 0 >/dev/null 2>&1; adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS >/dev/null 2>&1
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


# ---------- detection images ----------
for i in 1 2 3 4 5 6; do adb push det$i.png $S/Screenshot_det$i.png >/dev/null; scan $S/Screenshot_det$i.png; done
adb logcat -c
adb shell am force-stop $PKG; sleep 2
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 90; anr
say "== detection log (expect det1 whatsapp, det2 whatsapp, det3 fblite, det4 chats, det5 telegram, det6 messenger)"
adb logcat -d | grep -E "WLensChat" | sed -E 's/^.* I WLensChat: //' | cut -c1-420 | tee -a $L
q "select name,category from screenshots where name like '%det%' order by name"
# ---------- Arabic UI: collections screen, drag reorder cards ----------
adb shell am start -f 0x10008000 -n $PKG/com.wannoous.wlens.MainActivity -d "'wlens://go?to=groups'" >/dev/null 2>&1; sleep 8; anr
dump shots/g1.xml; adb exec-out screencap -p > shots/ar-groups-1.png
say "GROUPS texts: $(python3 ar.py texts shots/g1.xml | cut -c1-700)"
say "apps order before: $(python3 ar.py order shots/g1.xml WhatsApp Telegram Messenger 'Facebook Lite')"
say "cats order before: $(python3 ar.py order shots/g1.xml إيصالات محادثات روابط أكواد خرائط دراسة تذاكر 'مجموعة جديدة')"
A=$(python3 ar.py center shots/g1.xml 'دراسة'); B=$(python3 ar.py center shots/g1.xml 'إيصالات'); say "drag from [$A] to [$B]"
if [ -n "$A" ] && [ -n "$B" ]; then set -- $A; ax=$1; ay=$2; set -- $B; bx=$1; by=$2
  adb shell input motionevent DOWN $ax $ay; sleep 1.2
  for k in 1 2 3 4 5 6 7 8 9 10 11 12; do adb shell input motionevent MOVE $(( ax + (bx-ax)*k/10 )) $(( ay + (by-ay)*k/10 )); sleep 0.15; done
  sleep 0.6; adb exec-out screencap -p > shots/ar-groups-2-drag.png
  adb shell input motionevent UP $bx $by; sleep 1.5
  dump shots/g2.xml; adb exec-out screencap -p > shots/ar-groups-3-dropped.png
  say "cats order after drop: $(python3 ar.py order shots/g2.xml إيصالات محادثات روابط أكواد خرائط دراسة تذاكر 'مجموعة جديدة')"
fi
C=$(python3 ar.py center shots/g1.xml 'WhatsApp'); D=$(python3 ar.py center shots/g1.xml 'Telegram'); say "app drag from [$C] to [$D]"
if [ -n "$C" ] && [ -n "$D" ]; then set -- $C; cx=$1; cy=$2; set -- $D; dx=$1; dy=$2
  adb shell input motionevent DOWN $cx $cy; sleep 1.2
  for k in 1 2 3 4 5 6; do adb shell input motionevent MOVE $(( cx + (dx-cx)*k/6 )) $(( cy + (dy-cy)*k/6 )); sleep 0.15; done
  sleep 0.5; adb exec-out screencap -p > shots/ar-groups-5-appdrag.png
  adb shell input motionevent UP $dx $dy; sleep 3; dump shots/g3.xml; adb exec-out screencap -p > shots/ar-groups-6-appdropped.png
  say "apps order after: $(python3 ar.py order shots/g3.xml WhatsApp Telegram Messenger 'Facebook Lite')"
fi
adb shell am force-stop $PKG; sleep 2
adb shell am start -f 0x10008000 -n $PKG/com.wannoous.wlens.MainActivity -d "'wlens://go?to=groups'" >/dev/null 2>&1; sleep 8; anr
dump shots/g4.xml; adb exec-out screencap -p > shots/ar-groups-4-restart.png
say "after restart apps: $(python3 ar.py order shots/g4.xml WhatsApp Telegram Messenger 'Facebook Lite')"
say "after restart cats: $(python3 ar.py order shots/g4.xml إيصالات محادثات روابط أكواد خرائط دراسة تذاكر 'مجموعة جديدة')"
# ---------- Arabic home: title, chips drag, gear sheet ----------
adb shell am start -f 0x10008000 -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 6
adb exec-out screencap -p > shots/ar-home-1.png; sleep 1.2; adb exec-out screencap -p > shots/ar-home-1b.png
dump shots/h1.xml; say "HOME texts: $(python3 ar.py texts shots/h1.xml | cut -c1-500)"
say "chips before: $(python3 ar.py order shots/h1.xml روابط هواتف إيميلات 'حسابات بنكية')"
P=$(python3 ar.py center shots/h1.xml 're:^روابط\s*[0-9٠-٩]+$'); Q=$(python3 ar.py center shots/h1.xml 're:^هواتف\s*[0-9٠-٩]+$'); say "chip drag from [$P] to [$Q]"
if [ -n "$P" ] && [ -n "$Q" ]; then set -- $P; px=$1; py=$2; set -- $Q; qx=$1; qy=$2
  adb shell input motionevent DOWN $px $py; sleep 1.2
  for k in 1 2 3 4 5 6; do adb shell input motionevent MOVE $(( px + (qx-px)*(k*5/4)/6 )) $py; sleep 0.15; done
  adb exec-out screencap -p > shots/ar-home-2-chipdrag.png
  adb shell input motionevent UP $qx $py; sleep 1.5; dump shots/h2.xml
  say "chips after: $(python3 ar.py order shots/h2.xml روابط هواتف إيميلات 'حسابات بنكية')"
fi
say "LOG: $(adb logcat -d | grep -E 'WLensChat.*(chipDrag|setTypeOrder)' | cut -c1-200 | tr '\n' ';')"; sleep 3
adb shell am force-stop $PKG; sleep 2; adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 15; anr
dump shots/h3.xml; say "chips after restart: $(python3 ar.py order shots/h3.xml روابط هواتف إيميلات 'حسابات بنكية')"
G=$(python3 ar.py center shots/h3.xml 'إدارة أنواع البيانات'); say "gear at [$G]"
if [ -z "$G" ]; then adb shell input swipe 900 832 100 832 400; sleep 1; dump shots/h3.xml; G=$(python3 ar.py center shots/h3.xml 'إدارة أنواع البيانات'); say "gear after scroll [$G]"; fi
if [ -n "$G" ]; then adb shell input tap $G; sleep 2; adb exec-out screencap -p > shots/ar-sheet-1.png; dump shots/sh.xml; say "SHEET: $(python3 ar.py texts shots/sh.xml | cut -c1-400)"
  SW=$(python3 - <<'PY'
import re,xml.etree.ElementTree as ET
sw=[n for n in ET.parse('shots/sh.xml').iter('node') if n.get('checkable')=='true']
if sw:
    b=list(map(int,re.findall(r'\d+',sw[0].get('bounds')))); print((b[0]+b[2])//2,(b[1]+b[3])//2)
PY
)
  [ -n "$SW" ] && { adb shell input tap $SW; sleep 1; adb exec-out screencap -p > shots/ar-sheet-2-toggled.png; }
  adb shell input keyevent KEYCODE_BACK; sleep 2; dump shots/h4.xml; say "HOME after hiding a type: $(python3 ar.py texts shots/h4.xml | cut -c1-300)"; adb exec-out screencap -p > shots/ar-home-3.png
fi
# ---------- Arabic: delete with Undo (home snackbar position from the first run) ----------
adb shell am start -f 0x10008000 -n $PKG/com.wannoous.wlens.MainActivity -d "'wlens://go?to=detail&name=delD'" >/dev/null 2>&1; sleep 8; anr
dump shots/d1.xml; DXY=$(python3 ar.py center shots/d1.xml 'حذف'); say "delete at [$DXY]"
adb shell input tap $DXY; sleep 0.6; adb exec-out screencap -p > shots/ar-del-1-snackbar.png
adb shell input tap 129 1999; say "tapped Undo at fixed (129,1999)"
sleep 2; adb exec-out screencap -p > shots/ar-del-2-after-undo.png
say "after Undo: delD file $(exists $S/Screenshot_delD.png)"; q "select name,trashed from screenshots where name like '%delD%'"
adb logcat -d | grep -E "FATAL" -A8 | head -20 >> $L
cat $L
