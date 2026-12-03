PKG=com.Wannoous.wlens
NEW=app/build/outputs/apk/debug/app-x86_64-debug.apk
mkdir -p shots; L=shots/det2.txt
say() { echo "$@" | tee -a $L; }
adb shell settings put global hide_error_dialogs 1 >/dev/null 2>&1
sleep 40
adb root; adb wait-for-device; sleep 4; adb shell "setprop persist.sys.locale ar-EG; stop; start"; adb wait-for-device; for i in $(seq 1 60); do [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1 ] && break; sleep 3; done; sleep 15
adb shell cmd uimode night yes; sleep 2
say "locale: $(adb shell getprop persist.sys.locale) night: $(adb shell cmd uimode night)"
adb install -r $NEW >/dev/null 2>&1 || say INSTALL_FAILED
adb shell pm grant $PKG android.permission.READ_MEDIA_IMAGES
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
adb shell appops set $PKG MANAGE_EXTERNAL_STORAGE allow >/dev/null 2>&1
dump() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml $1 >/dev/null 2>&1; }
cap() { adb exec-out screencap -p > shots/real-$1.png; }
scan() { adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file://$1 >/dev/null 2>&1; }
tapt() { dump shots/cur.xml; XY=$(python3 ui.py find shots/cur.xml "$1" "$2"); if [ -z "$XY" ]; then say "NOT FOUND: $2 :: $(python3 ui.py texts shots/cur.xml | cut -c1-300)"; return 1; fi; adb shell input tap $XY; return 0; }
python3 - <<'PY'
from PIL import Image, ImageDraw
for i in range(20):
    im=Image.new('RGB',(1080,2400),(255,255,255)); ImageDraw.Draw(im).rectangle([100,300+i*40,900,500+i*40],fill=(20+i*10,80,160)); im.save('f%d.png'%i)
PY
n=0
for d in Pictures/Screenshots Pictures/WhatsApp DCIM/Camera Download Pictures/Telegram Pictures/Messenger Pictures/Instagram Documents/Scans Pictures/F01 Pictures/F02 Pictures/F03 Pictures/F04 Pictures/F05 Pictures/F06 Pictures/F07 Pictures/F08 Pictures/F09 Pictures/F10 Pictures/F11 Pictures/F12; do
  adb shell mkdir -p /sdcard/$d; adb push f$n.png /sdcard/$d/img_$n.png >/dev/null; scan /sdcard/$d/img_$n.png; n=$((n+1)); done
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 45
tapt has "الإعدادات"; sleep 3
# 2 folders: untick all, tick Camera + WhatsApp (scroll the sheet list if needed)
tapt exact "تغيير"; sleep 4
tapt has "تحديد الكل"; sleep 1
tapt has "تحديد الكل"; sleep 1
for name in Camera WhatsApp; do
  for k in 1 2 3 4; do dump shots/cur.xml; XY=$(python3 ui.py find shots/cur.xml exact $name); [ -n "$XY" ] && break; adb shell input swipe 540 1500 540 800 300; sleep 1; done
  if [ -n "$XY" ]; then adb shell input tap $XY; say "ticked $name"; else say "NOT FOUND $name"; fi; sleep 1
done
cap f1-sheet-two
tapt exact "تم"; sleep 6
adb shell input swipe 540 1500 540 1100 300; sleep 1; cap f2-card-two-dark
dump shots/s.xml; say "TWO: $(python3 ui.py texts shots/s.xml | cut -c1-700)"
S=/sdcard/Pictures/Screenshots
adb shell mkdir -p $S
for i in 4 6 7 8; do adb push det$i.png $S/Screenshot_det$i.png >/dev/null; scan $S/Screenshot_det$i.png; done
adb shell cmd uimode night no
adb logcat -c
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 100
say "== detection log (det4 chats, det6 messenger, det7 messenger real-like, det8 blue-header settings = null)"
adb logcat -d | grep -E "WLensChat" | sed -E 's/^.* I WLensChat: //' | cut -c1-420 | tee -a $L
say "$(adb logcat -d | grep -E 'FATAL' -A5 | head -8)"
