import sqlite3, sys, time, re, unicodedata
db = sys.argv[1]
def norm(s):
    s = unicodedata.normalize("NFKC", s)
    s = re.sub("[\u064B-\u065F\u0670]", "", s).replace("ـ", "")
    for a, b in (("أ","ا"),("إ","ا"),("آ","ا"),("ى","ي"),("ة","ه"),("ؤ","و"),("ئ","ي")): s = s.replace(a, b)
    return re.sub(r"\s+", " ", s.lower()).strip()
con = sqlite3.connect(db)
cols = [r[1] for r in con.execute("PRAGMA table_info(screenshots)")]
con.execute("DELETE FROM screenshots")
try: con.execute("DELETE FROM shots_fts")
except Exception as e: print("fts", e)
now = int(time.time()*1000)
rows = []; fts = []; n = [0]
def add(text, path, age_min):
    n[0] += 1; i = n[0]
    d = dict(id=7000000+i, uri="content://media/external/images/media/%d" % (7000000+i), name="Screenshot_%d.png" % i, path=path,
             dateAdded=now - age_min*60000, width=1080, height=2400, sizeBytes=300000, text=text, ocrDone=1, langFlags=1, category=None,
             catManual=0, trashed=0, textSig=text[:160], starred=0, phash="%064x" % (i*7919), catRule=None, catRuleWords="")
    rows.append(tuple(d.get(c) for c in cols)); fts.append((d["id"], d["name"].lower(), norm(text)))
S = "Pictures/Screenshots/"
add("وصلتك الفاتورة الشهرية للكهرباء", S, 1)          # الفاتورة
add("ظهرت النتائج النهائية للامتحان", S, 2)            # النتائج
add("تم التحويل بالبنك الاهلي", S, 3)                  # التحويل / بالبنك
add("وصلت الرسالة من احمد", S, 4)                      # الرسالة
add("فاتورة المياه جاهزة", S, 5)                       # control: bare word
add("تحويل ناجح الي الحساب", S, 6)                     # control: bare word
add("طلب جديد تم والحمد لله", S, 7)                    # والحمد
for k in range(450): add("ملاحظه كلمه نادره رقم %d" % k, S, 100 + k)   # 450 newer shots with the word
for k in range(3): add("ملاحظه كلمه نادره قديمه %d" % k, "Pictures/Other/", 100000 + k)  # 3 older shots in another folder
con.executemany("INSERT INTO screenshots(%s) VALUES(%s)" % (",".join(cols), ",".join("?"*len(cols))), rows)
con.executemany("INSERT INTO shots_fts(rowid,name,text) VALUES(?,?,?)", fts)
con.commit(); con.execute("PRAGMA wal_checkpoint(TRUNCATE)")
print(con.execute("SELECT COUNT(*) FROM screenshots").fetchone())
