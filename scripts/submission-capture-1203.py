import subprocess, sys, time, re, json
import xml.etree.ElementTree as ET
from pathlib import Path

ADB = r'D:\SDK\platform-tools\adb.exe'
SERIAL = 'emulator-5554'
OUT = Path(r'D:\Projects\Meituan-Takeaway\作业提交_20261203')
SHOTS = OUT / '运行截图'
SHOTS.mkdir(parents=True, exist_ok=True)


def run(*args):
    return subprocess.check_output([ADB, '-s', SERIAL, *args]).decode('utf-8', errors='replace')


def ui():
    last = None
    for _ in range(5):
        run('shell', 'uiautomator', 'dump', '/sdcard/sub.xml')
        raw = run('shell', 'cat', '/sdcard/sub.xml')
        if raw.strip():
            try:
                return ET.fromstring(raw)
            except ET.ParseError as exc:
                last = exc
        time.sleep(0.6)
    raise RuntimeError('ui dump failed: %s' % last)


def nodes():
    return list(ui().iter('node'))


def find(value, by='id'):
    target = value if value.startswith('android:') else 'com.example.order:id/' + value
    for n in nodes():
        if by == 'id' and n.get('resource-id') == target:
            return n
        if by == 'text' and n.get('text') == value:
            return n
        if by == 'contains' and value in (n.get('text') or ''):
            return n
    return None


def center(n):
    b = list(map(int, re.findall(r'\d+', n.get('bounds'))))
    return (b[0] + b[2]) // 2, (b[1] + b[3]) // 2


def tap(value, by='id', pause=1.0, optional=False):
    n = find(value, by)
    if n is None:
        if optional:
            return False
        raise RuntimeError('missing %s -> %s' % (by, value))
    x, y = center(n)
    run('shell', 'input', 'tap', str(x), str(y))
    time.sleep(pause)
    return True


def enter(value, text):
    n = find(value, 'id')
    if n is None:
        raise RuntimeError('missing edit %s' % value)
    x, y = center(n)
    run('shell', 'input', 'tap', str(x), str(y))
    time.sleep(0.4)
    run('shell', 'input', 'keyevent', '123')
    run('shell', 'input', 'keyevent', '--longpress', '67')
    run('shell', 'input', 'text', text)
    time.sleep(0.4)
    run('shell', 'input', 'keyevent', '4')


def shot(name):
    time.sleep(1.2)
    run('shell', 'screencap', '-p', '/sdcard/sub.png')
    run('pull', '/sdcard/sub.png', str(SHOTS / (name + '.png')))
    print('shot', name)


def dump(label):
    items = [(n.get('text'), n.get('resource-id'), n.get('bounds'))
             for n in nodes() if n.get('text') or n.get('clickable') == 'true']
    print('---', label)
    print(json.dumps(items, ensure_ascii=False))


if __name__ == '__main__':
    print('ready')
