import sqlite3,json,sys
T=json.load(open('g2/truth.json'))
con=sqlite3.connect('file:dbc2/wlens.db?mode=ro',uri=True)
for n,ls in T.items():
    r=con.execute("select text,ocrDone from screenshots where name like ?",(f'%{n}%',)).fetchone()
    if not r: print(n,'NOT IN DB'); continue
    txt=r[0] or ''
    miss=[]; 
    for l in ls:
        w=l.split()[0]
        if w not in txt: miss.append(w)
    print(f'{n}: ocrDone={r[1]} chars={len(txt)} first-words-missing={miss}')
    print('  TEXT:',txt.replace('\n',' | ')[:600])
