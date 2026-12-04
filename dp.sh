PKG=com.Wannoous.wlens
NEW=app/build/outputs/apk/debug/app-x86_64-debug.apk
mkdir -p shots; L=shots/hm.txt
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
adb shell mkdir -p /sdcard/Pictures/Screenshots /sdcard/DCIM/Camera /sdcard/Pictures/OtherPics
for f in v/*.png; do adb push $f /sdcard/Pictures/Screenshots/$(basename $f) >/dev/null; scan /sdcard/Pictures/Screenshots/$(basename $f); done
for n in app_wa app_fl chat_dark; do adb shell "cp /sdcard/Pictures/Screenshots/Screenshot_$n.png /sdcard/DCIM/Camera/DCIM_$n.png"; scan /sdcard/DCIM/Camera/DCIM_$n.png; done
for n in links phones receipt; do adb shell "cp /sdcard/Pictures/Screenshots/Screenshot_$n.png /sdcard/Pictures/OtherPics/Other_$n.png"; scan /sdcard/Pictures/OtherPics/Other_$n.png; done
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 150
go() { adb shell am force-stop $PKG; sleep 2; adb shell am start -a android.intent.action.VIEW -d "wlens://go?to=$1" -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep ${2:-8}; }
home() { adb shell am force-stop $PKG; sleep 2; adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep ${1:-8}; }

cards() { python3 - "$1" <<'PY'
import sys,re
import xml.etree.ElementTree as ET
for n in ET.parse(sys.argv[1]).iter("node"):
    if n.get("clickable")=="true":
        t=" | ".join(x.get("text") or x.get("content-desc") for x in n.iter("node") if (x.get("text") or x.get("content-desc")))
        b=list(map(int,re.findall(r"\d+",n.get("bounds"))))
        if t and b[2]-b[0]<1000: print("CARD",t,b,"w=%d h=%d"%(b[2]-b[0],b[3]-b[1]))
PY
}
go settings 6
cap s7-top; dump shots/top.xml; say "S7TOP: $(python3 ui.py texts shots/top.xml | cut -c1-400)"
tapt exact "اللغة والمظهر"; sleep 3; cap s7-look; dump shots/look.xml; say "LOOK: $(python3 ui.py texts shots/look.xml | cut -c1-400)"
tapt exact "لغة التطبيق"; sleep 3; cap s7-langdlg
go groups 6
cap g7-top; dump shots/g1.xml; say "G7TOP: $(python3 ui.py texts shots/g1.xml | cut -c1-500)"; cards shots/g1.xml | tee -a $L
adb shell input swipe 540 1500 540 500 400; sleep 1
cap g7-mid; dump shots/g2.xml; say "G7MID: $(python3 ui.py texts shots/g2.xml | cut -c1-500)"; cards shots/g2.xml | tee -a $L
adb shell input swipe 540 1500 540 400 400; sleep 1; adb shell input swipe 540 1500 540 400 400; sleep 1
cap g7-bottom; dump shots/g3.xml; say "G7BOT: $(python3 ui.py texts shots/g3.xml | cut -c1-700)"; cards shots/g3.xml | tee -a $L
# smart suggestion: old shots dialog
tapt exact "تنظيف"; sleep 2; cap g7-cleandlg; dump shots/g4.xml; say "CLEANDLG: $(python3 ui.py texts shots/g4.xml | cut -c1-300)"
adb shell input keyevent 4; sleep 1
# numbers card opens the list
go groups 6
adb shell input swipe 540 1500 540 500 400; sleep 1
tapt exact "أرقام"; sleep 3; cap g7-numbers; dump shots/g5.xml; say "NUMBERS: $(python3 ui.py texts shots/g5.xml | cut -c1-300)"
# drag test on the apps cards: WhatsApp onto Telegram, recording
go groups 6
dump shots/d0.xml; say "DRAG-BEFORE: $(python3 ui.py texts shots/d0.xml | cut -c1-200)"
A=$(python3 ui.py find shots/d0.xml exact "WhatsApp"); B=$(python3 ui.py find shots/d0.xml exact "Telegram")
say "DRAG A=$A B=$B"
if [ -n "$A" ] && [ -n "$B" ]; then
  adb shell "screenrecord --time-limit 9 --size 540x1200 /sdcard/d.mp4" & RP=$!
  sleep 1
  adb shell input draganddrop $A $B 3000
  sleep 2; cap d-after; dump shots/d1.xml; say "DRAG-AFTER: $(python3 ui.py texts shots/d1.xml | cut -c1-200)"
  wait $RP; adb pull /sdcard/d.mp4 shots/d.mp4 >/dev/null 2>&1
  for t in 2 3 4 5; do ffmpeg -loglevel error -y -ss $t -i shots/d.mp4 -frames:v 1 shots/real-d-f$t.png 2>/dev/null; done
fi
go settings 6
adb shell input swipe 540 1500 540 500 400; sleep 1
tapt exact "عن المطور"; sleep 4; cap s7-dev; dump shots/dev.xml; say "DEV: $(python3 ui.py texts shots/dev.xml | cut -c1-300)"
cat $L
