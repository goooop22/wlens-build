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
for i in 1 2 3 4; do for n in chat_dark chat_light chat_lastseen_ar; do adb shell "cp /sdcard/Pictures/Screenshots/Screenshot_$n.png /sdcard/Pictures/Screenshots/Screenshot_chat_c${i}_$n.png"; scan /sdcard/Pictures/Screenshots/Screenshot_chat_c${i}_$n.png; done; done
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 170
go() { adb shell am force-stop $PKG; sleep 2; adb shell am start -a android.intent.action.VIEW -d "wlens://go?to=$1" -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep ${2:-8}; }
home() { adb shell am force-stop $PKG; sleep 2; adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep ${1:-8}; }


adb logcat -c
crashed() { if [ -z "$(adb shell pidof $PKG | tr -d '\r')" ]; then say "PROCESS GONE after $1"; adb logcat -d -b crash | head -40 > shots/crash-$1.txt; adb logcat -d | grep -A25 "FATAL EXCEPTION" | head -50 > shots/fatal-$1.txt; say "FATAL: $(head -12 shots/fatal-$1.txt | cut -c1-220)"; return 0; fi; return 1; }
chats() { dump shots/l.xml; python3 - <<PY
import re,xml.etree.ElementTree as ET
r=[]
for n in ET.parse('shots/l.xml').iter('node'):
    d=n.get('content-desc') or ''
    if 'Screenshot_chat' in d:
        b=list(map(int,re.findall(r'\d+',n.get('bounds'))));r.append((b[1],b[0],(b[0]+b[2])//2,(b[1]+b[3])//2))
r.sort()
print(len(r),' '.join('%d,%d'%(x[2],x[3]) for x in r))
PY
}
SZ=$(adb shell wm size | grep -o '[0-9]*x[0-9]*' | tail -1); W=${SZ%x*}; H=${SZ#*x}; say "SIZE $W x $H"
# ---- C: home chip filter, open a shot, back ----
home 8
dump shots/c0.xml; say "C0: $(python3 ui.py texts shots/c0.xml | cut -c1-200)"
tapt exact "WhatsApp" && sleep 2; dump shots/c1.xml; say "C1 after chip: $(python3 ui.py texts shots/c1.xml | cut -c1-260)"; cap c-chip
P=$(python3 ui.py find shots/c1.xml has "Screenshot_"); say "C first shot at $P"; adb shell input tap $P; sleep 3; cap c-detail
adb shell input keyevent 4; sleep 2; dump shots/c2.xml; say "C2 after back: $(python3 ui.py texts shots/c2.xml | cut -c1-260)"; cap c-back
# ---- A: delete from the detail page, several in a row ----
go section 6; adb shell input keyevent 0 >/dev/null 2>&1
adb shell am force-stop $PKG; sleep 2; adb shell am start -a android.intent.action.VIEW -d "wlens://go?to=section\&key=chats" -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 8
R=$(chats); say "LIST: $R"; cap a-list
P=$(echo $R | cut -d' ' -f2); adb shell input tap ${P/,/ }; sleep 3; cap a-detail
for i in 1 2 3 4; do
  if tapt exact "حذف"; then say "A tapped delete $i"; else say "A no delete btn $i"; fi
  sleep 1; cap a-del$i
  crashed A$i && break
done
sleep 4; crashed Aend || say "A: still alive"
dump shots/aend.xml; say "A-END: $(python3 ui.py texts shots/aend.xml | cut -c1-200)"
# ---- B: delete from the full viewer, starting at the LAST shot ----
adb shell am force-stop $PKG; sleep 2; adb shell am start -a android.intent.action.VIEW -d "wlens://go?to=section\&key=chats" -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 8
R=$(chats); say "LISTB: $R"; N=$(echo $R | cut -d' ' -f1); P=$(echo $R | awk '{print $NF}'); adb shell input tap ${P/,/ }; sleep 3; cap b-detail
adb shell input tap $((W/2)) $((H*40/100)); sleep 2; cap b-viewer
for i in 1 2 3 4 5 6; do
  adb shell input tap $((W/2)) $((H/2)); sleep 0.6
  if tapt exact "حذف"; then say "B tapped delete $i"; else say "B no delete btn $i"; adb shell input tap $((W/2)) $((H/2)); sleep 0.6; tapt exact "حذف" && say "B tapped (2nd) $i"; fi
  sleep 1; cap b-del$i
  crashed B$i && break
done
sleep 4; crashed Bend || say "B: still alive"
dump shots/bend.xml; say "B-END: $(python3 ui.py texts shots/bend.xml | cut -c1-200)"
cat $L
