import subprocess
def page(name, bg, hdrbg, hdrfg, title, status, sent, recv, txtfg, composer, compbg, compfg, bottom, texts, topbar=None):
    h=f'''<html dir="rtl"><body style="margin:0;zoom:1.5;width:720px;height:1600px;background:{bg};font-family:sans-serif;position:relative;overflow:hidden;box-sizing:border-box">
<div style="position:absolute;top:0;left:0;right:0;height:70px;background:{topbar or hdrbg};font-size:22px;color:{hdrfg}"><span style="position:absolute;left:60px;top:20px">٤٠٪</span><span style="position:absolute;right:60px;top:20px">١٠:٥٠</span></div>
<div style="position:absolute;top:70px;left:0;right:0;height:155px;background:{hdrbg};color:{hdrfg}">
 <div style="position:absolute;right:90px;top:20px;font-size:38px">{title}</div>
 <div style="position:absolute;right:90px;top:80px;font-size:24px;opacity:.75">{status}</div>
 <div style="position:absolute;right:20px;top:40px;width:70px;height:70px;border-radius:35px;background:#888"></div></div>'''
    y=470
    for side,t in texts:
        col=sent if side=='s' else recv
        pos='left:60px' if side=='s' else 'right:50px'
        h+=f'<div style="position:absolute;top:{y}px;{pos};min-width:200px;padding:0 40px;height:100px;background:{col};border-radius:22px;font-size:34px;line-height:100px;text-align:center;color:{txtfg}">{t}</div>'
        y+=140
    h+=f'''<div style="position:absolute;top:1330px;left:130px;right:30px;height:90px;background:{compbg};border-radius:45px;font-size:34px;line-height:90px;color:{compfg}"><span style="margin-right:90px">{composer}</span></div>
<div style="position:absolute;top:1320px;left:30px;width:100px;height:100px;border-radius:50px;background:#111"></div>
<div style="position:absolute;top:1440px;left:0;right:0;height:160px;background:{bottom}"></div></body></html>'''
    open(f'{name}.html','w').write(h)
    subprocess.run(['google-chrome','--headless','--no-sandbox','--disable-gpu','--hide-scrollbars',f'--screenshot={name}.png','--window-size=1080,2400',f'{name}.html'],capture_output=True)
T=[('r','انت مجنون'),('s','اه'),('s','انتي اسمك حنين'),('r','انت مالك'),('s','امشي ياله')]
page('det1','#efeae2','#fff','#222','+20 10 12345678','متصل','#dcf8c6','#fff','#111','الرسالة','#fff','#666','#fff',T)
page('det2','#0b141a','#1f2c34','#e9edef','+20 10 12345678','يكتب...','#005c4b','#202c33','#e9edef','رسالة','#2a3942','#8696a0','#1f2c34',T)
page('det3','#18191a','#242526','#e4e6eb','أحمد','نشط الآن','#0084ff','#3a3b3c','#fff','رسالة','#3a3b3c','#b0b3b8','#242526',T)
page('det4','#ffffff','#ffffff','#222','أحمد','','#e4e6eb','#e4e6eb','#111','رسالة','#f0f2f5','#666','#ffffff',T)
page('det5','#d7e6c7','#ffffff','#222','أحمد','آخر ظهور مؤخراً','#effdde','#ffffff','#111','الرسالة','#ffffff','#666','#ffffff',T)
page('det6','#ffffff','#0084ff','#fff','أحمد','','#0084ff','#e4e6eb','#111','Aa','#f0f2f5','#222','#ffffff',T)
