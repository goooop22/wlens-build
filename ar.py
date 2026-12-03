import re,sys,xml.etree.ElementTree as ET
def nodes(f): return list(ET.parse(f).iter('node'))
def box(n): return list(map(int,re.findall(r'\d+',n.get('bounds'))))
def cen(n):
    b=box(n); return ((b[0]+b[2])//2,(b[1]+b[3])//2)
cmd,f=sys.argv[1],sys.argv[2]
if cmd=='center':          # center NAME  -> exact text or content-desc, optional regex with 're:'
    t=sys.argv[3]
    for n in nodes(f):
        v=(n.get('text') or n.get('content-desc') or '').strip()
        if (t.startswith('re:') and re.match(t[3:],v)) or v==t:
            print('%d %d'%cen(n)); break
if cmd=='order':           # order FILE name1 name2 ... -> names found, sorted visually (rows top to bottom, RTL right to left)
    names=sys.argv[3:]; got=[]
    for n in nodes(f):
        v=(n.get('text') or n.get('content-desc') or '').strip()
        for nm in names:
            if v==nm or re.match('^'+re.escape(nm)+r'\s*[0-9٠-٩]+$',v): got.append((cen(n)[1]//120,-cen(n)[0],v))
    print([v for _,_,v in sorted(got)])
if cmd=='texts':
    print([(n.get('text') or n.get('content-desc')) for n in nodes(f) if (n.get('text') or n.get('content-desc'))][:70])
