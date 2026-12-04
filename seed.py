import sqlite3, random, sys, time
db = sys.argv[1]; n = int(sys.argv[2])
random.seed(7)
AR = "تحويل مبلغ رقم الحساب مرحبا كيف حالك الحمد لله اتفقنا الساعه خمسه غدا الاجتماع رابط الفاتوره كهرباء مياه ايجار شحن طلب توصيل المكالمه الرسايل الملف الايميل احمد محمد سارة علي البنك الاهلي فودافون اورنج رصيد باقه انترنت موعد الدكتور تذكره حجز رحله مطار قطار محاضره امتحان واجب كتاب".split()
EN = "payment account number meeting tomorrow invoice order delivery download update password code verify link article news bank balance ticket booking flight train lecture exam".split()
con = sqlite3.connect(db)
cols = [r[1] for r in con.execute("PRAGMA table_info(screenshots)")]
con.execute("DELETE FROM screenshots")
try: con.execute("DELETE FROM shots_fts")
except Exception as e: print("fts", e)
cats = ["receipts","chats","links","codes","maps","study","tickets",None,None,None]
dims = [(1080,2400),(1080,2340),(720,1600),(1440,3200)]
now = int(time.time()*1000)
rows = []; fts = []
for i in range(n):
    id_ = 9000000 + i
    if random.random() < 0.7:
        words = [random.choice(AR) for _ in range(random.randint(12, 30))] + [random.choice(EN) for _ in range(random.randint(0, 8))]
        if random.random() < 0.05: words.append("01" + "".join(random.choice("0123456789") for _ in range(9)))
        random.shuffle(words); text = " ".join(words)
    else:
        text = ""
    w, h = random.choice(dims)
    d = dict(id=id_, uri="content://media/external/images/media/%d" % id_, name="Screenshot_%d.png" % i,
             path="Pictures/Screenshots/", dateAdded=now - i*60000, width=w, height=h, sizeBytes=random.randint(100000, 900000),
             text=text, ocrDone=1, langFlags=(1 if text else 0), category=random.choice(cats), catManual=0, trashed=0,
             textSig=text[:160], starred=1 if random.random() < 0.03 else 0, phash="%064x" % random.getrandbits(256),
             catRule=None, catRuleWords="")
    rows.append(tuple(d.get(c) for c in cols)); fts.append((id_, d["name"].lower(), text))
con.executemany("INSERT INTO screenshots(%s) VALUES(%s)" % (",".join(cols), ",".join("?"*len(cols))), rows)
try: con.executemany("INSERT INTO shots_fts(rowid,name,text) VALUES(?,?,?)", fts)
except Exception as e: print("fts insert", e)
con.commit(); con.execute("PRAGMA wal_checkpoint(TRUNCATE)")
print(con.execute("SELECT COUNT(*), SUM(text != '') FROM screenshots").fetchone())
con.close()
