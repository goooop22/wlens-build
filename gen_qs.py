import random, qrcode, os
from PIL import Image, ImageDraw, ImageFont
random.seed(7)
os.makedirs('qs', exist_ok=True)
try: font=ImageFont.truetype('/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf',44)
except Exception: font=None
words="invoice total payment account transfer message hello meeting tomorrow order delivered balance receipt thanks".split()
def page(i):
    bg=random.choice([(255,255,255),(18,18,18),(240,236,226),(30,40,60)])
    fg=(0,0,0) if sum(bg)>400 else (235,235,235)
    im=Image.new('RGB',(1080,2400),bg); d=ImageDraw.Draw(im)
    for r in range(random.randint(10,40)):
        d.text((60,120+r*55),' '.join(random.choice(words) for _ in range(random.randint(3,9))),fill=fg,font=font)
    for _ in range(random.randint(0,6)):
        x=random.randint(0,900);y=random.randint(200,2200);d.rectangle([x,y,x+random.randint(40,300),y+random.randint(40,300)],fill=(random.randint(0,255),random.randint(0,255),random.randint(0,255)))
    return im
qr_ids=set(random.sample(range(600),30))
neg_pattern=set(random.sample([i for i in range(600) if i not in qr_ids],20))
for i in range(600):
    im=page(i)
    if i in qr_ids:
        q=qrcode.make('https://example.com/pay/%d'%i).convert('RGB')
        s=random.choice([260,380,520,700]); q=q.resize((s,s),Image.NEAREST)
        im.paste(q,(random.randint(20,1080-s-20),random.randint(300,2400-s-100)))
    elif i in neg_pattern:
        d=ImageDraw.Draw(im); x0=random.randint(40,500); y0=random.randint(300,1500); c=random.choice([20,28,40])
        for a in range(14):
            for b in range(14):
                if (a+b)%2==0 or random.random()<0.3: d.rectangle([x0+a*c,y0+b*c,x0+a*c+c-1,y0+b*c+c-1],fill=(0,0,0))
    im.save('qs/Screenshot_qs%03d.png'%i, optimize=False, compress_level=1)
open('qs/expected.txt','w').write('qr=%d neg=%d total=600\n'%(len(qr_ids),len(neg_pattern)))
