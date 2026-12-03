PKG=com.Wannoous.wlens
NEW=app/build/outputs/apk/debug/app-x86_64-debug.apk
mkdir -p shots; L=shots/splash.txt
say() { echo "$@" | tee -a $L; }
adb shell settings put global window_animation_scale 1
adb shell settings put global transition_animation_scale 1
adb shell settings put global animator_duration_scale 1
sleep 40
adb root; adb wait-for-device; sleep 4
adb install -r $NEW >/dev/null 2>&1 || say INSTALL_FAILED
adb shell pm grant $PKG android.permission.READ_MEDIA_IMAGES
adb shell appops set $PKG MANAGE_EXTERNAL_STORAGE allow >/dev/null 2>&1
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 15
run() { # mode label n ; mode: cold|warm
  adb logcat -c
  if [ "$1" = cold ]; then adb shell am force-stop $PKG; sleep 2
  else adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 6; adb shell input keyevent KEYCODE_BACK; sleep 2; fi
  PID=$(adb shell pidof $PKG | tr -d '\r')
  adb shell am start -W -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1
  adb exec-out screencap -p > shots/$2-$3-a.png
  adb exec-out screencap -p > shots/$2-$3-b.png
  sleep 5
  say "$2 run $3 mode=$1 pidBefore=[$PID] -> $(adb logcat -d | grep WLensSplash | tail -1 | sed 's/.*WLensSplash: //')"
}
for mode in fixed old; do
  if [ $mode = old ]; then adb shell "run-as $PKG touch files/splash_old"; else adb shell "run-as $PKG rm -f files/splash_old"; fi
  for i in 1 2 3; do run cold $mode-cold $i; done
  for i in 1 2 3; do run warm $mode-warm $i; done
done
adb logcat -d | grep -E "FATAL|AndroidRuntime" | head -5 >> $L
cat $L
