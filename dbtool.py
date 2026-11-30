import sqlite3, sys, json
cmd, d = sys.argv[1], sys.argv[2]
try:
    con = sqlite3.connect(f"file:{d}/wlens.db?mode=ro", uri=True)
except Exception as e:
    print("ERR", e); sys.exit(1)
try:
    if cmd == "count":
        print(con.execute("SELECT COUNT(*) FILTER (WHERE ocrDone=1), COUNT(*) FROM screenshots").fetchone())
    elif cmd == "cols":
        print(",".join(r[1] for r in con.execute("PRAGMA table_info(screenshots)")))
    elif cmd == "dump":
        cols = [r[1] for r in con.execute("PRAGMA table_info(screenshots)")]
        out = {}
        for r in con.execute("SELECT * FROM screenshots"):
            o = dict(zip(cols, r)); out[o["name"]] = {k: o.get(k) for k in ("text", "category", "starred", "trashed", "phash", "ocrDone")}
        json.dump(out, open(sys.argv[3], "w"), ensure_ascii=False)
        print(len(out))
    elif cmd == "q":
        for r in con.execute(sys.argv[3]): print(r)
except Exception as e:
    print("ERR", e); sys.exit(1)
