import json,subprocess,os
os.makedirs('g2',exist_ok=True)
LINES=["فاتورة الكهرباء لشهر نوفمبر","فاتورة","تحويل ناجح إلى حساب أحمد","وصلت الرسالة من البنك الأهلي","الحمد لله على السلامة","ملاحظات هامة قبل الاجتماع غدا","مرحبا بك في التطبيق الجديد","شكرا جزيلا على المساعدة"]
MIX=["فاتورة Vodafone رقم 48213","Order 5521 تم التوصيل","حجز رقم 771 في الفندق","Meeting غدا الساعة 5"]
def page(name,bg,fg,fs,pr,lines,bubble=False,fam="sans-serif"):
    ps=""
    for l in lines:
        if bubble: ps+=f'<div style="background:#005c4b;color:#e9edef;border-radius:24px;padding:18px 24px;margin:20px 0 20px auto;width:fit-content;max-width:760px">{l}</div>'
        else: ps+=f"<p style='margin:34px 0'>{l}</p>"
    html=f'<html dir="rtl"><body style="margin:0;background:{bg};color:{fg};font-family:{fam};width:1080px;height:2400px;font-size:{fs}px;padding:180px {pr}px 0 40px;box-sizing:border-box">{ps}</body></html>'
    open(f'g2/{name}.html','w',encoding='utf8').write(html)
    subprocess.run(['google-chrome','--headless','--no-sandbox','--disable-gpu','--hide-scrollbars',f'--screenshot=g2/{name}.png','--window-size=1080,2400',f'g2/{name}.html'],capture_output=True)
T={}
for n,bg,fg,fs,pr,ls,b in [("ocrA","#fff","#111",46,60,LINES,False),("ocrB","#fff","#111",46,6,LINES,False),("ocrC","#000","#eee",46,60,LINES,False),("ocrD","#0b141a","#e9edef",40,30,LINES,True),("ocrE","#fff","#111",30,60,LINES+LINES,False),("ocrF","#fff","#111",46,60,MIX,False)]:
    page(n,bg,fg,fs,pr,ls,b); T[n]=ls
json.dump(T,open('g2/truth.json','w'),ensure_ascii=False)
