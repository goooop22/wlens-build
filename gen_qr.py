import qrcode
from PIL import Image, ImageDraw
def mk(name, payload, dark_on_light, label):
    fg, bg = ("black", "white") if dark_on_light else ("white", "#101820")
    q = qrcode.QRCode(border=2, box_size=14); q.add_data(payload); q.make()
    im = q.make_image(fill_color=fg, back_color=bg).convert("RGB")
    W, H = 1080, 2400
    c = Image.new("RGB", (W, H), bg)
    c.paste(im, ((W - im.width) // 2, 700))
    ImageDraw.Draw(c).text((80, 300), label, fill=fg)
    c.save(name)
mk("qrA.png", "WIFI:S:home;T:WPA;P:secret123;;", True, "password verification code otp login code")
mk("qrB.png", "https://example.com/pay?id=987654", False, "scan to pay")
# no QR: a receipt-like image made of text only
c = Image.new("RGB", (1080, 2400), "white"); d = ImageDraw.Draw(c)
for i in range(30): d.rectangle((80, 200 + i * 40, 1000 - (i % 5) * 90, 220 + i * 40), fill="#222")
c.save("noqr.png")
