#!/usr/bin/env python3
"""Generate phone-like test screenshots with Arabic + English text for OCR tests."""
import os
from PIL import Image, ImageDraw, ImageFont

os.makedirs("v", exist_ok=True)

import glob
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

try:
    import arabic_reshaper
    from bidi.algorithm import get_display
    def ar(t): return get_display(arabic_reshaper.reshape(t))
except Exception:
    def ar(t): return t

def img(name, lines):
    im = Image.new("RGB", (1080, 2400), (10, 10, 14))
    d = ImageDraw.Draw(im)
    y = 200
    for text, is_ar, size in lines:
        font = ImageFont.truetype(AR_FONT if is_ar else EN_FONT, size)
        t = ar(text) if is_ar else text
        d.text((1000 if is_ar else 80, y), t, font=font, fill=(235, 235, 240),
               anchor="ra" if is_ar else "la")
        y += int(size * 1.9)
    im.save(f"v/{name}")
    print("made", name)

img("Screenshot_receipt.png", [
    ("تحويل بنكي ناجح", True, 60),
    ("رقم الحساب: 4520 8831", True, 52),
    ("المبلغ: 450 جنيه", True, 52),
    ("Account number: 4520 8831", False, 48),
    ("Reference: TRX-99120", False, 48),
])
img("Screenshot_chat.png", [
    ("محادثة واتساب", True, 56),
    ("هذا رقم الحساب الجديد للشركة", True, 48),
    ("احفظه من فضلك", True, 48),
    ("01077881234", False, 52),
])
img("Screenshot_links.png", [
    ("روابط مهمة", True, 56),
    ("https://example.com/article", False, 44),
    ("www.example.org/news", False, 44),
])
img("Screenshot_code.png", [
    ("كود التفعيل", True, 56),
    ("Your verification code is 884213", False, 46),
])
img("Screenshot_note_en.png", [
    ("Shopping list", False, 56),
    ("Milk, Eggs, Bread, Cheese", False, 48),
])
img("Screenshot_note_ar.png", [
    ("قائمة المهام", True, 56),
    ("شراء الخبز والحليب", True, 48),
    ("مكالمة أحمد", True, 48),
])
