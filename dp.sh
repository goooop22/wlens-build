PKG=com.Wannoous.wlens
NEW=app/build/outputs/apk/debug/app-x86_64-debug.apk
mkdir -p shots; L=shots/hm.txt
say() { echo "$@" | tee -a $L; }
adb shell settings put global hide_error_dialogs 1 >/dev/null 2>&1
sleep 40
adb root; adb wait-for-device; sleep 3
adb install -r $NEW >/dev/null 2>&1 || say INSTALL_FAILED
adb shell pm grant $PKG android.permission.READ_MEDIA_IMAGES
dump() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml shots/$1.xml >/dev/null 2>&1; }
cap() { adb exec-out screencap -p > shots/real-$1.png; }
tapt() { dump cur; XY=$(python3 ui.py find shots/cur.xml "$1" "$2"); if [ -z "$XY" ]; then say "NOT FOUND: $2 :: $(python3 ui.py texts shots/cur.xml | cut -c1-300)"; return 1; fi; adb shell input tap $XY; return 0; }
texts() { python3 ui.py texts shots/$1.xml | cut -c1-${2:-400}; }
say "NET: $(adb shell ping -c 2 -W 3 api.github.com 2>&1 | tail -2 | tr '\n' ' ')"
adb shell am start -a android.intent.action.VIEW -d "wlens://go?to=updates" -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 10
dump u0; say "U0: $(texts u0)"; cap u0
adb logcat -c
tapt exact "Check for updates"; sleep 8
dump u1; say "U1 after check: $(texts u1)"; cap u1
adb logcat -d -s WLensUpdate:V > shots/upd1.txt; say "LOG1: $(tr '\n' '|' < shots/upd1.txt | cut -c1-600)"
tapt exact "Download and install"; 
for i in $(seq 1 40); do sleep 4; dump u2; has=$(grep -c 'text="Install"' shots/u2.xml); [ "$has" != "0" ] && break; done
say "U2 after download: $(texts u2)"; cap u2
adb logcat -d -s WLensUpdate:V > shots/upd2.txt; say "LOG2: $(tr '\n' '|' < shots/upd2.txt | cut -c1-900)"
# offline: manual check must say "Could not check"
adb shell svc wifi disable; adb shell svc data disable; sleep 5
adb shell am force-stop $PKG; sleep 2
adb shell am start -a android.intent.action.VIEW -d "wlens://go?to=updates" -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 8
adb logcat -c
tapt exact "Check for updates"; sleep 8
dump u3; say "U3 offline: $(texts u3)"; cap u3
adb logcat -d -s WLensUpdate:V > shots/upd3.txt; say "LOG3: $(tr '\n' '|' < shots/upd3.txt | cut -c1-600)"
adb shell svc wifi enable; adb shell svc data enable
adb logcat -d -b crash > shots/crash.txt 2>&1; say "CRASH_LINES=$(grep -c 'FATAL EXCEPTION' shots/crash.txt)"
cat $L
