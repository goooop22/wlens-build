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
cap() { adb exec-out screencap -p > shots/real-$1.png; }
adb shell am force-stop $PKG; sleep 2; adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 15; anr
cap 1-home
G=$(python3 - <<'PY'
PY
)
dump shots/h.xml; XY=$(python3 ui.py find shots/h.xml has 'إدارة أنواع البيانات'); say "gear: $XY"
if [ -n "$XY" ]; then adb shell input tap $XY; sleep 2; cap 5-gear-sheet; adb shell input keyevent KEYCODE_BACK; sleep 1; fi
dump shots/h.xml; XY=$(python3 ui.py find shots/h.xml exact 'المجموعات'); adb shell input tap $XY; sleep 3; cap 2-groups
adb shell input swipe 540 1700 540 700 400; sleep 1; cap 2b-groups-scrolled
dump shots/h.xml; XY=$(python3 ui.py find shots/h.xml exact 'الرئيسية'); adb shell input tap $XY; sleep 3
dump shots/h.xml; XY=$(python3 ui.py find shots/h.xml has 'Screenshot_det4'); say "shot: $XY"; adb shell input tap $XY; sleep 3; cap 3-detail
adb shell input swipe 540 1900 540 900 400; sleep 1; cap 3b-detail-scrolled
adb shell input keyevent KEYCODE_BACK; sleep 2
dump shots/h.xml; XY=$(python3 ui.py find shots/h.xml exact 'الإعدادات'); adb shell input tap $XY; sleep 3; cap 4-settings
adb shell input swipe 540 1900 540 600 400; sleep 1; cap 4b-settings-scrolled
adb shell input swipe 540 1900 540 600 400; sleep 1; cap 4c-settings-scrolled2
dump shots/h.xml; say "SETTINGS texts: $(python3 ui.py texts shots/h.xml | cut -c1-500)"
