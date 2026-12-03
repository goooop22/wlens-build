PKG=com.Wannoous.wlens
NEW=app/build/outputs/apk/debug/app-x86_64-debug.apk
mkdir -p shots; L=shots/splash2.txt
say() { echo "$@" | tee -a $L; }
adb shell settings put global window_animation_scale 1
adb shell settings put global transition_animation_scale 1
adb shell settings put global animator_duration_scale 1
sleep 40
adb root; adb wait-for-device; sleep 4
adb install -r $NEW >/dev/null 2>&1 || say INSTALL_FAILED
adb shell pm grant $PKG android.permission.READ_MEDIA_IMAGES
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
adb shell appops set $PKG MANAGE_EXTERNAL_STORAGE allow >/dev/null 2>&1
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 15
run() { # mode label n
  adb logcat -c
  case $1 in
    cold) adb shell am force-stop $PKG; sleep 2;;
    back) adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 6; adb shell input keyevent KEYCODE_BACK; sleep 2;;
    resume) adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 6; adb shell input keyevent KEYCODE_HOME; sleep 36;;
  esac
  PID=$(adb shell pidof $PKG | tr -d '\r')
  adb shell am start -W -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1
  adb exec-out screencap -p > shots/$2-$3-a.png
  adb exec-out screencap -p > shots/$2-$3-b.png
  sleep 5
  say "$2 run $3 mode=$1 pidBefore=[$PID] -> $(adb logcat -d | grep WLensSplash | tr '\n' ';' | sed 's/[^;]*WLensSplash: //g')"
}
for i in 1 2; do run cold cold $i; done
for i in 1 2; do run back newscreen $i; done
for i in 1 2; do run resume resume $i; done
adb shell settings put global animator_duration_scale 0
run cold scale0-cold 1
run resume scale0-resume 1
adb shell settings put global animator_duration_scale 1

# ---- foreground service: backlog, notification, kill and resume
cnt() { rm -rf dbc; mkdir dbc; for f in wlens.db wlens.db-wal wlens.db-shm; do adb exec-out run-as $PKG cat databases/$f > dbc/$f 2>/dev/null; done; python3 -c "import sqlite3;c=sqlite3.connect('dbc/wlens.db');print(c.execute('select count(*),sum(ocrDone=0) from screenshots where trashed=0').fetchone())"; }
notif() { adb shell dumpsys notification --noredact | grep -A14 "pkg=$PKG" | grep -E "importance|tickerText|android.title|android.text|flags=" | head -6 | tr '\n' '|'; echo; }
adb shell am force-stop $PKG
adb push app/src/main/res/drawable-nodpi/wlens_wordmark.png /data/local/tmp/w.png >/dev/null
adb shell "mkdir -p /sdcard/Pictures/Screenshots; for i in \$(seq 1 600); do cp /data/local/tmp/w.png /sdcard/Pictures/Screenshots/Screenshot_20261201_\$i.png; echo \$i >> /sdcard/Pictures/Screenshots/Screenshot_20261201_\$i.png; done; ls /sdcard/Pictures/Screenshots | wc -l"
adb shell "for f in /sdcard/Pictures/Screenshots/*.png; do am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file://\$f >/dev/null 2>&1; done"
sleep 5
adb logcat -c
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1
sleep 6
say "SVC after launch: db=$(cnt) notif=$(notif)"
say "SVC log: $(adb logcat -d | grep -E 'WLensSvc' | tr '\n' ';' | sed 's/[^;]*WLensSvc: //g')"
adb exec-out screencap -p > shots/svc-1-app.png
adb shell input keyevent KEYCODE_HOME; sleep 2
adb shell cmd statusbar expand-notifications; sleep 2
adb exec-out screencap -p > shots/svc-2-shade.png
adb shell cmd statusbar collapse
say "SVC after HOME: pid=$(adb shell pidof $PKG|tr -d '\r') db=$(cnt) notif=$(notif)"
adb shell am force-stop $PKG; sleep 3
say "SVC after kill: pid=[$(adb shell pidof $PKG|tr -d '\r')] db=$(cnt) notif=$(notif)"
adb logcat -c
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 10
adb shell input keyevent KEYCODE_HOME
say "SVC after reopen+HOME 10s: db=$(cnt) notif=$(notif) log=$(adb logcat -d | grep WLensSvc | tr '\n' ';' | sed 's/[^;]*WLensSvc: //g')"
for i in 1 2 3 4 5 6; do sleep 20; say "SVC wait $i: pid=$(adb shell pidof $PKG|tr -d '\r') db=$(cnt) notif=$(notif)"; done

# ---- duplicates screen: same image twice in Screenshots and once in WhatsApp
cat > tx.html <<'H'
<html dir="rtl"><body style="margin:0;background:#fff;font-family:'DejaVu Sans';width:1080px;height:2400px;font-size:46px;color:#111;padding:140px 60px"><p>فاتورة الكهرباء لشهر نوفمبر</p><p>المبلغ المستحق ٢٤٠ جنيه مصري</p><p dir="ltr">Invoice number 48213 due on December 15</p></body></html>
H
google-chrome --headless --no-sandbox --disable-gpu --hide-scrollbars --screenshot=dupimg.png --window-size=1080,2400 tx.html >/dev/null 2>&1
adb push dupimg.png /sdcard/Pictures/Screenshots/Screenshot_dupA.png >/dev/null
adb push dupimg.png /sdcard/Pictures/Screenshots/Screenshot_dupB.png >/dev/null
adb shell mkdir -p /sdcard/Pictures/WhatsApp
adb push dupimg.png /sdcard/Pictures/WhatsApp/IMG-dupC.png >/dev/null
for f in Screenshots/Screenshot_dupA Screenshots/Screenshot_dupB WhatsApp/IMG-dupC; do adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Pictures/$f.png >/dev/null 2>&1; done
adb shell am force-stop $PKG; sleep 2
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 40
adb shell am start -f 0x10008000 -n $PKG/com.wannoous.wlens.MainActivity -d "'wlens://go?to=dups'" >/dev/null 2>&1; sleep 10
adb exec-out screencap -p > shots/dups-1.png
adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml shots/ui-dups.xml >/dev/null 2>&1
say "DUPS ui texts: $(python3 -c "import re;print(re.findall(r'text=.([^\"]+).',open('shots/ui-dups.xml',encoding='utf8').read())[:30])")"

adb shell am start -f 0x10008000 -n $PKG/com.wannoous.wlens.MainActivity -d "'wlens://go?to=detail&name=Screenshot_20261201_5.png'" >/dev/null 2>&1; sleep 8
adb exec-out screencap -p > shots/detail-1.png
adb shell input swipe 540 1700 540 500 300; sleep 1; adb shell input swipe 540 1700 540 500 300; sleep 2
adb exec-out screencap -p > shots/detail-2.png
adb logcat -d | grep -E "WLensSvc|FATAL" | head -10 >> $L
cat $L
