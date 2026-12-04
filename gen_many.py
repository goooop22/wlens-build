import random, os, glob, sys
from PIL import Image, ImageDraw, ImageFont
n = int(sys.argv[1]); os.makedirs("v2", exist_ok=True); random.seed(11)
def pick(c):
    for x in c:
        m = glob.glob(x, recursive=True)
        if m: return m[0]
AR = pick(["/usr/share/fonts/truetype/noto/NotoNaskhArabic-Regular.ttf", "/usr/share/fonts/**/NotoNaskhArabic*.ttf", "/usr/share/fonts/**/*rabic*.ttf"])
EN = pick(["/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf", "/usr/share/fonts/**/DejaVuSans.ttf"])
fa = ImageFont.truetype(AR or EN, 44); fe = ImageFont.truetype(EN, 40)
W = "تحويل مبلغ رقم الحساب مرحبا كيف حالك الحمد لله الاجتماع رابط الفاتورة كهرباء مياه ايجار شحن".split()
E = "payment account number meeting tomorrow invoice order delivery download update password code verify".split()
for i in range(n):
    im = Image.new("RGB", (720, 1600), (random.randint(235, 255), random.randint(235, 255), random.randint(235, 255)))
    d = ImageDraw.Draw(im)
    d.rectangle([0, 0, 720, 90], fill=(random.randint(0, 90), random.randint(0, 90), random.randint(100, 200)))
    y = 140
    for k in range(random.randint(8, 16)):
        if random.random() < 0.6: t = " ".join(random.choice(W) for _ in range(random.randint(3, 6))); d.text((680, y), t, font=fa, fill=(20, 20, 20), anchor="ra")
        else: t = " ".join(random.choice(E) for _ in range(random.randint(2, 5))) + " %d" % random.randint(1000, 99999); d.text((40, y), t, font=fe, fill=(20, 20, 20))
        y += random.randint(70, 120)
    d.rectangle([random.randint(0, 300), 1300, random.randint(400, 700), 1500], fill=(random.randint(0, 255), random.randint(0, 255), random.randint(0, 255)))
    im.save("v2/p_%04d.png" % i, optimize=False, compress_level=1)
print(n, "images", sum(os.path.getsize(f) for f in glob.glob("v2/*.png")) // 1024, "KB")
