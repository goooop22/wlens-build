#!/usr/bin/env python3
"""Generate phone-like test screenshots with varied Arabic + English text for OCR tests."""
import os, glob
from PIL import Image, ImageDraw, ImageFont

os.makedirs("v", exist_ok=True)

def pick(cands):
    for c in cands:
        m = glob.glob(c)
        if m: return m[0]
    return None
AR_FONT = pick(["/usr/share/fonts/truetype/noto/NotoNaskhArabic-Regular.ttf",
                "/usr/share/fonts/**/NotoNaskhArabic*",
                "/usr/share/fonts/**/*rabic*"])
EN_FONT = pick(["/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf",
                "/usr/share/fonts/**/DejaVuSans.ttf"])
if AR_FONT is None: AR_FONT = EN_FONT

def _has_raqm():
    try:
        from PIL import features
        return features.check('raqm')
    except Exception:
        return False

if _has_raqm():
    # proper shaping + bidi from logical text via raqm; tesseract then reads it as real Arabic
    def ar(t): return t
    def F(path, size): return ImageFont.truetype(path, size, layout_engine=ImageFont.Layout.RAQM)
    print("gen_images: using raqm layout engine")
else:
    try:
        import arabic_reshaper
        from bidi.algorithm import get_display
        def ar(t): return get_display(arabic_reshaper.reshape(t))
    except Exception:
        def ar(t): return t
    def F(path, size): return ImageFont.truetype(path, size)
    print("gen_images: WARNING raqm missing, falling back to reshaper (reversed OCR expected)")

W, H = 1080, 2400

def bubble(d, x0, y0, x1, y1, color, radius=28):
    d.rounded_rectangle([x0, y0, x1, y1], radius=radius, fill=color)

def chat(name, dark, msgs, status="متصل الآن"):
    """WhatsApp-style chat: msgs = list of (text, is_arabic, outgoing)."""
    bg = (11, 20, 26) if dark else (239, 234, 225)
    out_c = (0, 92, 75) if dark else (217, 253, 211)
    in_c = (32, 44, 51) if dark else (255, 255, 255)
    out_t = (233, 237, 239) if dark else (17, 27, 33)
    in_t = out_t
    meta_t = (134, 150, 160) if dark else (102, 119, 128)
    hdr_c = (32, 44, 51) if dark else (240, 242, 245)
    hdr_t = (233, 237, 239) if dark else (17, 27, 33)
    im = Image.new("RGB", (W, H), bg)
    d = ImageDraw.Draw(im)
    # status bar
    fs = F(EN_FONT, 32)
    d.text((60, 30), "11:01", font=fs, fill=hdr_t)
    # header
    d.rectangle([0, 80, W, 200], fill=hdr_c)
    fh = F(AR_FONT, 52)
    d.text((W-60, 106), ar("أحمد المحمدي"), font=fh, fill=hdr_t, anchor="ra")
    # status at 44px: at 32px the detector read it only borderline (flipped between passes)
    d.text((W-60, 158), ar(status), font=F(AR_FONT, 44), fill=meta_t, anchor="ra")
    y = 260
    fm = F(AR_FONT, 44)
    fe = F(EN_FONT, 40)
    fsm = F(AR_FONT, 28)
    for text, is_ar, outgoing in msgs:
        t = ar(text) if is_ar else text
        font = fm if is_ar else fe
        box = d.textbbox((0, 0), t, font=font)
        tw, th = box[2]-box[0], box[3]-box[1]
        pad = 30
        bw, bh = tw + pad*2, th + pad*2 + 40
        if outgoing:
            x1 = W - 40
            bubble(d, x1-bw, y, x1, y+bh, out_c)
            d.text((x1-pad, y+pad), t, font=font, fill=out_t, anchor="ra")
            d.text((x1-pad, y+bh-46), ar("12:54 م"), font=fsm, fill=meta_t, anchor="ra")
        else:
            x0 = 40
            bubble(d, x0, y, x0+bw, y+bh, in_c)
            d.text((x0+bw-pad, y+pad), t, font=font, fill=in_t, anchor="ra")
            d.text((x0+bw-pad, y+bh-46), ar("12:55 م"), font=fsm, fill=meta_t, anchor="ra")
        y += bh + 26
    im.save(f"v/{name}")
    print("made", name)

