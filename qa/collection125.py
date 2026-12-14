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
    print(titles(),flush=True)
d.app_start(pkg,activity="com.george.w27wall.SettingsActivity",stop=True)
time.sleep(4)
w,h=d.window_size()
header='(?i)(Коллекция Fold Flow 2|Fold Flow 2 collection)'
try:
    for y in [114,94,135,74]:
        d.click(w//2-51,h-y)
        time.sleep(1.1)
        if has(header).exists: break
    if not has(header).exists:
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
    capture()
    for _ in range(3):
        if has('Origami|Оригами').exists:
            b=has('Origami|Оригами').info['bounds']
            if 350<b['top']<1340: break
        d.swipe(360,1100,360,740,.35)
        time.sleep(.75)
    b=has('Origami|Оригами').info['bounds']
    d.click((b['left']+b['right'])//2,b['top']-150)
    time.sleep(4)
    print('Selected',d.app_current(),titles(),flush=True)
    assert 'ApplyActivity' in d.app_current()['activity']
    assert not any('Error' in t or 'Не удалось' in t for t in titles())
finally:
    capture()
