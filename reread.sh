PKG=com.Wannoous.wlens
NEW=app/build/outputs/apk/debug/app-x86_64-debug.apk
mkdir -p shots tx; L=shots/reread.txt
say() { echo "$@" | tee -a $L; }
cat > tx/a.html <<'H'
<html dir="rtl"><body style="margin:0;background:#fff;font-family:'DejaVu Sans';width:1080px;height:2400px;font-size:46px;color:#111;padding:140px 60px"><p>فاتورة الكهرباء لشهر نوفمبر</p><p>المبلغ المستحق ٢٤٠ جنيه مصري</p><p dir="ltr">Invoice number 48213 due on December 15</p><p>تم التحويل بنجاح إلى حساب أحمد محمد</p><p style="font-size:30px;color:#777">آخر موعد للسداد قبل نهاية الشهر</p></body></html>
H
cat > tx/b.html <<'H'
<html><body style="margin:0;background:#223;width:1080px;height:2400px"><div style="margin:900px 300px;width:400px;height:400px;background:linear-gradient(#335,#779)"></div></body></html>
H
google-chrome --headless --no-sandbox --disable-gpu --hide-scrollbars --screenshot=tx/Screenshot_textA.png --window-size=1080,2400 tx/a.html >/dev/null 2>&1
google-chrome --headless --no-sandbox --disable-gpu --hide-scrollbars --screenshot=tx/Screenshot_blankB.png --window-size=1080,2400 tx/b.html >/dev/null 2>&1
ls -la tx | tee -a $L
adb shell settings put global animator_duration_scale 0
sleep 40
adb root; adb wait-for-device; sleep 4
adb install -r $NEW >/dev/null 2>&1 || say INSTALL_FAILED
adb shell pm grant $PKG android.permission.READ_MEDIA_IMAGES
adb shell appops set $PKG MANAGE_EXTERNAL_STORAGE allow >/dev/null 2>&1
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 10
adb shell mkdir -p /sdcard/Pictures/Screenshots
adb push tx/Screenshot_textA.png /sdcard/Pictures/Screenshots/ >/dev/null
adb push tx/Screenshot_blankB.png /sdcard/Pictures/Screenshots/ >/dev/null
for f in Screenshot_textA Screenshot_blankB; do adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Pictures/Screenshots/$f.png >/dev/null 2>&1; done
adb logcat -c
adb shell am force-stop $PKG; sleep 2
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 25
say "FIRST READ:"; adb logcat -d | grep "WLensOCR" | grep -E "textA|blankB" | cut -c1-400 | tee -a $L
readagain() { # name label
  adb shell am start -f 0x10008000 -n $PKG/com.wannoous.wlens.MainActivity -d "'wlens://go?to=detail&name=$1'" >/dev/null 2>&1; sleep 8
  adb shell input swipe 540 1700 540 500 300; sleep 1; adb shell input swipe 540 1700 540 500 300; sleep 2
  adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull /sdcard/u.xml shots/u-$2.xml >/dev/null 2>&1
  XY=$(python3 - <<P
import re
x=open('shots/u-$2.xml',encoding='utf8').read()
m=re.search(r'text="Re-read this shot"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',x) or re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"[^>]*text="Re-read this shot"',x)
print((int(m.group(1))+int(m.group(3)))//2, (int(m.group(2))+int(m.group(4)))//2) if m else print("")
P
)
  say "tap $2 at [$XY]"
  [ -n "$XY" ] && adb shell input tap $XY
  sleep 10
}
adb logcat -c
readagain textA reread1; readagain textA reread2; readagain blankB reread3; readagain blankB reread4
say "REREADS:"; adb logcat -d | grep "WLensOCR" | grep -E "textA|blankB" | cut -c1-400 | tee -a $L
adb exec-out screencap -p > shots/reread-end.png
cat $L
