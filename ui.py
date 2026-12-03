import re,sys,xml.etree.ElementTree as ET
# usage: ui.py find FILE MODE TEXT  -> prints "x y" of first node whose text/desc matches (MODE exact|has); empty if none
def nodes(f):
    for n in ET.parse(f).iter('node'):
        yield n
def find(f,mode,t):
    for n in nodes(f):
        for v in (n.get('text') or '', n.get('content-desc') or ''):
            if (mode=='exact' and v.strip()==t) or (mode=='has' and t.lower() in v.lower()):
                b=list(map(int,re.findall(r'\d+',n.get('bounds'))));return '%d %d'%((b[0]+b[2])//2,(b[1]+b[3])//2)
    return ''
if sys.argv[1]=='find': print(find(sys.argv[2],sys.argv[3],sys.argv[4]))
if sys.argv[1]=='texts': print([ (n.get('text') or n.get('content-desc')) for n in nodes(sys.argv[2]) if (n.get('text') or n.get('content-desc'))][:60])
