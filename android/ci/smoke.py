"""Exercise the installed debug build on a clean Android 15 AVD."""
from pathlib import Path
import re
import struct
import subprocess
import time
import xml.etree.ElementTree as ET

APP = 'io.oranix.sudoku.debug'
OUT = Path('build/screens')
DUMP = '/sdcard/sudoku.xml'


def adb(*args):
    return subprocess.check_output(['adb', *map(str, args)], timeout=35)


def shell(*args):
    return adb('shell', *args)


def start():
    shell('am', 'start', '-W', '-n', APP + '/io.oranix.sudoku.MainActivity')


def snap(name):
    time.sleep(.4)
    png = adb('exec-out', 'screencap', '-p')
    (OUT / (name + '.png')).write_bytes(png)
    return struct.unpack('>II', png[16:24])


def rotate(position):
    # Rotate with our window in front. The emulator launcher can force its own
    # orientation and overwrite a lock applied between force-stop and launch.
    for _ in range(3):
        shell('wm', 'user-rotation', 'lock', position)
        shell('settings', 'put', 'system', 'user_rotation', position)
        time.sleep(1.5)
        png = adb('exec-out', 'screencap', '-p')
        w, h = struct.unpack('>II', png[16:24])
        print('Rotation', position, w, h, flush=True)
        if (w > h) == (position == 1):
            return
    raise AssertionError('Could not rotate emulator')


def wait(pattern):
    labels = []
    for _ in range(4):
        time.sleep(.45)
        reply = shell('uiautomator', 'dump', DUMP)
        if b'dumped' not in reply:
            print(reply, flush=True)
            continue
        xml = adb('exec-out', 'cat', DUMP)
        (OUT / 'last.xml').write_bytes(xml)
        labels = []
        for n in ET.fromstring(xml).iter('node'):
            label = n.get('content-desc') or n.get('text')
            if not label:
                continue
            labels.append(label)
            if re.fullmatch(pattern, label, re.I):
                x1, y1, x2, y2 = map(int, re.findall(r'\d+', n.get('bounds')))
                print('Found', label, n.get('bounds'), flush=True)
                return (x1 + x2) // 2, (y1 + y2) // 2, label
    raise AssertionError((pattern, labels[:16]))


def tap(pattern):
    x, y, label = wait(pattern)
    shell('input', 'tap', x, y)
    return label


def exercise():
    start()
    wait('Start new puzzle')
    snap('01-home')
    tap('Start new puzzle')
    wait('Got it')
    snap('02-guide')
    tap('Got it')
    cell = tap(r'Row \d, column \d, blank')
    x, y, _ = wait(r'3, \d remaining')
    shell('input', 'swipe', x, y, x, y - 85, 220)
    note = cell + ', candidates 3'
    wait(note)
    width, height = snap('03-portrait')
    assert width < height
    rotate(1)
    wait(note)
    width, height = snap('04-landscape')
    assert width > height
    shell('am', 'force-stop', APP)
    start()
    rotate(0)
    tap('Continue this puzzle')
    wait(note)
    tap(r'5, \d remaining')
    wait(cell.removesuffix('blank') + '5(, incorrect)?')
    tap('Undo')
    wait(note)
    tap(r'4, \d remaining')
    wait(cell.removesuffix('blank') + '4(, incorrect)?')
    tap('Checkpoints')
    wait('Current')
    wait('Step 2')
    snap('05-checkpoints')
    shell('input', 'keyevent', 'BACK')
    tap('Undo')
    wait(note)
    tap('Back')
    tap('History')
    snap('06-history')
    tap('Stats')
    snap('07-stats')
    tap('Settings')
    snap('08-settings')
    tap('Preferences, .*')
    tap('.*English')
    tap('Dark paper')
    tap('Done')
    tap('首页')
    wait('继续这一局')
    width, height = snap('09-home-zh')
    assert width < height
    tap('继续这一局')
    wait('第.*候选 3')
    width, height = snap('10-portrait-zh')
    assert width < height
    rotate(1)
    wait('第.*候选 3')
    width, height = snap('11-landscape-zh')
    assert width > height


try:
    exercise()
except Exception:
    snap('failure')
    raise
