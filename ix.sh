PKG=com.Wannoous.wlens
NEW=app/build/outputs/apk/debug/app-x86_64-debug.apk
mkdir -p shots; L=shots/ix.txt
say() { echo "$@" | tee -a $L; }
adb shell settings put global hide_error_dialogs 1 >/dev/null 2>&1
sleep 40
adb root; adb wait-for-device; sleep 4; adb shell "setprop persist.sys.locale ar-EG; stop; start"; adb wait-for-device; for i in $(seq 1 60); do [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = 1 ] && break; sleep 3; done; sleep 15
adb shell cmd uimode night yes; sleep 2
adb install -r $NEW >/dev/null 2>&1 || say INSTALL_FAILED
adb shell pm grant $PKG android.permission.READ_MEDIA_IMAGES
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
adb shell appops set $PKG MANAGE_EXTERNAL_STORAGE allow >/dev/null 2>&1
dump() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml $1 >/dev/null 2>&1; }
cap() { adb exec-out screencap -p > shots/real-$1.png; }
scan() { adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file://$1 >/dev/null 2>&1; }
tapt() { dump shots/cur.xml; XY=$(python3 ui.py find shots/cur.xml "$1" "$2"); if [ -z "$XY" ]; then say "NOT FOUND: $2 :: $(python3 ui.py texts shots/cur.xml | cut -c1-300)"; return 1; fi; adb shell input tap $XY; return 0; }
pulldb() { rm -rf dbc2; mkdir dbc2; for f in wlens.db wlens.db-wal wlens.db-shm; do adb exec-out run-as $PKG cat databases/$f > dbc2/$f 2>/dev/null; done; }
python3 - <<'PY'
from PIL import Image, ImageDraw
for i in range(6):
    im=Image.new('RGB',(1080,2400),(255,255,255)); d=ImageDraw.Draw(im); d.rectangle([100,300+i*60,900,500+i*60],fill=(20+i*25,80,160)); d.text((120,900),"folder test %d"%i,fill=(0,0,0)); im.save('r%d.png'%i)
import random
for i in range(60):
    im=Image.new('RGB',(1080,2400),(255,255,255)); d=ImageDraw.Draw(im)
    for j in range(40): d.text((60,100+j*50),"line %d of image %d lorem ipsum dolor sit amet %d"%(j,i,random.randint(0,99999)),fill=(0,0,0))
    im.save('m%d.png'%i)
PY
adb shell mkdir -p /sdcard/Pictures/TestScan
for k in 0 1 2; do adb push r$k.png /sdcard/Pictures/TestScan/IMG_rf_$k.png >/dev/null; scan /sdcard/Pictures/TestScan/IMG_rf_$k.png; done
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 40
tapt has "الإعدادات"; sleep 3
sleep 8; tapt exact "تغيير"; sleep 6
dump shots/sh1.xml; cap sh1; say "SHEET1: $(python3 ui.py texts shots/sh1.xml | cut -c1-600)"
tapt has "تحديد الكل"; sleep 1
cap sh2; tapt exact "تم"; sleep 6
dump shots/sh3.xml; cap sh3; say "AFTER_DONE: $(python3 ui.py texts shots/sh3.xml | cut -c1-600)"; sleep 24
say "== folders ticked, 3 shots indexed"; counts
for i in $(seq 0 59); do adb push m$i.png /sdcard/Pictures/TestScan/IMG_bulk_$i.png >/dev/null; done
for b in 1 2 3; do head -c 40000 /dev/urandom > bad$b.png; adb push bad$b.png /sdcard/Pictures/TestScan/IMG_bad_$b.png >/dev/null; scan /sdcard/Pictures/TestScan/IMG_bad_$b.png; done
adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Pictures/TestScan >/dev/null 2>&1
adb shell am force-stop $PKG; sleep 1
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 12
tapt has "الإعدادات"; sleep 3
for k in $(seq 1 14); do
  dump shots/ix$k.xml; cap ix$k
  say "t$k texts: $(python3 ui.py texts shots/ix$k.xml | cut -c1-700)"
  say "t$k BIG_CARD_present: $(grep -c 'جاري فهرسة' shots/ix$k.xml)  ROW_indexing: $(grep -c 'جاري الفهرسة' shots/ix$k.xml)  ROW_ready: $(grep -c 'جاهز للبحث' shots/ix$k.xml)"
  sleep 25
done
counts
cat $L
