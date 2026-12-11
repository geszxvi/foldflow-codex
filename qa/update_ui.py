import pathlib
import re
import subprocess
import time
import uiautomator2 as u2

PKG = "com.foldflow.app.beta"
d = u2.connect()
d.settings["wait_timeout"] = 2
def adb(*args):
    return subprocess.check_output(["adb", *args], text=True)
def version():
    return re.search(r"versionCode=(\d+)", adb("shell", "dumpsys", "package", PKG)).group(1)
def texts():
    import xml.etree.ElementTree as ET
    return [t for n in ET.fromstring(d.dump_hierarchy()).iter() if (t := n.get("text"))]
def button(pattern):
    return d(textMatches=pattern)
def open_settings():
    d.app_start(PKG, activity="com.george.w27wall.SettingsActivity", stop=True)
    time.sleep(3)
    w, h = d.window_size()
    for y in [114, 94, 135, 74]:
        d.click(w // 2 + 152, h-y)
        time.sleep(1)
        if button("(?i)(Animation|Анимация|Доступно обновление|Update available|Проверить обновления|Check for updates)").exists:
            return
    raise AssertionError(texts())
def active_button(pattern):
    obj=button(pattern)
    for i in range(3):
        if obj.exists: return obj
        d.swipe(350,1140,350,590,0.3)
    raise AssertionError(texts())
try:
    assert version()=="153"
    open_settings()
    update=active_button("(?i)(Обновить( до .*|)|Update( to .*|)|Check for updates|Проверить обновления)")
    manual=update.get_text().lower() in ("check for updates","проверить обновления")
    update.click()
    if manual:
        button("(?i)(Install|Установить)").click(timeout=30)
    confirm=d(resourceId="android:id/button1",packageNameMatches=".*packageinstaller.*|.*permissioncontroller.*")
    observed=set()
    end=time.monotonic()+120
    while time.monotonic()<end:
        observed.update(s for s in texts() if "%" in s or "Downloading" in s or "Скачиваем" in s)
        if confirm.exists: break
        time.sleep(.25)
    assert confirm.exists, (texts(), d.app_current())
    print("System installer", d.app_current(), confirm.get_text(), "progress", sorted(observed), flush=True)
    confirm.click()
    for i in range(60):
        if version()=="154": break
        time.sleep(1)
    assert version()=="154"
    print("Installed versionCode 154 through PackageInstaller", flush=True)
    open_settings()
    active_button("(?i)(Check for updates|Проверить обновления)").click()
    assert button("(?i)(No updates|Обновлений нет)").wait(timeout=30), texts()
    print("Current-version check passed", flush=True)
finally:
    pathlib.Path("screen.xml").write_text(d.dump_hierarchy())
    d.screenshot("screen.png")
