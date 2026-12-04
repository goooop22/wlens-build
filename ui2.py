import re,sys,xml.etree.ElementTree as ET
f,t=sys.argv[1],sys.argv[2]; r=''
for n in ET.parse(f).iter('node'):
    for v in (n.get('text') or '', n.get('content-desc') or ''):
        if v.strip()==t:
            b=list(map(int,re.findall(r'\d+',n.get('bounds'))));r='%d %d'%((b[0]+b[2])//2,(b[1]+b[3])//2)
print(r)
