import re,sys,xml.etree.ElementTree as ET
def nodes(f):
    out=[]
    for n in ET.parse(f).iter('node'):
        b=re.findall(r'\d+',n.get('bounds'));x0,y0,x1,y1=map(int,b)
        out.append(dict(t=n.get('text'),c=n.get('clickable')=='true',en=n.get('enabled')=='true',b=(x0,y0,x1,y1),w=x1-x0,h=y1-y0))
    return out
cmd,f=sys.argv[1],sys.argv[2]
N=nodes(f)
if cmd=='summary': print([n['t'] for n in N if n['t'] and 'shots' in n['t']][:1])
if cmd=='thumb':   # first enabled big clickable
    k=[n for n in N if n['c'] and n['en'] and 200<n['w']<340 and 250<n['h']<420]
    i=int(sys.argv[3]); b=k[i]['b']; print((b[0]+b[2])//2,(b[1]+b[3])//2+40)
if cmd=='open':
    k=[n for n in N if n['c'] and 40<n['w']<100 and 40<n['h']<100]
    i=int(sys.argv[3]); b=k[i]['b']; print((b[0]+b[2])//2,(b[1]+b[3])//2)
if cmd=='dbg':
    for n in N:
        if n['c']: print(n)
