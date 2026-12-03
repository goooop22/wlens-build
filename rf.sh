PKG=com.Wannoous.wlens
NEW=app/build/outputs/apk/debug/app-x86_64-debug.apk
mkdir -p shots; L=shots/rf.txt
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
counts() { pulldb; python3 dbtool.py q dbc2 "select path, count(*), sum(text='MARKER'), sum(ocrDone) from screenshots group by path" 2>&1 | tee -a $L; }
python3 - <<'PY'
from PIL import Image, ImageDraw
for i in range(6):
    im=Image.new('RGB',(1080,2400),(255,255,255)); d=ImageDraw.Draw(im); d.rectangle([100,300+i*60,900,500+i*60],fill=(20+i*25,80,160)); d.text((120,900),"folder test %d"%i,fill=(0,0,0)); im.save('r%d.png'%i)
PY
n=0
for d in Pictures/WhatsApp DCIM/Camera; do adb shell mkdir -p /sdcard/$d; for k in 1 2 3; do adb push r$n.png /sdcard/$d/rf_$n.png >/dev/null; scan /sdcard/$d/rf_$n.png; n=$((n+1)); done; done
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 40
tapt has "الإعدادات"; sleep 3
tapt exact "تغيير"; sleep 4
tapt has "تحديد الكل"; sleep 1
tapt exact "تم"; sleep 60
say "== after first scan (all folders ticked)"; counts
# mark every row of WhatsApp and Camera with MARKER text directly in the DB
adb shell am force-stop $PKG; sleep 2
UID_=$(adb shell stat -c %u /data/data/$PKG | tr -d '\r')
adb shell "cd /data/data/$PKG/databases && ls" | tee -a $L
pulldb
python3 - <<'PY'
import sqlite3
c=sqlite3.connect('dbc2/wlens.db'); 
print('updated', c.execute("update screenshots set text='MARKER' where path like '%WhatsApp%' or path like '%Camera%'").rowcount); c.commit(); c.execute('pragma wal_checkpoint(truncate)'); c.close()
PY
adb shell "rm -f /data/data/$PKG/databases/wlens.db-wal /data/data/$PKG/databases/wlens.db-shm"
adb push dbc2/wlens.db /data/data/$PKG/databases/wlens.db >/dev/null
adb shell "chown $UID_:$UID_ /data/data/$PKG/databases/wlens.db; restorecon /data/data/$PKG/databases/wlens.db" 
say "== after marking"; counts
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 20
say "== after restart before reindex"; counts
tapt has "الإعدادات"; sleep 3
tapt exact "تغيير"; sleep 4
cap g1-sheet-icons
dump shots/cur.xml; python3 - <<'PY' | tee -a shots/rf.txt
import re,xml.etree.ElementTree as ET
ns=list(ET.parse('shots/cur.xml').iter('node'))
def c(n):
    b=list(map(int,re.findall(r'\d+',n.get('bounds'))));return (b[0]+b[2])//2,(b[1]+b[3])//2
wa=[c(n) for n in ns if (n.get('text') or '')=='WhatsApp']
ic=[c(n) for n in ns if 'إعادة فهرسة المجلد' in (n.get('content-desc') or '')]
print('whatsapp rows',wa,'icons',ic)
if wa and ic:
    y=wa[0][1]; best=min(ic,key=lambda p:abs(p[1]-y)); open('shots/tap.txt','w').write('%d %d'%best)
PY
[ -f shots/tap.txt ] && adb shell input tap $(cat shots/tap.txt); sleep 2
cap g2-dialog
dump shots/cur.xml; say "DIALOG: $(python3 ui.py texts shots/cur.xml | cut -c1-400)"
tapt exact "إعادة الفهرسة"; sleep 45
say "== after reindex of WhatsApp only (WhatsApp rows should have MARKER=0, Camera rows MARKER=3)"; counts
cap g3-after
say "$(adb logcat -d | grep -E 'FATAL' -A5 | head -8)"
