PKG=com.Wannoous.wlens
NEW=app/build/outputs/apk/debug/app-x86_64-debug.apk
mkdir -p shots; L=shots/final2.txt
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

PNG=com.Wannoous.wlens
snap() { rm -rf dbc2; mkdir dbc2; for f in wlens.db wlens.db-wal wlens.db-shm; do adb exec-out run-as $PKG cat databases/$f > dbc2/$f 2>/dev/null; done; }
scan() { adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file://$1 >/dev/null 2>&1; }
dump() { adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml $1 >/dev/null 2>&1; }

# ---- 1. OCR edge test
adb shell mkdir -p /sdcard/Pictures/Screenshots
for n in ocrA ocrB ocrC ocrD ocrE ocrF; do adb push g2/$n.png /sdcard/Pictures/Screenshots/Screenshot_$n.png >/dev/null; scan /sdcard/Pictures/Screenshots/Screenshot_$n.png; done
adb shell am force-stop $PKG; sleep 2
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 75
snap; python3 chk2.py > shots/ocr.txt 2>&1; cat shots/ocr.txt | tee -a $L

# ---- 2. duplicates
cat > t1.html <<'H'
<html dir="rtl"><body style="margin:0;background:#fff;font-family:sans-serif;width:1080px;height:2400px;font-size:46px;color:#111;padding:140px 60px"><p>فاتورة الكهرباء لشهر نوفمبر</p><p>المبلغ المستحق ٢٤٠ جنيه</p></body></html>
H
cat > t2.html <<'H'
<html dir="rtl"><body style="margin:0;background:#123;font-family:sans-serif;width:1080px;height:2400px;font-size:46px;color:#fff;padding:300px 60px"><p>تحويل ناجح إلى حساب أحمد</p><p>رقم العملية ٩٩١٢٣</p></body></html>
H
google-chrome --headless --no-sandbox --disable-gpu --hide-scrollbars --screenshot=t1.png --window-size=1080,2400 t1.html >/dev/null 2>&1
google-chrome --headless --no-sandbox --disable-gpu --hide-scrollbars --screenshot=t2.png --window-size=1080,2400 t2.html >/dev/null 2>&1
adb shell mkdir -p /sdcard/Pictures/Screenshots/Telegram
adb push t1.png /sdcard/Pictures/Screenshots/Screenshot_dupA.png >/dev/null
adb push t1.png /sdcard/Pictures/Screenshots/Screenshot_dupB.png >/dev/null
adb push t2.png /sdcard/Pictures/Screenshots/Screenshot_dupE.png >/dev/null
adb push t2.png /sdcard/Pictures/Screenshots/Telegram/tg_dupF.png >/dev/null
for f in Screenshot_dupA.png Screenshot_dupB.png Screenshot_dupE.png Telegram/tg_dupF.png; do scan /sdcard/Pictures/Screenshots/$f; done
adb shell am force-stop $PKG; sleep 2
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 45
adb shell am start -f 0x10008000 -n $PKG/com.wannoous.wlens.MainActivity -d "'wlens://go?to=dups'" >/dev/null 2>&1; sleep 12
adb exec-out screencap -p > shots/dups-1.png
dump shots/d1.xml
say "DUPS 1 texts: $(python3 -c "import re;print(re.findall(r'text=.([^\"]+).',open('shots/d1.xml',encoding='utf8').read())[:40])")"
say "DUPS summary before: $(python3 dupui.py summary shots/d1.xml)"
python3 dupui.py dbg shots/d1.xml | head -20 | tee -a $L
XY=$(python3 dupui.py thumb shots/d1.xml 0); say "tap thumb0 at $XY"
adb shell input tap $XY; sleep 2
adb exec-out screencap -p > shots/dups-2-toggled.png; dump shots/d2.xml
say "DUPS summary after 1 tap: $(python3 dupui.py summary shots/d2.xml)"
OXY=$(python3 dupui.py open shots/d2.xml 1); say "tap open-button at $OXY"
adb shell input tap $OXY; sleep 4
adb exec-out screencap -p > shots/dups-3-opened.png
adb shell input keyevent KEYCODE_BACK; sleep 3
adb exec-out screencap -p > shots/dups-4-back.png; dump shots/d4.xml
say "DUPS summary after open+BACK (selection kept if equal to 'after 1 tap'): $(python3 dupui.py summary shots/d4.xml)"
XY=$(python3 dupui.py thumb shots/d4.xml 0); adb shell input tap $XY; sleep 2; dump shots/d5.xml
say "DUPS summary after 2nd tap on same thumb (should equal before): $(python3 dupui.py summary shots/d5.xml)"
adb logcat -d | grep -E "FATAL" | head -5 >> $L

# ---- 3. first-launch service with 600 new shots found at launch
adb shell am force-stop $PKG
adb push app/src/main/res/drawable-nodpi/wlens_wordmark.png /data/local/tmp/w.png >/dev/null
adb shell "mkdir -p /sdcard/Pictures/Screenshots; for i in \$(seq 1 600); do cp /data/local/tmp/w.png /sdcard/Pictures/Screenshots/Screenshot_20261201_\$i.png; echo \$i >> /sdcard/Pictures/Screenshots/Screenshot_20261201_\$i.png; done"
adb shell "for f in /sdcard/Pictures/Screenshots/Screenshot_20261201_*.png; do am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file://\$f >/dev/null 2>&1; done"
sleep 20
adb logcat -c
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1
sleep 12
snap
say "SVC1 after launch: db=$(python3 dbtool.py count dbc2) log=$(adb logcat -d | grep -E 'WLensSvc' | tr '\n' ';' | sed 's/[^;]*WLensSvc: //g')"
adb shell dumpsys notification --noredact | grep -A14 "pkg=$PKG" | grep -E "importance|flags=" | head -3 | tr '\n' '|' | tee -a $L
adb shell input keyevent KEYCODE_HOME; sleep 2
adb shell cmd statusbar expand-notifications; sleep 2
adb exec-out screencap -p > shots/svc-1-shade.png
adb shell cmd statusbar collapse
for i in 1 2 3 4 5 6; do sleep 20; snap; say "SVC1 wait $i: pid=$(adb shell pidof $PKG|tr -d '\r') db=$(python3 dbtool.py count dbc2)"; done
say "SVC1 log: $(adb logcat -d | grep -E 'WLensSvc' | tr '\n' ';' | sed 's/[^;]*WLensSvc: //g')"
cat $L
