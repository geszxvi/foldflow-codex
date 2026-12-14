import re,time,pathlib,subprocess
import xml.etree.ElementTree as ET
import uiautomator2 as u2
d=u2.connect()
d.settings['wait_timeout']=1
pkg='com.foldflow.app.beta'
def titles():
    return [s for node in ET.fromstring(d.dump_hierarchy()).iter() if (s:=node.get('text'))]
def has(pattern):
    return d(textMatches=pattern)
def capture():
    pathlib.Path("screen.xml").write_text(d.dump_hierarchy(),encoding='utf-8')
    d.screenshot("screen.png")
    print([t[:75] for t in titles()],flush=True)
for i in range(9):
    time.sleep(2)
    if has('Wait|Подождать').exists:
        print('ANR prompt, waiting for first draw',flush=True)
        has('Wait|Подождать').click()
    if has('Close|Закрыть').exists: has('Close|Закрыть').click()
    if len(titles())>=4 and not has('Close app').exists: break
time.sleep(3)
w,h=d.window_size()
header='(?i)(Коллекция Fold Flow 2|Fold Flow 2 collection)'
try:
    print('Startup',texts_short:= [t[:75] for t in titles()][:40],flush=True)
    if has('(?i)(Close|Закрыть)').exists: has('(?i)(Close|Закрыть)').click()
    time.sleep(1)
    if any("report" in x.lower() for x in titles()):
        d.press("back")
        time.sleep(2)
    for dx,y in [(-51,114),(-51,94),(-51,138),(-51,74),(-15,114)]:
        if has(header).exists: break
        if has('(?i)(Close|Закрыть)').exists: has('(?i)(Close|Закрыть)').click()
        if d.app_current()['package']!=pkg:
            print("Dismissing system overlay",d.app_current(),flush=True)
            d.press('back')
            time.sleep(2)
        assert d.app_current()['package']==pkg
        d.click(w//2+dx,h-y)
        time.sleep(3.2)
        print('Tab',dx,y,[t[:60] for t in titles()][:30],flush=True)
        if has('Wait|Подождать').exists: has('Wait|Подождать').click()
        if has(header).exists: break
        if has('(?i)(My wallpapers|Мои обои)').exists:
            d.swipe(360,1200,360,600,.28)
            time.sleep(1)
    has(header).click(timeout=5)
    time.sleep(3)
    print("Collection opened",titles(),flush=True)
    found=set()
    expected=[('Сплав','Alloy'),('Аврора','Aurora'),('Оригами','Origami')]
    seen=set()
    for _ in range(20):
        shown=titles()
        seen.update(shown)
        for ru,en in expected:
            if ru in shown or en in shown: found.add(en)
        if len(found)==3: break
        d.swipe(360,1210,360,586,.5)
        time.sleep(.65)
    print('Seen tiles',sorted(seen),flush=True)
    assert len(found)==3,found
    assert not seen.intersection({'Жидкий иридиевый хром','Liquid Chrome Blobs','Хромовые ленты','Chrome Ribbon Bloom','Иридесцентный шёлк','Iridescent Silk Flow'})
    print('All new names verified',flush=True)
    for _ in range(3):
        if has('Origami|Оригами').exists:
            b=has('Origami|Оригами').info['bounds']
            if 350<b['top']<1340: break
        d.swipe(360,1100,360,740,.35)
        time.sleep(.75)
    b=has('Origami|Оригами').info['bounds']
    d.click((b['left']+b['right'])//2,b['top']-150)
    time.sleep(5)
    print('Selected',d.app_current(),titles(),flush=True)
    assert 'ApplyActivity' in d.app_current()['activity']
    assert not any('Error' in t or 'Не удалось' in t for t in titles())
finally:
    capture()