chat("Screenshot_chat_dark.png", True, [
    ("أول ما يخلص، ومش هقدر أقول مدة محددة.", True, False),
    ("قولو تقديرلك للمدة ولو غلط أبقي صححها", True, True),
    ("لما تكتشف المدة الصح عادي", True, True),
    ("تقدير تقريبي: الملف جاهز بين 6 و8 مساء النهارده. وبعده ممكن جولة إصلاح ساعة أو اتنين لو ظهرت أخطاء.", True, False),
    ("تمام", True, True),
    ("الرقم الجديد 01077881234 احفظه", True, False),
])
# Arabic dark chat with a "last seen" header and no composer bar: exercises the status-line
# fallback path (generic chats) on an Arabic dark layout
chat("Screenshot_chat_lastseen_ar.png", True, [
    # no receipt keywords here: this shot must file as chats via the status line, not via text rules
    ("الملف اتبعت على الإيميل", True, False),
    ("تمام هراجعها النهارده", True, True),
    ("لو في حاجة ناقصة قولي", True, False),
], status="آخر ظهور اليوم الساعة 6:12 م")
chat("Screenshot_chat_light.png", False, [
    ("صباح الخير، الميتينج اتأجل لبكرة", True, False),
    ("ماشي، ابعتلي الدعوة الجديدة", True, True),
    ("الساعة 10 الصبح في قاعة 3", True, False),
])

def simple(name, lines, bg=(10,10,14), fg=(235,235,240)):
    im = Image.new("RGB", (W, H), bg)
    d = ImageDraw.Draw(im)
    y = 200
    for text, is_ar, size in lines:
        font = F(AR_FONT if is_ar else EN_FONT, size)
        t = ar(text) if is_ar else text
        d.text((W-80 if is_ar else 80, y), t, font=font, fill=fg,
               anchor="ra" if is_ar else "la")
        y += int(size * 1.9)
    im.save(f"v/{name}")
    print("made", name)

simple("Screenshot_receipt.png", [
    ("تحويل بنكي ناجح", True, 60),
    ("رقم الحساب: 4520 8831", True, 52),
    ("المبلغ: 450 جنيه", True, 52),
    ("Account number: 4520 8831", False, 48),
    ("Reference: TRX-99120", False, 48),
])
simple("Screenshot_links.png", [
    ("روابط مهمة", True, 56),
    ("https://example.com/article", False, 44),
    ("www.example.org/news", False, 44),
])
simple("Screenshot_code.png", [
    ("كود التفعيل", True, 56),
    ("Your verification code is 884213", False, 46),
])
simple("Screenshot_note_en.png", [
    ("Shopping list", False, 56),
    ("Milk, Eggs, Bread, Cheese", False, 48),
])
simple("Screenshot_note_ar.png", [
    ("قائمة المهام", True, 56),
    ("شراء الخبز والحليب", True, 48),
    ("مكالمة أحمد", True, 48),
])

# small text / status-bar style (notification shade)
im = Image.new("RGB", (W, H), (16, 18, 24))
d = ImageDraw.Draw(im)
fbig = F(AR_FONT, 44)
fsmall = F(AR_FONT, 26)
ftiny = F(AR_FONT, 20)
d.text((W-60, 120), ar("الإشعارات"), font=fbig, fill=(235,235,240), anchor="ra")
y = 240
for title, body in [("واتساب", "وصلتك 3 رسائل جديدة من أحمد"),
                    ("البنك الأهلي", "تم خصم مبلغ 250 جنيه من بطاقتك"),
                    ("التقويم", "تذكير: موعد طبيب الأسنان غداً 5 مساءً")]:
    d.rounded_rectangle([40, y, W-40, y+150], radius=24, fill=(30, 34, 42))
    d.text((W-80, y+25), ar(title), font=fsmall, fill=(235,235,240), anchor="ra")
    d.text((W-80, y+75), ar(body), font=ftiny, fill=(170,175,185), anchor="ra")
    y += 180
