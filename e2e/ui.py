import re, subprocess, time, xml.etree.ElementTree as ET

P = 'com.starkforge.browser'

def adb(*a):
    return subprocess.run(['adb', *a], capture_output=True, text=True, errors='replace').stdout

def nodes():
    for _ in range(5):
        adb('shell', 'uiautomator', 'dump', '/sdcard/u.xml')
        x = adb('shell', 'cat', '/sdcard/u.xml')
        if x.startswith('<?xml'):
            return list(ET.fromstring(x.encode()).iter('node'))
        time.sleep(2)
    return []

def texts():
    return ' | '.join(t for n in nodes() for t in (n.get('text'), n.get('content-desc')) if t)

def find(pattern, scroll=True):
    for i in range(10):
        for n in nodes():
            if re.search(pattern, n.get('text') or '') or re.search(pattern, n.get('content-desc') or ''):
                x1, y1, x2, y2 = map(int, re.findall(r'\d+', n.get('bounds')))
                return (x1 + x2) // 2, (y1 + y2) // 2
        # sistem uyarisi cikarsa kapat
        for n in nodes():
            if n.get('text') in ('Wait', 'Got it'):
                x1, y1, x2, y2 = map(int, re.findall(r'\d+', n.get('bounds')))
                adb('shell', 'input', 'tap', str((x1 + x2) // 2), str((y1 + y2) // 2))
        if scroll and i > 1:
            w, h = map(int, re.findall(r'(\d+)x(\d+)', adb('shell', 'wm', 'size'))[-1])
            adb('shell', 'input', 'swipe', str(w * 2 // 3), str(h * 7 // 10), str(w * 2 // 3), str(h * 4 // 10), '400')
        time.sleep(2)
    print('CRASH ' + adb('logcat', '-d', '-s', 'AndroidRuntime:E')[-2500:].replace('\n', '\nCRASH '))
    for l in adb('logcat', '-d').splitlines():
        if re.search(r'starkforge|Fatal signal|am_crash|am_kill|ANR in|lowmemorykiller', l) and 'uiautomator' not in l:
            print('IZ ' + l[19:320])
    print('ODAK ' + ' '.join(l.strip() for l in adb('shell', 'dumpsys', 'window').splitlines() if 'mCurrentFocus' in l))
    raise AssertionError('bulunamadı: ' + pattern + ' / ekran: ' + texts()[:600])

def tap(pattern):
    x, y = find(pattern)
    print('DOKUN', pattern, x, y, flush=True)
    adb('shell', 'input', 'tap', str(x), str(y))
    time.sleep(2)

def back():
    adb('shell', 'input', 'keyevent', '4')
    time.sleep(2)
    print('GERI ' + ' '.join(l.strip() for l in adb('shell', 'dumpsys', 'window').splitlines() if 'mCurrentFocus' in l) + ' || ' + texts()[:200], flush=True)

def alive(step):
    crash = adb('logcat', '-d', '-s', 'AndroidRuntime:E')
    assert 'FATAL' not in crash, step + '\n' + crash[-3000:]
    assert P in adb('shell', 'dumpsys', 'activity', 'activities'), step
    print('TAMAM', step, flush=True)

adb('logcat', '-c')
adb('shell', 'am', 'start', '-n', P + '/.MainActivity')
time.sleep(8)
find('^Arka plan$', False)
find('^Ekle$')
alive('yeni sekme')

adb('shell', 'am', 'start', '-a', 'android.intent.action.VIEW', '-d', 'https://example.com', '-n', P + '/.MainActivity')
find('EKLENTI-CALISTI', False)
alive('eklenti')

for item, expect in [('^Eklentiler$', 'Geliştirici modu'), ('^GX Kontrol$', 'Sekme sınırı'), ('^Cihaza gönder', 'Yeni kod'),
                     ('^YouTube bildirimleri$', 'Kanal ekle'), ('^Mini oyun$', 'Dokun'), ('^Komut çubuğu$', 'Yeni sekme'),
                     ('^Ayarlar$', 'Özellikler'), ('^Okuma modu$', None), ('^Tam sayfa ekran görüntüsü$', None)]:
    tap('^Menü$')
    tap(item)
    if expect:
        find(expect, False)
    alive(item)
    if expect:
        back()

tap('^Sekmeler$')
find('Genel · ', False)
tap('^Okul$')
find('Okul · ', False)
alive('çalışma alanı')
print('Emülatör testleri geçti')
