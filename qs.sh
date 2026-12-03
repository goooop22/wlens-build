PKG=com.Wannoous.wlens
NEW=app/build/outputs/apk/debug/app-x86_64-debug.apk
mkdir -p shots; L=shots/qs.txt
say() { echo "$@" | tee -a $L; }
adb shell settings put global hide_error_dialogs 1 >/dev/null 2>&1
sleep 40
adb root; adb wait-for-device; sleep 4
adb install -r $NEW >/dev/null 2>&1 || say INSTALL_FAILED
adb shell pm grant $PKG android.permission.READ_MEDIA_IMAGES
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
adb shell appops set $PKG MANAGE_EXTERNAL_STORAGE allow >/dev/null 2>&1
cat qs/expected.txt | tee -a $L
adb shell mkdir -p /sdcard/Pictures/Screenshots
adb push qs/. /sdcard/Pictures/Screenshots/ >/dev/null 2>&1
adb shell 'for f in /sdcard/Pictures/Screenshots/Screenshot_qs*.png; do am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file://$f >/dev/null 2>&1; done'
sleep 20
say "images on device: $(adb shell 'ls /sdcard/Pictures/Screenshots | wc -l' | tr -d '\r')"
pulldb() { rm -rf dbc2; mkdir dbc2; for f in wlens.db wlens.db-wal wlens.db-shm; do adb exec-out run-as $PKG cat databases/$f > dbc2/$f 2>/dev/null; done; }
adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1
for i in $(seq 1 30); do sleep 10; pulldb; N=$(python3 dbtool.py q dbc2 "select count(*) from screenshots" 2>&1 | tr -d '(),'); echo "rows=$N" ; [ "${N:-0}" -ge 600 ] 2>/dev/null && break; done
say "rows indexed: $N"
pulldb; python3 dbtool.py q dbc2 "select count(*), sum(ocrDone), sum(category='qr') from screenshots" | tee -a $L
adb shell am force-stop $PKG; sleep 2
UID_=$(adb shell stat -c %u /data/data/$PKG | tr -d '\r')
pulldb
python3 - <<'PY'
import sqlite3
c=sqlite3.connect('dbc2/wlens.db')
print('prepared', c.execute("update screenshots set ocrDone=1, text='', category=NULL").rowcount); c.commit(); c.execute('pragma wal_checkpoint(truncate)'); c.close()
PY
adb shell "rm -f /data/data/$PKG/databases/wlens.db-wal /data/data/$PKG/databases/wlens.db-shm /data/data/$PKG/shared_prefs/wlens_qr.xml"
adb push dbc2/wlens.db /data/data/$PKG/databases/wlens.db >/dev/null
adb shell "chown $UID_:$UID_ /data/data/$PKG/databases/wlens.db; restorecon /data/data/$PKG/databases/wlens.db"
for p in 1 2 3 4 5 6 7 8 9 10 11 12 13 14 15 16 17 18 19 20 21 22 23 24; do
  adb logcat -c
  adb shell am force-stop $PKG; sleep 2
  adb shell am start -n $PKG/com.wannoous.wlens.MainActivity >/dev/null 2>&1; sleep 50
  L1=$(adb logcat -d | grep WLensQR | tail -1 | sed -E 's/^.* I WLensQR: //'); say "pass $p: ${L1:-no backfill line}"
  echo "$L1" | grep -q "scanned 0 of" && break
  [ -z "$L1" ] && [ $p -gt 2 ] && break
done
pulldb; python3 dbtool.py q dbc2 "select count(*), sum(category='qr') from screenshots" | tee -a $L
python3 dbtool.py q dbc2 "select count(*) from screenshots where category='qr' and name not in (select name from screenshots where 0)" >/dev/null
say "$(adb logcat -d | grep -E 'FATAL' -A5 | head -8)"