im.save("v/Screenshot_small.png"); print("made Screenshot_small.png")

# UI labels / buttons (settings-style)
im = Image.new("RGB", (W, H), (250, 250, 252))
d = ImageDraw.Draw(im)
fbig = F(AR_FONT, 52)
fmid = F(AR_FONT, 36)
d.text((W-60, 120), ar("الإعدادات"), font=fbig, fill=(20,20,26), anchor="ra")
y = 260
for label in ["الحساب", "الخصوصية", "الإشعارات", "المظهر", "اللغة", "حول التطبيق"]:
    d.rounded_rectangle([40, y, W-40, y+110], radius=20, fill=(255,255,255), outline=(220,220,226))
    d.text((W-80, y+35), ar(label), font=fmid, fill=(25,25,30), anchor="ra")
    y += 140
d.rounded_rectangle([40, y+20, W-40, y+130], radius=30, fill=(26, 115, 232))
fbtn = F(AR_FONT, 42)
d.text((W//2, y+50), ar("حفظ التغييرات"), font=fbtn, fill=(255,255,255), anchor="ma")
im.save("v/Screenshot_uilabels.png"); print("made Screenshot_uilabels.png")

# multi-line paragraph
simple("Screenshot_paragraph.png", [
    ("أخبار التقنية اليوم", True, 56),
    ("أعلنت الشركة عن إطلاق النسخة الجديدة", True, 40),
    ("من تطبيقها مع مميزات محسنة للبحث", True, 40),
    ("باللغة العربية ودعم أفضل للخطوط", True, 40),
    ("وتجربة استخدام أسرع بنسبة 30 في المئة", True, 40),
])
print("ALL DONE")

# --- Arabic web pages for real-engine (Chrome/HarfBuzz) rendering tests ---
os.makedirs("w", exist_ok=True)

news_html = """<!doctype html><html lang="ar" dir="rtl"><head><meta charset="utf-8">
<style>
body{font-family:sans-serif;margin:28px;background:#fff;color:#111;direction:rtl}
h1{font-size:44px;margin:0 0 8px}
.meta{color:#777;font-size:24px;margin-bottom:22px}
p{font-size:30px;line-height:1.9;margin:0 0 18px}
.small{font-size:19px;color:#555}
b.price{color:#b00}
</style></head><body>
<h1>افتتاح محطة مترو جديدة في الإسكندرية بحلول 2027</h1>
<div class="meta">نشر في 29 نوفمبر 2026 الساعة 14:35 &middot; قسم الاقتصاد</div>
<p>أعلنت الشركة إطلاق النسخة الجديدة من تطبيقها بعد شهور من التطوير، وقال المهندسون إن التحديث يحسّن استهلاك البطارية بنسبة 20% ويضيف دعما كاملا للغة العربية.</p>
<p>توقع محللون أن ترتفع الأسعار بنحو 450 جنيها في الربع الأول، بينما أكد المتحدث الرسمي أن الأرقام النهائية ستعلن يوم الخميس المقبل في مؤتمر صحفي.</p>
<p>وقالت وزارة النقل إن المشروع يشمل 14 محطة جديدة ويخدم نحو مليوني راكب يوميا، بتكلفة إجمالية تبلغ <b class="price">3.5 مليار جنيه</b>.</p>
<p class="small">تفاصيل إضافية: خط الهاتف 0800123456 متاح يوميا من 9 صباحا حتى 11 مساء. المرجع TRX-99120 رقم داخلي للمتابعة.</p>
</body></html>"""

wiki_html = """<!doctype html><html lang="ar" dir="rtl"><head><meta charset="utf-8">
<style>
body{font-family:sans-serif;margin:28px;background:#fafafa;color:#111;direction:rtl}
h1{font-size:42px;border-bottom:2px solid #ccc;padding-bottom:10px}
h2{font-size:32px;margin-top:26px}
p{font-size:28px;line-height:1.85}
li{font-size:26px;line-height:1.8}
.small{font-size:18px;color:#666}
</style></head><body>
<h1>مصر</h1>
<p>مصر أو رسميا جمهورية مصر العربية، دولة عربية تقع في الركن الشمالي الشرقي من أفريقيا، وعاصمتها القاهرة. يبلغ عدد سكانها نحو 105 ملايين نسمة.</p>
<h2>التاريخ</h2>
<p>نشأت الحضارة المصرية القديمة على ضفاف نهر النيل قبل أكثر من 5000 عام، وتركت آثارا شهيرة مثل الأهرامات الثلاثة وتمثال أبو الهول.</p>
<h2>مدن رئيسية</h2>
<ul><li>القاهرة &mdash; العاصمة وأكبر المدن</li><li>الإسكندرية &mdash; عروس البحر المتوسط</li><li>أسيوط &mdash; أكبر مدن الصعيد</li><li>أسوان &mdash; مدينة الجنوب</li></ul>
<p class="small">آخر تعديل لهذه الصفحة كان في 25 نوفمبر 2026. عدد الزيارات: 4520.</p>
</body></html>"""

open("w/arabic_news.html", "w", encoding="utf-8").write(news_html)
open("w/arabic_wiki.html", "w", encoding="utf-8").write(wiki_html)
print("made arabic_news.html arabic_wiki.html")

# ---- v1.2: chat-app screens (layout cues only; synthetic, no real content) ----
def appchat(name, composer, top_icon, bot_icon, bg, bar, txt, bubbles, out_c=(50, 90, 140)):
    im = Image.new("RGB", (W, H), bg)
    d = ImageDraw.Draw(im)
    d.text((60, 30), "11:01", font=F(EN_FONT, 32), fill=txt)
    d.rectangle([0, 80, W, 260], fill=bar)
    d.text((W-60, 120), ar("سارة علي"), font=F(AR_FONT, 52), fill=txt, anchor="ra")
    for cx in (80, 200, 320):
        d.ellipse([cx-34, 170-34, cx+34, 170+34], fill=top_icon)
    y = 340
    for i, t in enumerate(bubbles):
        out = i % 2 == 1
        tw = d.textbbox((0, 0), ar(t), font=F(AR_FONT, 44))
        bw = tw[2] - tw[0] + 60
        x1 = W - 40 if out else 40 + bw
        d.rounded_rectangle([x1-bw, y, x1, y+110], radius=30, fill=out_c if out else (45, 48, 56))
        d.text((x1-30, y+25), ar(t), font=F(AR_FONT, 44), fill=(240, 240, 245), anchor="ra")
        y += 150
    d.rounded_rectangle([140, 2140, 940, 2260], radius=60, fill=(42, 46, 54))
    d.text((900, 2200), ar(composer), font=F(AR_FONT, 46), fill=(170, 175, 185), anchor="rm")
    for cx in (80, 1010):
        d.ellipse([cx-38, 2200-38, cx+38, 2200+38], fill=bot_icon)
    im.save(f"v/{name}"); print("made", name)

GREY = (190, 195, 205)
B1 = ["مرحبا كيف حالك", "الحمد لله تمام", "هنتقابل بكرة الساعة خمسة", "ماشي اتفقنا"]
appchat("Screenshot_app_wa.png", "مراسلة", GREY, (37, 211, 102), (14, 22, 24), (30, 40, 44), (230, 235, 238), B1)
appchat("Screenshot_app_tg.png", "الرسالة", GREY, GREY, (20, 28, 38), (30, 40, 54), (230, 235, 240), B1)
appchat("Screenshot_app_ms.png", "رسالة", (80, 60, 240), (80, 60, 240), (0, 0, 0), (0, 0, 0), (235, 235, 240), B1)
appchat("Screenshot_app_fl.png", "رسالة", GREY, (24, 119, 242), (36, 37, 40), (36, 37, 40), (235, 235, 240), B1, (0, 132, 255))  # Facebook blue sent bubbles
appchat("Screenshot_app_other.png", "اكتب رسالة", GREY, GREY, (18, 18, 22), (30, 30, 36), (230, 230, 235), B1)

def appchat_kbd(name, composer, top_icon, bg, bar, txt, bubbles):
    """Chat app with the Arabic keyboard OPEN: the composer rides up mid-screen (above the bottom
    band) and a dense key field sits below it. Regression for the keyboard-open composer path."""
    im = Image.new("RGB", (W, H), bg)
    d = ImageDraw.Draw(im)
    d.text((60, 30), "11:01", font=F(EN_FONT, 32), fill=txt)
    d.rectangle([0, 80, W, 260], fill=bar)
    d.text((W-60, 120), ar("أحمد جلال"), font=F(AR_FONT, 52), fill=txt, anchor="ra")
    d.text((W-60, 185), ar("نشط الآن"), font=F(AR_FONT, 34), fill=(150, 155, 165), anchor="ra")
    for cx in (80, 200, 320):
        d.ellipse([cx-34, 130-34, cx+34, 130+34], fill=top_icon)
    y = 340
    for i, t in enumerate(bubbles):
        out = i % 2 == 1
        tw = d.textbbox((0, 0), ar(t), font=F(AR_FONT, 44))
        bw = tw[2] - tw[0] + 60
        x1 = W - 40 if out else 40 + bw
        d.rounded_rectangle([x1-bw, y, x1, y+110], radius=30, fill=out_c if out else (45, 48, 56))
        d.text((x1-30, y+25), ar(t), font=F(AR_FONT, 44), fill=(240, 240, 245), anchor="ra")
        y += 150
    # composer riding above the keyboard at mid-screen
    d.rounded_rectangle([140, 1050, 940, 1170], radius=60, fill=(42, 46, 54))
    d.text((900, 1095), ar(composer), font=F(AR_FONT, 46), fill=(170, 175, 185), anchor="rm")
    for cx in (80, 1010):
        d.ellipse([cx-38, 1110-38, cx+38, 1110+38], fill=top_icon)
    # keyboard slab: rows of small keys from just under the composer to the bottom
    d.rectangle([0, 1230, W, H], fill=(16, 16, 20))
    rows = [["ض","ص","ث","ق","ف","غ","ع","ه","خ","ح"],
            ["ش","س","ي","ب","ل","ا","ت","ن","م","ك"],
            ["ئ","ء","ؤ","ر","لا","ة","و","ز","ظ","ذ"],
            ["?123","،","مسافة","⌫","↵"]]
    ky = 1270
    for row in rows:
        kw = W // len(row)
        for k, key in enumerate(row):
            cx = k * kw + kw // 2
            d.rounded_rectangle([cx-kw//2+8, ky, cx+kw//2-8, ky+120], radius=16, fill=(42, 46, 54))
            d.text((cx, ky+34), ar(key), font=F(AR_FONT, 44), fill=txt, anchor="ma")
        ky += 180
    im.save(f"v/{name}"); print("made", name)

# Messenger dark, Arabic keyboard open (real-phone miss: filed as generic Chats because the
# composer leaves the bottom band when the keyboard is up)
appchat_kbd("Screenshot_app_ms_kbd.png", "رسالة", (80, 60, 240), (0, 0, 0), (0, 0, 0), (235, 235, 240), B1)

# ---- v1.2: phone numbers (valid Egyptian mobiles and decoys) ----
simple("Screenshot_phones.png", [
    ("أرقام التواصل", True, 56),
    ("Sales: 01025879077", False, 52),
    ("Cairo: +201112345678", False, 52),
    ("Support: 0122-333-4455", False, 52),
    ("Order no: 123456789012", False, 48),
    ("Postal code 71511", False, 48),
])

# ---- v1.2: duplicates (exact copy and a copy with a tiny change) ----
import shutil
shutil.copy("v/Screenshot_chat_light.png", "v/Screenshot_chat_light_copy.png")
_r = Image.open("v/Screenshot_receipt.png").convert("RGB")
ImageDraw.Draw(_r).rectangle([20, 20, 44, 44], fill=(255, 255, 255))
_r.save("v/Screenshot_receipt_copy.png")
print("made dup copies")

# ---- v1.2.1: NEGATIVES, file-manager screens that mention chat apps but are not chats ----
def fm_grid(name, select=False, banner=False):
    im = Image.new("RGB", (W, H), (22, 24, 28)); d = ImageDraw.Draw(im)
    d.text((60, 30), "11:01", font=F(EN_FONT, 32), fill=(230, 230, 235))
    if select:
        d.text((60, 110), "40 / 1", font=F(EN_FONT, 48), fill=(230, 230, 235))
        d.text((W-60, 110), ar("محدد"), font=F(AR_FONT, 48), fill=(230, 230, 235), anchor="ra")
    names = ["1408", "1DM PRO", "Camera", "Collage", "Download", "facebook", "fblite_videos", "Messenger",
             "Peaky Blinders", "Part 2", "Picsart", "Screenshots", ".DownloadWhatsAppStatus", "Telegram", "Movies"]
    fn = F(EN_FONT, 34)
    for i, n in enumerate(names):
        cx = 60 + (i % 3) * 340; cy = 300 + (i // 3) * 300
        d.rounded_rectangle([cx, cy, cx+250, cy+190], radius=24, fill=(120, 130, 160))
        d.text((cx+125, cy+215), n[:16], font=fn, fill=(220, 220, 225), anchor="mm")
        d.text((cx+125, cy+255), ar("1 فيديو"), font=F(AR_FONT, 26), fill=(150, 155, 165), anchor="mm")
    if banner:
        d.rounded_rectangle([40, 60, W-40, 230], radius=30, fill=(60, 64, 74))
        d.text((W-80, 90), ar("واتساب"), font=F(AR_FONT, 40), fill=(235, 235, 240), anchor="ra")
        d.text((W-80, 150), ar("تم إرسال صورة"), font=F(AR_FONT, 36), fill=(200, 205, 215), anchor="ra")
    # bottom toolbar of labels (copy / move / rename / tag / delete / more)
    for i, t in enumerate(["نسخ", "نقل", "إعادة تسمية", "علامة", "حذف", "المزيد"]):
        d.text((90 + i*180, 2180), ar(t), font=F(AR_FONT, 30), fill=(210, 212, 220), anchor="mm")
    im.save(f"v/{name}"); print("made", name)

def fm_list(name):
    im = Image.new("RGB", (W, H), (30, 32, 36)); d = ImageDraw.Draw(im)
    d.text((60, 30), "11:01", font=F(EN_FONT, 32), fill=(230, 230, 235))
    rows = [".mixplorer", ".FileManagerRecycler", "Download", "My Music", ".recycle", "Pictures",
            ".DownloadWhatsAppStatus", ".fileMOShare", "Movies", "WhatsApp Messenger", "Messages", "Chats backup"]
    for i, n in enumerate(rows):
        y = 200 + i * 150
        d.rounded_rectangle([50, y, 130, y+70], radius=10, fill=(110, 120, 150))
        d.text((170, y+35), n, font=F(EN_FONT, 40), fill=(225, 225, 230), anchor="lm")
        d.text((W-60, y+35), "(" + str(i * 3 + 1) + ")", font=F(EN_FONT, 34), fill=(150, 155, 165), anchor="rm")
    d.text((W-60, 2060), ar("مسلسلات"), font=F(AR_FONT, 40), fill=(225, 225, 230), anchor="rm")
    d.text((W-60, 2140), ar("أفلام"), font=F(AR_FONT, 40), fill=(225, 225, 230), anchor="rm")
    im.save(f"v/{name}"); print("made", name)

fm_grid("Screenshot_neg_fm_grid.png")
fm_grid("Screenshot_neg_fm_select.png", select=True)
fm_grid("Screenshot_neg_fm_banner.png", banner=True)
fm_list("Screenshot_neg_fm_list.png")

# Near-duplicate of the dark chat shot: a 4% edge crop, re-compressed. Not an exact copy
# (different dimensions and bytes), so it belongs in the Similar shots section only.
def neardup(src, name):
    im = Image.open(f"v/{src}")
    w, h = im.size
    cx, cy = int(w * 0.04), int(h * 0.04)
    # crop left + bottom only: a top crop removes the chat header, which is what identifies the app
    im.crop((cx, 0, w, h - cy)).save(f"v/{name}", quality=80)
    print("made", name)

neardup("Screenshot_chat_dark.png", "Screenshot_neardup.png")
