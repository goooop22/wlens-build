import random, os, sys
from PIL import Image, ImageDraw
n=int(sys.argv[1]); os.makedirs("v3",exist_ok=True); random.seed(5)
W="تحويل مبلغ رقم الحساب مرحبا كيف حالك الحمد لله الاجتماع رابط الفاتورة كهرباء مياه ايجار شحن payment account number meeting tomorrow invoice order delivery download update password code verify".split()
for i in range(n):
    im=Image.new("RGB",(360,800),(random.randint(0,60),random.randint(0,60),random.randint(0,80)))
    d=ImageDraw.Draw(im); y=40
    for k in range(random.randint(4,9)):
        d.text((random.randint(10,120),y)," ".join(random.choice(W) for _ in range(4)),fill=(230,230,230)); y+=random.randint(30,70)
    d.rectangle([random.randint(0,100),600,random.randint(150,340),700],fill=(random.randint(0,255),random.randint(0,255),random.randint(0,255)))
    d.text((8,8),"b%05d"%i,fill=(255,255,255))
    im.save("v3/b_%05d.jpg"%i,quality=60)
print(n,"images",sum(os.path.getsize("v3/"+f) for f in os.listdir("v3"))//1024,"KB")
