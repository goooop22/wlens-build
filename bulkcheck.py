# usage: bulkcheck.py snap <dir> <outfile>   -> dump id,name,category,catManual
#        bulkcheck.py moved <before> <after> <N> -> rows newly in fblite == N and manual
#        bulkcheck.py removed <before> <after> <N> -> fblite rows that became NULL/manual == N, none else changed
#        bulkcheck.py same <before> <after> -> identical category/catManual for all rows
import sqlite3, sys
def rows(d):
    con = sqlite3.connect(f"file:{d}/wlens.db?mode=ro", uri=True)
    return {r[0]: (r[1], r[2], r[3]) for r in con.execute("SELECT id,name,category,catManual FROM screenshots WHERE trashed=0")}
m = sys.argv[1]
if m == "snap":
    r = rows(sys.argv[2])
    open(sys.argv[3], "w").write("\n".join(f"{k}|{v[0]}|{v[1]}|{v[2]}" for k, v in sorted(r.items())) + "\n"); print(len(r))
elif m in ("moved", "removed"):
    a, b, n = rows(sys.argv[2]), rows(sys.argv[3]), int(sys.argv[4])
    changed = [k for k in b if k in a and (a[k][1], a[k][2]) != (b[k][1], b[k][2])]
    if m == "moved":
        ok = [k for k in changed if b[k][1] == "fblite" and b[k][2] == 1]
    else:
        ok = [k for k in changed if a[k][1] == "fblite" and b[k][1] is None and b[k][2] == 1]
    print("changed", len(changed), "matching", len(ok), "expected", n, [b[k][0] for k in changed][:6])
    sys.exit(0 if len(changed) == n and len(ok) == n and n > 0 else 1)
elif m == "same":
    a, b = rows(sys.argv[2]), rows(sys.argv[3])
    diff = [k for k in a if k in b and (a[k][1], a[k][2]) != (b[k][1], b[k][2])]
    print("diff", len(diff), "rows", len(a), len(b), [(a[k][0], a[k][1:], b[k][1:]) for k in diff][:4])
    sys.exit(0 if not diff and len(a) == len(b) else 1)
